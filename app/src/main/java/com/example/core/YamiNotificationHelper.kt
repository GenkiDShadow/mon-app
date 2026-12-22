package com.example.core

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.IncomingCallActivity
import com.example.MainActivity
import com.example.R
import com.example.model.CallSession
import com.example.model.CallType
import com.example.model.MAX_UNREAD_BADGE_COUNT
import com.example.model.formatUnreadBadge

object YamiNotificationHelper {
    const val CHANNEL_ID = "yami_messages_v2"
    const val CHANNEL_CALLS = "yami_calls_v2"
    const val CHANNEL_FRIENDS = "yami_friends"
    const val CHANNEL_BG_SYNC = "yami_bg_sync"

    const val BG_SERVICE_NOTIFICATION_ID = 9001
    const val BADGE_SUMMARY_NOTIFICATION_ID = 9002
    const val GROUP_KEY_MESSAGES = "com.example.YAMI_MESSAGES_GROUP"

    const val EXTRA_CONVERSATION_ID = "extra_yami_conversation_id"
    const val EXTRA_ACCEPT_CALL_ID = "extra_yami_accept_call_id"
    const val EXTRA_CALL_ID = "extra_yami_call_id"
    const val EXTRA_CALLER_NAME = "extra_yami_caller_name"
    const val EXTRA_CALL_TYPE = "extra_yami_call_type"
    const val EXTRA_IS_GROUP_CALL = "extra_yami_is_group_call"

    const val KEY_TEXT_REPLY = "key_yami_text_reply"
    const val ACTION_DIRECT_REPLY = "com.example.ACTION_DIRECT_REPLY"
    const val ACTION_DECLINE_CALL = "com.example.ACTION_DECLINE_CALL"
    const val ACTION_ENSURE_BG_SYNC = "com.example.ACTION_ENSURE_BG_SYNC"

    private const val WATCHDOG_REQUEST_CODE = 9411
    private const val DEFAULT_WATCHDOG_MS = 12L * 60L * 1000L
    private const val YAMI_DARK_COLOR = 0xFF0A0E14.toInt()

    @Volatile
    private var cachedDarkLogo: Bitmap? = null

    private fun getDarkLogoBitmap(context: Context): Bitmap? {
        cachedDarkLogo?.let { if (!it.isRecycled) return it }
        return runCatching {
            BitmapFactory.decodeResource(context.applicationContext.resources, R.drawable.ic_yami_dark_logo)
        }.getOrNull()?.also { cachedDarkLogo = it }
    }

    private fun hasPostPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val msgSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val msgAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Messages Yami",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Notifications sonores des nouveaux messages et groupes Yami"
                    setShowBadge(true)
                    enableVibration(true)
                    setSound(msgSound, msgAttrs)
                }
                manager.createNotificationChannel(channel)
            }

            if (manager.getNotificationChannel(CHANNEL_CALLS) == null) {
                val ringSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val callsChannel = NotificationChannel(
                    CHANNEL_CALLS,
                    "Appels Yami",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Sonnerie et affichage plein écran pour les appels entrants"
                    setShowBadge(true)
                    enableVibration(true)
                    setSound(ringSound, ringAttrs)
                }
                manager.createNotificationChannel(callsChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_FRIENDS) == null) {
                val friendsChannel = NotificationChannel(
                    CHANNEL_FRIENDS,
                    "Invitations d'amis",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Alertes d'invitations et confirmations d'amis"
                    setShowBadge(true)
                    enableVibration(true)
                }
                manager.createNotificationChannel(friendsChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_BG_SYNC) == null) {
                val bgChannel = NotificationChannel(
                    CHANNEL_BG_SYNC,
                    "Réception en arrière-plan",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Maintient la réception des appels et messages Yami"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(bgChannel)
            }
        }
    }

    fun buildBackgroundServiceNotification(context: Context): Notification {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            BG_SERVICE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_BG_SYNC)
            .setSmallIcon(R.drawable.ic_stat_yami_logo)
            .setLargeIcon(getDarkLogoBitmap(context))
            .setColor(YAMI_DARK_COLOR)
            .setContentTitle("Yami actif en arrière-plan")
            .setContentText("Réception instantanée des messages et appels")
            .setOngoing(true)
            .setSilent(true)
            .setNumber(0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    fun showIncomingMessageNotification(
        context: Context,
        conversationId: String,
        senderName: String,
        messagePreview: String,
        unreadCount: Int = 1,
    ) {
        if (!hasPostPermission(context)) return
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Répondre...")
            .build()
        val replyIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            ("reply_$conversationId").hashCode(),
            replyIntent,
            replyFlags,
        )
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Répondre",
            replyPendingIntent,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val safeUnread = unreadCount.coerceAtLeast(1)
        val unreadLabel = formatUnreadBadge(safeUnread)
        val msgSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yami_logo)
            .setLargeIcon(getDarkLogoBitmap(context))
            .setColor(YAMI_DARK_COLOR)
            .setContentTitle(senderName.ifBlank { "Nouveau message" })
            .setContentText(messagePreview.ifBlank { "Message reçu" })
            .setNumber(safeUnread.coerceAtMost(MAX_UNREAD_BADGE_COUNT))
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setGroup(GROUP_KEY_MESSAGES)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setSound(msgSound)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(replyAction)
        if (safeUnread > MAX_UNREAD_BADGE_COUNT) {
            builder.setSubText("$unreadLabel non lus")
        }
        val notification = builder.build()

        runCatching {
            NotificationManagerCompat.from(context).notify(conversationId.hashCode(), notification)
        }
    }

    /**
     * Synchronizes the unread count (capped visually at "500+") on both the Android notification
     * summary badge (Android 8+) and OEM launcher badges (Samsung, Xiaomi/MIUI, Huawei/Honor,
     * Sony, HTC).
     */
    fun updateLauncherBadgeCount(context: Context, totalUnread: Int) {
        val safeCount = totalUnread.coerceAtLeast(0)
        val badgeInt = safeCount.coerceAtMost(MAX_UNREAD_BADGE_COUNT)
        val badgeLabel = formatUnreadBadge(safeCount)
        ensureChannel(context)

        val manager = NotificationManagerCompat.from(context)
        if (safeCount <= 0) {
            runCatching { manager.cancel(BADGE_SUMMARY_NOTIFICATION_ID) }
        } else if (hasPostPermission(context)) {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                BADGE_SUMMARY_NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val summaryBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_yami_logo)
                .setLargeIcon(getDarkLogoBitmap(context))
                .setColor(YAMI_DARK_COLOR)
                .setContentTitle("Yami")
                .setContentText(
                    if (safeCount == 1) "1 message non lu"
                    else "$badgeLabel messages non lus"
                )
                .setNumber(badgeInt)
                .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                .setGroup(GROUP_KEY_MESSAGES)
                .setGroupSummary(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setOngoing(false)
                .setAutoCancel(false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pi)
            if (safeCount > MAX_UNREAD_BADGE_COUNT) {
                summaryBuilder.setSubText(badgeLabel)
            }
            val summaryNotif = summaryBuilder.build()
            // Xiaomi / MIUI launcher badge via Notification.extraNotification reflection
            runCatching {
                val extraNotif = summaryNotif.javaClass.getDeclaredField("extraNotification").get(summaryNotif)
                extraNotif?.javaClass
                    ?.getDeclaredMethod("setMessageCount", Int::class.javaPrimitiveType)
                    ?.invoke(extraNotif, badgeInt)
            }
            runCatching {
                manager.notify(BADGE_SUMMARY_NOTIFICATION_ID, summaryNotif)
            }
        }

        // Standard OEM launcher badge broadcasts (no privileged permissions needed)
        val launcherComponent = runCatching {
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
        }.getOrNull()
        val activityClassName = launcherComponent?.className ?: "com.example.MainActivity"

        runCatching {
            val samsungIntent = Intent("android.intent.action.BADGE_COUNT_UPDATE").apply {
                putExtra("badge_count", badgeInt)
                putExtra("badge_count_package_name", context.packageName)
                putExtra("badge_count_class_name", activityClassName)
            }
            context.sendBroadcast(samsungIntent)
        }
        runCatching {
            val sonyIntent = Intent("com.sonyericsson.home.action.UPDATE_BADGE").apply {
                putExtra("com.sonyericsson.home.intent.extra.badge.ACTIVITY_NAME", activityClassName)
                putExtra("com.sonyericsson.home.intent.extra.badge.SHOW_MESSAGE", safeCount > 0)
                putExtra("com.sonyericsson.home.intent.extra.badge.MESSAGE", badgeLabel)
                putExtra("com.sonyericsson.home.intent.extra.badge.PACKAGE_NAME", context.packageName)
            }
            context.sendBroadcast(sonyIntent)
        }
        runCatching {
            val htcIntent = Intent("com.htc.launcher.action.UPDATE_SHORTCUT").apply {
                putExtra("packagename", context.packageName)
                putExtra("count", badgeInt)
            }
            context.sendBroadcast(htcIntent)
        }
        runCatching {
            val extras = Bundle().apply {
                putString("package", context.packageName)
                putString("class", activityClassName)
                putInt("badgenumber", badgeInt)
            }
            context.contentResolver.call(
                Uri.parse("content://com.huawei.android.launcher.settings/badge/"),
                "change_badge",
                null,
                extras,
            )
        }
    }

    fun scheduleBackgroundSyncWatchdog(context: Context, delayMs: Long = DEFAULT_WATCHDOG_MS) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context.applicationContext, YamiSyncRestartReceiver::class.java).apply {
            action = ACTION_ENSURE_BG_SYNC
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            WATCHDOG_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(1_500L)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }
    }

    fun cancelBackgroundSyncWatchdog(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context.applicationContext, YamiSyncRestartReceiver::class.java).apply {
            action = ACTION_ENSURE_BG_SYNC
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            WATCHDOG_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
        }
    }

    fun cancelMessageNotification(context: Context, conversationId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(conversationId.hashCode())
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        call: CallSession,
    ) {
        if (!hasPostPermission(context)) return
        ensureChannel(context)

        val callerName = call.callerName.ifBlank { "Contact Yami" }
        val isVideo = call.parsedCallType == CallType.VIDEO

        val fullScreenIntent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, call.id)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALL_TYPE, call.callType)
            putExtra(EXTRA_IS_GROUP_CALL, call.isGroupCall)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            ("call_fs_${call.id}").hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ACCEPT_CALL_ID, call.id)
        }
        val acceptPi = PendingIntent.getActivity(
            context,
            ("call_acc_${call.id}").hashCode(),
            acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val declineIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, call.id)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            ("call_dec_${call.id}").hashCode(),
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val ringSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val notif = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_yami_logo)
            .setLargeIcon(getDarkLogoBitmap(context))
            .setColor(YAMI_DARK_COLOR)
            .setContentTitle(callerName)
            .setContentText(if (isVideo) "Appel vidéo entrant Yami" else "Appel vocal entrant Yami")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setSound(ringSound)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(android.R.drawable.ic_menu_call, "Décrocher", acceptPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Refuser", declinePi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(("call_${call.id}").hashCode(), notif)
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(("call_$callId").hashCode())
        }
    }

    fun showFriendInviteNotification(
        context: Context,
        requestId: String,
        fromName: String,
        fromHandle: String,
    ) {
        if (!hasPostPermission(context)) return
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            ("friend_$requestId").hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_FRIENDS)
            .setSmallIcon(R.drawable.ic_stat_yami_logo)
            .setLargeIcon(getDarkLogoBitmap(context))
            .setColor(YAMI_DARK_COLOR)
            .setContentTitle("Nouvelle invitation d'ami")
            .setContentText("$fromName ($fromHandle) souhaite vous ajouter")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(("friend_$requestId").hashCode(), notif)
        }
    }
}
