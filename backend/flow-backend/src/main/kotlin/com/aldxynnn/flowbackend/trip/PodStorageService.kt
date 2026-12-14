package com.aldxynnn.flowbackend.trip

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

data class StoredPodPhoto(
    val relativePath: String,
    val contentType: String,
    val sizeBytes: Long
)

interface PodStorageService {
    fun store(tripId: Long, file: MultipartFile): StoredPodPhoto
    fun storeBytes(filename: String, contentType: String, bytes: ByteArray): StoredPodPhoto
    fun exists(relativePath: String): Boolean
    fun load(relativePath: String): ByteArray
    fun deleteIfExists(relativePath: String)
}

@Service
class LocalFilePodStorageService(
    @Value("\${flow.storage.pod-dir:./data/pod}") baseDir: String
) : PodStorageService {

    private val root: Path = Paths.get(baseDir).toAbsolutePath().normalize()

    init {
        Files.createDirectories(root)
    }

    override fun store(tripId: Long, file: MultipartFile): StoredPodPhoto {
        require(!file.isEmpty) { "POD photo file must not be empty" }
        require(file.size <= MAX_BYTES) { "POD photo exceeds maximum allowed size of 5 MB" }

        val contentType = file.contentType?.substringBefore(';')?.lowercase()?.trim()
            ?: throw IllegalArgumentException("POD photo Content-Type is required")
        val ext = ALLOWED_MIME_TYPES[contentType]
            ?: throw IllegalArgumentException("Unsupported POD photo type: $contentType (allowed: JPEG, PNG, WEBP)")

        val bytes = file.bytes
        return storeBytes("trip-$tripId-${UUID.randomUUID()}.$ext", contentType, bytes)
    }

    override fun storeBytes(filename: String, contentType: String, bytes: ByteArray): StoredPodPhoto {
        val normalizedType = contentType.substringBefore(';').lowercase().trim()
        require(normalizedType in ALLOWED_MIME_TYPES) {
            "Unsupported POD photo type: $normalizedType (allowed: JPEG, PNG, WEBP)"
        }
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES) {
            "POD photo must be between 1 byte and 5 MB"
        }
        require(hasValidSignature(normalizedType, bytes)) {
            "POD photo file content does not match declared type $normalizedType"
        }

        Files.createDirectories(root)
        val cleanName = Paths.get(filename).fileName.toString()
        val target = root.resolve(cleanName).normalize()
        check(target.startsWith(root)) { "Invalid storage path" }
        Files.write(target, bytes)

        return StoredPodPhoto(
            relativePath = cleanName,
            contentType = normalizedType,
            sizeBytes = bytes.size.toLong()
        )
    }

    override fun exists(relativePath: String): Boolean {
        val target = root.resolve(relativePath).normalize()
        return target.startsWith(root) && Files.isRegularFile(target)
    }

    override fun load(relativePath: String): ByteArray {
        val target = root.resolve(relativePath).normalize()
        require(target.startsWith(root)) { "Invalid POD photo path" }
        if (!Files.exists(target)) {
            throw NoSuchElementException("POD photo not found")
        }
        return Files.readAllBytes(target)
    }

    override fun deleteIfExists(relativePath: String) {
        val target = root.resolve(relativePath).normalize()
        if (target.startsWith(root)) {
            Files.deleteIfExists(target)
        }
    }

    private fun hasValidSignature(contentType: String, bytes: ByteArray): Boolean = when (contentType) {
        "image/jpeg" -> bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        "image/png" -> bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        "image/webp" -> bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        else -> false
    }

    companion object {
        const val MAX_BYTES = 5L * 1024L * 1024L
        private val ALLOWED_MIME_TYPES = mapOf(
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp"
        )
    }
}
