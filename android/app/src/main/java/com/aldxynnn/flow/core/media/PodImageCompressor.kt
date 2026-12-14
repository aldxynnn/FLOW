package com.aldxynnn.flow.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class CompressedPhoto(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileName: String,
    val sizeBytes: Int,
    val capturedAtIso: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedPhoto) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            fileName == other.fileName &&
            sizeBytes == other.sizeBytes &&
            capturedAtIso == other.capturedAtIso
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + sizeBytes
        result = 31 * result + capturedAtIso.hashCode()
        return result
    }
}

@Singleton
class PodImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private fun ensurePodPhotosDir(): File {
        val dir = File(context.cacheDir, "pod_photos")
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Unable to create POD photo cache directory: ${dir.absolutePath}")
        }
        return dir
    }

    fun createTempCameraUri(tripId: Long): Uri {
        val dir = ensurePodPhotosDir()
        cleanupStaleTempFiles(dir)
        val file = File(dir, "pod-trip-$tripId-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun compress(uri: Uri, tripId: Long): CompressedPhoto = withContext(Dispatchers.IO) {
        val tempDir = ensurePodPhotosDir()
        val tempFile = File.createTempFile("pod-src-$tripId-", ".tmp", tempDir)
        var decoded: Bitmap? = null
        var scaled: Bitmap? = null

        try {
            copyUriToTempFile(uri, tempFile)

            if (tempFile.length() <= 0L) {
                throw IllegalStateException("POD photo file is empty (0 bytes). Please retake the photo.")
            }

            decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodeWithImageDecoder(tempFile)
            } else {
                decodeWithBitmapFactory(tempFile)
            }

            scaled = scaleToMaxDimension(decoded, MAX_DIMENSION_PX)
            if (scaled !== decoded) {
                decoded.recycle()
                decoded = null
            }

            val outputBytes = compressWithinLimit(scaled)
            deleteCapturedSourceIfOwned(uri, tempDir)
            CompressedPhoto(
                bytes = outputBytes,
                mimeType = "image/jpeg",
                fileName = "pod-trip-$tripId-${System.currentTimeMillis()}.jpg",
                sizeBytes = outputBytes.size,
                capturedAtIso = Instant.now().toString()
            )
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            Log.e(TAG, "Failed to process POD photo (tripId=$tripId, uri=$uri)", err)
            if (err is IllegalStateException || err is IllegalArgumentException) {
                throw err
            }
            val reason = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
            throw IllegalStateException("Failed to process POD photo: $reason", err)
        } finally {
            scaled?.takeIf { !it.isRecycled }?.recycle()
            decoded?.takeIf { !it.isRecycled }?.recycle()
            if (!tempFile.delete() && tempFile.exists()) {
                Log.w(TAG, "Failed to delete temporary POD file: ${tempFile.absolutePath}")
            }
        }
    }

    private fun cleanupStaleTempFiles(dir: File, maxAgeMs: Long = STALE_TEMP_FILE_AGE_MS) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    private fun deleteCapturedSourceIfOwned(uri: Uri, podDir: File) {
        if (uri.authority != "${context.packageName}.fileprovider") return
        val name = uri.lastPathSegment ?: return
        if (!name.startsWith("pod-trip-")) return
        val candidate = File(podDir, name)
        if (candidate.exists()) {
            candidate.delete()
        }
    }

    private fun copyUriToTempFile(uri: Uri, tempFile: File) {
        val inputStream = try {
            context.contentResolver.openInputStream(uri)
        } catch (err: Exception) {
            Log.e(TAG, "Failed to open POD photo stream (scheme=${uri.scheme}, uri=$uri)", err)
            val reason = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
            throw IllegalStateException(
                "Unable to read POD photo from device (${uri.scheme ?: "unknown"}: $reason).",
                err
            )
        }

        if (inputStream == null) {
            val message = "Unable to read POD photo from device (null stream for scheme=${uri.scheme ?: "unknown"})."
            Log.e(TAG, "$message uri=$uri")
            throw IllegalStateException(message)
        }

        try {
            inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } catch (err: Exception) {
            Log.e(TAG, "Failed to copy POD photo to temp cache (uri=$uri)", err)
            val reason = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
            throw IllegalStateException("Failed to copy POD photo from device: $reason", err)
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(tempFile: File): Bitmap {
        val source = ImageDecoder.createSource(tempFile)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcWidth = info.size.width
            val srcHeight = info.size.height
            val maxSide = maxOf(srcWidth, srcHeight)
            if (maxSide > MAX_DIMENSION_PX) {
                val ratio = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                val targetWidth = (srcWidth * ratio).toInt().coerceAtLeast(1)
                val targetHeight = (srcHeight * ratio).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetWidth, targetHeight)
            }
        }
    }

    private fun decodeWithBitmapFactory(tempFile: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("POD photo file is invalid or corrupted.")
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        }
        val sampled = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOptions)
            ?: throw IllegalStateException("Failed to decode POD image via BitmapFactory.")

        val oriented = applyExifOrientation(tempFile, sampled)
        if (oriented !== sampled) {
            sampled.recycle()
        }
        return oriented
    }

    private fun applyExifOrientation(tempFile: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(tempFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to read EXIF orientation from ${tempFile.absolutePath}", err)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetWidth = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return bitmap.scale(targetWidth, targetHeight)
    }

    private fun compressWithinLimit(bitmap: Bitmap): ByteArray {
        val qualities = intArrayOf(82, 70, 58, 45, 35)
        var currentBitmap = bitmap
        var ownsCurrent = false
        try {
            var lastBytes = ByteArray(0)
            for (attempt in 0 until 3) {
                for (quality in qualities) {
                    val stream = ByteArrayOutputStream()
                    val ok = currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                    if (!ok) {
                        throw IllegalStateException("Failed to compress POD bitmap to JPEG.")
                    }
                    lastBytes = stream.toByteArray()
                    if (lastBytes.size <= TARGET_MAX_BYTES) {
                        return lastBytes
                    }
                }
                val nextMaxDim = (maxOf(currentBitmap.width, currentBitmap.height) * 0.75f)
                    .toInt()
                    .coerceAtLeast(320)
                val downscaled = scaleToMaxDimension(currentBitmap, nextMaxDim)
                if (downscaled === currentBitmap) break
                if (ownsCurrent) currentBitmap.recycle()
                currentBitmap = downscaled
                ownsCurrent = true
            }
            return lastBytes
        } finally {
            if (ownsCurrent && !currentBitmap.isRecycled) {
                currentBitmap.recycle()
            }
        }
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val maxSide = maxOf(width, height)
        while ((maxSide / sample) > maxDim * 2) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    companion object {
        private const val TAG = "PodImageCompressor"
        const val MAX_DIMENSION_PX = 1280
        const val TARGET_MAX_BYTES = 1_000_000
        private const val STALE_TEMP_FILE_AGE_MS = 30 * 60 * 1000L
    }
}
