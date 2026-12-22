package com.example.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Smart 10-second polling scanner that complements real-time Firestore listeners.
 *
 * It scans pending messages, notifications, and calls every [intervalMs] (default 10s)
 * and automatically stops itself once [maxIdleCycles] consecutive scans find no new
 * notifications or activity (or when [isPaused] returns true), protecting both battery
 * and Firestore quota. Calling [wake] restarts the pulse immediately on new activity.
 */
class YamiSmartPulseScanner(
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val maxIdleCycles: Int = DEFAULT_MAX_IDLE_CYCLES,
    private val isPaused: () -> Boolean = { QuotaGuard.isFirestorePaused },
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val scanBlock: suspend () -> Boolean,
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _consecutiveIdleCycles = MutableStateFlow(0)
    val consecutiveIdleCycles: StateFlow<Int> = _consecutiveIdleCycles.asStateFlow()

    private val _totalCycles = MutableStateFlow(0)
    val totalCycles: StateFlow<Int> = _totalCycles.asStateFlow()

    private var scanJob: Job? = null

    fun wake(scope: CoroutineScope) {
        _consecutiveIdleCycles.value = 0
        if (scanJob?.isActive == true) return
        if (isPaused()) {
            _isRunning.value = false
            return
        }
        _isRunning.value = true
        scanJob = scope.launch {
            try {
                while (isActive) {
                    if (isPaused()) {
                        break
                    }
                    val hasActivity = runCatching { scanBlock() }.getOrDefault(false)
                    _totalCycles.value += 1
                    if (hasActivity) {
                        _consecutiveIdleCycles.value = 0
                    } else {
                        val idle = _consecutiveIdleCycles.value + 1
                        _consecutiveIdleCycles.value = idle
                        if (idle >= maxIdleCycles) {
                            break
                        }
                    }
                    delayFn(intervalMs)
                }
            } finally {
                _isRunning.value = false
                scanJob = null
            }
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        _isRunning.value = false
        _consecutiveIdleCycles.value = 0
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 10_000L
        const val DEFAULT_MAX_IDLE_CYCLES = 3
    }
}
