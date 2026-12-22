package com.example.core

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.IncomingCallActivity
import com.example.R
import com.example.data.ChatRepository
import com.example.data.SocialAndCallRepository
import com.example.model.CallStatus
import com.example.model.FriendRequestStatus
import com.example.model.computeTotalUnreadCount
import com.example.model.isBlockedDirectPeer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val BG_TAG = "YamiBackgroundSyncSvc"

class YamiBackgroundSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var monitoredUid: String? = null

    private val seenMessageTimes = mutableMapOf<String, Long>()
    private var hasSeededMessages = false

    private val seenPendingFriendIds = mutableSetOf<String>()
    private var hasSeededFriends = false

    private var activeNotifiedCallId: String? = null
    private val smartPulseScanner = YamiSmartPulseScanner(
        intervalMs = YamiSmartPulseScanner.DEFAULT_INTERVAL_MS,
        maxIdleCycles = YamiSmartPulseScanner.DEFAULT_MAX_IDLE_CYCLES,
        isPaused = { QuotaGuard.isFirestorePaused },
        scanBlock = {
            val uid = Firebase.auth.currentUser?.uid ?: return@YamiSmartPulseScanner false
            YamiBackgroundSyncHelper.runOneShotSync(applicationContext, uid)
        },
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            YamiNotificationHelper.cancelBackgroundSyncWatchdog(applicationContext)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = YamiNotificationHelper.buildBackgroundServiceNotification(this)
        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    YamiNotificationHelper.BG_SERVICE_NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(YamiNotificationHelper.BG_SERVICE_NOTIFICATION_ID, notif)
            }
            true
        }.getOrElse { err ->
            Log.w(BG_TAG, "Cannot promote to foreground right now: ${err.message}")
            false
        }

        if (!startedForeground) {
            // Fall back cleanly to one-shot sync + watchdog alarm instead of crashing
            YamiNotificationHelper.scheduleBackgroundSyncWatchdog(applicationContext)
            serviceScope.launch {
                YamiBackgroundSyncHelper.runOneShotSync(applicationContext, uid)
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }

        YamiNotificationHelper.scheduleBackgroundSyncWatchdog(applicationContext)

        if (monitoredUid != uid || monitorJob?.isActive != true) {
            monitoredUid = uid
            startMonitoring(uid)
        }
        smartPulseScanner.wake(serviceScope)
        return START_STICKY
    }

    private fun startMonitoring(uid: String) {
        monitorJob?.cancel()
        seenMessageTimes.clear()
        seenMessageTimes.putAll(YamiBackgroundSyncHelper.loadPersistedMessageTimes(applicationContext, uid))
        hasSeededMessages = seenMessageTimes.isNotEmpty()
        seenPendingFriendIds.clear()
        seenPendingFriendIds.addAll(YamiBackgroundSyncHelper.loadPersistedFriendIds(applicationContext, uid))
        hasSeededFriends = seenPendingFriendIds.isNotEmpty()

        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val chatRepo = ChatRepository(applicationContext)
        val socialRepo = SocialAndCallRepository(db, Firebase.auth)
        val blockedFlow = chatRepo.observeBlockedUids(uid).catch { emit(emptyList()) }

        monitorJob = serviceScope.launch {
            launch {
                combine(
                    chatRepo.observeConversations(uid).catch { },
                    blockedFlow,
                ) { convs, blockedList ->
                    convs to blockedList.toSet()
                }.collect { (rawConvs, blockedUids) ->
                    val convs = rawConvs.filter { it.parsedType != com.example.model.ConversationType.AI }
                    val totalUnread = computeTotalUnreadCount(convs, uid, blockedUids)
                    YamiNotificationHelper.updateLauncherBadgeCount(applicationContext, totalUnread)

                    val nowMs = System.currentTimeMillis()
                    if (!hasSeededMessages) {
                        convs.forEach { conv ->
                            val isBlocked = conv.isBlockedDirectPeer(uid, blockedUids) ||
                                (conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId in blockedUids)
                            val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                            seenMessageTimes[conv.id] = msgTime
                            val fromOther = conv.lastMessageSenderId.isNotBlank() &&
                                conv.lastMessageSenderId != uid
                            val isRecent = msgTime > 0L && (nowMs - msgTime) < 24L * 60L * 60L * 1000L
                            if (!isBlocked && fromOther && isRecent && conv.unreadCountFor(uid) > 0) {
                                // Pre-cache messages in Room so they are immediately visible when opened
                                if (!QuotaGuard.isFirestorePaused) {
                                    launch {
                                        runCatching { chatRepo.prefetchLatestMessages(conv.id, uid, limit = 30) }
                                    }
                                }
                                if (!YamiAppVisibilityTracker.isAppInForeground && conv.lastMessageText.isNotBlank()) {
                                    val (title, preview) = YamiBackgroundSyncHelper.buildPreview(conv, uid)
                                    YamiNotificationHelper.showIncomingMessageNotification(
                                        context = applicationContext,
                                        conversationId = conv.id,
                                        senderName = title,
                                        messagePreview = preview,
                                        unreadCount = conv.unreadCountFor(uid).coerceAtLeast(1),
                                    )
                                }
                            }
                        }
                        hasSeededMessages = true
                        YamiBackgroundSyncHelper.persistMessageTimes(applicationContext, uid, seenMessageTimes)
                        return@collect
                    }

                    var changed = false
                    convs.forEach { conv ->
                        val isBlocked = conv.isBlockedDirectPeer(uid, blockedUids) ||
                            (conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId in blockedUids)
                        val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                        val prev = seenMessageTimes[conv.id] ?: 0L
                        if (msgTime > prev) {
                            seenMessageTimes[conv.id] = msgTime
                            changed = true
                            val fromOther = conv.lastMessageSenderId.isNotBlank() &&
                                conv.lastMessageSenderId != uid
                            if (!isBlocked && fromOther) {
                                // Pre-cache incoming message into Room immediately
                                if (!QuotaGuard.isFirestorePaused) {
                                    launch {
                                        runCatching { chatRepo.prefetchLatestMessages(conv.id, uid, limit = 30, force = true) }
                                    }
                                }
                                val shouldNotify = (!YamiAppVisibilityTracker.isAppInForeground ||
                                    YamiAppVisibilityTracker.openConversationId != conv.id) &&
                                    conv.lastMessageText.isNotBlank()
                                if (shouldNotify) {
                                    val (title, preview) = YamiBackgroundSyncHelper.buildPreview(conv, uid)
                                    YamiNotificationHelper.showIncomingMessageNotification(
                                        context = applicationContext,
                                        conversationId = conv.id,
                                        senderName = title,
                                        messagePreview = preview,
                                        unreadCount = conv.unreadCountFor(uid).coerceAtLeast(1),
                                    )
                                }
                            }
                        }
                    }
                    if (changed) {
                        YamiBackgroundSyncHelper.persistMessageTimes(applicationContext, uid, seenMessageTimes)
                    }
                }
            }

            launch {
                combine(
                    socialRepo.observeMyCalls(uid).catch { },
                    blockedFlow,
                ) { calls, blockedList ->
                    calls to blockedList.toSet()
                }.collect { (calls, blockedUids) ->
                    val now = System.currentTimeMillis()
                    val incoming = calls.firstOrNull { call ->
                        !call.isGroupCall &&
                            call.parsedStatus == CallStatus.RINGING &&
                            call.calleeUid == uid &&
                            call.callerUid !in blockedUids &&
                            (now - (call.createdAt?.toDate()?.time ?: now)) < 90_000L
                    }
                    if (incoming != null) {
                        if (activeNotifiedCallId != incoming.id && !YamiAppVisibilityTracker.isAppInForeground) {
                            activeNotifiedCallId = incoming.id
                            YamiNotificationHelper.showIncomingCallNotification(
                                context = applicationContext,
                                call = incoming,
                            )
                            runCatching {
                                val callIntent = Intent(applicationContext, IncomingCallActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(YamiNotificationHelper.EXTRA_CALL_ID, incoming.id)
                                    putExtra(YamiNotificationHelper.EXTRA_CALLER_NAME, incoming.callerName)
                                    putExtra(YamiNotificationHelper.EXTRA_CALL_TYPE, incoming.callType)
                                    putExtra(YamiNotificationHelper.EXTRA_IS_GROUP_CALL, incoming.isGroupCall)
                                }
                                startActivity(callIntent)
                            }
                        }
                    } else {
                        activeNotifiedCallId?.let { oldCallId ->
                            YamiNotificationHelper.cancelCallNotification(applicationContext, oldCallId)
                        }
                        activeNotifiedCallId = null
                    }
                }
            }

            launch {
                combine(
                    chatRepo.observeFriendRequests(uid).catch { },
                    blockedFlow,
                ) { requests, blockedList ->
                    requests to blockedList.toSet()
                }.collect { (requests, blockedUids) ->
                    val incomingPending = requests.filter {
                        it.parsedStatus == FriendRequestStatus.PENDING &&
                            it.toUid == uid &&
                            it.fromUid !in blockedUids
                    }
                    if (!hasSeededFriends) {
                        seenPendingFriendIds.addAll(incomingPending.map { it.id })
                        hasSeededFriends = true
                        YamiBackgroundSyncHelper.persistFriendIds(applicationContext, uid, seenPendingFriendIds)
                        return@collect
                    }
                    var friendChanged = false
                    incomingPending.forEach { req ->
                        if (seenPendingFriendIds.add(req.id)) {
                            friendChanged = true
                            if (!YamiAppVisibilityTracker.isAppInForeground) {
                                YamiNotificationHelper.showFriendInviteNotification(
                                    context = applicationContext,
                                    requestId = req.id,
                                    fromName = req.fromName,
                                    fromHandle = req.fromHandle,
                                )
                            }
                        }
                    }
                    if (friendChanged) {
                        YamiBackgroundSyncHelper.persistFriendIds(applicationContext, uid, seenPendingFriendIds)
                    }
                }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (Firebase.auth.currentUser != null) {
            YamiNotificationHelper.scheduleBackgroundSyncWatchdog(applicationContext, 1_500L)
            start(applicationContext)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        smartPulseScanner.stop()
        monitorJob?.cancel()
        serviceScope.cancel()
    }

    companion object {
        fun start(context: Context) {
            if (Firebase.auth.currentUser == null) return
            val intent = Intent(context.applicationContext, YamiBackgroundSyncService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            YamiNotificationHelper.cancelBackgroundSyncWatchdog(context.applicationContext)
            val intent = Intent(context.applicationContext, YamiBackgroundSyncService::class.java)
            runCatching {
                context.applicationContext.stopService(intent)
            }
        }
    }
}
