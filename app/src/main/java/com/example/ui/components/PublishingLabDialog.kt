package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.ImageUtils
import com.example.core.MediaUtils
import com.example.core.MediaValidationResult
import com.example.core.StickerLabUtils
import com.example.data.OutgoingAttachment
import com.example.model.AttachmentType
import com.example.model.StickerItem
import com.example.model.UserDirectoryEntry
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioPhotoPreset(val label: String) {
    NATURAL("Naturel"),
    CYBER("Nuit Cyber"),
    BW("N&B Pro"),
    SEPIA("Ciné Sépia"),
    FRAME("Cadre Yami"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishingLabDialog(
    myStickers: List<StickerItem>,
    directoryUsers: List<UserDirectoryEntry>,
    currentUserId: String,
    isPublishing: Boolean,
    onDismiss: () -> Unit,
    onPublish: (caption: String, attachment: OutgoingAttachment, mentionedUids: List<String>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val bg = MaterialTheme.colorScheme.background
    val divider = MaterialTheme.colorScheme.outline

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Photo, 1 = Vidéo, 2 = Sticker
    var caption by remember { mutableStateOf("") }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf(false) }

    // Photo state
    var sourcePhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedPreset by remember { mutableStateOf(StudioPhotoPreset.NATURAL) }
    var styledPreviewBase64 by remember { mutableStateOf<String?>(null) }
    var photoName by remember { mutableStateOf<String?>(null) }
    var photoSizeBytes by remember { mutableStateOf<Long?>(null) }

    // Video state
    var videoAttachment by remember { mutableStateOf<OutgoingAttachment?>(null) }

    // Sticker state
    var selectedSticker by remember { mutableStateOf<StickerItem?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            preparing = true
            mediaError = null
            val info = MediaUtils.inspectUri(context, uri)
            if (info.sizeBytes > MediaUtils.MAX_IMAGE_BYTES) {
                mediaError = "Image trop volumineuse (${MediaUtils.formatFileSize(info.sizeBytes)}). Limite : 5 Mo."
                preparing = false
                return@launch
            }
            val bmp = StickerLabUtils.loadPreviewBitmap(context, uri)
            if (bmp == null) {
                mediaError = "Impossible de charger cette image."
            } else {
                sourcePhotoBitmap = bmp
                photoName = info.fileName
                photoSizeBytes = info.sizeBytes
            }
            preparing = false
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            preparing = true
            mediaError = null
            when (val res = MediaUtils.preparePickedMedia(context, uri)) {
                is MediaValidationResult.ValidVideo -> {
                    videoAttachment = OutgoingAttachment(
                        type = AttachmentType.VIDEO,
                        name = res.fileName,
                        sizeBytes = res.sizeBytes,
                        videoThumbnailBase64 = res.thumbnailBase64,
                        localMediaUri = res.localUriString,
                    )
                }
                is MediaValidationResult.ValidImage -> {
                    mediaError = "Veuillez sélectionner une vidéo (≤ 50 Mo)."
                }
                is MediaValidationResult.Invalid -> {
                    mediaError = res.reason
                }
            }
            preparing = false
        }
    }

    LaunchedEffect(sourcePhotoBitmap, selectedPreset, primary) {
        val src = sourcePhotoBitmap ?: return@LaunchedEffect
        preparing = true
        val styled = withContext(Dispatchers.Default) {
            applyStudioPreset(src, selectedPreset, primary.toArgb())
        }
        styledPreviewBase64 = ImageUtils.encodeBitmapToCompressedBase64(styled)
        if (styled !== src) styled.recycle()
        preparing = false
    }

    val activeAttachment: OutgoingAttachment? = when (modeTab) {
        0 -> styledPreviewBase64?.let { b64 ->
            OutgoingAttachment(
                type = AttachmentType.IMAGE,
                name = photoName ?: "studio_photo.jpg",
                sizeBytes = photoSizeBytes,
                imageBase64 = b64,
            )
        }
        1 -> videoAttachment
        else -> selectedSticker?.let { st ->
            OutgoingAttachment(
                type = AttachmentType.STICKER,
                name = st.name,
                stickerId = st.id,
                stickerBase64 = st.imageBase64,
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .border(1.dp, divider, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(primary.copy(alpha = 0.2f)),
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = primary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Labo de Publication",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "Photo, vidéo ou sticker",
                                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fermer le labo", tint = YamiTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TabRow(
                    selectedTabIndex = modeTab,
                    containerColor = bg,
                    contentColor = primary,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                ) {
                    Tab(
                        selected = modeTab == 0,
                        onClick = { modeTab = 0; mediaError = null },
                        text = { Text("Photo") },
                        icon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    Tab(
                        selected = modeTab == 1,
                        onClick = { modeTab = 1; mediaError = null },
                        text = { Text("Vidéo") },
                        icon = { Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    Tab(
                        selected = modeTab == 2,
                        onClick = { modeTab = 2; mediaError = null },
                        text = { Text("Sticker") },
                        icon = { Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!mediaError.isNullOrBlank()) {
                    Surface(
                        color = YamiErrorRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = mediaError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                when (modeTab) {
                    0 -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(bg)
                                .border(1.dp, divider, RoundedCornerShape(18.dp))
                                .clickable {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                .testTag("publishing_lab_pick_image"),
                        ) {
                            val b64 = styledPreviewBase64
                            if (!b64.isNullOrBlank()) {
                                val bmp = remember(b64) { ImageUtils.decodeBase64ToBitmap(b64) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Aperçu studio photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp),
                                ) {
                                    MediaDetailBadge(fileName = photoName, sizeBytes = photoSizeBytes)
                                }
                            } else if (preparing) {
                                CircularProgressIndicator(color = primary)
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = primary, modifier = Modifier.size(38.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("Importer une photo (max 5 Mo)", color = primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (sourcePhotoBitmap != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Style & Cadre",
                                style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StudioPhotoPreset.entries) { preset ->
                                    val selected = preset == selectedPreset
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedPreset = preset },
                                        label = { Text(preset.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = primary.copy(alpha = 0.24f),
                                            selectedLabelColor = Color.White,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        val vAtt = videoAttachment
                        if (vAtt != null) {
                            VideoAttachmentCard(
                                thumbnailBase64 = vAtt.videoThumbnailBase64,
                                fileName = vAtt.name,
                                sizeBytes = vAtt.sizeBytes,
                                onClick = {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Changer de vidéo", color = primary)
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(bg)
                                    .border(1.dp, divider, RoundedCornerShape(18.dp))
                                    .clickable {
                                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    }
                                    .testTag("publishing_lab_pick_video"),
                            ) {
                                if (preparing) {
                                    CircularProgressIndicator(color = primary)
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = primary, modifier = Modifier.size(38.dp))
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text("Sélectionner une vidéo (max 50 Mo)", color = primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (myStickers.isEmpty()) {
                            Surface(
                                color = bg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Votre stock de stickers est vide. Créez-en un depuis le Labo Sticker !",
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(myStickers, key = { it.id }) { st ->
                                    val chosen = selectedSticker?.id == st.id
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(92.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (chosen) primary.copy(alpha = 0.24f) else bg)
                                            .border(
                                                1.5.dp,
                                                if (chosen) primary else divider,
                                                RoundedCornerShape(14.dp),
                                            )
                                            .clickable { selectedSticker = st }
                                            .padding(8.dp),
                                    ) {
                                        Base64ImagePreview(
                                            base64 = st.imageBase64,
                                            contentDescription = st.name,
                                            contentScale = ContentScale.Fit,
                                            clipRounded = false,
                                            modifier = Modifier.size(60.dp),
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = st.name,
                                            style = MaterialTheme.typography.labelSmall.copy(color = YamiTextPrimary),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextField(
                    value = caption,
                    onValueChange = { caption = it.take(2000) },
                    placeholder = { Text("Ajouter une légende...", color = YamiTextSecondary) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = surfaceVariant,
                        unfocusedContainerColor = surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = YamiTextPrimary,
                        unfocusedTextColor = YamiTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 76.dp)
                        .testTag("publishing_lab_caption_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                val friendCandidates = remember(directoryUsers, currentUserId) {
                    directoryUsers.filter { it.uid != currentUserId }
                }
                if (friendCandidates.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Identifier un ami",
                            style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(friendCandidates, key = { it.uid }) { friend ->
                            val isTagged = friend.handle.isNotBlank() &&
                                caption.contains(friend.handle, ignoreCase = true)
                            FilterChip(
                                selected = isTagged,
                                onClick = {
                                    if (!isTagged) {
                                        caption = if (caption.isBlank()) {
                                            "${friend.handle} "
                                        } else {
                                            "${caption.trimEnd()} ${friend.handle} "
                                        }
                                    }
                                },
                                label = { Text(friend.handle.ifBlank { friend.displayName }) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primary.copy(alpha = 0.24f),
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val att = activeAttachment ?: OutgoingAttachment()
                        val mentionedUids = directoryUsers
                            .filter { user ->
                                user.uid != currentUserId &&
                                    user.handle.isNotBlank() &&
                                    caption.contains(user.handle, ignoreCase = true)
                            }
                            .map { it.uid }
                        onPublish(caption, att, mentionedUids)
                    },
                    enabled = !preparing && !isPublishing && (caption.trim().isNotEmpty() || activeAttachment != null),
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("publishing_lab_submit_button"),
                ) {
                    if (isPublishing || preparing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Publier sur Sekaï", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun applyStudioPreset(
    source: Bitmap,
    preset: StudioPhotoPreset,
    accentArgb: Int,
): Bitmap {
    if (preset == StudioPhotoPreset.NATURAL) return source
    val width = source.width.coerceAtLeast(1)
    val height = source.height.coerceAtLeast(1)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    when (preset) {
        StudioPhotoPreset.BW -> {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(source, 0f, 0f, paint)
        }
        StudioPhotoPreset.SEPIA -> {
            val cm = ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(source, 0f, 0f, paint)
        }
        StudioPhotoPreset.CYBER -> {
            val cm = ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0f, 0f, 8f,
                    0f, 1.02f, 0f, 0f, 12f,
                    0f, 0f, 1.28f, 0f, 24f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(source, 0f, 0f, paint)
        }
        StudioPhotoPreset.FRAME -> {
            canvas.drawBitmap(source, 0f, 0f, paint)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (minOf(width, height) * 0.04f).coerceAtLeast(8f)
                color = accentArgb
            }
            val inset = borderPaint.strokeWidth / 2f
            canvas.drawRoundRect(RectF(inset, inset, width - inset, height - inset), 28f, 28f, borderPaint)
        }
        StudioPhotoPreset.NATURAL -> Unit
    }
    return out
}
