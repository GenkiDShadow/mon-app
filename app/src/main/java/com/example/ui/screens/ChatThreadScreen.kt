package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.graphics.Brush
import com.example.core.ChatBackgroundStyle
import com.example.core.MediaUtils
import com.example.ui.theme.chatBackgroundGradient
import com.example.model.AiPersonas
import com.example.model.AttachmentType
import com.example.model.CallSession
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.FriendRequest
import com.example.model.FriendRequestStatus
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.ConversationAvatar
import com.example.ui.components.EmojiAndStickerSheet
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.FullscreenVideoDialog
import com.example.ui.components.GroupGamesSheet
import com.example.ui.components.GroupInfoSheet
import com.example.ui.components.MediaDetailBadge
import com.example.ui.components.MentionAutocompletePopup
import com.example.ui.components.MessageBubbleRow
import com.example.ui.components.MessageListSkeleton
import com.example.ui.components.StickerLabDialog
import com.example.ui.components.StreamingAiBubble
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import com.example.ui.viewmodel.ChatThreadViewModel
import com.example.ui.viewmodel.GroupGamesViewModel
import com.example.ui.viewmodel.StickerStockViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatThreadScreen(
    viewModel: ChatThreadViewModel,
    stickerViewModel: StickerStockViewModel,
    groupGamesViewModel: GroupGamesViewModel,
    currentUserId: String,
    currentUserName: String,
    currentUserProfile: UserDirectoryEntry?,
    friendRequests: List<FriendRequest>,
    readReceiptsEnabled: Boolean,
    chatBackgroundStyle: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    onChangeChatBackground: (ChatBackgroundStyle) -> Unit = {},
    activeGroupCall: CallSession?,
    onStartCall: (peerUid: String, peerName: String, peerPhoto: String?, convId: String, type: CallType) -> Unit,
    onStartGroupCall: (Conversation, List<UserDirectoryEntry>, CallType) -> Unit,
    onJoinActiveGroupCall: (CallSession) -> Unit,
    onSendFriendRequest: (UserDirectoryEntry) -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeclineFriendRequest: (FriendRequest) -> Unit,
    onBack: () -> Unit,
) {
    val conversationState by viewModel.conversationState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isProcessingMedia by viewModel.isProcessingMedia.collectAsStateWithLifecycle()
    val streamingAiText by viewModel.streamingAiText.collectAsStateWithLifecycle()
    val isAiTyping by viewModel.isAiTyping.collectAsStateWithLifecycle()
    val sendError by viewModel.sendError.collectAsStateWithLifecycle()
    val statusFeedback by viewModel.statusFeedback.collectAsStateWithLifecycle()
    val directoryUsers by viewModel.directoryUsers.collectAsStateWithLifecycle()
    val myStickers by viewModel.myStickers.collectAsStateWithLifecycle()
    val voiceRecordingMs by viewModel.voiceRecordingMs.collectAsStateWithLifecycle()
    val isRecordingPaused by viewModel.isRecordingPaused.collectAsStateWithLifecycle()
    val playingVoiceMessageId by viewModel.playingVoiceMessageId.collectAsStateWithLifecycle()
    val isPlaybackPaused by viewModel.isPlaybackPaused.collectAsStateWithLifecycle()
    val playbackPositionMs by viewModel.playbackPositionMs.collectAsStateWithLifecycle()
    val playbackDurationMs by viewModel.playbackDurationMs.collectAsStateWithLifecycle()
    val savedVoicePositions by viewModel.savedVoicePositions.collectAsStateWithLifecycle()
    val hasMoreMessages by viewModel.hasMoreMessages.collectAsStateWithLifecycle()
    val blockedUids by viewModel.blockedUids.collectAsStateWithLifecycle()
    val isRefreshingMessages by viewModel.isRefreshingMessages.collectAsStateWithLifecycle()
    val isSavingSticker by stickerViewModel.isSaving.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    var draftText by remember { mutableStateOf("") }
    val explicitMentionUids = remember { mutableStateListOf<String>() }
    var activeActionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingSilentDeleteMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showDirectChatMenu by remember { mutableStateOf(false) }
    var pendingBlockPeer by remember { mutableStateOf<Pair<String, String>?>(null) }
    var zoomedImageBase64 by remember { mutableStateOf<String?>(null) }
    var activeVideoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showGroupInfoSheet by remember { mutableStateOf(false) }
    var showGroupGamesSheet by remember { mutableStateOf(false) }
    var showEmojiStickerSheet by remember { mutableStateOf(false) }
    var showStickerLab by remember { mutableStateOf(false) }
    var showChatBgPicker by remember { mutableStateOf(false) }
    var pendingCallRequest by remember { mutableStateOf<CallType?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachMedia(context, uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        }
    }

    val conversation = (conversationState as? UiState.Success)?.data
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val callType = pendingCallRequest ?: return@rememberLauncherForActivityResult
        pendingCallRequest = null
        val audioOk = grants[Manifest.permission.RECORD_AUDIO] == true
        val camOk = callType == CallType.AUDIO || grants[Manifest.permission.CAMERA] == true
        if (audioOk && camOk && conversation != null) {
            if (conversation.parsedType == ConversationType.GROUP) {
                onStartGroupCall(conversation, directoryUsers, callType)
            } else {
                val peerUid = conversation.peerUidFor(currentUserId)
                val peerName = conversation.displayTitleFor(currentUserId)
                val peerPhoto = conversation.peerPhotoFor(currentUserId)
                onStartCall(peerUid, peerName, peerPhoto, conversation.id, callType)
            }
        }
    }

    val mentionQuery = remember(draftText) {
        val lastAt = draftText.lastIndexOf('@')
        if (lastAt >= 0 && !draftText.substring(lastAt).contains('\n')) {
            draftText.substring(lastAt + 1)
        } else {
            null
        }
    }

    LaunchedEffect(messages.size, streamingAiText) {
        if (messages.isNotEmpty() || streamingAiText != null) {
            val targetIndex = (messages.size - 1 + if (isAiTyping) 1 else 0).coerceAtLeast(0)
            listState.animateScrollToItem(targetIndex)
        }
    }

    LaunchedEffect(conversation?.id) {
        if (conversation != null) {
            viewModel.markConversationRead()
        }
    }

    LaunchedEffect(messages, conversation?.id, readReceiptsEnabled) {
        if (conversation != null) {
            if (readReceiptsEnabled) {
                val unreadIds = messages
                    .filter { it.senderId != currentUserId && currentUserId !in it.readByUids }
                    .map { it.id }
                if (unreadIds.isNotEmpty()) {
                    viewModel.markMessagesAsRead(unreadIds)
                } else {
                    viewModel.markConversationRead()
                }
            } else {
                viewModel.markConversationRead()
            }
        }
    }

    Scaffold(
        containerColor = bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface),
            ) {
                // Row 1: Identity bar (back, avatar, name + status, overflow menu)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            tint = YamiTextPrimary,
                        )
                    }

                    if (conversation != null) {
                        ConversationAvatar(
                            conversation = conversation,
                            currentUserId = currentUserId,
                            directoryUsers = directoryUsers,
                            size = 42.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = conversation.parsedType == ConversationType.GROUP) {
                                    showGroupInfoSheet = true
                                },
                        ) {
                            Text(
                                text = conversation.displayTitleFor(currentUserId),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val directPeer = remember(conversation, directoryUsers, currentUserId) {
                                if (conversation.parsedType == ConversationType.DIRECT) {
                                    directoryUsers.firstOrNull { it.uid == conversation.peerUidFor(currentUserId) }
                                } else {
                                    null
                                }
                            }
                            val isDirectPeerOnline = directPeer?.isEffectivelyOnline() == true
                            val subtitle = when {
                                isAiTyping -> "Écrit..."
                                conversation.parsedType == ConversationType.GROUP ->
                                    "${conversation.memberUids.size} membres"
                                isDirectPeerOnline -> "En ligne"
                                directPeer?.showOnlineStatus == true && directPeer.lastSeenMs > 0L -> {
                                    val timeStr = java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE)
                                        .format(java.util.Date(directPeer.lastSeenMs))
                                    "Vu à $timeStr"
                                }
                                else -> directPeer?.handle?.takeIf { it.isNotBlank() } ?: "Discussion"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isAiTyping || isDirectPeerOnline) primary else YamiTextSecondary,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        val canCallPeer = conversation.parsedType == ConversationType.DIRECT &&
                            conversation.peerUidFor(currentUserId) != currentUserId
                        if (canCallPeer) {
                            val peerUid = conversation.peerUidFor(currentUserId)
                            val peerName = conversation.displayTitleFor(currentUserId)
                            val isPeerBlocked = peerUid in blockedUids
                            Box {
                                IconButton(
                                    onClick = { showDirectChatMenu = true },
                                    modifier = Modifier.testTag("chat_options_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Options de discussion",
                                        tint = YamiTextSecondary,
                                    )
                                }
                                DropdownMenu(
                                    expanded = showDirectChatMenu,
                                    onDismissRequest = { showDirectChatMenu = false },
                                    containerColor = surfaceElevated,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Fond de conversation", color = YamiTextPrimary) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = primary)
                                        },
                                        onClick = {
                                            showDirectChatMenu = false
                                            showChatBgPicker = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isPeerBlocked) "Débloquer $peerName" else "Bloquer $peerName",
                                                color = if (isPeerBlocked) primary else YamiErrorRed,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Block,
                                                contentDescription = null,
                                                tint = if (isPeerBlocked) primary else YamiErrorRed,
                                            )
                                        },
                                        onClick = {
                                            showDirectChatMenu = false
                                            if (isPeerBlocked) {
                                                viewModel.unblockPeer(peerUid)
                                            } else {
                                                pendingBlockPeer = peerUid to peerName
                                            }
                                        },
                                        modifier = Modifier.testTag(
                                            if (isPeerBlocked) "chat_unblock_menu_item" else "chat_block_menu_item"
                                        ),
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Conversation",
                            style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary),
                        )
                    }
                }

                // Row 2: Generously spaced action bar (48dp targets, zero crowding)
                if (conversation != null) {
                    HorizontalDivider(color = divider.copy(alpha = 0.4f), thickness = 0.5.dp)
                    val canCallPeer = conversation.parsedType == ConversationType.DIRECT &&
                        conversation.peerUidFor(currentUserId) != currentUserId
                    val isGroup = conversation.parsedType == ConversationType.GROUP
                    val canPlayGames = isGroup ||
                        (conversation.parsedType == ConversationType.DIRECT && conversation.memberUids.size >= 2)
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        if (canCallPeer || isGroup) {
                            ChatHeaderActionChip(
                                icon = Icons.Rounded.Call,
                                label = "Appel",
                                tint = primary,
                                tag = if (isGroup) "start_group_voice_call_button" else "start_voice_call_button",
                                onClick = {
                                    val needed = arrayOf(Manifest.permission.RECORD_AUDIO)
                                    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        if (isGroup) {
                                            onStartGroupCall(conversation, directoryUsers, CallType.AUDIO)
                                        } else {
                                            onStartCall(
                                                conversation.peerUidFor(currentUserId),
                                                conversation.displayTitleFor(currentUserId),
                                                conversation.peerPhotoFor(currentUserId),
                                                conversation.id,
                                                CallType.AUDIO,
                                            )
                                        }
                                    } else {
                                        pendingCallRequest = CallType.AUDIO
                                        callPermissionLauncher.launch(needed)
                                    }
                                },
                            )
                            ChatHeaderActionChip(
                                icon = Icons.Rounded.Videocam,
                                label = "Vidéo",
                                tint = primary,
                                tag = if (isGroup) "start_group_video_call_button" else "start_video_call_button",
                                onClick = {
                                    val needed = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                    val hasAll = needed.all {
                                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                    }
                                    if (hasAll) {
                                        if (isGroup) {
                                            onStartGroupCall(conversation, directoryUsers, CallType.VIDEO)
                                        } else {
                                            onStartCall(
                                                conversation.peerUidFor(currentUserId),
                                                conversation.displayTitleFor(currentUserId),
                                                conversation.peerPhotoFor(currentUserId),
                                                conversation.id,
                                                CallType.VIDEO,
                                            )
                                        }
                                    } else {
                                        pendingCallRequest = CallType.VIDEO
                                        callPermissionLauncher.launch(needed)
                                    }
                                },
                            )
                        }
                        if (canPlayGames) {
                            ChatHeaderActionChip(
                                icon = Icons.Rounded.SportsEsports,
                                label = "Jeux",
                                tint = primary,
                                tag = "group_games_button",
                                onClick = { showGroupGamesSheet = true },
                            )
                        }
                        ChatHeaderActionChip(
                            icon = Icons.Rounded.Palette,
                            label = "Fond",
                            tint = primary,
                            tag = "chat_background_button",
                            onClick = { showChatBgPicker = true },
                        )
                        ChatHeaderActionChip(
                            icon = Icons.Rounded.Refresh,
                            label = if (isRefreshingMessages) "..." else "Actualiser",
                            tint = primary,
                            tag = "chat_refresh_messages_button",
                            onClick = { viewModel.refreshMessages(silent = false) },
                        )
                        if (isGroup) {
                            ChatHeaderActionChip(
                                icon = Icons.Rounded.Info,
                                label = "Infos",
                                tint = YamiTextSecondary,
                                tag = "group_info_button",
                                onClick = { showGroupInfoSheet = true },
                            )
                        }
                    }
                }
                if (activeGroupCall != null) {
                    val isVideoGroup = activeGroupCall.parsedCallType == CallType.VIDEO
                    Surface(
                        color = primary.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (isVideoGroup) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Appel de groupe en cours (${activeGroupCall.joinedUids.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = YamiTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                color = primary,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clickable { onJoinActiveGroupCall(activeGroupCall) }
                                    .testTag("join_active_group_call_button"),
                            ) {
                                Text(
                                    text = "Rejoindre",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                if (conversation != null && conversation.parsedType == ConversationType.DIRECT) {
                    val peerUid = conversation.peerUidFor(currentUserId)
                    if (peerUid.isNotBlank() && peerUid != currentUserId) {
                        val isFriend = peerUid in (currentUserProfile?.friendUids.orEmpty())
                        if (!isFriend) {
                            val peerEntry = directoryUsers.firstOrNull { it.uid == peerUid }
                                ?: UserDirectoryEntry(
                                    uid = peerUid,
                                    displayName = conversation.displayTitleFor(currentUserId),
                                    photoUrl = conversation.peerPhotoFor(currentUserId),
                                )
                            val incomingReq = friendRequests.firstOrNull {
                                it.parsedStatus == FriendRequestStatus.PENDING &&
                                    it.fromUid == peerUid && it.toUid == currentUserId
                            }
                            val outgoingReq = friendRequests.firstOrNull {
                                it.parsedStatus == FriendRequestStatus.PENDING &&
                                    it.fromUid == currentUserId && it.toUid == peerUid
                            }
                            Surface(
                                color = primary.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("non_friend_banner"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            incomingReq != null ->
                                                "${peerEntry.displayName} souhaite devenir votre ami(e)"
                                            outgoingReq != null ->
                                                "Demande d'ami envoyée à ${peerEntry.displayName}"
                                            else ->
                                                "Vous n'êtes pas encore amis avec ${peerEntry.displayName}"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = YamiTextPrimary,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    when {
                                        incomingReq != null -> {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Surface(
                                                    color = primary,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .clickable { onAcceptFriendRequest(incomingReq) }
                                                        .testTag("banner_accept_friend_button"),
                                                ) {
                                                    Text(
                                                        text = "Confirmer",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    )
                                                }
                                                Surface(
                                                    color = surfaceElevated,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .clickable { onDeclineFriendRequest(incomingReq) }
                                                        .testTag("banner_decline_friend_button"),
                                                ) {
                                                    Text(
                                                        text = "Refuser",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = YamiTextSecondary,
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                        outgoingReq != null -> {
                                            Surface(
                                                color = surfaceElevated,
                                                shape = RoundedCornerShape(10.dp),
                                            ) {
                                                Text(
                                                    text = "En attente",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = primary,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                        else -> {
                                            Surface(
                                                color = primary,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .clickable { onSendFriendRequest(peerEntry) }
                                                    .testTag("banner_add_friend_button"),
                                            ) {
                                                Text(
                                                    text = "Ajouter en ami",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = divider, thickness = 0.5.dp)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                HorizontalDivider(color = divider, thickness = 0.5.dp)

                if (mentionQuery != null && conversation != null && conversation.parsedType != ConversationType.AI) {
                    val memberCandidates = remember(directoryUsers, conversation.memberUids, currentUserId) {
                        val memberSet = conversation.memberUids.toSet()
                        directoryUsers.filter { it.uid != currentUserId && it.uid in memberSet }
                    }
                    MentionAutocompletePopup(
                        queryAfterAt = mentionQuery,
                        candidates = memberCandidates,
                        allowYamiAi = false,
                        onSelectUser = { user ->
                            val idx = draftText.lastIndexOf('@')
                            draftText = draftText.substring(0, idx) + "${user.handle} "
                            if (user.uid !in explicitMentionUids) {
                                explicitMentionUids.add(user.uid)
                            }
                        },
                    )
                }

                AnimatedVisibility(visible = replyingTo != null) {
                    replyingTo?.let { target ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(surfaceElevated)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(primary),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Réponse à ${target.senderName}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = primary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Text(
                                    text = target.text.ifBlank { "Pièce jointe" },
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { viewModel.setReplyTarget(null) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Annuler la réponse", tint = YamiTextSecondary)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = pendingAttachment != null || isProcessingMedia) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(surfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        if (isProcessingMedia) {
                            CircularProgressIndicator(color = primary, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Préparation...",
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            )
                        } else {
                            pendingAttachment?.let { att ->
                                val preview = att.imageBase64 ?: att.videoThumbnailBase64 ?: att.stickerBase64
                                if (!preview.isNullOrBlank()) {
                                    Base64ImagePreview(
                                        base64 = preview,
                                        contentDescription = "Aperçu",
                                        modifier = Modifier.size(54.dp),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (att.type == AttachmentType.VIDEO) "Vidéo prête" else "Média prêt",
                                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextPrimary),
                                    )
                                    MediaDetailBadge(
                                        fileName = att.name,
                                        sizeBytes = att.sizeBytes,
                                        isVideo = att.type == AttachmentType.VIDEO,
                                    )
                                }
                                IconButton(onClick = viewModel::clearAttachment) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Retirer", tint = YamiTextSecondary)
                                }
                            }
                        }
                    }
                }

                if (voiceRecordingMs != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        IconButton(
                            onClick = viewModel::cancelVoiceRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(YamiErrorRed.copy(alpha = 0.14f))
                                .testTag("cancel_voice_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Supprimer le vocal",
                                tint = YamiErrorRed,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = if (isRecordingPaused) Icons.Rounded.Pause else Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            tint = if (isRecordingPaused) Color(0xFFFBBF24) else YamiErrorRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isRecordingPaused) {
                                "En pause • ${MediaUtils.formatDurationMs(voiceRecordingMs ?: 0L)}"
                            } else {
                                "Enregistrement ${MediaUtils.formatDurationMs(voiceRecordingMs ?: 0L)}"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (isRecordingPaused) viewModel.resumeVoiceRecording()
                                else viewModel.pauseVoiceRecording()
                            },
                            modifier = Modifier.testTag("pause_resume_voice_button"),
                        ) {
                            Icon(
                                imageVector = if (isRecordingPaused) Icons.Rounded.Mic else Icons.Rounded.Pause,
                                contentDescription = if (isRecordingPaused) "Reprendre l'enregistrement" else "Mettre en pause",
                                tint = primary,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { viewModel.stopAndSendVoiceNote(currentUserName) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(primary)
                                .testTag("send_voice_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer le vocal", tint = Color.White)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                mediaPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.testTag("attach_media_button"),
                        ) {
                            Icon(Icons.Rounded.PermMedia, contentDescription = "Joindre photo ou vidéo", tint = YamiTextSecondary)
                        }

                        TextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = {
                                Text("Message...", color = YamiTextSecondary, maxLines = 1)
                            },
                            maxLines = 4,
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (conversation?.parsedType != ConversationType.AI) {
                                        IconButton(
                                            onClick = {
                                                draftText = if (draftText.endsWith(" ") || draftText.isEmpty()) "${draftText}@" else "$draftText @"
                                            },
                                            modifier = Modifier.size(40.dp).testTag("insert_mention_button"),
                                        ) {
                                            Icon(Icons.Rounded.AlternateEmail, contentDescription = "Taguer un membre", tint = YamiTextSecondary)
                                        }
                                    }
                                    IconButton(
                                        onClick = { showEmojiStickerSheet = true },
                                        modifier = Modifier.size(40.dp).testTag("open_emoji_sticker_button"),
                                    ) {
                                        Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Stickers et emojis", tint = YamiVioletAi)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = surfaceElevated,
                                unfocusedContainerColor = surfaceElevated,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = YamiTextPrimary,
                                unfocusedTextColor = YamiTextPrimary,
                                cursorColor = primary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input"),
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        val canSend = draftText.trim().isNotEmpty() || pendingAttachment != null
                        if (canSend) {
                            IconButton(
                                onClick = {
                                    val toSend = draftText
                                    val mentions = explicitMentionUids.toList()
                                    viewModel.sendMessage(
                                        senderName = currentUserName,
                                        rawText = toSend,
                                        explicitMentionUids = mentions,
                                        onSent = {
                                            draftText = ""
                                            explicitMentionUids.clear()
                                        },
                                    )
                                },
                                enabled = !isProcessingMedia,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(primary)
                                    .testTag("send_message_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer", tint = Color.White)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.startVoiceRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(surfaceElevated)
                                    .testTag("record_voice_button"),
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Enregistrer un vocal", tint = primary)
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        val (chatBgTop, chatBgBottom) = chatBackgroundGradient(chatBackgroundStyle, bg)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(chatBgTop, chatBgBottom)))
                .padding(innerPadding),
        ) {
            if (showChatBgPicker) {
                AlertDialog(
                    onDismissRequest = { showChatBgPicker = false },
                    containerColor = surface,
                    title = { Text("Fond de conversation", color = YamiTextPrimary) },
                    text = {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ChatBackgroundStyle.entries.forEach { bgStyle ->
                                val (cTop, cBot) = chatBackgroundGradient(bgStyle, bg)
                                val selected = chatBackgroundStyle == bgStyle
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(68.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onChangeChatBackground(bgStyle)
                                            showChatBgPicker = false
                                        }
                                        .padding(4.dp)
                                        .testTag("chat_quick_bg_${bgStyle.name.lowercase()}"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Brush.verticalGradient(listOf(cTop, cBot)))
                                            .border(
                                                if (selected) 2.5.dp else 1.dp,
                                                if (selected) primary else Color.White.copy(alpha = 0.22f),
                                                CircleShape,
                                            ),
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = "Sélectionné", tint = Color.White)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = bgStyle.label,
                                        style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showChatBgPicker = false }) {
                            Text("Fermer", color = primary)
                        }
                    },
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
            ) {
                if (sendError != null) {
                    Surface(color = YamiErrorRed.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = sendError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::clearError) { Text("OK", color = Color.White) }
                        }
                    }
                }

                if (statusFeedback != null) {
                    Surface(color = primary.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = statusFeedback.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::clearFeedback) { Text("OK", color = Color.White) }
                        }
                    }
                }

                when (val state = messagesState) {
                    is UiState.Loading -> {
                        MessageListSkeleton()
                    }
                    is UiState.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                        ) {
                            Text(state.message, style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFCA5A5)))
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.refreshMessages(silent = false) },
                                colors = ButtonDefaults.buttonColors(containerColor = primary),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_error_retry_button"),
                            ) {
                                Text("Réessayer", color = Color.White)
                            }
                        }
                    }
                    is UiState.Success -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (hasMoreMessages) {
                                item(key = "load_more_messages") {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    ) {
                                        TextButton(
                                            onClick = viewModel::loadMoreMessages,
                                            modifier = Modifier.testTag("load_more_messages_button"),
                                        ) {
                                            Text("Charger les messages précédents", color = primary)
                                        }
                                    }
                                }
                            }

                            if (state.data.isEmpty() && !isAiTyping) {
                                item {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    ) {
                                        Surface(color = surface.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp)) {
                                            Text(
                                                text = "Aucun message pour le moment.",
                                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            items(items = state.data, key = { it.id }) { message ->
                                val isThisVoiceActive = playingVoiceMessageId == message.id
                                val savedPos = savedVoicePositions[message.id] ?: 0L
                                val isThisVoicePaused = (isThisVoiceActive && isPlaybackPaused) || (!isThisVoiceActive && savedPos > 0L)
                                MessageBubbleRow(
                                    message = message,
                                    isOutgoing = message.senderId == currentUserId,
                                    showSenderName = conversation?.parsedType == ConversationType.GROUP &&
                                        message.senderId != currentUserId,
                                    currentUserId = currentUserId,
                                    isVoicePlaying = isThisVoiceActive,
                                    isVoicePaused = isThisVoicePaused,
                                    voicePlaybackPositionMs = if (isThisVoiceActive) playbackPositionMs else savedPos,
                                    voicePlaybackDurationMs = if (isThisVoiceActive) playbackDurationMs else 0L,
                                    onSwipeToReply = { viewModel.setReplyTarget(message) },
                                    onToggleActionMenu = {
                                        activeActionMessage = if (activeActionMessage?.id == message.id) null else message
                                    },
                                    onToggleReaction = { emoji -> viewModel.toggleReaction(message.id, emoji) },
                                    onQuoteClicked = { quotedId ->
                                        val idx = state.data.indexOfFirst { it.id == quotedId }
                                        if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                                    },
                                    onImageClicked = { base64 -> zoomedImageBase64 = base64 },
                                    onVideoClicked = { msg -> activeVideoMessage = msg },
                                    onToggleVoicePlay = {
                                        val b64 = message.audioBase64
                                        if (!b64.isNullOrBlank()) viewModel.toggleVoicePlayback(message.id, b64)
                                    },
                                    onSeekVoicePlay = { pos -> viewModel.seekVoicePlayback(message.id, pos) },
                                    onSaveSticker = { viewModel.saveReceivedStickerToStock(message) },
                                    isActionMenuOpen = activeActionMessage?.id == message.id,
                                    onCloseActionMenu = { activeActionMessage = null },
                                    onRetryFailedMessage = { localId -> viewModel.retryFailedMessage(localId) },
                                    onCancelFailedMessage = { localId -> viewModel.cancelFailedMessage(localId) },
                                    onDeleteSilently = { pendingSilentDeleteMessage = message },
                                )
                            }

                            if (isAiTyping) {
                                item(key = "streaming_ai") {
                                    StreamingAiBubble(
                                        senderName = if (conversation?.parsedType == ConversationType.AI) {
                                            conversation.displayTitleFor(currentUserId)
                                        } else {
                                            "Yami IA"
                                        },
                                        partialText = streamingAiText.orEmpty(),
                                        onStopAi = { viewModel.cancelAiGeneration() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmojiStickerSheet) {
        EmojiAndStickerSheet(
            myStickers = myStickers,
            onDismiss = { showEmojiStickerSheet = false },
            onPickEmoji = { emoji -> draftText += emoji },
            onPickSticker = { sticker ->
                viewModel.sendSticker(currentUserName, sticker)
                showEmojiStickerSheet = false
            },
            onOpenStickerLab = {
                showEmojiStickerSheet = false
                showStickerLab = true
            },
        )
    }

    if (showStickerLab) {
        StickerLabDialog(
            isSaving = isSavingSticker,
            onDismiss = { showStickerLab = false },
            onSaveSticker = { bmp, name, shape, zoom, ox, oy, border ->
                stickerViewModel.createStickerFromBitmap(bmp, name, shape, zoom, ox, oy, border) {
                    showStickerLab = false
                }
            },
        )
    }

    zoomedImageBase64?.let { img ->
        FullscreenImageDialog(base64 = img, onDismiss = { zoomedImageBase64 = null })
    }

    activeVideoMessage?.let { vMsg ->
        FullscreenVideoDialog(
            localUriString = vMsg.localMediaUri,
            thumbnailBase64 = vMsg.videoThumbnailBase64,
            fileName = vMsg.attachmentName,
            sizeBytes = vMsg.attachmentSizeBytes,
            onDismiss = { activeVideoMessage = null },
        )
    }

    if (showGroupInfoSheet && conversation != null) {
        GroupInfoSheet(
            conversation = conversation,
            currentUserId = currentUserId,
            directoryUsers = directoryUsers,
            onDismiss = { showGroupInfoSheet = false },
            onAddMembers = { newMembers ->
                viewModel.addMembersToGroup(newMembers) { showGroupInfoSheet = false }
            },
            onUpdateGroupDetails = { title, desc, photoUri ->
                viewModel.updateGroupDetails(context, title, desc, photoUri) {}
            },
            onToggleAdmin = { uid, makeAdmin ->
                viewModel.toggleGroupAdmin(uid, makeAdmin)
            },
            onRemoveMember = { uid ->
                viewModel.removeGroupMember(uid)
            },
            onRegenerateInviteCode = {
                viewModel.regenerateGroupInviteCode()
            },
            onLeaveGroup = {
                viewModel.leaveGroup {
                    showGroupInfoSheet = false
                    onBack()
                }
            },
        )
    }

    if (showGroupGamesSheet && conversation != null) {
        GroupGamesSheet(
            viewModel = groupGamesViewModel,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            memberUids = conversation.memberUids,
            onDismiss = { showGroupGamesSheet = false },
        )
    }

    pendingSilentDeleteMessage?.let { msgToDelete ->
        AlertDialog(
            onDismissRequest = { pendingSilentDeleteMessage = null },
            containerColor = surfaceElevated,
            title = { Text("Retirer ce message ?", color = YamiTextPrimary) },
            text = {
                Text(
                    text = "Ce message sera supprimé discrètement pour tout le monde, sans afficher de mention de suppression au destinataire.",
                    color = YamiTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSilentDeleteMessage = null
                        viewModel.deleteMessageSilently(msgToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YamiErrorRed),
                    modifier = Modifier.testTag("confirm_silent_delete_button"),
                ) {
                    Text("Supprimer", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSilentDeleteMessage = null }) {
                    Text("Annuler", color = YamiTextPrimary)
                }
            },
        )
    }

    pendingBlockPeer?.let { (peerUid, peerName) ->
        AlertDialog(
            onDismissRequest = { pendingBlockPeer = null },
            containerColor = surfaceElevated,
            title = { Text("Bloquer $peerName ?", color = YamiTextPrimary) },
            text = {
                Text(
                    text = "Vous ne recevrez plus ses messages ni ses appels directs. Vous pourrez le débloquer à tout moment dans Paramètres → Liste noire.",
                    color = YamiTextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBlockPeer = null
                        viewModel.blockPeer(peerUid) { onBack() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YamiErrorRed),
                    modifier = Modifier.testTag("confirm_block_user_button"),
                ) {
                    Text("Bloquer", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBlockPeer = null }) {
                    Text("Annuler", color = YamiTextPrimary)
                }
            },
        )
    }
}

@Composable
private fun ChatHeaderActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = YamiTextPrimary,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

