package com.aldxynnn.flowbackend.trip

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.mock.web.MockMultipartFile
import java.nio.file.Path

class PodStorageServiceTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `stores valid png and strips mime parameters`() {
        val storage = LocalFilePodStorageService(tempDir.toString())
        val pngBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
        )
        val file = MockMultipartFile("photo", "pod.png", "image/png; charset=binary", pngBytes)

        val stored = storage.store(42L, file)
        assertEquals("image/png", stored.contentType)
        assertEquals(pngBytes.size.toLong(), stored.sizeBytes)
        assertEquals(pngBytes.toList(), storage.load(stored.relativePath).toList())
    }

    @Test
    fun `rejects unsupported mime type and spoofed signature`() {
        val storage = LocalFilePodStorageService(tempDir.toString())

        val svg = MockMultipartFile("photo", "x.svg", "image/svg+xml", "<svg/>".toByteArray())
        assertThrows(IllegalArgumentException::class.java) {
            storage.store(1L, svg)
        }

        val fakeJpeg = MockMultipartFile("photo", "fake.jpg", "image/jpeg", "not-a-jpeg".toByteArray())
        assertThrows(IllegalArgumentException::class.java) {
            storage.store(1L, fakeJpeg)
        }
    }

    @Test
    fun `rejects path traversal on load`() {
        val storage = LocalFilePodStorageService(tempDir.toString())
        assertThrows(IllegalArgumentException::class.java) {
            storage.load("../outside.png")
        }
    }
}
