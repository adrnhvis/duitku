package com.example.ui.viewmodel

import com.example.domain.AllocationEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.FullBackupData
import com.example.domain.model.ReminderItem
import com.example.domain.model.TargetBreakdown
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

data class AppReloadResult(
    val fullData: FullBackupData,
    val breakdown: TargetBreakdown,
    val syncedAtMillis: Long
)

object AppReloadCoordinator {
    const val DEFAULT_UPDATE_CHECK_TIMEOUT_MS = 6_000L
    const val DEFAULT_MIN_REFRESH_DURATION_MS = 280L

    suspend fun executeRefresh(
        loadFullData: suspend () -> FullBackupData,
        onDataLoaded: (AppReloadResult) -> Unit,
        refreshNotifications: suspend (nowMillis: Long) -> Unit,
        syncWidgets: (AppDataSnapshot, List<ReminderItem>) -> Unit,
        checkForUpdateSilently: suspend () -> Unit,
        nowMillisProvider: () -> Long = { System.currentTimeMillis() },
        updateCheckTimeoutMillis: Long = DEFAULT_UPDATE_CHECK_TIMEOUT_MS,
        minRefreshDurationMillis: Long = DEFAULT_MIN_REFRESH_DURATION_MS
    ): AppReloadResult {
        val startedAt = nowMillisProvider()
        val freshData = loadFullData()
        val breakdown = AllocationEngine.getSortedPositionsWithTargets(
            freshData.snapshot.positions,
            freshData.snapshot.totalTarget
        )
        val syncedAt = nowMillisProvider()
        val result = AppReloadResult(
            fullData = freshData,
            breakdown = breakdown,
            syncedAtMillis = syncedAt
        )
        onDataLoaded(result)

        refreshNotifications(syncedAt)
        syncWidgets(freshData.snapshot, freshData.reminders)

        withTimeoutOrNull(updateCheckTimeoutMillis) {
            checkForUpdateSilently()
        }

        val elapsed = nowMillisProvider() - startedAt
        val remaining = minRefreshDurationMillis - elapsed
        if (remaining > 0L) {
            delay(remaining)
        }
        return result
    }
}
