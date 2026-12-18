package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.AttachmentType
import com.example.model.SekaiPost
import com.example.model.UserDirectoryEntry
import com.example.ui.theme.YamiCoralAccent
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiVioletAi
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SekaiFullscreenPostPage(
    post: SekaiPost,
    pageIndex: Int,
    totalPages: Int,
    isPageActive: Boolean,
    currentUserId: String,
    directoryUsers: List<UserDirectoryEntry>,
    resolvePlayableVideoUri: suspend (SekaiPost) -> Result<Uri>,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onImageClick: (String) -> Unit,
    onOpenFullscreenVideo: () -> Unit,
    onDownloadClick: () -> Unit,
    onStickerClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val isLiked = currentUserId in post.likedByUids
    val timeText = remember(post.createdAt) { formatSekaiPostTime(post.createdAt) }
    val hasDownloadableMedia = post.parsedAttachmentType == AttachmentType.IMAGE ||
        post.parsedAttachmentType == AttachmentType.VIDEO
    var captionExpanded by remember(post.id) { mutableStateOf(false) }

    val taggedNames = remember(post.mentionedUids, directoryUsers) {
        post.mentionedUids.mapNotNull { uid ->
            directoryUsers.firstOrNull { it.uid == uid }?.displayName
        }
    }
    val annotatedBody = remember(post.text, primary) {
        buildAnnotatedString {
            val regex = Regex("@[A-Za-z0-9_.-]+")
            var cursor = 0
            regex.findAll(post.text).forEach { match ->
                if (match.range.first > cursor) {
                    append(post.text.substring(cursor, match.range.first))
                }
                withStyle(SpanStyle(color = YamiCyanPrimary, fontWeight = FontWeight.Bold)) {
                    append(match.value)
                }
                cursor = match.range.last + 1
            }
            if (cursor < post.text.length) {
                append(post.text.substring(cursor))
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF060A14)),
    ) {
        when (post.parsedAttachmentType) {
            AttachmentType.IMAGE -> {
                if (!post.imageBase64.isNullOrBlank()) {
                    Base64ImagePreview(
                        base64 = post.imageBase64,
                        contentDescription = "Publication photo Sekaï",
                        contentScale = ContentScale.Fit,
                        clipRounded = false,
                        onClick = { onImageClick(post.imageBase64) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            AttachmentType.VIDEO -> {
                SekaiInlineVideoCanvas(
                    post = post,
                    isPageActive = isPageActive,
                    resolvePlayableVideoUri = resolvePlayableVideoUri,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            AttachmentType.STICKER -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0D1429), Color(0xFF1A1038), Color(0xFF070C17))
                            )
                        )
                        .clickable(onClick = onStickerClick),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        if (!post.stickerBase64.isNullOrBlank()) {
                            Surface(
                                color = Color.White.copy(alpha = 0.06f),
                                shape = RoundedCornerShape(32.dp),
                                modifier = Modifier
                                    .border(1.dp, YamiVioletAi.copy(alpha = 0.45f), RoundedCornerShape(32.dp)),
                            ) {
                                Base64ImagePreview(
                                    base64 = post.stickerBase64,
                                    contentDescription = "Sticker partagé",
                                    contentScale = ContentScale.Fit,
                                    clipRounded = false,
                                    modifier = Modifier
                                        .padding(24.dp)
                                        .size(210.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            color = YamiVioletAi.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.border(1.dp, YamiVioletAi.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
                        ) {
                            Text(
                                text = "+ Ajouter ce sticker à mon stock",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            else -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0B132B), Color(0xFF1B1442), Color(0xFF060B16))
                            )
                        )
                        .padding(horizontal = 28.dp),
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp)),
                    ) {
                        Text(
                            text = annotatedBody,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                        )
                    }
                }
            }
        }

        // Top subtle scrim for header readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent)
                    )
                ),
        )

        // Bottom gradient scrim for author metadata & captions
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                    )
                ),
        )

        // Bottom-left author & caption overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 88.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                YamiAvatar(
                    title = post.authorName,
                    photoUrl = post.authorPhotoUrl,
                    photoBase64 = post.authorPhotoBase64,
                    size = 42.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = post.authorName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = "${post.authorHandle} • $timeText",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.78f),
                        ),
                    )
                }
            }

            if (taggedNames.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = primary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                ) {
                    Text(
                        text = "Avec ${taggedNames.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (post.text.isNotBlank() && post.parsedAttachmentType != AttachmentType.NONE) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = annotatedBody,
                    maxLines = if (captionExpanded) 10 else 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.95f),
                    ),
                    modifier = Modifier.clickable { captionExpanded = !captionExpanded },
                )
            }
        }

        // Right-side vertical action rail
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 20.dp),
        ) {
            SekaiRailActionButton(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = "${post.likedByUids.size}",
                tint = if (isLiked) YamiCoralAccent else Color.White,
                contentDescription = "J'aime",
                onClick = onToggleLike,
            )
            SekaiRailActionButton(
                icon = Icons.Rounded.ChatBubbleOutline,
                label = "${post.commentsCount}",
                tint = Color.White,
                contentDescription = "Commentaires",
                onClick = onOpenComments,
                modifier = Modifier.testTag("open_comments_${post.id}"),
            )
            if (hasDownloadableMedia) {
                SekaiRailActionButton(
                    icon = Icons.Rounded.Download,
                    label = "Sauver",
                    tint = YamiCyanPrimary,
                    contentDescription = "Télécharger le média",
                    onClick = onDownloadClick,
                    modifier = Modifier.testTag("sekai_download_media_${post.id}"),
                )
            }
            if (post.parsedAttachmentType == AttachmentType.VIDEO) {
                SekaiRailActionButton(
                    icon = Icons.Rounded.Fullscreen,
                    label = "Lecteur",
                    tint = Color.White,
                    contentDescription = "Ouvrir le lecteur complet",
                    onClick = onOpenFullscreenVideo,
                )
            }
            if (post.parsedAttachmentType == AttachmentType.STICKER) {
                SekaiRailActionButton(
                    icon = Icons.Rounded.BookmarkAdd,
                    label = "Stock",
                    tint = YamiVioletAi,
                    contentDescription = "Ajouter au stock de stickers",
                    onClick = onStickerClick,
                )
            }
            if (post.authorUid == currentUserId) {
                SekaiRailActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Suppr.",
                    tint = Color(0xFFFCA5A5),
                    contentDescription = "Supprimer cette publication",
                    onClick = onDelete,
                )
            }

            Surface(
                color = Color.Black.copy(alpha = 0.56f),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = "${pageIndex + 1}/$totalPages",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SekaiRailActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun SekaiInlineVideoCanvas(
    post: SekaiPost,
    isPageActive: Boolean,
    resolvePlayableVideoUri: suspend (SekaiPost) -> Result<Uri>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var resolvedUri by remember(post.id) { mutableStateOf<Uri?>(null) }
    var isLoading by remember(post.id) { mutableStateOf(false) }
    var errorMsg by remember(post.id) { mutableStateOf<String?>(null) }
    var isPlaying by remember(post.id) { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val exoPlayer = remember(isPageActive, post.id) {
        if (isPageActive) {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
            }
        } else {
            null
        }
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) {
            onDispose {}
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    isPlaying = false
                    errorMsg = "Lecture impossible"
                }
            }
            exoPlayer.addListener(listener)
            onDispose {
                exoPlayer.removeListener(listener)
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(isPageActive, post.id, reloadNonce) {
        if (!isPageActive) return@LaunchedEffect
        if (resolvedUri == null || reloadNonce > 0) {
            isLoading = true
            errorMsg = null
            resolvePlayableVideoUri(post)
                .onSuccess { uri ->
                    resolvedUri = uri
                    isLoading = false
                }
                .onFailure { err ->
                    isLoading = false
                    errorMsg = err.localizedMessage ?: "Vidéo indisponible"
                }
        }
    }

    LaunchedEffect(exoPlayer, resolvedUri, isPageActive) {
        val player = exoPlayer ?: return@LaunchedEffect
        val uri = resolvedUri ?: return@LaunchedEffect
        if (isPageActive) {
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.playWhenReady = true
        }
    }

    Box(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                val player = exoPlayer ?: return@clickable
                if (player.isPlaying) {
                    player.pause()
                } else {
                    player.play()
                }
            },
    ) {
        if (isPageActive && exoPlayer != null && resolvedUri != null && errorMsg == null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!post.videoThumbnailBase64.isNullOrBlank()) {
            Base64ImagePreview(
                base64 = post.videoThumbnailBase64,
                contentDescription = "Aperçu vidéo",
                contentScale = ContentScale.Crop,
                clipRounded = false,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isLoading && isPageActive) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center),
            ) {
                CircularProgressIndicator(
                    color = YamiCyanPrimary,
                    modifier = Modifier.padding(16.dp).size(32.dp),
                )
            }
        } else if (!errorMsg.isNullOrBlank() && isPageActive) {
            Surface(
                color = Color(0xFF3F1D1D).copy(alpha = 0.9f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(errorMsg.orEmpty(), color = Color(0xFFFCA5A5))
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = { reloadNonce++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = YamiCyanPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Réessayer", color = YamiCyanPrimary)
                    }
                }
            }
        } else if (!isPlaying) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Lire la vidéo",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxSize(),
                )
            }
        }
    }
}

private fun formatSekaiPostTime(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "À l'instant"
    return SimpleDateFormat("dd MMM HH:mm", Locale.FRANCE).format(date)
}
