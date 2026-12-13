package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import com.example.ai.AiApiFormat
import com.example.ai.AiConfig
import com.example.ai.AiConfigStorage
import com.example.ai.AiErrorFormatter
import com.example.ai.AiExpenseDraftItem
import com.example.ai.AiQuickExpenseProvider
import com.example.ai.FinancialAdviceProvider
import com.example.ai.FirebaseAiQuickExpenseService
import com.example.ai.FirebaseFinancialAdviceService
import com.example.ai.GeminiRestClient
import com.example.ai.InMemoryAiConfigStorage
import com.example.BuildConfig
import com.example.data.repository.AturDuitRepository
import com.example.data.repository.ConfirmedAiExpenseInput
import com.example.domain.AllocationEngine
import com.example.domain.AppUpdateEngine
import com.example.domain.BalanceTransferEngine
import com.example.domain.ReleaseApkAsset
import com.example.domain.CashflowCalendarEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.DailyNoteEngine
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.ReminderEngine
import com.example.domain.ReportAnalyticsAndSearchEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BalanceTransferRecord
import com.example.domain.model.BudgetPosition
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyNote
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.FiredReminderAlert
import com.example.domain.model.GlobalSearchKind
import com.example.domain.model.GlobalSearchResult
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.TargetBreakdown
import com.example.notification.NotificationPermissionStatus
import com.example.notification.NotificationService
import com.example.security.AppLockService
import com.example.security.AppLockState
import com.example.security.AutoLockTimeout
import com.example.security.LockAuthMode
import com.example.security.PinVerifyOutcome
import com.example.ui.components.AiAdviceUiState
import com.example.ui.theme.InMemoryThemePreferenceStorage
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferenceStorage
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateConfig
import com.example.update.AppUpdateConflictState
import com.example.update.AppUpdateDownloadState
import com.example.update.AppUpdateDownloader
import com.example.update.AppUpdateInstallBus
import com.example.update.AppUpdateInstallEvent
import com.example.update.AppUpdateIntegrityVerifier
import com.example.update.AppUpdatePersistenceHelper
import com.example.update.AppUpdateStatus
import com.example.update.AppUpdateStorage
import com.example.update.GitHubAppUpdateChecker
import com.example.update.InMemoryAppUpdateStorage
import com.example.update.NoOpAppUpdateDownloader
import com.example.widget.AturDuitWidgetSupport
import com.example.widget.NoOpWidgetPlatformCoordinator
import com.example.widget.WidgetMainSummaryStyle
import com.example.widget.WidgetPinSuccessBus
import com.example.widget.WidgetPlatformCoordinator
import com.example.widget.WidgetSettingsBus
import com.example.widget.WidgetSettingsUiState
import com.example.widget.WidgetThemeMode
import com.example.widget.WidgetVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    Home("Beranda"),
    Positions("Pos"),
    Expenses("Pengeluaran"),
    Tasks("Tugas"),
    Reports("Laporan")
}

enum class ReportSegment(val label: String) {
    History("Riwayat"),
    Summary("Ringkasan")
}

enum class SettingsSection(val title: String) {
    Appearance("Tampilan"),
    AiConfig("Konfigurasi AI"),
    Finance("Keuangan"),
    Categories("Kategori Pengeluaran"),
    Notifications("Notifikasi"),
    Widgets("Widget Layar Utama"),
    Security("Keamanan"),
    Backup("Cadangan Data"),
    AppUpdate("Pembaruan Aplikasi"),
    Advanced("Lanjutan")
}

sealed interface AppDestination {
    data class MainTab(val tab: AppTab) : AppDestination
    data object DebtsReceivables : AppDestination
    data object DailyNotes : AppDestination
    data object GlobalSearch : AppDestination
    data object QuickExpenseAi : AppDestination
    data object AppGuide : AppDestination
    data class Settings(val section: SettingsSection) : AppDestination

    val headerTitle: String
        get() = when (this) {
            is MainTab -> tab.label
            DebtsReceivables -> "Hutang & Piutang"
            DailyNotes -> "Catatan Harian"
            GlobalSearch -> "Cari Semua Data"
            QuickExpenseAi -> "Input Cepat AI"
            AppGuide -> "Panduan Penggunaan"
            is Settings -> section.title
        }

    val isSecondaryScreen: Boolean
        get() = this !is MainTab
}

sealed interface AiQuickExpenseState {
    data object Idle : AiQuickExpenseState
    data object Analyzing : AiQuickExpenseState
    data class ReviewReady(
        val summaryNote: String,
        val drafts: List<AiExpenseDraftItem>,
        val usedImage: Boolean
    ) : AiQuickExpenseState
    data class Error(
        val message: String,
        val technicalDetail: String? = null
    ) : AiQuickExpenseState
}

sealed interface AiModelImportState {
    data object Idle : AiModelImportState
    data object Loading : AiModelImportState
    data class Success(val importedCount: Int) : AiModelImportState
    data class Error(
        val message: String,
        val technicalDetail: String? = null
    ) : AiModelImportState
}

sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Testing : AiConnectionTestState
    data class Success(
        val modelId: String,
        val formatLabel: String,
        val latencyMs: Long,
        val replyPreview: String
    ) : AiConnectionTestState
    data class Error(
        val message: String,
        val technicalDetail: String? = null
    ) : AiConnectionTestState
}

data class BuiltInTestCaseResult(
    val amount: Long,
    val result: AllocationResult
)

data class AturDuitUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val currentDestination: AppDestination = AppDestination.MainTab(AppTab.Home),
    val navigationHistory: List<AppDestination> = emptyList(),
    val isSidebarOpen: Boolean = false,
    val activeTab: AppTab = AppTab.Home,
    val selectedReportSegment: ReportSegment = ReportSegment.History,
    val snapshot: AppDataSnapshot = AllocationEngine.createDefaultSnapshot(),
    val breakdown: TargetBreakdown = AllocationEngine.getSortedPositionsWithTargets(
        AllocationEngine.createDefaultSnapshot().positions,
        AllocationEngine.createDefaultSnapshot().totalTarget
    ),
    val selectedDateIso: String = AllocationEngine.todayIso(),
    val incomeInput: String = "",
    val lastAllocationResult: AllocationResult? = null,
    val lastAllocationDateIso: String? = null,
    val pendingAllocationScroll: Boolean = false,
    val selectedMonthIso: String = AllocationEngine.currentMonthIso(),
    val selectedWeekStartIso: String = AllocationEngine.weekRangeForDate(AllocationEngine.todayIso()).first,
    val reportPeriodMode: ReportPeriodMode = ReportPeriodMode.MONTH,
    val builtInTestResults: List<BuiltInTestCaseResult> = emptyList(),
    // Isolated Reminder & Notification State
    val reminders: List<ReminderItem> = emptyList(),
    val reminderFilterType: ReminderType? = null,
    val selectedDebtType: ReminderType = ReminderType.HUTANG_SAYA,
    val debtSearchQuery: String = "",
    val debtSelectedPerson: String? = null,
    val reminderCheckNowMillis: Long = System.currentTimeMillis(),
    val activeBannerAlert: FiredReminderAlert? = null,
    val missedRemindersOnLaunch: List<FiredReminderAlert> = emptyList(),
    val notificationPermissionStatus: NotificationPermissionStatus = NotificationPermissionStatus.DENIED,
    val exactAlarmGranted: Boolean = true,
    val isExactAlarmSettingSupported: Boolean = false,
    val scheduledNotificationCount: Int = 0,
    // Isolated App Lock State (never exported)
    val appLockState: AppLockState = AppLockState(),
    val lockErrorMessage: String? = null,
    val lockoutRemainingSeconds: Int = 0,
    val lockSessionId: Long = if (appLockState.isLocked) 1L else 0L,
    val lockAuthMode: LockAuthMode = if (appLockState.isLocked && appLockState.canUseBiometricUnlock) {
        LockAuthMode.BIOMETRIC_FIRST
    } else {
        LockAuthMode.PIN_FALLBACK
    },
    val hasAutoPromptedBiometricForSession: Boolean = false,
    // Catatan Pengeluaran Harian & Kategori (murni catatan)
    val dailyExpenses: List<DailyExpenseRecord> = emptyList(),
    val expenseCategories: List<ExpenseCategory> = DailyExpenseEngine.defaultCategories(),
    val expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes(),
    val selectedExpenseMonthIso: String = AllocationEngine.currentMonthIso(),
    val expenseTypeFilter: String? = null,
    val expenseSourceFilterId: String? = null,
    val expenseCategoryFilterId: String? = null,
    // AI Personalized Financial Advice
    val aiAdviceState: AiAdviceUiState = AiAdviceUiState.Idle,
    // AI Quick Expense (Natural Text / Receipt Photo)
    val aiQuickExpenseInputText: String = "",
    val aiQuickExpenseImageUri: String? = null,
    val aiQuickExpenseState: AiQuickExpenseState = AiQuickExpenseState.Idle,
    // Catatan Harian (Notepad Lokal Offline)
    val dailyNotes: List<DailyNote> = emptyList(),
    val noteSearchQuery: String = "",
    val selectedNoteCategoryFilter: NoteCategory? = null,
    // Transaksi Berulang & Tutup Kas Harian (Rilis 2 Offline)
    val recurringTemplates: List<RecurringTemplate> = emptyList(),
    val dailyCashCloses: List<DailyCashCloseRecord> = emptyList(),
    val activeCashCloseDateIso: String? = null,
    // Pencarian Global Lintas Data (Rilis 3 Offline)
    val globalSearchQuery: String = "",
    val globalSearchKindFilter: GlobalSearchKind? = null,
    // Preferensi Tema Aplikasi (Ikuti Sistem / Terang / Gelap)
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // Konfigurasi Koneksi, Base URL, API Key, Import Model, & Tes Koneksi AI
    val aiConfig: AiConfig = AiConfig(),
    val aiModelImportState: AiModelImportState = AiModelImportState.Idle,
    val aiConnectionTestState: AiConnectionTestState = AiConnectionTestState.Idle,
    // Pembaruan Aplikasi via GitHub Releases (adrnhvis/duitku)
    val appUpdateConfig: AppUpdateConfig = AppUpdateConfig(),
    val appUpdateStatus: AppUpdateStatus = AppUpdateStatus.Idle,
    val appUpdateDownloadState: AppUpdateDownloadState = AppUpdateDownloadState.Idle,
    val appUpdateConflict: AppUpdateConflictState? = null,
    // v2.0: Pindah Saldo antar Pos, Kalender Arus Kas & Widget Shortcut
    val balanceTransfers: List<BalanceTransferRecord> = emptyList(),
    val selectedCalendarMonthIso: String = CashflowCalendarEngine.currentMonthIso(),
    val selectedCalendarDateIso: String = AllocationEngine.todayIso(),
    val quickExpenseTriggerToken: Long = 0L,
    val quickNoteTriggerToken: Long = 0L,
    val widgetSettings: WidgetSettingsUiState = WidgetSettingsUiState(),
    // Penanda transaksi mutasi data sedang berjalan (mencegah eksekusi ganda)
    val isProcessingTransaction: Boolean = false
) {
    val hasActiveUpdateBanner: Boolean
        get() = appUpdateStatus is AppUpdateStatus.UpdateAvailable && !appUpdateStatus.isDismissed

    val hasAvailableUpdateDot: Boolean
        get() = appUpdateStatus is AppUpdateStatus.UpdateAvailable
    val isSecondaryScreen: Boolean
        get() = currentDestination.isSecondaryScreen

    val canHandleBackNavigation: Boolean
        get() = isSidebarOpen || navigationHistory.isNotEmpty() || currentDestination != AppDestination.MainTab(AppTab.Home)
    val activeReportDateRange: ReportDateRange
        get() = AllocationEngine.resolveReportDateRange(
            mode = reportPeriodMode,
            weekStartIso = selectedWeekStartIso,
            monthIso = selectedMonthIso
        )

    val shortfallPositions: List<BudgetPosition>
        get() = snapshot.positions
            .filter { it.shortfall > 0L }
            .sortedBy { it.priority }

    val totalShortfall: Long
        get() = snapshot.positions.sumOf { it.shortfall }
}

sealed interface UiMessageEvent {
    data class ShowMessage(val message: String) : UiMessageEvent
    data class ShowUndoExpenseSaved(
        val expenseId: String,
        val message: String = "Tersimpan"
    ) : UiMessageEvent
}

private const val AI_TAG = "AturDuitAiAdvice"

class AturDuitViewModel(
    private val repository: AturDuitRepository,
    val notificationService: NotificationService,
    private val appLockService: AppLockService,
    private val aiConfigStorage: AiConfigStorage = InMemoryAiConfigStorage(),
    private val financialAdviceProvider: FinancialAdviceProvider = FirebaseFinancialAdviceService(aiConfigStorage),
    private val aiQuickExpenseProvider: AiQuickExpenseProvider = FirebaseAiQuickExpenseService(aiConfigStorage),
    private val themePreferenceStorage: ThemePreferenceStorage = InMemoryThemePreferenceStorage(),
    private val appUpdateStorage: AppUpdateStorage = InMemoryAppUpdateStorage(),
    private val appUpdateChecker: AppUpdateChecker = GitHubAppUpdateChecker(),
    private val appUpdateDownloader: AppUpdateDownloader = NoOpAppUpdateDownloader(),
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val preferDebugApkProvider: () -> Boolean = { false },
    private val apkFileValidator: (path: String, expectedSizeBytes: Long) -> Boolean = { path, expectedSize ->
        val file = File(path)
        file.isFile && file.length() > 0L && (expectedSize <= 0L || file.length() == expectedSize)
    },
    private val apkSha256Computer: (path: String) -> String? = { path ->
        AppUpdateIntegrityVerifier.computeFileSha256Hex(path)
    },
    private val onSnapshotSynced: (AppDataSnapshot) -> Unit = {},
    private val onRemindersSynced: (List<ReminderItem>) -> Unit = {},
    private val onNotesSynced: (List<DailyNote>) -> Unit = {},
    private val widgetCoordinator: WidgetPlatformCoordinator = NoOpWidgetPlatformCoordinator(),
    private val minRefreshDurationMillis: Long = 280L
) : ViewModel() {

    private val initialLockState = appLockService.loadInitialState()
    private val initialUpdateConfigRaw = appUpdateStorage.loadConfig().let { cfg ->
        if (cfg.repoSlug == AppUpdateEngine.DEFAULT_REPO_SLUG) {
            cfg
        } else {
            cfg.copy(repoSlug = AppUpdateEngine.DEFAULT_REPO_SLUG)
        }
    }
    private val initialRestoredUpdate = AppUpdatePersistenceHelper.resolveStartupState(
        config = initialUpdateConfigRaw,
        currentVersion = currentVersionProvider().ifBlank { "1.0" },
        fileValidator = apkFileValidator
    ).also { restored ->
        if (restored.configChanged) {
            restored.staleFilePathToDelete?.let { stalePath ->
                runCatching { File(stalePath).delete() }
            }
            appUpdateStorage.saveConfig(restored.config)
        }
    }

    private val _uiState = MutableStateFlow(
        AturDuitUiState(
            notificationPermissionStatus = notificationService.permissionStatus.value,
            exactAlarmGranted = notificationService.exactAlarmGranted.value,
            isExactAlarmSettingSupported = notificationService.isExactAlarmSettingSupported,
            appLockState = initialLockState,
            lockoutRemainingSeconds = appLockService.remainingLockoutSeconds(),
            lockSessionId = if (initialLockState.isLocked) 1L else 0L,
            lockAuthMode = if (initialLockState.isLocked && initialLockState.canUseBiometricUnlock) {
                LockAuthMode.BIOMETRIC_FIRST
            } else {
                LockAuthMode.PIN_FALLBACK
            },
            themeMode = themePreferenceStorage.loadThemeMode(),
            aiConfig = aiConfigStorage.loadConfig(),
            appUpdateConfig = initialRestoredUpdate.config,
            appUpdateStatus = initialRestoredUpdate.status,
            appUpdateDownloadState = initialRestoredUpdate.downloadState,
            widgetSettings = widgetCoordinator.readSettings()
        )
    )
    val uiState: StateFlow<AturDuitUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiMessageEvent>()
    val events: SharedFlow<UiMessageEvent> = _events.asSharedFlow()

    private var backgroundedAtMillis: Long = 0L
    private var lastUserInteractionMillis: Long = System.currentTimeMillis()
    private var pendingLockedBannerAlert: FiredReminderAlert? = null
    private var pendingWidgetLaunchAction: String? = null
    private var pendingNotificationReminderTypeKey: String? = null
    private val transactionLock = Any()
    private var transactionInFlight: Boolean = false
    private var appUpdateDownloadJob: Job? = null
    private var reloadJob: Job? = null

    private fun launchSingleFlightTransaction(block: suspend () -> Unit) {
        val acquired = synchronized(transactionLock) {
            if (transactionInFlight) {
                false
            } else {
                transactionInFlight = true
                true
            }
        }
        if (!acquired) return
        _uiState.update { it.copy(isProcessingTransaction = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                synchronized(transactionLock) {
                    transactionInFlight = false
                }
                _uiState.update { it.copy(isProcessingTransaction = false) }
            }
        }
    }

    init {
        viewModelScope.launch {
            AppUpdateInstallBus.events.collect { installEvent ->
                handleAppUpdateInstallEvent(installEvent)
            }
        }

        viewModelScope.launch {
            WidgetSettingsBus.events.collect {
                refreshWidgetSettings()
            }
        }

        viewModelScope.launch {
            WidgetPinSuccessBus.events.collect { widgetTitle ->
                refreshWidgetSettings()
                emitMessage("$widgetTitle berhasil ditambahkan ke layar utama.")
            }
        }

        viewModelScope.launch {
            repository.ensureInitialized()
            checkMissedRemindersOnStartup()
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
            notificationService.startPolling(viewModelScope)
            val updateCfg = _uiState.value.appUpdateConfig
            if (updateCfg.autoCheckEnabled) {
                checkForAppUpdate(silent = true)
            }
        }

        // Loop 1 detik untuk hitung mundur jeda salah PIN 30 detik & auto-lock ketidakaktifan
        viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                val remainingCooldown = appLockService.remainingLockoutSeconds(now)
                val currentState = _uiState.value
                val lockState = currentState.appLockState

                // Cek kunci otomatis jika pengguna tidak aktif selama durasi terpilih (1/5/15 menit)
                val shouldIdleLock = lockState.isEnabled &&
                    !lockState.isLocked &&
                    lockState.autoLockTimeout != AutoLockTimeout.ALWAYS &&
                    (now - lastUserInteractionMillis) >= lockState.autoLockTimeout.durationMillis

                if (remainingCooldown != currentState.lockoutRemainingSeconds || shouldIdleLock) {
                    _uiState.update { state ->
                        val nextLockState = if (shouldIdleLock) {
                            state.appLockState.copy(isLocked = true)
                        } else {
                            state.appLockState
                        }
                        val becameLocked = shouldIdleLock && !state.appLockState.isLocked
                        state.copy(
                            lockoutRemainingSeconds = remainingCooldown,
                            appLockState = nextLockState,
                            isSidebarOpen = if (nextLockState.isLocked) false else state.isSidebarOpen,
                            lockSessionId = if (becameLocked) state.lockSessionId + 1L else state.lockSessionId,
                            lockAuthMode = if (becameLocked) {
                                if (nextLockState.canUseBiometricUnlock) LockAuthMode.BIOMETRIC_FIRST else LockAuthMode.PIN_FALLBACK
                            } else {
                                state.lockAuthMode
                            },
                            hasAutoPromptedBiometricForSession = if (becameLocked) false else state.hasAutoPromptedBiometricForSession,
                            lockErrorMessage = when {
                                becameLocked -> null
                                remainingCooldown == 0 && currentState.lockoutRemainingSeconds > 0 -> null
                                else -> state.lockErrorMessage
                            }
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.snapshotFlow.collect { snapshot ->
                val breakdown = AllocationEngine.getSortedPositionsWithTargets(
                    snapshot.positions,
                    snapshot.totalTarget
                )
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        snapshot = snapshot,
                        breakdown = breakdown
                    )
                }
                onSnapshotSynced(snapshot)
            }
        }

        viewModelScope.launch {
            repository.balanceTransfersFlow.collect { transfers ->
                _uiState.update { state ->
                    state.copy(balanceTransfers = transfers)
                }
            }
        }

        viewModelScope.launch {
            repository.remindersFlow.collect { reminders ->
                _uiState.update { state ->
                    state.copy(reminders = reminders)
                }
                onRemindersSynced(reminders)
            }
        }

        viewModelScope.launch {
            repository.dailyExpensesFlow.collect { dailyExpenses ->
                _uiState.update { state ->
                    state.copy(dailyExpenses = dailyExpenses)
                }
            }
        }

        viewModelScope.launch {
            repository.expenseCategoriesFlow.collect { categories ->
                _uiState.update { state ->
                    state.copy(expenseCategories = categories)
                }
            }
        }

        viewModelScope.launch {
            repository.expenseTypesFlow.collect { types ->
                _uiState.update { state ->
                    state.copy(expenseTypes = types)
                }
            }
        }

        viewModelScope.launch {
            repository.dailyNotesFlow.collect { notes ->
                _uiState.update { state ->
                    state.copy(dailyNotes = notes)
                }
                onNotesSynced(notes)
            }
        }

        viewModelScope.launch {
            repository.recurringTemplatesFlow.collect { templates ->
                _uiState.update { state ->
                    state.copy(recurringTemplates = templates)
                }
            }
        }

        viewModelScope.launch {
            repository.dailyCashClosesFlow.collect { closes ->
                _uiState.update { state ->
                    state.copy(dailyCashCloses = closes)
                }
            }
        }

        viewModelScope.launch {
            notificationService.permissionStatus.collect { status ->
                _uiState.update { it.copy(notificationPermissionStatus = status) }
            }
        }

        viewModelScope.launch {
            notificationService.exactAlarmGranted.collect { granted ->
                _uiState.update { it.copy(exactAlarmGranted = granted) }
            }
        }

        viewModelScope.launch {
            notificationService.scheduledCount.collect { count ->
                _uiState.update { it.copy(scheduledNotificationCount = count) }
            }
        }

        viewModelScope.launch {
            notificationService.bannerAlerts.collect { alert ->
                _uiState.update { state ->
                    if (state.appLockState.isLocked) {
                        pendingLockedBannerAlert = alert
                        state.copy(reminderCheckNowMillis = System.currentTimeMillis())
                    } else {
                        state.copy(
                            activeBannerAlert = alert,
                            reminderCheckNowMillis = System.currentTimeMillis()
                        )
                    }
                }
            }
        }
    }

    private suspend fun checkMissedRemindersOnStartup() {
        val now = System.currentTimeMillis()
        val storedLastCheck = repository.getLastReminderCheckMillis()
        val reminders = repository.getRemindersOnce()

        if (storedLastCheck > 0L && now > storedLastCheck) {
            val missed = ReminderEngine.findTriggeredAlerts(
                reminders = reminders,
                windowStartMillis = storedLastCheck,
                windowEndMillis = now
            )
            if (missed.isNotEmpty()) {
                notificationService.markAlertsAsSent(missed)
                _uiState.update {
                    it.copy(
                        missedRemindersOnLaunch = missed,
                        reminderCheckNowMillis = now
                    )
                }
            }
        }
        repository.updateLastReminderCheckMillis(now)
    }

    fun reloadAppData() {
        onUserInteraction()
        val current = _uiState.value
        if (current.isRefreshing || current.appLockState.isLocked) return

        _uiState.update { it.copy(isRefreshing = true) }
        reloadJob = viewModelScope.launch {
            try {
                AppReloadCoordinator.executeRefresh(
                    loadFullData = {
                        repository.ensureInitialized()
                        repository.loadFullDataOnce()
                    },
                    onDataLoaded = { result ->
                        val freshData = result.fullData
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                snapshot = freshData.snapshot,
                                breakdown = result.breakdown,
                                reminders = freshData.reminders,
                                dailyExpenses = freshData.dailyExpenses,
                                expenseCategories = freshData.expenseCategories,
                                expenseTypes = freshData.expenseTypes,
                                dailyNotes = freshData.dailyNotes,
                                recurringTemplates = freshData.recurringTemplates,
                                dailyCashCloses = freshData.dailyCashCloses,
                                balanceTransfers = freshData.balanceTransfers,
                                reminderCheckNowMillis = result.syncedAtMillis
                            )
                        }
                    },
                    refreshNotifications = { now ->
                        notificationService.refreshPermissionStatus()
                        notificationService.rescheduleAll()
                        notificationService.checkDueSchedules(now)
                    },
                    syncWidgets = { snapshot, reminders ->
                        onSnapshotSynced(snapshot)
                        onRemindersSynced(reminders)
                        onNotesSynced(_uiState.value.dailyNotes)
                        widgetCoordinator.refreshAllWidgets()
                        refreshWidgetSettings()
                    },
                    checkForUpdateSilently = {
                        if (_uiState.value.appUpdateStatus !is AppUpdateStatus.Checking) {
                            performAppUpdateCheck(silent = true)
                        }
                    },
                    minRefreshDurationMillis = minRefreshDurationMillis
                )
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun openSidebar() {
        onUserInteraction()
        if (_uiState.value.appLockState.isLocked) return
        _uiState.update { it.copy(isSidebarOpen = true) }
    }

    fun closeSidebar() {
        onUserInteraction()
        _uiState.update { it.copy(isSidebarOpen = false) }
    }

    fun selectTab(tab: AppTab) {
        onUserInteraction()
        val now = System.currentTimeMillis()
        val target = AppDestination.MainTab(tab)
        _uiState.update { state ->
            val updatedHistory = when {
                state.currentDestination == target -> state.navigationHistory
                tab == AppTab.Home -> emptyList()
                else -> (state.navigationHistory + state.currentDestination).takeLast(20)
            }
            state.copy(
                currentDestination = target,
                navigationHistory = updatedHistory,
                isSidebarOpen = false,
                activeTab = tab,
                reminderCheckNowMillis = now
            )
        }
    }

    fun navigateToSidebar(destination: AppDestination) {
        onUserInteraction()
        if (_uiState.value.appLockState.isLocked) return
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val updatedHistory = if (state.currentDestination != destination) {
                (state.navigationHistory + state.currentDestination).takeLast(20)
            } else {
                state.navigationHistory
            }
            state.copy(
                currentDestination = destination,
                navigationHistory = updatedHistory,
                isSidebarOpen = false,
                activeTab = (destination as? AppDestination.MainTab)?.tab ?: state.activeTab,
                reminderCheckNowMillis = now
            )
        }
    }

    fun openDebtsAndReceivables(initialType: ReminderType? = null) {
        navigateToSidebar(AppDestination.DebtsReceivables)
        if (initialType != null && initialType.isDebtOrReceivable) {
            _uiState.update { it.copy(selectedDebtType = initialType) }
        }
    }

    fun selectDebtType(type: ReminderType) {
        onUserInteraction()
        if (type.isDebtOrReceivable) {
            _uiState.update {
                it.copy(
                    selectedDebtType = type,
                    debtSelectedPerson = null
                )
            }
        }
    }

    fun setDebtSearchQuery(query: String) {
        onUserInteraction()
        _uiState.update { it.copy(debtSearchQuery = query.take(80)) }
    }

    fun selectDebtPerson(personName: String?) {
        onUserInteraction()
        _uiState.update { state ->
            val next = if (personName != null &&
                state.debtSelectedPerson?.equals(personName, ignoreCase = true) == true
            ) {
                null
            } else {
                personName
            }
            state.copy(debtSelectedPerson = next)
        }
    }

    fun navigateBack() {
        onUserInteraction()
        _uiState.update { state ->
            if (state.isSidebarOpen) {
                return@update state.copy(isSidebarOpen = false)
            }
            val history = state.navigationHistory
            if (history.isNotEmpty()) {
                val previous = history.last()
                state.copy(
                    currentDestination = previous,
                    navigationHistory = history.dropLast(1),
                    activeTab = (previous as? AppDestination.MainTab)?.tab ?: state.activeTab
                )
            } else if (state.currentDestination != AppDestination.MainTab(AppTab.Home)) {
                state.copy(
                    currentDestination = AppDestination.MainTab(AppTab.Home),
                    activeTab = AppTab.Home
                )
            } else {
                state
            }
        }
    }

    fun selectReportSegment(segment: ReportSegment) {
        onUserInteraction()
        _uiState.update { it.copy(selectedReportSegment = segment) }
    }

    fun updateSelectedDate(dateIso: String) {
        _uiState.update { it.copy(selectedDateIso = dateIso) }
    }

    fun updateIncomeInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(12)
        _uiState.update { it.copy(incomeInput = digitsOnly) }
    }

    fun setQuickIncome(amount: Long) {
        _uiState.update { it.copy(incomeInput = amount.toString()) }
    }

    fun divideIncomeNow() {
        val state = _uiState.value
        if (state.isProcessingTransaction) return
        val income = state.incomeInput.toLongOrNull()
        if (state.incomeInput.isBlank() || income == null || income < 0L) {
            emitMessage("Masukkan nominal pendapatan yang valid (minimal Rp 0).")
            return
        }

        val dateIso = state.selectedDateIso
        launchSingleFlightTransaction {
            val result = repository.recordIncome(dateIso, income)
            _uiState.update {
                it.copy(
                    lastAllocationResult = result,
                    lastAllocationDateIso = dateIso,
                    pendingAllocationScroll = true,
                    incomeInput = ""
                )
            }
        }
    }

    fun consumeAllocationScroll() {
        _uiState.update { it.copy(pendingAllocationScroll = false) }
    }

    fun coverShortfallsFromBuffer() {
        launchSingleFlightTransaction {
            val outcome = repository.coverShortfallsFromBuffer()
            if (outcome.totalCovered > 0L) {
                val detail = outcome.coveredItems.joinToString(", ") {
                    "${it.name}: ${AllocationEngine.formatRupiah(it.amount)}"
                }
                emitMessage(
                    "Menutup kekurangan ${AllocationEngine.formatRupiah(outcome.totalCovered)} ($detail)."
                )
            } else {
                emitMessage("Tidak ada kekurangan atau saldo penyangga kosong.")
            }
        }
    }

    fun executeBalanceTransfer(
        fromId: String,
        toId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = "",
        coverTargetShortfall: Boolean = true
    ): String? {
        onUserInteraction()
        if (amount <= 0L) return "Nominal transfer harus lebih dari Rp 0."
        if (fromId.isBlank() || toId.isBlank()) return "Pilih sumber dan tujuan saldo terlebih dahulu."
        if (fromId == toId) return "Sumber dan tujuan transfer tidak boleh sama."

        val snapshot = _uiState.value.snapshot
        val preview = BalanceTransferEngine.executeTransfer(
            snapshot = snapshot,
            fromId = fromId,
            toId = toId,
            amount = amount,
            dateIso = dateIso,
            note = note,
            coverTargetShortfall = coverTargetShortfall
        )
        preview.onFailure { err ->
            return err.message ?: "Transfer saldo tidak dapat diproses."
        }

        launchSingleFlightTransaction {
            val result = repository.executeBalanceTransfer(
                fromId = fromId,
                toId = toId,
                amount = amount,
                dateIso = dateIso,
                note = note,
                coverTargetShortfall = coverTargetShortfall
            )
            result.fold(
                onSuccess = { outcome -> emitMessage(outcome.message) },
                onFailure = { err -> emitMessage(err.message ?: "Gagal memindahkan saldo.") }
            )
        }
        return null
    }

    fun deleteBalanceTransfer(transferId: String) {
        onUserInteraction()
        launchSingleFlightTransaction {
            val result = repository.deleteBalanceTransfer(transferId)
            result.fold(
                onSuccess = { msg -> emitMessage(msg) },
                onFailure = { err -> emitMessage(err.message ?: "Transfer tidak dapat dibatalkan.") }
            )
        }
    }

    fun spendFromPos(
        posId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = ""
    ) {
        if (amount <= 0L) {
            emitMessage("Masukkan jumlah yang valid.")
            return
        }

        launchSingleFlightTransaction {
            repository.spendFromTarget(posId, amount, dateIso, note.trim())
            emitMessage("Berhasil mencatat pengeluaran sebesar ${AllocationEngine.formatRupiah(amount)}.")
        }
    }

    fun deleteExpenseEntry(expenseId: String) {
        launchSingleFlightTransaction {
            repository.deleteExpenseEntry(expenseId)
            emitMessage("Catatan pengeluaran dihapus dan saldo pos dikembalikan.")
        }
    }

    // ==================== CATATAN PENGELUARAN HARIAN & KATEGORI ====================

    fun openTodayExpenses() {
        onUserInteraction()
        val target = AppDestination.MainTab(AppTab.Expenses)
        _uiState.update { state ->
            val updatedHistory = if (state.currentDestination != target) {
                (state.navigationHistory + state.currentDestination).takeLast(20)
            } else {
                state.navigationHistory
            }
            state.copy(
                currentDestination = target,
                navigationHistory = updatedHistory,
                isSidebarOpen = false,
                activeTab = AppTab.Expenses,
                selectedExpenseMonthIso = AllocationEngine.currentMonthIso(),
                expenseTypeFilter = null,
                expenseSourceFilterId = null,
                expenseCategoryFilterId = null
            )
        }
    }

    fun shiftExpenseMonth(delta: Int) {
        onUserInteraction()
        _uiState.update { state ->
            state.copy(
                selectedExpenseMonthIso = AllocationEngine.shiftMonthIso(state.selectedExpenseMonthIso, delta)
            )
        }
    }

    fun selectExpenseMonth(monthIso: String) {
        onUserInteraction()
        _uiState.update { it.copy(selectedExpenseMonthIso = monthIso) }
    }

    fun setExpenseTypeFilter(typeKey: String?) {
        onUserInteraction()
        _uiState.update { it.copy(expenseTypeFilter = typeKey?.takeIf { k -> k.isNotBlank() }) }
    }

    fun setExpenseSourceFilter(sourceId: String?) {
        onUserInteraction()
        _uiState.update { it.copy(expenseSourceFilterId = sourceId) }
    }

    fun setExpenseCategoryFilter(categoryId: String?) {
        onUserInteraction()
        _uiState.update { it.copy(expenseCategoryFilterId = categoryId) }
    }

    fun saveDailyExpense(
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String,
        fromTemplateId: String? = null,
        sumberPosId: String? = null,
        jenisKey: String = jenis.key
    ): String? {
        val cleanName = nama.trim()
        if (cleanName.isEmpty()) return "Nama pengeluaran wajib diisi."
        if (nominal <= 0L) return "Masukkan nominal yang valid (lebih dari Rp 0)."
        val requestedKey = jenisKey.ifBlank { jenis.key }
        val safeType = DailyExpenseEngine.resolveExpenseType(
            typeKey = if (requestedKey.equals(DailyExpenseEngine.TYPE_POS_KEY, ignoreCase = true)) {
                DailyExpenseEngine.TYPE_PRIBADI_KEY
            } else {
                requestedKey
            },
            expenseTypes = _uiState.value.expenseTypes
        ).let { resolved ->
            if (resolved.isSystemPos) {
                DailyExpenseEngine.resolveExpenseType(
                    DailyExpenseEngine.TYPE_PRIBADI_KEY,
                    _uiState.value.expenseTypes
                )
            } else {
                resolved
            }
        }
        val cleanDate = tanggal.ifBlank { AllocationEngine.todayIso() }
        val cleanSourceId = sumberPosId?.takeIf { DailyExpenseEngine.isBalanceSource(it) }

        val existing = editId?.let { id -> _uiState.value.dailyExpenses.find { it.id == id } }
        if (existing != null && existing.jenis == DailyExpenseType.POS) {
            return "Catatan otomatis Dari Pos terkunci dan tidak dapat diubah."
        }

        val snapshot = _uiState.value.snapshot
        val balanceError = DailyExpenseEngine.validateFundingBalance(
            sourceId = cleanSourceId,
            nominal = nominal,
            bufferBalance = snapshot.bufferBalance,
            jajanBalance = snapshot.jajanBalance,
            previousRecord = existing
        )
        if (balanceError != null) return balanceError

        val recordId = existing?.id ?: "dexp-${UUID.randomUUID()}"
        val record = DailyExpenseRecord(
            id = recordId,
            tanggal = cleanDate,
            waktuDicatat = existing?.waktuDicatat ?: System.currentTimeMillis(),
            nama = cleanName,
            nominal = nominal,
            kategoriId = kategoriId.ifBlank { DailyExpenseEngine.CAT_LAINNYA_ID },
            jenis = safeType.legacyType,
            catatan = catatan.trim(),
            sumberPosId = cleanSourceId,
            linkedPosExpenseId = null,
            jenisKey = safeType.key
        )

        launchSingleFlightTransaction {
            val repoErr = repository.saveDailyExpense(record)
            if (repoErr != null) {
                emitMessage(repoErr)
                return@launchSingleFlightTransaction
            }
            if (!fromTemplateId.isNullOrBlank()) {
                repository.markRecurringTemplateUsed(fromTemplateId, cleanDate)
            }
            val sourceLabel = if (cleanSourceId != null) {
                DailyExpenseEngine.resolveSourceName(cleanSourceId, _uiState.value.snapshot.positions)
            } else {
                null
            }
            if (existing == null) {
                val updatedRecords = _uiState.value.dailyExpenses
                    .filterNot { it.id == recordId } + record
                val targetCat = _uiState.value.expenseCategories.find { it.id == record.kategoriId }
                val limitPreview = if (targetCat != null && targetCat.hasActiveLimit) {
                    DailyExpenseEngine.previewCategoryLimitStatus(
                        category = targetCat,
                        records = updatedRecords,
                        candidateAmount = 0L,
                        candidateDateIso = cleanDate
                    )
                } else {
                    null
                }
                val baseMsg = if (sourceLabel != null) {
                    "Tersimpan • Saldo $sourceLabel dipotong"
                } else {
                    "Tersimpan"
                }
                val message = when (limitPreview?.tone) {
                    CategoryLimitAlertTone.EXCEEDED ->
                        "$baseMsg • Batas ${targetCat?.nama} (${limitPreview.period.label.lowercase()}) terlampaui!"
                    CategoryLimitAlertTone.WARNING ->
                        "$baseMsg • ${targetCat?.nama} capai ${limitPreview.progressPercent.toInt()}% batas"
                    else -> baseMsg
                }
                _events.emit(UiMessageEvent.ShowUndoExpenseSaved(expenseId = recordId, message = message))
            } else {
                val updatedMsg = if (sourceLabel != null) {
                    "Catatan pengeluaran diperbarui (sumber: $sourceLabel)."
                } else {
                    "Catatan pengeluaran diperbarui."
                }
                emitMessage(updatedMsg)
            }
        }
        return null
    }

    fun undoSavedDailyExpense(expenseId: String) {
        launchSingleFlightTransaction {
            val refundedSource = repository.deleteDailyExpense(expenseId)
            if (refundedSource != null) {
                emitMessage("Catatan pengeluaran diurungkan & saldo $refundedSource dikembalikan.")
            } else {
                emitMessage("Catatan pengeluaran diurungkan.")
            }
        }
    }

    fun deleteDailyExpense(expenseId: String) {
        launchSingleFlightTransaction {
            val refundedSource = repository.deleteDailyExpense(expenseId)
            if (refundedSource != null) {
                emitMessage("Catatan pengeluaran dihapus & saldo $refundedSource dikembalikan.")
            } else {
                emitMessage("Catatan pengeluaran dihapus.")
            }
        }
    }

    fun addExpenseCategory(name: String): String? {
        val error = DailyExpenseEngine.validateCategoryName(name, _uiState.value.expenseCategories)
        if (error != null) return error
        val category = ExpenseCategory(
            id = "cat-${UUID.randomUUID()}",
            nama = name.trim(),
            bawaan = false,
            isSystemPos = false
        )
        launchSingleFlightTransaction {
            repository.addExpenseCategory(category)
            emitMessage("Kategori \"${category.nama}\" ditambahkan.")
        }
        return null
    }

    fun renameExpenseCategory(categoryId: String, newName: String): String? {
        val target = _uiState.value.expenseCategories.find { it.id == categoryId }
            ?: return "Kategori tidak ditemukan."
        if (!DailyExpenseEngine.canRenameCategory(target)) {
            return "Kategori sistem ini tidak dapat diubah."
        }
        val error = DailyExpenseEngine.validateCategoryName(
            name = newName,
            existing = _uiState.value.expenseCategories,
            editingId = categoryId
        )
        if (error != null) return error

        launchSingleFlightTransaction {
            repository.renameExpenseCategory(categoryId, newName.trim())
            emitMessage("Nama kategori diperbarui.")
        }
        return null
    }

    fun updateCategoryLimit(
        categoryId: String,
        limitAmount: Long?,
        limitPeriod: CategoryLimitPeriod
    ): String? {
        val target = _uiState.value.expenseCategories.find { it.id == categoryId }
            ?: return "Kategori tidak ditemukan."
        if (target.isSystemPos || target.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID) {
            return "Kategori sistem tidak mendukung batas pengeluaran."
        }
        if (limitPeriod != CategoryLimitPeriod.NONE && (limitAmount == null || limitAmount <= 0L)) {
            return "Masukkan nominal batas lebih dari Rp 0."
        }
        launchSingleFlightTransaction {
            repository.updateCategoryLimit(categoryId, limitAmount, limitPeriod)
            val msg = if (limitPeriod == CategoryLimitPeriod.NONE || limitAmount == null) {
                "Batas kategori \"${target.nama}\" dihapus."
            } else {
                "Batas ${limitPeriod.label.lowercase()} \"${target.nama}\" disimpan."
            }
            emitMessage(msg)
        }
        return null
    }

    fun deleteExpenseCategory(categoryId: String, reassignTargetCategoryId: String) {
        val target = _uiState.value.expenseCategories.find { it.id == categoryId } ?: return
        if (!DailyExpenseEngine.canDeleteCategory(target)) {
            emitMessage("Kategori \"${target.nama}\" tidak dapat dihapus.")
            return
        }
        launchSingleFlightTransaction {
            repository.deleteExpenseCategoryAndReassign(
                categoryId = categoryId,
                targetCategoryId = reassignTargetCategoryId
            )
            _uiState.update { state ->
                if (state.expenseCategoryFilterId == categoryId) {
                    state.copy(expenseCategoryFilterId = null)
                } else {
                    state
                }
            }
            emitMessage("Kategori \"${target.nama}\" dihapus.")
        }
    }

    fun saveExpenseType(
        editKey: String?,
        label: String,
        role: ExpenseTypeRole
    ): String? {
        onUserInteraction()
        val currentTypes = _uiState.value.expenseTypes
        val cleanEditKey = editKey?.trim()?.takeIf { it.isNotEmpty() }
        val error = DailyExpenseEngine.validateExpenseTypeLabel(
            label = label,
            existing = currentTypes,
            editingKey = cleanEditKey
        )
        if (error != null) return error

        val safeRole = if (role == ExpenseTypeRole.SYSTEM_POS) ExpenseTypeRole.PERSONAL else role
        val option = if (cleanEditKey == null) {
            val maxOrder = currentTypes.filterNot { it.isSystemPos }.maxOfOrNull { it.sortOrder } ?: 1
            ExpenseTypeOption(
                key = "type-${UUID.randomUUID().toString().take(8)}",
                label = label.trim(),
                role = safeRole,
                isDefault = false,
                isSystemPos = false,
                sortOrder = maxOrder + 1
            )
        } else {
            val existing = currentTypes.find { it.key == cleanEditKey }
                ?: return "Jenis pengeluaran tidak ditemukan."
            if (!DailyExpenseEngine.canEditExpenseType(existing)) {
                return "Jenis sistem ini tidak dapat diubah."
            }
            existing.copy(
                label = label.trim(),
                role = if (DailyExpenseEngine.canChangeExpenseTypeRole(existing)) safeRole else existing.role
            )
        }

        launchSingleFlightTransaction {
            repository.saveExpenseType(option)
            emitMessage(
                if (cleanEditKey == null) {
                    "Jenis pengeluaran \"${option.label}\" ditambahkan."
                } else {
                    "Jenis pengeluaran \"${option.label}\" diperbarui."
                }
            )
        }
        return null
    }

    fun deleteExpenseType(typeKey: String, reassignTargetKey: String) {
        onUserInteraction()
        val currentTypes = _uiState.value.expenseTypes
        val target = currentTypes.find { it.key == typeKey } ?: return
        if (!DailyExpenseEngine.canDeleteExpenseType(target)) {
            emitMessage("Jenis bawaan \"${target.label}\" tidak dapat dihapus.")
            return
        }
        val remainingManual = currentTypes.filter { it.key != typeKey && !it.isSystemPos }
        val safeTarget = remainingManual.find { it.key == reassignTargetKey }
            ?: remainingManual.find { it.key == DailyExpenseEngine.TYPE_PRIBADI_KEY }
            ?: DailyExpenseEngine.defaultExpenseTypes().first()

        launchSingleFlightTransaction {
            repository.deleteExpenseTypeAndReassign(
                typeKey = typeKey,
                targetTypeKey = safeTarget.key
            )
            _uiState.update { state ->
                if (state.expenseTypeFilter == typeKey) {
                    state.copy(expenseTypeFilter = null)
                } else {
                    state
                }
            }
            emitMessage("Jenis \"${target.label}\" dihapus & catatan dipindahkan ke ${safeTarget.label}.")
        }
    }

    fun updateHistoryEntry(entryId: String, newDateIso: String, newIncome: Long) {
        if (newIncome < 0L) {
            emitMessage("Nominal pendapatan tidak valid.")
            return
        }
        launchSingleFlightTransaction {
            repository.updateHistoryEntry(entryId, newDateIso, newIncome)
            _uiState.update {
                it.copy(
                    lastAllocationResult = null,
                    lastAllocationDateIso = null,
                    pendingAllocationScroll = false
                )
            }
            emitMessage("Entri riwayat diperbarui dan saldo disinkronkan.")
        }
    }

    fun deleteHistoryEntry(entryId: String) {
        launchSingleFlightTransaction {
            repository.deleteHistoryEntry(entryId)
            _uiState.update {
                it.copy(
                    lastAllocationResult = null,
                    lastAllocationDateIso = null,
                    pendingAllocationScroll = false
                )
            }
            emitMessage("Entri riwayat dihapus dan saldo disesuaikan.")
        }
    }

    fun shiftMonth(delta: Int) {
        _uiState.update { state ->
            state.copy(
                selectedMonthIso = AllocationEngine.shiftMonthIso(state.selectedMonthIso, delta)
            )
        }
    }

    fun selectMonth(monthIso: String) {
        _uiState.update { it.copy(selectedMonthIso = monthIso) }
    }

    fun setReportPeriodMode(mode: ReportPeriodMode) {
        onUserInteraction()
        _uiState.update { it.copy(reportPeriodMode = mode) }
    }

    fun shiftReportPeriod(delta: Int) {
        onUserInteraction()
        _uiState.update { state ->
            when (state.reportPeriodMode) {
                ReportPeriodMode.WEEK -> state.copy(
                    selectedWeekStartIso = AllocationEngine.shiftWeekStartIso(state.selectedWeekStartIso, delta)
                )
                ReportPeriodMode.MONTH -> state.copy(
                    selectedMonthIso = AllocationEngine.shiftMonthIso(state.selectedMonthIso, delta)
                )
                ReportPeriodMode.ALL -> state
            }
        }
    }

    fun selectReportWeekByDate(isoDate: String) {
        onUserInteraction()
        val weekStart = AllocationEngine.weekRangeForDate(isoDate).first
        _uiState.update {
            it.copy(
                reportPeriodMode = ReportPeriodMode.WEEK,
                selectedWeekStartIso = weekStart
            )
        }
    }

    fun selectReportMonth(monthIso: String) {
        onUserInteraction()
        _uiState.update {
            it.copy(
                reportPeriodMode = ReportPeriodMode.MONTH,
                selectedMonthIso = monthIso
            )
        }
    }

    // ==================== KALENDER ARUS KAS BULANAN & WIDGET ====================

    fun selectCalendarMonth(monthIso: String) {
        onUserInteraction()
        val targetDate = if (_uiState.value.selectedCalendarDateIso.startsWith(monthIso)) {
            _uiState.value.selectedCalendarDateIso
        } else if (monthIso == CashflowCalendarEngine.currentMonthIso()) {
            AllocationEngine.todayIso()
        } else {
            "$monthIso-01"
        }
        _uiState.update {
            it.copy(
                selectedCalendarMonthIso = monthIso,
                selectedCalendarDateIso = targetDate
            )
        }
    }

    fun shiftCalendarMonth(deltaMonths: Int) {
        onUserInteraction()
        val nextMonth = CashflowCalendarEngine.shiftMonthIso(
            _uiState.value.selectedCalendarMonthIso,
            deltaMonths
        )
        selectCalendarMonth(nextMonth)
    }

    fun selectCalendarDate(dateIso: String) {
        onUserInteraction()
        val monthIso = if (dateIso.length >= 7) dateIso.take(7) else _uiState.value.selectedCalendarMonthIso
        _uiState.update {
            it.copy(
                selectedCalendarMonthIso = monthIso,
                selectedCalendarDateIso = dateIso
            )
        }
    }

    fun openCashflowCalendar() {
        onUserInteraction()
        val today = AllocationEngine.todayIso()
        _uiState.update {
            it.copy(
                selectedReportSegment = ReportSegment.Summary,
                selectedCalendarMonthIso = today.take(7),
                selectedCalendarDateIso = today
            )
        }
        selectTab(AppTab.Reports)
    }

    fun openHomeForDate(dateIso: String) {
        onUserInteraction()
        _uiState.update { it.copy(selectedDateIso = dateIso.ifBlank { AllocationEngine.todayIso() }) }
        selectTab(AppTab.Home)
    }

    fun openExpensesForDate(dateIso: String) {
        onUserInteraction()
        val monthIso = if (dateIso.length >= 7) dateIso.take(7) else AllocationEngine.currentMonthIso()
        _uiState.update {
            it.copy(
                selectedExpenseMonthIso = monthIso,
                expenseTypeFilter = null,
                expenseSourceFilterId = null,
                expenseCategoryFilterId = null
            )
        }
        selectTab(AppTab.Expenses)
    }

    fun handleWidgetLaunchAction(action: String?) {
        val clean = action?.trim().orEmpty()
        if (clean.isEmpty()) return
        if (_uiState.value.appLockState.isLocked) {
            pendingWidgetLaunchAction = clean
            return
        }
        applyWidgetLaunchAction(clean)
    }

    private fun applyWidgetLaunchAction(action: String) {
        onUserInteraction()
        when (action) {
            AturDuitWidgetSupport.LAUNCH_QUICK_INCOME -> {
                _uiState.update { it.copy(selectedDateIso = AllocationEngine.todayIso()) }
                selectTab(AppTab.Home)
            }
            AturDuitWidgetSupport.LAUNCH_QUICK_EXPENSE -> {
                val nowToken = System.currentTimeMillis()
                openTodayExpenses()
                _uiState.update { it.copy(quickExpenseTriggerToken = nowToken) }
            }
            AturDuitWidgetSupport.LAUNCH_QUICK_AI -> {
                navigateToSidebar(AppDestination.QuickExpenseAi)
            }
            AturDuitWidgetSupport.LAUNCH_POSITIONS -> {
                selectTab(AppTab.Positions)
            }
            AturDuitWidgetSupport.LAUNCH_REMINDERS -> {
                selectTab(AppTab.Tasks)
            }
            AturDuitWidgetSupport.LAUNCH_DEBTS -> {
                openDebtsAndReceivables()
            }
            AturDuitWidgetSupport.LAUNCH_NOTES -> {
                navigateToSidebar(AppDestination.DailyNotes)
            }
            AturDuitWidgetSupport.LAUNCH_QUICK_NOTE -> {
                val nowToken = System.currentTimeMillis()
                navigateToSidebar(AppDestination.DailyNotes)
                _uiState.update { it.copy(quickNoteTriggerToken = nowToken) }
            }
            "open_calendar" -> {
                openCashflowCalendar()
            }
            else -> {
                selectTab(AppTab.Home)
            }
        }
    }

    fun consumeQuickExpenseTrigger() {
        _uiState.update { it.copy(quickExpenseTriggerToken = 0L) }
    }

    fun consumeQuickNoteTrigger() {
        _uiState.update { it.copy(quickNoteTriggerToken = 0L) }
    }

    fun savePosition(
        editId: String?,
        name: String,
        percent: Double,
        priority: Int,
        goalBalance: Long? = null
    ): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Nama pos tidak boleh kosong."
        if (!percent.isFinite() || percent <= 0.0 || percent > 100.0) {
            return "Persentase harus antara 0.01% hingga 100%."
        }
        if (priority < 1) return "Prioritas minimal angka 1."
        if (goalBalance != null && goalBalance < 0L) return "Target saldo tidak valid."

        val otherPercent = _uiState.value.snapshot.positions
            .filter { it.id != editId }
            .sumOf { it.percent }

        if (otherPercent + percent > 100.001) {
            val sisa = (100.0 - otherPercent).coerceAtLeast(0.0)
            return "Total persentase melebihi 100%! Maksimal tersisa: ${AllocationEngine.formatPercent(sisa)}."
        }

        val cleanGoal = goalBalance?.takeIf { it > 0L }
        launchSingleFlightTransaction {
            repository.savePosition(editId, trimmed, percent, priority, cleanGoal)
            emitMessage(if (editId == null) "Pos baru ditambahkan." else "Pos berhasil diperbarui.")
        }
        return null
    }

    fun updatePositionGoal(posId: String, goalBalance: Long?): String? {
        onUserInteraction()
        val pos = _uiState.value.snapshot.positions.find { it.id == posId }
            ?: return "Pos tidak ditemukan."
        if (goalBalance != null && goalBalance < 0L) {
            return "Target saldo tidak valid."
        }
        val cleanGoal = goalBalance?.takeIf { it > 0L }
        launchSingleFlightTransaction {
            repository.updatePositionGoal(posId, cleanGoal)
            emitMessage(
                if (cleanGoal == null) {
                    "Target saldo ${pos.name} dihapus."
                } else {
                    "Target saldo ${pos.name} disimpan."
                }
            )
        }
        return null
    }

    fun deletePosition(posId: String) {
        if (_uiState.value.snapshot.positions.size <= 1) {
            emitMessage("Minimal harus ada 1 pos wajib.")
            return
        }
        launchSingleFlightTransaction {
            repository.deletePosition(posId)
            _uiState.update { state ->
                if (state.expenseSourceFilterId == posId && state.dailyExpenses.none { it.sumberPosId == posId }) {
                    state.copy(expenseSourceFilterId = null)
                } else {
                    state
                }
            }
            emitMessage("Pos dihapus. Sisa persen otomatis menjadi Jajan.")
        }
    }

    fun saveGeneralSettings(totalTarget: Long, bufferRatio: Int) {
        if (totalTarget < 1000L) {
            emitMessage("Total target harian minimal Rp 1.000.")
            return
        }
        if (bufferRatio !in 0..100) {
            emitMessage("Rasio penyangga harus antara 0% sampai 100%.")
            return
        }
        launchSingleFlightTransaction {
            repository.updateGeneralSettings(totalTarget, bufferRatio)
            emitMessage("Pengaturan target & rasio berhasil disimpan.")
        }
    }

    // ==================== REMINDER & NOTIFICATION ACTIONS ====================

    fun setReminderFilter(type: ReminderType?) {
        _uiState.update { it.copy(reminderFilterType = type) }
    }

    fun saveReminder(
        editId: String?,
        jenis: ReminderType,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritas: ReminderPriority,
        pengulangan: ReminderRecurrence,
        daftarPengingat: List<ReminderOffset>,
        namaOrang: String,
        nominalTotal: Long
    ): String? = saveDebtReminder(
        editId = editId,
        jenis = jenis,
        judul = judul,
        catatan = catatan,
        tanggalJatuhTempo = tanggalJatuhTempo,
        jam = jam,
        prioritas = prioritas,
        pengulangan = pengulangan,
        daftarPengingat = daftarPengingat,
        namaOrang = namaOrang,
        nominalTotal = nominalTotal,
        initialCashOption = com.example.domain.model.DebtInitialCashOption()
    )

    fun saveDebtReminder(
        editId: String?,
        jenis: ReminderType,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritas: ReminderPriority,
        pengulangan: ReminderRecurrence,
        daftarPengingat: List<ReminderOffset>,
        namaOrang: String,
        nominalTotal: Long,
        initialCashOption: com.example.domain.model.DebtInitialCashOption =
            com.example.domain.model.DebtInitialCashOption()
    ): String? {
        val cleanTitle = judul.trim()
        if (cleanTitle.isEmpty()) return "Judul pengingat wajib diisi."
        if (tanggalJatuhTempo.isBlank()) return "Tanggal jatuh tempo wajib diisi."
        val cleanTime = jam.trim()
        if (!ReminderEngine.isValidTimeHm(cleanTime)) {
            return "Jam wajib diisi dengan format JJ:MM (contoh: 09:30)."
        }
        if (jenis.isDebtOrReceivable && nominalTotal <= 0L) {
            return "Masukkan nominal total yang valid (lebih dari Rp 0)."
        }

        val existing = editId?.let { id -> _uiState.value.reminders.find { it.id == id } }
        val effectiveCashOption = if (existing == null && jenis.isDebtOrReceivable) {
            initialCashOption
        } else {
            com.example.domain.model.DebtInitialCashOption()
        }

        if (existing == null &&
            jenis == ReminderType.PIUTANG &&
            effectiveCashOption.mode == com.example.domain.model.DebtInitialCashMode.DEDUCT_BALANCE &&
            !effectiveCashOption.targetPosId.isNullOrBlank()
        ) {
            val snap = _uiState.value.snapshot
            val (avail, srcName) = when (effectiveCashOption.targetPosId) {
                AllocationEngine.BUFFER_POS_ID -> snap.bufferBalance to "Dana Penyangga"
                AllocationEngine.JAJAN_POS_ID -> snap.jajanBalance to "Jajan"
                else -> {
                    val pos = snap.positions.find { it.id == effectiveCashOption.targetPosId }
                    (pos?.balance ?: 0L) to (pos?.name ?: "Pos")
                }
            }
            if (nominalTotal > avail) {
                return "Saldo $srcName tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(avail)})."
            }
        }

        val item = if (existing != null) {
            val updatedBase = existing.copy(
                jenis = jenis,
                judul = cleanTitle,
                catatan = catatan.trim(),
                tanggalJatuhTempo = tanggalJatuhTempo,
                jam = cleanTime,
                prioritas = prioritas,
                pengulangan = pengulangan,
                daftarPengingat = daftarPengingat,
                namaOrang = if (jenis.isDebtOrReceivable) namaOrang.trim() else "",
                nominalTotal = if (jenis.isDebtOrReceivable) nominalTotal else 0L,
                riwayatPembayaran = if (jenis.isDebtOrReceivable) existing.riwayatPembayaran else emptyList()
            )
            if (jenis.isDebtOrReceivable && updatedBase.sisa <= 0L) {
                updatedBase.copy(status = ReminderStatus.SELESAI)
            } else if (jenis.isDebtOrReceivable && updatedBase.sisa > 0L && existing.sisa == 0L) {
                updatedBase.copy(status = ReminderStatus.BELUM)
            } else {
                updatedBase
            }
        } else {
            ReminderItem(
                id = "rem-${UUID.randomUUID()}",
                jenis = jenis,
                judul = cleanTitle,
                catatan = catatan.trim(),
                tanggalJatuhTempo = tanggalJatuhTempo,
                jam = cleanTime,
                prioritas = prioritas,
                status = ReminderStatus.BELUM,
                pengulangan = pengulangan,
                daftarPengingat = daftarPengingat,
                namaOrang = if (jenis.isDebtOrReceivable) namaOrang.trim() else "",
                nominalTotal = if (jenis.isDebtOrReceivable) nominalTotal else 0L
            )
        }

        launchSingleFlightTransaction {
            val cashResult = repository.saveReminderWithInitialCash(item, effectiveCashOption)
            if (cashResult.errorMessage != null) {
                emitMessage(cashResult.errorMessage)
                return@launchSingleFlightTransaction
            }
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
            _uiState.update { it.copy(reminderCheckNowMillis = System.currentTimeMillis()) }
            val msg = when {
                editId != null -> "Pengingat diperbarui."
                cashResult.affectedTargetName != null && jenis == ReminderType.HUTANG_SAYA ->
                    "Hutang dicatat & saldo ${cashResult.affectedTargetName} ditambah ${AllocationEngine.formatRupiah(nominalTotal)}."
                cashResult.affectedTargetName != null && jenis == ReminderType.PIUTANG ->
                    "Piutang dicatat & saldo ${cashResult.affectedTargetName} dikurangi ${AllocationEngine.formatRupiah(nominalTotal)}."
                else -> "Pengingat baru disimpan."
            }
            emitMessage(msg)
        }
        return null
    }

    fun toggleReminderStatus(reminderId: String) {
        launchSingleFlightTransaction {
            val nextRecurring = repository.toggleReminderStatus(reminderId)
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
            _uiState.update { it.copy(reminderCheckNowMillis = System.currentTimeMillis()) }
            if (nextRecurring != null) {
                emitMessage(
                    "Ditandai selesai! Jadwal berikutnya otomatis dibuat untuk ${AllocationEngine.formatIndonesianDate(nextRecurring.tanggalJatuhTempo)}."
                )
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        launchSingleFlightTransaction {
            repository.deleteReminder(reminderId)
            notificationService.cancelReminder(reminderId)
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
            emitMessage("Pengingat dihapus.")
        }
    }

    fun recordInstallmentPayment(
        reminderId: String,
        amount: Long,
        dateIso: String,
        cashOption: com.example.domain.model.DebtPaymentCashOption =
            com.example.domain.model.DebtPaymentCashOption(),
        paymentNote: String = ""
    ) {
        if (amount <= 0L) {
            emitMessage("Nominal pembayaran harus lebih dari Rp 0.")
            return
        }
        launchSingleFlightTransaction {
            val outcome = repository.recordInstallmentPayment(
                reminderId = reminderId,
                amount = amount,
                dateIso = dateIso,
                cashOption = cashOption,
                paymentNote = paymentNote
            )
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
            _uiState.update { it.copy(reminderCheckNowMillis = System.currentTimeMillis()) }
            if (outcome != null) {
                val updated = outcome.updatedReminder
                val nextRecurring = outcome.nextRecurringReminder
                val lunasExtra = if (updated.status == ReminderStatus.SELESAI) {
                    val recurInfo = if (nextRecurring != null) {
                        " Jadwal berulang berikutnya dibuat (${AllocationEngine.formatIndonesianDate(nextRecurring.tanggalJatuhTempo)})."
                    } else {
                        ""
                    }
                    " Status lunas!$recurInfo"
                } else {
                    " Sisa: ${AllocationEngine.formatRupiah(updated.sisa)}."
                }

                val formattedAmount = AllocationEngine.formatRupiah(amount)
                val msg = when (outcome.cashMode) {
                    com.example.domain.model.DebtPaymentCashMode.DEDUCT_POS -> {
                        val posLabel = outcome.targetPosName ?: "Pos"
                        "Pembayaran $formattedAmount dicatat, saldo $posLabel dikurangi & masuk ke Pengeluaran.$lunasExtra"
                    }
                    com.example.domain.model.DebtPaymentCashMode.ALLOCATE_INCOME -> {
                        "Piutang $formattedAmount diterima & langsung dibagi ke pos.$lunasExtra"
                    }
                    com.example.domain.model.DebtPaymentCashMode.DEPOSIT_POS -> {
                        val posLabel = outcome.targetPosName ?: "Dana Penyangga"
                        "Piutang $formattedAmount diterima & masuk ke saldo $posLabel.$lunasExtra"
                    }
                    com.example.domain.model.DebtPaymentCashMode.RECORD_ONLY -> {
                        if (updated.status == ReminderStatus.SELESAI) {
                            val recurInfo = if (nextRecurring != null) {
                                " Jadwal berulang berikutnya dibuat (${AllocationEngine.formatIndonesianDate(nextRecurring.tanggalJatuhTempo)})."
                            } else {
                                ""
                            }
                            "Pembayaran dicatat — lunas & otomatis selesai!$recurInfo"
                        } else {
                            "Cicilan $formattedAmount dicatat. Sisa: ${AllocationEngine.formatRupiah(updated.sisa)}."
                        }
                    }
                }
                emitMessage(msg)
            }
        }
    }

    fun requestNotificationPermission() {
        val status = notificationService.requestPermission()
        when (status) {
            NotificationPermissionStatus.GRANTED ->
                emitMessage("Notifikasi sudah diizinkan.")
            NotificationPermissionStatus.UNAVAILABLE ->
                emitMessage("Notifikasi sistem tidak tersedia; banner dalam aplikasi tetap aktif.")
            NotificationPermissionStatus.DENIED -> Unit
        }
    }

    fun refreshNotificationPermission() {
        notificationService.refreshPermissionStatus()
    }

    fun dismissBannerAlert() {
        _uiState.update { it.copy(activeBannerAlert = null) }
    }

    fun dismissMissedRemindersDialog() {
        _uiState.update { it.copy(missedRemindersOnLaunch = emptyList()) }
    }

    fun handleNotificationLaunchIntent(reminderTypeKey: String?) {
        val clean = reminderTypeKey?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (_uiState.value.appLockState.isLocked) {
            pendingNotificationReminderTypeKey = clean
            return
        }
        applyNotificationLaunchIntent(clean)
    }

    private fun applyNotificationLaunchIntent(reminderTypeKey: String) {
        val type = ReminderType.fromKey(reminderTypeKey)
        if (type.isDebtOrReceivable) {
            openDebtsAndReceivables(type)
        } else {
            selectTab(AppTab.Tasks)
        }
    }

    // ==================== APP LOCK / KEAMANAN ====================

    fun bindBiometricActivityContext(context: Context?) {
        appLockService.bindActivityContext(context)
    }

    fun onUserInteraction() {
        lastUserInteractionMillis = System.currentTimeMillis()
    }

    fun onAppBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
        appLockService.cancelBiometricPrompt()
    }

    fun onAppForegrounded() {
        val now = System.currentTimeMillis()
        val refreshed = appLockService.loadInitialState()
        val current = _uiState.value.appLockState
        val wasBackgrounded = backgroundedAtMillis > 0L
        val elapsed = if (wasBackgrounded) (now - backgroundedAtMillis).coerceAtLeast(0L) else 0L
        val shouldLock = current.isEnabled && (
            current.isLocked ||
                (wasBackgrounded && appLockService.shouldLockAfterElapsed(elapsed, current.autoLockTimeout))
            )
        backgroundedAtMillis = 0L
        _uiState.update { state ->
            val nextLockState = refreshed.copy(isLocked = shouldLock)
            val reEnteredLock = shouldLock && (!state.appLockState.isLocked || wasBackgrounded)
            val nextSessionId = if (reEnteredLock) state.lockSessionId + 1L else state.lockSessionId
            val nextHasPrompted = when {
                !shouldLock -> false
                reEnteredLock -> false
                else -> state.hasAutoPromptedBiometricForSession
            }
            val nextMode = when {
                !shouldLock -> LockAuthMode.PIN_FALLBACK
                reEnteredLock -> if (nextLockState.canUseBiometricUnlock) LockAuthMode.BIOMETRIC_FIRST else LockAuthMode.PIN_FALLBACK
                else -> state.lockAuthMode
            }
            state.copy(
                appLockState = nextLockState,
                isSidebarOpen = if (shouldLock) false else state.isSidebarOpen,
                lockoutRemainingSeconds = appLockService.remainingLockoutSeconds(now),
                lockSessionId = nextSessionId,
                lockAuthMode = nextMode,
                hasAutoPromptedBiometricForSession = nextHasPrompted,
                lockErrorMessage = if (reEnteredLock) null else state.lockErrorMessage,
                reminderCheckNowMillis = now
            )
        }
        if (!shouldLock) {
            lastUserInteractionMillis = now
        }
        viewModelScope.launch {
            notificationService.refreshPermissionStatus()
            notificationService.rescheduleAll()
            notificationService.checkDueSchedules()
        }
    }

    fun triggerAutoBiometricPromptIfEligible() {
        val state = _uiState.value
        if (!state.appLockState.isLocked ||
            !state.appLockState.canUseBiometricUnlock ||
            state.hasAutoPromptedBiometricForSession
        ) {
            return
        }
        val sessionId = state.lockSessionId
        _uiState.update {
            it.copy(
                hasAutoPromptedBiometricForSession = true,
                lockAuthMode = LockAuthMode.BIOMETRIC_FIRST,
                lockErrorMessage = null
            )
        }
        launchBiometricUnlock(sessionId)
    }

    fun switchToPinFallback() {
        appLockService.cancelBiometricPrompt()
        _uiState.update {
            it.copy(
                hasAutoPromptedBiometricForSession = true,
                lockAuthMode = LockAuthMode.PIN_FALLBACK,
                lockErrorMessage = null
            )
        }
    }

    fun submitUnlockPin(pin: String) {
        when (val outcome = appLockService.verifyPin(pin)) {
            is PinVerifyOutcome.Success -> {
                appLockService.cancelBiometricPrompt()
                lastUserInteractionMillis = System.currentTimeMillis()
                val bufferedAlert = pendingLockedBannerAlert
                pendingLockedBannerAlert = null
                val bufferedWidgetAction = pendingWidgetLaunchAction
                pendingWidgetLaunchAction = null
                val bufferedNotificationType = pendingNotificationReminderTypeKey
                pendingNotificationReminderTypeKey = null
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(isLocked = false, failedAttempts = 0),
                        lockErrorMessage = null,
                        lockoutRemainingSeconds = 0,
                        hasAutoPromptedBiometricForSession = false,
                        activeBannerAlert = bufferedAlert ?: it.activeBannerAlert
                    )
                }
                if (bufferedWidgetAction != null) {
                    applyWidgetLaunchAction(bufferedWidgetAction)
                } else if (bufferedNotificationType != null) {
                    applyNotificationLaunchIntent(bufferedNotificationType)
                }
            }
            is PinVerifyOutcome.WrongPin -> {
                _uiState.update {
                    it.copy(
                        lockAuthMode = LockAuthMode.PIN_FALLBACK,
                        lockErrorMessage = "PIN salah. Sisa percobaan: ${outcome.remainingAttempts}x sebelum jeda 30 detik."
                    )
                }
            }
            is PinVerifyOutcome.LockedOut -> {
                _uiState.update {
                    it.copy(
                        lockAuthMode = LockAuthMode.PIN_FALLBACK,
                        lockoutRemainingSeconds = outcome.remainingSeconds,
                        lockErrorMessage = null
                    )
                }
            }
        }
    }

    fun unlockWithBiometric() {
        val state = _uiState.value
        if (!state.appLockState.isLocked || !state.appLockState.canUseBiometricUnlock) return
        val sessionId = state.lockSessionId
        _uiState.update {
            it.copy(
                hasAutoPromptedBiometricForSession = true,
                lockAuthMode = LockAuthMode.BIOMETRIC_FIRST,
                lockErrorMessage = null
            )
        }
        launchBiometricUnlock(sessionId)
    }

    private fun launchBiometricUnlock(sessionId: Long) {
        appLockService.unlockWithBiometric(
            onUnlocked = {
                if (_uiState.value.lockSessionId != sessionId) return@unlockWithBiometric
                lastUserInteractionMillis = System.currentTimeMillis()
                val bufferedAlert = pendingLockedBannerAlert
                pendingLockedBannerAlert = null
                val bufferedWidgetAction = pendingWidgetLaunchAction
                pendingWidgetLaunchAction = null
                val bufferedNotificationType = pendingNotificationReminderTypeKey
                pendingNotificationReminderTypeKey = null
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(isLocked = false, failedAttempts = 0),
                        lockErrorMessage = null,
                        lockoutRemainingSeconds = 0,
                        hasAutoPromptedBiometricForSession = false,
                        activeBannerAlert = bufferedAlert ?: it.activeBannerAlert
                    )
                }
                if (bufferedWidgetAction != null) {
                    applyWidgetLaunchAction(bufferedWidgetAction)
                } else if (bufferedNotificationType != null) {
                    applyNotificationLaunchIntent(bufferedNotificationType)
                }
            },
            onCancelled = {
                if (_uiState.value.lockSessionId != sessionId) return@unlockWithBiometric
                _uiState.update {
                    it.copy(
                        lockAuthMode = LockAuthMode.PIN_FALLBACK,
                        lockErrorMessage = null
                    )
                }
            },
            onUnavailableOrFailed = { msg ->
                if (_uiState.value.lockSessionId != sessionId) return@unlockWithBiometric
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(biometricStatusMessage = msg),
                        lockAuthMode = LockAuthMode.PIN_FALLBACK,
                        lockErrorMessage = msg
                    )
                }
            }
        )
    }

    fun enableAppLock(pin: String, confirmPin: String): String? {
        if (!appLockService.isValidPinFormat(pin)) {
            return "PIN harus terdiri dari 4 sampai 6 digit angka."
        }
        if (pin != confirmPin) {
            return "Konfirmasi PIN tidak cocok."
        }
        appLockService.enableWithPin(pin)
        lastUserInteractionMillis = System.currentTimeMillis()
        val loaded = appLockService.loadInitialState()
        _uiState.update {
            it.copy(
                appLockState = loaded.copy(isLocked = false),
                lockErrorMessage = null,
                lockoutRemainingSeconds = 0
            )
        }
        emitMessage("Kunci aplikasi diaktifkan.")
        return null
    }

    fun disableAppLock(pin: String): String? {
        if (!appLockService.isValidPinFormat(pin)) {
            return "Masukkan PIN 4–6 digit."
        }
        return when (val outcome = appLockService.disableWithPin(pin)) {
            is PinVerifyOutcome.Success -> {
                pendingLockedBannerAlert = null
                _uiState.update {
                    it.copy(
                        appLockState = appLockService.loadInitialState().copy(isLocked = false),
                        lockErrorMessage = null,
                        lockoutRemainingSeconds = 0
                    )
                }
                emitMessage("Kunci aplikasi dimatikan.")
                null
            }
            is PinVerifyOutcome.WrongPin -> {
                "PIN salah. Sisa percobaan: ${outcome.remainingAttempts}x."
            }
            is PinVerifyOutcome.LockedOut -> {
                _uiState.update { it.copy(lockoutRemainingSeconds = outcome.remainingSeconds) }
                "Terlalu banyak percobaan salah. Tunggu ${outcome.remainingSeconds} detik."
            }
        }
    }

    fun changeAppPin(oldPin: String, newPin: String, confirmNewPin: String): String? {
        if (!appLockService.isValidPinFormat(oldPin)) {
            return "Masukkan PIN lama 4–6 digit."
        }
        if (!appLockService.isValidPinFormat(newPin)) {
            return "PIN baru harus 4–6 digit angka."
        }
        if (newPin != confirmNewPin) {
            return "Konfirmasi PIN baru tidak cocok."
        }
        return when (val outcome = appLockService.changePin(oldPin, newPin)) {
            is PinVerifyOutcome.Success -> {
                emitMessage("PIN berhasil diganti.")
                null
            }
            is PinVerifyOutcome.WrongPin -> {
                "PIN lama salah. Sisa percobaan: ${outcome.remainingAttempts}x."
            }
            is PinVerifyOutcome.LockedOut -> {
                _uiState.update { it.copy(lockoutRemainingSeconds = outcome.remainingSeconds) }
                "Terlalu banyak percobaan salah. Tunggu ${outcome.remainingSeconds} detik."
            }
        }
    }

    fun registerBiometric() {
        appLockService.registerBiometric(
            onRegistered = { credId ->
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(
                            biometricCredentialId = credId,
                            isBiometricAvailable = true,
                            biometricStatusMessage = "Sidik jari terdaftar dan siap digunakan."
                        )
                    )
                }
                emitMessage("Sidik jari berhasil didaftarkan.")
            },
            onUnavailableOrFailed = { msg ->
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(
                            biometricStatusMessage = msg
                        )
                    )
                }
                emitMessage(msg)
            }
        )
    }

    fun unregisterBiometric() {
        appLockService.unregisterBiometric()
        _uiState.update {
            it.copy(
                appLockState = it.appLockState.copy(
                    biometricCredentialId = null,
                    biometricStatusMessage = null
                )
            )
        }
        emitMessage("Kunci sidik jari dinonaktifkan. Aplikasi tetap dikunci dengan PIN.")
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        appLockService.setAutoLockTimeout(timeout)
        _uiState.update {
            it.copy(appLockState = it.appLockState.copy(autoLockTimeout = timeout))
        }
    }

    // ==================== BACKUP & TEST ====================

    fun exportBackupJson(): String {
        val state = _uiState.value
        return AllocationEngine.fullBackupToJson(
            snapshot = state.snapshot,
            reminders = state.reminders,
            lastReminderCheckMillis = System.currentTimeMillis(),
            dailyExpenses = state.dailyExpenses,
            expenseCategories = state.expenseCategories,
            dailyNotes = state.dailyNotes,
            recurringTemplates = state.recurringTemplates,
            dailyCashCloses = state.dailyCashCloses,
            balanceTransfers = state.balanceTransfers,
            expenseTypes = state.expenseTypes
        )
    }

    fun exportHistoryCsv(): String {
        return AllocationEngine.historyToCsv(_uiState.value.snapshot.history)
    }

    fun importBackupJson(jsonContent: String) {
        launchSingleFlightTransaction {
            try {
                val imported = AllocationEngine.fullBackupFromJson(jsonContent)
                repository.importFullBackup(imported)
                notificationService.clearSentHistory()
                notificationService.rescheduleAll()
                pendingLockedBannerAlert = null
                val today = AllocationEngine.todayIso()
                val currentMonth = AllocationEngine.currentMonthIso()
                val currentWeek = AllocationEngine.weekRangeForDate(today).first
                _uiState.update {
                    it.copy(
                        selectedDateIso = today,
                        selectedMonthIso = currentMonth,
                        selectedWeekStartIso = currentWeek,
                        selectedExpenseMonthIso = currentMonth,
                        lastAllocationResult = null,
                        lastAllocationDateIso = null,
                        pendingAllocationScroll = false,
                        activeBannerAlert = null,
                        missedRemindersOnLaunch = emptyList(),
                        reminderFilterType = null,
                        expenseTypeFilter = null,
                        expenseSourceFilterId = null,
                        expenseCategoryFilterId = null,
                        noteSearchQuery = "",
                        selectedNoteCategoryFilter = null,
                        aiAdviceState = AiAdviceUiState.Idle,
                        aiQuickExpenseInputText = "",
                        aiQuickExpenseImageUri = null,
                        aiQuickExpenseState = AiQuickExpenseState.Idle,
                        reminderCheckNowMillis = System.currentTimeMillis()
                    )
                }
                emitMessage("Data cadangan (termasuk pengingat) berhasil dipulihkan!")
            } catch (_: Exception) {
                emitMessage("Gagal mengimpor file. Pastikan file JSON berasal dari aplikasi ini.")
            }
        }
    }

    fun resetAllData() {
        launchSingleFlightTransaction {
            repository.resetToDefault()
            notificationService.clearSentHistory()
            notificationService.rescheduleAll()
            pendingLockedBannerAlert = null
            val today = AllocationEngine.todayIso()
            val currentMonth = AllocationEngine.currentMonthIso()
            val currentWeek = AllocationEngine.weekRangeForDate(today).first
            _uiState.update {
                it.copy(
                    selectedDateIso = today,
                    selectedMonthIso = currentMonth,
                    selectedWeekStartIso = currentWeek,
                    selectedExpenseMonthIso = currentMonth,
                    lastAllocationResult = null,
                    lastAllocationDateIso = null,
                    pendingAllocationScroll = false,
                    incomeInput = "",
                    builtInTestResults = emptyList(),
                    activeBannerAlert = null,
                    missedRemindersOnLaunch = emptyList(),
                    reminderFilterType = null,
                    expenseTypeFilter = null,
                    expenseSourceFilterId = null,
                    expenseCategoryFilterId = null,
                    aiAdviceState = AiAdviceUiState.Idle,
                    aiQuickExpenseInputText = "",
                    aiQuickExpenseImageUri = null,
                    aiQuickExpenseState = AiQuickExpenseState.Idle,
                    reminderCheckNowMillis = System.currentTimeMillis()
                )
            }
            emitMessage("Data berhasil direset ke kondisi awal.")
        }
    }

    fun requestPersonalizedFinancialAdvice() {
        onUserInteraction()
        val state = _uiState.value
        if (state.aiAdviceState is AiAdviceUiState.Loading) return
        val cfg = state.aiConfig
        if (!cfg.hasCustomApiKey) {
            _uiState.update {
                it.copy(
                    aiAdviceState = AiAdviceUiState.Error(
                        message = "API Key AI wajib diisi terlebih dahulu. Buka Konfigurasi AI untuk mengisi Base URL, API Key, dan memilih model."
                    )
                )
            }
            return
        }
        if (cfg.resolvedModelId().isEmpty()) {
            _uiState.update {
                it.copy(
                    aiAdviceState = AiAdviceUiState.Error(
                        message = "Model AI belum dipilih. Buka Konfigurasi AI lalu klik Import Model atau ketik ID model."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(aiAdviceState = AiAdviceUiState.Loading) }
            try {
                val dataContext = repository.loadFinancialAdviceContext()
                val advice = financialAdviceProvider.generateDailyAdvice(dataContext)
                _uiState.update { it.copy(aiAdviceState = AiAdviceUiState.Success(advice)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "AI advice generation timed out", e)
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = aiConfigStorage.loadCustomApiKey()
                )
                _uiState.update {
                    it.copy(
                        aiAdviceState = AiAdviceUiState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val secret = aiConfigStorage.loadCustomApiKey()
                Log.e(AI_TAG, "AI advice generation failed: ${AiErrorFormatter.sanitizeSecret(e.message.orEmpty(), secret)}")
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = secret
                )
                _uiState.update {
                    it.copy(
                        aiAdviceState = AiAdviceUiState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            }
        }
    }

    // ==================== AI QUICK EXPENSE (TEXT / RECEIPT) ====================

    fun updateAiQuickExpenseText(text: String) {
        onUserInteraction()
        _uiState.update { it.copy(aiQuickExpenseInputText = text.take(1000)) }
    }

    fun setAiQuickExpenseImageUri(uriString: String?) {
        onUserInteraction()
        _uiState.update { it.copy(aiQuickExpenseImageUri = uriString) }
    }

    fun clearAiQuickExpenseInput() {
        onUserInteraction()
        _uiState.update {
            it.copy(
                aiQuickExpenseInputText = "",
                aiQuickExpenseImageUri = null,
                aiQuickExpenseState = AiQuickExpenseState.Idle
            )
        }
    }

    fun analyzeQuickExpense(receiptBitmap: Bitmap?) {
        onUserInteraction()
        val state = _uiState.value
        if (state.aiQuickExpenseState is AiQuickExpenseState.Analyzing) return
        val cfg = state.aiConfig
        if (!cfg.hasCustomApiKey) {
            _uiState.update {
                it.copy(
                    aiQuickExpenseState = AiQuickExpenseState.Error(
                        message = "API Key AI wajib diisi terlebih dahulu. Buka Konfigurasi AI untuk memasukkan Base URL, API Key, lalu pilih model."
                    )
                )
            }
            return
        }
        if (cfg.resolvedModelId().isEmpty()) {
            _uiState.update {
                it.copy(
                    aiQuickExpenseState = AiQuickExpenseState.Error(
                        message = "Model AI belum dipilih. Buka Konfigurasi AI lalu klik Import Model atau ketik ID model."
                    )
                )
            }
            return
        }
        val text = state.aiQuickExpenseInputText.trim()
        if (text.isEmpty() && receiptBitmap == null) {
            emitMessage("Tulis catatan pengeluaran atau pilih foto struk terlebih dahulu.")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(aiQuickExpenseState = AiQuickExpenseState.Analyzing) }
            try {
                val result = aiQuickExpenseProvider.extractExpenses(
                    userText = text,
                    receiptBitmap = receiptBitmap,
                    categories = _uiState.value.expenseCategories,
                    todayIso = AllocationEngine.todayIso(),
                    expenseTypes = _uiState.value.expenseTypes
                )
                if (result.items.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            aiQuickExpenseState = AiQuickExpenseState.Error(
                                result.summaryNote.ifBlank {
                                    "Tidak ada item pengeluaran yang terbaca. Coba perjelas teks atau gunakan foto struk yang lebih terang."
                                }
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            aiQuickExpenseState = AiQuickExpenseState.ReviewReady(
                                summaryNote = result.summaryNote,
                                drafts = result.items,
                                usedImage = receiptBitmap != null
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("AiQuickExpenseVm", "AI quick expense parsing timed out", e)
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = aiConfigStorage.loadCustomApiKey()
                )
                _uiState.update {
                    it.copy(
                        aiQuickExpenseState = AiQuickExpenseState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val secret = aiConfigStorage.loadCustomApiKey()
                Log.e("AiQuickExpenseVm", "AI quick expense parsing failed: ${AiErrorFormatter.sanitizeSecret(e.message.orEmpty(), secret)}")
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = secret
                )
                _uiState.update {
                    it.copy(
                        aiQuickExpenseState = AiQuickExpenseState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            }
        }
    }

    fun toggleAiDraftSelected(draftId: String) {
        onUserInteraction()
        _uiState.update { state ->
            val current = state.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return@update state
            val updated = current.drafts.map { item ->
                if (item.id == draftId && !item.isSaved) {
                    item.copy(isSelected = !item.isSelected)
                } else {
                    item
                }
            }
            state.copy(aiQuickExpenseState = current.copy(drafts = updated))
        }
    }

    fun updateAiDraft(
        draftId: String,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggalIso: String,
        catatan: String,
        cashSourcePosId: String?,
        jenisKey: String = jenis.key
    ): String? {
        val cleanName = nama.trim()
        if (cleanName.isEmpty()) return "Nama item wajib diisi."
        if (nominal <= 0L) return "Nominal harus lebih dari Rp 0."
        val requestedKey = jenisKey.ifBlank { jenis.key }
        val safeType = DailyExpenseEngine.resolveExpenseType(
            typeKey = if (requestedKey.equals(DailyExpenseEngine.TYPE_POS_KEY, ignoreCase = true)) {
                DailyExpenseEngine.TYPE_PRIBADI_KEY
            } else {
                requestedKey
            },
            expenseTypes = _uiState.value.expenseTypes
        ).let { resolved ->
            if (resolved.isSystemPos) {
                DailyExpenseEngine.resolveExpenseType(
                    DailyExpenseEngine.TYPE_PRIBADI_KEY,
                    _uiState.value.expenseTypes
                )
            } else {
                resolved
            }
        }
        val cleanDate = tanggalIso.ifBlank { AllocationEngine.todayIso() }
        val cleanKategori = kategoriId.ifBlank { DailyExpenseEngine.CAT_LAINNYA_ID }

        _uiState.update { state ->
            val current = state.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return@update state
            val updated = current.drafts.map { item ->
                if (item.id == draftId && !item.isSaved) {
                    item.copy(
                        nama = cleanName,
                        nominal = nominal,
                        jenis = safeType.legacyType,
                        kategoriId = cleanKategori,
                        tanggalIso = cleanDate,
                        catatan = catatan.trim(),
                        cashSourcePosId = cashSourcePosId?.takeIf { it.isNotBlank() },
                        jenisKey = safeType.key
                    )
                } else {
                    item
                }
            }
            state.copy(aiQuickExpenseState = current.copy(drafts = updated))
        }
        return null
    }

    fun removeAiDraft(draftId: String) {
        onUserInteraction()
        _uiState.update { state ->
            val current = state.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return@update state
            val remaining = current.drafts.filterNot { it.id == draftId }
            if (remaining.isEmpty()) {
                state.copy(aiQuickExpenseState = AiQuickExpenseState.Idle)
            } else {
                state.copy(aiQuickExpenseState = current.copy(drafts = remaining))
            }
        }
    }

    fun confirmSingleAiDraft(draftId: String) {
        onUserInteraction()
        val review = _uiState.value.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return
        val draft = review.drafts.find { it.id == draftId && !it.isSaved } ?: return
        if (draft.nama.isBlank() || draft.nominal <= 0L) {
            emitMessage("Lengkapi nama dan nominal item terlebih dahulu.")
            return
        }
        launchSingleFlightTransaction {
            val outcome = repository.recordConfirmedAiExpenses(
                listOf(
                    ConfirmedAiExpenseInput(
                        nama = draft.nama,
                        nominal = draft.nominal,
                        jenis = draft.jenis,
                        kategoriId = draft.kategoriId,
                        tanggalIso = draft.tanggalIso,
                        catatan = draft.catatan,
                        cashSourcePosId = draft.cashSourcePosId,
                        jenisKey = draft.effectiveTypeKey
                    )
                )
            )
            if (outcome.savedCount > 0) {
                _uiState.update { state ->
                    val current = state.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return@update state
                    val updated = current.drafts.map { item ->
                        if (item.id == draftId) item.copy(isSaved = true, isSelected = false) else item
                    }
                    state.copy(aiQuickExpenseState = current.copy(drafts = updated))
                }
                val suffix = if (outcome.deductedTotal > 0L) {
                    " & saldo terpotong ${AllocationEngine.formatRupiah(outcome.deductedTotal)}."
                } else {
                    "."
                }
                emitMessage("\"${draft.nama}\" berhasil disimpan$suffix")
            }
        }
    }

    fun confirmSelectedAiDrafts() {
        onUserInteraction()
        val review = _uiState.value.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return
        val toSave = review.drafts.filter { it.isSelected && !it.isSaved && it.nama.isNotBlank() && it.nominal > 0L }
        if (toSave.isEmpty()) {
            emitMessage("Pilih minimal 1 draf yang belum disimpan.")
            return
        }
        val savedIds = toSave.map { it.id }.toSet()
        launchSingleFlightTransaction {
            val outcome = repository.recordConfirmedAiExpenses(
                toSave.map { draft ->
                    ConfirmedAiExpenseInput(
                        nama = draft.nama,
                        nominal = draft.nominal,
                        jenis = draft.jenis,
                        kategoriId = draft.kategoriId,
                        tanggalIso = draft.tanggalIso,
                        catatan = draft.catatan,
                        cashSourcePosId = draft.cashSourcePosId,
                        jenisKey = draft.effectiveTypeKey
                    )
                }
            )
            if (outcome.savedCount > 0) {
                _uiState.update { state ->
                    val current = state.aiQuickExpenseState as? AiQuickExpenseState.ReviewReady ?: return@update state
                    val updated = current.drafts.map { item ->
                        if (item.id in savedIds) item.copy(isSaved = true, isSelected = false) else item
                    }
                    state.copy(aiQuickExpenseState = current.copy(drafts = updated))
                }
                val suffix = if (outcome.deductedTotal > 0L) {
                    " (termasuk potong saldo ${AllocationEngine.formatRupiah(outcome.deductedTotal)})"
                } else {
                    ""
                }
                emitMessage("${outcome.savedCount} pengeluaran berhasil dikonfirmasi$suffix.")
            }
        }
    }

    fun runBuiltInTests() {
        val defaultSnapshot = AllocationEngine.createDefaultSnapshot()
        val cases = listOf(10_000L, 30_000L, 35_000L, 80_000L)
        val results = cases.map { amount ->
            BuiltInTestCaseResult(
                amount = amount,
                result = AllocationEngine.allocateIncome(
                    income = amount,
                    totalTarget = defaultSnapshot.totalTarget,
                    bufferRatio = defaultSnapshot.bufferRatio,
                    positions = defaultSnapshot.positions
                )
            )
        }
        _uiState.update { it.copy(builtInTestResults = results) }
    }

    fun setThemeMode(mode: ThemeMode) {
        onUserInteraction()
        themePreferenceStorage.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun saveAiCredentials(
        rawBaseUrl: String,
        apiFormat: AiApiFormat,
        rawApiKey: String,
        rawManualModelId: String = ""
    ): String? {
        onUserInteraction()
        val validatedUrl = AiConfig.validateBaseUrl(rawBaseUrl).getOrElse { err ->
            return err.message ?: "Base URL tidak valid."
        }
        val cleanInputKey = rawApiKey.trim()
        val existingKey = aiConfigStorage.loadCustomApiKey()
        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        if (cleanInputKey.isEmpty() && existingKey.isEmpty() && !isLocalHttp) {
            return "API Key wajib diisi untuk endpoint HTTPS."
        }
        val keyToSave = cleanInputKey.ifEmpty { null }
        val previousUrl = _uiState.value.aiConfig.normalizedBaseUrl
        aiConfigStorage.saveEndpointAndKey(
            baseUrl = validatedUrl,
            apiFormat = apiFormat,
            apiKey = keyToSave
        )
        if (!validatedUrl.equals(previousUrl, ignoreCase = true)) {
            aiConfigStorage.saveImportedModels(emptyList())
        }
        val cleanManualModel = rawManualModelId.trim().removePrefix("models/")
        if (cleanManualModel.isNotEmpty()) {
            aiConfigStorage.saveSelectedModelId(cleanManualModel)
        }
        val refreshed = aiConfigStorage.loadConfig()
        _uiState.update {
            it.copy(
                aiConfig = refreshed,
                aiModelImportState = if (!validatedUrl.equals(previousUrl, ignoreCase = true)) {
                    AiModelImportState.Idle
                } else {
                    it.aiModelImportState
                },
                aiConnectionTestState = AiConnectionTestState.Idle,
                aiAdviceState = if (it.aiAdviceState is AiAdviceUiState.Error) AiAdviceUiState.Idle else it.aiAdviceState,
                aiQuickExpenseState = if (it.aiQuickExpenseState is AiQuickExpenseState.Error) AiQuickExpenseState.Idle else it.aiQuickExpenseState
            )
        }
        val statusMsg = when {
            keyToSave != null -> "Konfigurasi & API Key tersimpan (${refreshed.maskedApiKey})."
            isLocalHttp -> "Konfigurasi server lokal HTTP tersimpan."
            else -> "Base URL & format API diperbarui."
        }
        emitMessage(statusMsg)
        return null
    }

    fun importAiModels(
        rawBaseUrl: String,
        apiFormat: AiApiFormat,
        rawApiKey: String
    ) {
        onUserInteraction()
        if (_uiState.value.aiModelImportState is AiModelImportState.Loading) return

        val validatedUrl = AiConfig.validateBaseUrl(rawBaseUrl).getOrElse { err ->
            _uiState.update {
                it.copy(
                    aiModelImportState = AiModelImportState.Error(
                        message = err.message ?: "Base URL tidak valid."
                    )
                )
            }
            return
        }

        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        val cleanInputKey = rawApiKey.trim()
        val effectiveKey = cleanInputKey.ifEmpty { aiConfigStorage.loadCustomApiKey() }
        if (effectiveKey.isEmpty() && !isLocalHttp) {
            _uiState.update {
                it.copy(
                    aiModelImportState = AiModelImportState.Error(
                        message = "Masukkan API Key terlebih dahulu sebelum mengimpor daftar model dari endpoint HTTPS."
                    )
                )
            }
            return
        }

        val previousUrl = _uiState.value.aiConfig.normalizedBaseUrl
        aiConfigStorage.saveEndpointAndKey(
            baseUrl = validatedUrl,
            apiFormat = apiFormat,
            apiKey = cleanInputKey.ifEmpty { null }
        )
        if (!validatedUrl.equals(previousUrl, ignoreCase = true)) {
            aiConfigStorage.saveImportedModels(emptyList())
        }
        val savedCfg = aiConfigStorage.loadConfig()
        _uiState.update {
            it.copy(
                aiConfig = savedCfg,
                aiModelImportState = AiModelImportState.Loading,
                aiConnectionTestState = AiConnectionTestState.Idle
            )
        }

        viewModelScope.launch {
            try {
                val models = GeminiRestClient.fetchAvailableModels(
                    baseUrl = validatedUrl,
                    apiFormat = apiFormat,
                    apiKey = effectiveKey
                )
                aiConfigStorage.saveImportedModels(models)
                val currentModel = aiConfigStorage.loadConfig().resolvedModelId()
                val modelStillExists = currentModel.isNotEmpty() &&
                    models.any { it.id.equals(currentModel, ignoreCase = true) }
                if (currentModel.isEmpty() || !modelStillExists) {
                    val autoSelected = AiConfig.pickPreferredModelId(models)
                    if (autoSelected.isNotEmpty()) {
                        aiConfigStorage.saveSelectedModelId(autoSelected)
                    }
                }
                val updated = aiConfigStorage.loadConfig()
                _uiState.update {
                    it.copy(
                        aiConfig = updated,
                        aiModelImportState = AiModelImportState.Success(models.size),
                        aiAdviceState = if (it.aiAdviceState is AiAdviceUiState.Error) AiAdviceUiState.Idle else it.aiAdviceState,
                        aiQuickExpenseState = if (it.aiQuickExpenseState is AiQuickExpenseState.Error) AiQuickExpenseState.Idle else it.aiQuickExpenseState
                    )
                }
                emitMessage("${models.size} model berhasil diimpor. Model aktif: ${updated.resolvedModelId()}.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Model import failed: ${AiErrorFormatter.sanitizeSecret(e.message.orEmpty(), effectiveKey)}")
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = effectiveKey
                )
                _uiState.update {
                    it.copy(
                        aiModelImportState = AiModelImportState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            }
        }
    }

    fun testAiConnection(
        rawBaseUrl: String,
        apiFormat: AiApiFormat,
        rawApiKey: String,
        rawModelId: String
    ) {
        onUserInteraction()
        if (_uiState.value.aiConnectionTestState is AiConnectionTestState.Testing) return

        val validatedUrl = AiConfig.validateBaseUrl(rawBaseUrl).getOrElse { err ->
            _uiState.update {
                it.copy(
                    aiConnectionTestState = AiConnectionTestState.Error(
                        message = err.message ?: "Base URL tidak valid."
                    )
                )
            }
            return
        }

        val isLocalHttp = validatedUrl.startsWith("http://", ignoreCase = true)
        val cleanInputKey = rawApiKey.trim()
        val effectiveKey = cleanInputKey.ifEmpty { aiConfigStorage.loadCustomApiKey() }
        if (effectiveKey.isEmpty() && !isLocalHttp) {
            _uiState.update {
                it.copy(
                    aiConnectionTestState = AiConnectionTestState.Error(
                        message = "Masukkan API Key terlebih dahulu sebelum Tes Koneksi endpoint HTTPS."
                    )
                )
            }
            return
        }

        val targetModel = rawModelId.trim().removePrefix("models/")
            .ifEmpty { aiConfigStorage.loadConfig().resolvedModelId() }
        if (targetModel.isEmpty()) {
            _uiState.update {
                it.copy(
                    aiConnectionTestState = AiConnectionTestState.Error(
                        message = "Pilih model dari daftar impor atau ketik ID model manual terlebih dahulu."
                    )
                )
            }
            return
        }

        aiConfigStorage.saveEndpointAndKey(
            baseUrl = validatedUrl,
            apiFormat = apiFormat,
            apiKey = cleanInputKey.ifEmpty { null }
        )
        aiConfigStorage.saveSelectedModelId(targetModel)
        val savedCfg = aiConfigStorage.loadConfig()
        _uiState.update {
            it.copy(
                aiConfig = savedCfg,
                aiConnectionTestState = AiConnectionTestState.Testing
            )
        }

        viewModelScope.launch {
            try {
                val result = GeminiRestClient.testConnection(
                    baseUrl = validatedUrl,
                    apiFormat = apiFormat,
                    apiKey = effectiveKey,
                    modelId = targetModel
                )
                _uiState.update {
                    it.copy(
                        aiConnectionTestState = AiConnectionTestState.Success(
                            modelId = result.modelId,
                            formatLabel = result.resolvedFormat.shortLabel,
                            latencyMs = result.latencyMs,
                            replyPreview = result.replyPreview
                        ),
                        aiAdviceState = if (it.aiAdviceState is AiAdviceUiState.Error) AiAdviceUiState.Idle else it.aiAdviceState,
                        aiQuickExpenseState = if (it.aiQuickExpenseState is AiQuickExpenseState.Error) AiQuickExpenseState.Idle else it.aiQuickExpenseState
                    )
                }
                emitMessage("Tes koneksi AI berhasil (${result.modelId} • ${result.latencyMs} ms).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "AI connection test failed: ${AiErrorFormatter.sanitizeSecret(e.message.orEmpty(), effectiveKey)}")
                val info = AiErrorFormatter.format(
                    error = e,
                    activeConfig = _uiState.value.aiConfig,
                    secretToMask = effectiveKey
                )
                _uiState.update {
                    it.copy(
                        aiConnectionTestState = AiConnectionTestState.Error(
                            message = info.userMessage,
                            technicalDetail = info.technicalDetail
                        )
                    )
                }
            }
        }
    }

    fun selectAiModel(modelId: String): String? {
        onUserInteraction()
        val clean = modelId.trim().removePrefix("models/")
        if (clean.isEmpty()) {
            return "Ketik atau pilih ID model terlebih dahulu."
        }
        aiConfigStorage.saveSelectedModelId(clean)
        val refreshed = aiConfigStorage.loadConfig()
        _uiState.update {
            it.copy(
                aiConfig = refreshed,
                aiConnectionTestState = AiConnectionTestState.Idle,
                aiAdviceState = if (it.aiAdviceState is AiAdviceUiState.Error) AiAdviceUiState.Idle else it.aiAdviceState,
                aiQuickExpenseState = if (it.aiQuickExpenseState is AiQuickExpenseState.Error) AiQuickExpenseState.Idle else it.aiQuickExpenseState
            )
        }
        emitMessage("Model AI aktif: ${refreshed.resolvedModelId()}.")
        return null
    }

    fun clearCustomAiApiKey() {
        onUserInteraction()
        aiConfigStorage.clearCustomApiKey()
        val refreshed = aiConfigStorage.loadConfig()
        _uiState.update {
            it.copy(
                aiConfig = refreshed,
                aiModelImportState = AiModelImportState.Idle,
                aiConnectionTestState = AiConnectionTestState.Idle,
                aiAdviceState = if (it.aiAdviceState is AiAdviceUiState.Error) AiAdviceUiState.Idle else it.aiAdviceState,
                aiQuickExpenseState = if (it.aiQuickExpenseState is AiQuickExpenseState.Error) AiQuickExpenseState.Idle else it.aiQuickExpenseState
            )
        }
        emitMessage("API Key AI dihapus. Masukkan key Anda untuk menggunakan fitur AI.")
    }

    // ==================== CATATAN HARIAN (NOTEPAD) ====================

    fun setNoteSearchQuery(query: String) {
        onUserInteraction()
        _uiState.update { it.copy(noteSearchQuery = query.take(80)) }
    }

    fun setNoteCategoryFilter(category: NoteCategory?) {
        onUserInteraction()
        _uiState.update { it.copy(selectedNoteCategoryFilter = category) }
    }

    fun saveDailyNote(
        editId: String?,
        title: String,
        content: String,
        noteDateIso: String,
        category: NoteCategory,
        checklistItems: List<NoteChecklistItem>,
        isPinned: Boolean
    ): String? {
        onUserInteraction()
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(4000)
        val cleanChecklist = checklistItems
            .mapNotNull { item ->
                val txt = item.text.trim().take(200)
                if (txt.isEmpty()) null else item.copy(
                    id = item.id.ifBlank { "chk-${UUID.randomUUID()}" },
                    text = txt
                )
            }
        if (cleanTitle.isEmpty() && cleanContent.isEmpty() && cleanChecklist.isEmpty()) {
            return "Isi judul, catatan, atau minimal satu item daftar terlebih dahulu."
        }
        val now = System.currentTimeMillis()
        val existing = editId?.let { id -> _uiState.value.dailyNotes.find { it.id == id } }
        val resolvedTitle = cleanTitle.ifEmpty {
            cleanContent.lineSequence().firstOrNull()?.take(50)
                ?: cleanChecklist.firstOrNull()?.text?.take(50)
                ?: "Catatan Harian"
        }
        val cleanDate = noteDateIso.trim().ifEmpty { AllocationEngine.todayIso() }
        val note = DailyNote(
            id = existing?.id ?: "note-${UUID.randomUUID()}",
            title = resolvedTitle,
            content = cleanContent,
            noteDateIso = cleanDate,
            category = category,
            checklistItems = cleanChecklist,
            isPinned = isPinned,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
        viewModelScope.launch {
            repository.upsertDailyNote(note)
            emitMessage(if (existing == null) "Catatan harian tersimpan." else "Catatan harian diperbarui.")
        }
        return null
    }

    fun toggleDailyNotePin(noteId: String) {
        onUserInteraction()
        viewModelScope.launch {
            val pinnedNow = repository.toggleDailyNotePin(noteId)
            if (pinnedNow != null) {
                emitMessage(if (pinnedNow) "Catatan disematkan di atas." else "Sematkan catatan dilepas.")
            }
        }
    }

    fun toggleDailyNoteChecklistItem(noteId: String, itemId: String) {
        onUserInteraction()
        viewModelScope.launch {
            repository.toggleDailyNoteChecklistItem(noteId, itemId)
        }
    }

    fun deleteDailyNote(noteId: String) {
        onUserInteraction()
        viewModelScope.launch {
            repository.deleteDailyNote(noteId)
            emitMessage("Catatan harian dihapus.")
        }
    }

    fun sendNoteToQuickExpenseAi(note: DailyNote) {
        onUserInteraction()
        val bridgeText = DailyNoteEngine.buildQuickExpenseBridgeText(note)
        if (bridgeText.isBlank()) {
            emitMessage("Catatan kosong, tidak ada teks untuk dikirim ke Input Cepat AI.")
            return
        }
        _uiState.update { state ->
            val currentDest = state.currentDestination
            val nextHistory = if (currentDest == AppDestination.QuickExpenseAi) {
                state.navigationHistory
            } else {
                state.navigationHistory + currentDest
            }
            state.copy(
                aiQuickExpenseInputText = bridgeText,
                aiQuickExpenseImageUri = null,
                aiQuickExpenseState = AiQuickExpenseState.Idle,
                currentDestination = AppDestination.QuickExpenseAi,
                navigationHistory = nextHistory,
                isSidebarOpen = false
            )
        }
    }

    // ==================== TEMPLATE RUTIN & TUTUP KAS HARIAN ====================

    fun saveRecurringTemplate(
        editId: String?,
        name: String,
        defaultAmount: Long,
        flowType: RecurringFlowType,
        expenseType: DailyExpenseType,
        kategoriId: String,
        frequency: RecurringFrequency,
        note: String,
        expenseTypeKey: String = expenseType.key
    ): String? {
        onUserInteraction()
        val cleanName = name.trim().take(80)
        if (cleanName.isEmpty()) return "Nama template rutin wajib diisi."
        if (defaultAmount <= 0L) return "Masukkan nominal bawaan lebih dari Rp 0."

        val now = System.currentTimeMillis()
        val existing = editId?.let { id -> _uiState.value.recurringTemplates.find { it.id == id } }
        val requestedKey = expenseTypeKey.ifBlank { expenseType.key }
        val safeType = DailyExpenseEngine.resolveExpenseType(
            typeKey = if (requestedKey.equals(DailyExpenseEngine.TYPE_POS_KEY, ignoreCase = true)) {
                DailyExpenseEngine.TYPE_PRIBADI_KEY
            } else {
                requestedKey
            },
            expenseTypes = _uiState.value.expenseTypes
        ).let { resolved ->
            if (resolved.isSystemPos) {
                DailyExpenseEngine.resolveExpenseType(
                    DailyExpenseEngine.TYPE_PRIBADI_KEY,
                    _uiState.value.expenseTypes
                )
            } else {
                resolved
            }
        }
        val template = RecurringTemplate(
            id = existing?.id ?: "tpl-${UUID.randomUUID()}",
            name = cleanName,
            defaultAmount = defaultAmount,
            flowType = flowType,
            expenseType = safeType.legacyType,
            kategoriId = kategoriId.ifBlank { DailyExpenseEngine.CAT_LAINNYA_ID },
            frequency = frequency,
            note = note.trim().take(200),
            lastUsedDateIso = existing?.lastUsedDateIso,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            expenseTypeKey = safeType.key
        )
        viewModelScope.launch {
            repository.upsertRecurringTemplate(template)
            emitMessage(if (existing == null) "Template rutin disimpan." else "Template rutin diperbarui.")
        }
        return null
    }

    fun deleteRecurringTemplate(templateId: String) {
        onUserInteraction()
        viewModelScope.launch {
            repository.deleteRecurringTemplate(templateId)
            emitMessage("Template rutin dihapus.")
        }
    }

    fun recordIncomeFromTemplate(
        templateId: String,
        amount: Long,
        dateIso: String
    ): String? {
        onUserInteraction()
        if (amount <= 0L) return "Masukkan nominal pemasukan lebih dari Rp 0."
        val targetDate = dateIso.ifBlank { AllocationEngine.todayIso() }
        launchSingleFlightTransaction {
            val result = repository.recordIncome(targetDate, amount)
            repository.markRecurringTemplateUsed(templateId, targetDate)
            _uiState.update {
                it.copy(
                    lastAllocationResult = result,
                    lastAllocationDateIso = targetDate
                )
            }
            emitMessage("Pemasukan rutin ${AllocationEngine.formatRupiah(amount)} dicatat & dibagi.")
        }
        return null
    }

    fun saveDailyCashClose(
        dateIso: String,
        openingCash: Long,
        actualCash: Long,
        note: String
    ): String? {
        onUserInteraction()
        if (openingCash < 0L || actualCash < 0L) {
            return "Nominal kas tidak valid."
        }
        val state = _uiState.value
        val cleanDate = dateIso.ifBlank { AllocationEngine.todayIso() }
        val summary = RecurringAndCashCloseEngine.calculateCashCloseSummary(
            dateIso = cleanDate,
            history = state.snapshot.history,
            dailyExpenses = state.dailyExpenses,
            openingCash = openingCash,
            savedClose = state.dailyCashCloses.find { it.dateIso == cleanDate }
        )
        val record = RecurringAndCashCloseEngine.buildCashCloseRecord(
            summary = summary,
            actualCash = actualCash,
            note = note
        )
        viewModelScope.launch {
            repository.saveDailyCashClose(record)
            val statusText = when {
                record.discrepancy == 0L -> "Tutup kas cocok pas!"
                record.discrepancy > 0L -> "Tutup kas tersimpan (lebih ${AllocationEngine.formatRupiah(record.discrepancy)})."
                else -> "Tutup kas tersimpan (kurang ${AllocationEngine.formatRupiah(-record.discrepancy)})."
            }
            emitMessage(statusText)
        }
        return null
    }

    fun deleteDailyCashClose(dateIso: String) {
        onUserInteraction()
        viewModelScope.launch {
            repository.deleteDailyCashClose(dateIso)
            emitMessage("Catatan tutup kas dihapus.")
        }
    }

    fun openDailyCashClose(dateIso: String = AllocationEngine.todayIso()) {
        onUserInteraction()
        _uiState.update {
            it.copy(
                isSidebarOpen = false,
                activeCashCloseDateIso = dateIso.ifBlank { AllocationEngine.todayIso() }
            )
        }
    }

    fun dismissDailyCashClose() {
        onUserInteraction()
        _uiState.update { it.copy(activeCashCloseDateIso = null) }
    }

    // ==================== PENCARIAN GLOBAL & EKSPOR LAPORAN ====================

    fun openGlobalSearch() {
        onUserInteraction()
        navigateToSidebar(AppDestination.GlobalSearch)
    }

    fun setGlobalSearchQuery(query: String) {
        onUserInteraction()
        _uiState.update { it.copy(globalSearchQuery = query.take(80)) }
    }

    fun setGlobalSearchKindFilter(kind: GlobalSearchKind?) {
        onUserInteraction()
        _uiState.update { it.copy(globalSearchKindFilter = kind) }
    }

    fun openGlobalSearchResult(result: GlobalSearchResult) {
        onUserInteraction()
        when (result.kind) {
            GlobalSearchKind.INCOME -> {
                val monthIso = result.dateIso.take(7)
                _uiState.update {
                    it.copy(
                        selectedReportSegment = ReportSegment.History,
                        reportPeriodMode = if (monthIso.length == 7) ReportPeriodMode.MONTH else ReportPeriodMode.ALL,
                        selectedMonthIso = if (monthIso.length == 7) monthIso else it.selectedMonthIso
                    )
                }
                selectTab(AppTab.Reports)
            }
            GlobalSearchKind.EXPENSE -> {
                val monthIso = result.dateIso.take(7)
                _uiState.update {
                    it.copy(
                        selectedExpenseMonthIso = if (monthIso.length == 7) monthIso else it.selectedExpenseMonthIso,
                        expenseTypeFilter = null,
                        expenseSourceFilterId = null,
                        expenseCategoryFilterId = null
                    )
                }
                selectTab(AppTab.Expenses)
            }
            GlobalSearchKind.NOTE -> {
                _uiState.update {
                    it.copy(
                        noteSearchQuery = result.title.take(60),
                        selectedNoteCategoryFilter = null
                    )
                }
                navigateToSidebar(AppDestination.DailyNotes)
            }
            GlobalSearchKind.REMINDER -> {
                val debtType = ReminderType.entries.find { it.key == result.secondaryId }
                if (debtType != null && debtType.isDebtOrReceivable) {
                    openDebtsAndReceivables(debtType)
                } else {
                    setReminderFilter(null)
                    selectTab(AppTab.Tasks)
                }
            }
            GlobalSearchKind.CASH_CLOSE -> {
                val monthIso = result.dateIso.take(7)
                _uiState.update {
                    it.copy(
                        selectedReportSegment = ReportSegment.Summary,
                        reportPeriodMode = if (monthIso.length == 7) ReportPeriodMode.MONTH else ReportPeriodMode.ALL,
                        selectedMonthIso = if (monthIso.length == 7) monthIso else it.selectedMonthIso
                    )
                }
                selectTab(AppTab.Reports)
                openDailyCashClose(result.dateIso)
            }
        }
    }

    fun buildActivePeriodReportText(): String {
        val state = _uiState.value
        return ReportAnalyticsAndSearchEngine.buildPeriodReportText(
            snapshot = state.snapshot,
            dailyExpenses = state.dailyExpenses,
            categories = state.expenseCategories,
            cashCloses = state.dailyCashCloses,
            reportRange = state.activeReportDateRange
        )
    }

    fun buildSuggestedReportFilename(extension: String): String {
        val range = _uiState.value.activeReportDateRange
        val slug = range.displayLabel
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { AllocationEngine.todayIso() }
        return "laporan-atur-duit-$slug.$extension"
    }

    // ==================== PEMBARUAN APLIKASI (GITHUB RELEASES) ====================

    fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        onUserInteraction()
        val updated = _uiState.value.appUpdateConfig.copy(
            repoSlug = AppUpdateEngine.DEFAULT_REPO_SLUG,
            autoCheckEnabled = enabled
        )
        appUpdateStorage.saveConfig(updated)
        _uiState.update { it.copy(appUpdateConfig = updated) }
        if (enabled && _uiState.value.appUpdateStatus is AppUpdateStatus.Idle) {
            checkForAppUpdate(silent = true)
        }
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_uiState.value.appUpdateStatus is AppUpdateStatus.Checking) return
        viewModelScope.launch {
            performAppUpdateCheck(silent = silent)
        }
    }

    private suspend fun performAppUpdateCheck(silent: Boolean) {
        val state = _uiState.value
        val slug = AppUpdateEngine.DEFAULT_REPO_SLUG
        if (state.appUpdateStatus is AppUpdateStatus.Checking) return

        val previousStatus = state.appUpdateStatus
        val hasCachedReadyApk = state.appUpdateDownloadState is AppUpdateDownloadState.ReadyToInstall &&
            previousStatus is AppUpdateStatus.UpdateAvailable

        if (!silent || !hasCachedReadyApk) {
            _uiState.update { it.copy(appUpdateStatus = AppUpdateStatus.Checking) }
        }
        val now = System.currentTimeMillis()
        try {
            val result = appUpdateChecker.fetchLatestRelease(
                repoSlug = slug,
                preferDebugApk = preferDebugApkProvider()
            )
            val currentVersion = currentVersionProvider().ifBlank { "1.0" }

            result.fold(
                onSuccess = { release ->
                    val baseCfg = _uiState.value.appUpdateConfig.copy(
                        repoSlug = slug,
                        lastCheckedMillis = now
                    )
                    val isNewer = AppUpdateEngine.isNewerVersion(release.tagName, currentVersion)
                    if (isNewer) {
                        val isDismissed = if (!silent) {
                            false
                        } else {
                            baseCfg.dismissedVersionTag.equals(release.tagName, ignoreCase = true)
                        }
                        val currentDl = _uiState.value.appUpdateDownloadState
                        val matchingReady = AppUpdatePersistenceHelper.hasMatchingReadyApk(
                            config = baseCfg,
                            currentDownloadState = currentDl,
                            targetTagName = release.tagName,
                            targetFileName = release.apkFileName,
                            fileValidator = apkFileValidator
                        )
                        val shouldKeepInFlight = currentDl is AppUpdateDownloadState.Downloading ||
                            currentDl is AppUpdateDownloadState.VerifyingIntegrity ||
                            currentDl is AppUpdateDownloadState.PreparingInstall

                        val nextCfg = if (matchingReady == null &&
                            !shouldKeepInFlight &&
                            (baseCfg.downloadedTagName.isNotBlank() || baseCfg.downloadedFilePath.isNotBlank())
                        ) {
                            deleteApkFileQuietly(baseCfg.downloadedFilePath)
                            AppUpdatePersistenceHelper.clearDownloadedMetadata(baseCfg)
                        } else {
                            baseCfg
                        }.let { cfg ->
                            if (!silent && cfg.dismissedVersionTag.isNotEmpty()) {
                                cfg.copy(dismissedVersionTag = "")
                            } else {
                                cfg
                            }
                        }
                        appUpdateStorage.saveConfig(nextCfg)

                        val nextDl = when {
                            matchingReady != null -> matchingReady
                            shouldKeepInFlight -> currentDl
                            else -> AppUpdateDownloadState.Idle
                        }

                        _uiState.update {
                            it.copy(
                                appUpdateConfig = nextCfg,
                                appUpdateStatus = AppUpdateStatus.UpdateAvailable(
                                    currentVersion = currentVersion,
                                    release = release,
                                    isDismissed = isDismissed,
                                    checkedAtMillis = now
                                ),
                                appUpdateDownloadState = nextDl
                            )
                        }
                        if (!silent) {
                            if (matchingReady != null) {
                                emitMessage("Pembaruan ${release.tagName} sudah terunduh dan siap dipasang.")
                            } else {
                                emitMessage("Versi baru ${release.tagName} tersedia!")
                            }
                        }
                    } else {
                        appUpdateDownloadJob?.cancel()
                        appUpdateDownloadJob = null
                        deleteApkFileQuietly(baseCfg.downloadedFilePath)
                        val cleanedCfg = AppUpdatePersistenceHelper.clearDownloadedMetadata(baseCfg)
                        appUpdateStorage.saveConfig(cleanedCfg)
                        _uiState.update {
                            it.copy(
                                appUpdateConfig = cleanedCfg,
                                appUpdateStatus = AppUpdateStatus.UpToDate(
                                    currentVersion = currentVersion,
                                    latestTag = release.tagName,
                                    checkedAtMillis = now
                                ),
                                appUpdateDownloadState = AppUpdateDownloadState.Idle,
                                appUpdateConflict = null
                            )
                        }
                        if (!silent) {
                            emitMessage("Aplikasi sudah versi terbaru ($currentVersion).")
                        }
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Gagal memeriksa pembaruan."
                    _uiState.update {
                        val currentDl = it.appUpdateDownloadState
                        val keepCachedUpdate = silent &&
                            previousStatus is AppUpdateStatus.UpdateAvailable &&
                            (currentDl is AppUpdateDownloadState.ReadyToInstall ||
                                currentDl is AppUpdateDownloadState.PreparingInstall)
                        it.copy(
                            appUpdateStatus = when {
                                keepCachedUpdate -> previousStatus
                                silent -> AppUpdateStatus.Idle
                                else -> AppUpdateStatus.Error(message = msg, checkedAtMillis = now)
                            }
                        )
                    }
                    if (!silent) {
                        emitMessage(msg)
                    }
                }
            )
        } catch (ce: CancellationException) {
            if (_uiState.value.appUpdateStatus is AppUpdateStatus.Checking) {
                _uiState.update { stateAfterCancel ->
                    val currentDl = stateAfterCancel.appUpdateDownloadState
                    val keepCachedUpdate = silent &&
                        previousStatus is AppUpdateStatus.UpdateAvailable &&
                        (currentDl is AppUpdateDownloadState.ReadyToInstall ||
                            currentDl is AppUpdateDownloadState.PreparingInstall)
                    stateAfterCancel.copy(
                        appUpdateStatus = if (keepCachedUpdate) previousStatus else AppUpdateStatus.Idle
                    )
                }
            }
            throw ce
        }
    }

    fun startInAppUpdate(
        onOpenBrowserFallback: (String) -> Unit,
        onReadyToInstall: (String) -> Unit
    ) {
        onUserInteraction()
        val status = _uiState.value.appUpdateStatus as? AppUpdateStatus.UpdateAvailable ?: return
        val release = status.release
        val currentDl = _uiState.value.appUpdateDownloadState
        if (currentDl is AppUpdateDownloadState.Downloading ||
            currentDl is AppUpdateDownloadState.VerifyingIntegrity ||
            currentDl is AppUpdateDownloadState.PreparingInstall
        ) {
            return
        }

        val matchingReady = AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = _uiState.value.appUpdateConfig,
            currentDownloadState = currentDl,
            targetTagName = release.tagName,
            targetFileName = release.apkFileName,
            fileValidator = apkFileValidator
        )
        if (matchingReady != null) {
            _uiState.update { it.copy(appUpdateDownloadState = matchingReady) }
            onReadyToInstall(matchingReady.filePath)
            return
        }

        val apkUrl = release.apkDownloadUrl
            ?.takeIf { it.isNotBlank() && !it.startsWith("cached://") }
        if (apkUrl == null) {
            onOpenBrowserFallback(release.htmlUrl)
            return
        }

        val targetFileName = release.apkFileName?.takeIf { it.isNotBlank() }
            ?: "atur-duit-harian-${release.tagName}.apk"

        appUpdateDownloadJob?.cancel()
        _uiState.update {
            it.copy(
                appUpdateDownloadState = AppUpdateDownloadState.Downloading(
                    tagName = release.tagName,
                    fileName = targetFileName,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes
                ),
                appUpdateConflict = null
            )
        }

        appUpdateDownloadJob = viewModelScope.launch {
            val result = appUpdateDownloader.downloadApk(
                downloadUrl = apkUrl,
                fileName = targetFileName,
                expectedSizeBytes = release.apkSizeBytes
            ) { downloaded, total ->
                _uiState.update { state ->
                    if (state.appUpdateDownloadState is AppUpdateDownloadState.Downloading) {
                        state.copy(
                            appUpdateDownloadState = AppUpdateDownloadState.Downloading(
                                tagName = release.tagName,
                                fileName = targetFileName,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                        )
                    } else {
                        state
                    }
                }
            }

            result.fold(
                onSuccess = { path ->
                    _uiState.update {
                        it.copy(
                            appUpdateDownloadState = AppUpdateDownloadState.VerifyingIntegrity(
                                tagName = release.tagName,
                                fileName = targetFileName
                            )
                        )
                    }
                    val computedSha256 = withContext(Dispatchers.IO) {
                        apkSha256Computer(path)?.let { AppUpdateEngine.normalizeSha256Hex(it) }
                    }
                    val expectedSha256 = AppUpdateEngine.normalizeSha256Hex(release.apkSha256)
                    if (expectedSha256 != null &&
                        (computedSha256 == null || !computedSha256.equals(expectedSha256, ignoreCase = true))
                    ) {
                        deleteApkFileQuietly(path)
                        val cleanedCfg = AppUpdatePersistenceHelper.clearDownloadedMetadata(_uiState.value.appUpdateConfig)
                        appUpdateStorage.saveConfig(cleanedCfg)
                        val errMsg = "Verifikasi SHA-256 gagal: berkas APK rusak atau tidak cocok dengan rilis resmi. Silakan unduh ulang."
                        _uiState.update {
                            it.copy(
                                appUpdateConfig = cleanedCfg,
                                appUpdateDownloadState = AppUpdateDownloadState.Error(errMsg)
                            )
                        }
                        emitMessage(errMsg)
                        return@fold
                    }

                    val verified = expectedSha256 != null && computedSha256 != null
                    val actualSize = File(path)
                        .takeIf { it.isFile }
                        ?.length()
                        ?.takeIf { it > 0L }
                        ?: (release.apkSizeBytes ?: 0L)
                    val updatedCfg = _uiState.value.appUpdateConfig.copy(
                        downloadedTagName = release.tagName,
                        downloadedFileName = targetFileName,
                        downloadedFilePath = path,
                        downloadedSizeBytes = actualSize,
                        pendingInstallTagName = "",
                        downloadedSha256 = computedSha256.orEmpty(),
                        isSha256Verified = verified
                    )
                    appUpdateStorage.saveConfig(updatedCfg)
                    _uiState.update {
                        it.copy(
                            appUpdateConfig = updatedCfg,
                            appUpdateDownloadState = AppUpdateDownloadState.ReadyToInstall(
                                tagName = release.tagName,
                                fileName = targetFileName,
                                filePath = path,
                                sha256Hex = computedSha256.orEmpty(),
                                isSha256Verified = verified
                            )
                        )
                    }
                    onReadyToInstall(path)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Gagal mengunduh file APK."
                    _uiState.update {
                        it.copy(appUpdateDownloadState = AppUpdateDownloadState.Error(msg))
                    }
                    emitMessage(msg)
                }
            )
        }
    }

    fun cancelInAppUpdateDownload() {
        onUserInteraction()
        appUpdateDownloadJob?.cancel()
        appUpdateDownloadJob = null
        _uiState.update { it.copy(appUpdateDownloadState = AppUpdateDownloadState.Idle) }
        emitMessage("Unduhan pembaruan dibatalkan.")
    }

    fun installReadyAppUpdate(
        onReadyToInstall: (String) -> Unit,
        onOpenBrowserFallback: (String) -> Unit
    ) {
        onUserInteraction()
        val state = _uiState.value
        val activeRelease = (state.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)?.release
        val targetTag = activeRelease?.tagName ?: state.appUpdateConfig.downloadedTagName
        val targetFile = activeRelease?.apkFileName ?: state.appUpdateConfig.downloadedFileName.takeIf { it.isNotBlank() }
        val ready = when (val dl = state.appUpdateDownloadState) {
            is AppUpdateDownloadState.ReadyToInstall -> dl.takeIf {
                val matchesReleaseTag = targetTag.isBlank() || dl.tagName.equals(targetTag, ignoreCase = true)
                val matchesReleaseFile = targetFile.isNullOrBlank() || dl.fileName.equals(targetFile, ignoreCase = true)
                val expectedSize = if (state.appUpdateConfig.downloadedTagName.equals(dl.tagName, ignoreCase = true)) {
                    state.appUpdateConfig.downloadedSizeBytes
                } else {
                    0L
                }
                matchesReleaseTag && matchesReleaseFile && apkFileValidator(dl.filePath, expectedSize)
            }
            else -> {
                if (targetTag.isNotBlank()) {
                    AppUpdatePersistenceHelper.hasMatchingReadyApk(
                        config = state.appUpdateConfig,
                        currentDownloadState = dl,
                        targetTagName = targetTag,
                        targetFileName = targetFile,
                        fileValidator = apkFileValidator
                    )
                } else {
                    null
                }
            }
        }
        if (ready != null) {
            _uiState.update { it.copy(appUpdateDownloadState = ready) }
            onReadyToInstall(ready.filePath)
        } else {
            deleteApkFileQuietly(state.appUpdateConfig.downloadedFilePath)
            val cleaned = AppUpdatePersistenceHelper.clearDownloadedMetadata(state.appUpdateConfig)
            appUpdateStorage.saveConfig(cleaned)
            _uiState.update {
                it.copy(
                    appUpdateConfig = cleaned,
                    appUpdateDownloadState = AppUpdateDownloadState.Idle
                )
            }
            startInAppUpdate(
                onOpenBrowserFallback = onOpenBrowserFallback,
                onReadyToInstall = onReadyToInstall
            )
        }
    }

    fun switchToAlternateApkAndUpdate(
        asset: ReleaseApkAsset,
        onOpenBrowserFallback: (String) -> Unit,
        onReadyToInstall: (String) -> Unit
    ) {
        onUserInteraction()
        val status = _uiState.value.appUpdateStatus as? AppUpdateStatus.UpdateAvailable ?: return
        val nextRelease = status.release.withSelectedApkAsset(asset)
        val cfg = _uiState.value.appUpdateConfig
        deleteApkFileQuietly(cfg.downloadedFilePath)
        val cleanedCfg = AppUpdatePersistenceHelper.clearDownloadedMetadata(cfg)
        appUpdateStorage.saveConfig(cleanedCfg)
        _uiState.update {
            it.copy(
                appUpdateConfig = cleanedCfg,
                appUpdateStatus = status.copy(release = nextRelease),
                appUpdateDownloadState = AppUpdateDownloadState.Idle,
                appUpdateConflict = null
            )
        }
        startInAppUpdate(
            onOpenBrowserFallback = onOpenBrowserFallback,
            onReadyToInstall = onReadyToInstall
        )
    }

    fun redownloadCurrentUpdate(
        onOpenBrowserFallback: (String) -> Unit,
        onReadyToInstall: (String) -> Unit
    ) {
        onUserInteraction()
        val cfg = _uiState.value.appUpdateConfig
        deleteApkFileQuietly(cfg.downloadedFilePath)
        val cleanedCfg = AppUpdatePersistenceHelper.clearDownloadedMetadata(cfg)
        appUpdateStorage.saveConfig(cleanedCfg)
        _uiState.update {
            it.copy(
                appUpdateConfig = cleanedCfg,
                appUpdateDownloadState = AppUpdateDownloadState.Idle,
                appUpdateConflict = null
            )
        }
        val status = _uiState.value.appUpdateStatus as? AppUpdateStatus.UpdateAvailable
        val hasDirectUrl = status?.release?.apkDownloadUrl
            ?.takeIf { it.isNotBlank() && !it.startsWith("cached://") } != null
        if (status != null && hasDirectUrl) {
            startInAppUpdate(
                onOpenBrowserFallback = onOpenBrowserFallback,
                onReadyToInstall = onReadyToInstall
            )
        } else {
            checkForAppUpdate(silent = false)
        }
    }

    fun markPendingInstallPermission(tagName: String) {
        val resolvedTag = tagName.ifBlank { _uiState.value.appUpdateConfig.downloadedTagName }
        val updatedCfg = _uiState.value.appUpdateConfig.copy(pendingInstallTagName = resolvedTag)
        appUpdateStorage.saveConfig(updatedCfg)
        _uiState.update { it.copy(appUpdateConfig = updatedCfg) }
    }

    fun clearPendingInstallPermission() {
        if (_uiState.value.appUpdateConfig.pendingInstallTagName.isEmpty()) return
        val updatedCfg = _uiState.value.appUpdateConfig.copy(pendingInstallTagName = "")
        appUpdateStorage.saveConfig(updatedCfg)
        _uiState.update { it.copy(appUpdateConfig = updatedCfg) }
    }

    fun consumePendingInstallIfReady(): String? {
        val state = _uiState.value
        val pendingTag = state.appUpdateConfig.pendingInstallTagName
        if (pendingTag.isBlank()) return null

        val cleanedCfg = state.appUpdateConfig.copy(pendingInstallTagName = "")
        appUpdateStorage.saveConfig(cleanedCfg)
        _uiState.update { it.copy(appUpdateConfig = cleanedCfg) }

        val targetFile = (state.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)
            ?.release
            ?.apkFileName
            ?: cleanedCfg.downloadedFileName.takeIf { it.isNotBlank() }

        val match = AppUpdatePersistenceHelper.hasMatchingReadyApk(
            config = cleanedCfg,
            currentDownloadState = state.appUpdateDownloadState,
            targetTagName = pendingTag,
            targetFileName = targetFile,
            fileValidator = apkFileValidator
        )
        return match?.filePath
    }

    fun setUpdatePreparingInstall(tagName: String, fileName: String, filePath: String) {
        _uiState.update { state ->
            val currentReady = state.appUpdateDownloadState as? AppUpdateDownloadState.ReadyToInstall
            val sha256Hex = currentReady?.sha256Hex?.takeIf { it.isNotBlank() }
                ?: state.appUpdateConfig.downloadedSha256
            val verified = currentReady?.isSha256Verified ?: state.appUpdateConfig.isSha256Verified
            state.copy(
                appUpdateDownloadState = AppUpdateDownloadState.PreparingInstall(
                    tagName = tagName,
                    fileName = fileName,
                    filePath = filePath,
                    sha256Hex = sha256Hex,
                    isSha256Verified = verified
                )
            )
        }
    }

    fun resetPreparingInstallToReady() {
        _uiState.update { state ->
            val dl = state.appUpdateDownloadState
            if (dl is AppUpdateDownloadState.PreparingInstall) {
                state.copy(
                    appUpdateDownloadState = AppUpdateDownloadState.ReadyToInstall(
                        tagName = dl.tagName,
                        fileName = dl.fileName,
                        filePath = dl.filePath,
                        sha256Hex = dl.sha256Hex,
                        isSha256Verified = dl.isSha256Verified
                    )
                )
            } else {
                state
            }
        }
    }

    fun clearDownloadedApkAndReset() {
        onUserInteraction()
        val cfg = _uiState.value.appUpdateConfig
        val readyPath = (_uiState.value.appUpdateDownloadState as? AppUpdateDownloadState.ReadyToInstall)?.filePath
        deleteApkFileQuietly(cfg.downloadedFilePath)
        if (!readyPath.isNullOrBlank() && readyPath != cfg.downloadedFilePath) {
            deleteApkFileQuietly(readyPath)
        }
        val cleaned = AppUpdatePersistenceHelper.clearDownloadedMetadata(cfg)
        appUpdateStorage.saveConfig(cleaned)
        _uiState.update {
            it.copy(
                appUpdateConfig = cleaned,
                appUpdateDownloadState = AppUpdateDownloadState.Idle,
                appUpdateConflict = null
            )
        }
        emitMessage("Berkas APK tersimpan dihapus. Anda dapat mengunduh ulang kapan saja.")
    }

    fun reportUpdateArchiveError(message: String) {
        val cfg = _uiState.value.appUpdateConfig
        deleteApkFileQuietly(cfg.downloadedFilePath)
        val cleaned = AppUpdatePersistenceHelper.clearDownloadedMetadata(cfg)
        appUpdateStorage.saveConfig(cleaned)
        _uiState.update {
            it.copy(
                appUpdateConfig = cleaned,
                appUpdateDownloadState = AppUpdateDownloadState.Error(message),
                appUpdateConflict = null
            )
        }
        emitMessage(message)
    }

    fun showUpdateConflict(conflict: AppUpdateConflictState) {
        resetPreparingInstallToReady()
        _uiState.update { it.copy(appUpdateConflict = conflict) }
    }

    fun dismissUpdateConflict() {
        _uiState.update { it.copy(appUpdateConflict = null) }
    }

    private fun handleAppUpdateInstallEvent(event: AppUpdateInstallEvent) {
        when (event) {
            AppUpdateInstallEvent.UserActionPrompted -> {
                resetPreparingInstallToReady()
            }
            AppUpdateInstallEvent.Succeeded -> {
                val cfg = _uiState.value.appUpdateConfig
                deleteApkFileQuietly(cfg.downloadedFilePath)
                val cleaned = AppUpdatePersistenceHelper.clearDownloadedMetadata(cfg)
                appUpdateStorage.saveConfig(cleaned)
                _uiState.update {
                    it.copy(
                        appUpdateConfig = cleaned,
                        appUpdateDownloadState = AppUpdateDownloadState.Idle,
                        appUpdateConflict = null
                    )
                }
                emitMessage("Pembaruan berhasil dipasang.")
            }
            is AppUpdateInstallEvent.Conflict -> {
                resetPreparingInstallToReady()
                val state = _uiState.value
                val ready = state.appUpdateDownloadState as? AppUpdateDownloadState.ReadyToInstall
                val filePath = ready?.filePath ?: state.appUpdateConfig.downloadedFilePath
                val fileName = ready?.fileName ?: state.appUpdateConfig.downloadedFileName
                val tagName = ready?.tagName ?: state.appUpdateConfig.downloadedTagName
                val release = (state.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)?.release
                val alternateAsset = release?.findAlternateApkAsset(fileName)
                val detailedMessage = if (alternateAsset != null) {
                    "${event.message} Rilis ini juga menyediakan varian ${alternateAsset.variant.label} (${alternateAsset.fileName}) yang dapat diunduh dan dipasang tanpa menghapus data."
                } else {
                    event.message
                }
                if (filePath.isNotBlank()) {
                    _uiState.update {
                        it.copy(
                            appUpdateConflict = AppUpdateConflictState(
                                tagName = tagName.ifBlank { "Rilis Baru" },
                                fileName = fileName.ifBlank { "update.apk" },
                                filePath = filePath,
                                isSignatureMismatch = true,
                                installedVersionName = currentVersionProvider().ifBlank { "1.0" },
                                installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                                apkVersionName = AppUpdateEngine.stripVersionPrefix(tagName).ifBlank { "?" },
                                apkVersionCode = 0L,
                                reasonMessage = detailedMessage,
                                alternateAsset = alternateAsset
                            )
                        )
                    }
                } else {
                    emitMessage(detailedMessage)
                }
            }
            AppUpdateInstallEvent.Aborted -> {
                resetPreparingInstallToReady()
                emitMessage("Pemasangan pembaruan dibatalkan.")
            }
            is AppUpdateInstallEvent.Failed -> {
                resetPreparingInstallToReady()
                emitMessage(event.message)
            }
        }
    }

    private fun deleteApkFileQuietly(path: String) {
        if (path.isNotBlank()) {
            runCatching { File(path).delete() }
        }
    }

    fun dismissAppUpdateBanner() {
        onUserInteraction()
        val status = _uiState.value.appUpdateStatus
        if (status is AppUpdateStatus.UpdateAvailable) {
            val updatedCfg = _uiState.value.appUpdateConfig.copy(
                dismissedVersionTag = status.release.tagName
            )
            appUpdateStorage.saveConfig(updatedCfg)
            _uiState.update {
                it.copy(
                    appUpdateConfig = updatedCfg,
                    appUpdateStatus = status.copy(isDismissed = true)
                )
            }
        }
    }

    fun refreshWidgetSettings() {
        val loaded = widgetCoordinator.readSettings()
        _uiState.update { it.copy(widgetSettings = loaded) }
    }

    fun setWidgetBalanceHidden(hidden: Boolean) {
        onUserInteraction()
        widgetCoordinator.setBalanceHidden(hidden)
        _uiState.update { it.copy(widgetSettings = widgetCoordinator.readSettings()) }
        emitMessage(if (hidden) "Saldo di widget disembunyikan." else "Saldo di widget ditampilkan kembali.")
    }

    fun setWidgetThemeMode(mode: WidgetThemeMode) {
        onUserInteraction()
        widgetCoordinator.setThemeMode(mode)
        _uiState.update { it.copy(widgetSettings = widgetCoordinator.readSettings()) }
    }

    fun setWidgetMainSummaryStyle(style: WidgetMainSummaryStyle) {
        onUserInteraction()
        widgetCoordinator.setMainSummaryStyle(style)
        _uiState.update { it.copy(widgetSettings = widgetCoordinator.readSettings()) }
    }

    fun refreshAllHomeWidgets() {
        onUserInteraction()
        onSnapshotSynced(_uiState.value.snapshot)
        onRemindersSynced(_uiState.value.reminders)
        onNotesSynced(_uiState.value.dailyNotes)
        widgetCoordinator.refreshAllWidgets()
        _uiState.update { it.copy(widgetSettings = widgetCoordinator.readSettings()) }
        emitMessage("Semua widget layar utama diperbarui.")
    }

    fun requestPinHomeWidget(variant: WidgetVariant): Boolean {
        onUserInteraction()
        val launched = widgetCoordinator.requestPinWidget(variant)
        if (launched) {
            _uiState.update { it.copy(widgetSettings = widgetCoordinator.readSettings()) }
        }
        return launched
    }

    fun notifyMessage(message: String) {
        emitMessage(message)
    }

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _events.emit(UiMessageEvent.ShowMessage(message))
        }
    }

    class Factory(
        private val repository: AturDuitRepository,
        private val notificationService: NotificationService,
        private val appLockService: AppLockService,
        private val aiConfigStorage: AiConfigStorage = InMemoryAiConfigStorage(),
        private val financialAdviceProvider: FinancialAdviceProvider = FirebaseFinancialAdviceService(aiConfigStorage),
        private val aiQuickExpenseProvider: AiQuickExpenseProvider = FirebaseAiQuickExpenseService(aiConfigStorage),
        private val themePreferenceStorage: ThemePreferenceStorage = InMemoryThemePreferenceStorage(),
        private val appUpdateStorage: AppUpdateStorage = InMemoryAppUpdateStorage(),
        private val appUpdateChecker: AppUpdateChecker = GitHubAppUpdateChecker(),
        private val appUpdateDownloader: AppUpdateDownloader = NoOpAppUpdateDownloader(),
        private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
        private val preferDebugApkProvider: () -> Boolean = { false },
        private val apkFileValidator: (path: String, expectedSizeBytes: Long) -> Boolean = { path, expectedSize ->
            val file = File(path)
            file.isFile && file.length() > 0L && (expectedSize <= 0L || file.length() == expectedSize)
        },
        private val apkSha256Computer: (path: String) -> String? = { path ->
            AppUpdateIntegrityVerifier.computeFileSha256Hex(path)
        },
        private val onSnapshotSynced: (AppDataSnapshot) -> Unit = {},
        private val onRemindersSynced: (List<ReminderItem>) -> Unit = {},
        private val onNotesSynced: (List<DailyNote>) -> Unit = {},
        private val widgetCoordinator: WidgetPlatformCoordinator = NoOpWidgetPlatformCoordinator(),
        private val minRefreshDurationMillis: Long = 280L
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AturDuitViewModel::class.java)) {
                return AturDuitViewModel(
                    repository = repository,
                    notificationService = notificationService,
                    appLockService = appLockService,
                    aiConfigStorage = aiConfigStorage,
                    financialAdviceProvider = financialAdviceProvider,
                    aiQuickExpenseProvider = aiQuickExpenseProvider,
                    themePreferenceStorage = themePreferenceStorage,
                    appUpdateStorage = appUpdateStorage,
                    appUpdateChecker = appUpdateChecker,
                    appUpdateDownloader = appUpdateDownloader,
                    currentVersionProvider = currentVersionProvider,
                    preferDebugApkProvider = preferDebugApkProvider,
                    apkFileValidator = apkFileValidator,
                    apkSha256Computer = apkSha256Computer,
                    onSnapshotSynced = onSnapshotSynced,
                    onRemindersSynced = onRemindersSynced,
                    onNotesSynced = onNotesSynced,
                    widgetCoordinator = widgetCoordinator,
                    minRefreshDurationMillis = minRefreshDurationMillis
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
