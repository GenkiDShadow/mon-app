package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AudioOutputRoute
import com.example.core.CallQualityLevel
import com.example.core.MicCapturePreset
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiGoldPrimary
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.viewmodel.CallViewModel
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallOverlayScreen(
    call: CallSession,
    viewModel: CallViewModel,
    currentUserId: String,
) {
    val iceState by viewModel.iceConnectionState.collectAsStateWithLifecycle()
    val durationSeconds by viewModel.callDurationSeconds.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsStateWithLifecycle()
    val isCameraEnabled by viewModel.isCameraEnabled.collectAsStateWithLifecycle()
    val micGain by viewModel.micGain.collectAsStateWithLifecycle()
    val micPreset by viewModel.micPreset.collectAsStateWithLifecycle()
    val audioRoute by viewModel.audioRoute.collectAsStateWithLifecycle()
    val isPushToTalk by viewModel.isPushToTalk.collectAsStateWithLifecycle()
    val isPushToTalkPressed by viewModel.isPushToTalkPressed.collectAsStateWithLifecycle()
    val hasExternalHeadset by viewModel.hasExternalHeadset.collectAsStateWithLifecycle()
    val callError by viewModel.callError.collectAsStateWithLifecycle()
    val callQuality by viewModel.callQuality.collectAsStateWithLifecycle()

    val isGroup = call.isGroupCall
    val isHost = call.callerUid == currentUserId
    val isHostMutedMe = currentUserId in call.hostMutedUids
    val isVideo = call.parsedCallType == CallType.VIDEO
    val peerName = if (isGroup) {
        call.conversationTitle.ifBlank { call.calleeName.ifBlank { "Appel de groupe" } }
    } else if (call.callerUid == currentUserId) {
        call.calleeName
    } else {
        call.callerName
    }
    val peerPhoto = if (call.callerUid == currentUserId) call.calleePhoto else call.callerPhoto

    var hasTappedAccept by remember(call.id) { mutableStateOf(false) }
    var showMicSheet by remember { mutableStateOf(false) }

    val isIncomingRinging = if (isGroup) {
        !isHost && currentUserId !in call.joinedUids && !hasTappedAccept && iceState == "Appel de groupe entrant..."
    } else {
        call.calleeUid == currentUserId && call.parsedStatus == CallStatus.RINGING && !hasTappedAccept
    }
    val isConnected = if (isGroup) {
        call.joinedUids.size > 1 || durationSeconds > 0L
    } else {
        call.parsedStatus == CallStatus.ACCEPTED || durationSeconds > 0L
    }

    val context = LocalContext.current
    val eglContext = viewModel.getEglContext()
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    val answerPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioGranted = grants[Manifest.permission.RECORD_AUDIO] == true
        val camGranted = !isVideo || grants[Manifest.permission.CAMERA] == true
        if (audioGranted && camGranted) {
            hasTappedAccept = true
            viewModel.acceptIncomingCall()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setAudioRoute(AudioOutputRoute.BLUETOOTH)
        }
    }

    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.attachVideoRenderers(null, null)
            localRenderer?.release()
            remoteRenderer?.release()
            localRenderer = null
            remoteRenderer = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(bg, primary.copy(alpha = 0.24f), bg))
            ),
    ) {
        // Video backgrounds: 1-to-1 vs Group Mesh Grid
        if (isVideo && !isIncomingRinging && eglContext != null) {
            if (isGroup) {
                val remoteJoinedUids = remember(call.joinedUids, currentUserId) {
                    call.joinedUids.filter { it != currentUserId }
                }
                if (remoteJoinedUids.isEmpty()) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglContext, null)
                                setMirror(true)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setEnableHardwareScaler(true)
                                localRenderer = this
                                viewModel.attachLocalVideoRenderer(this)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    GroupVideoTilesGrid(
                        remoteJoinedUids = remoteJoinedUids,
                        call = call,
                        eglContext = eglContext,
                        viewModel = viewModel,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(top = 136.dp, bottom = 152.dp, start = 12.dp, end = 12.dp),
                    )
                    // PiP local preview in group video call
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(width = 100.dp, height = 144.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceViewRenderer(ctx).apply {
                                    init(eglContext, null)
                                    setMirror(true)
                                    setZOrderMediaOverlay(true)
                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                    setEnableHardwareScaler(true)
                                    localRenderer = this
                                    viewModel.attachLocalVideoRenderer(this)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(eglContext, null)
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setEnableHardwareScaler(true)
                            remoteRenderer = this
                            viewModel.attachVideoRenderers(localRenderer, this)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(width = 110.dp, height = 160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglContext, null)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setEnableHardwareScaler(true)
                                localRenderer = this
                                viewModel.attachVideoRenderers(this, remoteRenderer)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        IconButton(
            onClick = { viewModel.setMinimized(true) },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.36f))
                .testTag("call_minimize_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Réduire l'appel",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }

        // Top call header & participant status area
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 24.dp, start = 72.dp, end = 72.dp),
        ) {
            Surface(
                color = primary.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = when {
                            isGroup -> Icons.Rounded.Groups
                            isVideo -> Icons.Rounded.Videocam
                            else -> Icons.Rounded.Call
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val headerText = if (isGroup) {
                        val kind = if (isVideo) "Appel vidéo" else "Appel vocal"
                        "$kind de groupe • ${call.joinedUids.size} actif(s)"
                    } else {
                        if (isVideo) "Appel vidéo en direct • HD" else "Appel vocal en direct • HD"
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isGroup && (!isVideo || isIncomingRinging)) {
                Box(contentAlignment = Alignment.Center) {
                    if (!isConnected) {
                        Box(
                            modifier = Modifier
                                .size(134.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.22f)),
                        )
                    }
                    YamiAvatar(
                        title = peerName,
                        photoUrl = peerPhoto,
                        size = 114.dp,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text(
                text = peerName,
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))

            val statusLine = when {
                isIncomingRinging && isGroup -> "${call.callerName} invite le groupe..."
                isIncomingRinging -> "Appel entrant en direct..."
                isConnected && durationSeconds > 0L -> "$iceState • ${formatCallTimer(durationSeconds)}"
                else -> iceState
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (isConnected) YamiEmeraldOnline else Color.White.copy(alpha = 0.9f),
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                if (!isIncomingRinging && micPreset != MicCapturePreset.STANDARD) {
                    Surface(
                        color = primary.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = if (micPreset == MicCapturePreset.STUDIO) "Studio" else "Anti-bruit",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
                if (isConnected && !isIncomingRinging && callQuality.level != CallQualityLevel.UNKNOWN) {
                    val qualityColor = when (callQuality.level) {
                        CallQualityLevel.EXCELLENT -> YamiEmeraldOnline
                        CallQualityLevel.FAIR -> YamiGoldPrimary
                        CallQualityLevel.POOR -> YamiErrorRed
                        CallQualityLevel.UNKNOWN -> Color.White
                    }
                    Surface(
                        color = qualityColor.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = qualityColor.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                        ),
                    ) {
                        val rttSuffix = callQuality.rttMs?.let { " • ${it}ms" }.orEmpty()
                        Text(
                            text = "${callQuality.level.label}$rttSuffix",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            if (isHostMutedMe && !isIncomingRinging) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = YamiGoldPrimary.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.border(1.dp, YamiGoldPrimary.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = YamiGoldPrimary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Votre micro est coupé par l'hôte de l'appel",
                            style = MaterialTheme.typography.labelMedium.copy(color = YamiGoldPrimary),
                        )
                    }
                }
            }

            if (callError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = YamiErrorRed.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = callError.orEmpty(),
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fermer",
                            tint = Color.White,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(18.dp)
                                .clickable { viewModel.clearCallError() },
                        )
                    }
                }
            }

            // Group audio or ringing participants grid
            if (isGroup && (!isVideo || isIncomingRinging)) {
                Spacer(modifier = Modifier.height(18.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 180.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    items(call.memberUids, key = { it }) { uid ->
                        val memberName = call.participantNames[uid]
                            ?: if (uid == currentUserId) "Vous" else "Membre"
                        val isMemberJoined = uid in call.joinedUids
                        val isMemberHost = uid == call.callerUid
                        val isMemberHostMuted = uid in call.hostMutedUids
                        val isMemberSelfMuted = if (uid == currentUserId) isMuted else uid in call.selfMutedUids
                        val effectiveMuted = isMemberHostMuted || isMemberSelfMuted

                        GroupParticipantAudioCard(
                            name = memberName,
                            isMe = uid == currentUserId,
                            isHostBadge = isMemberHost,
                            isJoined = isMemberJoined,
                            isHostMuted = isMemberHostMuted,
                            isMuted = effectiveMuted,
                            canHostModerate = isHost && uid != currentUserId && isMemberJoined && !isIncomingRinging,
                            onToggleHostMute = { viewModel.toggleHostMuteParticipant(uid) },
                        )
                    }
                }
            }
        }

        // Bottom Controls
        if (isIncomingRinging) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 48.dp, start = 32.dp, end = 32.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = viewModel::declineOrHangUp,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(YamiErrorRed)
                            .testTag("decline_call_button"),
                    ) {
                        Icon(
                            Icons.Rounded.CallEnd,
                            contentDescription = "Refuser",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(if (isGroup) "Ignorer" else "Refuser", color = Color.White)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
                            if (isVideo) needed.add(Manifest.permission.CAMERA)
                            val missing = needed.any {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }
                            if (missing) {
                                answerPermissionLauncher.launch(needed.toTypedArray())
                            } else {
                                hasTappedAccept = true
                                viewModel.acceptIncomingCall()
                            }
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(YamiEmeraldOnline)
                            .testTag("accept_call_button"),
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = if (isGroup) "Rejoindre" else "Répondre",
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(if (isGroup) "Rejoindre" else "Décrocher", color = Color.White)
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp, start = 14.dp, end = 14.dp),
            ) {
                if (isPushToTalk && !isHostMutedMe) {
                    Surface(
                        color = if (isPushToTalkPressed) YamiEmeraldOnline else primary.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .height(52.dp)
                            .fillMaxWidth(0.78f)
                            .testTag("push_to_talk_button")
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        viewModel.setPushToTalkPressed(true)
                                        tryAwaitRelease()
                                        viewModel.setPushToTalkPressed(false)
                                    }
                                )
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = if (isPushToTalkPressed) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = "Maintenir pour parler",
                                tint = if (isPushToTalkPressed) Color.Black else Color.White,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPushToTalkPressed) "Micro ouvert • Relâcher" else "Maintenir pour parler",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = if (isPushToTalkPressed) Color.Black else Color.White,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }

                Surface(
                    color = surfaceElevated.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(32.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        IconButton(
                            onClick = viewModel::toggleMute,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isHostMutedMe -> YamiGoldPrimary.copy(alpha = 0.25f)
                                        isMuted -> YamiErrorRed.copy(alpha = 0.28f)
                                        else -> Color.White.copy(alpha = 0.12f)
                                    }
                                )
                                .testTag("call_toggle_mute_button"),
                        ) {
                            Icon(
                                imageVector = if (isMuted || isHostMutedMe) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Micro",
                                tint = if (isHostMutedMe) YamiGoldPrimary else Color.White,
                            )
                        }

                        IconButton(
                            onClick = viewModel::toggleSpeaker,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isSpeakerOn) primary.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.12f))
                                .testTag("call_toggle_speaker_button"),
                        ) {
                            Icon(
                                imageVector = when (audioRoute) {
                                    AudioOutputRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                                    AudioOutputRoute.SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
                                    AudioOutputRoute.EARPIECE -> Icons.Rounded.PhoneInTalk
                                },
                                contentDescription = "Sortie audio",
                                tint = Color.White,
                            )
                        }

                        IconButton(
                            onClick = { showMicSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isPushToTalk || micPreset != MicCapturePreset.STANDARD || micGain != 1.0f) {
                                        primary.copy(alpha = 0.42f)
                                    } else {
                                        Color.White.copy(alpha = 0.12f)
                                    }
                                )
                                .testTag("call_mic_options_button"),
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Gestion des micros", tint = Color.White)
                        }

                        if (isVideo) {
                            IconButton(
                                onClick = viewModel::toggleCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (!isCameraEnabled) YamiErrorRed.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f)),
                            ) {
                                Icon(
                                    imageVector = if (isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = "Caméra",
                                    tint = Color.White,
                                )
                            }

                            IconButton(
                                onClick = viewModel::switchCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                            ) {
                                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Changer de caméra", tint = Color.White)
                            }
                        }

                        IconButton(
                            onClick = viewModel::declineOrHangUp,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(YamiErrorRed)
                                .testTag("hang_up_call_button"),
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = "Raccrocher", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showMicSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMicSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            MicManagementBottomSheetContent(
                call = call,
                currentUserId = currentUserId,
                isHost = isHost,
                isMuted = isMuted,
                micGain = micGain,
                micPreset = micPreset,
                audioRoute = audioRoute,
                isPushToTalk = isPushToTalk,
                hasExternalHeadset = hasExternalHeadset,
                onSelectAudioRoute = { route ->
                    if (route == AudioOutputRoute.BLUETOOTH &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.BLUETOOTH_CONNECT,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        viewModel.setAudioRoute(route)
                    }
                },
                onSelectMicPreset = viewModel::setMicPreset,
                onChangeMicGain = viewModel::setMicGain,
                onTogglePushToTalk = viewModel::setPushToTalkEnabled,
                onToggleHostMuteParticipant = viewModel::toggleHostMuteParticipant,
                onMuteAll = viewModel::muteAllParticipantsExceptHost,
                onUnmuteAll = viewModel::unmuteAllParticipantsByHost,
                onClose = { showMicSheet = false },
            )
        }
    }
}

@Composable
private fun GroupVideoTilesGrid(
    remoteJoinedUids: List<String>,
    call: CallSession,
    eglContext: EglBase.Context,
    viewModel: CallViewModel,
    modifier: Modifier = Modifier,
) {
    val rows = remember(remoteJoinedUids) { remoteJoinedUids.chunked(2) }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        rows.forEach { rowUids ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                rowUids.forEach { remoteUid ->
                    key(remoteUid) {
                        val name = call.participantNames[remoteUid] ?: "Membre"
                        val isMemberHostMuted = remoteUid in call.hostMutedUids
                        val isMemberMuted = isMemberHostMuted || remoteUid in call.selfMutedUids
                        var tileRenderer by remember(remoteUid) { mutableStateOf<SurfaceViewRenderer?>(null) }

                        DisposableEffect(remoteUid) {
                            onDispose {
                                viewModel.attachGroupRemoteVideoRenderer(remoteUid, null)
                                tileRenderer?.release()
                                tileRenderer = null
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                YamiAvatar(title = name, photoUrl = null, size = 56.dp)
                            }
                            AndroidView(
                                factory = { ctx ->
                                    SurfaceViewRenderer(ctx).apply {
                                        init(eglContext, null)
                                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                        setEnableHardwareScaler(true)
                                        tileRenderer = this
                                        viewModel.attachGroupRemoteVideoRenderer(remoteUid, this)
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )

                            Surface(
                                color = Color.Black.copy(alpha = 0.56f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isMemberMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        contentDescription = null,
                                        tint = when {
                                            isMemberHostMuted -> YamiGoldPrimary
                                            isMemberMuted -> YamiErrorRed
                                            else -> YamiEmeraldOnline
                                        },
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupParticipantAudioCard(
    name: String,
    isMe: Boolean,
    isHostBadge: Boolean,
    isJoined: Boolean,
    isHostMuted: Boolean,
    isMuted: Boolean,
    canHostModerate: Boolean,
    onToggleHostMute: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        color = Color.White.copy(alpha = if (isJoined) 0.13f else 0.06f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isJoined && !isMuted) YamiEmeraldOnline.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(18.dp),
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(12.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                YamiAvatar(title = name, photoUrl = null, size = 50.dp)
                if (isJoined) {
                    Surface(
                        color = when {
                            isHostMuted -> YamiGoldPrimary
                            isMuted -> YamiErrorRed
                            else -> YamiEmeraldOnline
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(20.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isMe) "$name (Vous)" else name,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val roleStatus = when {
                isHostMuted -> "Coupé par l'hôte"
                isJoined && isMuted -> "Micro coupé"
                isJoined -> if (isHostBadge) "Hôte • Actif" else "Micro actif"
                isHostBadge -> "Hôte • Appel..."
                else -> "Sonnerie..."
            }
            Text(
                text = roleStatus,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = when {
                        isHostMuted -> YamiGoldPrimary
                        isJoined && !isMuted -> YamiEmeraldOnline
                        else -> Color.White.copy(alpha = 0.72f)
                    },
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (canHostModerate) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = if (isHostMuted) YamiEmeraldOnline.copy(alpha = 0.22f) else primary.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clickable(onClick = onToggleHostMute)
                        .padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = if (isHostMuted) "Réactiver" else "Couper micro",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MicManagementBottomSheetContent(
    call: CallSession,
    currentUserId: String,
    isHost: Boolean,
    isMuted: Boolean,
    micGain: Float,
    micPreset: MicCapturePreset,
    audioRoute: AudioOutputRoute,
    isPushToTalk: Boolean,
    hasExternalHeadset: Boolean,
    onSelectAudioRoute: (AudioOutputRoute) -> Unit,
    onSelectMicPreset: (MicCapturePreset) -> Unit,
    onChangeMicGain: (Float) -> Unit,
    onTogglePushToTalk: (Boolean) -> Unit,
    onToggleHostMuteParticipant: (String) -> Unit,
    onMuteAll: () -> Unit,
    onUnmuteAll: () -> Unit,
    onClose: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Gestion des micros & Audio",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = YamiTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClose) {
                    Text("Fermer")
                }
            }
        }

        // Audio route
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sortie & Entrée audio",
                    style = MaterialTheme.typography.labelLarge.copy(color = YamiTextPrimary, fontWeight = FontWeight.SemiBold),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AudioOutputRoute.entries.forEach { route ->
                        val selected = audioRoute == route
                        val icon = when (route) {
                            AudioOutputRoute.EARPIECE -> Icons.Rounded.PhoneInTalk
                            AudioOutputRoute.SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
                            AudioOutputRoute.BLUETOOTH -> Icons.Rounded.Headset
                        }
                        val label = if (route == AudioOutputRoute.BLUETOOTH && hasExternalHeadset) {
                            "Casque ✓"
                        } else {
                            route.label
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectAudioRoute(route) },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primary.copy(alpha = 0.22f),
                                selectedLabelColor = primary,
                                selectedLeadingIconColor = primary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Mic capture preset
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Profil du microphone",
                    style = MaterialTheme.typography.labelLarge.copy(color = YamiTextPrimary, fontWeight = FontWeight.SemiBold),
                )
                MicCapturePreset.entries.forEach { preset ->
                    val selected = micPreset == preset
                    Surface(
                        color = if (selected) primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) primary else Color.Transparent,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelectMicPreset(preset) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = YamiTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                )
                            }
                            if (selected) {
                                Text(
                                    text = "Actif",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = primary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mic gain slider
        item {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Sensibilité / Gain du micro",
                        style = MaterialTheme.typography.labelLarge.copy(color = YamiTextPrimary, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(micGain * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(color = primary, fontWeight = FontWeight.Bold),
                    )
                    if (micGain != 1.0f) {
                        TextButton(onClick = { onChangeMicGain(1.0f) }) {
                            Text("100%")
                        }
                    }
                }
                Slider(
                    value = micGain,
                    onValueChange = onChangeMicGain,
                    valueRange = 0f..2f,
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary,
                    ),
                )
            }
        }

        // Push-to-talk toggle
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Appuyer pour parler (Talkie-Walkie)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = YamiTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = "Coupe le micro automatiquement tant que vous ne maintenez pas le bouton",
                            style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = isPushToTalk,
                        onCheckedChange = onTogglePushToTalk,
                        modifier = Modifier.testTag("push_to_talk_switch"),
                    )
                }
            }
        }

        // Group participants mic moderation
        if (call.isGroupCall) {
            item {
                HorizontalDivider()
            }
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Micros des participants (${call.joinedUids.size})",
                        style = MaterialTheme.typography.labelLarge.copy(color = YamiTextPrimary, fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    if (isHost && call.joinedUids.any { it != currentUserId }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onMuteAll,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("host_mute_all_button"),
                            ) {
                                Text("Tout couper", style = MaterialTheme.typography.labelSmall)
                            }
                            if (call.hostMutedUids.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onUnmuteAll,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("host_unmute_all_button"),
                                ) {
                                    Text("Tout autoriser", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            items(call.joinedUids, key = { "sheet_mic_$it" }) { uid ->
                val name = call.participantNames[uid] ?: if (uid == currentUserId) "Vous" else "Membre"
                val isMemberHostMuted = uid in call.hostMutedUids
                val isMemberSelfMuted = if (uid == currentUserId) isMuted else uid in call.selfMutedUids
                val effectiveMuted = isMemberHostMuted || isMemberSelfMuted
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        YamiAvatar(title = name, photoUrl = null, size = 36.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uid == currentUserId) "$name (Vous)" else name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Text(
                                text = when {
                                    isMemberHostMuted -> "Coupé par l'hôte"
                                    effectiveMuted -> "Micro coupé"
                                    else -> "Micro ouvert"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = when {
                                        isMemberHostMuted -> YamiGoldPrimary
                                        effectiveMuted -> YamiErrorRed
                                        else -> YamiEmeraldOnline
                                    },
                                ),
                            )
                        }
                        if (isHost && uid != currentUserId) {
                            OutlinedButton(
                                onClick = { onToggleHostMuteParticipant(uid) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = if (isMemberHostMuted) "Autoriser" else "Couper",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (effectiveMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = when {
                                    isMemberHostMuted -> YamiGoldPrimary
                                    effectiveMuted -> YamiErrorRed
                                    else -> YamiEmeraldOnline
                                },
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

private fun formatCallTimer(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return String.format(Locale.FRANCE, "%02d:%02d", mins, secs)
}
