package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.R
import com.example.data.ChatRepository
import com.example.data.SocialAndCallRepository
import com.example.model.CallStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val auth = Firebase.auth
                val user = auth.currentUser

                when (action) {
                    YamiNotificationHelper.ACTION_DIRECT_REPLY -> {
                        val convId = intent.getStringExtra(YamiNotificationHelper.EXTRA_CONVERSATION_ID)
                            ?.takeIf { it.isNotBlank() }
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(YamiNotificationHelper.KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                        if (user != null && convId != null && !replyText.isNullOrBlank()) {
                            val senderName = user.displayName?.takeIf { it.isNotBlank() }
                                ?: user.email?.substringBefore("@")
                                ?: "Moi"
                            val repo = ChatRepository(appContext)
                            repo.sendUserMessage(
                                conversationId = convId,
                                senderName = senderName,
                                text = replyText,
                            )
                            repo.markConversationRead(convId)
                            YamiNotificationHelper.cancelMessageNotification(appContext, convId)
                            val blocked = repo.getBlockedUidsOnce(user.uid)
                            val convs = repo.syncConversationsOnce(user.uid)
                            val totalUnread = com.example.model.computeTotalUnreadCount(convs, user.uid, blocked)
                            YamiNotificationHelper.updateLauncherBadgeCount(appContext, totalUnread)
                        }
                    }

                    YamiNotificationHelper.ACTION_DECLINE_CALL -> {
                        val callId = intent.getStringExtra(YamiNotificationHelper.EXTRA_CALL_ID)
                            ?.takeIf { it.isNotBlank() }
                        if (callId != null) {
                            YamiNotificationHelper.cancelCallNotification(appContext, callId)
                            if (user != null) {
                                SocialAndCallRepository(db, auth)
                                    .updateCallStatus(callId, CallStatus.DECLINED)
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
