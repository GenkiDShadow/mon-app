package com.example.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max

data class MediaUriInfo(
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
)

sealed interface MediaValidationResult {
    data class ValidImage(
        val fileName: String,
        val sizeBytes: Long,
        val imageBase64: String,
    ) : MediaValidationResult

    data class ValidVideo(
        val fileName: String,
        val sizeBytes: Long,
        val thumbnailBase64: String,
        val localUriString: String,
    ) : MediaValidationResult

    data class Invalid(val reason: String) : MediaValidationResult
}

object MediaUtils {
    const val MAX_IMAGE_BYTES: Long = 5L * 1024L * 1024L       // 5 Mo
    const val MAX_VIDEO_BYTES: Long = 50L * 1024L * 1024L     // 50 Mo
    const val MAX_CLOUD_VIDEO_BYTES: Long = 8L * 1024L * 1024L // 8 Mo (Firestore chunks)
    private const val VIDEO_CHUNK_RAW_BYTES = 260_000          // ~347k Base64 chars (< 1 MiB Firestore doc limit)
    private const val MAX_AVATAR_BASE64 = 200_000
    private const val MAX_VIDEO_THUMB_BASE64 = 200_000

    fun inspectUri(context: Context, uri: Uri): MediaUriInfo {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri).orEmpty()
        var fileName = "fichier"
        var sizeBytes = -1L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    fileName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: fileName
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        if (sizeBytes < 0L) {
            sizeBytes = try {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    afd.length
                } ?: 0L
            } catch (_: Exception) {
                0L
            }
        }

        val cleanName = fileName.take(140)
        return MediaUriInfo(
            fileName = cleanName,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeType = mimeType,
        )
    }

    suspend fun preparePickedMedia(
        context: Context,
        uri: Uri,
        forceVideo: Boolean = false,
    ): MediaValidationResult =
        withContext(Dispatchers.IO) {
            val info = inspectUri(context, uri)
            val isVideo = forceVideo ||
                info.mimeType.startsWith("video/") ||
                info.fileName.lowercase().endsWith(".mp4") ||
                info.fileName.lowercase().endsWith(".mov") ||
                info.fileName.lowercase().endsWith(".mkv") ||
                info.fileName.lowercase().endsWith(".webm") ||
                info.fileName.lowercase().endsWith(".3gp")

            if (isVideo) {
                if (info.sizeBytes > MAX_VIDEO_BYTES) {
                    return@withContext MediaValidationResult.Invalid(
                        "La vidéo « ${info.fileName} » (${formatFileSize(info.sizeBytes)}) dépasse la limite de 50 Mo."
                    )
                }
                val cachedCopy = copyVideoToPersistentLocalFile(context, uri)
                val actualSize = cachedCopy?.length()?.takeIf { it > 0L } ?: info.sizeBytes
                if (actualSize > MAX_VIDEO_BYTES) {
                    cachedCopy?.delete()
                    return@withContext MediaValidationResult.Invalid(
                        "La vidéo « ${info.fileName} » (${formatFileSize(actualSize)}) dépasse la limite de 50 Mo."
                    )
                }
                val playableUri = cachedCopy?.let { Uri.fromFile(it) } ?: uri
                val thumb = extractVideoThumbnailBase64(context, playableUri)
                    ?: extractVideoThumbnailBase64(context, uri)
                    ?: encodeFallbackVideoBadgeBase64()
                MediaValidationResult.ValidVideo(
                    fileName = info.fileName,
                    sizeBytes = actualSize,
                    thumbnailBase64 = thumb,
                    localUriString = playableUri.toString().take(500),
                )
            } else {
                if (info.sizeBytes > MAX_IMAGE_BYTES) {
                    return@withContext MediaValidationResult.Invalid(
                        "L'image « ${info.fileName} » (${formatFileSize(info.sizeBytes)}) dépasse la limite de 5 Mo."
                    )
                }
                val encoded = ImageUtils.encodeUriToCompressedBase64(context, uri)
                    ?: return@withContext MediaValidationResult.Invalid(
                        "Impossible de compresser l'image « ${info.fileName} »."
                    )
                MediaValidationResult.ValidImage(
                    fileName = info.fileName,
                    sizeBytes = info.sizeBytes,
                    imageBase64 = encoded,
                )
            }
        }

    private fun copyVideoToPersistentLocalFile(context: Context, uri: Uri): File? {
        return try {
            val dir = File(context.filesDir, "yami_videos").apply { mkdirs() }
            val dest = File(dir, "vid_${UUID.randomUUID()}.mp4")
            var total = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_VIDEO_BYTES + 1024L) {
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return null
            if (total > 0L) dest else {
                dest.delete()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readVideoBase64Chunks(localMediaUri: String?): List<String> =
        withContext(Dispatchers.IO) {
            if (localMediaUri.isNullOrBlank()) return@withContext emptyList()
            val file = resolveLocalFile(localMediaUri) ?: return@withContext emptyList()
            if (!file.exists() || !file.isFile) return@withContext emptyList()
            val length = file.length()
            if (length <= 0L || length > MAX_CLOUD_VIDEO_BYTES) return@withContext emptyList()

            val chunks = mutableListOf<String>()
            try {
                FileInputStream(file).use { input ->
                    val buffer = ByteArray(VIDEO_CHUNK_RAW_BYTES)
                    while (true) {
                        var filled = 0
                        while (filled < buffer.size) {
                            val n = input.read(buffer, filled, buffer.size - filled)
                            if (n <= 0) break
                            filled += n
                        }
                        if (filled <= 0) break
                        chunks += Base64.encodeToString(buffer, 0, filled, Base64.NO_WRAP)
                        if (chunks.size > 38) return@withContext emptyList()
                    }
                }
            } catch (_: Exception) {
                return@withContext emptyList()
            }
            chunks
        }

    suspend fun writeVideoChunksToCacheFile(
        context: Context,
        postId: String,
        orderedBase64Chunks: List<String>,
    ): File? = withContext(Dispatchers.IO) {
        if (orderedBase64Chunks.isEmpty()) return@withContext null
        val dir = File(context.cacheDir, "sekai_videos").apply { mkdirs() }
        val target = File(dir, "sekai_${postId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.mp4")
        val temp = File(dir, "${target.name}.tmp")
        return@withContext try {
            var totalBytes = 0L
            FileOutputStream(temp).use { out ->
                orderedBase64Chunks.forEach { b64 ->
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (bytes.isNotEmpty()) {
                        out.write(bytes)
                        totalBytes += bytes.size
                    }
                }
                out.flush()
            }
            if (totalBytes <= 0L) {
                temp.delete()
                return@withContext null
            }
            if (target.exists()) target.delete()
            if (temp.renameTo(target)) target else temp
        } catch (_: Exception) {
            temp.delete()
            null
        }
    }

    fun getExistingCachedSekaiVideo(context: Context, postId: String): File? {
        val dir = File(context.cacheDir, "sekai_videos")
        val target = File(dir, "sekai_${postId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.mp4")
        return target.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    suspend fun clearSekaiVideoCache(context: Context): Int = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "sekai_videos")
        if (!dir.exists()) return@withContext 0
        var removed = 0
        dir.listFiles()?.forEach { file ->
            if (file.delete()) removed++
        }
        removed
    }

    suspend fun saveImageBase64ToGallery(
        context: Context,
        base64: String,
        preferredName: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageUtils.decodeBase64ToBitmap(base64)
                ?: return@withContext Result.failure(IllegalArgumentException("Image invalide."))
            val safeName = (preferredName?.substringBeforeLast('.')?.replace(Regex("[^A-Za-z0-9_-]"), "_")
                ?.takeIf { it.isNotBlank() } ?: "yami_${System.currentTimeMillis()}") + ".jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Yami")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Impossible d'accéder à la galerie."))
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                        out.flush()
                    } ?: return@withContext Result.failure(IllegalStateException("Écriture impossible."))
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    return@withContext Result.failure(e)
                }
                Result.success("Photo enregistrée dans Pictures/Yami")
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                val dest = File(dir, safeName)
                FileOutputStream(dest).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    out.flush()
                }
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("image/jpeg"), null)
                Result.success("Photo enregistrée (${dest.name})")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveVideoUriToGallery(
        context: Context,
        uriString: String?,
        preferredName: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (uriString.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("Vidéo non téléchargée."))
            }
            val sourceUri = Uri.parse(uriString)
            val safeName = (preferredName?.substringBeforeLast('.')?.replace(Regex("[^A-Za-z0-9_-]"), "_")
                ?.takeIf { it.isNotBlank() } ?: "yami_vid_${System.currentTimeMillis()}") + ".mp4"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Yami")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Impossible d'accéder à la galerie vidéo."))
                try {
                    val input = if (sourceUri.scheme == "file" || sourceUri.scheme == null) {
                        val f = File(sourceUri.path ?: "")
                        if (!f.exists()) null else FileInputStream(f)
                    } else {
                        resolver.openInputStream(sourceUri)
                    } ?: return@withContext Result.failure(IllegalStateException("Fichier vidéo introuvable."))

                    input.use { src ->
                        resolver.openOutputStream(destUri)?.use { dst ->
                            src.copyTo(dst)
                            dst.flush()
                        } ?: return@withContext Result.failure(IllegalStateException("Écriture impossible."))
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(destUri, null, null) }
                    return@withContext Result.failure(e)
                }
                Result.success("Vidéo enregistrée dans Movies/Yami")
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                val dest = File(dir, safeName)
                val input = if (sourceUri.scheme == "file" || sourceUri.scheme == null) {
                    val f = File(sourceUri.path ?: "")
                    if (!f.exists()) null else FileInputStream(f)
                } else {
                    context.contentResolver.openInputStream(sourceUri)
                } ?: return@withContext Result.failure(IllegalStateException("Fichier vidéo introuvable."))
                input.use { src ->
                    FileOutputStream(dest).use { dst ->
                        src.copyTo(dst)
                        dst.flush()
                    }
                }
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("video/mp4"), null)
                Result.success("Vidéo enregistrée (${dest.name})")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isLocalVideoReadable(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return when (uri.scheme?.lowercase()) {
            "file", null -> {
                val path = uri.path ?: return false
                val file = File(path)
                file.exists() && file.isFile && file.length() > 0L
            }
            "content" -> try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            } catch (_: Exception) {
                false
            }
            else -> true
        }
    }

    private fun resolveLocalFile(uriString: String): File? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return if (uri.scheme == null || uri.scheme == "file") {
            uri.path?.let(::File)
        } else {
            null
        }
    }

    suspend fun encodeAvatarBase64(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            val info = inspectUri(context, uri)
            if (info.sizeBytes > MAX_IMAGE_BYTES) return@withContext null
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sample = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / (sample * 2) >= 360) sample *= 2

            val sampled = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@withContext null

            val scaled = scaleMaxEdge(sampled, 360)
            if (scaled !== sampled) sampled.recycle()

            try {
                var quality = 82
                var encoded: String
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    quality -= 12
                } while (encoded.length > MAX_AVATAR_BASE64 && quality >= 30)
                if (encoded.length <= MAX_AVATAR_BASE64) encoded else null
            } finally {
                scaled.recycle()
            }
        }

    private fun extractVideoThumbnailBase64(context: Context, uri: Uri): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val rawFrame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val scaled = scaleMaxEdge(rawFrame, 600)
            if (scaled !== rawFrame) rawFrame.recycle()
            try {
                var quality = 76
                var encoded: String
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    quality -= 12
                } while (encoded.length > MAX_VIDEO_THUMB_BASE64 && quality >= 30)
                if (encoded.length <= MAX_VIDEO_THUMB_BASE64) encoded else null
            } finally {
                scaled.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun encodeFallbackVideoBadgeBase64(): String {
        val bmp = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(24, 38, 53))
        }
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            bmp.recycle()
        }
    }

    private fun scaleMaxEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 o"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.FRANCE, "%.1f Mo", mb)
            kb >= 1.0 -> String.format(Locale.FRANCE, "%.0f Ko", kb)
            else -> "$bytes o"
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.FRANCE, "%d:%02d", minutes, seconds)
    }
}
