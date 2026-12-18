package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import android.net.Uri
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AiPersona
import com.example.model.AiPersonas
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.FriendRequest
import com.example.model.FriendRequestStatus
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.example.ui.components.ConversationAvatar
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import com.example.ui.theme.YamiVioletContainer
import com.example.ui.viewmodel.InboxFilter
import com.example.ui.viewmodel.InboxViewModel
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class PendingDirectCall(
    val peerUid: String,
    val peerName: String,
    val peerPhoto: String?,
    val convId: String,
    val callType: CallType,
)

private data class PendingGroupCall(
    val conversation: Conversation,
    val callType: CallType,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel,
    currentUserId: String,
    onOpenConversation: (String) -> Unit,
    onStartCall: (peerUid: String, peerName: String, peerPhoto: String?, convId: String, callType: CallType) -> Unit,
    onStartGroupCall: (Conversation, CallType) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfileTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val directoryUsers by viewModel.directoryUsers.collectAsStateWithLifecycle()
    val friendRequests by viewModel.friendRequests.collectAsStateWithLifecycle()
    val callHistory by viewModel.callHistory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    var showSearchBar by remember { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showJoinGroupDialog by remember { mutableStateOf(false) }
    var showFriendsSheet by remember { mutableStateOf(false) }
    var showCallHistorySheet by remember { mutableStateOf(false) }
    var showArchivedSection by remember { mutableStateOf(false) }
    var joinCodeInput by remember { mutableStateOf("") }
    var conversationForActions by remember { mutableStateOf<Conversation?>(null) }
    var pendingCall by remember { mutableStateOf<PendingDirectCall?>(null) }
    var pendingGroupCall by remember { mutableStateOf<PendingGroupCall?>(null) }

    val pendingIncomingCount = remember(friendRequests, currentUserId) {
        friendRequests.count {
            it.parsedStatus == FriendRequestStatus.PENDING && it.toUid == currentUserId
        }
    }

    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val req = pendingCall
        val grp = pendingGroupCall
        pendingCall = null
        pendingGroupCall = null
        if (req != null) {
            val audioOk = grants[Manifest.permission.RECORD_AUDIO] == true
            val camOk = req.callType == CallType.AUDIO || grants[Manifest.permission.CAMERA] == true
            if (audioOk && camOk) {
                onStartCall(req.peerUid, req.peerName, req.peerPhoto, req.convId, req.callType)
            }
        } else if (grp != null) {
            val audioOk = grants[Manifest.permission.RECORD_AUDIO] == true
            val camOk = grp.callType == CallType.AUDIO || grants[Manifest.permission.CAMERA] == true
            if (audioOk && camOk) {
                onStartGroupCall(grp.conversation, grp.callType)
            }
        }
    }

    fun triggerCallWithPermissions(
        peerUid: String,
        peerName: String,
        peerPhoto: String?,
        convId: String,
        callType: CallType,
    ) {
        val needed = if (callType == CallType.VIDEO) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = needed.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (!missing) {
            onStartCall(peerUid, peerName, peerPhoto, convId, callType)
        } else {
            pendingCall = PendingDirectCall(peerUid, peerName, peerPhoto, convId, callType)
            callPermLauncher.launch(needed)
        }
    }

    fun triggerGroupCallWithPermissions(conversation: Conversation, callType: CallType) {
        val needed = if (callType == CallType.VIDEO) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val missing = needed.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (!missing) {
            onStartGroupCall(conversation, callType)
        } else {
            pendingGroupCall = PendingGroupCall(conversation, callType)
            callPermLauncher.launch(needed)
        }
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface),
            ) {
                val authPhotoUrl = remember(currentUserId) {
                    Firebase.auth.currentUser?.photoUrl?.toString()
                }
                val authDisplayName = remember(currentUserId) {
                    Firebase.auth.currentUser?.displayName
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally),
                ) {
                    val isNarrowScreen = maxWidth < 360.dp
                    val avatarSize = if (isNarrowScreen) 40.dp else 46.dp
                    val actionBtnSize = if (isNarrowScreen) 38.dp else 48.dp

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isNarrowScreen) 4.dp else 8.dp, vertical = 8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(avatarSize + 4.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenProfileTab)
                                    .testTag("profile_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                YamiAvatar(
                                    title = currentUserProfile?.displayName?.takeIf { it.isNotBlank() }
                                        ?: authDisplayName?.takeIf { it.isNotBlank() }
                                        ?: "Moi",
                                    photoUrl = currentUserProfile?.photoUrl?.takeIf { it.isNotBlank() }
                                        ?: authPhotoUrl,
                                    photoBase64 = currentUserProfile?.photoBase64,
                                    showOnlineDot = currentUserProfile?.isEffectivelyOnline() == true,
                                    size = avatarSize,
                                    modifier = Modifier.border(
                                        width = 2.dp,
                                        brush = Brush.linearGradient(listOf(primary, YamiVioletAi)),
                                        shape = CircleShape,
                                    ),
                                )
                            }
                            Spacer(modifier = Modifier.width(if (isNarrowScreen) 6.dp else 8.dp))
                            Column(modifier = Modifier.padding(end = 4.dp)) {
                                Text(
                                    text = "Yami",
                                    style = (if (isNarrowScreen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                                        color = YamiTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Cloud",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = primary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showFriendsSheet = true },
                                modifier = Modifier.size(actionBtnSize).testTag("inbox_friends_button"),
                            ) {
                            BadgedBox(
                                badge = {
                                    if (pendingIncomingCount > 0) {
                                        Badge(containerColor = YamiErrorRed, contentColor = Color.White) {
                                            Text(
                                                text = if (pendingIncomingCount > 9) "9+" else pendingIncomingCount.toString(),
                                            )
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.People,
                                    contentDescription = "Amis et invitations",
                                    tint = primary,
                                )
                            }
                        }
                        IconButton(
                            onClick = { showCallHistorySheet = true },
                            modifier = Modifier.size(actionBtnSize).testTag("inbox_call_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "Historique d'appels",
                                tint = primary,
                            )
                        }
                        IconButton(
                            onClick = { showJoinGroupDialog = true },
                            modifier = Modifier.size(actionBtnSize).testTag("inbox_join_group_code_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = "Rejoindre un groupe par code",
                                tint = primary,
                            )
                        }
                        IconButton(
                            onClick = {
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) viewModel.onSearchQueryChanged("")
                            },
                            modifier = Modifier.size(actionBtnSize).testTag("inbox_search_button"),
                        ) {
                            Icon(
                                imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Rechercher",
                                tint = YamiTextPrimary,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(actionBtnSize).testTag("inbox_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Paramètres",
                                tint = primary,
                            )
                        }
                    }
                }
                }

                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = {
                            Text("Rechercher un contact, groupe ou message...", color = YamiTextSecondary)
                        },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = YamiTextSecondary) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = primary,
                            unfocusedBorderColor = divider,
                            focusedContainerColor = bg,
                            unfocusedContainerColor = bg,
                            focusedTextColor = YamiTextPrimary,
                            unfocusedTextColor = YamiTextPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .testTag("inbox_search_input"),
                    )
                }

                HorizontalDivider(color = divider, thickness = 0.5.dp)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatSheet = true },
                containerColor = primary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .size(56.dp)
                    .testTag("new_chat_fab"),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Nouvelle discussion", modifier = Modifier.size(24.dp))
            }
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter),
            ) {
                if (actionError != null) {
                    Surface(color = YamiErrorRed.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = actionError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = viewModel::clearError) { Text("OK", color = Color.White) }
                        }
                    }
                }

                AiContactsQuickStrip(
                    personas = AiPersonas.all,
                    onSelectPersona = { persona -> viewModel.openAiChat(persona, onOpenConversation) },
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(InboxFilter.entries) { filter ->
                        val selected = filter == selectedFilter
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.onFilterSelected(filter) },
                            label = { Text(text = filter.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primary.copy(alpha = 0.22f),
                                selectedLabelColor = primary,
                                containerColor = surface,
                                labelColor = YamiTextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = divider,
                                selectedBorderColor = primary.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                        )
                    }
                }

                when (val state = conversationsState) {
                    is UiState.Loading -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = primary)
                        }
                    }
                    is UiState.Error -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            Text(state.message, style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFCA5A5)))
                        }
                    }
                    is UiState.Success -> {
                        val filtered = remember(state.data, searchQuery, selectedFilter) {
                            state.data.filter { conv ->
                                val matchesFilter = when (selectedFilter) {
                                    InboxFilter.ALL -> true
                                    InboxFilter.DIRECT -> conv.parsedType == ConversationType.DIRECT
                                    InboxFilter.GROUPS -> conv.parsedType == ConversationType.GROUP
                                    InboxFilter.AI -> conv.parsedType == ConversationType.AI
                                }
                                val query = searchQuery.trim().lowercase()
                                val matchesQuery = query.isEmpty() ||
                                    conv.displayTitleFor(currentUserId).lowercase().contains(query) ||
                                    conv.lastMessageText.lowercase().contains(query)
                                matchesFilter && matchesQuery
                            }
                        }

                        val activeConversations = remember(filtered, currentUserId) {
                            filtered.filter { !it.isArchivedFor(currentUserId) }
                                .sortedWith(
                                    compareByDescending<Conversation> { it.isPinnedFor(currentUserId) }
                                        .thenByDescending {
                                            (it.lastMessageAt ?: it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L
                                        }
                                )
                        }
                        val archivedConversations = remember(filtered, currentUserId) {
                            filtered.filter { it.isArchivedFor(currentUserId) }
                                .sortedByDescending {
                                    (it.lastMessageAt ?: it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L
                                }
                        }

                        if (activeConversations.isEmpty() && archivedConversations.isEmpty()) {
                            EmptyInboxState(
                                hasSearch = searchQuery.isNotBlank(),
                                onStartAi = { viewModel.openAiChat(AiPersonas.all.first(), onOpenConversation) },
                                onStartNewChat = { showNewChatSheet = true },
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 84.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(items = activeConversations, key = { it.id }) { conversation ->
                                    ConversationListItem(
                                        conversation = conversation,
                                        currentUserId = currentUserId,
                                        directoryUsers = directoryUsers,
                                        onClick = { onOpenConversation(conversation.id) },
                                        onLongClick = { conversationForActions = conversation },
                                        onAudioCall = {
                                            if (conversation.parsedType == ConversationType.GROUP) {
                                                triggerGroupCallWithPermissions(conversation, CallType.AUDIO)
                                            } else {
                                                triggerCallWithPermissions(
                                                    peerUid = conversation.peerUidFor(currentUserId),
                                                    peerName = conversation.displayTitleFor(currentUserId),
                                                    peerPhoto = conversation.peerPhotoFor(currentUserId),
                                                    convId = conversation.id,
                                                    callType = CallType.AUDIO,
                                                )
                                            }
                                        },
                                        onVideoCall = {
                                            if (conversation.parsedType == ConversationType.GROUP) {
                                                triggerGroupCallWithPermissions(conversation, CallType.VIDEO)
                                            } else {
                                                triggerCallWithPermissions(
                                                    peerUid = conversation.peerUidFor(currentUserId),
                                                    peerName = conversation.displayTitleFor(currentUserId),
                                                    peerPhoto = conversation.peerPhotoFor(currentUserId),
                                                    convId = conversation.id,
                                                    callType = CallType.VIDEO,
                                                )
                                            }
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                    HorizontalDivider(
                                        color = divider.copy(alpha = 0.6f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 80.dp),
                                    )
                                }

                                if (archivedConversations.isNotEmpty()) {
                                    item(key = "archived_header") {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showArchivedSection = !showArchivedSection }
                                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                                .testTag("inbox_archived_toggle"),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Archive,
                                                    contentDescription = null,
                                                    tint = primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = "Discussions archivées (${archivedConversations.size})",
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        color = primary,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                )
                                            }
                                            Icon(
                                                imageVector = if (showArchivedSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                tint = YamiTextSecondary,
                                            )
                                        }
                                        HorizontalDivider(color = divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                                    }
                                    if (showArchivedSection) {
                                        items(items = archivedConversations, key = { "arch_${it.id}" }) { conversation ->
                                            ConversationListItem(
                                                conversation = conversation,
                                                currentUserId = currentUserId,
                                                directoryUsers = directoryUsers,
                                                onClick = { onOpenConversation(conversation.id) },
                                                onLongClick = { conversationForActions = conversation },
                                                onAudioCall = {
                                                    if (conversation.parsedType == ConversationType.GROUP) {
                                                        triggerGroupCallWithPermissions(conversation, CallType.AUDIO)
                                                    } else {
                                                        triggerCallWithPermissions(
                                                            peerUid = conversation.peerUidFor(currentUserId),
                                                            peerName = conversation.displayTitleFor(currentUserId),
                                                            peerPhoto = conversation.peerPhotoFor(currentUserId),
                                                            convId = conversation.id,
                                                            callType = CallType.AUDIO,
                                                        )
                                                    }
                                                },
                                                onVideoCall = {
                                                    if (conversation.parsedType == ConversationType.GROUP) {
                                                        triggerGroupCallWithPermissions(conversation, CallType.VIDEO)
                                                    } else {
                                                        triggerCallWithPermissions(
                                                            peerUid = conversation.peerUidFor(currentUserId),
                                                            peerName = conversation.displayTitleFor(currentUserId),
                                                            peerPhoto = conversation.peerPhotoFor(currentUserId),
                                                            convId = conversation.id,
                                                            callType = CallType.VIDEO,
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.animateItem(),
                                            )
                                            HorizontalDivider(
                                                color = divider.copy(alpha = 0.6f),
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(start = 80.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isBusy) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                ) {
                    CircularProgressIndicator(color = primary)
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewChatAndGroupSheet(
            currentUserId = currentUserId,
            directoryUsers = directoryUsers,
            onDismiss = { showNewChatSheet = false },
            onSelectDirectUser = { peer ->
                showNewChatSheet = false
                viewModel.openDirectChat(peer, onOpenConversation)
            },
            onCallDirectUser = { peer, callType ->
                showNewChatSheet = false
                val convId = if (currentUserId == peer.uid) {
                    "dm_$currentUserId"
                } else {
                    "dm_${listOf(currentUserId, peer.uid).sorted().joinToString("_")}"
                }
                triggerCallWithPermissions(
                    peerUid = peer.uid,
                    peerName = peer.displayName,
                    peerPhoto = peer.photoUrl,
                    convId = convId,
                    callType = callType,
                )
            },
            onSelectAiPersona = { persona ->
                showNewChatSheet = false
                viewModel.openAiChat(persona, onOpenConversation)
            },
            onCreateGroup = { title, description, photoUri, peers ->
                showNewChatSheet = false
                viewModel.createGroupChat(context, title, description, photoUri, peers, onOpenConversation)
            },
        )
    }

    if (showJoinGroupDialog) {
        AlertDialog(
            onDismissRequest = { showJoinGroupDialog = false },
            containerColor = surfaceElevated,
            title = { Text("Rejoindre un groupe", color = YamiTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Entrez le code d'invitation du groupe.",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase().take(12) },
                        placeholder = { Text("Ex : A1B2C3") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("join_group_code_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = joinCodeInput.trim()
                        showJoinGroupDialog = false
                        joinCodeInput = ""
                        viewModel.joinGroupByInviteCode(code, onOpenConversation)
                    },
                    enabled = joinCodeInput.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    modifier = Modifier.testTag("confirm_join_group_code_button"),
                ) {
                    Text("Rejoindre", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinGroupDialog = false }) {
                    Text("Annuler", color = YamiTextSecondary)
                }
            },
        )
    }

    conversationForActions?.let { conv ->
        val canDelete = conv.createdBy == currentUserId || conv.parsedType == ConversationType.AI
        val isPinned = conv.isPinnedFor(currentUserId)
        val isArchived = conv.isArchivedFor(currentUserId)
        ModalBottomSheet(
            onDismissRequest = { conversationForActions = null },
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = conv.displayTitleFor(currentUserId),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.togglePinConversation(conv)
                            conversationForActions = null
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .testTag("conv_action_pin"),
                ) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, tint = primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isPinned) "Désépingler la discussion" else "Épingler en haut",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.toggleArchiveConversation(conv)
                            conversationForActions = null
                        }
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .testTag("conv_action_archive"),
                ) {
                    Icon(
                        imageVector = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isArchived) "Désarchiver" else "Archiver la discussion",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (canDelete) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                viewModel.deleteConversation(conv.id)
                                conversationForActions = null
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .testTag("conv_action_delete"),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = YamiErrorRed)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Supprimer la discussion",
                            style = MaterialTheme.typography.bodyLarge.copy(color = YamiErrorRed),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showFriendsSheet) {
        FriendsAndInvitesSheet(
            currentUserId = currentUserId,
            currentUserProfile = currentUserProfile,
            directoryUsers = directoryUsers,
            friendRequests = friendRequests,
            onDismiss = { showFriendsSheet = false },
            onSendFriendRequest = viewModel::sendFriendRequest,
            onAcceptFriendRequest = viewModel::acceptFriendRequest,
            onDeclineFriendRequest = viewModel::declineFriendRequest,
            onCancelFriendRequest = viewModel::cancelFriendRequest,
            onRemoveFriend = viewModel::removeFriend,
            onOpenDirectChat = { peer ->
                showFriendsSheet = false
                viewModel.openDirectChat(peer, onOpenConversation)
            },
        )
    }

    if (showCallHistorySheet) {
        CallHistorySheet(
            currentUserId = currentUserId,
            calls = callHistory,
            directoryUsers = directoryUsers,
            onDismiss = { showCallHistorySheet = false },
            onCallBackDirect = { peerUid, peerName, peerPhoto, convId, callType ->
                showCallHistorySheet = false
                triggerCallWithPermissions(peerUid, peerName, peerPhoto, convId, callType)
            },
            onOpenConversation = { convId ->
                showCallHistorySheet = false
                onOpenConversation(convId)
            },
        )
    }
}

@Composable
private fun AiContactsQuickStrip(
    personas: List<AiPersona>,
    onSelectPersona: (AiPersona) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .padding(top = 10.dp, bottom = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = YamiVioletAi, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Raccourcis IA",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = YamiTextSecondary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(personas, key = { it.id }) { persona ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectPersona(persona) }
                        .padding(vertical = 4.dp)
                        .testTag("ai_quick_${persona.id}"),
                ) {
                    YamiAvatar(title = persona.name, aiPersona = persona, size = 54.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = persona.name,
                        style = MaterialTheme.typography.labelSmall.copy(color = YamiTextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationListItem(
    conversation: Conversation,
    currentUserId: String,
    directoryUsers: List<UserDirectoryEntry>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val title = conversation.displayTitleFor(currentUserId)
    val type = conversation.parsedType
    val unreadCount = conversation.unreadCountFor(currentUserId)
    val hasUnread = unreadCount > 0
    val isPinned = conversation.isPinnedFor(currentUserId)
    val canDirectCall = (type == ConversationType.DIRECT &&
        conversation.memberUids.size >= 2 &&
        conversation.peerUidFor(currentUserId) != currentUserId) ||
        (type == ConversationType.GROUP && conversation.memberUids.size >= 2)
    val timeLabel = remember(conversation.lastMessageAt, conversation.updatedAt) {
        formatConversationTimestamp(conversation.lastMessageAt ?: conversation.updatedAt)
    }

    Surface(
        color = if (hasUnread) primary.copy(alpha = 0.11f) else Color.Transparent,
        border = if (hasUnread) BorderStroke(1.dp, primary.copy(alpha = 0.34f)) else null,
        shape = if (hasUnread) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (hasUnread) 8.dp else 0.dp, vertical = if (hasUnread) 3.dp else 0.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = if (hasUnread) 10.dp else 16.dp, vertical = 10.dp)
                .testTag("conversation_item_${conversation.id}"),
        ) {
            ConversationAvatar(
                conversation = conversation,
                currentUserId = currentUserId,
                directoryUsers = directoryUsers,
                size = 54.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Épinglée",
                                tint = primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = YamiTextPrimary,
                                fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (type == ConversationType.AI) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(color = YamiVioletContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "IA",
                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiVioletAi, fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        } else if (type == ConversationType.GROUP) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(color = primary.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "${conversation.memberUids.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (hasUnread) primary else YamiTextSecondary,
                            fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val previewPrefix = if (type == ConversationType.GROUP &&
                    conversation.lastMessageSenderName.isNotBlank() &&
                    !conversation.lastMessageText.startsWith("Groupe créé")
                ) {
                    "${conversation.lastMessageSenderName}: "
                } else {
                    ""
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = (previewPrefix + conversation.lastMessageText).ifBlank { "Aucun message" },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (hasUnread) YamiTextPrimary else YamiTextSecondary,
                            fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(primary)
                                .testTag("unread_badge_${conversation.id}"),
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
            }

            if (canDirectCall) {
                IconButton(
                    onClick = onAudioCall,
                    modifier = Modifier.testTag("inbox_call_audio_${conversation.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Appel vocal direct",
                        tint = primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onVideoCall,
                    modifier = Modifier.testTag("inbox_call_video_${conversation.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Appel vidéo direct",
                        tint = primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyInboxState(
    hasSearch: Boolean,
    onStartAi: () -> Unit,
    onStartNewChat: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(32.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(primary.copy(alpha = 0.24f), YamiVioletAi.copy(alpha = 0.22f)))),
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = primary, modifier = Modifier.size(34.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (hasSearch) "Aucun résultat" else "Aucune discussion",
            style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasSearch) "Essayez un autre mot-clé."
            else "Démarrez une discussion ou rejoignez un groupe.",
            style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
        )
        if (!hasSearch) {
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onStartAi,
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Yami IA", color = Color.White)
                }
                OutlinedButton(onClick = onStartNewChat, shape = RoundedCornerShape(14.dp)) {
                    Text("Nouveau chat", color = primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatAndGroupSheet(
    currentUserId: String,
    directoryUsers: List<UserDirectoryEntry>,
    onDismiss: () -> Unit,
    onSelectDirectUser: (UserDirectoryEntry) -> Unit,
    onCallDirectUser: (UserDirectoryEntry, CallType) -> Unit,
    onSelectAiPersona: (AiPersona) -> Unit,
    onCreateGroup: (title: String, description: String, photoUri: Uri?, peers: List<UserDirectoryEntry>) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var groupTitle by remember { mutableStateOf("") }
    var groupDescription by remember { mutableStateOf("") }
    var groupPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showGroupPhotoCropper by remember { mutableStateOf(false) }
    val selectedMembers = remember { mutableStateListOf<UserDirectoryEntry>() }

    val otherUsers = remember(directoryUsers, currentUserId, search) {
        val q = search.trim().lowercase()
        directoryUsers.filter { entry ->
            q.isEmpty() || entry.displayName.lowercase().contains(q) || entry.handle.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = YamiTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = primary,
                    )
                },
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Contacts & Appels") },
                    icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Nouveau groupe") },
                    icon = { Icon(Icons.Rounded.GroupAdd, contentDescription = null) },
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { showGroupPhotoCropper = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(54.dp).testTag("new_group_photo_button"),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = "Photo du groupe", tint = primary)
                        if (groupPhotoUri != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Modifiée", color = primary)
                        }
                    }
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(80) },
                        label = { Text("Nom du groupe") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("group_title_input"),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = groupDescription,
                    onValueChange = { groupDescription = it.take(240) },
                    label = { Text("Description (optionnel)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("group_description_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Rechercher un utilisateur Yami...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                if (selectedTab == 0) {
                    item {
                        Text(
                            text = "Contacts IA",
                            style = MaterialTheme.typography.labelMedium.copy(color = YamiVioletAi),
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                    items(AiPersonas.all, key = { "ai_${it.id}" }) { persona ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAiPersona(persona) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                        ) {
                            YamiAvatar(title = persona.name, aiPersona = persona, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(persona.name, style = MaterialTheme.typography.titleSmall)
                                Text(persona.role, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
                            }
                        }
                    }
                    item {
                        Text(
                            text = "Utilisateurs Yami",
                            style = MaterialTheme.typography.labelMedium.copy(color = primary),
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                    }
                }

                val candidates = if (selectedTab == 1) otherUsers.filter { it.uid != currentUserId } else otherUsers
                if (candidates.isEmpty()) {
                    item {
                        Text(
                            text = "Aucun autre utilisateur trouvé.",
                            style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    items(candidates, key = { it.uid }) { user ->
                        val isSelf = user.uid == currentUserId
                        val isSelected = selectedMembers.any { it.uid == user.uid }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (selectedTab == 0) onSelectDirectUser(user)
                                    else if (isSelected) selectedMembers.removeAll { it.uid == user.uid }
                                    else selectedMembers.add(user)
                                }
                                .padding(vertical = 6.dp, horizontal = 6.dp),
                        ) {
                            YamiAvatar(
                                title = if (isSelf) "Messages enregistrés" else user.displayName,
                                photoUrl = user.photoUrl,
                                photoBase64 = user.photoBase64,
                                showOnlineDot = user.isEffectivelyOnline(),
                                size = 44.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSelf) "${user.displayName} (Messages enregistrés)" else user.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(user.handle, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
                            }
                            if (selectedTab == 0 && !isSelf) {
                                IconButton(
                                    onClick = { onCallDirectUser(user, CallType.AUDIO) },
                                    modifier = Modifier.testTag("contact_call_audio_${user.uid}"),
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Appel vocal", tint = primary)
                                }
                                IconButton(
                                    onClick = { onCallDirectUser(user, CallType.VIDEO) },
                                    modifier = Modifier.testTag("contact_call_video_${user.uid}"),
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Appel vidéo", tint = primary)
                                }
                            } else if (selectedTab == 1 && isSelected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Sélectionné", tint = primary)
                            }
                        }
                    }
                }
            }

            if (selectedTab == 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        onCreateGroup(groupTitle, groupDescription, groupPhotoUri, selectedMembers.toList())
                    },
                    enabled = groupTitle.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("create_group_confirm_button"),
                ) {
                    Text("Créer le groupe (${selectedMembers.size + 1} membres)", color = Color.White)
                }
            }
        }
    }

    if (showGroupPhotoCropper) {
        com.example.ui.components.PhotoPickerAndCropDialog(
            initialImageBase64 = null,
            isCircularCrop = true,
            title = "Photo du groupe",
            onDismiss = { showGroupPhotoCropper = false },
            onConfirmCroppedUri = { cropped ->
                groupPhotoUri = cropped
                showGroupPhotoCropper = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendsAndInvitesSheet(
    currentUserId: String,
    currentUserProfile: UserDirectoryEntry?,
    directoryUsers: List<UserDirectoryEntry>,
    friendRequests: List<FriendRequest>,
    onDismiss: () -> Unit,
    onSendFriendRequest: (UserDirectoryEntry) -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeclineFriendRequest: (FriendRequest) -> Unit,
    onCancelFriendRequest: (FriendRequest) -> Unit,
    onRemoveFriend: (UserDirectoryEntry) -> Unit,
    onOpenDirectChat: (UserDirectoryEntry) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val incomingRequests = remember(friendRequests, currentUserId) {
        friendRequests.filter {
            it.parsedStatus == FriendRequestStatus.PENDING && it.toUid == currentUserId
        }
    }
    val outgoingRequests = remember(friendRequests, currentUserId) {
        friendRequests.filter {
            it.parsedStatus == FriendRequestStatus.PENDING && it.fromUid == currentUserId
        }
    }
    var selectedTab by remember { mutableIntStateOf(if (incomingRequests.isNotEmpty()) 0 else 2) }
    var search by remember { mutableStateOf("") }

    val friendUids = remember(currentUserProfile?.friendUids) {
        currentUserProfile?.friendUids?.toSet().orEmpty()
    }
    val confirmedFriends = remember(directoryUsers, friendUids, search) {
        val q = search.trim().lowercase()
        directoryUsers.filter {
            it.uid != currentUserId &&
                it.uid in friendUids &&
                (q.isEmpty() || it.displayName.lowercase().contains(q) || it.handle.lowercase().contains(q))
        }
    }
    val searchablePeers = remember(directoryUsers, currentUserId, search) {
        val q = search.trim().lowercase()
        directoryUsers.filter {
            it.uid != currentUserId &&
                (q.isEmpty() || it.displayName.lowercase().contains(q) || it.handle.lowercase().contains(q))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = surface,
        contentColor = YamiTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = "Amis & Invitations",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(10.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = primary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = primary,
                    )
                },
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            if (incomingRequests.isNotEmpty()) "Invitations (${incomingRequests.size})"
                            else "Invitations",
                            maxLines = 1,
                        )
                    },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Amis (${friendUids.size})", maxLines = 1) },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Rechercher", maxLines = 1) },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab != 0) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Nom ou @identifiant...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("friends_sheet_search_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(340.dp),
            ) {
                when (selectedTab) {
                    0 -> {
                        if (incomingRequests.isEmpty() && outgoingRequests.isEmpty()) {
                            item {
                                Surface(
                                    color = surfaceElevated.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Aucune invitation en attente.",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        } else {
                            if (incomingRequests.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Reçues (${incomingRequests.size})",
                                        style = MaterialTheme.typography.labelMedium.copy(color = primary, fontWeight = FontWeight.SemiBold),
                                    )
                                }
                                items(incomingRequests, key = { "in_${it.id}" }) { req ->
                                    Surface(
                                        color = surfaceElevated.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(10.dp),
                                        ) {
                                            YamiAvatar(
                                                title = req.fromName,
                                                photoUrl = req.fromPhotoUrl,
                                                photoBase64 = req.fromPhotoBase64,
                                                size = 42.dp,
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.fromName, style = MaterialTheme.typography.titleSmall)
                                                Text(req.fromHandle, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
                                            }
                                            IconButton(
                                                onClick = { onAcceptFriendRequest(req) },
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(primary),
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = "Confirmer", tint = Color.White)
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            IconButton(
                                                onClick = { onDeclineFriendRequest(req) },
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(surface),
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Refuser", tint = YamiErrorRed)
                                            }
                                        }
                                    }
                                }
                            }
                            if (outgoingRequests.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Envoyées (${outgoingRequests.size})",
                                        style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                items(outgoingRequests, key = { "out_${it.id}" }) { req ->
                                    Surface(
                                        color = surfaceElevated.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(10.dp),
                                        ) {
                                            YamiAvatar(title = req.toName, size = 40.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.toName, style = MaterialTheme.typography.titleSmall)
                                                Text("En attente", style = MaterialTheme.typography.labelSmall.copy(color = primary))
                                            }
                                            TextButton(onClick = { onCancelFriendRequest(req) }) {
                                                Text("Annuler", color = YamiErrorRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (confirmedFriends.isEmpty()) {
                            item {
                                Text(
                                    text = "Aucun ami confirmé.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        } else {
                            items(confirmedFriends, key = { "fr_${it.uid}" }) { user ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenDirectChat(user) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    YamiAvatar(
                                        title = user.displayName,
                                        photoUrl = user.photoUrl,
                                        photoBase64 = user.photoBase64,
                                        showOnlineDot = user.isEffectivelyOnline(),
                                        size = 44.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(user.handle, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
                                    }
                                    IconButton(onClick = { onRemoveFriend(user) }) {
                                        Icon(Icons.Rounded.PersonRemove, contentDescription = "Retirer des amis", tint = YamiErrorRed)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (searchablePeers.isEmpty()) {
                            item {
                                Text(
                                    text = "Aucun utilisateur trouvé.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        } else {
                            items(searchablePeers, key = { "all_${it.uid}" }) { user ->
                                val isFriend = user.uid in friendUids
                                val incomingReq = incomingRequests.firstOrNull { it.fromUid == user.uid }
                                val outgoingReq = outgoingRequests.firstOrNull { it.toUid == user.uid }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenDirectChat(user) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    YamiAvatar(
                                        title = user.displayName,
                                        photoUrl = user.photoUrl,
                                        photoBase64 = user.photoBase64,
                                        showOnlineDot = user.isEffectivelyOnline(),
                                        size = 44.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(user.handle, style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary))
                                    }
                                    when {
                                        isFriend -> {
                                            Surface(
                                                color = YamiEmeraldOnline.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(10.dp),
                                            ) {
                                                Text(
                                                    text = "Ami(e)",
                                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiEmeraldOnline),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        incomingReq != null -> {
                                            Button(
                                                onClick = { onAcceptFriendRequest(incomingReq) },
                                                colors = ButtonDefaults.buttonColors(containerColor = primary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Text("Confirmer", color = Color.White)
                                            }
                                        }
                                        outgoingReq != null -> {
                                            Text(
                                                text = "Envoyée",
                                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                            )
                                        }
                                        else -> {
                                            OutlinedButton(
                                                onClick = { onSendFriendRequest(user) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Ajouter")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallHistorySheet(
    currentUserId: String,
    calls: List<CallSession>,
    directoryUsers: List<UserDirectoryEntry>,
    onDismiss: () -> Unit,
    onCallBackDirect: (peerUid: String, peerName: String, peerPhoto: String?, convId: String, callType: CallType) -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = surface,
        contentColor = YamiTextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = "Historique d'appels",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (calls.isEmpty()) {
                Surface(
                    color = surfaceElevated.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Aucun appel vocal ou vidéo enregistré pour le moment.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().height(380.dp),
                ) {
                    items(calls, key = { it.id }) { call ->
                        val isOutgoing = call.callerUid == currentUserId
                        val status = call.parsedStatus
                        val isUnansweredEnded = !isOutgoing &&
                            !call.isGroupCall &&
                            status == CallStatus.ENDED &&
                            call.answerSdp.isNullOrBlank()
                        val isMissedOrDeclined = !isOutgoing &&
                            (isUnansweredEnded || status == CallStatus.DECLINED || status == CallStatus.RINGING)
                        val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
                        val peerEntry = directoryUsers.firstOrNull { it.uid == peerUid }
                        val title = when {
                            call.isGroupCall -> call.conversationTitle.ifBlank { "Appel de groupe" }
                            isOutgoing -> call.calleeName.ifBlank { peerEntry?.displayName ?: "Contact" }
                            else -> call.callerName.ifBlank { peerEntry?.displayName ?: "Contact" }
                        }
                        val statusLabel = when {
                            isUnansweredEnded -> "Manqué"
                            status == CallStatus.DECLINED -> "Refusé"
                            status == CallStatus.RINGING -> if (isOutgoing) "Appel en cours" else "Sonnerie"
                            isOutgoing -> "Sortant"
                            else -> "Entrant"
                        }
                        val directionIcon = when {
                            isMissedOrDeclined -> Icons.Rounded.CallMissed
                            isOutgoing -> Icons.Rounded.CallMade
                            else -> Icons.Rounded.CallReceived
                        }
                        val directionColor = if (isMissedOrDeclined) YamiErrorRed else YamiEmeraldOnline
                        val dateText = formatCallTimestamp(call.createdAt ?: call.updatedAt)

                        Surface(
                            color = surfaceElevated.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (call.conversationId.isNotBlank()) {
                                        onOpenConversation(call.conversationId)
                                    }
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                YamiAvatar(
                                    title = title,
                                    photoUrl = peerEntry?.photoUrl ?: if (isOutgoing) call.calleePhoto else call.callerPhoto,
                                    photoBase64 = peerEntry?.photoBase64,
                                    size = 44.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = if (isMissedOrDeclined) Color(0xFFFCA5A5) else YamiTextPrimary,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = directionIcon,
                                            contentDescription = null,
                                            tint = directionColor,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$statusLabel • ${if (call.parsedCallType == CallType.VIDEO) "Vidéo" else "Vocal"}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                                        )
                                        if (dateText.isNotBlank()) {
                                            Text(
                                                text = " • $dateText",
                                                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                                            )
                                        }
                                    }
                                }
                                if (!call.isGroupCall && peerUid.isNotBlank() && peerUid != currentUserId && peerUid != "GROUP") {
                                    IconButton(
                                        onClick = {
                                            val convId = call.conversationId.ifBlank {
                                                "dm_${listOf(currentUserId, peerUid).sorted().joinToString("_")}"
                                            }
                                            onCallBackDirect(
                                                peerUid,
                                                title,
                                                peerEntry?.photoUrl ?: if (isOutgoing) call.calleePhoto else call.callerPhoto,
                                                convId,
                                                call.parsedCallType,
                                            )
                                        },
                                        modifier = Modifier.testTag("call_history_callback_${call.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (call.parsedCallType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                            contentDescription = "Rappeler",
                                            tint = primary,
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
}

private fun formatCallTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    return SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(date)
}

private fun formatConversationTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(date)
    } else {
        SimpleDateFormat("dd/MM", Locale.FRANCE).format(date)
    }
}
