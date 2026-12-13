package com.example.ai

import android.content.Context
import androidx.core.content.edit
import java.net.URI

enum class AiApiFormat(
    val key: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO(
        key = "auto",
        label = "Otomatis",
        shortLabel = "Auto",
        description = "Deteksi format Gemini, OpenAI-compatible, atau Claude dari Base URL"
    ),
    GEMINI(
        key = "gemini",
        label = "Gemini API",
        shortLabel = "Gemini",
        description = "Google Gemini REST (/v1beta/models, header x-goog-api-key)"
    ),
    OPENAI_COMPATIBLE(
        key = "openai",
        label = "OpenAI-Compatible",
        shortLabel = "OpenAI",
        description = "OpenAI, OpenRouter, DeepSeek, Groq, atau proxy /chat/completions"
    ),
    ANTHROPIC_CLAUDE(
        key = "claude",
        label = "Claude (Anthropic)",
        shortLabel = "Claude",
        description = "Anthropic Claude REST (/v1/messages, header x-api-key)"
    );

    companion object {
        fun fromKey(raw: String?): AiApiFormat {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class AiProviderPreset(
    val label: String,
    val baseUrl: String,
    val apiFormat: AiApiFormat,
    val keyPlaceholder: String,
    val modelPlaceholder: String
) {
    GEMINI(
        label = "Gemini",
        baseUrl = AiConfig.DEFAULT_GEMINI_BASE_URL,
        apiFormat = AiApiFormat.GEMINI,
        keyPlaceholder = "AIza...",
        modelPlaceholder = "gemini-2.5-flash"
    ),
    OPENAI(
        label = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        keyPlaceholder = "sk-...",
        modelPlaceholder = "gpt-4o-mini"
    ),
    CLAUDE(
        label = "Claude",
        baseUrl = "https://api.anthropic.com/v1",
        apiFormat = AiApiFormat.ANTHROPIC_CLAUDE,
        keyPlaceholder = "sk-ant-...",
        modelPlaceholder = "claude-sonnet-4-20250514"
    ),
    OPENROUTER(
        label = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        keyPlaceholder = "sk-or-...",
        modelPlaceholder = "google/gemini-2.5-flash"
    ),
    LOCAL(
        label = "Lokal HTTP",
        baseUrl = "http://127.0.0.1:11434/v1",
        apiFormat = AiApiFormat.OPENAI_COMPATIBLE,
        keyPlaceholder = "Opsional untuk http://",
        modelPlaceholder = "llama3.2"
    )
}

data class ImportedAiModel(
    val id: String,
    val displayName: String = ""
) {
    fun secondaryLabel(): String? {
        val cleanName = displayName.trim()
        return if (cleanName.isNotEmpty() && !cleanName.equals(id, ignoreCase = true)) {
            cleanName
        } else {
            null
        }
    }
}

data class AiConfig(
    val baseUrl: String = DEFAULT_GEMINI_BASE_URL,
    val apiFormat: AiApiFormat = AiApiFormat.AUTO,
    val selectedModelId: String = "",
    val importedModels: List<ImportedAiModel> = emptyList(),
    val hasCustomApiKey: Boolean = false,
    val maskedApiKey: String = ""
) {
    val normalizedBaseUrl: String
        get() = normalizeBaseUrl(baseUrl).ifBlank { DEFAULT_GEMINI_BASE_URL }

    fun effectiveFormat(): AiApiFormat {
        return resolveApiFormat(normalizedBaseUrl, apiFormat)
    }

    fun resolvedModelId(): String = selectedModelId.trim()

    val isLocalHttpEndpoint: Boolean
        get() = normalizedBaseUrl.startsWith("http://", ignoreCase = true)

    val isConfigured: Boolean
        get() = normalizedBaseUrl.isNotBlank() &&
            resolvedModelId().isNotEmpty() &&
            (hasCustomApiKey || isLocalHttpEndpoint)

    fun summaryBadgeLabel(): String {
        if (!hasCustomApiKey && !isLocalHttpEndpoint) {
            return "API Key belum diisi • Atur di Konfigurasi AI"
        }
        val model = resolvedModelId()
        val fmtLabel = effectiveFormat().shortLabel
        return if (model.isEmpty()) {
            "$fmtLabel • Belum ada model dipilih"
        } else {
            "$fmtLabel • $model"
        }
    }

    companion object {
        const val DEFAULT_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

        fun normalizeBaseUrl(rawUrl: String): String {
            var clean = rawUrl.trim().substringBefore('#').trim()
            if (clean.isEmpty()) return ""

            val queryIdx = clean.indexOf('?')
            if (queryIdx >= 0) {
                val beforeQuery = clean.substring(0, queryIdx).trimEnd('/')
                val lowerBefore = beforeQuery.lowercase()
                val hasKnownEndpointSuffix = lowerBefore.endsWith("/models") ||
                    lowerBefore.endsWith("/chat/completions") ||
                    lowerBefore.endsWith("/completions") ||
                    lowerBefore.endsWith("/messages") ||
                    lowerBefore.endsWith("/responses") ||
                    lowerBefore.endsWith(":generatecontent") ||
                    lowerBefore.endsWith(":streamgeneratecontent")
                if (hasKnownEndpointSuffix || "key=" in clean.substring(queryIdx).lowercase()) {
                    clean = beforeQuery
                }
            }

            clean = clean.trimEnd('/')
            if (clean.isEmpty()) return ""

            // Strip accidental Gemini :generateContent or :streamGenerateContent full path
            val geminiActionRegex = Regex("""/models/[^/]+:(?:stream)?generatecontent$""", RegexOption.IGNORE_CASE)
            clean = clean.replace(geminiActionRegex, "").trimEnd('/')

            // Strip accidental full-endpoint suffixes if pasted by user
            val endpointSuffixes = listOf(
                "/chat/completions",
                "/completions",
                "/messages",
                "/responses",
                "/models"
            )
            var changed = true
            while (changed) {
                changed = false
                val lower = clean.lowercase()
                for (suffix in endpointSuffixes) {
                    if (lower.endsWith(suffix)) {
                        clean = clean.dropLast(suffix.length).trimEnd('/')
                        changed = true
                        break
                    }
                }
            }
            return clean
        }

        fun validateBaseUrl(rawUrl: String): Result<String> {
            val normalized = normalizeBaseUrl(rawUrl)
            if (normalized.isEmpty()) {
                return Result.failure(IllegalArgumentException("Base URL wajib diisi."))
            }
            if (!normalized.startsWith("https://", ignoreCase = true) &&
                !normalized.startsWith("http://", ignoreCase = true)
            ) {
                return Result.failure(
                    IllegalArgumentException("Base URL harus diawali http:// atau https://.")
                )
            }
            return try {
                val uri = URI(normalized)
                val host = uri.host?.trim().orEmpty()
                if (host.isEmpty()) {
                    Result.failure(IllegalArgumentException("Host pada Base URL tidak valid."))
                } else {
                    Result.success(normalized)
                }
            } catch (_: Exception) {
                Result.failure(IllegalArgumentException("Format Base URL tidak valid."))
            }
        }

        fun resolveApiFormat(baseUrl: String, configuredFormat: AiApiFormat): AiApiFormat {
            if (configuredFormat != AiApiFormat.AUTO) return configuredFormat
            val lower = baseUrl.trim().lowercase()
            return when {
                "/openai" in lower -> AiApiFormat.OPENAI_COMPATIBLE
                "anthropic.com" in lower -> AiApiFormat.ANTHROPIC_CLAUDE
                "generativelanguage.googleapis.com" in lower -> AiApiFormat.GEMINI
                "aiplatform.googleapis.com" in lower -> AiApiFormat.GEMINI
                "/v1beta" in lower && "openai" !in lower -> AiApiFormat.GEMINI
                else -> AiApiFormat.OPENAI_COMPATIBLE
            }
        }

        fun maskApiKey(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.isEmpty()) return ""
            return if (clean.length <= 8) {
                "••••••••"
            } else {
                "${clean.take(4)}••••${clean.takeLast(4)}"
            }
        }

        fun pickPreferredModelId(models: List<ImportedAiModel>): String {
            if (models.isEmpty()) return ""
            val preferredPatterns = listOf(
                "gemini-2.5-flash",
                "gemini-2.0-flash",
                "gemini-1.5-flash",
                "gpt-4o-mini",
                "gpt-4.1-mini",
                "claude-sonnet-4",
                "claude-3-5-haiku",
                "claude-3-5-sonnet",
                "flash",
                "mini",
                "sonnet",
                "haiku"
            )
            for (pattern in preferredPatterns) {
                val match = models.firstOrNull {
                    it.id.contains(pattern, ignoreCase = true) &&
                        !it.id.contains("tts", ignoreCase = true) &&
                        !it.id.contains("image", ignoreCase = true) &&
                        !it.id.contains("embedding", ignoreCase = true)
                }
                if (match != null) return match.id
            }
            return models.first().id
        }
    }
}

interface AiConfigStorage {
    fun loadConfig(): AiConfig
    fun loadCustomApiKey(): String
    fun saveEndpointAndKey(baseUrl: String, apiFormat: AiApiFormat, apiKey: String? = null)
    fun saveSelectedModelId(modelId: String)
    fun saveImportedModels(models: List<ImportedAiModel>)
    fun clearCustomApiKey()
}

class AndroidAiConfigStorage(context: Context) : AiConfigStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadConfig(): AiConfig {
        val rawBaseUrl = prefs.getString(KEY_BASE_URL, null)
            ?.let { AiConfig.normalizeBaseUrl(it) }
            ?.ifBlank { AiConfig.DEFAULT_GEMINI_BASE_URL }
            ?: AiConfig.DEFAULT_GEMINI_BASE_URL
        val apiFormat = AiApiFormat.fromKey(prefs.getString(KEY_API_FORMAT, null))
        val selectedModel = prefs.getString(KEY_SELECTED_MODEL_ID, null)
            ?: prefs.getString(LEGACY_KEY_CUSTOM_MODEL_ID, "").orEmpty()
        val rawKey = prefs.getString(KEY_CUSTOM_API_KEY, "").orEmpty().trim()
        val imported = decodeImportedModels(prefs.getString(KEY_IMPORTED_MODELS, "").orEmpty())

        return AiConfig(
            baseUrl = rawBaseUrl,
            apiFormat = apiFormat,
            selectedModelId = selectedModel.trim(),
            importedModels = imported,
            hasCustomApiKey = rawKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(rawKey)
        )
    }

    override fun loadCustomApiKey(): String {
        return prefs.getString(KEY_CUSTOM_API_KEY, "").orEmpty().trim()
    }

    override fun saveEndpointAndKey(baseUrl: String, apiFormat: AiApiFormat, apiKey: String?) {
        val normalizedUrl = AiConfig.normalizeBaseUrl(baseUrl)
            .ifBlank { AiConfig.DEFAULT_GEMINI_BASE_URL }
        prefs.edit {
            putString(KEY_BASE_URL, normalizedUrl)
            putString(KEY_API_FORMAT, apiFormat.key)
            if (apiKey != null) {
                putString(KEY_CUSTOM_API_KEY, apiKey.trim())
            }
        }
    }

    override fun saveSelectedModelId(modelId: String) {
        prefs.edit {
            putString(KEY_SELECTED_MODEL_ID, modelId.trim())
        }
    }

    override fun saveImportedModels(models: List<ImportedAiModel>) {
        prefs.edit {
            putString(KEY_IMPORTED_MODELS, encodeImportedModels(models))
        }
    }

    override fun clearCustomApiKey() {
        prefs.edit {
            remove(KEY_CUSTOM_API_KEY)
            remove(KEY_IMPORTED_MODELS)
        }
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_ai_config"
        private const val KEY_BASE_URL = "ai_base_url"
        private const val KEY_API_FORMAT = "ai_api_format"
        private const val KEY_SELECTED_MODEL_ID = "ai_selected_model_id"
        private const val LEGACY_KEY_CUSTOM_MODEL_ID = "ai_custom_model_id"
        private const val KEY_IMPORTED_MODELS = "ai_imported_models_v1"
        private const val KEY_CUSTOM_API_KEY = "ai_custom_api_key"

        internal fun encodeImportedModels(models: List<ImportedAiModel>): String {
            return models
                .distinctBy { it.id.trim() }
                .filter { it.id.isNotBlank() }
                .joinToString("\n") { model ->
                    val cleanId = model.id.replace("\n", "").replace("\t", " ").trim()
                    val cleanName = model.displayName.replace("\n", "").replace("\t", " ").trim()
                    "$cleanId\t$cleanName"
                }
        }

        internal fun decodeImportedModels(raw: String): List<ImportedAiModel> {
            if (raw.isBlank()) return emptyList()
            return raw.lineSequence()
                .mapNotNull { line ->
                    if (line.isBlank()) return@mapNotNull null
                    val tabIdx = line.indexOf('\t')
                    if (tabIdx < 0) {
                        val id = line.trim()
                        if (id.isEmpty()) null else ImportedAiModel(id = id)
                    } else {
                        val id = line.substring(0, tabIdx).trim()
                        val name = line.substring(tabIdx + 1).trim()
                        if (id.isEmpty()) null else ImportedAiModel(id = id, displayName = name)
                    }
                }
                .distinctBy { it.id }
                .toList()
        }
    }
}

class InMemoryAiConfigStorage(
    initialConfig: AiConfig = AiConfig(),
    initialApiKey: String = ""
) : AiConfigStorage {
    private var config: AiConfig = initialConfig
    private var apiKey: String = initialApiKey.trim()

    override fun loadConfig(): AiConfig {
        return config.copy(
            baseUrl = AiConfig.normalizeBaseUrl(config.baseUrl)
                .ifBlank { AiConfig.DEFAULT_GEMINI_BASE_URL },
            selectedModelId = config.selectedModelId.trim(),
            hasCustomApiKey = apiKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(apiKey)
        )
    }

    override fun loadCustomApiKey(): String = apiKey

    override fun saveEndpointAndKey(baseUrl: String, apiFormat: AiApiFormat, apiKey: String?) {
        val normalizedUrl = AiConfig.normalizeBaseUrl(baseUrl)
            .ifBlank { AiConfig.DEFAULT_GEMINI_BASE_URL }
        if (apiKey != null) {
            this.apiKey = apiKey.trim()
        }
        config = config.copy(
            baseUrl = normalizedUrl,
            apiFormat = apiFormat,
            hasCustomApiKey = this.apiKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(this.apiKey)
        )
    }

    override fun saveSelectedModelId(modelId: String) {
        config = config.copy(selectedModelId = modelId.trim())
    }

    override fun saveImportedModels(models: List<ImportedAiModel>) {
        config = config.copy(
            importedModels = models.distinctBy { it.id.trim() }.filter { it.id.isNotBlank() }
        )
    }

    override fun clearCustomApiKey() {
        this.apiKey = ""
        config = config.copy(
            importedModels = emptyList(),
            hasCustomApiKey = false,
            maskedApiKey = ""
        )
    }
}
