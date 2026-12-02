package com.aldxynnn.flow.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class CompressedPhoto(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileName: String,
    val sizeBytes: Int,
    val capturedAtIso: String
)

@Singleton
class PodImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun createTempCameraUri(tripId: Long): Uri {
        val dir = File(context.cacheDir, "pod_photos").apply { mkdirs() }
        val file = File(dir, "pod-trip-$tripId-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun compress(uri: Uri, tripId: Long): CompressedPhoto = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: error("Tidak dapat membaca foto POD dari perangkat.")

        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "File foto tidak valid atau rusak."
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        }
        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: error("Gagal memproses gambar POD.")

        val rotated = applyExifOrientation(uri, sampled)
        if (rotated !== sampled) {
            sampled.recycle()
        }

        val scaled = scaleToMaxDimension(rotated, MAX_DIMENSION_PX)
        if (scaled !== rotated) {
            rotated.recycle()
        }

        val outputBytes = compressWithinLimit(scaled)
        scaled.recycle()

        CompressedPhoto(
            bytes = outputBytes,
            mimeType = "image/jpeg",
            fileName = "pod-trip-$tripId-${System.currentTimeMillis()}.jpg",
            sizeBytes = outputBytes.size,
            capturedAtIso = Instant.now().toString()
        )
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetWidth = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun compressWithinLimit(bitmap: Bitmap): ByteArray {
        val qualities = intArrayOf(82, 70, 58, 45)
        var lastBytes = ByteArray(0)
        for (quality in qualities) {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            lastBytes = stream.toByteArray()
            if (lastBytes.size <= TARGET_MAX_BYTES) {
                return lastBytes
            }
        }
        return lastBytes
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > maxDim * 2 || (height / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    companion object {
        private const val MAX_DIMENSION_PX = 1280
        private const val TARGET_MAX_BYTES = 1_000_000
    }
}
