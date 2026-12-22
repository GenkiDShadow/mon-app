package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

object LudoSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SAMPLE_RATE = 22050

    fun playDiceRoll(muted: Boolean = false) {
        if (muted) return
        scope.launch {
            playTone(freqHz = 340.0, durationMs = 36, gain = 0.25)
            delay(48)
            playTone(freqHz = 460.0, durationMs = 36, gain = 0.28)
            delay(48)
            playTone(freqHz = 590.0, durationMs = 45, gain = 0.32)
        }
    }

    fun playTokenStep(stepNumber: Int = 1, muted: Boolean = false) {
        if (muted) return
        scope.launch {
            val baseFreq = 520.0 + (stepNumber.coerceIn(0, 6) * 35.0)
            playTone(freqHz = baseFreq, durationMs = 45, gain = 0.26)
        }
    }

    fun playBonusSix(muted: Boolean = false) {
        if (muted) return
        scope.launch {
            playTone(freqHz = 587.33, durationMs = 60, gain = 0.34)
            delay(50)
            playTone(freqHz = 783.99, durationMs = 65, gain = 0.36)
            delay(50)
            playTone(freqHz = 1046.50, durationMs = 110, gain = 0.38)
        }
    }

    fun playCapture(muted: Boolean = false) {
        if (muted) return
        scope.launch {
            playTone(freqHz = 740.0, durationMs = 65, gain = 0.36)
            delay(55)
            playTone(freqHz = 493.88, durationMs = 75, gain = 0.38)
            delay(60)
            playTone(freqHz = 261.63, durationMs = 145, gain = 0.40)
        }
    }

    fun playGoal(muted: Boolean = false) {
        if (muted) return
        scope.launch {
            playTone(freqHz = 523.25, durationMs = 70, gain = 0.30)
            delay(65)
            playTone(freqHz = 659.25, durationMs = 70, gain = 0.32)
            delay(65)
            playTone(freqHz = 783.99, durationMs = 110, gain = 0.36)
        }
    }

    fun playVictory(muted: Boolean = false) {
        if (muted) return
        scope.launch {
            val notes = listOf(523.25 to 90, 659.25 to 90, 783.99 to 90, 1046.50 to 210)
            notes.forEach { (freq, dur) ->
                playTone(freqHz = freq, durationMs = dur, gain = 0.38)
                delay(dur.toLong())
            }
        }
    }

    private fun playTone(freqHz: Double, durationMs: Int, gain: Double) {
        runCatching {
            val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
            val samples = ShortArray(count)
            val fadeSamples = min(count / 4, (SAMPLE_RATE * 8) / 1000).coerceAtLeast(1)
            for (i in 0 until count) {
                val env = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples
                    i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                    else -> 1.0
                }
                val sample = sin(2.0 * PI * i * freqHz / SAMPLE_RATE) * gain * env
                samples[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()

            try {
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 20L)
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }
}
