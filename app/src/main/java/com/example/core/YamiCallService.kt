package com.example.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class YamiCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HANGUP_CALL -> {
                onHangupRequested?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_CALL -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            stopSelf()
            return START_NOT_STICKY
        }

        val callerName = intent?.getStringExtra(EXTRA_CALLER_NAME).orEmpty().ifBlank { "Appel Yami" }
        val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT).orEmpty().ifBlank { "Appel en cours" }
        val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) == true

        val notif = buildNotification(callerName, statusText, isVideo)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasCam = isVideo && ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
                val fgType = if (hasCam) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(ONGOING_CALL_NOTIFICATION_ID, notif, fgType)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ONGOING_CALL_NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(ONGOING_CALL_NOTIFICATION_ID, notif)
            }
        }.isSuccess

        if (!started) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(
        callerName: String,
        statusText: String,
        isVideo: Boolean,
    ): Notification {
        ensureOngoingCallChannel(this)

        val returnIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val returnPi = PendingIntent.getActivity(
            this,
            ONGOING_CALL_NOTIFICATION_ID,
            returnIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val hangupIntent = Intent(this, YamiCallService::class.java).apply {
            action = ACTION_HANGUP_CALL
        }
        val hangupPi = PendingIntent.getService(
            this,
            ONGOING_CALL_NOTIFICATION_ID + 1,
            hangupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val mediaLabel = if (isVideo) "Appel vidéo • $statusText" else "Appel audio • $statusText"
        return NotificationCompat.Builder(this, CHANNEL_ONGOING_CALL)
            .setSmallIcon(R.drawable.ic_stat_yami_logo)
            .setContentTitle(callerName)
            .setContentText(mediaLabel)
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(returnPi)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Raccrocher",
                hangupPi,
            )
            .build()
    }

    companion object {
        const val CHANNEL_ONGOING_CALL = "yami_ongoing_call"
        const val ONGOING_CALL_NOTIFICATION_ID = 9003

        const val ACTION_START_OR_UPDATE = "com.example.ACTION_START_OR_UPDATE_CALL"
        const val ACTION_HANGUP_CALL = "com.example.ACTION_HANGUP_CALL"
        const val ACTION_STOP_CALL = "com.example.ACTION_STOP_CALL"

        const val EXTRA_CALLER_NAME = "extra_ongoing_caller_name"
        const val EXTRA_STATUS_TEXT = "extra_ongoing_status_text"
        const val EXTRA_IS_VIDEO = "extra_ongoing_is_video"

        @Volatile
        var onHangupRequested: (() -> Unit)? = null

        fun ensureOngoingCallChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ONGOING_CALL) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ONGOING_CALL,
                        "Appel Yami en cours",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = "Affiche les contrôles rapides pendant un appel actif"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        fun startOrUpdate(
            context: Context,
            callerName: String,
            statusText: String,
            isVideo: Boolean,
        ) {
            val appCtx = context.applicationContext
            val hasMic = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return
            val intent = Intent(appCtx, YamiCallService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_STATUS_TEXT, statusText)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, YamiCallService::class.java))
            }
        }
    }
}
