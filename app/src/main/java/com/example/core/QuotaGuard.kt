package com.example.core

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class QuotaStatus(
    val isFirestorePaused: Boolean = false,
    val isAiPaused: Boolean = false,
    val firestoreMessage: String? = null,
    val aiMessage: String? = null,
    val firestorePausedUntilMs: Long = 0L,
    val aiPausedUntilMs: Long = 0L,
    val retryVersion: Int = 0,
) {
    val isAnyPaused: Boolean get() = isFirestorePaused || isAiPaused
}

/**
 * Global self-healing circuit-breaker for Firestore and AI quotas
 * (RESOURCE_EXHAUSTED / HTTP 429). Once tripped, background polling and automatic
 * retries pause briefly with a clear French fallback + manual "Réessayer" button,
 * then automatically recover after [DEFAULT_COOLDOWN_MS] so messaging is never
 * permanently locked.
 */
object QuotaGuard {
    const val DEFAULT_FIRESTORE_MESSAGE =
        "Limite de requêtes atteinte — mode hors-ligne (cache local) actif."
    const val DEFAULT_AI_MESSAGE =
        "Limite IA temporairement atteinte. Réessayez plus tard."
    const val DEFAULT_COOLDOWN_MS = 30_000L

    private val QUOTA_TEXT_MARKERS = listOf(
        "resource_exhausted",
        "resource exhausted",
        "quota",
        "quatz",
        "rate limit",
        "too many requests",
        "429",
    )

    @Volatile
    var nowMsProvider: () -> Long = { System.currentTimeMillis() }

    private val _status = MutableStateFlow(QuotaStatus())
    val status: StateFlow<QuotaStatus> = _status.asStateFlow()

    val isFirestorePaused: Boolean
        get() {
            val current = _status.value
            if (!current.isFirestorePaused) return false
            if (current.firestorePausedUntilMs > 0L && nowMsProvider() >= current.firestorePausedUntilMs) {
                resetFirestore()
                return false
            }
            return true
        }

    val isAiPaused: Boolean
        get() {
            val current = _status.value
            if (!current.isAiPaused) return false
            if (current.aiPausedUntilMs > 0L && nowMsProvider() >= current.aiPausedUntilMs) {
                resetAi()
                return false
            }
            return true
        }

    fun isQuotaError(error: Throwable?): Boolean {
        if (error == null) return false
        val chain = generateSequence(error) { it.cause }.take(8)
        for (cause in chain) {
            if (cause is FirebaseFirestoreException &&
                cause.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
            ) {
                return true
            }
            val className = cause.javaClass.simpleName.lowercase()
            if ("quotaexceeded" in className) return true
            val msg = cause.message.orEmpty().lowercase()
            if (msg.isNotEmpty() && QUOTA_TEXT_MARKERS.any { it in msg }) {
                return true
            }
        }
        return false
    }

    fun isFirestoreQuotaError(error: Throwable?): Boolean = isQuotaError(error)

    fun friendlyFirestoreMessage(error: Throwable?, fallback: String): String =
        if (isQuotaError(error)) DEFAULT_FIRESTORE_MESSAGE else fallback

    fun friendlyAiMessage(error: Throwable?, fallback: String): String =
        if (isQuotaError(error)) DEFAULT_AI_MESSAGE else fallback

    fun tripFirestore(
        message: String = DEFAULT_FIRESTORE_MESSAGE,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    ) {
        val until = nowMsProvider() + cooldownMs.coerceAtLeast(0L)
        _status.update { current ->
            current.copy(
                isFirestorePaused = true,
                firestoreMessage = message,
                firestorePausedUntilMs = until,
            )
        }
    }

    fun tripAi(
        message: String = DEFAULT_AI_MESSAGE,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    ) {
        val until = nowMsProvider() + cooldownMs.coerceAtLeast(0L)
        _status.update { current ->
            current.copy(
                isAiPaused = true,
                aiMessage = message,
                aiPausedUntilMs = until,
            )
        }
    }

    fun resetFirestore() {
        _status.update { current ->
            current.copy(
                isFirestorePaused = false,
                firestoreMessage = null,
                firestorePausedUntilMs = 0L,
                retryVersion = current.retryVersion + 1,
            )
        }
    }

    fun resetAi() {
        _status.update { current ->
            current.copy(
                isAiPaused = false,
                aiMessage = null,
                aiPausedUntilMs = 0L,
            )
        }
    }

    fun resetAll() {
        _status.update { current ->
            QuotaStatus(retryVersion = current.retryVersion + 1)
        }
    }
}
