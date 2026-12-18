package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AudioOutputRoute
import com.example.core.CallSoundEngine
import com.example.core.ImageUtils
import com.example.core.MediaUtils
import com.example.core.MediaValidationResult
import com.example.core.MicCapturePreset
import com.example.core.StickerLabUtils
import com.example.core.StickerShape
import com.example.core.WebRtcCallManager
import com.example.core.YamiUserSettings
import com.example.data.AiChatService
import com.example.data.OutgoingAttachment
import com.example.data.SocialAndCallRepository
import com.example.model.AttachmentType
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Conversation
import com.example.model.FriendStatus
import com.example.model.GroupCallMeshSignal
import com.example.model.SekaiComment
import com.example.model.SekaiPost
import com.example.model.StickerItem
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

class SekaiViewModel(
    private val socialRepo: SocialAndCallRepository,
    private val aiChatService: AiChatService,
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

class CallViewModel(
    private val appContext: Context,
    private val socialRepo: SocialAndCallRepository,
    private val currentUserId: String,
    private val settingsFlow: Flow<YamiUserSettings> = flowOf(YamiUserSettings()),
) : ViewModel() {

    private val _activeCall = MutableStateFlow<CallSession?>(null)
    val activeCall: StateFlow<CallSession?> = _activeCall.asStateFlow()

    private val _activeGroupCallsByConversation = MutableStateFlow<Map<String, CallSession>>(emptyMap())
    val activeGroupCallsByConversation: StateFlow<Map<String, CallSession>> = _activeGroupCallsByConversation.asStateFlow()

    private val _iceConnectionState = MutableStateFlow("Initialisation...")
    val iceConnectionState: StateFlow<String> = _iceConnectionState.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0L)
    val callDurationSeconds: StateFlow<Long> = _callDurationSeconds.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(true)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _micGain = MutableStateFlow(1.0f)
    val micGain: StateFlow<Float> = _micGain.asStateFlow()

    private val _micPreset = MutableStateFlow(MicCapturePreset.STANDARD)
    val micPreset: StateFlow<MicCapturePreset> = _micPreset.asStateFlow()

    private val _audioRoute = MutableStateFlow(AudioOutputRoute.EARPIECE)
    val audioRoute: StateFlow<AudioOutputRoute> = _audioRoute.asStateFlow()

    private val _isPushToTalk = MutableStateFlow(false)
    val isPushToTalk: StateFlow<Boolean> = _isPushToTalk.asStateFlow()

    private val _isPushToTalkPressed = MutableStateFlow(false)
    val isPushToTalkPressed: StateFlow<Boolean> = _isPushToTalkPressed.asStateFlow()

    private val _hasExternalHeadset = MutableStateFlow(false)
    val hasExternalHeadset: StateFlow<Boolean> = _hasExternalHeadset.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private val soundEngine = CallSoundEngine(appContext)
    private var rtcManager: WebRtcCallManager? = null
    private var iceObserverJob: Job? = null
    private var meshObserverJob: Job? = null
    private var durationTimerJob: Job? = null
    private var ringingCallId: String? = null
    private var handledOfferForCallId: String? = null
    private var handledAnswerForCallId: String? = null
    private var pendingAutoAcceptCallId: String? = null
    private var hasJoinedCurrentGroupCall: Boolean = false
    private val addedCandidateIds = mutableSetOf<String>()
    private val handledMeshSignalIds = mutableSetOf<String>()
    private val dismissedGroupCallIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            socialRepo.observeMyCalls(currentUserId)
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                    Log.w("CallVM", "Observe calls error", err)
                }
                .collect { calls ->
                    val now = System.currentTimeMillis()
                    val groupCalls = calls
                        .filter { call ->
                            call.isGroupCall &&
                                (call.parsedStatus == CallStatus.RINGING || call.parsedStatus == CallStatus.ACCEPTED) &&
                                (now - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: now)) < 3_600_000L
                        }
                        .associateBy { it.conversationId }
                    _activeGroupCallsByConversation.value = groupCalls

                    val currentId = _activeCall.value?.id
                    val matchingCurrent = calls.firstOrNull { it.id == currentId }
                    if (matchingCurrent != null) {
                        if (matchingCurrent.isGroupCall && currentUserId in matchingCurrent.joinedUids) {
                            hasJoinedCurrentGroupCall = true
                        }
                        val st = matchingCurrent.parsedStatus
                        val kickedOrLeftGroup = matchingCurrent.isGroupCall &&
                            hasJoinedCurrentGroupCall &&
                            currentUserId !in matchingCurrent.joinedUids
                        if (st == CallStatus.ENDED || st == CallStatus.DECLINED || kickedOrLeftGroup) {
                            cleanupRtc()
                            _activeCall.value = null
                        } else {
                            _activeCall.value = matchingCurrent
                            if (pendingAutoAcceptCallId == matchingCurrent.id &&
                                (matchingCurrent.isGroupCall || !matchingCurrent.offerSdp.isNullOrBlank())
                            ) {
                                pendingAutoAcceptCallId = null
                                acceptIncomingCall()
                            } else {
                                handleCallUpdate(matchingCurrent)
                            }
                        }
                    } else {
                        val incomingDirect = calls.firstOrNull { call ->
                            !call.isGroupCall &&
                                call.parsedStatus == CallStatus.RINGING &&
                                call.calleeUid == currentUserId &&
                                (now - (call.createdAt?.toDate()?.time ?: now)) < 90_000L
                        }
                        val incomingGroup = calls.firstOrNull { call ->
                            call.isGroupCall &&
                                call.id !in dismissedGroupCallIds &&
                                call.callerUid != currentUserId &&
                                currentUserId !in call.joinedUids &&
                                (call.parsedStatus == CallStatus.RINGING || call.parsedStatus == CallStatus.ACCEPTED) &&
                                (now - (call.createdAt?.toDate()?.time ?: now)) < 90_000L
                        }
                        val incoming = incomingDirect ?: incomingGroup
                        if (incoming != null) {
                            _activeCall.value = incoming
                            _iceConnectionState.value = if (incoming.isGroupCall) {
                                "Appel de groupe entrant..."
                            } else {
                                "Appel entrant..."
                            }
                            if (pendingAutoAcceptCallId == incoming.id) {
                                pendingAutoAcceptCallId = null
                                acceptIncomingCall()
                            } else {
                                startRingingIfNeeded(incoming.id, isIncoming = true)
                            }
                        }
                    }
                }
        }
    }

    fun acceptCallById(callId: String) {
        val current = _activeCall.value
        if (current != null && current.id == callId) {
            acceptIncomingCall()
        } else {
            pendingAutoAcceptCallId = callId
        }
    }

    fun clearCallError() { _callError.value = null }

    fun getEglContext() = rtcManager?.eglBase?.eglBaseContext

    fun attachVideoRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        rtcManager?.attachRenderers(local, remote)
    }

    fun attachLocalVideoRenderer(local: SurfaceViewRenderer?) {
        rtcManager?.attachLocalRenderer(local)
    }

    fun attachGroupRemoteVideoRenderer(remoteUid: String, remote: SurfaceViewRenderer?) {
        rtcManager?.attachGroupRemoteRenderer(remoteUid, remote)
    }

    fun startDirectPeerCall(
        caller: UserDirectoryEntry,
        peer: UserDirectoryEntry,
        callType: CallType,
    ) {
        val convId = "dm_${listOf(caller.uid, peer.uid).sorted().joinToString("_")}"
        startOutgoingCall(
            caller = caller,
            calleeUid = peer.uid,
            calleeName = peer.displayName,
            calleePhotoUrl = peer.photoUrl,
            conversationId = convId,
            callType = callType,
        )
    }

    fun startOutgoingCall(
        caller: UserDirectoryEntry,
        calleeUid: String,
        calleeName: String,
        calleePhotoUrl: String?,
        conversationId: String,
        callType: CallType,
    ) {
        if (calleeUid == currentUserId) {
            _callError.value = "Vous ne pouvez pas vous appeler vous-même."
            return
        }
        viewModelScope.launch {
            resetLocalCallControlDefaults(isVideo = callType == CallType.VIDEO, stateText = "Sonnerie en cours...")
            val result = socialRepo.createCall(
                caller = caller,
                calleeUid = calleeUid,
                calleeName = calleeName,
                calleePhotoUrl = calleePhotoUrl,
                conversationId = conversationId,
                callType = callType,
            )
            result.onSuccess { callId ->
                val tempSession = CallSession(
                    id = callId,
                    callerUid = currentUserId,
                    callerName = caller.displayName,
                    calleeUid = calleeUid,
                    calleeName = calleeName,
                    conversationId = conversationId,
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    memberUids = listOf(currentUserId, calleeUid),
                )
                _activeCall.value = tempSession
                startRingingIfNeeded(callId, isIncoming = false)
                val manager = ensureRtcManager(callId, isCaller = true, members = tempSession.memberUids)
                manager.startSession(isVideo = callType == CallType.VIDEO)
                refreshExternalHeadsetFlag(manager)
                manager.createOffer { offerSdp ->
                    viewModelScope.launch {
                        socialRepo.setCallOffer(callId, offerSdp)
                    }
                }
                startObservingRemoteCandidates(callId, listenCaller = false, manager = manager)
            }.onFailure { err ->
                _callError.value = err.localizedMessage ?: "Impossible de lancer l'appel."
            }
        }
    }

    fun startGroupCall(
        caller: UserDirectoryEntry,
        conversation: Conversation,
        directoryUsers: List<UserDirectoryEntry>,
        callType: CallType,
    ) {
        val members = conversation.memberUids.distinct()
        if (members.size < 2) {
            _callError.value = "Le groupe doit compter au moins 2 membres."
            return
        }
        val namesMap = members.associateWith { uid ->
            when {
                uid == currentUserId -> caller.displayName.ifBlank { "Moi" }
                else -> directoryUsers.firstOrNull { it.uid == uid }?.displayName?.ifBlank { "Membre" }
                    ?: "Membre"
            }
        }
        viewModelScope.launch {
            resetLocalCallControlDefaults(
                isVideo = callType == CallType.VIDEO,
                stateText = "Appel de groupe • Attente des membres...",
            )
            hasJoinedCurrentGroupCall = true
            val result = socialRepo.createGroupCall(
                caller = caller,
                conversation = conversation,
                participantNames = namesMap,
                callType = callType,
            )
            result.onSuccess { callId ->
                val session = CallSession(
                    id = callId,
                    callerUid = currentUserId,
                    callerName = caller.displayName,
                    calleeUid = "GROUP",
                    calleeName = conversation.title.ifBlank { "Appel de groupe" },
                    conversationId = conversation.id,
                    conversationTitle = conversation.title.ifBlank { "Appel de groupe" },
                    isGroupCall = true,
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    memberUids = members,
                    joinedUids = listOf(currentUserId),
                    participantNames = namesMap,
                )
                _activeCall.value = session
                startRingingIfNeeded(callId, isIncoming = false)
                val manager = ensureRtcManager(callId, isCaller = true, members = members)
                manager.startGroupSession(isVideo = callType == CallType.VIDEO)
                refreshExternalHeadsetFlag(manager)
                startObservingMeshSignals(session, manager)
            }.onFailure { err ->
                hasJoinedCurrentGroupCall = false
                _callError.value = err.localizedMessage ?: "Impossible de démarrer l'appel de groupe."
            }
        }
    }

    fun joinExistingGroupCall(call: CallSession) {
        dismissedGroupCallIds.remove(call.id)
        _activeCall.value = call
        acceptIncomingCall()
    }

    fun acceptIncomingCall() {
        val call = _activeCall.value ?: return
        soundEngine.stopRinging()
        ringingCallId = null
        val isVideo = call.parsedCallType == CallType.VIDEO
        resetLocalCallControlDefaults(isVideo = isVideo, stateText = "Connexion...")
        startDurationTimerIfNeeded()

        if (call.isGroupCall) {
            val manager = ensureRtcManager(call.id, isCaller = false, members = call.memberUids)
            manager.startGroupSession(isVideo = isVideo)
            refreshExternalHeadsetFlag(manager)
            startObservingMeshSignals(call, manager)
            viewModelScope.launch {
                socialRepo.joinGroupCall(call.id)
                    .onSuccess { hasJoinedCurrentGroupCall = true }
                    .onFailure { _callError.value = it.localizedMessage ?: "Impossible de rejoindre l'appel." }
            }
            return
        }

        val offerSdp = call.offerSdp
        if (offerSdp.isNullOrBlank()) {
            _callError.value = "Initialisation de l'appel en cours..."
            return
        }
        val manager = ensureRtcManager(call.id, isCaller = false, members = call.memberUids)
        manager.startSession(isVideo = isVideo)
        refreshExternalHeadsetFlag(manager)
        handledOfferForCallId = call.id
        manager.handleOfferAndCreateAnswer(offerSdp) { answerSdp ->
            viewModelScope.launch {
                socialRepo.setCallAnswerAndAccept(call.id, answerSdp)
            }
        }
        startObservingRemoteCandidates(call.id, listenCaller = true, manager = manager)
    }

    fun declineOrHangUp() {
        val call = _activeCall.value ?: return
        if (call.isGroupCall) {
            val isJoined = currentUserId in call.joinedUids || hasJoinedCurrentGroupCall
            val othersJoined = call.joinedUids.any { it != currentUserId }
            val endForAll = (call.callerUid == currentUserId && !othersJoined) || (isJoined && !othersJoined)
            if (!isJoined) {
                dismissedGroupCallIds.add(call.id)
            }
            cleanupRtc()
            _activeCall.value = null
            if (isJoined || endForAll) {
                viewModelScope.launch {
                    socialRepo.leaveGroupCall(call.id, endCallForAll = endForAll)
                }
            }
            return
        }

        val nextStatus = if (call.calleeUid == currentUserId && call.parsedStatus == CallStatus.RINGING) {
            CallStatus.DECLINED
        } else {
            CallStatus.ENDED
        }
        cleanupRtc()
        _activeCall.value = null
        viewModelScope.launch {
            socialRepo.updateCallStatus(call.id, nextStatus)
        }
    }

    // region Microphone & Audio Controls
    fun toggleMute() {
        val call = _activeCall.value
        if (call != null && currentUserId in call.hostMutedUids) {
            _callError.value = "Votre micro est désactivé par l'hôte de l'appel."
            return
        }
        val next = !_isMuted.value
        _isMuted.value = next
        if (_isPushToTalk.value && !next) {
            _isPushToTalk.value = false
            _isPushToTalkPressed.value = false
        }
        rtcManager?.setMicMuted(next)
        if (call != null && call.isGroupCall) {
            viewModelScope.launch {
                socialRepo.setSelfMicMutedState(call.id, next)
            }
        }
    }

    fun setMicGain(gain: Float) {
        val clamped = gain.coerceIn(0.0f, 2.0f)
        _micGain.value = clamped
        rtcManager?.setMicGain(clamped)
    }

    fun setMicPreset(preset: MicCapturePreset) {
        _micPreset.value = preset
        rtcManager?.applyMicPreset(preset)
    }

    fun setAudioRoute(route: AudioOutputRoute) {
        _audioRoute.value = route
        _isSpeakerOn.value = (route == AudioOutputRoute.SPEAKER)
        rtcManager?.setAudioRoute(route)
    }

    fun toggleSpeaker() {
        val nextRoute = if (_audioRoute.value == AudioOutputRoute.SPEAKER) {
            AudioOutputRoute.EARPIECE
        } else {
            AudioOutputRoute.SPEAKER
        }
        setAudioRoute(nextRoute)
    }

    fun setPushToTalkEnabled(enabled: Boolean) {
        val call = _activeCall.value
        if (enabled && call != null && currentUserId in call.hostMutedUids) {
            _callError.value = "Micro bloqué par l'hôte."
            return
        }
        _isPushToTalk.value = enabled
        _isPushToTalkPressed.value = false
        val nextMuted = enabled
        _isMuted.value = nextMuted
        rtcManager?.setMicMuted(nextMuted)
        if (call != null && call.isGroupCall) {
            viewModelScope.launch {
                socialRepo.setSelfMicMutedState(call.id, nextMuted)
            }
        }
    }

    fun setPushToTalkPressed(pressed: Boolean) {
        if (!_isPushToTalk.value) return
        val call = _activeCall.value
        if (call != null && currentUserId in call.hostMutedUids) return
        _isPushToTalkPressed.value = pressed
        val muted = !pressed
        _isMuted.value = muted
        rtcManager?.setMicMuted(muted)
        if (call != null && call.isGroupCall) {
            viewModelScope.launch {
                socialRepo.setSelfMicMutedState(call.id, muted)
            }
        }
    }

    fun toggleHostMuteParticipant(targetUid: String) {
        val call = _activeCall.value ?: return
        if (call.callerUid != currentUserId || targetUid == currentUserId) return
        val next = call.hostMutedUids.toMutableSet().apply {
            if (targetUid in this) remove(targetUid) else add(targetUid)
        }.toList()
        viewModelScope.launch {
            socialRepo.setHostMutedUids(call.id, next)
        }
    }

    fun muteAllParticipantsExceptHost() {
        val call = _activeCall.value ?: return
        if (call.callerUid != currentUserId) return
        val others = call.joinedUids.filter { it != currentUserId }
        viewModelScope.launch {
            socialRepo.setHostMutedUids(call.id, others)
        }
    }

    fun unmuteAllParticipantsByHost() {
        val call = _activeCall.value ?: return
        if (call.callerUid != currentUserId) return
        viewModelScope.launch {
            socialRepo.setHostMutedUids(call.id, emptyList())
        }
    }

    fun toggleCamera() {
        val next = !_isCameraEnabled.value
        _isCameraEnabled.value = next
        rtcManager?.setCameraEnabled(next)
    }

    fun switchCamera() {
        rtcManager?.switchCamera()
    }
    // endregion

    private fun resetLocalCallControlDefaults(isVideo: Boolean, stateText: String) {
        _iceConnectionState.value = stateText
        _callDurationSeconds.value = 0L
        _isSpeakerOn.value = isVideo
        _audioRoute.value = if (isVideo) AudioOutputRoute.SPEAKER else AudioOutputRoute.EARPIECE
        _isMuted.value = false
        _isCameraEnabled.value = isVideo
        _micGain.value = 1.0f
        _micPreset.value = MicCapturePreset.STANDARD
        _isPushToTalk.value = false
        _isPushToTalkPressed.value = false
    }

    private fun refreshExternalHeadsetFlag(manager: WebRtcCallManager) {
        _hasExternalHeadset.value = manager.isExternalHeadsetAvailable()
    }

    private fun startRingingIfNeeded(callId: String, isIncoming: Boolean) {
        if (ringingCallId == callId) return
        ringingCallId = callId
        viewModelScope.launch {
            val prefs = try {
                settingsFlow.first()
            } catch (_: Exception) {
                YamiUserSettings()
            }
            if (ringingCallId == callId) {
                soundEngine.startRinging(
                    scope = viewModelScope,
                    isIncoming = isIncoming,
                    playTone = prefs.callRingtoneEnabled,
                    vibrate = prefs.callVibrationEnabled,
                )
            }
        }
    }

    private fun startDurationTimerIfNeeded() {
        if (durationTimerJob?.isActive == true) return
        durationTimerJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive) {
                _callDurationSeconds.value = (System.currentTimeMillis() - startedAt) / 1000L
                delay(1000L)
            }
        }
    }

    private fun handleCallUpdate(call: CallSession) {
        val isCaller = call.callerUid == currentUserId
        if (call.parsedStatus == CallStatus.ACCEPTED) {
            soundEngine.stopRinging()
            ringingCallId = null
            startDurationTimerIfNeeded()
        }

        if (currentUserId in call.hostMutedUids && !_isMuted.value) {
            _isMuted.value = true
            _isPushToTalkPressed.value = false
            rtcManager?.setMicMuted(true)
        }

        if (call.isGroupCall) {
            val manager = rtcManager
            if (manager != null && (currentUserId in call.joinedUids || hasJoinedCurrentGroupCall)) {
                reconcileGroupMeshPeers(call, manager)
            }
            return
        }

        if (isCaller && call.parsedStatus == CallStatus.ACCEPTED &&
            !call.answerSdp.isNullOrBlank() && handledAnswerForCallId != call.id
        ) {
            handledAnswerForCallId = call.id
            _iceConnectionState.value = "Connexion établie..."
            rtcManager?.setRemoteAnswer(call.answerSdp)
        }
    }

    private fun reconcileGroupMeshPeers(call: CallSession, manager: WebRtcCallManager) {
        val activePeers = call.joinedUids.filter { it != currentUserId }.toSet()
        activePeers.forEach { remoteUid ->
            if (!manager.hasMeshPeer(remoteUid) && currentUserId > remoteUid) {
                manager.createMeshOffer(
                    remoteUid = remoteUid,
                    onIceCandidate = { cand ->
                        viewModelScope.launch {
                            socialRepo.sendMeshSignal(
                                callId = call.id,
                                toUid = remoteUid,
                                signalType = "ICE",
                                payload = cand.sdp,
                                memberUids = call.memberUids,
                                sdpMid = cand.sdpMid ?: "",
                                sdpMLineIndex = cand.sdpMLineIndex,
                            )
                        }
                    },
                    onConnectionState = { state -> updateMeshConnectionLabel(state) },
                    onOfferCreated = { sdp ->
                        viewModelScope.launch {
                            socialRepo.sendMeshSignal(
                                callId = call.id,
                                toUid = remoteUid,
                                signalType = "OFFER",
                                payload = sdp,
                                memberUids = call.memberUids,
                            )
                        }
                    },
                )
            }
        }
        call.memberUids.filter { it != currentUserId && it !in activePeers }.forEach { leftUid ->
            if (manager.hasMeshPeer(leftUid)) {
                manager.removeMeshPeer(leftUid)
            }
        }
    }

    private fun updateMeshConnectionLabel(state: PeerConnection.IceConnectionState) {
        _iceConnectionState.value = when (state) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                startDurationTimerIfNeeded()
                "Connecté en groupe"
            }
            PeerConnection.IceConnectionState.CHECKING -> "Connexion au groupe..."
            PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnexion..."
            else -> _iceConnectionState.value
        }
    }

    private fun startObservingMeshSignals(call: CallSession, manager: WebRtcCallManager) {
        meshObserverJob?.cancel()
        handledMeshSignalIds.clear()
        meshObserverJob = viewModelScope.launch {
            socialRepo.observeMeshSignals(call.id, currentUserId)
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                }
                .collect { signals ->
                    signals.forEach { sig ->
                        if (sig.id in handledMeshSignalIds) return@forEach
                        handledMeshSignalIds.add(sig.id)
                        when (sig.signalType) {
                            "OFFER" -> {
                                manager.handleMeshOffer(
                                    remoteUid = sig.fromUid,
                                    offerSdp = sig.payload,
                                    onIceCandidate = { cand ->
                                        viewModelScope.launch {
                                            socialRepo.sendMeshSignal(
                                                callId = call.id,
                                                toUid = sig.fromUid,
                                                signalType = "ICE",
                                                payload = cand.sdp,
                                                memberUids = call.memberUids,
                                                sdpMid = cand.sdpMid ?: "",
                                                sdpMLineIndex = cand.sdpMLineIndex,
                                            )
                                        }
                                    },
                                    onConnectionState = { st -> updateMeshConnectionLabel(st) },
                                    onAnswerCreated = { answerSdp ->
                                        viewModelScope.launch {
                                            socialRepo.sendMeshSignal(
                                                callId = call.id,
                                                toUid = sig.fromUid,
                                                signalType = "ANSWER",
                                                payload = answerSdp,
                                                memberUids = call.memberUids,
                                            )
                                        }
                                    },
                                )
                            }
                            "ANSWER" -> manager.setMeshAnswer(sig.fromUid, sig.payload)
                            "ICE" -> manager.addMeshIceCandidate(sig.fromUid, sig.sdpMid, sig.sdpMLineIndex, sig.payload)
                        }
                    }
                }
        }
    }

    private fun ensureRtcManager(
        callId: String,
        isCaller: Boolean,
        members: List<String>,
    ): WebRtcCallManager {
        rtcManager?.let { return it }
        val created = WebRtcCallManager(
            context = appContext,
            onLocalIceCandidate = { candidate ->
                viewModelScope.launch {
                    socialRepo.addIceCandidate(callId, isCaller, members, candidate)
                }
            },
            onConnectionStateChanged = { state ->
                _iceConnectionState.value = when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        startDurationTimerIfNeeded()
                        "Connecté"
                    }
                    PeerConnection.IceConnectionState.CHECKING -> "Connexion en cours..."
                    PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnexion..."
                    PeerConnection.IceConnectionState.FAILED,
                    PeerConnection.IceConnectionState.CLOSED -> "Terminé"
                    else -> "Sonnerie..."
                }
            },
        )
        rtcManager = created
        return created
    }

    private fun startObservingRemoteCandidates(
        callId: String,
        listenCaller: Boolean,
        manager: WebRtcCallManager,
    ) {
        iceObserverJob?.cancel()
        addedCandidateIds.clear()
        iceObserverJob = viewModelScope.launch {
            socialRepo.observeRemoteIceCandidates(callId, currentUserId, listenCaller)
                .catch { err ->
                    if (isPureCancellation(err)) throw err
                }
                .collect { records ->
                    records.forEach { rec ->
                        if (rec.id !in addedCandidateIds && rec.candidate.isNotBlank()) {
                            addedCandidateIds.add(rec.id)
                            manager.addRemoteIceCandidate(rec.sdpMid, rec.sdpMLineIndex, rec.candidate)
                        }
                    }
                }
        }
    }

    private fun cleanupRtc() {
        soundEngine.stopRinging()
        ringingCallId = null
        durationTimerJob?.cancel()
        durationTimerJob = null
        _callDurationSeconds.value = 0L
        iceObserverJob?.cancel()
        iceObserverJob = null
        meshObserverJob?.cancel()
        meshObserverJob = null
        handledOfferForCallId = null
        handledAnswerForCallId = null
        hasJoinedCurrentGroupCall = false
        addedCandidateIds.clear()
        handledMeshSignalIds.clear()
        rtcManager?.dispose()
        rtcManager = null
    }

    override fun onCleared() {
        super.onCleared()
        cleanupRtc()
    }
}
