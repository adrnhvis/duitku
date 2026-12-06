package com.example

import com.example.ui.theme.InMemoryThemePreferenceStorage
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveIsDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferenceTest {

    @Test
    fun `ThemeMode fromKey maps known keys and falls back to SYSTEM`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey(" LIGHT "))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("Dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("unknown"))
    }

    @Test
    fun `resolveIsDarkTheme respects explicit overrides and system setting`() {
        assertFalse(resolveIsDarkTheme(ThemeMode.SYSTEM, isSystemDark = false))
        assertTrue(resolveIsDarkTheme(ThemeMode.SYSTEM, isSystemDark = true))

        assertFalse(resolveIsDarkTheme(ThemeMode.LIGHT, isSystemDark = false))
        assertFalse(resolveIsDarkTheme(ThemeMode.LIGHT, isSystemDark = true))

        assertTrue(resolveIsDarkTheme(ThemeMode.DARK, isSystemDark = false))
        assertTrue(resolveIsDarkTheme(ThemeMode.DARK, isSystemDark = true))
    }

    @Test
    fun `InMemoryThemePreferenceStorage defaults to SYSTEM and persists updates`() {
        val storage = InMemoryThemePreferenceStorage()
        assertEquals(ThemeMode.SYSTEM, storage.loadThemeMode())

        storage.saveThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, storage.loadThemeMode())

        storage.saveThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, storage.loadThemeMode())
    }
}
