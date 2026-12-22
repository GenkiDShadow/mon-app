package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class YamiSyncRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != "com.htc.intent.action.QUICKBOOT_POWERON" &&
            action != YamiNotificationHelper.ACTION_ENSURE_BG_SYNC
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val user = Firebase.auth.currentUser
                val bgEnabled = runCatching {
                    SettingsPreferences(appContext).settingsFlow.first().backgroundSyncEnabled
                }.getOrDefault(true)

                if (user != null && bgEnabled) {
                    // Always run a one-shot sync into Room + notifications + badge even if
                    // Android 12+ blocks starting the foreground service while closed.
                    YamiBackgroundSyncHelper.runOneShotSync(appContext, user.uid)
                    YamiBackgroundSyncService.start(appContext)
                    YamiNotificationHelper.scheduleBackgroundSyncWatchdog(appContext)
                } else {
                    YamiNotificationHelper.cancelBackgroundSyncWatchdog(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
