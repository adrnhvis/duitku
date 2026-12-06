package com.example.ai

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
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

object GeminiRestClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val TOTAL_TIMEOUT_MS = 50_000L

    suspend fun generateJson(
        apiKey: String,
        modelId: String,
        prompt: String,
        schema: RestSchemaNode,
        maxOutputTokens: Int,
        imageBase64Jpeg: String? = null
    ): String {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw AiFormattedException(
                AiErrorInfo(
                    userMessage = "API Key Gemini Anda belum diisi. Masukkan key di Pengaturan > Konfigurasi AI atau pilih mode Bawaan Firebase.",
                    technicalDetail = "Sumber: API Key Gemini Sendiri | Model: $modelId\nJenis: MissingCustomApiKey\nPenyebab: Nilai API key kustom kosong di penyimpanan perangkat."
                )
            )
        }

        val cleanModel = modelId.trim().ifEmpty { AiModelPreset.FLASH_LITE.modelId }
        val payload = buildRequestPayload(
            prompt = prompt,
            schema = schema,
            maxOutputTokens = maxOutputTokens,
            imageBase64Jpeg = imageBase64Jpeg
        )

        return withTimeout(TOTAL_TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                val encodedModel = URLEncoder.encode(cleanModel, "UTF-8")
                val url = URL("$BASE_URL/$encodedModel:generateContent")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("x-goog-api-key", cleanKey)
                }
                try {
                    conn.outputStream.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                    val statusCode = conn.responseCode
                    val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                    val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

                    if (statusCode !in 200..299) {
                        val (errStatus, errMsg) = parseErrorPayload(bodyText)
                        throw RestApiHttpException(
                            httpCode = statusCode,
                            apiStatus = errStatus,
                            message = errMsg.ifBlank { "HTTP $statusCode dari Gemini API" }
                        )
                    }
                    extractTextFromResponse(bodyText)
                } finally {
                    conn.disconnect()
                }
            }
        }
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
        imageBase64Jpeg: String? = null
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
        sb.append("\"responseMimeType\":\"application/json\",")
        sb.append("\"maxOutputTokens\":").append(maxOutputTokens).append(",")
        sb.append("\"responseSchema\":")
        appendSchemaNode(sb, schema)
        sb.append("}")
        sb.append("}")
        return sb.toString()
    }

    fun parseErrorPayload(bodyText: String): Pair<String?, String> {
        if (bodyText.isBlank()) return null to ""
        return try {
            val root = RestJsonParser(bodyText).parseObject()
            val errObj = root["error"] as? Map<*, *>
            val status = errObj?.get("status") as? String
            val message = (errObj?.get("message") as? String).orEmpty()
            status to message
        } catch (_: Exception) {
            null to bodyText.take(300)
        }
    }

    fun extractTextFromResponse(responseJson: String): String {
        if (responseJson.isBlank()) {
            throw IllegalStateException("Respons kosong dari Gemini API.")
        }
        val root = RestJsonParser(responseJson).parseObject()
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
