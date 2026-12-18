package com.example.core

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.IncomingCallActivity
import com.example.R
import com.example.data.ChatRepository
import com.example.data.SocialAndCallRepository
import com.example.model.CallStatus
import com.example.model.FriendRequestStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class YamiBackgroundSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var monitoredUid: String? = null

    private val seenMessageTimes = mutableMapOf<String, Long>()
    private var hasSeededMessages = false

    private val seenPendingFriendIds = mutableSetOf<String>()
    private var hasSeededFriends = false

    private var activeNotifiedCallId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            YamiNotificationHelper.cancelBackgroundSyncWatchdog(applicationContext)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = YamiNotificationHelper.buildBackgroundServiceNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                YamiNotificationHelper.BG_SERVICE_NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(YamiNotificationHelper.BG_SERVICE_NOTIFICATION_ID, notif)
        }

        YamiNotificationHelper.scheduleBackgroundSyncWatchdog(applicationContext)

        if (monitoredUid != uid || monitorJob?.isActive != true) {
            monitoredUid = uid
            startMonitoring(uid)
        }
        return START_STICKY
    }

    private fun startMonitoring(uid: String) {
        monitorJob?.cancel()
        seenMessageTimes.clear()
        seenMessageTimes.putAll(loadPersistedMessageTimes(uid))
        hasSeededMessages = seenMessageTimes.isNotEmpty()
        seenPendingFriendIds.clear()
        seenPendingFriendIds.addAll(loadPersistedFriendIds(uid))
        hasSeededFriends = seenPendingFriendIds.isNotEmpty()

        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val chatRepo = ChatRepository(db, Firebase.auth)
        val socialRepo = SocialAndCallRepository(db, Firebase.auth)

        monitorJob = serviceScope.launch {
            launch {
                chatRepo.observeConversations(uid)
                    .catch { }
                    .collect { convs ->
                        val totalUnread = convs.sumOf { it.unreadCountFor(uid).coerceAtLeast(0) }
                        YamiNotificationHelper.updateLauncherBadgeCount(applicationContext, totalUnread)

                        val nowMs = System.currentTimeMillis()
                        if (!hasSeededMessages) {
                            // First-ever seed on fresh install: notify recent unread messages from others
                            convs.forEach { conv ->
                                val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                                seenMessageTimes[conv.id] = msgTime
                                val fromOther = conv.lastMessageSenderId.isNotBlank() &&
                                    conv.lastMessageSenderId != uid
                                val isRecent = msgTime > 0L && (nowMs - msgTime) < 24L * 60L * 60L * 1000L
                                if (fromOther &&
                                    isRecent &&
                                    conv.unreadCountFor(uid) > 0 &&
                                    !YamiAppVisibilityTracker.isAppInForeground &&
                                    conv.lastMessageText.isNotBlank()
                                ) {
                                    val title = conv.displayTitleFor(uid)
                                    val preview = if (conv.lastMessageSenderName.isNotBlank() &&
                                        conv.lastMessageSenderName != title
                                    ) {
                                        "${conv.lastMessageSenderName} : ${conv.lastMessageText}"
                                    } else {
                                        conv.lastMessageText
                                    }
                                    YamiNotificationHelper.showIncomingMessageNotification(
                                        context = applicationContext,
                                        conversationId = conv.id,
                                        senderName = title,
                                        messagePreview = preview,
                                        unreadCount = conv.unreadCountFor(uid).coerceAtLeast(1),
                                    )
                                }
                            }
                            hasSeededMessages = true
                            persistMessageTimes(uid, seenMessageTimes)
                            return@collect
                        }

                        var changed = false
                        convs.forEach { conv ->
                            val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                            val prev = seenMessageTimes[conv.id] ?: 0L
                            if (msgTime > prev) {
                                seenMessageTimes[conv.id] = msgTime
                                changed = true
                                val fromOther = conv.lastMessageSenderId.isNotBlank() &&
                                    conv.lastMessageSenderId != uid
                                val shouldNotify = fromOther &&
                                    (!YamiAppVisibilityTracker.isAppInForeground ||
                                        YamiAppVisibilityTracker.openConversationId != conv.id) &&
                                    conv.lastMessageText.isNotBlank()
                                if (shouldNotify) {
                                    val title = conv.displayTitleFor(uid)
                                    val preview = if (conv.lastMessageSenderName.isNotBlank() &&
                                        conv.lastMessageSenderName != title
                                    ) {
                                        "${conv.lastMessageSenderName} : ${conv.lastMessageText}"
                                    } else {
                                        conv.lastMessageText
                                    }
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
                        if (changed) {
                            persistMessageTimes(uid, seenMessageTimes)
                        }
                    }
            }

            launch {
                socialRepo.observeMyCalls(uid)
                    .catch { }
                    .collect { calls ->
                        val now = System.currentTimeMillis()
                        val incoming = calls.firstOrNull { call ->
                            !call.isGroupCall &&
                                call.parsedStatus == CallStatus.RINGING &&
                                call.calleeUid == uid &&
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
                chatRepo.observeFriendRequests(uid)
                    .catch { }
                    .collect { requests ->
                        val incomingPending = requests.filter {
                            it.parsedStatus == FriendRequestStatus.PENDING && it.toUid == uid
                        }
                        if (!hasSeededFriends) {
                            seenPendingFriendIds.addAll(incomingPending.map { it.id })
                            hasSeededFriends = true
                            persistFriendIds(uid, seenPendingFriendIds)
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
                            persistFriendIds(uid, seenPendingFriendIds)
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

    private fun loadPersistedMessageTimes(uid: String): Map<String, Long> {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("msg_times_$uid", "").orEmpty()
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        raw.split("\n").forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val id = line.substring(0, idx)
                val ts = line.substring(idx + 1).toLongOrNull()
                if (id.isNotBlank() && ts != null) {
                    result[id] = ts
                }
            }
        }
        return result
    }

    private fun persistMessageTimes(uid: String, map: Map<String, Long>) {
        val serialized = map.entries.joinToString("\n") { "${it.key}=${it.value}" }
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("msg_times_$uid", serialized)
            .apply()
    }

    private fun loadPersistedFriendIds(uid: String): Set<String> {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet("friend_ids_$uid", emptySet()).orEmpty()
    }

    private fun persistFriendIds(uid: String, ids: Set<String>) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet("friend_ids_$uid", ids.toSet())
            .apply()
    }

    override fun onDestroy() {
        super.onDestroy()
        monitorJob?.cancel()
        serviceScope.cancel()
    }

    companion object {
        private const val PREFS_NAME = "yami_bg_sync_prefs"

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
