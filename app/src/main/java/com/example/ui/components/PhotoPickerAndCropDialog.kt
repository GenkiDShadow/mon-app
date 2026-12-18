package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.ImageUtils
import com.example.core.StickerLabUtils
import com.example.ui.theme.YamiBackground
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

private sealed interface GalleryPresetItem {
    val id: String
    val label: String

    data class LocalFile(override val id: String, override val label: String, val file: File) : GalleryPresetItem
    data class BundledRes(override val id: String, override val label: String, @DrawableRes val resId: Int) : GalleryPresetItem
    data class ProceduralArt(
        override val id: String,
        override val label: String,
        val c1: Int,
        val c2: Int,
        val accent: Int,
    ) : GalleryPresetItem
}

private val CuratedGalleryItems: List<GalleryPresetItem> = listOf(
    GalleryPresetItem.BundledRes("preset_yami", "Cyan", R.drawable.img_ai_yami_avatar_1797039277752),
    GalleryPresetItem.BundledRes("preset_muse", "Aurore", R.drawable.img_ai_muse_avatar_1797039278150),
    GalleryPresetItem.BundledRes("preset_optic", "Optic", R.drawable.img_ai_vision_avatar_1797039278445),
    GalleryPresetItem.BundledRes("preset_hero", "Nébuleuse", R.drawable.img_auth_hero_1797039290883),
    GalleryPresetItem.ProceduralArt("art_lagoon", "Lagon", 0xFF0EA5E9.toInt(), 0xFF0F172A.toInt(), 0xFF22D3EE.toInt()),
    GalleryPresetItem.ProceduralArt("art_emerald", "Émeraude", 0xFF10B981.toInt(), 0xFF064E3B.toInt(), 0xFF6EE7B7.toInt()),
    GalleryPresetItem.ProceduralArt("art_sunset", "Crépuscule", 0xFFF59E0B.toInt(), 0xFF831843.toInt(), 0xFFFDE047.toInt()),
    GalleryPresetItem.ProceduralArt("art_royal", "Minuit", 0xFF6366F1.toInt(), 0xFF0F172A.toInt(), 0xFFC084FC.toInt()),
)

@Composable
fun PhotoPickerAndCropDialog(
    initialImageBase64: String? = null,
    isCircularCrop: Boolean = true,
    title: String = "Choisir et recadrer",
    onDismiss: () -> Unit,
    onConfirmCroppedUri: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    val recentFiles = remember(context) {
        (context.cacheDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.startsWith("cropped_avatar_") && it.name.endsWith(".jpg") }
            .sortedByDescending { it.lastModified() }
            .take(6)
            .mapIndexed { index, file ->
                GalleryPresetItem.LocalFile("recent_$index", "Récents", file)
            }
    }
    val miniGalleryItems = remember(recentFiles) { recentFiles + CuratedGalleryItems }

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedItemId by remember { mutableStateOf("initial") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetXFraction by remember { mutableFloatStateOf(0f) }
    var offsetYFraction by remember { mutableFloatStateOf(0f) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var cropBoxSizePx by remember { mutableFloatStateOf(600f) }
    var isSaving by remember { mutableStateOf(false) }
    var isLoadingBitmap by remember { mutableStateOf(false) }

    val resetTransform = {
        zoom = 1f
        offsetXFraction = 0f
        offsetYFraction = 0f
        rotationDegrees = 0
    }

    LaunchedEffect(initialImageBase64) {
        if (!initialImageBase64.isNullOrBlank()) {
            sourceBitmap = withContext(Dispatchers.Default) {
                ImageUtils.decodeBase64ToBitmap(initialImageBase64)
            }
        }
        if (sourceBitmap == null) {
            sourceBitmap = loadPresetBitmap(context, CuratedGalleryItems.first())
            selectedItemId = CuratedGalleryItems.first().id
        }
    }

    val systemPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isLoadingBitmap = true
                val loaded = StickerLabUtils.loadPreviewBitmap(context, uri)
                if (loaded != null) {
                    sourceBitmap = loaded
                    selectedItemId = "device_pick"
                    resetTransform()
                }
                isLoadingBitmap = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = YamiBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Annuler", tint = YamiTextPrimary)
                        }
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "Glissez et pincez pour recadrer",
                                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val bmp = sourceBitmap
                            if (bmp != null && !isSaving) {
                                isSaving = true
                                scope.launch {
                                    val savedUri = exportCroppedAvatarUri(
                                        context = context,
                                        source = bmp,
                                        zoom = zoom,
                                        offsetXFraction = offsetXFraction,
                                        offsetYFraction = offsetYFraction,
                                        rotationDegrees = rotationDegrees,
                                    )
                                    isSaving = false
                                    if (savedUri != null) {
                                        onConfirmCroppedUri(savedUri)
                                    }
                                }
                            }
                        },
                        enabled = sourceBitmap != null && !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("photo_crop_confirm_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Valider", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive WYSIWYG Crop Canvas
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black)
                        .border(1.dp, divider, RoundedCornerShape(22.dp))
                        .onSizeChanged { cropBoxSizePx = max(1, it.width).toFloat() }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                val box = cropBoxSizePx.coerceAtLeast(100f)
                                val maxShift = 0.45f * zoom
                                offsetXFraction = (offsetXFraction + pan.x / box).coerceIn(-maxShift, maxShift)
                                offsetYFraction = (offsetYFraction + pan.y / box).coerceIn(-maxShift, maxShift)
                            }
                        },
                ) {
                    val bmp = sourceBitmap
                    if (bmp != null) {
                        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                            val matrix = buildCropMatrix(
                                srcW = bmp.width.toFloat(),
                                srcH = bmp.height.toFloat(),
                                dstSize = size.minDimension,
                                zoom = zoom,
                                offsetXFraction = offsetXFraction,
                                offsetYFraction = offsetYFraction,
                                rotationDegrees = rotationDegrees,
                            )
                            drawIntoCanvas { canvas ->
                                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                canvas.nativeCanvas.drawBitmap(bmp, matrix, paint)
                            }
                        }

                        // Mask Cutout Overlay
                        ComposeCanvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                        ) {
                            drawRect(color = Color.Black.copy(alpha = 0.56f))
                            val pad = size.minDimension * 0.06f
                            val innerSize = size.minDimension - pad * 2f
                            if (isCircularCrop) {
                                drawCircle(
                                    color = Color.Transparent,
                                    radius = innerSize / 2f,
                                    center = center,
                                    blendMode = BlendMode.Clear,
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.85f),
                                    radius = innerSize / 2f,
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                            } else {
                                drawRoundRect(
                                    color = Color.Transparent,
                                    topLeft = Offset(pad, pad),
                                    size = Size(innerSize, innerSize),
                                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                                    blendMode = BlendMode.Clear,
                                )
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.85f),
                                    topLeft = Offset(pad, pad),
                                    size = Size(innerSize, innerSize),
                                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                            }
                        }
                    }

                    if (isLoadingBitmap) {
                        CircularProgressIndicator(color = primary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Zoom / Rotate / Reset Toolbar
                Surface(
                    color = surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Zoom",
                            style = MaterialTheme.typography.labelMedium.copy(color = YamiTextSecondary),
                        )
                        Slider(
                            value = zoom,
                            onValueChange = { zoom = it },
                            valueRange = 1f..4f,
                            colors = SliderDefaults.colors(
                                thumbColor = primary,
                                activeTrackColor = primary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                                .testTag("photo_crop_zoom_slider"),
                        )
                        IconButton(
                            onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                            modifier = Modifier.testTag("photo_crop_rotate_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                                contentDescription = "Pivoter de 90°",
                                tint = YamiTextPrimary,
                            )
                        }
                        IconButton(
                            onClick = resetTransform,
                            modifier = Modifier.testTag("photo_crop_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Réinitialiser le recadrage",
                                tint = YamiTextSecondary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Mini-galerie",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = YamiTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "pick_from_device") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    systemPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("mini_gallery_device_picker"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(primary.copy(alpha = 0.16f))
                                    .border(1.5.dp, primary, RoundedCornerShape(14.dp)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = "Galerie téléphone",
                                    tint = primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Téléphone",
                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    items(miniGalleryItems, key = { it.id }) { item ->
                        val isSelected = selectedItemId == item.id
                        val thumb = remember(item.id) { loadPresetBitmapSync(context, item, maxDim = 140) }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        isLoadingBitmap = true
                                        val loaded = loadPresetBitmap(context, item)
                                        if (loaded != null) {
                                            sourceBitmap = loaded
                                            selectedItemId = item.id
                                            resetTransform()
                                        }
                                        isLoadingBitmap = false
                                    }
                                }
                                .testTag("mini_gallery_item_${item.id}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(surfaceElevated)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) primary else divider,
                                        shape = RoundedCornerShape(14.dp),
                                    ),
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = item.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isSelected) primary else YamiTextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                ),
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

private fun buildCropMatrix(
    srcW: Float,
    srcH: Float,
    dstSize: Float,
    zoom: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    rotationDegrees: Int,
): Matrix {
    val isRightAngle = (rotationDegrees % 180) != 0
    val rotW = if (isRightAngle) srcH else srcW
    val rotH = if (isRightAngle) srcW else srcH
    val baseScale = max(dstSize / max(1f, rotW), dstSize / max(1f, rotH))
    val finalScale = baseScale * zoom.coerceIn(1f, 4f)
    return Matrix().apply {
        postTranslate(-srcW / 2f, -srcH / 2f)
        if (rotationDegrees != 0) {
            postRotate(rotationDegrees.toFloat())
        }
        postScale(finalScale, finalScale)
        postTranslate(
            dstSize / 2f + offsetXFraction * dstSize,
            dstSize / 2f + offsetYFraction * dstSize,
        )
    }
}

private suspend fun exportCroppedAvatarUri(
    context: Context,
    source: Bitmap,
    zoom: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    rotationDegrees: Int,
): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val outputSize = 400
        val outBmp = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(android.graphics.Color.BLACK)
        val matrix = buildCropMatrix(
            srcW = source.width.toFloat(),
            srcH = source.height.toFloat(),
            dstSize = outputSize.toFloat(),
            zoom = zoom,
            offsetXFraction = offsetXFraction,
            offsetYFraction = offsetYFraction,
            rotationDegrees = rotationDegrees,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)

        val outFile = File(context.cacheDir, "cropped_avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { stream ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        }
        outBmp.recycle()
        Uri.fromFile(outFile)
    }.getOrNull()
}

private suspend fun loadPresetBitmap(context: Context, item: GalleryPresetItem): Bitmap? =
    withContext(Dispatchers.IO) {
        loadPresetBitmapSync(context, item, maxDim = 640)
    }

private fun loadPresetBitmapSync(context: Context, item: GalleryPresetItem, maxDim: Int): Bitmap? {
    return runCatching {
        when (item) {
            is GalleryPresetItem.LocalFile -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(item.file.absolutePath, opts)
                var sample = 1
                val longest = max(opts.outWidth, opts.outHeight)
                while (longest / (sample * 2) >= maxDim) sample *= 2
                BitmapFactory.decodeFile(item.file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            is GalleryPresetItem.BundledRes -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(context.resources, item.resId, opts)
                var sample = 1
                val longest = max(opts.outWidth, opts.outHeight)
                while (longest / (sample * 2) >= maxDim) sample *= 2
                BitmapFactory.decodeResource(context.resources, item.resId, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            is GalleryPresetItem.ProceduralArt -> {
                val size = min(maxDim, 420)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, size.toFloat(), size.toFloat(),
                        item.c1, item.c2, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

                val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.accent
                    alpha = 85
                }
                canvas.drawCircle(size * 0.28f, size * 0.30f, size * 0.36f, orbPaint)
                orbPaint.alpha = 55
                canvas.drawCircle(size * 0.78f, size * 0.74f, size * 0.30f, orbPaint)

                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = size * 0.03f
                    color = android.graphics.Color.WHITE
                    alpha = 110
                }
                canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.28f, ringPaint)
                bmp
            }
        }
    }.getOrNull()
}
