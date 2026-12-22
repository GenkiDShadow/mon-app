package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AudioOutputRoute
import com.example.core.CallQualityState
import com.example.core.CallSoundEngine
import com.example.core.MicCapturePreset
import com.example.core.NetworkMonitor
import com.example.core.WebRtcCallManager
import com.example.core.YamiAppVisibilityTracker
import com.example.core.YamiCallService
import com.example.core.YamiNotificationHelper
import com.example.core.YamiUserSettings
import com.example.data.SocialAndCallRepository
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Conversation
import com.example.model.UserDirectoryEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

class CallViewModel(
    private val appContext: Context,
    private val socialRepo: SocialAndCallRepository,
    private val currentUserId: String,
    private val settingsFlow: Flow<YamiUserSettings> = flowOf(YamiUserSettings()),
    private val blockedUidsFlow: Flow<List<String>> = flowOf(emptyList()),
) : ViewModel() {

    private val _activeCall = MutableStateFlow<CallSession?>(null)
    val activeCall: StateFlow<CallSession?> = _activeCall.asStateFlow()

    private val _activeGroupCallsByConversation = MutableStateFlow<Map<String, CallSession>>(emptyMap())
    val activeGroupCallsByConversation: StateFlow<Map<String, CallSession>> = _activeGroupCallsByConversation.asStateFlow()

    private val _iceConnectionState = MutableStateFlow("Initialisation...")
    val iceConnectionState: StateFlow<String> = _iceConnectionState.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0L)
    val callDurationSeconds: StateFlow<Long> = _callDurationSeconds.asStateFlow()

    private val _callQuality = MutableStateFlow(CallQualityState())
    val callQuality: StateFlow<CallQualityState> = _callQuality.asStateFlow()

    private val _isMinimized = MutableStateFlow(false)
    val isMinimized: StateFlow<Boolean> = _isMinimized.asStateFlow()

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
    private var durationTimerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var directConnectTimeoutJob: Job? = null
    private var networkObserverJob: Job? = null
    private var statsPollingJob: Job? = null
    private var isIceConnected: Boolean = false
    private var ringingCallId: String? = null
    private var lastHandledOfferSdp: String? = null
    private var lastHandledAnswerSdp: String? = null
    private var pendingAutoAcceptCallId: String? = null
    private var hasJoinedCurrentGroupCall: Boolean = false
    private val addedCandidateIds = mutableSetOf<String>()
    private val dismissedGroupCallIds = mutableSetOf<String>()

    private val meshCoordinator = GroupCallMeshCoordinator(
        socialRepo = socialRepo,
        scope = viewModelScope,
        currentUserId = currentUserId,
        onConnectionStateLabel = { label ->
            _iceConnectionState.value = label
            updateForegroundServiceNotification(label)
        },
        onConnectedStarted = {
            startDurationTimerIfNeeded()
            startStatsPollingIfNeeded()
        },
        onPeerFailed = {
            _callError.value = "Connexion directe impossible avec un participant sur ce réseau."
        },
    )

    init {
        viewModelScope.launch {
            combine(
                socialRepo.observeMyCalls(currentUserId)
                    .catch { err ->
                        if (isPureCancellation(err)) throw err
                        Log.w("CallVM", "Observe calls error", err)
                    },
                blockedUidsFlow.catch { err ->
                    if (isPureCancellation(err)) throw err
                    emit(emptyList())
                },
            ) { calls, blocked -> calls to blocked.toSet() }
                .collect { (calls, blockedSet) ->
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
                                call.callerUid !in blockedSet &&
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
                            _isMinimized.value = false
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
                                startRingTimeout(incoming.id, isCaller = false)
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

    fun setMinimized(minimized: Boolean) {
        _isMinimized.value = minimized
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
                startRingTimeout(callId, isCaller = true)
                val manager = ensureRtcManager(callId, isCaller = true, members = tempSession.memberUids)
                manager.startSession(isVideo = callType == CallType.VIDEO)
                refreshExternalHeadsetFlag(manager)
                startCallForegroundService(tempSession, "Sonnerie en cours...")
                startNetworkHandoverObserver()
                manager.createOffer { offerSdp ->
                    lastHandledOfferSdp = offerSdp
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
                startCallForegroundService(session, "Attente des membres...")
                startNetworkHandoverObserver()
                meshCoordinator.startObservingSignals(session, manager)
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
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        YamiNotificationHelper.cancelCallNotification(appContext, call.id)

        val isVideo = call.parsedCallType == CallType.VIDEO
        resetLocalCallControlDefaults(isVideo = isVideo, stateText = "Connexion...")
        startDurationTimerIfNeeded()

        if (call.isGroupCall) {
            val manager = ensureRtcManager(call.id, isCaller = false, members = call.memberUids)
            manager.startGroupSession(isVideo = isVideo)
            refreshExternalHeadsetFlag(manager)
            startCallForegroundService(call, "Connecté au groupe")
            startNetworkHandoverObserver()
            startStatsPollingIfNeeded()
            meshCoordinator.startObservingSignals(call, manager)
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
        startCallForegroundService(call, "Connexion directe...")
        startNetworkHandoverObserver()
        startDirectConnectTimeout(call.id)
        lastHandledOfferSdp = offerSdp
        manager.handleOfferAndCreateAnswer(offerSdp) { answerSdp ->
            lastHandledAnswerSdp = answerSdp
            viewModelScope.launch {
                socialRepo.setCallAnswerAndAccept(call.id, answerSdp)
            }
        }
        startObservingRemoteCandidates(call.id, listenCaller = true, manager = manager)
    }

    fun declineOrHangUp() {
        val call = _activeCall.value ?: return
        YamiNotificationHelper.cancelCallNotification(appContext, call.id)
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
        _callQuality.value = CallQualityState()
        _isMinimized.value = false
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
        if (isIncoming && !YamiAppVisibilityTracker.isAppInForeground) return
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

    private fun startRingTimeout(callId: String, isCaller: Boolean) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(RING_TIMEOUT_MS)
            val current = _activeCall.value
            if (current != null && current.id == callId && current.parsedStatus == CallStatus.RINGING) {
                if (isCaller) {
                    _callError.value = "Aucune réponse."
                }
                YamiNotificationHelper.cancelCallNotification(appContext, callId)
                cleanupRtc()
                _activeCall.value = null
                if (!current.isGroupCall) {
                    socialRepo.updateCallStatus(callId, CallStatus.ENDED)
                }
            }
        }
    }

    private fun startDirectConnectTimeout(callId: String) {
        directConnectTimeoutJob?.cancel()
        directConnectTimeoutJob = viewModelScope.launch {
            delay(DIRECT_CONNECT_TIMEOUT_MS)
            val current = _activeCall.value
            if (current != null && current.id == callId && !current.isGroupCall && !isIceConnected) {
                failDirectCall(
                    call = current,
                    message = "Connexion directe impossible sur ce réseau (délai dépassé).",
                )
            }
        }
    }

    private fun failDirectCall(call: CallSession, message: String) {
        if (_activeCall.value?.id != call.id) return
        _iceConnectionState.value = "Connexion directe impossible"
        _callError.value = message
        YamiNotificationHelper.cancelCallNotification(appContext, call.id)
        cleanupRtc()
        _activeCall.value = null
        if (!call.isGroupCall) {
            viewModelScope.launch {
                socialRepo.updateCallStatus(call.id, CallStatus.ENDED)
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

    private fun startStatsPollingIfNeeded() {
        if (statsPollingJob?.isActive == true) return
        statsPollingJob = viewModelScope.launch {
            while (isActive) {
                rtcManager?.sampleCallQuality { quality ->
                    _callQuality.value = quality
                }
                delay(4_000L)
            }
        }
    }

    private fun startNetworkHandoverObserver() {
        if (networkObserverJob?.isActive == true) return
        networkObserverJob = viewModelScope.launch {
            var lastToken: String? = null
            NetworkMonitor.observeNetworkTokens(appContext).collect { token ->
                if (token == "NONE") {
                    lastToken = token
                    return@collect
                }
                val prev = lastToken
                lastToken = token
                val call = _activeCall.value ?: return@collect
                val mgr = rtcManager ?: return@collect
                if (prev != null && prev != token && call.parsedStatus == CallStatus.ACCEPTED) {
                    _iceConnectionState.value = "Changement réseau • Reconnexion..."
                    updateForegroundServiceNotification("Reconnexion réseau...")
                    mgr.restartIce(
                        onNewOffer = { newOfferSdp ->
                            lastHandledOfferSdp = newOfferSdp
                            viewModelScope.launch {
                                socialRepo.setCallOffer(call.id, newOfferSdp)
                            }
                        },
                        onMeshOffer = { remoteUid, offerSdp ->
                            viewModelScope.launch {
                                socialRepo.sendMeshSignal(
                                    callId = call.id,
                                    toUid = remoteUid,
                                    signalType = "OFFER",
                                    payload = offerSdp,
                                    memberUids = call.memberUids,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    private fun startCallForegroundService(call: CallSession, statusLabel: String) {
        val label = when {
            call.isGroupCall -> call.conversationTitle.ifBlank { "Appel de groupe" }
            call.callerUid == currentUserId -> call.calleeName
            else -> call.callerName
        }.ifBlank { "Appel Yami" }
        YamiCallService.onHangupRequested = { declineOrHangUp() }
        YamiCallService.startOrUpdate(
            context = appContext,
            callerName = label,
            statusText = statusLabel,
            isVideo = call.parsedCallType == CallType.VIDEO,
        )
    }

    private fun updateForegroundServiceNotification(statusLabel: String) {
        val call = _activeCall.value ?: return
        if (rtcManager == null) return
        startCallForegroundService(call, statusLabel)
    }

    private fun handleCallUpdate(call: CallSession) {
        val isCaller = call.callerUid == currentUserId
        if (call.parsedStatus == CallStatus.ACCEPTED) {
            soundEngine.stopRinging()
            ringingCallId = null
            ringTimeoutJob?.cancel()
            ringTimeoutJob = null
            startDurationTimerIfNeeded()
            startStatsPollingIfNeeded()
        }

        if (currentUserId in call.hostMutedUids && !_isMuted.value) {
            _isMuted.value = true
            _isPushToTalkPressed.value = false
            rtcManager?.setMicMuted(true)
        }

        if (call.isGroupCall) {
            val manager = rtcManager
            if (manager != null && (currentUserId in call.joinedUids || hasJoinedCurrentGroupCall)) {
                meshCoordinator.reconcilePeers(call, manager)
            }
            return
        }

        if (isCaller && call.parsedStatus == CallStatus.ACCEPTED &&
            !call.answerSdp.isNullOrBlank() && call.answerSdp != lastHandledAnswerSdp
        ) {
            lastHandledAnswerSdp = call.answerSdp
            _iceConnectionState.value = "Connexion directe..."
            startDirectConnectTimeout(call.id)
            rtcManager?.setRemoteAnswer(call.answerSdp)
        } else if (!isCaller && call.parsedStatus == CallStatus.ACCEPTED &&
            !call.offerSdp.isNullOrBlank() && call.offerSdp != lastHandledOfferSdp
        ) {
            lastHandledOfferSdp = call.offerSdp
            rtcManager?.handleOfferAndCreateAnswer(call.offerSdp) { answerSdp ->
                lastHandledAnswerSdp = answerSdp
                viewModelScope.launch {
                    socialRepo.setCallAnswerAndAccept(call.id, answerSdp)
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
                val label = when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        isIceConnected = true
                        directConnectTimeoutJob?.cancel()
                        directConnectTimeoutJob = null
                        startDurationTimerIfNeeded()
                        startStatsPollingIfNeeded()
                        "Connecté"
                    }
                    PeerConnection.IceConnectionState.CHECKING -> "Connexion directe..."
                    PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnexion directe..."
                    PeerConnection.IceConnectionState.FAILED -> {
                        val current = _activeCall.value
                        if (current != null && !current.isGroupCall) {
                            viewModelScope.launch {
                                failDirectCall(
                                    call = current,
                                    message = "Connexion directe impossible sur ce réseau.",
                                )
                            }
                        }
                        "Connexion directe impossible"
                    }
                    PeerConnection.IceConnectionState.CLOSED -> "Terminé"
                    else -> "Sonnerie..."
                }
                _iceConnectionState.value = label
                updateForegroundServiceNotification(label)
            },
            onAudioDevicesChanged = { externalAvailable ->
                _hasExternalHeadset.value = externalAvailable
                if (externalAvailable && _audioRoute.value == AudioOutputRoute.EARPIECE) {
                    setAudioRoute(AudioOutputRoute.BLUETOOTH)
                } else if (!externalAvailable && _audioRoute.value == AudioOutputRoute.BLUETOOTH) {
                    val fallback = if (_activeCall.value?.parsedCallType == CallType.VIDEO) {
                        AudioOutputRoute.SPEAKER
                    } else {
                        AudioOutputRoute.EARPIECE
                    }
                    setAudioRoute(fallback)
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
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        directConnectTimeoutJob?.cancel()
        directConnectTimeoutJob = null
        isIceConnected = false
        durationTimerJob?.cancel()
        durationTimerJob = null
        statsPollingJob?.cancel()
        statsPollingJob = null
        networkObserverJob?.cancel()
        networkObserverJob = null
        _callDurationSeconds.value = 0L
        _callQuality.value = CallQualityState()
        _isMinimized.value = false
        iceObserverJob?.cancel()
        iceObserverJob = null
        meshCoordinator.reset()
        lastHandledOfferSdp = null
        lastHandledAnswerSdp = null
        hasJoinedCurrentGroupCall = false
        addedCandidateIds.clear()
        YamiCallService.onHangupRequested = null
        YamiCallService.stop(appContext)
        rtcManager?.dispose()
        rtcManager = null
    }

    override fun onCleared() {
        super.onCleared()
        cleanupRtc()
    }

    private companion object {
        const val RING_TIMEOUT_MS = 45_000L
        const val DIRECT_CONNECT_TIMEOUT_MS = 20_000L
    }
}
