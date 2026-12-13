package com.example.ai

import kotlinx.coroutines.TimeoutCancellationException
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
    private val SK_KEY_PATTERN = Regex("""sk-[0-9A-Za-z_\-]{10,}""")
    private val BEARER_TOKEN_PATTERN = Regex("""(?i)Bearer\s+[0-9A-Za-z._\-]{10,}""")

    fun sanitizeSecret(text: String, secret: String? = null): String {
        var result = text
        val cleanSecret = secret?.trim().orEmpty()
        if (cleanSecret.isNotEmpty()) {
            result = result.replace(cleanSecret, "[KEY_DISEMBUNYIKAN]")
        }
        return result
            .replace(GEMINI_KEY_PATTERN, "[KEY_DISEMBUNYIKAN]")
            .replace(SK_KEY_PATTERN, "[KEY_DISEMBUNYIKAN]")
            .replace(BEARER_TOKEN_PATTERN, "Bearer [KEY_DISEMBUNYIKAN]")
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
                error is SocketTimeoutException ||
                "timeout" in lower ||
                "deadline exceeded" in lower ->
                "Permintaan AI melebihi batas waktu. Periksa koneksi internet atau Base URL lalu coba lagi."

            error is UnknownHostException ||
                "cleartext" in lower ||
                "ssl" in lower ||
                "cert" in lower ||
                (error is IOException && ("resolve host" in lower || "network" in lower || "failed to connect" in lower || "unable to resolve" in lower || "connection refused" in lower || "connectexception" in lower)) ->
                "Tidak dapat terhubung ke server AI (${activeConfig?.normalizedBaseUrl.orEmpty().ifBlank { "Base URL" }}). Periksa koneksi internet, port server lokal, atau alamat Base URL."

            httpCode == 401 ||
                "api_key_invalid" in lower ||
                "invalid_api_key" in lower ||
                "authentication_error" in apiStatus ||
                "api key not valid" in lower ||
                "invalid api key" in lower ||
                "incorrect api key" in lower ||
                "unauthenticated" in lower ->
                "API Key tidak valid atau ditolak server (401). Periksa ulang key dan format API di Konfigurasi AI."

            httpCode == 403 ||
                "permission_denied" in lower ||
                "permission_denied" in apiStatus ||
                Regex("""\b403\b""").containsMatchIn(lower) ->
                "Akses API ditolak (403). Pastikan key aktif, punya izin model, atau proxy tidak memblokir permintaan."

            httpCode == 405 ->
                "Endpoint menolak metode permintaan (405). Periksa Base URL dan pilihan Format API di Konfigurasi AI."

            httpCode == 404 ||
                "not_found" in apiStatus ||
                ("model" in lower && ("not found" in lower || "does not exist" in lower)) ->
                "Model AI (${activeConfig?.resolvedModelId().orEmpty().ifBlank { "yang dipilih" }}) atau alamat endpoint tidak ditemukan (404). Cek Base URL, Format API, atau ketik ID model manual."

            httpCode == 429 ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "rate_limit" in apiStatus ||
                "quota" in lower ||
                "rate limit" in lower ||
                "too many requests" in lower ||
                Regex("""\b429\b""").containsMatchIn(lower) ->
                "Kuota atau batas permintaan API Key penuh (429). Tunggu sebentar, pilih model lain, atau ganti API Key."

            httpCode == 400 ||
                httpCode == 422 ||
                "invalid_argument" in apiStatus ||
                "invalid_request_error" in apiStatus ||
                Regex("""\b400\b""").containsMatchIn(lower) ->
                "Permintaan ditolak server ($httpCode). Pastikan Base URL, Format API, dan kemampuan model (misal dukungan gambar) sudah sesuai."

            httpCode in listOf(500, 502, 503, 504) ||
                "unavailable" in lower ||
                "overloaded" in lower ||
                "high demand" in lower ||
                Regex("""\b(?:502|503|504)\b""").containsMatchIn(lower) ->
                "Server AI sedang sibuk sementara. Silakan coba lagi beberapa saat lagi."

            error is IllegalStateException && ("json" in lower || "format" in lower || "kosong" in lower || "kandidat" in lower) ->
                "Respons AI tidak terbaca atau tidak berbentuk JSON yang diharapkan. Coba lagi atau pilih model lain."

            else ->
                "Layanan AI gagal memproses permintaan saat ini. Buka detail penyebab di bawah atau cek Konfigurasi AI."
        }

        val configLine = activeConfig?.let {
            val activeModel = it.resolvedModelId().ifBlank { "(belum dipilih)" }
            "Format: ${it.effectiveFormat().label} | Base URL: ${it.normalizedBaseUrl} | Model: $activeModel"
        } ?: "Konfigurasi AI aktif"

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
            append("Penyebab: ${sanitizedMessage.ifBlank { "Tidak ada rincian tambahan dari server." }}")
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
}
