package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatService
import com.example.data.GamesAndAdminRepository
import com.example.model.AppSuggestion
import com.example.model.SuggestionCategory
import com.example.model.UiState
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SuggestionsViewModel(
    private val repo: GamesAndAdminRepository,
    private val aiChatService: AiChatService,
    val currentUserId: String,
    verifiedEmail: String,
) : ViewModel() {

    val isCreatorAccount: Boolean = verifiedEmail.trim().equals(CREATOR_EMAIL, ignoreCase = true)

    val suggestions: StateFlow<UiState<List<AppSuggestion>>> = repo.observeSuggestions(currentUserId)
        .map<List<AppSuggestion>, UiState<List<AppSuggestion>>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Impossible de charger les suggestions.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isGeneratingPrompt = MutableStateFlow(false)
    val isGeneratingPrompt: StateFlow<Boolean> = _isGeneratingPrompt.asStateFlow()

    private val _generatedPrompt = MutableStateFlow("")
    val generatedPrompt: StateFlow<String> = _generatedPrompt.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private var promptJob: Job? = null

    fun submitSuggestion(
        authorName: String,
        title: String,
        description: String,
        category: SuggestionCategory,
        onSuccess: () -> Unit = {},
    ) {
        if (_isSubmitting.value) return
        val cleanTitle = title.trim()
        val cleanDesc = description.trim()
        if (cleanTitle.isEmpty() || cleanDesc.isEmpty()) {
            _error.value = "Veuillez renseigner un titre et une description."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _error.value = null
            val res = repo.submitSuggestion(
                authorName = authorName,
                title = cleanTitle,
                description = cleanDesc,
                category = category,
            )
            _isSubmitting.value = false
            res.onSuccess {
                _feedback.value = "Suggestion envoyée ! Merci pour votre contribution."
                onSuccess()
            }.onFailure { e ->
                _error.value = e.message ?: "Échec de l'envoi de la suggestion."
            }
        }
    }

    fun toggleSuggestionSelected(suggestion: AppSuggestion) {
        if (!isCreatorAccount) return
        viewModelScope.launch {
            val res = repo.toggleSuggestionSelection(
                suggestionId = suggestion.id,
                selected = !suggestion.selectedForUpdate,
            )
            res.onFailure { e ->
                _error.value = e.message ?: "Impossible de modifier la sélection."
            }
        }
    }

    fun deleteSuggestion(suggestionId: String) {
        viewModelScope.launch {
            val res = repo.deleteSuggestion(suggestionId)
            res.onSuccess {
                _feedback.value = "Suggestion supprimée."
            }.onFailure { e ->
                _error.value = e.message ?: "Impossible de supprimer cette suggestion."
            }
        }
    }

    fun generateGeminiPrompt() {
        if (!isCreatorAccount || _isGeneratingPrompt.value) return
        val currentList = (suggestions.value as? UiState.Success)?.data.orEmpty()
        val selected = currentList.filter { it.selectedForUpdate }
        if (selected.isEmpty()) {
            _error.value = "Cochez au moins une suggestion à inclure dans le prompt."
            return
        }
        promptJob?.cancel()
        promptJob = viewModelScope.launch {
            _isGeneratingPrompt.value = true
            _generatedPrompt.value = ""
            _error.value = null
            try {
                val finalPrompt = aiChatService.streamSuggestionsBuildPrompt(
                    selectedSuggestions = selected,
                    onChunk = { partial ->
                        _generatedPrompt.value = partial
                    },
                )
                if (finalPrompt.isNotBlank()) {
                    _generatedPrompt.value = finalPrompt
                }
                _feedback.value = "Prompt Gemini prêt à copier."
            } catch (e: CancellationException) {
                throw e
            } catch (e: RequestTimeoutException) {
                _error.value = "Connexion lente : délai dépassé avec Gemini."
            } catch (e: QuotaExceededException) {
                _error.value = "Quota IA temporairement atteint. Réessayez plus tard."
            } catch (e: Exception) {
                _error.value = e.message ?: "Erreur lors de la génération avec Gemini."
            } finally {
                _isGeneratingPrompt.value = false
            }
        }
    }

    fun cancelPromptGeneration() {
        promptJob?.cancel()
        promptJob = null
        _isGeneratingPrompt.value = false
        _feedback.value = "Génération du prompt arrêtée."
    }

    fun clearError() {
        _error.value = null
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun notifyCopied() {
        _feedback.value = "Prompt copié dans le presse-papiers."
    }

    companion object {
        const val CREATOR_EMAIL = "bbantangni@gmail.com"
    }
}
