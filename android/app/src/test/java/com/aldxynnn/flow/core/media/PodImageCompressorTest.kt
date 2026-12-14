package com.aldxynnn.flow.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PodImageCompressorTest {

    @Test
    fun `calculateInSampleSize chooses power-of-two downsampling factor`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val compressor = PodImageCompressor(context)

        assertEquals(1, compressor.calculateInSampleSize(1000, 800, 1280))
        assertEquals(2, compressor.calculateInSampleSize(4000, 3000, 1280))
        assertEquals(4, compressor.calculateInSampleSize(8000, 6000, 1280))
    }

    @Test
    fun `CompressedPhoto equals and hashCode compare byte array contents structurally`() {
        val a = CompressedPhoto(byteArrayOf(1, 2, 3), "image/jpeg", "pod.jpg", 3, "2026-12-01T00:00:00Z")
        val b = CompressedPhoto(byteArrayOf(1, 2, 3), "image/jpeg", "pod.jpg", 3, "2026-12-01T00:00:00Z")
        val c = CompressedPhoto(byteArrayOf(1, 2, 4), "image/jpeg", "pod.jpg", 3, "2026-12-01T00:00:00Z")

        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
    }

    @Test
    @Config(sdk = [27])
    fun `compresses a valid JPEG file URI to bytes within TARGET_MAX_BYTES`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val compressor = PodImageCompressor(context)

        val inputFile = File(context.cacheDir, "sample-input.jpg")
        val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(11, 122, 85))
        }
        try {
            inputFile.outputStream().use { out ->
                assertTrue(bmp.compress(Bitmap.CompressFormat.JPEG, 90, out))
            }
            bmp.recycle()

            val compressed = compressor.compress(Uri.fromFile(inputFile), tripId = 7L)
            assertEquals("image/jpeg", compressed.mimeType)
            assertTrue(compressed.fileName.startsWith("pod-trip-7-"))
            assertTrue(compressed.sizeBytes in 1..PodImageCompressor.TARGET_MAX_BYTES)
            assertEquals(compressed.bytes.size, compressed.sizeBytes)
        } finally {
            inputFile.delete()
        }
    }
}
