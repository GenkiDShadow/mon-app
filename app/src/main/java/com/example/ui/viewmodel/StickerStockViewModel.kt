package com.example.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.StickerLabUtils
import com.example.core.StickerShape
import com.example.data.SocialAndCallRepository
import com.example.model.StickerItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StickerStockViewModel(
    private val socialRepo: SocialAndCallRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val myStickers: StateFlow<List<StickerItem>> =
        socialRepo.observeMyStickers(currentUserId)
            .catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun clearError() { _error.value = null }

    fun createStickerFromBitmap(
        sourceBitmap: Bitmap,
        name: String,
        shape: StickerShape,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        borderColorArgb: Int?,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val encoded = StickerLabUtils.renderStickerToBase64(
                    source = sourceBitmap,
                    shape = shape,
                    zoom = zoom,
                    offsetXFraction = offsetX,
                    offsetYFraction = offsetY,
                    borderColorArgb = borderColorArgb,
                )
                if (encoded == null) {
                    _error.value = "Impossible de compresser le sticker."
                    return@launch
                }
                socialRepo.saveStickerToStock(
                    name = name,
                    shape = shape,
                    imageBase64 = encoded,
                    sourceAuthorName = null,
                ).onSuccess { onSaved() }
                    .onFailure { err -> _error.value = err.localizedMessage ?: "Échec de l'enregistrement." }
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun deleteSticker(stickerId: String) {
        viewModelScope.launch {
            socialRepo.deleteSticker(stickerId)
        }
    }
}
