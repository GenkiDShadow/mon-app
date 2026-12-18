package com.example.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CallSoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private var ringJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    private var ringtone: Ringtone? = null

    fun startRinging(
        scope: CoroutineScope,
        isIncoming: Boolean,
        playTone: Boolean,
        vibrate: Boolean,
    ) {
        stopRinging()
        if (!playTone && !vibrate) return

        ringJob = scope.launch(Dispatchers.Main) {
            if (playTone && isIncoming) {
                ringtone = runCatching {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    RingtoneManager.getRingtone(appContext, uri)?.apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            isLooping = true
                        }
                        audioAttributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        play()
                    }
                }.getOrNull()
            }

            if (playTone && ringtone == null) {
                toneGenerator = try {
                    val stream = if (isIncoming) AudioManager.STREAM_RING else AudioManager.STREAM_VOICE_CALL
                    ToneGenerator(stream, if (isIncoming) 95 else 65)
                } catch (_: Exception) {
                    null
                }
            }

            while (isActive) {
                if (playTone) {
                    val rt = ringtone
                    if (rt != null) {
                        if (!rt.isPlaying) {
                            runCatching { rt.play() }
                        }
                    } else {
                        try {
                            val tone = ToneGenerator.TONE_SUP_RINGTONE
                            toneGenerator?.startTone(tone, 1100)
                        } catch (_: Exception) {
                        }
                    }
                }
                if (vibrate && isIncoming) {
                    triggerShortVibration()
                }
                delay(if (isIncoming) 1800L else 2600L)
            }
        }
    }

    fun stopRinging() {
        ringJob?.cancel()
        ringJob = null
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    private fun triggerShortVibration() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(320L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(320L)
                }
            }
        } catch (_: Exception) {
        }
    }
}
