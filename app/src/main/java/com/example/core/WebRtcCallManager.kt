package com.example.core

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

enum class MicCapturePreset(
    val label: String,
    val subtitle: String,
    val echoCancellation: Boolean,
    val noiseSuppression: Boolean,
    val autoGainControl: Boolean,
    val highPassFilter: Boolean,
) {
    STANDARD(
        label = "Voix claire (Standard)",
        subtitle = "Équilibre naturel avec anti-écho",
        echoCancellation = true,
        noiseSuppression = true,
        autoGainControl = true,
        highPassFilter = true,
    ),
    NOISE_SUPPRESSION(
        label = "Anti-bruit avancé",
        subtitle = "Filtre actif pour environnement bruyant",
        echoCancellation = true,
        noiseSuppression = true,
        autoGainControl = false,
        highPassFilter = true,
    ),
    STUDIO(
        label = "Capture Studio",
        subtitle = "Large dynamique pour musique ou voix pure",
        echoCancellation = true,
        noiseSuppression = false,
        autoGainControl = false,
        highPassFilter = false,
    ),
}

enum class AudioOutputRoute(val label: String) {
    EARPIECE("Téléphone"),
    SPEAKER("Haut-parleur"),
    BLUETOOTH("Casque / Bluetooth"),
}

enum class CallQualityLevel(val label: String) {
    EXCELLENT("Excellente"),
    FAIR("Correcte"),
    POOR("Faible"),
    UNKNOWN("Mesure..."),
}

data class CallQualityState(
    val level: CallQualityLevel = CallQualityLevel.UNKNOWN,
    val rttMs: Int? = null,
    val packetLossPct: Double? = null,
)

class WebRtcCallManager(
    context: Context,
    private val onLocalIceCandidate: (IceCandidate) -> Unit,
    private val onConnectionStateChanged: (PeerConnection.IceConnectionState) -> Unit,
    private val onAudioDevicesChanged: ((Boolean) -> Unit)? = null,
) {
    private val appContext = context.applicationContext
    val eglBase: EglBase = EglBase.create()

    private val rtcLock = Any()
    private val disposed = AtomicBoolean(false)

    private val peerConnectionFactory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    // Multi-peer mesh support for Group Calls
    private val groupPeers = ConcurrentHashMap<String, PeerConnection>()
    private val groupPendingCandidates = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val groupRemoteDescSet = ConcurrentHashMap<String, Boolean>()
    private val groupRemoteVideoTracks = ConcurrentHashMap<String, VideoTrack>()
    private val groupRemoteRenderers = ConcurrentHashMap<String, SurfaceViewRenderer>()

    private var currentMicMuted: Boolean = false
    private var currentMicGain: Float = 1.0f
    private var currentPreset: MicCapturePreset = MicCapturePreset.STANDARD

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerState: Boolean = false
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false
    private var lastAppliedAnswerSdp: String? = null

    init {
        ensureFactoryInitialized(appContext)
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    fun startSession(isVideo: Boolean) {
        if (disposed.get()) return
        synchronized(rtcLock) {
            if (disposed.get()) return
            configureAudioForCall(speakerOn = isVideo)
            registerAudioDeviceCallback()
            createPeerConnectionIfNeeded()
            if (localAudioTrack == null) {
                setupLocalAudio(currentPreset)
            }
            if (isVideo && localVideoTrack == null) {
                setupLocalVideo()
            }
        }
    }

    fun startGroupSession(isVideo: Boolean) {
        if (disposed.get()) return
        synchronized(rtcLock) {
            if (disposed.get()) return
            configureAudioForCall(speakerOn = isVideo)
            registerAudioDeviceCallback()
            if (localAudioTrack == null) {
                setupLocalAudio(currentPreset)
            }
            if (isVideo && localVideoTrack == null) {
                setupLocalVideo()
            }
        }
    }

    fun attachRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        if (disposed.get()) return
        synchronized(rtcLock) {
            if (disposed.get()) return
            localRenderer?.let { old -> runCatching { localVideoTrack?.removeSink(old) } }
            remoteRenderer?.let { old -> runCatching { remoteVideoTrack?.removeSink(old) } }
            localRenderer = local
            remoteRenderer = remote
            if (local != null) {
                runCatching { localVideoTrack?.addSink(local) }
            }
            if (remote != null) {
                runCatching { remoteVideoTrack?.addSink(remote) }
            }
        }
    }

    fun attachLocalRenderer(local: SurfaceViewRenderer?) {
        if (disposed.get()) return
        synchronized(rtcLock) {
            if (disposed.get()) return
            localRenderer?.let { old -> runCatching { localVideoTrack?.removeSink(old) } }
            localRenderer = local
            if (local != null) {
                runCatching { localVideoTrack?.addSink(local) }
            }
        }
    }

    fun attachGroupRemoteRenderer(remoteUid: String, renderer: SurfaceViewRenderer?) {
        if (disposed.get()) return
        if (renderer == null) {
            groupRemoteRenderers.remove(remoteUid)?.let { old ->
                runCatching { groupRemoteVideoTracks[remoteUid]?.removeSink(old) }
            }
            return
        }
        groupRemoteRenderers[remoteUid]?.let { old ->
            runCatching { groupRemoteVideoTracks[remoteUid]?.removeSink(old) }
        }
        groupRemoteRenderers[remoteUid] = renderer
        runCatching { groupRemoteVideoTracks[remoteUid]?.addSink(renderer) }
    }

    fun createOffer(onOfferCreated: (String) -> Unit) {
        if (disposed.get()) return
        val pc = peerConnection ?: return
        val constraints = MediaConstraints()
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null || disposed.get()) return
                pc.setLocalDescription(NoOpSdpObserver(), desc)
                onOfferCreated(desc.description)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(err: String?) {
                Log.w(TAG, "createOffer failed: $err")
            }
            override fun onSetFailure(err: String?) = Unit
        }, constraints)
    }

    fun handleOfferAndCreateAnswer(offerSdp: String, onAnswerCreated: (String) -> Unit) {
        if (disposed.get()) return
        val pc = peerConnection ?: return
        val offerDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                if (disposed.get()) return
                synchronized(rtcLock) {
                    remoteDescriptionSet = true
                    flushPendingCandidates()
                }
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null || disposed.get()) return
                        pc.setLocalDescription(NoOpSdpObserver(), answerDesc)
                        onAnswerCreated(answerDesc.description)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(err: String?) {
                        Log.w(TAG, "createAnswer failed: $err")
                    }
                    override fun onSetFailure(err: String?) = Unit
                }, MediaConstraints())
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(err: String?) = Unit
            override fun onSetFailure(err: String?) {
                Log.w(TAG, "setRemoteDescription offer failed: $err")
            }
        }, offerDesc)
    }

    fun setRemoteAnswer(answerSdp: String) {
        if (disposed.get()) return
        val pc = peerConnection ?: return
        if (lastAppliedAnswerSdp == answerSdp) return
        lastAppliedAnswerSdp = answerSdp
        val answerDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                if (disposed.get()) return
                synchronized(rtcLock) {
                    remoteDescriptionSet = true
                    flushPendingCandidates()
                }
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(err: String?) = Unit
            override fun onSetFailure(err: String?) {
                Log.w(TAG, "setRemoteAnswer failed: $err")
            }
        }, answerDesc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateStr: String) {
        if (disposed.get()) return
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        synchronized(rtcLock) {
            if (disposed.get()) return
            if (remoteDescriptionSet) {
                peerConnection?.addIceCandidate(candidate)
            } else {
                pendingRemoteCandidates.add(candidate)
            }
        }
    }

    fun restartIce(
        onNewOffer: (String) -> Unit,
        onMeshOffer: ((remoteUid: String, offerSdp: String) -> Unit)? = null,
    ) {
        if (disposed.get()) return
        val pc = peerConnection
        if (pc != null) {
            runCatching {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
                }
                pc.restartIce()
                pc.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc == null || disposed.get()) return
                        pc.setLocalDescription(NoOpSdpObserver(), desc)
                        onNewOffer(desc.description)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(err: String?) = Unit
                    override fun onSetFailure(err: String?) = Unit
                }, constraints)
            }
        }
        if (onMeshOffer != null) {
            groupPeers.forEach { (remoteUid, meshPc) ->
                runCatching {
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
                    }
                    meshPc.restartIce()
                    meshPc.createOffer(object : SdpObserver {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            if (desc == null || disposed.get()) return
                            meshPc.setLocalDescription(NoOpSdpObserver(), desc)
                            onMeshOffer(remoteUid, desc.description)
                        }
                        override fun onSetSuccess() = Unit
                        override fun onCreateFailure(err: String?) = Unit
                        override fun onSetFailure(err: String?) = Unit
                    }, constraints)
                }
            }
        }
    }

    fun sampleCallQuality(onResult: (CallQualityState) -> Unit) {
        if (disposed.get()) return
        val pc = peerConnection ?: groupPeers.values.firstOrNull() ?: return
        runCatching {
            pc.getStats { report ->
                if (disposed.get()) return@getStats
                var bestRttMs: Int? = null
                var totalReceived = 0L
                var totalLost = 0L
                report.statsMap.values.forEach { stats ->
                    when (stats.type) {
                        "candidate-pair" -> {
                            val state = stats.members["state"] as? String
                            val nominated = stats.members["nominated"] as? Boolean == true
                            val rttSec = (stats.members["currentRoundTripTime"] as? Number)?.toDouble()
                            if (rttSec != null && (nominated || state == "succeeded")) {
                                bestRttMs = (rttSec * 1000.0).roundToInt().coerceAtLeast(1)
                            }
                        }
                        "inbound-rtp" -> {
                            val rx = (stats.members["packetsReceived"] as? Number)?.toLong() ?: 0L
                            val lost = (stats.members["packetsLost"] as? Number)?.toLong() ?: 0L
                            totalReceived += rx.coerceAtLeast(0L)
                            totalLost += lost.coerceAtLeast(0L)
                        }
                    }
                }
                val denom = totalReceived + totalLost
                val lossPct = if (denom > 0L) (totalLost.toDouble() / denom.toDouble()) * 100.0 else null
                val level = classifyCallQuality(bestRttMs, lossPct)
                onResult(
                    CallQualityState(
                        level = level,
                        rttMs = bestRttMs,
                        packetLossPct = lossPct,
                    )
                )
            }
        }
    }

    // region Group Mesh Peers
    fun hasMeshPeer(remoteUid: String): Boolean = groupPeers.containsKey(remoteUid)

    fun createMeshOffer(
        remoteUid: String,
        onIceCandidate: (IceCandidate) -> Unit,
        onConnectionState: (PeerConnection.IceConnectionState) -> Unit,
        onOfferCreated: (String) -> Unit,
    ) {
        val pc = ensureMeshPeerConnection(remoteUid, onIceCandidate, onConnectionState) ?: return
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(NoOpSdpObserver(), desc)
                onOfferCreated(desc.description)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(err: String?) {
                Log.w(TAG, "createMeshOffer failed for $remoteUid: $err")
            }
            override fun onSetFailure(err: String?) = Unit
        }, MediaConstraints())
    }

    fun handleMeshOffer(
        remoteUid: String,
        offerSdp: String,
        onIceCandidate: (IceCandidate) -> Unit,
        onConnectionState: (PeerConnection.IceConnectionState) -> Unit,
        onAnswerCreated: (String) -> Unit,
    ) {
        val pc = ensureMeshPeerConnection(remoteUid, onIceCandidate, onConnectionState) ?: return
        val offerDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                groupRemoteDescSet[remoteUid] = true
                flushMeshPendingCandidates(remoteUid, pc)
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null) return
                        pc.setLocalDescription(NoOpSdpObserver(), answerDesc)
                        onAnswerCreated(answerDesc.description)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(err: String?) {
                        Log.w(TAG, "createMeshAnswer failed for $remoteUid: $err")
                    }
                    override fun onSetFailure(err: String?) = Unit
                }, MediaConstraints())
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(err: String?) = Unit
            override fun onSetFailure(err: String?) {
                Log.w(TAG, "handleMeshOffer setRemoteDescription failed: $err")
            }
        }, offerDesc)
    }

    fun setMeshAnswer(remoteUid: String, answerSdp: String) {
        val pc = groupPeers[remoteUid] ?: return
        if (groupRemoteDescSet[remoteUid] == true) return
        val answerDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                groupRemoteDescSet[remoteUid] = true
                flushMeshPendingCandidates(remoteUid, pc)
            }
            override fun onCreateSuccess(desc: SessionDescription?) = Unit
            override fun onCreateFailure(err: String?) = Unit
            override fun onSetFailure(err: String?) {
                Log.w(TAG, "setMeshAnswer failed for $remoteUid: $err")
            }
        }, answerDesc)
    }

    fun addMeshIceCandidate(
        remoteUid: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidateStr: String,
    ) {
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateStr)
        val pc = groupPeers[remoteUid]
        if (pc != null && groupRemoteDescSet[remoteUid] == true) {
            pc.addIceCandidate(candidate)
        } else {
            val list = groupPendingCandidates.getOrPut(remoteUid) { mutableListOf() }
            synchronized(list) { list.add(candidate) }
        }
    }

    fun removeMeshPeer(remoteUid: String) {
        groupRemoteRenderers.remove(remoteUid)?.let { r ->
            groupRemoteVideoTracks[remoteUid]?.removeSink(r)
        }
        groupRemoteVideoTracks.remove(remoteUid)
        groupPendingCandidates.remove(remoteUid)
        groupRemoteDescSet.remove(remoteUid)
        groupPeers.remove(remoteUid)?.let { pc ->
            try {
                pc.close()
                pc.dispose()
            } catch (_: Exception) {
            }
        }
    }
    // endregion

    // region Microphone & Audio Routing Controls
    fun setMicMuted(muted: Boolean) {
        currentMicMuted = muted
        localAudioTrack?.setEnabled(!muted)
    }

    fun setMicGain(gain: Float) {
        val clamped = gain.coerceIn(0.0f, 2.0f)
        currentMicGain = clamped
        try {
            localAudioTrack?.setVolume(clamped.toDouble())
        } catch (_: Exception) {
        }
    }

    fun applyMicPreset(preset: MicCapturePreset) {
        currentPreset = preset
        val oldTrack = localAudioTrack
        val oldSource = audioSource

        val constraints = buildAudioConstraints(preset)
        val newSource = peerConnectionFactory.createAudioSource(constraints)
        val newTrack = peerConnectionFactory.createAudioTrack("ARDAMSa0_${System.currentTimeMillis()}", newSource)
        newTrack.setEnabled(!currentMicMuted)
        try {
            newTrack.setVolume(currentMicGain.toDouble())
        } catch (_: Exception) {
        }

        peerConnection?.senders?.forEach { sender ->
            if (sender.track()?.kind() == "audio") {
                sender.setTrack(newTrack, false)
            }
        }
        groupPeers.values.forEach { pc ->
            pc.senders.forEach { sender ->
                if (sender.track()?.kind() == "audio") {
                    sender.setTrack(newTrack, false)
                }
            }
        }

        localAudioTrack = newTrack
        audioSource = newSource

        try {
            oldTrack?.dispose()
            oldSource?.dispose()
        } catch (_: Exception) {
        }
    }

    fun setAudioRoute(route: AudioOutputRoute) {
        try {
            val am = audioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                val targetDevice = when (route) {
                    AudioOutputRoute.SPEAKER -> devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    AudioOutputRoute.BLUETOOTH -> devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    }
                    AudioOutputRoute.EARPIECE -> devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                }
                if (targetDevice != null) {
                    am.setCommunicationDevice(targetDevice)
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = (route == AudioOutputRoute.SPEAKER)
                }
            } else {
                @Suppress("DEPRECATION")
                when (route) {
                    AudioOutputRoute.SPEAKER -> {
                        try { am.stopBluetoothSco() } catch (_: Exception) {}
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = true
                    }
                    AudioOutputRoute.BLUETOOTH -> {
                        am.isSpeakerphoneOn = false
                        try {
                            am.startBluetoothSco()
                            am.isBluetoothScoOn = true
                        } catch (_: Exception) {
                        }
                    }
                    AudioOutputRoute.EARPIECE -> {
                        try { am.stopBluetoothSco() } catch (_: Exception) {}
                        am.isBluetoothScoOn = false
                        am.isSpeakerphoneOn = false
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun isExternalHeadsetAvailable(): Boolean {
        val am = audioManager ?: return false
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { info ->
                info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    info.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        setAudioRoute(if (enabled) AudioOutputRoute.SPEAKER else AudioOutputRoute.EARPIECE)
    }

    fun switchCamera() {
        try {
            videoCapturer?.switchCamera(null)
        } catch (_: Exception) {
        }
    }
    // endregion

    fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        synchronized(rtcLock) {
            unregisterAudioDeviceCallback()
            try {
                localRenderer?.let { r -> localVideoTrack?.removeSink(r) }
                remoteRenderer?.let { r -> remoteVideoTrack?.removeSink(r) }
                groupRemoteRenderers.forEach { (uid, r) ->
                    groupRemoteVideoTracks[uid]?.removeSink(r)
                }
            } catch (_: Exception) {
            }
            localRenderer = null
            remoteRenderer = null
            groupRemoteRenderers.clear()
            groupRemoteVideoTracks.clear()
            groupPendingCandidates.clear()
            groupRemoteDescSet.clear()
            groupPeers.values.forEach { pc ->
                try {
                    pc.close()
                    pc.dispose()
                } catch (_: Exception) {
                }
            }
            groupPeers.clear()

            try {
                videoCapturer?.stopCapture()
            } catch (_: Exception) {
            }
            try {
                videoCapturer?.dispose()
            } catch (_: Exception) {
            }
            videoCapturer = null
            try {
                surfaceTextureHelper?.dispose()
            } catch (_: Exception) {
            }
            surfaceTextureHelper = null
            try {
                localVideoTrack?.dispose()
                videoSource?.dispose()
                localAudioTrack?.dispose()
                audioSource?.dispose()
                peerConnection?.close()
                peerConnection?.dispose()
                peerConnectionFactory.dispose()
                eglBase.release()
            } catch (_: Exception) {
            }
            peerConnection = null
            localVideoTrack = null
            remoteVideoTrack = null
            localAudioTrack = null
            audioSource = null
            videoSource = null
            restoreAudio()
        }
    }

    private fun flushPendingCandidates() {
        val pc = peerConnection ?: return
        pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    private fun flushMeshPendingCandidates(remoteUid: String, pc: PeerConnection) {
        val list = groupPendingCandidates[remoteUid] ?: return
        synchronized(list) {
            list.forEach { pc.addIceCandidate(it) }
            list.clear()
        }
    }

    private fun buildIceConfig(): PeerConnection.RTCConfiguration {
        // Direct peer-to-peer WebRTC without external STUN/TURN servers or credentials.
        return PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
    }

    private fun ensureMeshPeerConnection(
        remoteUid: String,
        onIceCandidate: (IceCandidate) -> Unit,
        onConnectionState: (PeerConnection.IceConnectionState) -> Unit,
    ): PeerConnection? {
        groupPeers[remoteUid]?.let { return it }
        val pc = peerConnectionFactory.createPeerConnection(
            buildIceConfig(),
            object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    if (state != null) onConnectionState(state)
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null) onIceCandidate(candidate)
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) {
                    val track = stream?.videoTracks?.firstOrNull()
                    if (track != null) {
                        groupRemoteVideoTracks[remoteUid] = track
                        groupRemoteRenderers[remoteUid]?.let { track.addSink(it) }
                    }
                }
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(dc: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val mediaTrack = receiver?.track()
                    if (mediaTrack is VideoTrack) {
                        groupRemoteVideoTracks[remoteUid] = mediaTrack
                        groupRemoteRenderers[remoteUid]?.let { mediaTrack.addSink(it) }
                    }
                }
            },
        ) ?: return null

        localAudioTrack?.let { pc.addTrack(it, listOf("ARDAMS")) }
        localVideoTrack?.let { pc.addTrack(it, listOf("ARDAMS")) }
        groupPeers[remoteUid] = pc
        return pc
    }

    private fun createPeerConnectionIfNeeded() {
        if (peerConnection != null) return
        peerConnection = peerConnectionFactory.createPeerConnection(
            buildIceConfig(),
            object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    if (state != null) onConnectionStateChanged(state)
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null) onLocalIceCandidate(candidate)
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) {
                    val track = stream?.videoTracks?.firstOrNull()
                    if (track != null) {
                        remoteVideoTrack = track
                        remoteRenderer?.let { track.addSink(it) }
                    }
                }
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(dc: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val mediaTrack = receiver?.track()
                    if (mediaTrack is VideoTrack) {
                        remoteVideoTrack = mediaTrack
                        remoteRenderer?.let { mediaTrack.addSink(it) }
                    }
                }
            },
        )
    }

    private fun buildAudioConstraints(preset: MicCapturePreset): MediaConstraints =
        MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", preset.echoCancellation.toString()))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", preset.noiseSuppression.toString()))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", preset.autoGainControl.toString()))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", preset.highPassFilter.toString()))
        }

    private fun setupLocalAudio(preset: MicCapturePreset) {
        val source = peerConnectionFactory.createAudioSource(buildAudioConstraints(preset))
        val track = peerConnectionFactory.createAudioTrack("ARDAMSa0", source)
        track.setEnabled(!currentMicMuted)
        try {
            track.setVolume(currentMicGain.toDouble())
        } catch (_: Exception) {
        }
        audioSource = source
        localAudioTrack = track
        peerConnection?.addTrack(track, listOf("ARDAMS"))
    }

    private fun setupLocalVideo() {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val chosen = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull()
            ?: return
        val capturer = enumerator.createCapturer(chosen, null) ?: return
        val helper = SurfaceTextureHelper.create("YamiCaptureThread", eglBase.eglBaseContext)
        val source = peerConnectionFactory.createVideoSource(capturer.isScreencast)
        capturer.initialize(helper, appContext, source.capturerObserver)
        capturer.startCapture(640, 480, 24)
        val track = peerConnectionFactory.createVideoTrack("ARDAMSv0", source)
        track.setEnabled(true)

        videoCapturer = capturer
        surfaceTextureHelper = helper
        videoSource = source
        localVideoTrack = track
        localRenderer?.let { track.addSink(it) }
        peerConnection?.addTrack(track, listOf("ARDAMS"))
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        try {
            val am = audioManager ?: return
            previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            previousSpeakerState = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            setAudioRoute(if (speakerOn) AudioOutputRoute.SPEAKER else AudioOutputRoute.EARPIECE)
        } catch (_: Exception) {
        }
    }

    private fun registerAudioDeviceCallback() {
        val am = audioManager ?: return
        if (audioDeviceCallback != null) return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                onAudioDevicesChanged?.invoke(isExternalHeadsetAvailable())
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                onAudioDevicesChanged?.invoke(isExternalHeadsetAvailable())
            }
        }
        audioDeviceCallback = cb
        runCatching {
            am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        }
    }

    private fun unregisterAudioDeviceCallback() {
        val cb = audioDeviceCallback ?: return
        audioDeviceCallback = null
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(cb)
        }
    }

    private fun restoreAudio() {
        try {
            val am = audioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.stopBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = false
            }
            am.mode = previousAudioMode
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = previousSpeakerState
        } catch (_: Exception) {
        }
    }

    private class NoOpSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(err: String?) = Unit
        override fun onSetFailure(err: String?) = Unit
    }

    companion object {
        private const val TAG = "WebRtcCallManager"
        @Volatile
        private var initialized = false

        fun classifyCallQuality(rttMs: Int?, packetLossPct: Double?): CallQualityLevel {
            if (rttMs == null && packetLossPct == null) return CallQualityLevel.UNKNOWN
            val rtt = rttMs ?: 0
            val loss = packetLossPct ?: 0.0
            return when {
                rtt <= 150 && loss < 2.0 -> CallQualityLevel.EXCELLENT
                rtt <= 350 && loss < 6.0 -> CallQualityLevel.FAIR
                else -> CallQualityLevel.POOR
            }
        }

        fun ensureFactoryInitialized(context: Context) {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions()
                    )
                    initialized = true
                }
            }
        }
    }
}
