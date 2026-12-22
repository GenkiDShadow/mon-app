package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ImageUtils
import com.example.core.MediaUtils
import com.example.data.SocialAndCallRepository
import com.example.model.FriendStatus
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StatusesViewModel(
    private val socialRepo: SocialAndCallRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val statusesState: StateFlow<UiState<List<FriendStatus>>> =
        socialRepo.observeFriendStatuses(currentUserId)
            .map<List<FriendStatus>, UiState<List<FriendStatus>>> { UiState.Success(it) }
            .catch { err ->
                val fs = unwrapFirestoreException(err)
                if (fs == null && err is CancellationException) throw err
                emit(UiState.Error((fs ?: err).localizedMessage ?: "Impossible de charger les statuts."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun clearError() { _error.value = null }

    fun publishStatus(
        context: Context,
        author: UserDirectoryEntry,
        text: String,
        backgroundHex: String,
        photoUri: Uri?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val imageBase64 = if (photoUri != null) {
                    val info = MediaUtils.inspectUri(context, photoUri)
                    if (info.sizeBytes > MediaUtils.MAX_IMAGE_BYTES) {
                        _error.value = "L'image du statut ne doit pas dépasser 5 Mo."
                        return@launch
                    }
                    ImageUtils.encodeUriToCompressedBase64(context, photoUri)
                } else {
                    null
                }
                socialRepo.createFriendStatus(author, text, backgroundHex, imageBase64)
                    .onSuccess { onDone() }
                    .onFailure { err -> _error.value = err.localizedMessage ?: "Création du statut impossible." }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun markViewed(
        statusId: String,
        viewer: UserDirectoryEntry? = null,
        readReceiptsEnabled: Boolean = true,
    ) {
        viewModelScope.launch {
            socialRepo.markStatusViewed(statusId, viewer, readReceiptsEnabled)
        }
    }

    fun toggleLikeStatus(statusId: String) {
        viewModelScope.launch {
            socialRepo.toggleLikeStatus(statusId)
                .onFailure { err -> _error.value = err.localizedMessage ?: "Action impossible." }
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            socialRepo.deleteStatus(statusId)
        }
    }
}
