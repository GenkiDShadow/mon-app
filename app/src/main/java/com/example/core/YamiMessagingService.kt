package com.example.core

import android.content.Context
import android.util.Log
import com.example.data.ChatRepository
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "YamiMessagingService"
private const val PREFS_FCM = "yami_fcm_prefs"
private const val KEY_FCM_TOKEN = "fcm_token"

class YamiMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        saveTokenLocally(applicationContext, token)
        if (Firebase.auth.currentUser != null) {
            serviceScope.launch {
                runCatching {
                    ChatRepository(applicationContext).registerFcmToken(token)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to sync new FCM token: ${err.message}")
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val currentUid = Firebase.auth.currentUser?.uid ?: return
        val data = message.data
        if (data.isEmpty()) return

        val chatRepo = ChatRepository(applicationContext)
        val blockedUids = runBlocking {
            withTimeoutOrNull(4_000L) {
                runCatching { chatRepo.getBlockedUidsOnce(currentUid) }.getOrDefault(emptySet())
            }.orEmpty()
        }

        when (data["type"]?.lowercase()) {
            "message" -> {
                val convId = data["conversationId"]?.takeIf { it.isNotBlank() } ?: return
                val senderUid = data["senderId"].orEmpty()
                if (senderUid == currentUid || senderUid in blockedUids) return

                val senderName = data["senderName"].orEmpty().ifBlank { "Nouveau message" }
                val messageText = data["text"].orEmpty().ifBlank {
                    data["preview"].orEmpty().ifBlank {
                        message.notification?.body ?: "Message reçu"
                    }
                }
                val messageId = data["messageId"]?.takeIf { it.isNotBlank() }
                val createdAtMs = data["createdAtMs"]?.toLongOrNull() ?: System.currentTimeMillis()
                val unreadHint = data["unreadCount"]?.toIntOrNull()?.coerceAtLeast(1)

                // Immediately cache into Room & refresh from Firestore so the message is already
                // visible inside the conversation when the user opens it (even if app was closed).
                runBlocking {
                    withTimeoutOrNull(7_000L) {
                        runCatching {
                            chatRepo.cacheIncomingFcmMessage(
                                ownerUid = currentUid,
                                conversationId = convId,
                                messageId = messageId,
                                senderId = senderUid,
                                senderName = senderName,
                                text = messageText,
                                createdAtMs = createdAtMs,
                                unreadCountHint = unreadHint,
                            )
                        }
                        runCatching {
                            chatRepo.prefetchLatestMessages(convId, currentUid, limit = 30)
                        }
                    }
                }
                YamiBackgroundSyncHelper.markConversationMessageSeen(
                    applicationContext,
                    currentUid,
                    convId,
                    createdAtMs,
                )

                val totalUnread = data["totalUnread"]?.toIntOrNull()
                    ?: runBlocking {
                        withTimeoutOrNull(2_000L) {
                            chatRepo.getCachedTotalUnread(currentUid, blockedUids)
                        }
                    }
                    ?: unreadHint
                    ?: 1
                YamiNotificationHelper.updateLauncherBadgeCount(applicationContext, totalUnread)

                val isViewingThisChat = YamiAppVisibilityTracker.isAppInForeground &&
                    YamiAppVisibilityTracker.openConversationId == convId
                if (isViewingThisChat) return

                val title = data["conversationTitle"]?.takeIf { it.isNotBlank() } ?: senderName
                val preview = if (title != senderName && senderName.isNotBlank()) {
                    "$senderName : $messageText"
                } else {
                    messageText
                }
                YamiNotificationHelper.showIncomingMessageNotification(
                    context = applicationContext,
                    conversationId = convId,
                    senderName = title,
                    messagePreview = preview,
                    unreadCount = unreadHint ?: 1,
                )
            }

            "call" -> {
                val callId = data["callId"]?.takeIf { it.isNotBlank() } ?: return
                val callerUid = data["callerUid"].orEmpty()
                if (callerUid == currentUid || callerUid in blockedUids) return
                val call = CallSession(
                    id = callId,
                    callerUid = callerUid,
                    callerName = data["callerName"].orEmpty().ifBlank { "Contact Yami" },
                    calleeUid = currentUid,
                    conversationId = data["conversationId"].orEmpty(),
                    isGroupCall = data["isGroupCall"] == "true",
                    callType = CallType.fromRaw(data["callType"]).name,
                    status = CallStatus.RINGING.name,
                )
                if (!YamiAppVisibilityTracker.isAppInForeground) {
                    YamiNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        call = call,
                    )
                    YamiBackgroundSyncService.start(applicationContext)
                }
            }

            "friend_request" -> {
                val requestId = data["requestId"]?.takeIf { it.isNotBlank() } ?: return
                val fromUid = data["fromUid"].orEmpty()
                if (fromUid in blockedUids) return
                val fromName = data["fromName"].orEmpty().ifBlank { "Nouveau contact" }
                val fromHandle = data["fromHandle"].orEmpty()
                if (!YamiAppVisibilityTracker.isAppInForeground) {
                    YamiNotificationHelper.showFriendInviteNotification(
                        context = applicationContext,
                        requestId = requestId,
                        fromName = fromName,
                        fromHandle = fromHandle,
                    )
                }
            }
        }
    }

    companion object {
        fun getCachedToken(context: Context): String? =
            context.applicationContext
                .getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
                .getString(KEY_FCM_TOKEN, null)

        private fun saveTokenLocally(context: Context, token: String) {
            context.applicationContext
                .getSharedPreferences(PREFS_FCM, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FCM_TOKEN, token)
                .apply()
        }

        suspend fun syncCurrentToken(context: Context) {
            if (Firebase.auth.currentUser == null) return
            val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: return
            saveTokenLocally(context, token)
            runCatching {
                ChatRepository(context.applicationContext).registerFcmToken(token)
            }
        }

        suspend fun unregisterCurrentToken(context: Context) {
            val token = getCachedToken(context)
                ?: runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            if (!token.isNullOrBlank() && Firebase.auth.currentUser != null) {
                runCatching {
                    ChatRepository(context.applicationContext).removeFcmToken(token)
                }
            }
        }
    }
}
