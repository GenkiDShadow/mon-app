package com.example.core

import android.content.Context
import android.util.Log
import com.example.data.ChatRepository
import com.example.model.Conversation
import com.example.model.FriendRequestStatus
import com.example.model.computeTotalUnreadCount
import com.example.model.isBlockedDirectPeer
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

object YamiBackgroundSyncHelper {
    private const val TAG = "YamiBgSyncHelper"
    private const val PREFS_NAME = "yami_bg_sync_prefs"
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    fun loadPersistedMessageTimes(context: Context, uid: String): MutableMap<String, Long> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("msg_times_$uid", "").orEmpty()
        val result = mutableMapOf<String, Long>()
        if (raw.isBlank()) return result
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

    fun persistMessageTimes(context: Context, uid: String, map: Map<String, Long>) {
        val serialized = map.entries.joinToString("\n") { "${it.key}=${it.value}" }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("msg_times_$uid", serialized)
            .apply()
    }

    fun markConversationMessageSeen(
        context: Context,
        uid: String,
        conversationId: String,
        timestampMs: Long,
    ) {
        if (uid.isBlank() || conversationId.isBlank() || timestampMs <= 0L) return
        val current = loadPersistedMessageTimes(context, uid)
        val prev = current[conversationId] ?: 0L
        if (timestampMs > prev) {
            current[conversationId] = timestampMs
            persistMessageTimes(context, uid, current)
        }
    }

    fun loadPersistedFriendIds(context: Context, uid: String): MutableSet<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet("friend_ids_$uid", emptySet()).orEmpty().toMutableSet()
    }

    fun persistFriendIds(context: Context, uid: String, ids: Set<String>) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet("friend_ids_$uid", ids.toSet())
            .apply()
    }

    fun buildPreview(conv: Conversation, uid: String): Pair<String, String> {
        val title = conv.displayTitleFor(uid)
        val preview = if (conv.lastMessageSenderName.isNotBlank() && conv.lastMessageSenderName != title) {
            "${conv.lastMessageSenderName} : ${conv.lastMessageText}"
        } else {
            conv.lastMessageText
        }
        return title to preview
    }

    /**
     * One-shot background synchronization safe to call from BroadcastReceivers / alarms even when
     * Android 12+ blocks starting a foreground service while the app is closed.
     * Fetches conversations, caches latest unread messages in Room so they are instantly visible
     * when opened, posts grouped notifications for newly received messages, and updates the
     * launcher icon badge (capped visually at "500+").
     */
    suspend fun runOneShotSync(context: Context, uid: String): Boolean {
        if (uid.isBlank() || QuotaGuard.isFirestorePaused) return false
        val appContext = context.applicationContext
        var foundNewActivity = false
        runCatching {
            val chatRepo = ChatRepository(appContext)
            val blockedUids = chatRepo.getBlockedUidsOnce(uid)
            val convs = chatRepo.syncConversationsOnce(uid)
                .filter { it.parsedType != com.example.model.ConversationType.AI }
            if (convs.isEmpty()) {
                YamiNotificationHelper.updateLauncherBadgeCount(appContext, 0)
                return@runCatching
            }

            val totalUnread = computeTotalUnreadCount(convs, uid, blockedUids)
            YamiNotificationHelper.updateLauncherBadgeCount(appContext, totalUnread)

            val seenTimes = loadPersistedMessageTimes(appContext, uid)
            val hasSeeded = seenTimes.isNotEmpty()
            val nowMs = System.currentTimeMillis()
            var changed = false

            convs.forEach { conv ->
                val isBlocked = conv.isBlockedDirectPeer(uid, blockedUids) ||
                    (conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId in blockedUids)
                val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
                val prev = seenTimes[conv.id] ?: 0L
                val isNew = if (hasSeeded) {
                    msgTime > prev
                } else {
                    msgTime > 0L && (nowMs - msgTime) < ONE_DAY_MS && conv.unreadCountFor(uid) > 0
                }
                if (msgTime > prev) {
                    seenTimes[conv.id] = msgTime
                    changed = true
                }
                val fromOther = conv.lastMessageSenderId.isNotBlank() && conv.lastMessageSenderId != uid
                val hasUnread = conv.unreadCountFor(uid) > 0
                if (!isBlocked && isNew) {
                    // Always prefetch latest messages into Room so opening the chat is instant
                    if (fromOther || hasUnread) {
                        runCatching { chatRepo.prefetchLatestMessages(conv.id, uid, limit = 30) }
                    }
                    val shouldNotify = fromOther &&
                        hasUnread &&
                        conv.lastMessageText.isNotBlank() &&
                        (!YamiAppVisibilityTracker.isAppInForeground ||
                            YamiAppVisibilityTracker.openConversationId != conv.id)
                    if (shouldNotify) {
                        foundNewActivity = true
                        val (title, preview) = buildPreview(conv, uid)
                        YamiNotificationHelper.showIncomingMessageNotification(
                            context = appContext,
                            conversationId = conv.id,
                            senderName = title,
                            messagePreview = preview,
                            unreadCount = conv.unreadCountFor(uid).coerceAtLeast(1),
                        )
                    }
                }
            }
            if (changed) {
                persistMessageTimes(appContext, uid, seenTimes)
            }

            // Check pending friend invitations with a short timeout
            val requests = withTimeoutOrNull(5_000L) {
                chatRepo.observeFriendRequests(uid).firstOrNull()
            }.orEmpty()
            if (requests.isNotEmpty()) {
                val seenFriends = loadPersistedFriendIds(appContext, uid)
                val hasSeededFriends = seenFriends.isNotEmpty()
                val incomingPending = requests.filter {
                    it.parsedStatus == FriendRequestStatus.PENDING &&
                        it.toUid == uid &&
                        it.fromUid !in blockedUids
                }
                var friendsChanged = false
                incomingPending.forEach { req ->
                    if (seenFriends.add(req.id)) {
                        friendsChanged = true
                        if (hasSeededFriends && !YamiAppVisibilityTracker.isAppInForeground) {
                            foundNewActivity = true
                            YamiNotificationHelper.showFriendInviteNotification(
                                context = appContext,
                                requestId = req.id,
                                fromName = req.fromName,
                                fromHandle = req.fromHandle,
                            )
                        }
                    }
                }
                if (friendsChanged) {
                    persistFriendIds(appContext, uid, seenFriends)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "One-shot background sync failed: ${err.message}")
        }
        return foundNewActivity
    }
}
