package com.example.core

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

data class RecordedVoiceNote(
    val fileName: String,
    val sizeBytes: Long,
    val audioBase64: String,
    val durationMs: Long,
)

class VoiceAudioEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var segmentStartMs: Long = 0L
    private var accumulatedRecordMs: Long = 0L

    private val _isRecordingPaused = MutableStateFlow(false)
    val isRecordingPaused: StateFlow<Boolean> = _isRecordingPaused.asStateFlow()

    private var player: MediaPlayer? = null
    private val savedPositionsMs = mutableMapOf<String, Long>()
    private val _savedPositionsByMessage = MutableStateFlow<Map<String, Long>>(emptyMap())
    val savedPositionsByMessage: StateFlow<Map<String, Long>> = _savedPositionsByMessage.asStateFlow()

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    private val _isPlaybackPaused = MutableStateFlow(false)
    val isPlaybackPaused: StateFlow<Boolean> = _isPlaybackPaused.asStateFlow()

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _playbackDurationMs = MutableStateFlow(0L)
    val playbackDurationMs: StateFlow<Long> = _playbackDurationMs.asStateFlow()

    fun startRecording(): Boolean {
        stopRecordingInternal(deleteFile = true)
        val outFile = File(appContext.cacheDir, "yami_voice_${System.currentTimeMillis()}.m4a")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(20_000)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioChannels(1)
            mr.setMaxDuration(90_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            recordingFile = outFile
            accumulatedRecordMs = 0L
            segmentStartMs = System.currentTimeMillis()
            _isRecordingPaused.value = false
            true
        } catch (_: Exception) {
            outFile.delete()
            recorder = null
            recordingFile = null
            accumulatedRecordMs = 0L
            _isRecordingPaused.value = false
            false
        }
    }

    fun pauseRecording(): Boolean {
        val mr = recorder ?: return false
        if (_isRecordingPaused.value) return true
        return try {
            mr.pause()
            accumulatedRecordMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
            _isRecordingPaused.value = true
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resumeRecording(): Boolean {
        val mr = recorder ?: return false
        if (!_isRecordingPaused.value) return true
        return try {
            mr.resume()
            segmentStartMs = System.currentTimeMillis()
            _isRecordingPaused.value = false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun currentRecordingDurationMs(): Long {
        if (recorder == null) return 0L
        return if (_isRecordingPaused.value) {
            accumulatedRecordMs
        } else {
            accumulatedRecordMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
    }

    fun stopAndEncode(): RecordedVoiceNote? {
        val file = recordingFile
        val elapsedMs = currentRecordingDurationMs().coerceIn(500L, 90_000L)
        stopRecordingInternal(deleteFile = false)
        if (file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            return null
        }
        return try {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > 350_000) {
                null
            } else {
                RecordedVoiceNote(
                    fileName = file.name,
                    sizeBytes = bytes.size.toLong(),
                    audioBase64 = encoded,
                    durationMs = elapsedMs,
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            file.delete()
        }
    }

    fun cancelRecording() {
        stopRecordingInternal(deleteFile = true)
    }

    private fun stopRecordingInternal(deleteFile: Boolean) {
        try {
            if (_isRecordingPaused.value) {
                recorder?.resume()
            }
        } catch (_: Exception) {
        }
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        _isRecordingPaused.value = false
        accumulatedRecordMs = 0L
        segmentStartMs = 0L
        if (deleteFile) {
            recordingFile?.delete()
        }
        recordingFile = null
    }

    fun togglePlayback(messageId: String, audioBase64: String) {
        if (_playingMessageId.value == messageId && player != null) {
            pauseOrResumePlayback()
            return
        }
        // Preserve paused/playing position of any previous message before switching
        saveCurrentActivePosition()
        stopPlayback(clearSavedPosition = false)

        val tempFile = File(appContext.cacheDir, "yami_play_${messageId.take(24)}.m4a")
        try {
            val decoded = Base64.decode(audioBase64, Base64.DEFAULT)
            FileOutputStream(tempFile).use { it.write(decoded) }
            val savedStartMs = savedPositionsMs[messageId]?.coerceAtLeast(0L) ?: 0L
            val mp = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener {
                    savedPositionsMs.remove(messageId)
                    _savedPositionsByMessage.value = savedPositionsMs.toMap()
                    stopPlayback(clearSavedPosition = true)
                    tempFile.delete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback(clearSavedPosition = false)
                    tempFile.delete()
                    true
                }
                prepare()
                val totalDur = duration.toLong().coerceAtLeast(0L)
                val seekTarget = if (savedStartMs > 0L && (totalDur <= 0L || savedStartMs < totalDur - 250L)) {
                    savedStartMs.toInt()
                } else {
                    0
                }
                if (seekTarget > 0) {
                    seekTo(seekTarget)
                }
                start()
            }
            player = mp
            _playingMessageId.value = messageId
            _isPlaybackPaused.value = false
            val totalDur = mp.duration.toLong().coerceAtLeast(0L)
            _playbackDurationMs.value = totalDur
            _playbackPositionMs.value = if (savedStartMs > 0L && (totalDur <= 0L || savedStartMs < totalDur - 250L)) {
                savedStartMs
            } else {
                0L
            }
        } catch (_: Exception) {
            tempFile.delete()
            stopPlayback(clearSavedPosition = false)
        }
    }

    fun pauseOrResumePlayback() {
        val mp = player ?: return
        val currentId = _playingMessageId.value ?: return
        try {
            if (mp.isPlaying) {
                val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
                mp.pause()
                savedPositionsMs[currentId] = pos
                _savedPositionsByMessage.value = savedPositionsMs.toMap()
                _playbackPositionMs.value = pos
                _isPlaybackPaused.value = true
            } else {
                val resumePos = savedPositionsMs[currentId] ?: _playbackPositionMs.value
                val totalDur = mp.duration.toLong().coerceAtLeast(0L)
                if (resumePos > 0L && (totalDur <= 0L || resumePos < totalDur - 200L)) {
                    mp.seekTo(resumePos.toInt())
                }
                mp.start()
                _isPlaybackPaused.value = false
            }
        } catch (_: Exception) {
            stopPlayback(clearSavedPosition = false)
        }
    }

    fun seekPlayback(messageId: String, positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        savedPositionsMs[messageId] = safePos
        _savedPositionsByMessage.value = savedPositionsMs.toMap()
        val mp = player ?: return
        if (_playingMessageId.value != messageId) return
        try {
            val maxDur = mp.duration.coerceAtLeast(0)
            val target = safePos.toInt().coerceIn(0, maxDur)
            mp.seekTo(target)
            savedPositionsMs[messageId] = target.toLong()
            _savedPositionsByMessage.value = savedPositionsMs.toMap()
            _playbackPositionMs.value = target.toLong()
        } catch (_: Exception) {
        }
    }

    fun refreshPlaybackProgress() {
        val mp = player ?: return
        val currentId = _playingMessageId.value ?: return
        try {
            if (mp.isPlaying) {
                val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
                _playbackPositionMs.value = pos
                savedPositionsMs[currentId] = pos
                val dur = mp.duration.toLong().coerceAtLeast(0L)
                if (dur > 0L) _playbackDurationMs.value = dur
            }
        } catch (_: Exception) {
        }
    }

    private fun saveCurrentActivePosition() {
        val currentId = _playingMessageId.value ?: return
        val mp = player ?: return
        runCatching {
            val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
            val dur = mp.duration.toLong().coerceAtLeast(0L)
            if (pos > 0L && (dur <= 0L || pos < dur - 200L)) {
                savedPositionsMs[currentId] = pos
                _savedPositionsByMessage.value = savedPositionsMs.toMap()
            }
        }
    }

    fun stopPlayback(clearSavedPosition: Boolean = false) {
        val activeId = _playingMessageId.value
        if (clearSavedPosition && activeId != null) {
            savedPositionsMs.remove(activeId)
            _savedPositionsByMessage.value = savedPositionsMs.toMap()
        }
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        _playingMessageId.value = null
        _isPlaybackPaused.value = false
        _playbackPositionMs.value = 0L
        _playbackDurationMs.value = 0L
    }

    fun release() {
        cancelRecording()
        stopPlayback(clearSavedPosition = false)
    }
}
