package com.example

import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyNote
import com.example.domain.model.FullBackupData
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderType
import com.example.ui.viewmodel.AppReloadCoordinator
import com.example.ui.viewmodel.AppReloadResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullToRefreshTest {

    @Test
    fun `executeRefresh reloads full data, syncs notifications and widgets, and checks updates silently`() = runTest {
        val baseSnapshot = AllocationEngine.createDefaultSnapshot().copy(
            bufferBalance = 150_000L
        )
        val reminder = ReminderItem(
            id = "rem-refresh-1",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Cicilan Usaha",
            tanggalJatuhTempo = "2026-12-20",
            jam = "09:00",
            nominalTotal = 500_000L
        )
        val note = DailyNote(
            id = "note-1",
            title = "Stok Barang",
            content = "Beli bahan baku besok",
            noteDateIso = "2026-12-12",
            updatedAtMillis = 123_456L
        )
        val fullBackup = FullBackupData(
            snapshot = baseSnapshot,
            reminders = listOf(reminder),
            dailyExpenses = emptyList(),
            expenseCategories = DailyExpenseEngine.defaultCategories(),
            dailyNotes = listOf(note),
            expenseTypes = DailyExpenseEngine.defaultExpenseTypes()
        )

        var loadedResult: AppReloadResult? = null
        var notificationsRefreshedAt: Long? = null
        var syncedWidgetsCount = 0
        var silentUpdateChecked = false

        val result = AppReloadCoordinator.executeRefresh(
            loadFullData = { fullBackup },
            onDataLoaded = { loadedResult = it },
            refreshNotifications = { now -> notificationsRefreshedAt = now },
            syncWidgets = { snap, rems ->
                assertEquals(150_000L, snap.bufferBalance)
                assertEquals(1, rems.size)
                syncedWidgetsCount++
            },
            checkForUpdateSilently = { silentUpdateChecked = true },
            nowMillisProvider = { 5_000L },
            minRefreshDurationMillis = 0L
        )

        assertNotNull(loadedResult)
        assertEquals(1, result.fullData.dailyNotes.size)
        assertEquals(1, result.fullData.reminders.size)
        assertEquals(5_000L, notificationsRefreshedAt)
        assertEquals(1, syncedWidgetsCount)
        assertTrue(silentUpdateChecked)
    }

    @Test
    fun `executeRefresh times out slow update check cleanly without hanging`() = runTest {
        val fullBackup = FullBackupData(
            snapshot = AllocationEngine.createDefaultSnapshot(),
            reminders = emptyList()
        )
        var widgetsSynced = false

        val result = AppReloadCoordinator.executeRefresh(
            loadFullData = { fullBackup },
            onDataLoaded = {},
            refreshNotifications = {},
            syncWidgets = { _, _ -> widgetsSynced = true },
            checkForUpdateSilently = {
                delay(20_000L)
            },
            nowMillisProvider = { 10_000L },
            updateCheckTimeoutMillis = 50L,
            minRefreshDurationMillis = 0L
        )

        assertTrue(widgetsSynced)
        assertEquals(10_000L, result.syncedAtMillis)
    }
}
