package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class AiErrorInfo(
    val userMessage: String,
    val technicalDetail: String
)

class AiFormattedException(
    val errorInfo: AiErrorInfo,
    cause: Throwable? = null
) : RuntimeException(errorInfo.userMessage, cause)

class RestApiHttpException(
    val httpCode: Int,
    val apiStatus: String?,
    override val message: String
) : Exception(message)

object AiErrorFormatter {

    private val GEMINI_KEY_PATTERN = Regex("""AIza[0-9A-Za-z_\-]{10,}""")

    fun sanitizeSecret(text: String, secret: String? = null): String {
        var result = text
        val cleanSecret = secret?.trim().orEmpty()
        if (cleanSecret.isNotEmpty()) {
            result = result.replace(cleanSecret, "[KEY_DISEMBUNYIKAN]")
        }
        return result.replace(GEMINI_KEY_PATTERN, "[KEY_DISEMBUNYIKAN]")
    }

    fun format(
        error: Throwable,
        activeConfig: AiConfig? = null,
        secretToMask: String? = null
    ): AiErrorInfo {
        if (error is AiFormattedException) {
            return AiErrorInfo(
                userMessage = error.errorInfo.userMessage,
                technicalDetail = sanitizeSecret(error.errorInfo.technicalDetail, secretToMask)
            )
        }

        val rawMessage = buildCauseSummary(error)
        val sanitizedMessage = sanitizeSecret(rawMessage, secretToMask)
        val lower = sanitizedMessage.lowercase()

        val httpCode = (error as? RestApiHttpException)?.httpCode
        val apiStatus = (error as? RestApiHttpException)?.apiStatus.orEmpty().lowercase()

        val userMessage = when {
            error is TimeoutCancellationException ||
                error is RequestTimeoutException ||
                error is SocketTimeoutException ||
                "timeout" in lower ||
                "deadline exceeded" in lower ->
                "Permintaan AI melebihi batas waktu. Periksa koneksi internet Anda lalu coba lagi."

            error is UnknownHostException ||
                (error is IOException && ("resolve host" in lower || "network" in lower || "failed to connect" in lower)) ->
                "Tidak dapat terhubung ke server AI. Pastikan koneksi internet aktif lalu coba lagi."

            httpCode == 401 ||
                "api_key_invalid" in lower ||
                "api key not valid" in lower ||
                "invalid api key" in lower ||
                ("unauthenticated" in lower && activeConfig?.connectionMode == AiConnectionMode.CUSTOM_API_KEY) ->
                "API Key Gemini Anda tidak valid atau belum aktif. Periksa ulang key di Pengaturan > Konfigurasi AI."

            "app check" in lower ||
                "attestation" in lower ||
                httpCode == 403 ||
                "permission_denied" in lower ||
                "permission_denied" in apiStatus ||
                Regex("""\b403\b""").containsMatchIn(lower) ->
                if (activeConfig?.connectionMode == AiConnectionMode.CUSTOM_API_KEY) {
                    "Akses API Key Gemini ditolak (403). Pastikan Gemini API aktif pada proyek key tersebut atau ganti key lain di Pengaturan > Konfigurasi AI."
                } else {
                    "Verifikasi keamanan Firebase App Check (403) belum diterima. Tutup lalu buka ulang pratinjau aplikasi, atau masukkan API Key Gemini sendiri di Pengaturan > Konfigurasi AI."
                }

            httpCode == 404 ||
                "not_found" in apiStatus ||
                ("model" in lower && "not found" in lower) ->
                "Model AI (${activeConfig?.resolvedModelId().orEmpty().ifBlank { "yang dipilih" }}) tidak tersedia. Pilih model lain di Pengaturan > Konfigurasi AI."

            error is QuotaExceededException ||
                httpCode == 429 ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "quota" in lower ||
                "rate limit" in lower ||
                "too many requests" in lower ||
                Regex("""\b429\b""").containsMatchIn(lower) ->
                "Kuota penggunaan AI sedang penuh (429). Tunggu sebentar, ganti ke model Flash-Lite, atau gunakan API Key lain."

            error is ResponseStoppedException ->
                "Respons AI berhenti sebelum selesai. Coba perpendek catatan atau ulangi analisis."

            httpCode == 400 ||
                "invalid_argument" in apiStatus ||
                Regex("""\b400\b""").containsMatchIn(lower) ->
                "Permintaan AI tidak sesuai konfigurasi model (400). Coba pilih model lain di Pengaturan > Konfigurasi AI."

            httpCode in listOf(500, 502, 503, 504) ||
                "unavailable" in lower ||
                "overloaded" in lower ||
                "high demand" in lower ||
                Regex("""\b(?:503|504)\b""").containsMatchIn(lower) ->
                "Server AI sedang sibuk sementara. Silakan coba lagi beberapa saat lagi."

            error is IllegalStateException && ("json" in lower || "format" in lower || "kosong" in lower) ->
                "Respons AI tidak terbaca atau terpotong sebelum lengkap. Silakan coba lagi."

            else ->
                "Layanan AI gagal memproses permintaan saat ini. Buka detail penyebab di bawah atau atur ulang key/model di Konfigurasi AI."
        }

        val configLine = activeConfig?.let {
            "Sumber: ${it.connectionMode.label} | Model: ${it.resolvedModelId()}"
        } ?: "Sumber: Konfigurasi AI aktif"

        val typeLabel = buildString {
            append(error::class.java.simpleName.ifBlank { "Exception" })
            if (httpCode != null) {
                append(" (HTTP $httpCode")
                if (apiStatus.isNotEmpty()) append(", $apiStatus")
                append(")")
            }
        }

        val technicalDetail = buildString {
            appendLine(configLine)
            appendLine("Jenis: $typeLabel")
            append("Penyebab: ${sanitizedMessage.ifBlank { "Tidak ada rincian tambahan dari SDK." }}")
        }

        return AiErrorInfo(
            userMessage = userMessage,
            technicalDetail = technicalDetail
        )
    }

    private fun buildCauseSummary(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 4) {
            val msg = current.message?.trim().orEmpty()
            val label = current::class.java.simpleName
            val piece = if (msg.isNotEmpty()) "$label: $msg" else label
            if (parts.none { it == piece }) {
                parts.add(piece)
            }
            current = current.cause
            depth++
        }
        return parts.joinToString(" -> ")
    }
}

object AiModelRunner {

    private const val TAG = "AiModelRunner"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403|404)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    fun extractJsonPayload(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1)
            }
            if (text.trimEnd().endsWith("```")) {
                text = text.trimEnd().removeSuffix("```").trim()
            }
        }
        if (text.startsWith("{") && text.endsWith("}")) {
            return text
        }
        val start = text.indexOf('{')
        if (start < 0) return text
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return text.substring(start, i + 1)
                    }
                }
            }
        }
        return text
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxOutputTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            this.maxOutputTokens = maxOutputTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    suspend fun generateFirebaseJsonStream(
        preset: AiModelPreset,
        schema: Schema,
        maxOutputTokens: Int,
        streamInvoker: suspend (GenerativeModel) -> String
    ): String {
        val (primarySpec, fallbackSpec) = when (preset) {
            AiModelPreset.FLASH_LITE ->
                ("gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL) to
                    ("gemini-3.8-flash" to ThinkingLevel.LOW)
            AiModelPreset.FLASH_38 ->
                ("gemini-3.8-flash" to ThinkingLevel.LOW) to
                    ("gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL)
            AiModelPreset.AUTO_HYDROGEN,
            AiModelPreset.CUSTOM_MODEL ->
                ("gemini-4-hydrogen" to ThinkingLevel.LOW) to
                    ("gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL)
        }

        val primaryTimeout = if (preset == AiModelPreset.FLASH_LITE) 30_000L else PRIMARY_TIMEOUT_MS
        val fallbackTimeout = if (preset == AiModelPreset.FLASH_LITE) 30_000L else FALLBACK_TIMEOUT_MS

        try {
            val primaryModel = createFirebaseModel(
                modelName = primarySpec.first,
                level = primarySpec.second,
                schema = schema,
                maxOutputTokens = maxOutputTokens
            )
            return withTimeout(primaryTimeout) { streamInvoker(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model (${primarySpec.first}) timed out after ${primaryTimeout}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model (${primarySpec.first}) hit transient failure; falling back", e)
        }

        val fallbackModel = createFirebaseModel(
            modelName = fallbackSpec.first,
            level = fallbackSpec.second,
            schema = schema,
            maxOutputTokens = maxOutputTokens
        )
        return withTimeout(fallbackTimeout) { streamInvoker(fallbackModel) }
    }
}
