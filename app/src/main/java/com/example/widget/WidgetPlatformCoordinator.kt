package com.example.widget

import android.content.Context

data class WidgetSettingsUiState(
    val isBalanceHidden: Boolean = false,
    val themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val mainSummaryStyle: WidgetMainSummaryStyle = WidgetMainSummaryStyle.DAILY_TARGET,
    val installedCounts: Map<WidgetVariant, Int> = emptyMap(),
    val isPinSupported: Boolean = false
)

interface WidgetPlatformCoordinator {
    fun readSettings(): WidgetSettingsUiState
    fun setBalanceHidden(hidden: Boolean)
    fun setThemeMode(mode: WidgetThemeMode)
    fun setMainSummaryStyle(style: WidgetMainSummaryStyle)
    fun refreshAllWidgets()
    fun requestPinWidget(variant: WidgetVariant): Boolean
}

class NoOpWidgetPlatformCoordinator : WidgetPlatformCoordinator {
    private var state = WidgetSettingsUiState()

    override fun readSettings(): WidgetSettingsUiState = state

    override fun setBalanceHidden(hidden: Boolean) {
        state = state.copy(isBalanceHidden = hidden)
    }

    override fun setThemeMode(mode: WidgetThemeMode) {
        state = state.copy(themeMode = mode)
    }

    override fun setMainSummaryStyle(style: WidgetMainSummaryStyle) {
        state = state.copy(mainSummaryStyle = style)
    }

    override fun refreshAllWidgets() = Unit

    override fun requestPinWidget(variant: WidgetVariant): Boolean = false
}

class AndroidWidgetPlatformCoordinator(
    context: Context
) : WidgetPlatformCoordinator {
    private val appContext = context.applicationContext

    override fun readSettings(): WidgetSettingsUiState {
        return WidgetSettingsUiState(
            isBalanceHidden = WidgetSnapshotCache.isBalanceHidden(appContext),
            themeMode = WidgetSnapshotCache.readThemeMode(appContext),
            mainSummaryStyle = WidgetSnapshotCache.readMainSummaryStyle(appContext),
            installedCounts = AturDuitWidgetPinHelper.getInstalledCounts(appContext),
            isPinSupported = AturDuitWidgetPinHelper.isPinSupported(appContext)
        )
    }

    override fun setBalanceHidden(hidden: Boolean) {
        WidgetSnapshotCache.setBalanceHidden(appContext, hidden)
    }

    override fun setThemeMode(mode: WidgetThemeMode) {
        WidgetSnapshotCache.setWidgetThemeMode(appContext, mode)
    }

    override fun setMainSummaryStyle(style: WidgetMainSummaryStyle) {
        WidgetSnapshotCache.setMainSummaryStyle(appContext, style)
    }

    override fun refreshAllWidgets() {
        WidgetSnapshotCache.notifyAllWidgets(appContext)
    }

    override fun requestPinWidget(variant: WidgetVariant): Boolean {
        return AturDuitWidgetPinHelper.requestPinWidget(appContext, variant)
    }
}
