package com.example.ui.viewmodel

import com.example.core.WebRtcCallManager
import com.example.data.SocialAndCallRepository
import com.example.model.CallSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection

internal class GroupCallMeshCoordinator(
    private val socialRepo: SocialAndCallRepository,
    private val scope: CoroutineScope,
    private val currentUserId: String,
    private val onConnectionStateLabel: (String) -> Unit,
    private val onConnectedStarted: () -> Unit,
    private val onPeerFailed: (String) -> Unit = {},
) {
    private var meshObserverJob: Job? = null
    private val handledMeshSignalIds = mutableSetOf<String>()

    fun reconcilePeers(call: CallSession, manager: WebRtcCallManager) {
        val activePeers = call.joinedUids.filter { it != currentUserId }.toSet()
        activePeers.forEach { remoteUid ->
            if (!manager.hasMeshPeer(remoteUid) && currentUserId > remoteUid) {
                manager.createMeshOffer(
                    remoteUid = remoteUid,
                    onIceCandidate = { cand ->
                        scope.launch {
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
                    onConnectionState = { state -> updateConnectionLabel(remoteUid, manager, state) },
                    onOfferCreated = { sdp ->
                        scope.launch {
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

    fun startObservingSignals(call: CallSession, manager: WebRtcCallManager) {
        meshObserverJob?.cancel()
        handledMeshSignalIds.clear()
        meshObserverJob = scope.launch {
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
                                        scope.launch {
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
                                    onConnectionState = { st -> updateConnectionLabel(sig.fromUid, manager, st) },
                                    onAnswerCreated = { answerSdp ->
                                        scope.launch {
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

    private fun updateConnectionLabel(
        remoteUid: String,
        manager: WebRtcCallManager,
        state: PeerConnection.IceConnectionState,
    ) {
        when (state) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                onConnectedStarted()
                onConnectionStateLabel("Connecté en groupe")
            }
            PeerConnection.IceConnectionState.CHECKING -> onConnectionStateLabel("Connexion directe au groupe...")
            PeerConnection.IceConnectionState.DISCONNECTED -> onConnectionStateLabel("Reconnexion directe...")
            PeerConnection.IceConnectionState.FAILED -> {
                scope.launch {
                    manager.removeMeshPeer(remoteUid)
                }
                onConnectionStateLabel("Connexion directe impossible avec un participant")
                onPeerFailed(remoteUid)
            }
            PeerConnection.IceConnectionState.CLOSED -> {
                scope.launch {
                    manager.removeMeshPeer(remoteUid)
                }
            }
            else -> Unit
        }
    }

    fun reset() {
        meshObserverJob?.cancel()
        meshObserverJob = null
        handledMeshSignalIds.clear()
    }
}
