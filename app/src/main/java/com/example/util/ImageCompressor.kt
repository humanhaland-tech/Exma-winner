package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageCompressor {

    private const val MAX_WIDTH_PX = 1200
    private const val JPEG_QUALITY = 78

    fun createCameraScanUri(context: Context): Uri {
        val scansDir = File(context.cacheDir, "scans").apply { mkdirs() }
        val photoFile = File(scansDir, "scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
    }

    /**
     * Client-side image compression mirroring max 1200px width and JPEG 0.78 quality
     * so mobile multimodal uploads to Gemini never stall.
     */
    suspend fun compressUriToBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        // 1. Read bounds first to avoid OOM on high-MP phone camera shots
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: throw IllegalStateException("Unable to read selected image.")

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IllegalStateException("Selected image could not be decoded.")
        }

        var sampleSize = 1
        while (srcWidth / (sampleSize * 2) >= MAX_WIDTH_PX) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IllegalStateException("Failed to decode image bitmap.")

        // 2. Apply EXIF orientation if available
        val rotated = applyExifRotation(context, uri, decoded)

        // 3. Scale down cleanly to exact <= 1200px width
        val scaled = if (rotated.width > MAX_WIDTH_PX) {
            val ratio = MAX_WIDTH_PX.toFloat() / rotated.width.toFloat()
            val targetHeight = (rotated.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, MAX_WIDTH_PX, targetHeight, true).also {
                if (it !== rotated) rotated.recycle()
            }
        } else {
            rotated
        }

        // 4. Recompress at JPEG 78% to shrink payload cleanly
        val jpegBytes = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        val finalBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        if (finalBitmap != null) {
            scaled.recycle()
            finalBitmap
        } else {
            scaled
        }
    }

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val rotationDegrees = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }

        if (rotationDegrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }
}
