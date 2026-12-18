package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class StickerShape(val label: String) {
    CIRCLE("Cercle"),
    ROUNDED("Arrondi"),
    STAR("Étoile"),
    HEART("Cœur");

    companion object {
        fun fromRaw(raw: String?): StickerShape =
            entries.firstOrNull { it.name == raw } ?: CIRCLE
    }
}

object StickerLabUtils {
    private const val STICKER_SIZE = 256
    private const val MAX_STICKER_BASE64 = 175_000

    suspend fun loadPreviewBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sample = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / (sample * 2) >= 512) sample *= 2

            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }

    suspend fun renderStickerToBase64(
        source: Bitmap,
        shape: StickerShape,
        zoom: Float,
        offsetXFraction: Float,
        offsetYFraction: Float,
        borderColorArgb: Int?,
    ): String? = withContext(Dispatchers.Default) {
        val output = Bitmap.createBitmap(STICKER_SIZE, STICKER_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val size = STICKER_SIZE.toFloat()

        val clipPath = buildShapePath(shape, size, inset = 8f)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val layerCount = canvas.saveLayer(0f, 0f, size, size, null)
        canvas.drawPath(clipPath, maskPaint)

        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val baseScale = max(size / source.width.toFloat(), size / source.height.toFloat())
        val finalScale = baseScale * zoom.coerceIn(1f, 3f)
        val matrix = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postScale(finalScale, finalScale)
            postTranslate(
                size / 2f + offsetXFraction.coerceIn(-0.4f, 0.4f) * size,
                size / 2f + offsetYFraction.coerceIn(-0.4f, 0.4f) * size,
            )
        }
        canvas.drawBitmap(source, matrix, maskPaint)
        maskPaint.xfermode = null
        canvas.restoreToCount(layerCount)

        if (borderColorArgb != null) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                color = borderColorArgb
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(clipPath, strokePaint)
        }

        try {
            val pngOut = ByteArrayOutputStream()
            output.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
            var encoded = Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= MAX_STICKER_BASE64) {
                return@withContext encoded
            }

            // Downscale slightly if complex photo PNG exceeds 175KB cap
            val smaller = Bitmap.createScaledBitmap(output, 192, 192, true)
            try {
                val out2 = ByteArrayOutputStream()
                smaller.compress(Bitmap.CompressFormat.PNG, 100, out2)
                encoded = Base64.encodeToString(out2.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= MAX_STICKER_BASE64) encoded else null
            } finally {
                smaller.recycle()
            }
        } finally {
            output.recycle()
        }
    }

    private fun buildShapePath(shape: StickerShape, size: Float, inset: Float): Path {
        val path = Path()
        val rect = RectF(inset, inset, size - inset, size - inset)
        val cx = size / 2f
        val cy = size / 2f
        val radius = min(rect.width(), rect.height()) / 2f

        when (shape) {
            StickerShape.CIRCLE -> {
                path.addCircle(cx, cy, radius, Path.Direction.CW)
            }
            StickerShape.ROUNDED -> {
                path.addRoundRect(rect, radius * 0.42f, radius * 0.42f, Path.Direction.CW)
            }
            StickerShape.STAR -> {
                val outerR = radius
                val innerR = radius * 0.48f
                val points = 5
                for (i in 0 until points * 2) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = -PI / 2.0 + i * PI / points
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            StickerShape.HEART -> {
                val w = rect.width()
                val h = rect.height()
                val left = rect.left
                val top = rect.top
                path.moveTo(cx, top + h * 0.88f)
                path.cubicTo(
                    left - w * 0.04f, top + h * 0.56f,
                    left + w * 0.02f, top + h * 0.08f,
                    cx, top + h * 0.28f,
                )
                path.cubicTo(
                    left + w * 0.98f, top + h * 0.08f,
                    left + w * 1.04f, top + h * 0.56f,
                    cx, top + h * 0.88f,
                )
                path.close()
            }
        }
        return path
    }
}
