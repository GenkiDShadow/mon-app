package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MediaUtils
import com.example.core.MediaValidationResult
import com.example.core.StickerShape
import com.example.data.AiChatService
import com.example.data.OutgoingAttachment
import com.example.data.SocialAndCallRepository
import com.example.model.AttachmentType
import com.example.model.SekaiComment
import com.example.model.SekaiPost
import com.example.model.StickerItem
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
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

class SekaiViewModel(
    private val socialRepo: SocialAndCallRepository,
    @Suppress("unused") private val aiChatService: AiChatService,
    private val currentUserId: String,
) : ViewModel() {

    private val _pendingAttachment = MutableStateFlow<OutgoingAttachment?>(null)
    val pendingAttachment: StateFlow<OutgoingAttachment?> = _pendingAttachment.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val postsState: StateFlow<UiState<List<SekaiPost>>> =
        socialRepo.observeSekaiPosts(currentUserId)
            .map<List<SekaiPost>, UiState<List<SekaiPost>>> { UiState.Success(it) }
            .catch { err ->
                val fs = unwrapFirestoreException(err)
                if (fs == null && err is CancellationException) throw err
                emit(UiState.Error((fs ?: err).localizedMessage ?: "Impossible de charger Sekaï."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myStickers: StateFlow<List<StickerItem>> =
        socialRepo.observeMyStickers(currentUserId)
            .catch { err ->
                if (isPureCancellation(err)) throw err
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeCommentsPostId = MutableStateFlow<String?>(null)
    private val _activeComments = MutableStateFlow<List<SekaiComment>>(emptyList())
    val activeComments: StateFlow<List<SekaiComment>> = _activeComments.asStateFlow()
    private val _replyingToComment = MutableStateFlow<SekaiComment?>(null)
    val replyingToComment: StateFlow<SekaiComment?> = _replyingToComment.asStateFlow()
    private var commentsJob: Job? = null

    fun clearError() { _error.value = null }
    fun clearFeedback() { _feedback.value = null }
    fun clearAttachment() { _pendingAttachment.value = null }
    fun setReplyingToComment(comment: SekaiComment?) { _replyingToComment.value = comment }

    fun attachMedia(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                when (val res = MediaUtils.preparePickedMedia(context, uri)) {
                    is MediaValidationResult.ValidImage -> {
                        _pendingAttachment.value = OutgoingAttachment(
                            type = AttachmentType.IMAGE,
                            name = res.fileName,
                            sizeBytes = res.sizeBytes,
                            imageBase64 = res.imageBase64,
                        )
                    }
                    is MediaValidationResult.ValidVideo -> {
                        _pendingAttachment.value = OutgoingAttachment(
                            type = AttachmentType.VIDEO,
                            name = res.fileName,
                            sizeBytes = res.sizeBytes,
                            videoThumbnailBase64 = res.thumbnailBase64,
                            localMediaUri = res.localUriString,
                        )
                    }
                    is MediaValidationResult.Invalid -> _error.value = res.reason
                }
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun attachCustomImageBase64(fileName: String, sizeBytes: Long, base64: String) {
        _pendingAttachment.value = OutgoingAttachment(
            type = AttachmentType.IMAGE,
            name = fileName,
            sizeBytes = sizeBytes,
            imageBase64 = base64,
        )
    }

    fun attachSticker(sticker: StickerItem) {
        _pendingAttachment.value = OutgoingAttachment(
            type = AttachmentType.STICKER,
            name = sticker.name,
            stickerId = sticker.id,
            stickerBase64 = sticker.imageBase64,
        )
    }

    fun publishPost(
        author: UserDirectoryEntry,
        rawText: String,
        mentionedUids: List<String> = emptyList(),
        onPublished: () -> Unit,
    ) {
        val att = _pendingAttachment.value ?: OutgoingAttachment()
        publishFromStudio(author, rawText, att, mentionedUids, onPublished)
    }

    fun publishFromStudio(
        author: UserDirectoryEntry,
        rawText: String,
        attachment: OutgoingAttachment,
        mentionedUids: List<String> = emptyList(),
        onPublished: () -> Unit,
    ) {
        val text = rawText.trim()
        if (text.isEmpty() && attachment.type == AttachmentType.NONE) return

        viewModelScope.launch {
            _isProcessing.value = true
            val result = socialRepo.createSekaiPost(author, text, attachment, mentionedUids)
            _isProcessing.value = false
            result.onSuccess {
                _pendingAttachment.value = null
                _feedback.value = "Publication partagée sur Sekaï !"
                onPublished()
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "Publication impossible."
            }
        }
    }

    fun refreshFeed(context: Context) {
        viewModelScope.launch {
            val cleared = MediaUtils.clearSekaiVideoCache(context)
            _feedback.value = if (cleared > 0) {
                "Fil actualisé • cache vidéo vidé ($cleared)."
            } else {
                "Fil Sekaï actualisé."
            }
        }
    }

    fun downloadPostMedia(context: Context, post: SekaiPost) {
        viewModelScope.launch {
            when (post.parsedAttachmentType) {
                AttachmentType.IMAGE -> {
                    val b64 = post.imageBase64 ?: return@launch
                    MediaUtils.saveImageBase64ToGallery(context, b64, post.attachmentName)
                        .onSuccess { _feedback.value = it }
                        .onFailure { _error.value = it.localizedMessage ?: "Téléchargement impossible." }
                }
                AttachmentType.VIDEO -> {
                    _isProcessing.value = true
                    val uriRes = socialRepo.resolveSekaiPlayableVideoUri(context, post)
                    val uri = uriRes.getOrElse {
                        _isProcessing.value = false
                        _error.value = it.localizedMessage ?: "Vidéo indisponible."
                        return@launch
                    }
                    MediaUtils.saveVideoUriToGallery(context, uri.toString(), post.attachmentName)
                        .onSuccess { _feedback.value = it }
                        .onFailure { _error.value = it.localizedMessage ?: "Téléchargement impossible." }
                    _isProcessing.value = false
                }
                else -> Unit
            }
        }
    }

    fun toggleLike(postId: String) {
        viewModelScope.launch {
            socialRepo.toggleLikePost(postId).onFailure { err ->
                _error.value = err.localizedMessage ?: "Action impossible."
            }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            socialRepo.deleteSekaiPost(postId).onFailure { err ->
                _error.value = err.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    fun openCommentsForPost(postId: String?) {
        commentsJob?.cancel()
        _activeCommentsPostId.value = postId
        _activeComments.value = emptyList()
        _replyingToComment.value = null
        if (postId == null) return
        commentsJob = viewModelScope.launch {
            socialRepo.observeComments(postId, currentUserId)
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                    Log.w("SekaiVM", "Comments observe failed", err)
                }
                .collect { _activeComments.value = it }
        }
    }

    fun addComment(postId: String, authorName: String, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val parent = _replyingToComment.value
        viewModelScope.launch {
            _replyingToComment.value = null
            socialRepo.addSekaiComment(
                postId = postId,
                authorName = authorName,
                text = text,
                parentCommentId = parent?.id,
                replyToAuthorName = parent?.authorName,
            ).onFailure { err ->
                _error.value = err.localizedMessage ?: "Commentaire impossible."
            }
        }
    }

    fun saveOtherStickerToMyStock(post: SekaiPost) {
        val base64 = post.stickerBase64 ?: return
        viewModelScope.launch {
            socialRepo.saveStickerToStock(
                name = post.attachmentName ?: "Sticker de ${post.authorName}",
                shape = StickerShape.CIRCLE,
                imageBase64 = base64,
                sourceAuthorName = post.authorName,
            ).onSuccess {
                _feedback.value = "Sticker ajouté à votre stock !"
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "Impossible d'ajouter ce sticker."
            }
        }
    }

    suspend fun resolvePlayableVideoUri(context: Context, post: SekaiPost): Result<Uri> =
        socialRepo.resolveSekaiPlayableVideoUri(context, post)
}
