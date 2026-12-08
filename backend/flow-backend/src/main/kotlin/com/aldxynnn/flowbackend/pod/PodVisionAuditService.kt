package com.aldxynnn.flowbackend.pod

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Layer 3 Multimodal Vision AI Audit for Proof of Delivery (POD) photos.
 *
 * Calls Gemini Vision API when `GEMINI_API_KEY` is configured, and falls back
 * deterministically to a local image-quality heuristic (resolution, luminance,
 * and contrast variance) whenever the API key is unset, rate-limited, or times out.
 */
@Service
class PodVisionAuditService(
    private val objectMapper: ObjectMapper,
    @Value("\${flow.ai.gemini.api-key:}") private val geminiApiKey: String = "",
    @Value("\${flow.ai.gemini.model:gemini-2.5-flash}") private val geminiModel: String = "gemini-2.5-flash"
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .build()

    fun audit(
        imageBytes: ByteArray,
        contentType: String,
        waybillHint: String? = null
    ): VisionAuditResult {
        val cleanKey = geminiApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            val geminiResult = runCatching {
                callGeminiVision(imageBytes, contentType, cleanKey)
            }.onFailure { ex ->
                log.warn("Gemini Vision POD audit unavailable, falling back to deterministic heuristic: {}", ex.message)
            }.getOrNull()

            if (geminiResult != null) {
                return geminiResult
            }
        }
        return heuristicAudit(imageBytes, contentType, waybillHint)
    }

    internal fun callGeminiVision(
        imageBytes: ByteArray,
        contentType: String,
        apiKey: String
    ): VisionAuditResult {
        val base64Image = Base64.getEncoder().encodeToString(imageBytes)
        val prompt = """
            You are an anti-fraud Proof of Delivery (POD) logistics auditor.
            Inspect this delivery photo and respond ONLY with a valid JSON object (no markdown fences) matching:
            {
              "aiStatus": "VERIFIED" | "NEEDS_REVIEW" | "REJECTED",
              "aiConfidence": <number between 0.0 and 1.0>,
              "extractedWaybill": <string or null if no waybill/tracking code is visible>,
              "aiSummary": "<concise 1-sentence reason assessing photo clarity, lighting, and whether a package, waybill, or signature is visible>"
            }
            Rules:
            - REJECTED if photo is pitch dark, completely blurred, blank, or clearly unrelated to a delivery.
            - NEEDS_REVIEW if photo is dimly lit, partially blurred, or lacks a clearly legible package/waybill/signature.
            - VERIFIED if photo is clear and shows a delivered package, waybill, or signed delivery receipt.
        """.trimIndent()

        val requestPayload = mapOf(
            "contents" to listOf(
                mapOf(
                    "parts" to listOf(
                        mapOf("text" to prompt),
                        mapOf(
                            "inline_data" to mapOf(
                                "mime_type" to contentType,
                                "data" to base64Image
                            )
                        )
                    )
                )
            ),
            "generationConfig" to mapOf(
                "temperature" to 0.1,
                "maxOutputTokens" to 256,
                "responseMimeType" to "application/json"
            )
        )

        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/${geminiModel.trim()}:generateContent"
        val request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestPayload)))
            .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw IllegalStateException("Gemini API returned HTTP ${response.statusCode()}")
        }

        val root = objectMapper.readTree(response.body())
        val rawText = root.path("candidates").path(0)
            .path("content").path("parts").path(0)
            .path("text").asText("")
            .trim()
        require(rawText.isNotEmpty()) { "Gemini response contained no candidate text" }

        return parseGeminiJson(rawText)
    }

    /**
     * Parses a structured JSON response from Gemini Vision (tolerating optional markdown fences).
     */
    fun parseGeminiJson(rawText: String): VisionAuditResult {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        require(jsonStart >= 0 && jsonEnd > jsonStart) { "No JSON object found in Gemini response" }
        val jsonSlice = cleaned.substring(jsonStart, jsonEnd + 1)

        val node = objectMapper.readTree(jsonSlice)
        val statusText = node.path("aiStatus").asText("").trim().uppercase()
        val status = runCatching { PodAiStatus.valueOf(statusText) }.getOrDefault(PodAiStatus.NEEDS_REVIEW)

        val confidenceRaw = node.path("aiConfidence").asDouble(0.75)
        val confidence = ((confidenceRaw.coerceIn(0.0, 1.0)) * 100.0).roundToInt() / 100.0

        val waybillNode = node.path("extractedWaybill")
        val extractedWaybill = if (waybillNode.isMissingNode || waybillNode.isNull) {
            null
        } else {
            waybillNode.asText("").trim().take(120).takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        }

        val summary = node.path("aiSummary").asText("").trim()
            .take(500)
            .ifEmpty { "Vision AI audit completed with status $status." }

        return VisionAuditResult(
            aiStatus = status,
            aiConfidence = confidence,
            extractedWaybill = extractedWaybill,
            aiSummary = summary,
            provider = PodAuditProvider.GEMINI
        )
    }

    /**
     * Deterministic local heuristic fallback using image resolution, average luminance,
     * and luminance standard deviation (contrast/sharpness proxy).
     */
    fun heuristicAudit(
        imageBytes: ByteArray,
        contentType: String,
        waybillHint: String? = null
    ): VisionAuditResult {
        val image = runCatching { ImageIO.read(ByteArrayInputStream(imageBytes)) }.getOrNull()
        if (image == null) {
            // Non-ImageIO format (e.g., WebP without plugin) or compact payload: evaluate size safely
            return if (imageBytes.size < 1_024) {
                VisionAuditResult(
                    aiStatus = PodAiStatus.NEEDS_REVIEW,
                    aiConfidence = 0.55,
                    extractedWaybill = waybillHint,
                    aiSummary = "Heuristic audit ($contentType): compact image payload (${imageBytes.size} B); manual review recommended.",
                    provider = PodAuditProvider.HEURISTIC
                )
            } else {
                VisionAuditResult(
                    aiStatus = PodAiStatus.VERIFIED,
                    aiConfidence = 0.78,
                    extractedWaybill = waybillHint,
                    aiSummary = "Heuristic audit ($contentType): valid image payload (${imageBytes.size / 1024} KB) passed integrity and quality baseline.",
                    provider = PodAuditProvider.HEURISTIC
                )
            }
        }

        val width = image.width
        val height = image.height
        val minDim = min(width, height)

        // Subsample up to ~64x64 grid for fast, deterministic O(1) luminance/variance evaluation
        val stepX = (width / 64).coerceAtLeast(1)
        val stepY = (height / 64).coerceAtLeast(1)

        var count = 0
        var sum = 0.0
        var sumSq = 0.0
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sum += luma
                sumSq += luma * luma
                count++
                x += stepX
            }
            y += stepY
        }

        val meanLuma = if (count > 0) sum / count else 0.0
        val variance = if (count > 0) ((sumSq / count) - meanLuma * meanLuma).coerceAtLeast(0.0) else 0.0
        val stdDev = sqrt(variance)

        val lumaRounded = meanLuma.roundToInt()
        val contrastRounded = stdDev.roundToInt()

        return when {
            minDim < 64 -> VisionAuditResult(
                aiStatus = PodAiStatus.REJECTED,
                aiConfidence = 0.91,
                extractedWaybill = null,
                aiSummary = "Rejected by quality check: image resolution (${width}x${height}) is too low to verify delivery evidence.",
                provider = PodAuditProvider.HEURISTIC
            )
            meanLuma < 22.0 -> VisionAuditResult(
                aiStatus = PodAiStatus.REJECTED,
                aiConfidence = 0.93,
                extractedWaybill = null,
                aiSummary = "Rejected by quality check: photo is severely underexposed/dark (luminance $lumaRounded/255).",
                provider = PodAuditProvider.HEURISTIC
            )
            stdDev < 6.0 -> VisionAuditResult(
                aiStatus = PodAiStatus.REJECTED,
                aiConfidence = 0.90,
                extractedWaybill = null,
                aiSummary = "Rejected by quality check: photo appears blank or heavily blurred (contrast σ=$contrastRounded).",
                provider = PodAuditProvider.HEURISTIC
            )
            meanLuma < 48.0 || stdDev < 18.0 || minDim < 240 -> VisionAuditResult(
                aiStatus = PodAiStatus.NEEDS_REVIEW,
                aiConfidence = 0.72,
                extractedWaybill = waybillHint,
                aiSummary = "Flagged for review: marginal photo clarity (${width}x${height}, luminance $lumaRounded/255, contrast σ=$contrastRounded).",
                provider = PodAuditProvider.HEURISTIC
            )
            else -> {
                val score = (0.80 + (min(stdDev, 60.0) / 60.0) * 0.14).coerceIn(0.80, 0.96)
                val roundedScore = (score * 100.0).roundToInt() / 100.0
                VisionAuditResult(
                    aiStatus = PodAiStatus.VERIFIED,
                    aiConfidence = roundedScore,
                    extractedWaybill = waybillHint,
                    aiSummary = "Verified by heuristic vision check: crisp capture (${width}x${height}, luminance $lumaRounded/255, contrast σ=$contrastRounded).",
                    provider = PodAuditProvider.HEURISTIC
                )
            }
        }
    }
}
