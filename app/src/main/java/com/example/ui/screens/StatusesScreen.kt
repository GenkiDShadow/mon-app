package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.model.FriendStatus
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiEmeraldOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.viewmodel.StatusesViewModel

private val StatusColorHexes = listOf(
    "#1D6FE8",
    "#8B5CF6",
    "#059669",
    "#DB2777",
    "#D97706",
    "#1E293B",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusesScreen(
    viewModel: StatusesViewModel,
    currentUserProfile: UserDirectoryEntry?,
    directoryUsers: List<UserDirectoryEntry>,
    currentUserId: String,
    readReceiptsEnabled: Boolean,
    onOpenFriendsManager: () -> Unit,
    onReplyPrivately: (FriendStatus, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    var showCreateSheet by remember { mutableStateOf(false) }
    var activeStatus by remember { mutableStateOf<FriendStatus?>(null) }
    var zoomedStatusImage by remember { mutableStateOf<String?>(null) }
    var viewersSheetStatus by remember { mutableStateOf<FriendStatus?>(null) }

    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val divider = MaterialTheme.colorScheme.outline

    Scaffold(
        containerColor = bg,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Statuts privés",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = YamiTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    val friendCount = currentUserProfile?.friendUids?.size ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = YamiEmeraldOnline,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Visibles uniquement par vos $friendCount ami(s) • 24h",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                        )
                    }
                }
                TextButton(
                    onClick = onOpenFriendsManager,
                    modifier = Modifier.testTag("statuses_manage_friends_button"),
                ) {
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = primary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Amis", color = primary)
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = YamiEmeraldOnline,
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier.testTag("create_status_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Nouveau statut")
            }
        },
        modifier = modifier,
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!error.isNullOrBlank()) {
                Surface(color = YamiErrorRed.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)))
                        TextButton(onClick = viewModel::clearError) { Text("OK", color = Color.White) }
                    }
                }
            }

            when (val state = statusesState) {
                is UiState.Loading -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = primary)
                    }
                }
                is UiState.Error -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        Text(state.message, color = Color(0xFFFCA5A5))
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Aucun statut actif",
                                    style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Vos statuts restent visibles pendant 24h pour vos amis.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { showCreateSheet = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                                    ) {
                                        Text("Publier", color = Color.White)
                                    }
                                    OutlinedButton(onClick = onOpenFriendsManager) {
                                        Text("Amis", color = primary)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxSize(),
                        ) {
                            items(state.data, key = { it.id }) { status ->
                                val bgColor = remember(status.backgroundHex) {
                                    runCatching { Color(android.graphics.Color.parseColor(status.backgroundHex)) }
                                        .getOrDefault(primary)
                                }
                                val isMine = status.authorUid == currentUserId
                                val alreadySeen = currentUserId in status.viewerUids

                                Surface(
                                    color = surface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            width = 1.5.dp,
                                            color = if (alreadySeen || isMine) divider else YamiEmeraldOnline,
                                            shape = RoundedCornerShape(18.dp),
                                        )
                                        .clickable {
                                            activeStatus = status
                                            if (!isMine) {
                                                viewModel.markViewed(
                                                    statusId = status.id,
                                                    viewer = currentUserProfile,
                                                    readReceiptsEnabled = readReceiptsEnabled,
                                                )
                                            }
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    2.5.dp,
                                                    if (alreadySeen || isMine) YamiTextSecondary else YamiEmeraldOnline,
                                                    CircleShape,
                                                )
                                                .padding(3.dp),
                                        ) {
                                            YamiAvatar(
                                                title = status.authorName,
                                                photoUrl = status.authorPhotoUrl,
                                                photoBase64 = status.authorPhotoBase64,
                                                size = 50.dp,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isMine) "${status.authorName} (Vous)" else status.authorName,
                                                style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary),
                                            )
                                            Text(
                                                text = status.text.ifBlank { "📷 Statut photo" },
                                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (isMine) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Surface(
                                                    color = primary.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { viewersSheetStatus = status }
                                                        .testTag("status_viewers_button_${status.id}"),
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Visibility,
                                                            contentDescription = "Voir qui a consulté",
                                                            tint = primary,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = "${status.viewerUids.size} vue(s) • Détails",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                color = primary,
                                                                fontWeight = FontWeight.SemiBold,
                                                            ),
                                                        )
                                                    }
                                                }
                                            } else if (status.likedByUids.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Favorite,
                                                        contentDescription = null,
                                                        tint = Color(0xFFFB7185),
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "${status.likedByUids.size}",
                                                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFB7185)),
                                                    )
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(bgColor),
                                        ) {
                                            if (!status.imageBase64.isNullOrBlank()) {
                                                Base64ImagePreview(
                                                    base64 = status.imageBase64,
                                                    contentDescription = "Miniature statut",
                                                    clipRounded = false,
                                                    modifier = Modifier.fillMaxSize(),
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
    }

    if (showCreateSheet) {
        var statusText by remember { mutableStateOf("") }
        var selectedHex by remember { mutableStateOf(StatusColorHexes.first()) }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }
        val picker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) pickedUri = uri }

        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text("Nouveau statut privé", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Visible uniquement par vos ${currentUserProfile?.friendUids?.size ?: 0} ami(s) pendant 24h.",
                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    StatusColorHexes.forEach { hex ->
                        val col = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (selectedHex == hex) 3.dp else 1.dp,
                                    color = if (selectedHex == hex) Color.White else divider,
                                    shape = CircleShape,
                                )
                                .clickable { selectedHex = hex },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it.take(300) },
                    label = { Text("Votre statut...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_text_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (pickedUri != null) {
                    AsyncImage(
                        model = pickedUri,
                        contentDescription = "Photo du statut",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = primary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo (≤ 5 Mo)", color = primary)
                    }
                    Button(
                        onClick = {
                            val author = currentUserProfile ?: UserDirectoryEntry(uid = currentUserId, displayName = "Moi")
                            viewModel.publishStatus(context, author, statusText, selectedHex, pickedUri) {
                                showCreateSheet = false
                            }
                        },
                        enabled = (statusText.trim().isNotEmpty() || pickedUri != null) && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("publish_status_button"),
                    ) {
                        Text("Publier", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    activeStatus?.let { selected ->
        val status = (statusesState as? UiState.Success)?.data?.firstOrNull { it.id == selected.id } ?: selected
        val isLiked = currentUserId in status.likedByUids
        val bgColor = remember(status.backgroundHex) {
            runCatching { Color(android.graphics.Color.parseColor(status.backgroundHex)) }
                .getOrDefault(primary)
        }
        var replyDraft by remember(status.id) { mutableStateOf("") }
        var photoScale by remember(status.id) { mutableFloatStateOf(1f) }
        var photoOffset by remember(status.id) { mutableStateOf(Offset.Zero) }
        var photoContainerSize by remember(status.id) { mutableStateOf(IntSize.Zero) }

        fun clampPhotoOffset(candidate: Offset, currentScale: Float): Offset {
            if (currentScale <= 1.01f || photoContainerSize.width == 0 || photoContainerSize.height == 0) {
                return Offset.Zero
            }
            val maxX = ((currentScale - 1f) * photoContainerSize.width) / 2f
            val maxY = ((currentScale - 1f) * photoContainerSize.height) / 2f
            return Offset(
                x = candidate.x.coerceIn(-maxX, maxX),
                y = candidate.y.coerceIn(-maxY, maxY),
            )
        }

        Dialog(
            onDismissRequest = { activeStatus = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BackHandler { activeStatus = null }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(bgColor, bg))),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            YamiAvatar(
                                title = status.authorName,
                                photoUrl = status.authorPhotoUrl,
                                photoBase64 = status.authorPhotoBase64,
                                size = 42.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = status.authorName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                                )
                                Text(
                                    text = status.authorHandle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.8f)),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (photoScale > 1.05f) {
                                IconButton(
                                    onClick = {
                                        photoScale = 1f
                                        photoOffset = Offset.Zero
                                    },
                                ) {
                                    Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Réinitialiser le zoom", tint = Color.White)
                                }
                            }
                            if (!status.imageBase64.isNullOrBlank()) {
                                IconButton(
                                    onClick = { zoomedStatusImage = status.imageBase64 },
                                    modifier = Modifier.testTag("status_fullscreen_expand_button"),
                                ) {
                                    Icon(Icons.Rounded.Fullscreen, contentDescription = "Plein écran et ajuster", tint = Color.White)
                                }
                            }
                            if (status.authorUid == currentUserId) {
                                IconButton(
                                    onClick = {
                                        viewModel.deleteStatus(status.id)
                                        activeStatus = null
                                    },
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Supprimer le statut", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { activeStatus = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = Color.White)
                            }
                        }
                    }

                    if (!status.imageBase64.isNullOrBlank()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clipToBounds()
                                    .onSizeChanged { photoContainerSize = it }
                                    .pointerInput(status.id) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (photoScale > 1.05f) {
                                                    photoScale = 1f
                                                    photoOffset = Offset.Zero
                                                } else {
                                                    photoScale = 2.2f
                                                }
                                            },
                                            onTap = {
                                                if (photoScale <= 1.05f) {
                                                    zoomedStatusImage = status.imageBase64
                                                }
                                            },
                                        )
                                    }
                                    .pointerInput(status.id) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (photoScale * zoom).coerceIn(1f, 4f)
                                            val nextOffset = if (nextScale > 1.01f) {
                                                clampPhotoOffset(photoOffset + pan, nextScale)
                                            } else {
                                                Offset.Zero
                                            }
                                            photoScale = nextScale
                                            photoOffset = nextOffset
                                        }
                                    }
                                    .testTag("status_fullscreen_photo"),
                            ) {
                                Base64ImagePreview(
                                    base64 = status.imageBase64,
                                    contentDescription = "Photo statut",
                                    contentScale = ContentScale.Fit,
                                    clipRounded = false,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = photoScale
                                            scaleY = photoScale
                                            translationX = photoOffset.x
                                            translationY = photoOffset.y
                                        },
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Image ajustée à l'écran • Pincez ou double-cliquez pour zoomer",
                                style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.72f)),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (status.text.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = status.text,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 10.dp),
                        ) {
                            if (status.text.isNotBlank()) {
                                Text(
                                    text = status.text,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        color = if (isLiked) Color(0xFFFB7185).copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = 1.dp,
                                color = if (isLiked) Color(0xFFFB7185) else Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .clickable { viewModel.toggleLikeStatus(status.id) }
                            .testTag("status_like_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isLiked) "Ne plus aimer" else "J'aime",
                                tint = if (isLiked) Color(0xFFFB7185) else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${status.likedByUids.size}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (isLiked) Color(0xFFFDA4AF) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }

                    if (status.authorUid == currentUserId) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { viewersSheetStatus = status }
                                .testTag("fullscreen_status_viewers_pill"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Vu par ${status.viewerUids.size} ami(s)",
                                    style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                                )
                            }
                        }
                    } else {
                        TextField(
                            value = replyDraft,
                            onValueChange = { replyDraft = it.take(500) },
                            placeholder = {
                                Text(
                                    text = "Répondre en privé...",
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.45f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("status_private_reply_input"),
                        )
                        IconButton(
                            onClick = {
                                val textToSend = replyDraft.trim()
                                if (textToSend.isNotEmpty()) {
                                    replyDraft = ""
                                    activeStatus = null
                                    onReplyPrivately(status, textToSend)
                                }
                            },
                            enabled = replyDraft.trim().isNotEmpty(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (replyDraft.trim().isNotEmpty()) YamiEmeraldOnline
                                    else Color.White.copy(alpha = 0.16f)
                                )
                                .testTag("status_private_reply_send"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Envoyer en privé",
                                tint = if (replyDraft.trim().isNotEmpty()) Color.Black else Color.White.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
            }
        }
    }

    zoomedStatusImage?.let { img ->
        FullscreenImageDialog(
            base64 = img,
            fileName = "statut_${activeStatus?.id ?: "photo"}.jpg",
            onDismiss = { zoomedStatusImage = null },
        )
    }

    viewersSheetStatus?.let { selected ->
        val latest = (statusesState as? UiState.Success)?.data?.firstOrNull { it.id == selected.id } ?: selected
        val namedViewers = remember(latest.viewerRecords) {
            latest.viewerRecords.values.sortedByDescending { it.viewedAtMs }
        }
        val anonymousViewCount = (latest.viewerUids.size - namedViewers.size).coerceAtLeast(0)

        ModalBottomSheet(
            onDismissRequest = { viewersSheetStatus = null },
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Vu par (${latest.viewerUids.size})",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    IconButton(onClick = { viewersSheetStatus = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = YamiTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (namedViewers.isEmpty() && latest.viewerUids.isEmpty()) {
                    Text(
                        text = "Aucun ami n'a encore consulté ce statut.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    namedViewers.forEach { entry ->
                        val peer = directoryUsers.firstOrNull { it.uid == entry.uid }
                        val timeText = remember(entry.viewedAtMs) {
                            if (entry.viewedAtMs > 0L) {
                                SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(entry.viewedAtMs))
                            } else {
                                ""
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            YamiAvatar(
                                title = peer?.displayName?.ifBlank { entry.displayName } ?: entry.displayName,
                                photoUrl = peer?.photoUrl,
                                photoBase64 = peer?.photoBase64,
                                showOnlineDot = peer?.isEffectivelyOnline() == true,
                                size = 42.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer?.displayName?.ifBlank { entry.displayName } ?: entry.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary),
                                )
                                val handleText = peer?.handle?.ifBlank { entry.handle } ?: entry.handle
                                if (handleText.isNotBlank()) {
                                    Text(
                                        text = handleText,
                                        style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                    )
                                }
                            }
                            if (timeText.isNotBlank()) {
                                Text(
                                    text = timeText,
                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                                )
                            }
                        }
                    }

                    if (anonymousViewCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = YamiTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$anonymousViewCount autre(s) vue(s) avec confirmation de lecture désactivée.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
