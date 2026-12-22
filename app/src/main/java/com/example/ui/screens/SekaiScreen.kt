package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AttachmentType
import com.example.model.SekaiPost
import com.example.model.SenderType
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.EmojiAndStickerSheet
import com.example.ui.components.FeedCardSkeleton
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.FullscreenVideoDialog
import com.example.ui.components.MediaDetailBadge
import com.example.ui.components.MentionAutocompletePopup
import com.example.ui.components.PublishingLabDialog
import com.example.ui.components.SekaiFullscreenPostPage
import com.example.ui.components.StickerLabDialog
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiAiBubble
import com.example.ui.theme.YamiAiBubbleBorder
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import com.example.ui.viewmodel.SekaiViewModel
import com.example.ui.viewmodel.StickerStockViewModel

private enum class SekaiFeedFilter(val label: String) {
    ALL("Tout"),
    VIDEOS("Vidéos"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SekaiScreen(
    viewModel: SekaiViewModel,
    stickerViewModel: StickerStockViewModel,
    currentUserProfile: UserDirectoryEntry?,
    directoryUsers: List<UserDirectoryEntry>,
    currentUserId: String,
    modifier: Modifier = Modifier,
) {
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val myStickers by viewModel.myStickers.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()
    val replyingToComment by viewModel.replyingToComment.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val isSavingSticker by stickerViewModel.isSaving.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant

    var draftPost by remember { mutableStateOf("") }
    var selectedFeedFilter by remember { mutableStateOf(SekaiFeedFilter.ALL) }
    var showComposerSheet by remember { mutableStateOf(false) }
    var showStickerSheet by remember { mutableStateOf(false) }
    var showStickerLab by remember { mutableStateOf(false) }
    var showPublishingLab by remember { mutableStateOf(false) }
    var commentsPost by remember { mutableStateOf<SekaiPost?>(null) }
    var zoomedImage by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var playingVideoPost by remember { mutableStateOf<SekaiPost?>(null) }
    var stickerToSavePost by remember { mutableStateOf<SekaiPost?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachMedia(context, uri)
    }

    val mentionQuery = remember(draftPost) {
        val lastAt = draftPost.lastIndexOf('@')
        if (lastAt >= 0 && !draftPost.substring(lastAt).contains('\n')) {
            draftPost.substring(lastAt + 1)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF060A14)),
    ) {
        when (val state = postsState) {
            is UiState.Loading -> {
                FeedCardSkeleton(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 60.dp)
                )
            }

            is UiState.Error -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
                    Surface(
                        color = Color(0xFF1F1622),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.border(1.dp, YamiErrorRed.copy(alpha = 0.4f), RoundedCornerShape(20.dp)),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(state.message, color = Color(0xFFFCA5A5))
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { viewModel.refreshFeed(context) }) {
                                Text("Réessayer")
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val filteredPosts = remember(state.data, selectedFeedFilter) {
                    when (selectedFeedFilter) {
                        SekaiFeedFilter.ALL -> state.data
                        SekaiFeedFilter.VIDEOS -> state.data.filter { it.parsedAttachmentType == AttachmentType.VIDEO }
                    }
                }

                if (filteredPosts.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF0B132B), Color(0xFF1A1038), Color(0xFF060A14))
                                )
                            )
                            .padding(28.dp),
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp)),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(46.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (selectedFeedFilter == SekaiFeedFilter.VIDEOS) {
                                        "Aucune vidéo publiée pour le moment."
                                    } else {
                                        "Aucune publication sur Sekaï."
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Partagez une photo, une vidéo ou un post plein écran avec vos amis.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { showComposerSheet = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Publier", color = Color.White)
                                    }
                                    OutlinedButton(
                                        onClick = { showPublishingLab = true },
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = primary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Studio Labo", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val pagerState = rememberPagerState(pageCount = { filteredPosts.size })
                    VerticalPager(
                        state = pagerState,
                        key = { index -> filteredPosts[index].id },
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        val post = filteredPosts[pageIndex]
                        SekaiFullscreenPostPage(
                            post = post,
                            pageIndex = pageIndex,
                            totalPages = filteredPosts.size,
                            isPageActive = pagerState.settledPage == pageIndex,
                            currentUserId = currentUserId,
                            directoryUsers = directoryUsers,
                            resolvePlayableVideoUri = { target ->
                                viewModel.resolvePlayableVideoUri(context, target)
                            },
                            onToggleLike = { viewModel.toggleLike(post.id) },
                            onOpenComments = {
                                commentsPost = post
                                viewModel.openCommentsForPost(post.id)
                            },
                            onImageClick = { b64 -> zoomedImage = b64 to post.attachmentName },
                            onOpenFullscreenVideo = { playingVideoPost = post },
                            onDownloadClick = { viewModel.downloadPostMedia(context, post) },
                            onStickerClick = { stickerToSavePost = post },
                            onDelete = { viewModel.deletePost(post.id) },
                        )
                    }
                }
            }
        }

        // Floating top bar: brand + Tout/Vidéos pill toggle + actions
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            val isNarrow = maxWidth < 360.dp
            val topBtnSize = if (isNarrow) 38.dp else 44.dp
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 6.dp else 8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Sekaï",
                            style = (if (isNarrow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(3.dp),
                            ) {
                                SekaiFeedFilter.entries.forEach { filter ->
                                    val selected = selectedFeedFilter == filter
                                    Surface(
                                        color = if (selected) primary else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedFeedFilter = filter }
                                            .testTag("sekai_filter_${filter.name.lowercase()}"),
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            modifier = Modifier.padding(
                                                horizontal = if (isNarrow) 8.dp else 12.dp,
                                                vertical = 6.dp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 4.dp else 6.dp)) {
                        IconButton(
                            onClick = { showComposerSheet = true },
                            modifier = Modifier
                                .size(topBtnSize)
                                .clip(CircleShape)
                                .background(primary)
                                .testTag("sekai_open_composer_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Nouvelle publication", tint = Color.White)
                        }
                        IconButton(
                            onClick = { showPublishingLab = true },
                            modifier = Modifier
                                .size(topBtnSize)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .testTag("sekai_publishing_lab_top_button"),
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Ouvrir le Labo de publication", tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.refreshFeed(context) },
                            modifier = Modifier
                                .size(topBtnSize)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .testTag("sekai_refresh_feed_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser et vider le cache vidéo", tint = primary)
                        }
                    }
                }

            if (!error.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = Color(0xFF45161B).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearError) { Text("OK", color = Color.White) }
                    }
                }
            }
            if (!feedback.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = primary.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            feedback.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearFeedback) { Text("OK", color = Color.White) }
                    }
                }
            }
        }
        }
    }

    if (showComposerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showComposerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YamiAvatar(
                            title = currentUserProfile?.displayName ?: "Moi",
                            photoUrl = currentUserProfile?.photoUrl,
                            photoBase64 = currentUserProfile?.photoBase64,
                            size = 40.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = currentUserProfile?.displayName ?: "Moi",
                                style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary),
                            )
                            Text(
                                text = currentUserProfile?.handle ?: "@yami",
                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                            )
                        }
                    }
                    Surface(
                        color = primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showComposerSheet = false
                                showPublishingLab = true
                            }
                            .testTag("sekai_publishing_lab_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Studio Labo",
                                style = MaterialTheme.typography.labelMedium.copy(color = primary, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = draftPost,
                    onValueChange = { draftPost = it.take(2000) },
                    placeholder = { Text("Exprimez-vous sur Sekaï...", color = YamiTextSecondary) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = surfaceElevated,
                        unfocusedContainerColor = surfaceElevated,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = YamiTextPrimary,
                        unfocusedTextColor = YamiTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sekai_post_input"),
                )

                if (mentionQuery != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    MentionAutocompletePopup(
                        queryAfterAt = mentionQuery,
                        candidates = directoryUsers.filter { it.uid != currentUserId },
                        allowYamiAi = false,
                        onSelectUser = { user ->
                            val idx = draftPost.lastIndexOf('@')
                            draftPost = draftPost.substring(0, idx) + "${user.handle} "
                        },
                    )
                }

                AnimatedVisibility(visible = pendingAttachment != null) {
                    pendingAttachment?.let { att ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(surfaceElevated)
                                .padding(10.dp),
                        ) {
                            val previewB64 = att.imageBase64 ?: att.videoThumbnailBase64 ?: att.stickerBase64
                            if (!previewB64.isNullOrBlank()) {
                                Base64ImagePreview(
                                    base64 = previewB64,
                                    contentDescription = "Aperçu pièce jointe",
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = att.name ?: att.type.name,
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextPrimary),
                                )
                                att.sizeBytes?.let { bytes ->
                                    MediaDetailBadge(
                                        fileName = att.name,
                                        sizeBytes = bytes,
                                        isVideo = att.type == AttachmentType.VIDEO,
                                    )
                                }
                            }
                            IconButton(onClick = viewModel::clearAttachment) {
                                Icon(Icons.Rounded.Close, contentDescription = "Retirer", tint = YamiTextSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row {
                        IconButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.testTag("sekai_attach_media_button"),
                        ) {
                            Icon(Icons.Rounded.PermMedia, contentDescription = "Photo ou vidéo", tint = primary)
                        }
                        IconButton(
                            onClick = {
                                draftPost = if (draftPost.endsWith(" ") || draftPost.isEmpty()) "${draftPost}@" else "$draftPost @"
                            },
                            modifier = Modifier.testTag("sekai_mention_button"),
                        ) {
                            Icon(Icons.Rounded.AlternateEmail, contentDescription = "Taguer un ami", tint = YamiTextSecondary)
                        }
                        IconButton(
                            onClick = { showStickerSheet = true },
                            modifier = Modifier.testTag("sekai_sticker_button"),
                        ) {
                            Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Stickers et emojis", tint = YamiVioletAi)
                        }
                    }

                    Button(
                        onClick = {
                            val author = currentUserProfile ?: UserDirectoryEntry(uid = currentUserId, displayName = "Moi")
                            val mentionedUids = directoryUsers
                                .filter { user ->
                                    user.uid != currentUserId &&
                                        user.handle.isNotBlank() &&
                                        draftPost.contains(user.handle, ignoreCase = true)
                                }
                                .map { it.uid }
                            viewModel.publishPost(author, draftPost, mentionedUids) {
                                draftPost = ""
                                showComposerSheet = false
                            }
                        },
                        enabled = (draftPost.trim().isNotEmpty() || pendingAttachment != null) && !isProcessing,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("sekai_publish_button"),
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Publier", color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showPublishingLab) {
        PublishingLabDialog(
            myStickers = myStickers,
            directoryUsers = directoryUsers,
            currentUserId = currentUserId,
            isPublishing = isProcessing,
            onDismiss = { showPublishingLab = false },
            onPublish = { caption, attachment, mentionedUids ->
                val author = currentUserProfile ?: UserDirectoryEntry(uid = currentUserId, displayName = "Moi")
                viewModel.publishFromStudio(author, caption, attachment, mentionedUids) {
                    showPublishingLab = false
                }
            },
        )
    }

    if (showStickerSheet) {
        EmojiAndStickerSheet(
            myStickers = myStickers,
            onDismiss = { showStickerSheet = false },
            onPickEmoji = { emoji -> draftPost += emoji },
            onPickSticker = { sticker ->
                viewModel.attachSticker(sticker)
                showStickerSheet = false
            },
            onOpenStickerLab = {
                showStickerSheet = false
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

    stickerToSavePost?.let { post ->
        val b64 = post.stickerBase64
        if (!b64.isNullOrBlank()) {
            ModalBottomSheet(
                onDismissRequest = { stickerToSavePost = null },
                containerColor = surface,
                contentColor = YamiTextPrimary,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(20.dp),
                ) {
                    Base64ImagePreview(
                        base64 = b64,
                        contentDescription = "Sticker",
                        contentScale = ContentScale.Fit,
                        clipRounded = false,
                        modifier = Modifier.size(120.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Sticker partagé par ${post.authorName}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            viewModel.saveOtherStickerToMyStock(post)
                            stickerToSavePost = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = YamiVioletAi),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("save_other_sticker_button"),
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ajouter à mon stock de stickers", color = Color.White)
                    }
                }
            }
        }
    }

    commentsPost?.let { post ->
        var commentDraft by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = {
                commentsPost = null
                viewModel.openCommentsForPost(null)
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                Text("Commentaires (${activeComments.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp),
                ) {
                    if (activeComments.isEmpty()) {
                        item {
                            Text(
                                text = "Aucun commentaire.",
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            )
                        }
                    } else {
                        items(activeComments, key = { it.id }) { comment ->
                            val isAi = comment.authorType == SenderType.AI.name
                            val isReply = !comment.parentCommentId.isNullOrBlank() || !comment.replyToAuthorName.isNullOrBlank()
                            Surface(
                                color = if (isAi) YamiAiBubble else surfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (isReply) 20.dp else 0.dp)
                                    .let {
                                        if (isAi) it.border(1.dp, YamiAiBubbleBorder, RoundedCornerShape(14.dp))
                                        else if (isReply) it.border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        else it
                                    },
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    if (!comment.replyToAuthorName.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(14.dp)
                                                    .background(primary, RoundedCornerShape(2.dp)),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "En réponse à ${comment.replyToAuthorName}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = primary,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = comment.authorName,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    color = if (isAi) YamiVioletAi else primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            )
                                            if (isAi) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = YamiVioletAi, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { viewModel.setReplyingToComment(comment) }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                .testTag("reply_comment_${comment.id}"),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Reply,
                                                contentDescription = "Répondre à ce commentaire",
                                                tint = primary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Répondre",
                                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(comment.text, style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary))
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = replyingToComment != null) {
                    replyingToComment?.let { target ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(primary.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Réponse à ${target.authorName}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = primary, fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = target.text,
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { viewModel.setReplyingToComment(null) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Annuler la réponse", tint = YamiTextSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it.take(1500) },
                        placeholder = {
                            Text(
                                if (replyingToComment != null) "Répondre à ${replyingToComment?.authorName}..."
                                else "Ajouter un commentaire..."
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = surfaceElevated,
                            unfocusedContainerColor = surfaceElevated,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = YamiTextPrimary,
                            unfocusedTextColor = YamiTextPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sekai_comment_input"),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val name = currentUserProfile?.displayName ?: "Moi"
                            viewModel.addComment(post.id, name, commentDraft)
                            commentDraft = ""
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(primary)
                            .testTag("sekai_comment_send_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer commentaire", tint = Color.White)
                    }
                }
            }
        }
    }

    zoomedImage?.let { (b64, name) ->
        FullscreenImageDialog(
            base64 = b64,
            fileName = name,
            showFillToggle = false,
            onDismiss = { zoomedImage = null },
        )
    }

    playingVideoPost?.let { videoPost ->
        FullscreenVideoDialog(
            localUriString = null,
            thumbnailBase64 = videoPost.videoThumbnailBase64,
            fileName = videoPost.attachmentName,
            sizeBytes = videoPost.attachmentSizeBytes,
            videoUriLoader = { viewModel.resolvePlayableVideoUri(context, videoPost) },
            onDismiss = { playingVideoPost = null },
        )
    }
}
