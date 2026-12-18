package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MediaUtils
import com.example.core.MediaValidationResult
import com.example.core.SettingsPreferences
import com.example.core.StickerShape
import com.example.core.VoiceAudioEngine
import com.example.data.AiChatService
import com.example.data.ChatRepository
import com.example.data.OutgoingAttachment
import com.example.data.SocialAndCallRepository
import com.example.model.AiPersona
import com.example.model.AiPersonas
import com.example.model.AttachmentType
import com.example.model.CallSession
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.FriendRequest
import com.example.model.FriendRequestStatus
import com.example.model.StickerItem
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class InboxFilter(val label: String) {
    ALL("Toutes"),
    DIRECT("Privés"),
    GROUPS("Groupes"),
    AI("IA"),
}

class InboxViewModel(
    private val repository: ChatRepository,
    private val socialRepo: SocialAndCallRepository,
    private val settingsPrefs: SettingsPreferences,
    private val currentUserId: String,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(InboxFilter.ALL)
    val selectedFilter: StateFlow<InboxFilter> = _selectedFilter.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isProfileSynced = MutableStateFlow(false)
    val isProfileSynced: StateFlow<Boolean> = _isProfileSynced.asStateFlow()

    private val _cachedProfile = MutableStateFlow<UserDirectoryEntry?>(null)

    val currentUserProfile: StateFlow<UserDirectoryEntry?> =
        combine(
            repository.observeCurrentUserDirectory(currentUserId)
                .onEach { live ->
                    if (live != null) {
                        _cachedProfile.value = live
                        settingsPrefs.saveCachedProfile(live)
                    }
                }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Profile stream error", error)
                    emit(null)
                },
            _cachedProfile,
        ) { live, cached -> live ?: cached }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null,
            )

    val directoryUsers: StateFlow<List<UserDirectoryEntry>> =
        repository.observeDiscoverableUsers(currentUserId)
            .catch { error ->
                if (isPureCancellation(error)) throw error
                Log.w(TAG, "Directory stream error", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val friendRequests: StateFlow<List<FriendRequest>> =
        repository.observeFriendRequests(currentUserId)
            .catch { error ->
                if (isPureCancellation(error)) throw error
                Log.w(TAG, "Friend requests stream error", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val callHistory: StateFlow<List<CallSession>> =
        socialRepo.observeMyCalls(currentUserId)
            .catch { error ->
                if (isPureCancellation(error)) throw error
                Log.w(TAG, "Call history stream error", error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Impossible de charger vos discussions."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    init {
        viewModelScope.launch {
            val cached = settingsPrefs.getCachedProfile(currentUserId)
            if (cached != null) {
                _cachedProfile.value = cached
                _isProfileSynced.value = true
            }
            withTimeoutOrNull(4_000L) {
                repository.syncCurrentUserProfile()
                    .onSuccess { synced ->
                        _cachedProfile.value = synced
                        settingsPrefs.saveCachedProfile(synced)
                    }
                    .onFailure { err ->
                        Log.w(TAG, "Offline or transient profile sync error", err)
                    }
            }
            _isProfileSynced.value = true
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: InboxFilter) {
        _selectedFilter.value = filter
    }

    fun clearError() {
        _actionError.value = null
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun setOnlinePresence(isOnline: Boolean) {
        viewModelScope.launch {
            repository.updateOnlinePresence(isOnline)
        }
    }

    fun completeSekaiOnboarding(
        context: Context,
        firstName: String,
        lastName: String,
        handle: String,
        bio: String,
        pickedPhotoUri: Uri?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val photoBase64 = if (pickedPhotoUri != null) {
                    val info = MediaUtils.inspectUri(context, pickedPhotoUri)
                    if (info.sizeBytes > MediaUtils.MAX_IMAGE_BYTES) {
                        _actionError.value = "La photo doit faire moins de 5 Mo."
                        return@launch
                    }
                    MediaUtils.encodeAvatarBase64(context, pickedPhotoUri)
                } else {
                    currentUserProfile.value?.photoBase64
                }
                val result = repository.completeSekaiProfile(
                    firstName = firstName,
                    lastName = lastName,
                    rawHandle = handle,
                    bio = bio,
                    photoBase64 = photoBase64,
                )
                result.onSuccess {
                    _statusBanner.value = "Profil enregistré."
                    onDone()
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Impossible d'enregistrer le profil."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateMyProfile(
        context: Context,
        displayName: String,
        handle: String,
        bio: String,
        pickedPhotoUri: Uri?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val photoBase64 = if (pickedPhotoUri != null) {
                    val info = MediaUtils.inspectUri(context, pickedPhotoUri)
                    if (info.sizeBytes > MediaUtils.MAX_IMAGE_BYTES) {
                        _actionError.value = "La photo doit faire moins de 5 Mo."
                        return@launch
                    }
                    MediaUtils.encodeAvatarBase64(context, pickedPhotoUri)
                } else {
                    currentUserProfile.value?.photoBase64
                }
                repository.updateMyProfileDetails(
                    displayName = displayName,
                    rawHandle = handle,
                    bio = bio,
                    photoBase64 = photoBase64,
                ).onSuccess {
                    _statusBanner.value = "Profil mis à jour."
                    onDone()
                }.onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Mise à jour impossible."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun sendFriendRequest(targetUser: UserDirectoryEntry) {
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            repository.sendFriendRequest(self, targetUser)
                .onSuccess { resultStatus ->
                    _statusBanner.value = if (resultStatus == FriendRequestStatus.ACCEPTED) {
                        "${targetUser.displayName} et vous êtes désormais amis."
                    } else {
                        "Demande envoyée à ${targetUser.displayName}."
                    }
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Impossible d'envoyer la demande."
                }
        }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            repository.respondToFriendRequest(request, accept = true)
                .onSuccess {
                    _statusBanner.value = "${request.fromName} ajouté à vos amis."
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Acceptation impossible."
                }
        }
    }

    fun declineFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            repository.respondToFriendRequest(request, accept = false)
                .onSuccess {
                    _statusBanner.value = "Demande refusée."
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Action impossible."
                }
        }
    }

    fun cancelFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            repository.cancelFriendRequest(request.id)
                .onSuccess { _statusBanner.value = "Invitation annulée." }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Annulation impossible." }
        }
    }

    fun removeFriend(targetUser: UserDirectoryEntry) {
        viewModelScope.launch {
            repository.removeFriend(targetUser.uid)
                .onSuccess { _statusBanner.value = "${targetUser.displayName} retiré de vos amis." }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Action impossible." }
        }
    }

    fun openDirectChat(peer: UserDirectoryEntry, onOpened: (String) -> Unit) {
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.startOrOpenDirectChat(self, peer)
            _isBusy.value = false
            result.onSuccess { convId -> onOpened(convId) }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Erreur lors de l'ouverture." }
        }
    }

    fun replyToStatusInPrivateChat(
        peer: UserDirectoryEntry,
        statusPreview: String,
        replyText: String,
        onOpened: (String) -> Unit,
    ) {
        val cleanReply = replyText.trim()
        if (cleanReply.isEmpty()) return
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            _isBusy.value = true
            val convRes = repository.startOrOpenDirectChat(self, peer)
            convRes.onSuccess { convId ->
                val sendRes = repository.sendUserMessage(
                    conversationId = convId,
                    senderName = self.displayName.ifBlank { "Moi" },
                    text = cleanReply,
                    customReplyPreview = "Statut : ${statusPreview.ifBlank { "📷 Photo" }}",
                    customReplySenderName = peer.displayName.ifBlank { "Statut" },
                )
                _isBusy.value = false
                sendRes.onSuccess { onOpened(convId) }
                    .onFailure { err -> _actionError.value = err.localizedMessage ?: "Envoi impossible." }
            }.onFailure { err ->
                _isBusy.value = false
                _actionError.value = err.localizedMessage ?: "Erreur lors de l'ouverture."
            }
        }
    }

    fun openAiChat(persona: AiPersona, onOpened: (String) -> Unit) {
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.startOrOpenAiChat(self, persona)
            _isBusy.value = false
            result.onSuccess { convId -> onOpened(convId) }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Ouverture impossible." }
        }
    }

    fun createGroupChat(
        context: Context,
        title: String,
        description: String,
        pickedPhotoUri: Uri?,
        selectedPeers: List<UserDirectoryEntry>,
        onCreated: (String) -> Unit,
    ) {
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            _isBusy.value = true
            val photoBase64 = if (pickedPhotoUri != null) {
                MediaUtils.encodeAvatarBase64(context, pickedPhotoUri)
            } else {
                null
            }
            val result = repository.createGroupChat(
                currentUser = self,
                title = title,
                members = selectedPeers,
                description = description,
                groupPhotoBase64 = photoBase64,
            )
            _isBusy.value = false
            result.onSuccess { convId -> onCreated(convId) }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Impossible de créer le groupe." }
        }
    }

    fun joinGroupByInviteCode(code: String, onJoined: (String) -> Unit) {
        val self = currentUserProfile.value ?: UserDirectoryEntry(
            uid = currentUserId,
            displayName = "Moi",
        )
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.joinGroupByInviteCode(code, self)
            _isBusy.value = false
            result.onSuccess { convId ->
                _statusBanner.value = "Vous avez rejoint le groupe."
                onJoined(convId)
            }.onFailure { err ->
                _actionError.value = err.localizedMessage ?: "Code invalide."
            }
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        val nextPin = !conversation.isPinnedFor(currentUserId)
        viewModelScope.launch {
            repository.togglePinConversation(conversation.id, nextPin)
                .onSuccess {
                    _statusBanner.value = if (nextPin) "Discussion épinglée." else "Discussion désépinglée."
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Action impossible."
                }
        }
    }

    fun toggleArchiveConversation(conversation: Conversation) {
        val nextArchive = !conversation.isArchivedFor(currentUserId)
        viewModelScope.launch {
            repository.toggleArchiveConversation(conversation.id, nextArchive)
                .onSuccess {
                    _statusBanner.value = if (nextArchive) "Discussion archivée." else "Discussion désarchivée."
                }
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Action impossible."
                }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId).onFailure { err ->
                _actionError.value = err.localizedMessage ?: "Suppression impossible."
            }
        }
    }

    private companion object {
        const val TAG = "InboxVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

class ChatThreadViewModel(
    private val repository: ChatRepository,
    private val socialRepo: SocialAndCallRepository,
    private val aiChatService: AiChatService,
    private val voiceEngine: VoiceAudioEngine,
    private val conversationId: String,
    private val currentUserId: String,
) : ViewModel() {

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<OutgoingAttachment?>(null)
    val pendingAttachment: StateFlow<OutgoingAttachment?> = _pendingAttachment.asStateFlow()

    private val _isProcessingMedia = MutableStateFlow(false)
    val isProcessingMedia: StateFlow<Boolean> = _isProcessingMedia.asStateFlow()

    private val _streamingAiText = MutableStateFlow<String?>(null)
    val streamingAiText: StateFlow<String?> = _streamingAiText.asStateFlow()

    private val _isAiTyping = MutableStateFlow(false)
    val isAiTyping: StateFlow<Boolean> = _isAiTyping.asStateFlow()

    private val _sendError = MutableStateFlow<String?>(null)
    val sendError: StateFlow<String?> = _sendError.asStateFlow()

    private val _statusFeedback = MutableStateFlow<String?>(null)
    val statusFeedback: StateFlow<String?> = _statusFeedback.asStateFlow()

    private val _voiceRecordingMs = MutableStateFlow<Long?>(null)
    val voiceRecordingMs: StateFlow<Long?> = _voiceRecordingMs.asStateFlow()

    private var recordingTimerJob: Job? = null
    private var playbackProgressJob: Job? = null

    val isRecordingPaused: StateFlow<Boolean> = voiceEngine.isRecordingPaused
    val playingVoiceMessageId: StateFlow<String?> = voiceEngine.playingMessageId
    val isPlaybackPaused: StateFlow<Boolean> = voiceEngine.isPlaybackPaused
    val playbackPositionMs: StateFlow<Long> = voiceEngine.playbackPositionMs
    val playbackDurationMs: StateFlow<Long> = voiceEngine.playbackDurationMs
    val savedVoicePositions: StateFlow<Map<String, Long>> = voiceEngine.savedPositionsByMessage

    val conversationState: StateFlow<UiState<Conversation?>> =
        repository.observeConversation(conversationId, currentUserId)
            .map<Conversation?, UiState<Conversation?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversation", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Conversation inaccessible."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        repository.observeMessages(conversationId, currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing messages", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Impossible de charger les messages."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val directoryUsers: StateFlow<List<UserDirectoryEntry>> =
        repository.observeDiscoverableUsers(currentUserId)
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val myStickers: StateFlow<List<StickerItem>> =
        socialRepo.observeMyStickers(currentUserId)
            .catch { error ->
                if (isPureCancellation(error)) throw error
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    fun setReplyTarget(message: ChatMessage?) {
        _replyingTo.value = message
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun clearError() {
        _sendError.value = null
    }

    fun clearFeedback() {
        _statusFeedback.value = null
    }

    fun markMessagesAsRead(messageIds: List<String>) {
        viewModelScope.launch {
            if (messageIds.isNotEmpty()) {
                repository.markMessagesAsRead(conversationId, messageIds)
            } else {
                repository.markConversationRead(conversationId)
            }
        }
    }

    fun markConversationRead() {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
        }
    }

    fun attachMedia(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isProcessingMedia.value = true
            try {
                when (val result = MediaUtils.preparePickedMedia(context, uri)) {
                    is MediaValidationResult.ValidImage -> {
                        _pendingAttachment.value = OutgoingAttachment(
                            type = AttachmentType.IMAGE,
                            name = result.fileName,
                            sizeBytes = result.sizeBytes,
                            imageBase64 = result.imageBase64,
                        )
                    }
                    is MediaValidationResult.ValidVideo -> {
                        _pendingAttachment.value = OutgoingAttachment(
                            type = AttachmentType.VIDEO,
                            name = result.fileName,
                            sizeBytes = result.sizeBytes,
                            videoThumbnailBase64 = result.thumbnailBase64,
                            localMediaUri = result.localUriString,
                        )
                    }
                    is MediaValidationResult.Invalid -> {
                        _sendError.value = result.reason
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Media preparation failed", e)
                _sendError.value = "Impossible de préparer ce fichier."
            } finally {
                _isProcessingMedia.value = false
            }
        }
    }

    fun sendSticker(senderName: String, sticker: StickerItem) {
        val replyTarget = _replyingTo.value
        val attachment = OutgoingAttachment(
            type = AttachmentType.STICKER,
            name = sticker.name,
            stickerId = sticker.id,
            stickerBase64 = sticker.imageBase64,
        )
        viewModelScope.launch {
            _replyingTo.value = null
            repository.sendUserMessage(
                conversationId = conversationId,
                senderName = senderName,
                text = "",
                attachment = attachment,
                replyTo = replyTarget,
            ).onFailure { err ->
                _sendError.value = err.localizedMessage ?: "Échec de l'envoi du sticker."
            }
        }
    }

    fun saveReceivedStickerToStock(message: ChatMessage) {
        val base64 = message.stickerBase64 ?: return
        viewModelScope.launch {
            socialRepo.saveStickerToStock(
                name = message.attachmentName ?: "Sticker de ${message.senderName}",
                shape = StickerShape.CIRCLE,
                imageBase64 = base64,
                sourceAuthorName = message.senderName,
            ).onSuccess {
                _statusFeedback.value = "Sticker enregistré."
            }.onFailure { err ->
                _sendError.value = err.localizedMessage ?: "Impossible d'ajouter ce sticker."
            }
        }
    }

    fun startVoiceRecording() {
        val started = voiceEngine.startRecording()
        if (!started) {
            _sendError.value = "Impossible de démarrer l'enregistrement."
            return
        }
        _voiceRecordingMs.value = 0L
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(200)
                val elapsed = voiceEngine.currentRecordingDurationMs()
                _voiceRecordingMs.value = elapsed
                if (elapsed >= 85_000L && !voiceEngine.isRecordingPaused.value) {
                    break
                }
            }
        }
    }

    fun pauseVoiceRecording() {
        voiceEngine.pauseRecording()
        _voiceRecordingMs.value = voiceEngine.currentRecordingDurationMs()
    }

    fun resumeVoiceRecording() {
        voiceEngine.resumeRecording()
    }

    fun cancelVoiceRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _voiceRecordingMs.value = null
        voiceEngine.cancelRecording()
    }

    fun stopAndSendVoiceNote(senderName: String) {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _voiceRecordingMs.value = null
        val recorded = voiceEngine.stopAndEncode()
        if (recorded == null) {
            _sendError.value = "Message vocal trop court ou trop volumineux."
            return
        }
        val replyTarget = _replyingTo.value
        viewModelScope.launch {
            _replyingTo.value = null
            val attachment = OutgoingAttachment(
                type = AttachmentType.AUDIO,
                name = recorded.fileName,
                sizeBytes = recorded.sizeBytes,
                audioBase64 = recorded.audioBase64,
                audioDurationMs = recorded.durationMs,
            )
            repository.sendUserMessage(
                conversationId = conversationId,
                senderName = senderName,
                text = "",
                attachment = attachment,
                replyTo = replyTarget,
            ).onFailure { err ->
                _sendError.value = err.localizedMessage ?: "Échec de l'envoi du vocal."
            }
        }
    }

    fun toggleVoicePlayback(messageId: String, audioBase64: String) {
        voiceEngine.togglePlayback(messageId, audioBase64)
        playbackProgressJob?.cancel()
        if (voiceEngine.playingMessageId.value != null) {
            playbackProgressJob = viewModelScope.launch {
                while (isActive && voiceEngine.playingMessageId.value != null) {
                    voiceEngine.refreshPlaybackProgress()
                    delay(120)
                }
            }
        }
    }

    fun seekVoicePlayback(messageId: String, positionMs: Long) {
        voiceEngine.seekPlayback(messageId, positionMs)
    }

    fun sendMessage(
        senderName: String,
        rawText: String,
        explicitMentionUids: List<String>,
        onSent: () -> Unit,
    ) {
        val text = rawText.trim()
        val attachment = _pendingAttachment.value ?: OutgoingAttachment()
        val replyTarget = _replyingTo.value
        val hasMedia = attachment.type != AttachmentType.NONE
        if (text.isEmpty() && !hasMedia) return

        val conv = (conversationState.value as? UiState.Success)?.data
        val historySnapshot = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val allowedMemberUids = conv?.memberUids?.toSet().orEmpty()
        val finalMentions = if (conv?.parsedType == ConversationType.AI) {
            emptyList()
        } else {
            explicitMentionUids.filter { it in allowedMemberUids && it != currentUserId }.distinct()
        }

        viewModelScope.launch {
            onSent()
            _replyingTo.value = null
            _pendingAttachment.value = null

            val sendResult = repository.sendUserMessage(
                conversationId = conversationId,
                senderName = senderName,
                text = text,
                attachment = attachment,
                mentionedUids = finalMentions,
                replyTo = replyTarget,
            )

            if (sendResult.isFailure) {
                _sendError.value = sendResult.exceptionOrNull()?.localizedMessage
                    ?: "Échec de l'envoi du message."
                return@launch
            }

            if (conv?.parsedType == ConversationType.AI) {
                val persona = AiPersonas.findById(conv.aiPersonaId) ?: AiPersonas.all.first()
                generateAndPersistAiReply(
                    persona = persona,
                    history = historySnapshot,
                    userText = text,
                    imageBase64 = attachment.imageBase64 ?: attachment.videoThumbnailBase64,
                )
            }
        }
    }

    private suspend fun generateAndPersistAiReply(
        persona: AiPersona,
        history: List<ChatMessage>,
        userText: String,
        imageBase64: String?,
    ) {
        _isAiTyping.value = true
        _streamingAiText.value = ""
        try {
            val reply = aiChatService.streamReply(
                persona = persona,
                recentHistory = history,
                userText = userText,
                imageBase64 = imageBase64,
                onChunk = { partial -> _streamingAiText.value = partial },
            )
            _streamingAiText.value = null
            _isAiTyping.value = false

            if (reply.isNotBlank()) {
                repository.saveAiReplyMessage(
                    conversationId = conversationId,
                    persona = persona,
                    text = reply,
                ).onFailure { err ->
                    _sendError.value = err.localizedMessage ?: "Impossible d'enregistrer la réponse."
                }
            } else {
                _sendError.value = "${persona.name} n'a retourné aucune réponse."
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI reply timed out", e)
            _streamingAiText.value = null
            _isAiTyping.value = false
            _sendError.value = "Délai dépassé pour ${persona.name}."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI reply failed", e)
            _streamingAiText.value = null
            _isAiTyping.value = false
            _sendError.value = e.localizedMessage ?: "Erreur lors de la réponse de ${persona.name}."
        }
    }

    fun toggleReaction(messageId: String, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(conversationId, messageId, emoji).onFailure { err ->
                _sendError.value = err.localizedMessage ?: "Impossible d'ajouter la réaction."
            }
        }
    }

    fun addMembersToGroup(members: List<UserDirectoryEntry>, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.addMembersToGroup(conversationId, members)
                .onSuccess {
                    _statusFeedback.value = "Membres ajoutés."
                    onDone()
                }
                .onFailure { err ->
                    _sendError.value = err.localizedMessage ?: "Impossible d'ajouter des membres."
                }
        }
    }

    fun updateGroupDetails(
        context: Context,
        title: String,
        description: String,
        pickedPhotoUri: Uri?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            val photoBase64 = if (pickedPhotoUri != null) {
                MediaUtils.encodeAvatarBase64(context, pickedPhotoUri)
            } else {
                null
            }
            repository.updateGroupDetails(
                conversationId = conversationId,
                title = title,
                description = description,
                groupPhotoBase64 = photoBase64,
            ).onSuccess {
                _statusFeedback.value = "Groupe mis à jour."
                onDone()
            }.onFailure { err ->
                _sendError.value = err.localizedMessage ?: "Modification impossible."
            }
        }
    }

    fun toggleGroupAdmin(targetUid: String, makeAdmin: Boolean) {
        viewModelScope.launch {
            repository.toggleGroupAdmin(conversationId, targetUid, makeAdmin)
                .onSuccess {
                    _statusFeedback.value = if (makeAdmin) "Promu administrateur." else "Droits admin retirés."
                }
                .onFailure { err ->
                    _sendError.value = err.localizedMessage ?: "Action impossible."
                }
        }
    }

    fun removeGroupMember(targetUid: String) {
        viewModelScope.launch {
            repository.removeGroupMember(conversationId, targetUid)
                .onSuccess { _statusFeedback.value = "Membre retiré." }
                .onFailure { err -> _sendError.value = err.localizedMessage ?: "Action impossible." }
        }
    }

    fun regenerateGroupInviteCode() {
        viewModelScope.launch {
            repository.regenerateGroupInviteCode(conversationId)
                .onSuccess { _statusFeedback.value = "Nouveau lien d'invitation généré." }
                .onFailure { err -> _sendError.value = err.localizedMessage ?: "Erreur de génération." }
        }
    }

    fun leaveGroup(onLeft: () -> Unit) {
        viewModelScope.launch {
            repository.leaveGroup(conversationId)
                .onSuccess { onLeft() }
                .onFailure { err -> _sendError.value = err.localizedMessage ?: "Action impossible." }
        }
    }

    override fun onCleared() {
        super.onCleared()
        recordingTimerJob?.cancel()
        playbackProgressJob?.cancel()
        voiceEngine.release()
    }

    private companion object {
        const val TAG = "ChatThreadVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

internal fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
    generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()

internal fun isPureCancellation(error: Throwable): Boolean =
    unwrapFirestoreException(error) == null && error is CancellationException
