package com.example.data

import android.util.Log
import com.example.core.ImageUtils
import com.example.core.QuotaGuard
import com.example.model.AiPersona
import com.example.model.AiPersonas
import com.example.model.AppSuggestion
import com.example.model.ChatMessage
import com.example.model.SenderType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiChatService"
private const val PRIMARY_TIMEOUT_MS = 15_000L
private const val FALLBACK_TIMEOUT_MS = 20_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiChatService {
    private val primaryModels = mutableMapOf<String, GenerativeModel>()
    private val fallbackModels = mutableMapOf<String, GenerativeModel>()

    private fun getPrimaryModel(persona: AiPersona): GenerativeModel =
        primaryModels.getOrPut(persona.id) {
            Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                },
                systemInstruction = content { text(persona.systemPrompt) },
            )
        }

    private fun getFallbackModel(persona: AiPersona): GenerativeModel =
        fallbackModels.getOrPut(persona.id) {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.MINIMAL
                    }
                },
                systemInstruction = content { text(persona.systemPrompt) },
            )
        }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || QuotaGuard.isQuotaError(e)) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        persona: AiPersona,
        block: suspend (GenerativeModel) -> T,
    ): T {
        if (QuotaGuard.isAiPaused) {
            throw IllegalStateException(QuotaGuard.DEFAULT_AI_MESSAGE)
        }
        val primary = getPrimaryModel(persona)
        val fallback = getFallbackModel(persona)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (QuotaGuard.isQuotaError(e)) {
                Log.w(TAG, "Primary model hit quota; trying lightweight fallback once", e)
            } else if (!isTransientAiFailure(e)) {
                throw e
            } else {
                Log.w(TAG, "Primary model hit transient error; falling back", e)
            }
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (QuotaGuard.isQuotaError(e)) {
                QuotaGuard.tripAi()
            }
            throw e
        }
    }

    suspend fun streamReply(
        persona: AiPersona,
        recentHistory: List<ChatMessage>,
        userText: String,
        imageBase64: String?,
        onChunk: (String) -> Unit,
    ): String {
        val historyContents: List<Content> = recentHistory
            .takeLast(14)
            .mapNotNull { msg ->
                val text = msg.text.trim()
                if (text.isEmpty()) return@mapNotNull null
                val role = if (msg.parsedSenderType == SenderType.AI) "model" else "user"
                content(role) { text(text) }
            }

        val bitmap = imageBase64?.let { ImageUtils.decodeBase64ToBitmap(it) }
        val promptContent = content("user") {
            if (bitmap != null) {
                image(bitmap)
            }
            val promptText = userText.trim().ifEmpty {
                "Décris et analyse cette photo pour moi."
            }
            text(promptText)
        }

        return try {
            runWithFallback(persona) { model ->
                val accumulated = StringBuilder()
                val chat = model.startChat(history = historyContents)
                chat.sendMessageStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
                accumulated.toString()
            }
        } finally {
            bitmap?.recycle()
        }
    }

    suspend fun generateYamiTagReply(
        contextSummary: String,
        userText: String,
        imageBase64: String? = null,
    ): String {
        val yamiPersona = AiPersonas.all.first()
        val bitmap = imageBase64?.let { ImageUtils.decodeBase64ToBitmap(it) }
        val promptContent = content("user") {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                "Contexte : $contextSummary\n" +
                    "On t'a mentionné (@Yami IA) dans ce message : \"$userText\"\n" +
                    "Réponds directement en français de façon utile, amicale et concise (2 à 4 phrases maximum)."
            )
        }
        return try {
            runWithFallback(yamiPersona) { model ->
                val response = model.generateContent(promptContent)
                response.text.orEmpty().trim()
            }
        } finally {
            bitmap?.recycle()
        }
    }

    suspend fun streamSuggestionsBuildPrompt(
        selectedSuggestions: List<AppSuggestion>,
        onChunk: (String) -> Unit,
    ): String {
        val architectPersona = AiPersona(
            id = "yami_suggestions_architect",
            name = "Architecte Yami",
            role = "Générateur de prompt de mise à jour",
            greeting = "",
            systemPrompt = "Tu es un architecte produit Android (Kotlin, Jetpack Compose, Material 3, Firebase). " +
                "À partir des suggestions sélectionnées par le créateur de l'application Yami (bbantangni@gmail.com), " +
                "rédige directement en français un prompt structuré, clair, précis et prêt à être copié-collé " +
                "pour développer la prochaine mise à jour de Yami. Organise le prompt par priorités, écrans concernés " +
                "et critères d'acceptation concrets, sans bavardage d'introduction.",
            avatarRes = AiPersonas.all.first().avatarRes,
        )
        val formattedList = selectedSuggestions.mapIndexed { index, item ->
            "${index + 1}. [${item.parsedCategory.label}] ${item.title}\n" +
                "   Auteur : ${item.authorName}\n" +
                "   Détails : ${item.description}"
        }.joinToString("\n\n")

        val promptContent = content("user") {
            text(
                "Voici les ${selectedSuggestions.size} suggestion(s) cochée(s) pour la prochaine mise à jour de Yami :\n\n" +
                    formattedList +
                    "\n\nGénère le prompt complet de développement prêt à copier."
            )
        }

        return runWithFallback(architectPersona) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }
}
