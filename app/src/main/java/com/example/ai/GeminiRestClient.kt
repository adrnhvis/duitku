package com.example.ai

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

sealed interface RestSchemaNode {
    data class Obj(
        val properties: Map<String, RestSchemaNode>,
        val required: List<String> = properties.keys.toList()
    ) : RestSchemaNode

    data class Arr(
        val items: RestSchemaNode,
        val description: String? = null
    ) : RestSchemaNode

    data class Str(
        val description: String? = null,
        val enumValues: List<String>? = null,
        val nullable: Boolean = false
    ) : RestSchemaNode

    data class IntNum(
        val description: String? = null
    ) : RestSchemaNode
}

data class AiConnectionTestResult(
    val modelId: String,
    val resolvedFormat: AiApiFormat,
    val endpointUrl: String,
    val latencyMs: Long,
    val replyPreview: String
)

/**
 * Klien REST multi-penyedia untuk Gemini, OpenAI-compatible (OpenAI, OpenRouter, DeepSeek, Groq, proxy, server lokal),
 * dan Anthropic Claude, termasuk import daftar model dari endpoint `/models` serta uji koneksi langsung.
 */
object GeminiRestClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val TOTAL_TIMEOUT_MS = 55_000L
    private const val MODELS_TIMEOUT_MS = 25_000L
    private const val TEST_TIMEOUT_MS = 22_000L
    private const val MAX_REDIRECTS = 4
    private const val ANTHROPIC_VERSION = "2023-06-01"
    private const val USER_AGENT = "AturDuit/1.0 (Android)"

    suspend fun fetchAvailableModels(
        baseUrl: String,
        apiFormat: AiApiFormat,
        apiKey: String
    ): List<ImportedAiModel> {
        val validatedUrl = AiConfig.validateBaseUrl(baseUrl).getOrElse { err ->
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = err.message ?: "Base URL tidak valid.",
                    technicalDetail = "Base URL: $baseUrl\nJenis: InvalidBaseUrl"
                )
            )
        }
        val cleanKey = apiKey.trim()
        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        if (cleanKey.isEmpty() && !isLocalHttp) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "API Key AI belum diisi. Masukkan API Key terlebih dahulu sebelum import model.",
                    technicalDetail = "Jenis: MissingApiKey\nPenyebab: API key kosong saat mencoba import daftar model."
                )
            )
        }
        val resolvedFormat = AiConfig.resolveApiFormat(validatedUrl, apiFormat)
        val endpointUrl = buildModelsUrl(validatedUrl, resolvedFormat)

        val bodyText = try {
            withTimeout(MODELS_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    executeGet(
                        urlString = endpointUrl,
                        headers = buildAuthHeaders(resolvedFormat, cleanKey)
                    )
                }
            }
        } catch (e: RestApiHttpException) {
            if (e.httpCode == 404 || e.httpCode == 405 || e.httpCode == 501) {
                throw AiFormattedException(
                    AiErrorInfo(
                        userMessage = "Server/proxy ini tidak menyediakan daftar model otomatis (HTTP ${e.httpCode}). Ketik ID model manual di kolom bawah lalu klik Tes Koneksi.",
                        technicalDetail = "Format: ${resolvedFormat.label} | Endpoint: $endpointUrl\nJenis: RestApiHttpException (HTTP ${e.httpCode})\nPenyebab: ${e.message}"
                    ),
                    cause = e
                )
            }
            throw e
        }

        val models = parseModelsResponse(bodyText, resolvedFormat)
        if (models.isEmpty()) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "Server tidak mengembalikan daftar model yang terbaca untuk format ${resolvedFormat.label}. Ketik ID model manual di bawah lalu klik Tes Koneksi.",
                    technicalDetail = "Format: ${resolvedFormat.label} | Endpoint: $endpointUrl\nCuplikan respons: ${bodyText.take(260)}"
                )
            )
        }
        return models
    }

    suspend fun testConnection(
        baseUrl: String,
        apiFormat: AiApiFormat,
        apiKey: String,
        modelId: String
    ): AiConnectionTestResult {
        val validatedUrl = AiConfig.validateBaseUrl(baseUrl).getOrElse { err ->
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = err.message ?: "Base URL tidak valid.",
                    technicalDetail = "Base URL: $baseUrl\nJenis: InvalidBaseUrl"
                )
            )
        }
        val cleanKey = apiKey.trim()
        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        if (cleanKey.isEmpty() && !isLocalHttp) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "API Key AI belum diisi. Masukkan API Key untuk endpoint HTTPS terlebih dahulu.",
                    technicalDetail = "Jenis: MissingCustomApiKey\nPenyebab: API key kosong saat tes koneksi."
                )
            )
        }
        val cleanModel = modelId.trim().removePrefix("models/")
        if (cleanModel.isEmpty()) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "ID Model AI belum diisi. Pilih dari daftar impor atau ketik ID model manual sebelum Tes Koneksi.",
                    technicalDetail = "Jenis: MissingModelId\nPenyebab: Model ID kosong saat tes koneksi."
                )
            )
        }

        val resolvedFormat = AiConfig.resolveApiFormat(validatedUrl, apiFormat)
        val endpointUrl = buildGenerateUrl(validatedUrl, resolvedFormat, cleanModel)
        val headers = buildAuthHeaders(resolvedFormat, cleanKey)
        val probePayload = buildConnectionProbePayload(resolvedFormat, cleanModel)

        val startMs = System.currentTimeMillis()
        val rawReply = withTimeout(TEST_TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                val response = executePost(endpointUrl, headers, probePayload)
                extractTextFromResponse(response, resolvedFormat)
            }
        }
        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val preview = rawReply.trim().replace(Regex("\\s+"), " ").take(80)
        return AiConnectionTestResult(
            modelId = cleanModel,
            resolvedFormat = resolvedFormat,
            endpointUrl = endpointUrl,
            latencyMs = latencyMs,
            replyPreview = preview.ifBlank { "OK" }
        )
    }

    fun buildConnectionProbePayload(format: AiApiFormat, modelId: String): String {
        val probePrompt = "Balas singkat dengan kata: OK"
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> buildString {
                append("{\"contents\":[{\"parts\":[{\"text\":")
                appendJsonString(this, probePrompt)
                append("}]}],\"generationConfig\":{\"maxOutputTokens\":128}}")
            }
            AiApiFormat.OPENAI_COMPATIBLE -> buildString {
                append("{\"model\":")
                appendJsonString(this, modelId.trim())
                append(",\"temperature\":0,\"max_tokens\":128,\"messages\":[{\"role\":\"user\",\"content\":")
                appendJsonString(this, probePrompt)
                append("}]}")
            }
            AiApiFormat.ANTHROPIC_CLAUDE -> buildString {
                append("{\"model\":")
                appendJsonString(this, modelId.trim())
                append(",\"max_tokens\":128,\"messages\":[{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":")
                appendJsonString(this, probePrompt)
                append("}]}]}")
            }
        }
    }

    suspend fun generateJson(
        baseUrl: String = AiConfig.DEFAULT_GEMINI_BASE_URL,
        apiFormat: AiApiFormat = AiApiFormat.AUTO,
        apiKey: String,
        modelId: String,
        prompt: String,
        schema: RestSchemaNode,
        maxOutputTokens: Int,
        imageBase64Jpeg: String? = null
    ): String {
        val validatedUrl = AiConfig.validateBaseUrl(baseUrl).getOrElse { err ->
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = err.message ?: "Base URL tidak valid.",
                    technicalDetail = "Base URL: $baseUrl\nJenis: InvalidBaseUrl"
                )
            )
        }

        val cleanKey = apiKey.trim()
        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        if (cleanKey.isEmpty() && !isLocalHttp) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "API Key AI belum diatur. Isi Base URL, API Key, dan pilih model di Pengaturan > Konfigurasi AI.",
                    technicalDetail = "Jenis: MissingCustomApiKey\nPenyebab: Nilai API key kosong di penyimpanan perangkat."
                )
            )
        }

        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "Model AI belum dipilih. Klik Import Model atau ketik ID model di Pengaturan > Konfigurasi AI.",
                    technicalDetail = "Jenis: MissingModelId\nPenyebab: ID model aktif kosong."
                )
            )
        }

        val resolvedFormat = AiConfig.resolveApiFormat(validatedUrl, apiFormat)
        val endpointUrl = buildGenerateUrl(validatedUrl, resolvedFormat, cleanModel)
        val headers = buildAuthHeaders(resolvedFormat, cleanKey)

        return withTimeout(TOTAL_TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                when (resolvedFormat) {
                    AiApiFormat.GEMINI, AiApiFormat.AUTO -> {
                        val strictPayload = buildRequestPayload(
                            prompt = prompt,
                            schema = schema,
                            maxOutputTokens = maxOutputTokens,
                            imageBase64Jpeg = imageBase64Jpeg,
                            includeResponseSchema = true
                        )
                        try {
                            val response = executePost(endpointUrl, headers, strictPayload)
                            extractTextFromResponse(response, AiApiFormat.GEMINI)
                        } catch (e: RestApiHttpException) {
                            if (shouldRetryWithoutStrictJsonSchema(e)) {
                                val fallbackPrompt = buildPromptWithJsonInstruction(prompt, schema)
                                val relaxedPayload = buildRequestPayload(
                                    prompt = fallbackPrompt,
                                    schema = schema,
                                    maxOutputTokens = maxOutputTokens,
                                    imageBase64Jpeg = imageBase64Jpeg,
                                    includeResponseSchema = false
                                )
                                val response = executePost(endpointUrl, headers, relaxedPayload)
                                extractTextFromResponse(response, AiApiFormat.GEMINI)
                            } else {
                                throw e
                            }
                        }
                    }

                    AiApiFormat.OPENAI_COMPATIBLE -> {
                        val payloadWithFormat = buildOpenAiChatPayload(
                            modelId = cleanModel,
                            prompt = prompt,
                            schema = schema,
                            maxOutputTokens = maxOutputTokens,
                            imageBase64Jpeg = imageBase64Jpeg,
                            includeJsonObjectFormat = true
                        )
                        try {
                            val response = executePost(endpointUrl, headers, payloadWithFormat)
                            extractTextFromResponse(response, AiApiFormat.OPENAI_COMPATIBLE)
                        } catch (e: RestApiHttpException) {
                            if (shouldRetryWithoutOpenAiResponseFormat(e)) {
                                val relaxedPayload = buildOpenAiChatPayload(
                                    modelId = cleanModel,
                                    prompt = prompt,
                                    schema = schema,
                                    maxOutputTokens = maxOutputTokens,
                                    imageBase64Jpeg = imageBase64Jpeg,
                                    includeJsonObjectFormat = false
                                )
                                val response = executePost(endpointUrl, headers, relaxedPayload)
                                extractTextFromResponse(response, AiApiFormat.OPENAI_COMPATIBLE)
                            } else {
                                throw e
                            }
                        }
                    }

                    AiApiFormat.ANTHROPIC_CLAUDE -> {
                        val payload = buildAnthropicMessagesPayload(
                            modelId = cleanModel,
                            prompt = prompt,
                            schema = schema,
                            maxOutputTokens = maxOutputTokens,
                            imageBase64Jpeg = imageBase64Jpeg
                        )
                        val response = executePost(endpointUrl, headers, payload)
                        extractTextFromResponse(response, AiApiFormat.ANTHROPIC_CLAUDE)
                    }
                }
            }
        }
    }

    private fun shouldRetryWithoutStrictJsonSchema(e: RestApiHttpException): Boolean {
        if (e.httpCode != 400 && e.httpCode != 422) return false
        val lower = e.message.lowercase()
        return "schema" in lower ||
            "responsemimetype" in lower ||
            "response_mime_type" in lower ||
            "json mode" in lower ||
            "developer instruction" in lower ||
            "not enabled for" in lower ||
            "unknown name" in lower ||
            "invalid json payload" in lower ||
            "unsupported" in lower
    }

    private fun shouldRetryWithoutOpenAiResponseFormat(e: RestApiHttpException): Boolean {
        if (e.httpCode != 400 && e.httpCode != 422) return false
        val lower = e.message.lowercase()
        return "response_format" in lower ||
            "json_object" in lower ||
            "structured" in lower ||
            "unsupported" in lower
    }

    private fun executeGet(urlString: String, headers: Map<String, String>): String {
        return executeRequestWithRedirects(
            method = "GET",
            urlString = urlString,
            headers = headers,
            payload = null
        )
    }

    private fun executePost(
        urlString: String,
        headers: Map<String, String>,
        payload: String
    ): String {
        return executeRequestWithRedirects(
            method = "POST",
            urlString = urlString,
            headers = headers,
            payload = payload
        )
    }

    private fun executeRequestWithRedirects(
        method: String,
        urlString: String,
        headers: Map<String, String>,
        payload: String?
    ): String {
        var currentUrl = urlString
        var currentMethod = method
        var currentHeaders = headers

        for (redirectHop in 0..MAX_REDIRECTS) {
            val url = URL(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = currentMethod
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
                if (currentMethod == "POST" && payload != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                currentHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            try {
                if (currentMethod == "POST" && payload != null) {
                    conn.outputStream.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                }
                val statusCode = conn.responseCode
                if (statusCode in listOf(301, 302, 303, 307, 308) && redirectHop < MAX_REDIRECTS) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isNotEmpty()) {
                        val nextUrl = URI(currentUrl).resolve(location).toString()
                        val prevHost = runCatching { URI(currentUrl).host.orEmpty() }.getOrDefault("")
                        val nextHost = runCatching { URI(nextUrl).host.orEmpty() }.getOrDefault("")
                        if (!prevHost.equals(nextHost, ignoreCase = true)) {
                            currentHeaders = currentHeaders.filterKeys { key ->
                                !key.equals("Authorization", ignoreCase = true) &&
                                    !key.equals("x-goog-api-key", ignoreCase = true) &&
                                    !key.equals("x-api-key", ignoreCase = true)
                            }
                        }
                        if (statusCode == 303 && currentMethod == "POST") {
                            currentMethod = "GET"
                        }
                        currentUrl = nextUrl
                        continue
                    }
                }

                val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (statusCode !in 200..299) {
                    val (errStatus, errMsg) = parseErrorPayload(bodyText)
                    throw RestApiHttpException(
                        httpCode = statusCode,
                        apiStatus = errStatus,
                        message = errMsg.ifBlank { "HTTP $statusCode dari server AI" }
                    )
                }
                return bodyText
            } finally {
                conn.disconnect()
            }
        }
        throw RestApiHttpException(
            httpCode = 310,
            apiStatus = "TOO_MANY_REDIRECTS",
            message = "Terlalu banyak pengalihan URL (redirect) dari server AI."
        )
    }

    fun buildAuthHeaders(format: AiApiFormat, apiKey: String): Map<String, String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return if (format == AiApiFormat.ANTHROPIC_CLAUDE) {
                mapOf("anthropic-version" to ANTHROPIC_VERSION)
            } else {
                emptyMap()
            }
        }
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> mapOf("x-goog-api-key" to cleanKey)
            AiApiFormat.OPENAI_COMPATIBLE -> mapOf("Authorization" to "Bearer $cleanKey")
            AiApiFormat.ANTHROPIC_CLAUDE -> mapOf(
                "x-api-key" to cleanKey,
                "anthropic-version" to ANTHROPIC_VERSION
            )
        }
    }

    fun resolveEndpointRoot(baseUrl: String, format: AiApiFormat): String {
        val clean = AiConfig.normalizeBaseUrl(baseUrl)
            .ifBlank { AiConfig.DEFAULT_GEMINI_BASE_URL }
        val path = try {
            URI(clean).path.orEmpty().trimEnd('/')
        } catch (_: Exception) {
            ""
        }
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> {
                if (path.isEmpty()) "$clean/v1beta" else clean
            }
            AiApiFormat.OPENAI_COMPATIBLE, AiApiFormat.ANTHROPIC_CLAUDE -> {
                if (path.isEmpty()) "$clean/v1" else clean
            }
        }
    }

    fun buildModelsUrl(baseUrl: String, format: AiApiFormat): String {
        val root = resolveEndpointRoot(baseUrl, format)
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> "$root/models?pageSize=100"
            AiApiFormat.OPENAI_COMPATIBLE, AiApiFormat.ANTHROPIC_CLAUDE -> "$root/models"
        }
    }

    fun buildGenerateUrl(baseUrl: String, format: AiApiFormat, modelId: String): String {
        val root = resolveEndpointRoot(baseUrl, format)
        val cleanModel = modelId.trim().removePrefix("models/")
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> {
                val encodedModel = URLEncoder.encode(cleanModel, "UTF-8").replace("+", "%20")
                "$root/models/$encodedModel:generateContent"
            }
            AiApiFormat.OPENAI_COMPATIBLE -> "$root/chat/completions"
            AiApiFormat.ANTHROPIC_CLAUDE -> "$root/messages"
        }
    }

    fun parseModelsResponse(responseJson: String, format: AiApiFormat): List<ImportedAiModel> {
        if (responseJson.isBlank()) return emptyList()
        val parsedList: List<ImportedAiModel> = when (val parsed = RestJsonParser(responseJson).parseAny()) {
            is Map<*, *> -> {
                val dataMap = parsed["data"] as? Map<*, *>
                val rawArray = when {
                    format == AiApiFormat.GEMINI && parsed["models"] is List<*> -> parsed["models"] as List<*>
                    parsed["data"] is List<*> -> parsed["data"] as List<*>
                    parsed["models"] is List<*> -> parsed["models"] as List<*>
                    parsed["items"] is List<*> -> parsed["items"] as List<*>
                    parsed["results"] is List<*> -> parsed["results"] as List<*>
                    parsed["result"] is List<*> -> parsed["result"] as List<*>
                    dataMap?.get("data") is List<*> -> dataMap["data"] as List<*>
                    dataMap?.get("models") is List<*> -> dataMap["models"] as List<*>
                    else -> emptyList<Any?>()
                }
                rawArray.mapNotNull { entry -> parseModelEntry(entry, format) }
            }
            is List<*> -> parsed.mapNotNull { entry -> parseModelEntry(entry, format) }
            else -> emptyList()
        }

        return parsedList
            .distinctBy { it.id }
            .sortedBy { it.id.lowercase() }
    }

    private fun parseModelEntry(entry: Any?, format: AiApiFormat): ImportedAiModel? {
        if (entry is String) {
            val clean = entry.trim().removePrefix("models/")
            return if (clean.isEmpty()) null else ImportedAiModel(id = clean)
        }
        val obj = entry as? Map<*, *> ?: return null
        if (format == AiApiFormat.GEMINI || obj.containsKey("supportedGenerationMethods")) {
            val methods = (obj["supportedGenerationMethods"] as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            if (methods.isNotEmpty() && methods.none { it.equals("generateContent", ignoreCase = true) }) {
                return null
            }
        }
        val rawId = (obj["id"] as? String)
            ?: (obj["name"] as? String)
            ?: (obj["model"] as? String)
            ?: return null
        val cleanId = rawId.trim().removePrefix("models/")
        if (cleanId.isEmpty()) return null
        val displayName = ((obj["displayName"] as? String)
            ?: (obj["display_name"] as? String)
            ?: (obj["name"] as? String)
            ?: "").trim()
            .let { candidate ->
                if (candidate.removePrefix("models/").equals(cleanId, ignoreCase = true)) "" else candidate
            }
        return ImportedAiModel(id = cleanId, displayName = displayName)
    }

    suspend fun encodeBitmapToJpegBase64(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val safeBitmap = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        val baos = ByteArrayOutputStream()
        safeBitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    fun buildRequestPayload(
        prompt: String,
        schema: RestSchemaNode,
        maxOutputTokens: Int,
        imageBase64Jpeg: String? = null,
        includeResponseSchema: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.append("{")
        sb.append("\"contents\":[{\"parts\":[")
        if (!imageBase64Jpeg.isNullOrBlank()) {
            sb.append("{\"inlineData\":{\"mimeType\":\"image/jpeg\",\"data\":")
            appendJsonString(sb, imageBase64Jpeg)
            sb.append("}},")
        }
        sb.append("{\"text\":")
        appendJsonString(sb, prompt)
        sb.append("}]}],")
        sb.append("\"generationConfig\":{")
        if (includeResponseSchema) {
            sb.append("\"responseMimeType\":\"application/json\",")
            sb.append("\"maxOutputTokens\":").append(maxOutputTokens).append(",")
            sb.append("\"responseSchema\":")
            appendSchemaNode(sb, schema)
        } else {
            sb.append("\"maxOutputTokens\":").append(maxOutputTokens)
        }
        sb.append("}")
        sb.append("}")
        return sb.toString()
    }

    fun buildOpenAiChatPayload(
        modelId: String,
        prompt: String,
        schema: RestSchemaNode,
        maxOutputTokens: Int,
        imageBase64Jpeg: String? = null,
        includeJsonObjectFormat: Boolean = true
    ): String {
        val systemPrompt = buildStrictJsonSystemInstruction(schema)
        val sb = StringBuilder()
        sb.append("{")
        sb.append("\"model\":")
        appendJsonString(sb, modelId.trim())
        sb.append(",\"temperature\":0.2")
        sb.append(",\"max_tokens\":").append(maxOutputTokens)
        if (includeJsonObjectFormat) {
            sb.append(",\"response_format\":{\"type\":\"json_object\"}")
        }
        sb.append(",\"messages\":[")
        sb.append("{\"role\":\"system\",\"content\":")
        appendJsonString(sb, systemPrompt)
        sb.append("},")
        sb.append("{\"role\":\"user\",\"content\":")
        if (imageBase64Jpeg.isNullOrBlank()) {
            appendJsonString(sb, prompt)
        } else {
            sb.append("[")
            sb.append("{\"type\":\"text\",\"text\":")
            appendJsonString(sb, prompt)
            sb.append("},")
            sb.append("{\"type\":\"image_url\",\"image_url\":{\"url\":")
            appendJsonString(sb, "data:image/jpeg;base64,$imageBase64Jpeg")
            sb.append("}}")
            sb.append("]")
        }
        sb.append("}")
        sb.append("]}")
        return sb.toString()
    }

    fun buildAnthropicMessagesPayload(
        modelId: String,
        prompt: String,
        schema: RestSchemaNode,
        maxOutputTokens: Int,
        imageBase64Jpeg: String? = null
    ): String {
        val systemPrompt = buildStrictJsonSystemInstruction(schema)
        val sb = StringBuilder()
        sb.append("{")
        sb.append("\"model\":")
        appendJsonString(sb, modelId.trim())
        sb.append(",\"max_tokens\":").append(maxOutputTokens)
        sb.append(",\"temperature\":0.2")
        sb.append(",\"system\":")
        appendJsonString(sb, systemPrompt)
        sb.append(",\"messages\":[{\"role\":\"user\",\"content\":[")
        if (!imageBase64Jpeg.isNullOrBlank()) {
            sb.append("{\"type\":\"image\",\"source\":{\"type\":\"base64\",\"media_type\":\"image/jpeg\",\"data\":")
            appendJsonString(sb, imageBase64Jpeg)
            sb.append("}},")
        }
        sb.append("{\"type\":\"text\",\"text\":")
        appendJsonString(sb, prompt)
        sb.append("}]}]}")
        return sb.toString()
    }

    private fun buildPromptWithJsonInstruction(prompt: String, schema: RestSchemaNode): String {
        return buildString {
            appendLine(prompt)
            appendLine()
            appendLine(buildStrictJsonSystemInstruction(schema))
        }
    }

    private fun buildStrictJsonSystemInstruction(schema: RestSchemaNode): String {
        val sb = StringBuilder()
        sb.appendLine("ATURAN FORMAT KELUARAN WAJIB:")
        sb.appendLine("Balas HANYA dengan satu objek JSON valid tanpa teks pengantar, tanpa penjelasan, dan tanpa blok markdown (```).")
        sb.append("Struktur JSON yang wajib diikuti: ")
        sb.append(describeSchemaBrief(schema))
        return sb.toString()
    }

    private fun describeSchemaBrief(node: RestSchemaNode): String {
        return when (node) {
            is RestSchemaNode.Obj -> {
                val inner = node.properties.entries.joinToString(", ") { (k, v) ->
                    "\"$k\": ${describeSchemaBrief(v)}"
                }
                "{$inner}"
            }
            is RestSchemaNode.Arr -> "[${describeSchemaBrief(node.items)}]"
            is RestSchemaNode.Str -> {
                val enumPart = node.enumValues?.joinToString("|")?.let { " ($it)" }.orEmpty()
                val nullPart = if (node.nullable) " | null" else ""
                "string$enumPart$nullPart"
            }
            is RestSchemaNode.IntNum -> "integer"
        }
    }

    fun parseErrorPayload(bodyText: String): Pair<String?, String> {
        if (bodyText.isBlank()) return null to ""
        return try {
            val root = RestJsonParser(bodyText).parseObject()
            val errObj = root["error"] as? Map<*, *>
            val status = (errObj?.get("status") as? String)
                ?: (errObj?.get("type") as? String)
                ?: (errObj?.get("code") as? String)
            val message = (errObj?.get("message") as? String)
                ?: (root["message"] as? String)
                ?: ""
            status to message
        } catch (_: Exception) {
            null to bodyText.take(300)
        }
    }

    fun extractTextFromResponse(
        responseJson: String,
        format: AiApiFormat = AiApiFormat.GEMINI
    ): String {
        if (responseJson.isBlank()) {
            throw IllegalStateException("Respons kosong dari server AI.")
        }
        val root = RestJsonParser(responseJson).parseObject()
        return when (format) {
            AiApiFormat.GEMINI, AiApiFormat.AUTO -> extractGeminiResponseText(root)
            AiApiFormat.OPENAI_COMPATIBLE -> extractOpenAiResponseText(root)
            AiApiFormat.ANTHROPIC_CLAUDE -> extractClaudeResponseText(root)
        }
    }

    private fun extractGeminiResponseText(root: Map<String, Any?>): String {
        val candidates = root["candidates"] as? List<*>
        if (candidates.isNullOrEmpty()) {
            val promptFeedback = root["promptFeedback"] as? Map<*, *>
            val blockReason = (promptFeedback?.get("blockReason") as? String).orEmpty()
            if (blockReason.isNotEmpty()) {
                throw IllegalStateException("Permintaan diblokir oleh filter keamanan ($blockReason).")
            }
            throw IllegalStateException("Model AI tidak mengembalikan kandidat jawaban.")
        }
        val firstCandidate = candidates.firstOrNull() as? Map<*, *>
            ?: throw IllegalStateException("Struktur kandidat respons AI tidak valid.")
        val content = firstCandidate["content"] as? Map<*, *>
        val parts = content?.get("parts") as? List<*> ?: emptyList<Any?>()
        val text = parts.mapNotNull { part ->
            val obj = part as? Map<*, *>
            obj?.get("text") as? String
        }.joinToString("")
        if (text.isBlank()) {
            val finishReason = (firstCandidate["finishReason"] as? String).orEmpty()
            if (finishReason.isNotEmpty()) {
                throw IllegalStateException("Model AI mengembalikan teks kosong (finishReason=$finishReason).")
            }
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
        return text
    }

    private fun extractOpenAiResponseText(root: Map<String, Any?>): String {
        val outputText = root["output_text"] as? String
        if (!outputText.isNullOrBlank()) return outputText

        val choices = root["choices"] as? List<*>
        if (choices.isNullOrEmpty()) {
            throw IllegalStateException("Server OpenAI-compatible tidak mengembalikan pilihan jawaban.")
        }
        val first = choices.firstOrNull() as? Map<*, *>
            ?: throw IllegalStateException("Struktur respons OpenAI-compatible tidak valid.")
        val message = first["message"] as? Map<*, *>
        val refusal = (message?.get("refusal") as? String)?.trim().orEmpty()
        if (refusal.isNotEmpty()) {
            throw IllegalStateException("Model menolak permintaan: $refusal")
        }
        val rawContent = message?.get("content") ?: first["text"]
        val text = when (rawContent) {
            is String -> rawContent
            is List<*> -> rawContent.mapNotNull { part ->
                val partMap = part as? Map<*, *> ?: return@mapNotNull null
                (partMap["text"] as? String)
                    ?: ((partMap["text"] as? Map<*, *>)?.get("value") as? String)
            }.joinToString("")
            else -> ""
        }
        if (text.isBlank()) {
            val finishReason = (first["finish_reason"] as? String).orEmpty()
            if (finishReason.isNotEmpty()) {
                throw IllegalStateException("Model AI mengembalikan teks kosong (finish_reason=$finishReason).")
            }
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
        return text
    }

    private fun extractClaudeResponseText(root: Map<String, Any?>): String {
        val contentList = root["content"] as? List<*>
            ?: throw IllegalStateException("Server Claude tidak mengembalikan konten jawaban.")
        val text = contentList.mapNotNull { block ->
            val obj = block as? Map<*, *> ?: return@mapNotNull null
            val blockType = obj["type"] as? String
            if (blockType == null || blockType == "text") {
                obj["text"] as? String
            } else {
                null
            }
        }.joinToString("")
        if (text.isBlank()) {
            val stopReason = (root["stop_reason"] as? String).orEmpty()
            if (stopReason.isNotEmpty()) {
                throw IllegalStateException("Claude mengembalikan teks kosong (stop_reason=$stopReason).")
            }
            throw IllegalStateException("Claude mengembalikan respons kosong.")
        }
        return text
    }

    private fun appendSchemaNode(sb: StringBuilder, node: RestSchemaNode) {
        when (node) {
            is RestSchemaNode.Obj -> {
                sb.append("{\"type\":\"OBJECT\",\"properties\":{")
                node.properties.entries.forEachIndexed { idx, (key, value) ->
                    if (idx > 0) sb.append(",")
                    appendJsonString(sb, key)
                    sb.append(":")
                    appendSchemaNode(sb, value)
                }
                sb.append("}")
                if (node.required.isNotEmpty()) {
                    sb.append(",\"required\":[")
                    node.required.forEachIndexed { idx, req ->
                        if (idx > 0) sb.append(",")
                        appendJsonString(sb, req)
                    }
                    sb.append("]")
                }
                sb.append("}")
            }
            is RestSchemaNode.Arr -> {
                sb.append("{\"type\":\"ARRAY\"")
                if (!node.description.isNullOrBlank()) {
                    sb.append(",\"description\":")
                    appendJsonString(sb, node.description)
                }
                sb.append(",\"items\":")
                appendSchemaNode(sb, node.items)
                sb.append("}")
            }
            is RestSchemaNode.Str -> {
                sb.append("{\"type\":\"STRING\"")
                if (node.nullable) {
                    sb.append(",\"nullable\":true")
                }
                if (!node.description.isNullOrBlank()) {
                    sb.append(",\"description\":")
                    appendJsonString(sb, node.description)
                }
                if (!node.enumValues.isNullOrEmpty()) {
                    sb.append(",\"enum\":[")
                    node.enumValues.forEachIndexed { idx, v ->
                        if (idx > 0) sb.append(",")
                        appendJsonString(sb, v)
                    }
                    sb.append("]")
                }
                sb.append("}")
            }
            is RestSchemaNode.IntNum -> {
                sb.append("{\"type\":\"INTEGER\"")
                if (!node.description.isNullOrBlank()) {
                    sb.append(",\"description\":")
                    appendJsonString(sb, node.description)
                }
                sb.append("}")
            }
        }
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class RestJsonParser(private val src: String) {
        private var pos = 0

        fun parseAny(): Any? = parseValue()

        fun parseObject(): Map<String, Any?> {
            skipWhitespace()
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalStateException("JSON objek REST tidak valid pada posisi $pos")
                }
            }
            throw IllegalStateException("JSON objek REST tidak lengkap")
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalStateException("JSON array REST tidak valid pada posisi $pos")
                }
            }
            throw IllegalStateException("JSON array REST tidak lengkap")
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalStateException("Akhir JSON REST tak terduga")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expectLiteral("true")
                    true
                }
                'f' -> {
                    expectLiteral("false")
                    false
                }
                'n' -> {
                    expectLiteral("null")
                    null
                }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalStateException("Karakter JSON REST tak terduga '$ch' pada posisi $pos")
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalStateException("Escape JSON REST tidak lengkap")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalStateException("Escape unicode REST tidak lengkap")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalStateException("String JSON REST tidak ditutup")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") {
                pos++
            }
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun expectLiteral(literal: String) {
            if (!src.startsWith(literal, pos)) {
                throw IllegalStateException("Mengharapkan '$literal' pada posisi $pos")
            }
            pos += literal.length
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun expect(expected: Char) {
            if (pos >= src.length || src[pos] != expected) {
                throw IllegalStateException("Mengharapkan '$expected' pada posisi $pos")
            }
            pos++
        }
    }
}
