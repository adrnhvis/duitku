package com.example

import com.example.ai.AiApiFormat
import com.example.ai.AiConfig
import com.example.ai.AiErrorFormatter
import com.example.ai.AiModelRunner
import com.example.ai.GeminiRestClient
import com.example.ai.ImportedAiModel
import com.example.ai.InMemoryAiConfigStorage
import com.example.ai.RestApiHttpException
import com.example.ai.RestSchemaNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConfigAndDiagnosticsTest {

    @Test
    fun inMemoryAiConfigStorage_requiresApiKeyAndModelAndClearsSafely() {
        val storage = InMemoryAiConfigStorage()
        val initial = storage.loadConfig()
        assertEquals(AiConfig.DEFAULT_GEMINI_BASE_URL, initial.normalizedBaseUrl)
        assertEquals(AiApiFormat.AUTO, initial.apiFormat)
        assertFalse(initial.hasCustomApiKey)
        assertFalse(initial.isConfigured)

        storage.saveEndpointAndKey(
            baseUrl = "https://api.openai.com/v1/chat/completions/",
            apiFormat = AiApiFormat.AUTO,
            apiKey = "sk-test-secret-987654321"
        )
        storage.saveImportedModels(
            listOf(
                ImportedAiModel(id = "gpt-4o-mini"),
                ImportedAiModel(id = "gpt-4.1")
            )
        )
        storage.saveSelectedModelId("gpt-4o-mini")

        val loaded = storage.loadConfig()
        assertEquals("https://api.openai.com/v1", loaded.normalizedBaseUrl)
        assertEquals(AiApiFormat.OPENAI_COMPATIBLE, loaded.effectiveFormat())
        assertTrue(loaded.hasCustomApiKey)
        assertTrue(loaded.isConfigured)
        assertEquals("sk-t••••4321", loaded.maskedApiKey)
        assertEquals("gpt-4o-mini", loaded.resolvedModelId())
        assertEquals(2, loaded.importedModels.size)

        storage.clearCustomApiKey()
        val afterClear = storage.loadConfig()
        assertFalse(afterClear.hasCustomApiKey)
        assertFalse(afterClear.isConfigured)
        assertEquals("", afterClear.maskedApiKey)
        assertTrue(afterClear.importedModels.isEmpty())
    }

    @Test
    fun aiConfig_validatesBaseUrlAndDetectsFormatsCorrectly() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta",
            AiConfig.validateBaseUrl("https://generativelanguage.googleapis.com/v1beta/models/").getOrThrow()
        )
        assertEquals(
            "https://openrouter.ai/api/v1",
            AiConfig.validateBaseUrl("https://openrouter.ai/api/v1/chat/completions").getOrThrow()
        )
        assertTrue(AiConfig.validateBaseUrl("").isFailure)
        assertTrue(AiConfig.validateBaseUrl("ftp://example.com").isFailure)
        assertTrue(AiConfig.validateBaseUrl("https://").isFailure)

        assertEquals(
            AiApiFormat.GEMINI,
            AiConfig.resolveApiFormat("https://generativelanguage.googleapis.com/v1beta", AiApiFormat.AUTO)
        )
        assertEquals(
            AiApiFormat.ANTHROPIC_CLAUDE,
            AiConfig.resolveApiFormat("https://api.anthropic.com/v1", AiApiFormat.AUTO)
        )
        assertEquals(
            AiApiFormat.OPENAI_COMPATIBLE,
            AiConfig.resolveApiFormat("https://api.deepseek.com/v1", AiApiFormat.AUTO)
        )
        assertEquals(
            AiApiFormat.GEMINI,
            AiConfig.resolveApiFormat("https://my-proxy.example.com/v1", AiApiFormat.GEMINI)
        )
    }

    @Test
    fun geminiRestClient_buildsUrlsAndHeadersAcrossProviders() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100",
            GeminiRestClient.buildModelsUrl("https://generativelanguage.googleapis.com/v1beta", AiApiFormat.GEMINI)
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            GeminiRestClient.buildGenerateUrl(
                "https://generativelanguage.googleapis.com/v1beta",
                AiApiFormat.GEMINI,
                "models/gemini-2.5-flash"
            )
        )
        assertEquals(
            mapOf("x-goog-api-key" to "AIza123"),
            GeminiRestClient.buildAuthHeaders(AiApiFormat.GEMINI, "AIza123")
        )

        assertEquals(
            "https://api.openai.com/v1/models",
            GeminiRestClient.buildModelsUrl("https://api.openai.com", AiApiFormat.OPENAI_COMPATIBLE)
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            GeminiRestClient.buildGenerateUrl("https://api.openai.com", AiApiFormat.OPENAI_COMPATIBLE, "gpt-4o-mini")
        )
        assertEquals(
            mapOf("Authorization" to "Bearer sk-123"),
            GeminiRestClient.buildAuthHeaders(AiApiFormat.OPENAI_COMPATIBLE, "sk-123")
        )

        assertEquals(
            "https://api.anthropic.com/v1/models",
            GeminiRestClient.buildModelsUrl("https://api.anthropic.com/v1", AiApiFormat.ANTHROPIC_CLAUDE)
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            GeminiRestClient.buildGenerateUrl("https://api.anthropic.com/v1", AiApiFormat.ANTHROPIC_CLAUDE, "claude-sonnet-4")
        )
        val claudeHeaders = GeminiRestClient.buildAuthHeaders(AiApiFormat.ANTHROPIC_CLAUDE, "sk-ant-123")
        assertEquals("sk-ant-123", claudeHeaders["x-api-key"])
        assertTrue(claudeHeaders.containsKey("anthropic-version"))
    }

    @Test
    fun geminiRestClient_parsesModelsFromGeminiOpenAiAndClaudeResponses() {
        val geminiJson = """
            {
              "models": [
                {
                  "name": "models/gemini-2.5-flash",
                  "displayName": "Gemini 2.5 Flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/text-embedding-004",
                  "displayName": "Text Embedding",
                  "supportedGenerationMethods": ["embedContent"]
                }
              ]
            }
        """.trimIndent()
        val geminiModels = GeminiRestClient.parseModelsResponse(geminiJson, AiApiFormat.GEMINI)
        assertEquals(1, geminiModels.size)
        assertEquals("gemini-2.5-flash", geminiModels.first().id)
        assertEquals("Gemini 2.5 Flash", geminiModels.first().displayName)

        val openAiJson = """
            {
              "object": "list",
              "data": [
                { "id": "gpt-4o-mini", "object": "model" },
                { "id": "gpt-4.1", "object": "model" }
              ]
            }
        """.trimIndent()
        val openAiModels = GeminiRestClient.parseModelsResponse(openAiJson, AiApiFormat.OPENAI_COMPATIBLE)
        assertEquals(listOf("gpt-4.1", "gpt-4o-mini"), openAiModels.map { it.id })

        val claudeJson = """
            {
              "data": [
                { "id": "claude-sonnet-4-20250514", "display_name": "Claude Sonnet 4" }
              ]
            }
        """.trimIndent()
        val claudeModels = GeminiRestClient.parseModelsResponse(claudeJson, AiApiFormat.ANTHROPIC_CLAUDE)
        assertEquals("claude-sonnet-4-20250514", claudeModels.first().id)
        assertEquals("Claude Sonnet 4", claudeModels.first().displayName)

        assertEquals(
            "gemini-2.5-flash",
            AiConfig.pickPreferredModelId(
                listOf(
                    ImportedAiModel("gemini-2.5-flash-tts"),
                    ImportedAiModel("gemini-2.5-flash"),
                    ImportedAiModel("gemini-2.5-pro")
                )
            )
        )
    }

    @Test
    fun errorFormatter_masksMultiProviderSecretsAndFormatsHttpGuidance() {
        val customConfig = AiConfig(
            baseUrl = "https://openrouter.ai/api/v1",
            apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
            selectedModelId = "openai/gpt-unknown",
            hasCustomApiKey = true
        )

        val invalidKeyErr = RestApiHttpException(
            httpCode = 401,
            apiStatus = "UNAUTHENTICATED",
            message = "Incorrect API key provided: Bearer sk-or-v1-secret123456"
        )
        val keyInfo = AiErrorFormatter.format(invalidKeyErr, customConfig, "sk-or-v1-secret123456")
        assertTrue(keyInfo.userMessage.contains("401"))
        assertTrue(keyInfo.technicalDetail.contains("HTTP 401"))
        assertFalse(keyInfo.technicalDetail.contains("sk-or-v1-secret123456"))
        assertTrue(keyInfo.technicalDetail.contains("[KEY_DISEMBUNYIKAN]"))

        val notFoundErr = RestApiHttpException(
            httpCode = 404,
            apiStatus = "NOT_FOUND",
            message = "Model openai/gpt-unknown not found"
        )
        val modelInfo = AiErrorFormatter.format(notFoundErr, customConfig, null)
        assertTrue(modelInfo.userMessage.contains("openai/gpt-unknown"))
        assertTrue(modelInfo.userMessage.contains("404"))
        assertTrue(modelInfo.userMessage.contains("Base URL"))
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
    fun geminiRestClient_buildsPayloadsAndExtractsResponsesForAllFormats() {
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

        val geminiPayload = GeminiRestClient.buildRequestPayload(
            prompt = "Beli kopi 15rb",
            schema = schema,
            maxOutputTokens = 4096,
            imageBase64Jpeg = "QUJD"
        )
        assertTrue(geminiPayload.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(geminiPayload.contains("\"maxOutputTokens\":4096"))
        assertTrue(geminiPayload.contains("\"inlineData\":{\"mimeType\":\"image/jpeg\",\"data\":\"QUJD\"}"))
        assertTrue(geminiPayload.contains("\"type\":\"INTEGER\""))

        val openAiPayload = GeminiRestClient.buildOpenAiChatPayload(
            modelId = "gpt-4o-mini",
            prompt = "Beli kopi 15rb",
            schema = schema,
            maxOutputTokens = 2048,
            imageBase64Jpeg = "QUJD"
        )
        assertTrue(openAiPayload.contains("\"model\":\"gpt-4o-mini\""))
        assertTrue(openAiPayload.contains("\"response_format\":{\"type\":\"json_object\"}"))
        assertTrue(openAiPayload.contains("data:image/jpeg;base64,QUJD"))

        val claudePayload = GeminiRestClient.buildAnthropicMessagesPayload(
            modelId = "claude-sonnet-4-20250514",
            prompt = "Beli kopi 15rb",
            schema = schema,
            maxOutputTokens = 2048,
            imageBase64Jpeg = "QUJD"
        )
        assertTrue(claudePayload.contains("\"model\":\"claude-sonnet-4-20250514\""))
        assertTrue(claudePayload.contains("\"type\":\"base64\""))

        val fakeGeminiResponse = """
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
        assertEquals(
            "{\"summaryNote\":\"Oke\",\"items\":[]}",
            GeminiRestClient.extractTextFromResponse(fakeGeminiResponse, AiApiFormat.GEMINI)
        )

        val fakeOpenAiResponse = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{\"summaryNote\":\"OpenAI\",\"items\":[]}"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            "{\"summaryNote\":\"OpenAI\",\"items\":[]}",
            GeminiRestClient.extractTextFromResponse(fakeOpenAiResponse, AiApiFormat.OPENAI_COMPATIBLE)
        )

        val fakeClaudeResponse = """
            {
              "content": [
                { "type": "text", "text": "{\"summaryNote\":\"Claude\",\"items\":[]}" }
              ],
              "stop_reason": "end_turn"
            }
        """.trimIndent()
        assertEquals(
            "{\"summaryNote\":\"Claude\",\"items\":[]}",
            GeminiRestClient.extractTextFromResponse(fakeClaudeResponse, AiApiFormat.ANTHROPIC_CLAUDE)
        )

        val errBody = """{"error":{"code":400,"message":"Bad model","status":"INVALID_ARGUMENT"}}"""
        val (status, msg) = GeminiRestClient.parseErrorPayload(errBody)
        assertEquals("INVALID_ARGUMENT", status)
        assertEquals("Bad model", msg)
    }

    @Test
    fun aiConfig_supportsGoogleOpenAiProxyUrlsAndLocalHttpWithoutApiKey() {
        assertEquals(
            AiApiFormat.OPENAI_COMPATIBLE,
            AiConfig.resolveApiFormat(
                "https://generativelanguage.googleapis.com/v1beta/openai",
                AiApiFormat.AUTO
            )
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta",
            AiConfig.normalizeBaseUrl(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=AIza123#frag"
            )
        )
        assertEquals(
            "https://proxy.example.com/v1",
            AiConfig.normalizeBaseUrl("https://proxy.example.com/v1/responses/")
        )

        val localConfig = AiConfig(
            baseUrl = "http://127.0.0.1:11434/v1",
            apiFormat = AiApiFormat.AUTO,
            selectedModelId = "llama3.2",
            hasCustomApiKey = false
        )
        assertTrue(localConfig.isLocalHttpEndpoint)
        assertTrue(localConfig.isConfigured)
        assertTrue(localConfig.summaryBadgeLabel().contains("llama3.2"))

        assertTrue(GeminiRestClient.buildAuthHeaders(AiApiFormat.OPENAI_COMPATIBLE, "").isEmpty())
        assertTrue(GeminiRestClient.buildAuthHeaders(AiApiFormat.GEMINI, "").isEmpty())
        assertEquals(
            mapOf("anthropic-version" to "2023-06-01"),
            GeminiRestClient.buildAuthHeaders(AiApiFormat.ANTHROPIC_CLAUDE, "")
        )
    }

    @Test
    fun geminiRestClient_parsesNestedProxyModelShapesAndBuildsConnectionProbes() {
        val nestedModelsJson = """
            {
              "data": {
                "models": [
                  { "id": "qwen2.5:7b", "display_name": "Qwen 2.5 7B" },
                  "llama3.2"
                ]
              }
            }
        """.trimIndent()
        val nestedModels = GeminiRestClient.parseModelsResponse(nestedModelsJson, AiApiFormat.OPENAI_COMPATIBLE)
        assertEquals(listOf("llama3.2", "qwen2.5:7b"), nestedModels.map { it.id })

        val itemsJson = """
            {
              "items": [
                { "model": "deepseek-chat", "displayName": "DeepSeek Chat" }
              ]
            }
        """.trimIndent()
        val itemModels = GeminiRestClient.parseModelsResponse(itemsJson, AiApiFormat.OPENAI_COMPATIBLE)
        assertEquals(listOf("deepseek-chat"), itemModels.map { it.id })

        val geminiProbe = GeminiRestClient.buildConnectionProbePayload(AiApiFormat.GEMINI, "gemini-2.5-flash")
        assertTrue(geminiProbe.contains("\"maxOutputTokens\":128"))
        val openAiProbe = GeminiRestClient.buildConnectionProbePayload(AiApiFormat.OPENAI_COMPATIBLE, "gpt-4o-mini")
        assertTrue(openAiProbe.contains("\"model\":\"gpt-4o-mini\""))
        assertTrue(openAiProbe.contains("\"max_tokens\":128"))
        val claudeProbe = GeminiRestClient.buildConnectionProbePayload(AiApiFormat.ANTHROPIC_CLAUDE, "claude-sonnet-4")
        assertTrue(claudeProbe.contains("\"model\":\"claude-sonnet-4\""))

        val responseApiJson = """{"output_text":"OK"}"""
        assertEquals("OK", GeminiRestClient.extractTextFromResponse(responseApiJson, AiApiFormat.OPENAI_COMPATIBLE))

        val methodErr = RestApiHttpException(405, "METHOD_NOT_ALLOWED", "Method Not Allowed")
        val methodInfo = AiErrorFormatter.format(methodErr, AiConfig(baseUrl = "https://proxy.example.com/v1"), null)
        assertTrue(methodInfo.userMessage.contains("405"))

        val connectErr = java.net.ConnectException("Failed to connect to /127.0.0.1:11434")
        val connectInfo = AiErrorFormatter.format(connectErr, AiConfig(baseUrl = "http://127.0.0.1:11434/v1"), null)
        assertTrue(connectInfo.userMessage.contains("Tidak dapat terhubung"))
    }
}
