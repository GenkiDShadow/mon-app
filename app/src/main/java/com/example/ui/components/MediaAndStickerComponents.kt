package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.core.ImageUtils
import com.example.core.MediaUtils
import com.example.core.StickerLabUtils
import com.example.core.StickerShape
import com.example.model.AiPersonas
import com.example.model.StickerItem
import com.example.model.UserDirectoryEntry
import com.example.ui.theme.YamiBackground
import com.example.ui.theme.YamiCoralAccent
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiDivider
import com.example.ui.theme.YamiSurface
import com.example.ui.theme.YamiSurfaceElevated
import com.example.ui.theme.YamiSurfaceHighest
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val YamiEmojiPalette = listOf(
    "😀", "😂", "🥹", "😍", "🤩", "😎", "🥳", "🤔",
    "😭", "😡", "🤯", "🫡", "❤️", "🧡", "💜", "🩵",
    "🔥", "✨", "🎉", "👏", "🙌", "👍", "🤝", "🙏",
    "🫶", "🚀", "🎧", "📸", "🎬", "☕", "🌙", "⚡",
)

@Composable
fun MediaDetailBadge(
    fileName: String?,
    sizeBytes: Long?,
    isVideo: Boolean = false,
    tintColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val cleanName = fileName?.takeIf { it.isNotBlank() } ?: return
    val sizeText = sizeBytes?.let { MediaUtils.formatFileSize(it) }
    Surface(
        color = Color.Black.copy(alpha = 0.28f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.InsertDriveFile,
                contentDescription = null,
                tint = tintColor.copy(alpha = 0.9f),
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (sizeText != null) "$cleanName • $sizeText" else cleanName,
                style = MaterialTheme.typography.labelSmall.copy(color = tintColor.copy(alpha = 0.9f)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun VoiceNoteBubbleContent(
    durationMs: Long,
    fileName: String?,
    sizeBytes: Long?,
    isActive: Boolean,
    isPaused: Boolean,
    playbackPositionMs: Long,
    playbackDurationMs: Long,
    isOutgoing: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val totalMs = (if (isActive && playbackDurationMs > 0L) playbackDurationMs else durationMs).coerceAtLeast(1000L)
    val currentPos = if (isActive || (isPaused && playbackPositionMs > 0L)) {
        playbackPositionMs.coerceIn(0L, totalMs)
    } else {
        0L
    }
    val progress = (currentPos.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val isCurrentlyPlaying = isActive && !isPaused
    val showPositionText = isActive || (isPaused && currentPos > 0L)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(min = 210.dp, max = 270.dp)
            .padding(vertical = 2.dp),
    ) {
        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isOutgoing) Color.White.copy(alpha = 0.22f) else YamiCyanPrimary),
        ) {
            Icon(
                imageVector = if (isCurrentlyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isCurrentlyPlaying) "Pause" else if (isPaused) "Reprendre le vocal" else "Écouter le vocal",
                tint = Color.White,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showPositionText) {
                            "${MediaUtils.formatDurationMs(currentPos)} / ${MediaUtils.formatDurationMs(totalMs)}"
                        } else {
                            "Vocal • ${MediaUtils.formatDurationMs(totalMs)}"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                if (isPaused) {
                    Text(
                        text = "Pause",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFFDE68A),
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            Slider(
                value = progress,
                onValueChange = { fraction ->
                    if (isActive || isPaused) {
                        onSeek((fraction * totalMs).toLong())
                    }
                },
                enabled = isActive || isPaused,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    disabledThumbColor = Color.White.copy(alpha = 0.55f),
                    disabledActiveTrackColor = Color.White.copy(alpha = 0.55f),
                    disabledInactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
            )
            if (!fileName.isNullOrBlank() || sizeBytes != null) {
                Text(
                    text = listOfNotNull(
                        fileName?.takeIf { it.isNotBlank() },
                        sizeBytes?.let { MediaUtils.formatFileSize(it) },
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.78f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun VideoAttachmentCard(
    thumbnailBase64: String?,
    fileName: String?,
    sizeBytes: Long?,
    onClick: () -> Unit,
    showFilenameBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(YamiSurfaceHighest)
            .clickable(onClick = onClick),
    ) {
        if (!thumbnailBase64.isNullOrBlank()) {
            Base64ImagePreview(
                base64 = thumbnailBase64,
                contentDescription = "Aperçu vidéo",
                clipRounded = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.08f),
                            Color.Black.copy(alpha = 0.38f),
                        )
                    )
                ),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .size(58.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Lire la vidéo",
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
        }
        Surface(
            color = Color.Black.copy(alpha = 0.52f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
                if (sizeBytes != null && sizeBytes > 0L) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = MediaUtils.formatFileSize(sizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                    )
                }
            }
        }
        if (showFilenameBadge && !fileName.isNullOrBlank()) {
            MediaDetailBadge(
                fileName = fileName,
                sizeBytes = sizeBytes,
                isVideo = true,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FullscreenVideoDialog(
    localUriString: String?,
    thumbnailBase64: String?,
    fileName: String?,
    sizeBytes: Long?,
    videoUriLoader: (suspend () -> Result<Uri>)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reloadNonce by remember { mutableIntStateOf(0) }
    var resolvedUri by remember(localUriString, videoUriLoader) {
        mutableStateOf(
            localUriString?.takeIf {
                it.isNotBlank() && MediaUtils.isLocalVideoReadable(context, it)
            }?.let(Uri::parse)
        )
    }
    var isLoadingVideo by remember(localUriString, videoUriLoader) {
        mutableStateOf(resolvedUri == null && videoUriLoader != null)
    }
    var loadError by remember(localUriString, videoUriLoader) {
        mutableStateOf<String?>(null)
    }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var fillScreen by remember { mutableStateOf(true) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                loadError = "Format vidéo non pris en charge ou fichier corrompu."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(localUriString, videoUriLoader, reloadNonce) {
        if (videoUriLoader != null) {
            isLoadingVideo = true
            loadError = null
            videoUriLoader()
                .onSuccess { uri ->
                    resolvedUri = uri
                    isLoadingVideo = false
                }
                .onFailure { err ->
                    isLoadingVideo = false
                    loadError = err.localizedMessage ?: "Lecture vidéo impossible."
                }
        } else if (resolvedUri == null) {
            loadError = "Fichier vidéo introuvable."
        }
    }

    LaunchedEffect(resolvedUri) {
        val uri = resolvedUri ?: return@LaunchedEffect
        loadError = null
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(exoPlayer, resolvedUri) {
        while (true) {
            if (resolvedUri != null) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
            }
            delay(200L)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val activeUri = resolvedUri
            if (activeUri != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            player = exoPlayer
                            resizeMode = if (fillScreen) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                        view.resizeMode = if (fillScreen) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!thumbnailBase64.isNullOrBlank()) {
                Base64ImagePreview(
                    base64 = thumbnailBase64,
                    contentDescription = "Aperçu vidéo",
                    contentScale = if (fillScreen) ContentScale.Crop else ContentScale.Fit,
                    clipRounded = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isLoadingVideo) {
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp),
                    ) {
                        CircularProgressIndicator(color = YamiCyanPrimary)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Téléchargement de la vidéo...",
                            style = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                        )
                    }
                }
            }

            if (!loadError.isNullOrBlank()) {
                Surface(
                    color = Color(0xFF3F1D1D).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(18.dp),
                    ) {
                        Text(
                            text = loadError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFCA5A5)),
                        )
                        if (videoUriLoader != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(onClick = { reloadNonce++ }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = YamiCyanPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Réessayer", color = YamiCyanPrimary)
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { fillScreen = !fillScreen }
                        .testTag("fullscreen_video_scale_toggle"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = if (fillScreen) Icons.Rounded.FitScreen else Icons.Rounded.Fullscreen,
                            contentDescription = if (fillScreen) "Ajuster la vidéo" else "Remplir l'écran",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (fillScreen) "Ajuster" else "Remplir",
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                        )
                    }
                }

                IconButton(
                    onClick = {
                        if (!isDownloading) {
                            isDownloading = true
                            scope.launch {
                                val targetUri = resolvedUri?.toString()
                                    ?: videoUriLoader?.invoke()?.getOrNull()?.toString()
                                val res = MediaUtils.saveVideoUriToGallery(context, targetUri, fileName)
                                isDownloading = false
                                downloadMessage = res.getOrElse {
                                    it.localizedMessage ?: "Téléchargement impossible."
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(YamiCyanPrimary.copy(alpha = 0.9f))
                        .testTag("fullscreen_video_download_button"),
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Télécharger la vidéo",
                            tint = Color.White,
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f)),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fermer la vidéo", tint = Color.White)
                }
            }

            if (activeUri != null && loadError == null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (durationMs > 0L) {
                            Slider(
                                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                                onValueChange = { nextPos ->
                                    positionMs = nextPos.toLong()
                                    exoPlayer.seekTo(positionMs)
                                },
                                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = YamiCyanPrimary,
                                    activeTrackColor = YamiCyanPrimary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                                ),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                            exoPlayer.seekTo(0L)
                                        }
                                        exoPlayer.play()
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Lecture",
                                    tint = Color.White,
                                )
                            }
                            Text(
                                text = if (durationMs > 0L) {
                                    "${MediaUtils.formatDurationMs(positionMs)} / ${MediaUtils.formatDurationMs(durationMs)}"
                                } else {
                                    sizeBytes?.let { MediaUtils.formatFileSize(it) } ?: "Vidéo"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                            )
                        }
                    }
                }
            }

            downloadMessage?.let { msg ->
                Surface(
                    color = Color.Black.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 72.dp, start = 20.dp, end = 20.dp),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun MentionAutocompletePopup(
    queryAfterAt: String,
    candidates: List<UserDirectoryEntry>,
    onSelectYamiAi: () -> Unit = {},
    onSelectUser: (UserDirectoryEntry) -> Unit,
    allowYamiAi: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cleanQuery = queryAfterAt.trim().lowercase()
    val showYami = allowYamiAi &&
        (cleanQuery.isEmpty() || "yami".contains(cleanQuery) || "ia".contains(cleanQuery))
    val matchingUsers = remember(candidates, cleanQuery) {
        candidates.filter {
            cleanQuery.isEmpty() ||
                it.displayName.lowercase().contains(cleanQuery) ||
                it.handle.lowercase().contains(cleanQuery)
        }.take(8)
    }

    if (!showYami && matchingUsers.isEmpty()) return

    Surface(
        color = YamiSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .border(1.dp, YamiDivider, RoundedCornerShape(16.dp)),
    ) {
        LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
            if (showYami) {
                item(key = "mention_yami_ai") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectYamiAi)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("mention_yami_ia_option"),
                    ) {
                        YamiAvatar(
                            title = "Yami IA",
                            aiPersona = AiPersonas.all.first(),
                            size = 34.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "@Yami IA",
                                style = MaterialTheme.typography.titleSmall.copy(color = YamiVioletAi),
                            )
                            Text(
                                text = "Réponse rapide",
                                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = YamiVioletAi,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            items(matchingUsers, key = { it.uid }) { user ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectUser(user) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    YamiAvatar(
                        title = user.displayName,
                        photoUrl = user.photoUrl,
                        photoBase64 = user.photoBase64,
                        size = 32.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary),
                        )
                        Text(
                            text = user.handle,
                            style = MaterialTheme.typography.labelSmall.copy(color = YamiCyanPrimary),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiAndStickerSheet(
    myStickers: List<StickerItem>,
    onDismiss: () -> Unit,
    onPickEmoji: (String) -> Unit,
    onPickSticker: (StickerItem) -> Unit,
    onOpenStickerLab: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = YamiSurface,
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
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                contentColor = YamiCyanPrimary,
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Emojis") })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("Mes Stickers (${myStickers.size})") },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (tab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    modifier = Modifier.height(230.dp),
                ) {
                    items(YamiEmojiPalette) { emoji ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPickEmoji(emoji) },
                        ) {
                            Text(text = emoji, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Stock personnel",
                        style = MaterialTheme.typography.labelLarge.copy(color = YamiTextSecondary),
                    )
                    Button(
                        onClick = onOpenStickerLab,
                        colors = ButtonDefaults.buttonColors(containerColor = YamiVioletAi),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("open_sticker_lab_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Labo Sticker", color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (myStickers.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Style,
                                contentDescription = null,
                                tint = YamiCyanPrimary,
                                modifier = Modifier.size(38.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Aucun sticker",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Créez-en un avec le Labo.",
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(220.dp),
                    ) {
                        items(myStickers, key = { it.id }) { sticker ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(YamiSurfaceElevated)
                                    .clickable { onPickSticker(sticker) }
                                    .padding(6.dp),
                            ) {
                                Base64ImagePreview(
                                    base64 = sticker.imageBase64,
                                    contentDescription = sticker.name,
                                    contentScale = ContentScale.Fit,
                                    clipRounded = false,
                                    modifier = Modifier.size(64.dp),
                                )
                                Text(
                                    text = sticker.name,
                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickerLabDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveSticker: (
        sourceBitmap: Bitmap,
        name: String,
        shape: StickerShape,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        borderColorArgb: Int?,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewStickerBase64 by remember { mutableStateOf<String?>(null) }
    var stickerName by remember { mutableStateOf("") }
    var selectedShape by remember { mutableStateOf(StickerShape.CIRCLE) }
    var zoom by remember { mutableFloatStateOf(1.1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var borderIndex by remember { mutableIntStateOf(1) }

    val borderOptions: List<Pair<String, Color?>> = remember {
        listOf(
            "Aucun" to null,
            "Cyan" to YamiCyanPrimary,
            "Violet" to YamiVioletAi,
            "Blanc" to Color.White,
            "Corail" to YamiCoralAccent,
        )
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = StickerLabUtils.loadPreviewBitmap(context, uri)
                pickedBitmap = bmp
            }
        }
    }

    LaunchedEffect(pickedBitmap, selectedShape, zoom, offsetX, borderIndex) {
        val bmp = pickedBitmap ?: return@LaunchedEffect
        val borderArgb = borderOptions[borderIndex].second?.toArgb()
        previewStickerBase64 = StickerLabUtils.renderStickerToBase64(
            source = bmp,
            shape = selectedShape,
            zoom = zoom,
            offsetXFraction = offsetX,
            offsetYFraction = 0f,
            borderColorArgb = borderArgb,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = YamiSurface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Labo de Stickers",
                        style = MaterialTheme.typography.titleLarge.copy(color = YamiTextPrimary),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fermer", tint = YamiTextSecondary)
                    }
                }
                Text(
                    text = "Importez une photo et recadrez-la en sticker transparent.",
                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                )
                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(148.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(YamiBackground)
                        .border(1.dp, YamiDivider, RoundedCornerShape(20.dp))
                        .clickable {
                            photoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("sticker_lab_pick_photo"),
                ) {
                    val b64 = previewStickerBase64
                    if (!b64.isNullOrBlank()) {
                        val bmp = remember(b64) { ImageUtils.decodeBase64ToBitmap(b64) }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Aperçu du sticker",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(128.dp),
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = YamiCyanPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Choisir une photo",
                                style = MaterialTheme.typography.labelMedium.copy(color = YamiCyanPrimary),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StickerShape.entries.forEach { shape ->
                        FilterChip(
                            selected = selectedShape == shape,
                            onClick = { selectedShape = shape },
                            label = { Text(shape.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = YamiVioletAi.copy(alpha = 0.28f),
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                if (pickedBitmap != null) {
                    Text(
                        text = "Zoom & cadrage",
                        style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 1f..2.6f,
                        colors = SliderDefaults.colors(thumbColor = YamiCyanPrimary, activeTrackColor = YamiCyanPrimary),
                    )
                    Slider(
                        value = offsetX,
                        onValueChange = { offsetX = it },
                        valueRange = -0.35f..0.35f,
                        colors = SliderDefaults.colors(thumbColor = YamiVioletAi, activeTrackColor = YamiVioletAi),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Contour :", style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary))
                        borderOptions.forEachIndexed { idx, (label, col) ->
                            Surface(
                                color = if (borderIndex == idx) YamiCyanPrimary.copy(alpha = 0.25f) else YamiSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { borderIndex = idx },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = col ?: YamiTextSecondary,
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = stickerName,
                    onValueChange = { stickerName = it.take(40) },
                    label = { Text("Nom du sticker") },
                    placeholder = { Text("Ex: Yami Cool") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sticker_name_input"),
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Changer photo", color = YamiCyanPrimary)
                    }
                    Button(
                        onClick = {
                            val bmp = pickedBitmap ?: return@Button
                            onSaveSticker(
                                bmp,
                                stickerName,
                                selectedShape,
                                zoom,
                                offsetX,
                                0f,
                                borderOptions[borderIndex].second?.toArgb(),
                            )
                        },
                        enabled = pickedBitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = YamiCyanPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_sticker_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Text("Enregistrer", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
