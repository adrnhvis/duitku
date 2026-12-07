package com.example.ui.theme

import android.content.Context
import androidx.core.content.edit

enum class ThemeMode(
    val key: String,
    val label: String,
    val description: String
) {
    SYSTEM(
        key = "system",
        label = "Ikuti Sistem",
        description = "Menyesuaikan tema perangkat secara otomatis"
    ),
    LIGHT(
        key = "light",
        label = "Mode Terang (Putih)",
        description = "Selalu tampilkan latar putih bersih yang terang dan rapi"
    ),
    DARK(
        key = "dark",
        label = "Mode Gelap",
        description = "Selalu tampilkan tema gelap obsidian yang nyaman di malam hari"
    );

    companion object {
        fun fromKey(raw: String?): ThemeMode {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: SYSTEM
        }
    }
}

interface ThemePreferenceStorage {
    fun loadThemeMode(): ThemeMode
    fun saveThemeMode(mode: ThemeMode)
}

class AndroidThemePreferenceStorage(context: Context) : ThemePreferenceStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadThemeMode(): ThemeMode {
        return ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.key))
    }

    override fun saveThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.key) }
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_ui_prefs"
        private const val KEY_THEME_MODE = "app_theme_mode"
    }
}

class InMemoryThemePreferenceStorage(
    initialMode: ThemeMode = ThemeMode.SYSTEM
) : ThemePreferenceStorage {
    private var currentMode: ThemeMode = initialMode

    override fun loadThemeMode(): ThemeMode = currentMode

    override fun saveThemeMode(mode: ThemeMode) {
        currentMode = mode
    }
}
