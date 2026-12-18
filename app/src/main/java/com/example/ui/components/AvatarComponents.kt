package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.ImageUtils
import com.example.core.MediaUtils
import com.example.model.AiPersona
import com.example.model.AiPersonas
import com.example.model.Conversation
import com.example.model.ConversationType
import com.example.model.UserDirectoryEntry
import com.example.ui.theme.YamiBackground
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiSurfaceHighest
import com.example.ui.theme.YamiVioletAi
import kotlinx.coroutines.launch
import kotlin.math.abs

private val AvatarGradients = listOf(
    listOf(Color(0xFF2AABEE), Color(0xFF1D6FE8)),
    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
    listOf(Color(0xFF10B981), Color(0xFF0EA5E9)),
    listOf(Color(0xFFF59E0B), Color(0xFFEF4444)),
    listOf(Color(0xFF6366F1), Color(0xFF2AABEE)),
)

@Composable
fun YamiAvatar(
    title: String,
    photoUrl: String? = null,
    photoBase64: String? = null,
    aiPersona: AiPersona? = null,
    isGroup: Boolean = false,
    showOnlineDot: Boolean = false,
    size: Dp = 50.dp,
    modifier: Modifier = Modifier,
) {
    val gradient = remember(title) {
        AvatarGradients[abs(title.hashCode()) % AvatarGradients.size]
    }
    val initials = remember(title) {
        title.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "Y" }
    }
    val decodedBitmap = remember(photoBase64) {
        if (!photoBase64.isNullOrBlank()) ImageUtils.decodeBase64ToBitmap(photoBase64) else null
    }
    val decodedImageBitmap = remember(decodedBitmap) { decodedBitmap?.asImageBitmap() }

    Box(modifier = modifier.size(size)) {
        val baseModifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .let {
                if (aiPersona != null) {
                    it.border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(YamiCyanPrimary, YamiVioletAi)),
                        shape = CircleShape,
                    )
                } else {
                    it
                }
            }

        when {
            aiPersona != null -> {
                Image(
                    painter = painterResource(id = aiPersona.avatarRes),
                    contentDescription = aiPersona.name,
                    contentScale = ContentScale.Crop,
                    modifier = baseModifier,
                )
            }
            decodedImageBitmap != null -> {
                Image(
                    bitmap = decodedImageBitmap,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = baseModifier.background(YamiSurfaceHighest),
                )
            }
            !photoUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = baseModifier.background(YamiSurfaceHighest),
                )
            }
            else -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = baseModifier.background(Brush.linearGradient(gradient)),
                ) {
                    if (isGroup) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = title,
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.48f),
                        )
                    } else {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            ),
                        )
                    }
                }
            }
        }

        if (aiPersona != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(YamiBackground)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(YamiCyanPrimary, YamiVioletAi))),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "IA",
                    tint = Color.White,
                    modifier = Modifier.size(10.dp),
                )
            }
        } else if (showOnlineDot) {
            val dotSize = (size * 0.28f).coerceIn(12.dp, 16.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(YamiBackground)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(YamiEmeraldOnline),
            )
        }
    }
}

@Composable
fun ConversationAvatar(
    conversation: Conversation,
    currentUserId: String,
    directoryUsers: List<UserDirectoryEntry> = emptyList(),
    size: Dp = 52.dp,
    modifier: Modifier = Modifier,
) {
    val type = conversation.parsedType
    val persona = if (type == ConversationType.AI) AiPersonas.findById(conversation.aiPersonaId) else null
    val peerUid = conversation.peerUidFor(currentUserId)
    val directoryPeer = remember(directoryUsers, peerUid, type) {
        if (type == ConversationType.DIRECT) directoryUsers.firstOrNull { it.uid == peerUid } else null
    }
    YamiAvatar(
        title = conversation.displayTitleFor(currentUserId),
        photoUrl = if (type == ConversationType.GROUP) null else (directoryPeer?.photoUrl ?: conversation.peerPhotoFor(currentUserId)),
        photoBase64 = if (type == ConversationType.GROUP) conversation.groupPhotoBase64 else directoryPeer?.photoBase64,
        aiPersona = persona,
        isGroup = type == ConversationType.GROUP,
        showOnlineDot = type == ConversationType.DIRECT && (directoryPeer?.isEffectivelyOnline() == true),
        size = size,
        modifier = modifier,
    )
}

@Composable
fun Base64ImagePreview(
    base64: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    clipRounded: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val bitmap: Bitmap? = remember(base64) { ImageUtils.decodeBase64ToBitmap(base64) }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            filterQuality = FilterQuality.High,
            modifier = modifier
                .let { if (clipRounded) it.clip(RoundedCornerShape(14.dp)) else it }
                .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        )
    }
}

@Composable
fun FullscreenImageDialog(
    base64: String,
    fileName: String? = null,
    showFillToggle: Boolean = true,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bitmap = remember(base64) { ImageUtils.decodeBase64ToBitmap(base64) }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    var fillScreen by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }

    fun clampOffset(candidate: Offset, currentScale: Float): Offset {
        if (currentScale <= 1.01f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = ((currentScale - 1f) * containerSize.width) / 2f
        val maxY = ((currentScale - 1f) * containerSize.height) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    if (imageBitmap != null) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .onSizeChanged { containerSize = it },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                val newOffset = if (newScale > 1.01f) {
                                    clampOffset(offset + pan, newScale)
                                } else {
                                    Offset.Zero
                                }
                                scale = newScale
                                offset = newOffset
                            }
                        },
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Photo en plein écran",
                        contentScale = if (fillScreen) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp),
                ) {
                    if (scale > 1.05f) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                                .testTag("fullscreen_image_zoom_reset"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOutMap,
                                    contentDescription = "Réinitialiser le zoom",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${(scale * 10).toInt() / 10.0}x",
                                    style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                                )
                            }
                        }
                    }

                    if (showFillToggle) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    fillScreen = !fillScreen
                                    scale = 1f
                                    offset = Offset.Zero
                                }
                                .testTag("fullscreen_image_scale_toggle"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    imageVector = if (fillScreen) Icons.Rounded.FitScreen else Icons.Rounded.Fullscreen,
                                    contentDescription = if (fillScreen) "Ajuster l'image" else "Remplir l'écran",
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
                    }

                    IconButton(
                        onClick = {
                            if (!isDownloading) {
                                isDownloading = true
                                scope.launch {
                                    val res = MediaUtils.saveImageBase64ToGallery(context, base64, fileName)
                                    isDownloading = false
                                    downloadMessage = res.getOrElse {
                                        it.localizedMessage ?: "Échec du téléchargement."
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(YamiCyanPrimary.copy(alpha = 0.9f))
                            .testTag("fullscreen_image_download_button"),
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
                                contentDescription = "Télécharger l'image",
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
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fermer l'image",
                            tint = Color.White,
                        )
                    }
                }

                downloadMessage?.let { msg ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp, start = 20.dp, end = 20.dp),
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
}
