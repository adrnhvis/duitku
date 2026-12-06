package com.example

import com.example.ai.AiConfig
import com.example.ai.AiConnectionMode
import com.example.ai.AiErrorFormatter
import com.example.ai.AiModelPreset
import com.example.ai.AiModelRunner
import com.example.ai.GeminiRestClient
import com.example.ai.InMemoryAiConfigStorage
import com.example.ai.RestApiHttpException
import com.example.ai.RestSchemaNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConfigAndDiagnosticsTest {

    @Test
    fun inMemoryAiConfigStorage_masksAndClearsCustomApiKeySafely() {
        val storage = InMemoryAiConfigStorage()
        assertEquals(AiConnectionMode.FIREBASE_DEFAULT, storage.loadConfig().connectionMode)
        assertFalse(storage.loadConfig().hasCustomApiKey)

        storage.saveCustomApiKey("AIzaSyTestSecretKey123456")
        storage.saveConnectionMode(AiConnectionMode.CUSTOM_API_KEY)
        storage.saveModelSelection(AiModelPreset.CUSTOM_MODEL, "gemini-3.5-flash-lite")

        val loaded = storage.loadConfig()
        assertEquals(AiConnectionMode.CUSTOM_API_KEY, loaded.connectionMode)
        assertTrue(loaded.hasCustomApiKey)
        assertEquals("AIza••••3456", loaded.maskedApiKey)
        assertEquals("gemini-3.5-flash-lite", loaded.resolvedModelId())

        storage.clearCustomApiKey()
        val afterClear = storage.loadConfig()
        assertEquals(AiConnectionMode.FIREBASE_DEFAULT, afterClear.connectionMode)
        assertFalse(afterClear.hasCustomApiKey)
        assertEquals("", afterClear.maskedApiKey)
        // Custom model under Firebase default safely falls back to supported preset
        assertEquals("gemini-4-hydrogen", afterClear.resolvedModelId())
    }

    @Test
    fun errorFormatter_masksApiKeySecretsAndExplainsAppCheck() {
        val config = AiConfig(
            connectionMode = AiConnectionMode.FIREBASE_DEFAULT,
            modelPreset = AiModelPreset.AUTO_HYDROGEN
        )
        val appCheckErr = IllegalStateException("App Check token rejected with HTTP 403 for AIzaSySensitiveKey9999")
        val info = AiErrorFormatter.format(
            error = appCheckErr,
            activeConfig = config,
            secretToMask = "AIzaSySensitiveKey9999"
        )

        assertTrue(info.userMessage.contains("App Check", ignoreCase = true))
        assertTrue(info.technicalDetail.contains("403"))
        assertFalse(info.technicalDetail.contains("AIzaSySensitiveKey9999"))
        assertTrue(info.technicalDetail.contains("[KEY_DISEMBUNYIKAN]"))
    }

    @Test
    fun errorFormatter_handlesRestInvalidKeyAndModelNotFound() {
        val customConfig = AiConfig(
            connectionMode = AiConnectionMode.CUSTOM_API_KEY,
            modelPreset = AiModelPreset.CUSTOM_MODEL,
            customModelId = "gemini-unknown-99",
            hasCustomApiKey = true
        )

        val invalidKeyErr = RestApiHttpException(
            httpCode = 401,
            apiStatus = "UNAUTHENTICATED",
            message = "API key not valid for AIzaSyBadKey12345"
        )
        val keyInfo = AiErrorFormatter.format(invalidKeyErr, customConfig, "AIzaSyBadKey12345")
        assertTrue(keyInfo.userMessage.contains("API Key Gemini", ignoreCase = true))
        assertTrue(keyInfo.technicalDetail.contains("HTTP 401"))
        assertFalse(keyInfo.technicalDetail.contains("AIzaSyBadKey12345"))

        val notFoundErr = RestApiHttpException(
            httpCode = 404,
            apiStatus = "NOT_FOUND",
            message = "models/gemini-unknown-99 is not found"
        )
        val modelInfo = AiErrorFormatter.format(notFoundErr, customConfig, null)
        assertTrue(modelInfo.userMessage.contains("gemini-unknown-99"))
        assertTrue(modelInfo.technicalDetail.contains("HTTP 404"))
    }

    @Test
    fun extractJsonPayload_handlesDirectAndMarkdownWrappedJson() {
        val direct = """{"headline":"Aman","tips":[{"title":"A","detail":"B"}]}"""
        assertEquals(direct, AiModelRunner.extractJsonPayload(direct))

        val fenced = "```json\n$direct\n```"
        assertEquals(direct, AiModelRunner.extractJsonPayload(fenced))

        val noisy = "Berikut hasilnya:\n$direct\nSemoga membantu."
        assertEquals(direct, AiModelRunner.extractJsonPayload(noisy))
    }

    @Test
    fun geminiRestClient_buildsSchemaPayloadAndExtractsCandidateText() {
        val schema = RestSchemaNode.Obj(
            properties = mapOf(
                "summaryNote" to RestSchemaNode.Str(description = "Ringkasan"),
                "items" to RestSchemaNode.Arr(
                    items = RestSchemaNode.Obj(
                        properties = mapOf(
                            "nama" to RestSchemaNode.Str(),
                            "nominal" to RestSchemaNode.IntNum()
                        )
                    )
                )
            ),
            required = listOf("items")
        )

        val payload = GeminiRestClient.buildRequestPayload(
            prompt = "Beli kopi 15rb",
            schema = schema,
            maxOutputTokens = 4096,
            imageBase64Jpeg = "QUJD"
        )
        assertTrue(payload.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(payload.contains("\"maxOutputTokens\":4096"))
        assertTrue(payload.contains("\"inlineData\":{\"mimeType\":\"image/jpeg\",\"data\":\"QUJD\"}"))
        assertTrue(payload.contains("\"type\":\"INTEGER\""))

        val fakeResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{\"summaryNote\":\"Oke\",\"items\":[]}" }
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()
        val extracted = GeminiRestClient.extractTextFromResponse(fakeResponse)
        assertEquals("{\"summaryNote\":\"Oke\",\"items\":[]}", extracted)

        val errBody = """{"error":{"code":400,"message":"Bad model","status":"INVALID_ARGUMENT"}}"""
        val (status, msg) = GeminiRestClient.parseErrorPayload(errBody)
        assertEquals("INVALID_ARGUMENT", status)
        assertEquals("Bad model", msg)
    }
}
