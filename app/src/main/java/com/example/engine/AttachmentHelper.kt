package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.media.ExifInterface
import com.example.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

object AttachmentHelper {
    private const val MAX_IMAGE_DIM = 1280
    private const val MAX_FILE_BYTES = 14 * 1024 * 1024L // Safe under Gemini's 20MB inline limit

    suspend fun loadImageAttachment(
        context: Context,
        uri: Uri
    ): MessageAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(context, uri) ?: "ছবি.jpg"
        val rawMime = resolver.getType(uri) ?: "image/jpeg"

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIM)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IOException("ছবিটি পড়া যায়নি।")

        val rotationDegrees = resolver.openInputStream(uri)?.use { stream ->
            runCatching {
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
        } ?: 0f

        val finalBitmap = scaleAndRotate(decoded, rotationDegrees, MAX_IMAGE_DIM)
        val jpegBytes = compressJpeg(finalBitmap, quality = 85)

        MessageAttachment(
            displayName = displayName,
            mimeType = if (rawMime.startsWith("image/")) rawMime else "image/jpeg",
            sizeBytes = jpegBytes.size.toLong(),
            isImage = true,
            previewBitmap = finalBitmap,
            bytes = jpegBytes
        )
    }

    suspend fun loadFileAttachment(
        context: Context,
        uri: Uri
    ): MessageAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(context, uri) ?: "ফাইল"
        val mimeType = resolver.getType(uri) ?: inferMimeType(displayName)

        if (mimeType.startsWith("image/", ignoreCase = true)) {
            return@withContext loadImageAttachment(context, uri)
        }

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_FILE_BYTES) {
                    throw IOException("ফাইলটি অনেক বড় (সর্বোচ্চ ১৪ MB)। ছোট ফাইল নির্বাচন করুন।")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: throw IOException("ফাইলটি পড়া যায়নি।")

        if (bytes.isEmpty()) {
            throw IOException("ফাইলটি খালি।")
        }

        MessageAttachment(
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            isImage = false,
            previewBitmap = null,
            bytes = bytes
        )
    }

    fun fromCameraBitmap(bitmap: Bitmap, rotationDegrees: Float = 0f): MessageAttachment {
        val processed = scaleAndRotate(bitmap, rotationDegrees, MAX_IMAGE_DIM)
        val jpegBytes = compressJpeg(processed, quality = 86)
        return MessageAttachment(
            displayName = "ক্যামেরা ছবি.jpg",
            mimeType = "image/jpeg",
            sizeBytes = jpegBytes.size.toLong(),
            isImage = true,
            previewBitmap = processed,
            bytes = jpegBytes
        )
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        return if (kb < 1024.0) {
            String.format(java.util.Locale.US, "%.0f KB", kb)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    private fun scaleAndRotate(src: Bitmap, rotationDegrees: Float, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        val scale = if (largest > maxDim) maxDim.toFloat() / largest.toFloat() else 1f
        if (scale == 1f && rotationDegrees == 0f) return src
        val matrix = Matrix().apply {
            if (scale != 1f) postScale(scale, scale)
            if (rotationDegrees != 0f) postRotate(rotationDegrees)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (width > maxDim || height > maxDim) {
            val halfW = width / 2
            val halfH = height / 2
            while (halfW / inSampleSize >= maxDim && halfH / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun inferMimeType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".txt") -> "text/plain"
            lower.endsWith(".csv") -> "text/csv"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".md") -> "text/markdown"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            else -> "application/octet-stream"
        }
    }
}
