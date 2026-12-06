package com.example.ai

import android.content.Context

enum class AiConnectionMode(
    val key: String,
    val label: String,
    val description: String
) {
    FIREBASE_DEFAULT(
        key = "firebase_default",
        label = "Bawaan Aplikasi (Firebase AI Logic)",
        description = "Terhubung otomatis via App Check tanpa perlu memasukkan API key"
    ),
    CUSTOM_API_KEY(
        key = "custom_api_key",
        label = "API Key Gemini Sendiri",
        description = "Gunakan kunci Gemini pribadi dan ganti kapan saja sesuai kebutuhan"
    );

    companion object {
        fun fromKey(raw: String?): AiConnectionMode {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: FIREBASE_DEFAULT
        }
    }
}

enum class AiModelPreset(
    val key: String,
    val modelId: String,
    val label: String,
    val description: String,
    val supportsFirebase: Boolean
) {
    AUTO_HYDROGEN(
        key = "auto_hydrogen",
        modelId = "gemini-4-hydrogen",
        label = "Otomatis Seimbang (Gemini 4 Hydrogen)",
        description = "Cerdas & akurat untuk saran maupun struk, otomatis cadangan ke Flash-Lite",
        supportsFirebase = true
    ),
    FLASH_LITE(
        key = "flash_lite",
        modelId = "gemini-3.5-flash-lite",
        label = "Cepat & Hemat (Gemini 3.5 Flash-Lite)",
        description = "Waktu respons paling cepat dan lebih hemat pemakaian kuota",
        supportsFirebase = true
    ),
    FLASH_38(
        key = "flash_38",
        modelId = "gemini-3.8-flash",
        label = "Serbaguna (Gemini 3.8 Flash)",
        description = "Alternatif stabil untuk analisis catatan dan gambar struk",
        supportsFirebase = true
    ),
    CUSTOM_MODEL(
        key = "custom_model",
        modelId = "",
        label = "Model Kustom (Khusus API Key Sendiri)",
        description = "Tentukan nama ID model Gemini sendiri saat memakai API key pribadi",
        supportsFirebase = false
    );

    companion object {
        fun fromKey(raw: String?): AiModelPreset {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: AUTO_HYDROGEN
        }
    }
}

data class AiConfig(
    val connectionMode: AiConnectionMode = AiConnectionMode.FIREBASE_DEFAULT,
    val modelPreset: AiModelPreset = AiModelPreset.AUTO_HYDROGEN,
    val customModelId: String = "",
    val hasCustomApiKey: Boolean = false,
    val maskedApiKey: String = ""
) {
    fun resolvedModelId(): String {
        return if (connectionMode == AiConnectionMode.CUSTOM_API_KEY &&
            modelPreset == AiModelPreset.CUSTOM_MODEL
        ) {
            customModelId.trim().ifEmpty { AiModelPreset.FLASH_LITE.modelId }
        } else if (!modelPreset.supportsFirebase && connectionMode == AiConnectionMode.FIREBASE_DEFAULT) {
            AiModelPreset.AUTO_HYDROGEN.modelId
        } else {
            modelPreset.modelId.ifEmpty { AiModelPreset.AUTO_HYDROGEN.modelId }
        }
    }

    fun summaryBadgeLabel(): String {
        val sourceShort = if (connectionMode == AiConnectionMode.CUSTOM_API_KEY) {
            if (hasCustomApiKey) "Key Sendiri" else "Key Belum Diisi"
        } else {
            "Bawaan Firebase"
        }
        return "$sourceShort • ${resolvedModelId()}"
    }

    companion object {
        fun maskApiKey(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.isEmpty()) return ""
            return if (clean.length <= 8) {
                "••••••••"
            } else {
                "${clean.take(4)}••••${clean.takeLast(4)}"
            }
        }
    }
}

interface AiConfigStorage {
    fun loadConfig(): AiConfig
    fun loadCustomApiKey(): String
    fun saveConnectionMode(mode: AiConnectionMode)
    fun saveModelSelection(preset: AiModelPreset, customModelId: String = "")
    fun saveCustomApiKey(apiKey: String)
    fun clearCustomApiKey()
}

class AndroidAiConfigStorage(context: Context) : AiConfigStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadConfig(): AiConfig {
        val mode = AiConnectionMode.fromKey(prefs.getString(KEY_CONNECTION_MODE, null))
        var preset = AiModelPreset.fromKey(prefs.getString(KEY_MODEL_PRESET, null))
        val customModel = prefs.getString(KEY_CUSTOM_MODEL_ID, "").orEmpty().trim()
        val rawKey = prefs.getString(KEY_CUSTOM_API_KEY, "").orEmpty().trim()
        if (mode == AiConnectionMode.FIREBASE_DEFAULT && !preset.supportsFirebase) {
            preset = AiModelPreset.AUTO_HYDROGEN
        }
        return AiConfig(
            connectionMode = mode,
            modelPreset = preset,
            customModelId = customModel,
            hasCustomApiKey = rawKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(rawKey)
        )
    }

    override fun loadCustomApiKey(): String {
        return prefs.getString(KEY_CUSTOM_API_KEY, "").orEmpty().trim()
    }

    override fun saveConnectionMode(mode: AiConnectionMode) {
        prefs.edit().putString(KEY_CONNECTION_MODE, mode.key).apply()
    }

    override fun saveModelSelection(preset: AiModelPreset, customModelId: String) {
        prefs.edit()
            .putString(KEY_MODEL_PRESET, preset.key)
            .putString(KEY_CUSTOM_MODEL_ID, customModelId.trim())
            .apply()
    }

    override fun saveCustomApiKey(apiKey: String) {
        val clean = apiKey.trim()
        prefs.edit()
            .putString(KEY_CUSTOM_API_KEY, clean)
            .apply()
    }

    override fun clearCustomApiKey() {
        prefs.edit()
            .remove(KEY_CUSTOM_API_KEY)
            .putString(KEY_CONNECTION_MODE, AiConnectionMode.FIREBASE_DEFAULT.key)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_ai_config"
        private const val KEY_CONNECTION_MODE = "ai_connection_mode"
        private const val KEY_MODEL_PRESET = "ai_model_preset"
        private const val KEY_CUSTOM_MODEL_ID = "ai_custom_model_id"
        private const val KEY_CUSTOM_API_KEY = "ai_custom_api_key"
    }
}

class InMemoryAiConfigStorage(
    initialConfig: AiConfig = AiConfig(),
    initialApiKey: String = ""
) : AiConfigStorage {
    private var config: AiConfig = initialConfig
    private var apiKey: String = initialApiKey.trim()

    override fun loadConfig(): AiConfig {
        val effectivePreset = if (config.connectionMode == AiConnectionMode.FIREBASE_DEFAULT &&
            !config.modelPreset.supportsFirebase
        ) {
            AiModelPreset.AUTO_HYDROGEN
        } else {
            config.modelPreset
        }
        return config.copy(
            modelPreset = effectivePreset,
            hasCustomApiKey = apiKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(apiKey)
        )
    }

    override fun loadCustomApiKey(): String = apiKey

    override fun saveConnectionMode(mode: AiConnectionMode) {
        config = config.copy(connectionMode = mode)
    }

    override fun saveModelSelection(preset: AiModelPreset, customModelId: String) {
        config = config.copy(
            modelPreset = preset,
            customModelId = customModelId.trim()
        )
    }

    override fun saveCustomApiKey(apiKey: String) {
        this.apiKey = apiKey.trim()
        config = config.copy(
            hasCustomApiKey = this.apiKey.isNotEmpty(),
            maskedApiKey = AiConfig.maskApiKey(this.apiKey)
        )
    }

    override fun clearCustomApiKey() {
        this.apiKey = ""
        config = config.copy(
            connectionMode = AiConnectionMode.FIREBASE_DEFAULT,
            hasCustomApiKey = false,
            maskedApiKey = ""
        )
    }
}
