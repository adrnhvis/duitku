package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.util.UUID
import com.example.ai.FinancialAdviceProvider
import com.example.ai.FirebaseFinancialAdviceService
import com.example.data.repository.AturDuitRepository
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.FiredReminderAlert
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
import com.example.security.PinVerifyOutcome
import com.example.ui.components.AiAdviceUiState
import kotlinx.coroutines.CancellationException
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

enum class AppTab(val label: String) {
    Home("Beranda"),
    Positions("Pos"),
    Reminders("Pengingat"),
    Reports("Laporan"),
    Settings("Pengaturan")
}

enum class ReportSegment(val label: String) {
    History("Riwayat"),
    Expenses("Pengeluaran"),
    Summary("Ringkasan")
}

data class BuiltInTestCaseResult(
    val amount: Long,
    val result: AllocationResult
)

data class AturDuitUiState(
    val isLoading: Boolean = true,
    val activeTab: AppTab = AppTab.Home,
    val lastMainTab: AppTab = AppTab.Home,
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
    val selectedMonthIso: String = AllocationEngine.currentMonthIso(),
    val selectedWeekStartIso: String = AllocationEngine.weekRangeForDate(AllocationEngine.todayIso()).first,
    val reportPeriodMode: ReportPeriodMode = ReportPeriodMode.MONTH,
    val builtInTestResults: List<BuiltInTestCaseResult> = emptyList(),
    // Isolated Reminder & Notification State
    val reminders: List<ReminderItem> = emptyList(),
    val reminderFilterType: ReminderType? = null,
    val reminderCheckNowMillis: Long = System.currentTimeMillis(),
    val activeBannerAlert: FiredReminderAlert? = null,
    val missedRemindersOnLaunch: List<FiredReminderAlert> = emptyList(),
    val notificationPermissionStatus: NotificationPermissionStatus = NotificationPermissionStatus.DENIED,
    val scheduledNotificationCount: Int = 0,
    // Isolated App Lock State (never exported)
    val appLockState: AppLockState = AppLockState(),
    val lockErrorMessage: String? = null,
    val lockoutRemainingSeconds: Int = 0,
    // Catatan Pengeluaran Harian & Kategori (murni catatan)
    val dailyExpenses: List<DailyExpenseRecord> = emptyList(),
    val expenseCategories: List<ExpenseCategory> = DailyExpenseEngine.defaultCategories(),
    val selectedExpenseMonthIso: String = AllocationEngine.currentMonthIso(),
    val expenseTypeFilter: DailyExpenseType? = null,
    val expenseCategoryFilterId: String? = null,
    // AI Personalized Financial Advice
    val aiAdviceState: AiAdviceUiState = AiAdviceUiState.Idle
) {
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
    private val financialAdviceProvider: FinancialAdviceProvider = FirebaseFinancialAdviceService()
) : ViewModel() {

    private val initialLockState = appLockService.loadInitialState()

    private val _uiState = MutableStateFlow(
        AturDuitUiState(
            notificationPermissionStatus = notificationService.permissionStatus.value,
            appLockState = initialLockState,
            lockoutRemainingSeconds = appLockService.remainingLockoutSeconds()
        )
    )
    val uiState: StateFlow<AturDuitUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiMessageEvent>()
    val events: SharedFlow<UiMessageEvent> = _events.asSharedFlow()

    private var backgroundedAtMillis: Long = 0L
    private var lastUserInteractionMillis: Long = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            checkMissedRemindersOnStartup()
            notificationService.rescheduleAll()
            notificationService.startPolling(viewModelScope)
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
                        state.copy(
                            lockoutRemainingSeconds = remainingCooldown,
                            appLockState = nextLockState,
                            lockErrorMessage = if (remainingCooldown == 0 && currentState.lockoutRemainingSeconds > 0) {
                                null
                            } else {
                                state.lockErrorMessage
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
            }
        }

        viewModelScope.launch {
            repository.remindersFlow.collect { reminders ->
                _uiState.update { state ->
                    state.copy(reminders = reminders)
                }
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
            notificationService.permissionStatus.collect { status ->
                _uiState.update { it.copy(notificationPermissionStatus = status) }
            }
        }

        viewModelScope.launch {
            notificationService.scheduledCount.collect { count ->
                _uiState.update { it.copy(scheduledNotificationCount = count) }
            }
        }

        viewModelScope.launch {
            notificationService.bannerAlerts.collect { alert ->
                _uiState.update {
                    it.copy(
                        activeBannerAlert = alert,
                        reminderCheckNowMillis = System.currentTimeMillis()
                    )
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

    fun selectTab(tab: AppTab) {
        onUserInteraction()
        _uiState.update { state ->
            val rememberedMain = if (tab != AppTab.Settings) tab else state.lastMainTab
            state.copy(
                activeTab = tab,
                lastMainTab = rememberedMain
            )
        }
    }

    fun navigateBackFromSettings() {
        onUserInteraction()
        _uiState.update { state ->
            val target = if (state.lastMainTab != AppTab.Settings) state.lastMainTab else AppTab.Home
            state.copy(activeTab = target)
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
        val income = state.incomeInput.toLongOrNull()
        if (state.incomeInput.isBlank() || income == null || income < 0L) {
            emitMessage("Masukkan nominal pendapatan yang valid (minimal Rp 0).")
            return
        }

        viewModelScope.launch {
            val dateIso = state.selectedDateIso
            val result = repository.recordIncome(dateIso, income)
            _uiState.update {
                it.copy(
                    lastAllocationResult = result,
                    lastAllocationDateIso = dateIso,
                    incomeInput = ""
                )
            }
        }
    }

    fun coverShortfallsFromBuffer() {
        viewModelScope.launch {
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
        val state = _uiState.value
        val available = when (posId) {
            AllocationEngine.BUFFER_POS_ID -> state.snapshot.bufferBalance
            AllocationEngine.JAJAN_POS_ID -> state.snapshot.jajanBalance
            else -> state.snapshot.positions.find { it.id == posId }?.balance ?: 0L
        }
        if (amount > available) {
            emitMessage("Jumlah melebihi saldo tersedia (${AllocationEngine.formatRupiah(available)}).")
            return
        }

        viewModelScope.launch {
            repository.spendFromTarget(posId, amount, dateIso, note.trim())
            emitMessage("Berhasil mencatat pengeluaran sebesar ${AllocationEngine.formatRupiah(amount)}.")
        }
    }

    fun deleteExpenseEntry(expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpenseEntry(expenseId)
            emitMessage("Catatan pengeluaran dihapus dan saldo pos dikembalikan.")
        }
    }

    // ==================== CATATAN PENGELUARAN HARIAN & KATEGORI ====================

    fun openTodayExpensesInReports() {
        onUserInteraction()
        _uiState.update {
            it.copy(
                activeTab = AppTab.Reports,
                lastMainTab = AppTab.Reports,
                selectedReportSegment = ReportSegment.Expenses,
                selectedExpenseMonthIso = AllocationEngine.currentMonthIso(),
                expenseTypeFilter = null,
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

    fun setExpenseTypeFilter(type: DailyExpenseType?) {
        onUserInteraction()
        _uiState.update { it.copy(expenseTypeFilter = type) }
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
        catatan: String
    ): String? {
        val cleanName = nama.trim()
        if (cleanName.isEmpty()) return "Nama pengeluaran wajib diisi."
        if (nominal <= 0L) return "Masukkan nominal yang valid (lebih dari Rp 0)."
        val safeJenis = if (jenis == DailyExpenseType.POS) DailyExpenseType.PRIBADI else jenis
        val cleanDate = tanggal.ifBlank { AllocationEngine.todayIso() }

        val existing = editId?.let { id -> _uiState.value.dailyExpenses.find { it.id == id } }
        if (existing != null && existing.jenis == DailyExpenseType.POS) {
            return "Catatan otomatis Dari Pos terkunci dan tidak dapat diubah."
        }

        val recordId = existing?.id ?: "dexp-${UUID.randomUUID()}"
        val record = DailyExpenseRecord(
            id = recordId,
            tanggal = cleanDate,
            waktuDicatat = existing?.waktuDicatat ?: System.currentTimeMillis(),
            nama = cleanName,
            nominal = nominal,
            kategoriId = kategoriId.ifBlank { DailyExpenseEngine.CAT_LAINNYA_ID },
            jenis = safeJenis,
            catatan = catatan.trim(),
            sumberPosId = null,
            linkedPosExpenseId = null
        )

        viewModelScope.launch {
            repository.saveDailyExpense(record)
            if (existing == null) {
                _events.emit(UiMessageEvent.ShowUndoExpenseSaved(expenseId = recordId))
            } else {
                emitMessage("Catatan pengeluaran diperbarui.")
            }
        }
        return null
    }

    fun undoSavedDailyExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteDailyExpense(expenseId)
            emitMessage("Catatan pengeluaran diurungkan.")
        }
    }

    fun deleteDailyExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteDailyExpense(expenseId)
            emitMessage("Catatan pengeluaran dihapus.")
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
        viewModelScope.launch {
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

        viewModelScope.launch {
            repository.renameExpenseCategory(categoryId, newName.trim())
            emitMessage("Nama kategori diperbarui.")
        }
        return null
    }

    fun deleteExpenseCategory(categoryId: String, reassignTargetCategoryId: String) {
        val target = _uiState.value.expenseCategories.find { it.id == categoryId } ?: return
        if (!DailyExpenseEngine.canDeleteCategory(target)) {
            emitMessage("Kategori \"${target.nama}\" tidak dapat dihapus.")
            return
        }
        viewModelScope.launch {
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

    fun updateHistoryEntry(entryId: String, newDateIso: String, newIncome: Long) {
        if (newIncome < 0L) {
            emitMessage("Nominal pendapatan tidak valid.")
            return
        }
        viewModelScope.launch {
            repository.updateHistoryEntry(entryId, newDateIso, newIncome)
            _uiState.update { it.copy(lastAllocationResult = null, lastAllocationDateIso = null) }
            emitMessage("Entri riwayat diperbarui dan saldo disinkronkan.")
        }
    }

    fun deleteHistoryEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteHistoryEntry(entryId)
            _uiState.update { it.copy(lastAllocationResult = null, lastAllocationDateIso = null) }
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

    fun savePosition(
        editId: String?,
        name: String,
        percent: Double,
        priority: Int
    ): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Nama pos tidak boleh kosong."
        if (percent <= 0.0 || percent > 100.0) return "Persentase harus antara 0.01% hingga 100%."
        if (priority < 1) return "Prioritas minimal angka 1."

        val otherPercent = _uiState.value.snapshot.positions
            .filter { it.id != editId }
            .sumOf { it.percent }

        if (otherPercent + percent > 100.001) {
            val sisa = (100.0 - otherPercent).coerceAtLeast(0.0)
            return "Total persentase melebihi 100%! Maksimal tersisa: ${AllocationEngine.formatPercent(sisa)}."
        }

        viewModelScope.launch {
            repository.savePosition(editId, trimmed, percent, priority)
            emitMessage(if (editId == null) "Pos baru ditambahkan." else "Pos berhasil diperbarui.")
        }
        return null
    }

    fun deletePosition(posId: String) {
        if (_uiState.value.snapshot.positions.size <= 1) {
            emitMessage("Minimal harus ada 1 pos wajib.")
            return
        }
        viewModelScope.launch {
            repository.deletePosition(posId)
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
        viewModelScope.launch {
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

        viewModelScope.launch {
            repository.saveReminder(item)
            notificationService.rescheduleAll()
            _uiState.update { it.copy(reminderCheckNowMillis = System.currentTimeMillis()) }
            emitMessage(if (editId == null) "Pengingat baru disimpan." else "Pengingat diperbarui.")
        }
        return null
    }

    fun toggleReminderStatus(reminderId: String) {
        viewModelScope.launch {
            val nextRecurring = repository.toggleReminderStatus(reminderId)
            notificationService.rescheduleAll()
            if (nextRecurring != null) {
                emitMessage(
                    "Ditandai selesai! Jadwal berikutnya otomatis dibuat untuk ${AllocationEngine.formatIndonesianDate(nextRecurring.tanggalJatuhTempo)}."
                )
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            repository.deleteReminder(reminderId)
            notificationService.cancelReminder(reminderId)
            notificationService.rescheduleAll()
            emitMessage("Pengingat dihapus.")
        }
    }

    fun recordInstallmentPayment(
        reminderId: String,
        amount: Long,
        dateIso: String
    ) {
        if (amount <= 0L) {
            emitMessage("Nominal pembayaran harus lebih dari Rp 0.")
            return
        }
        viewModelScope.launch {
            val outcome = repository.recordInstallmentPayment(reminderId, amount, dateIso)
            notificationService.rescheduleAll()
            if (outcome != null) {
                val (updated, nextRecurring) = outcome
                if (updated.status == ReminderStatus.SELESAI) {
                    val extra = if (nextRecurring != null) {
                        " Jadwal berulang berikutnya dibuat (${AllocationEngine.formatIndonesianDate(nextRecurring.tanggalJatuhTempo)})."
                    } else {
                        ""
                    }
                    emitMessage("Pembayaran dicatat — lunas & otomatis selesai!$extra")
                } else {
                    emitMessage(
                        "Cicilan ${AllocationEngine.formatRupiah(amount)} dicatat. Sisa: ${AllocationEngine.formatRupiah(updated.sisa)}."
                    )
                }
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

    // ==================== APP LOCK / KEAMANAN ====================

    fun bindBiometricActivityContext(context: Context?) {
        appLockService.bindActivityContext(context)
    }

    fun onUserInteraction() {
        lastUserInteractionMillis = System.currentTimeMillis()
    }

    fun onAppBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val now = System.currentTimeMillis()
        val refreshed = appLockService.loadInitialState()
        val current = _uiState.value.appLockState
        val elapsed = if (backgroundedAtMillis > 0L) (now - backgroundedAtMillis) else 0L
        val shouldLock = current.isEnabled && (
            current.isLocked ||
                (backgroundedAtMillis > 0L && appLockService.shouldLockAfterElapsed(elapsed, current.autoLockTimeout))
            )
        backgroundedAtMillis = 0L
        _uiState.update {
            it.copy(
                appLockState = refreshed.copy(isLocked = shouldLock),
                lockoutRemainingSeconds = appLockService.remainingLockoutSeconds(now)
            )
        }
        if (!shouldLock) {
            lastUserInteractionMillis = now
        }
    }

    fun submitUnlockPin(pin: String) {
        when (val outcome = appLockService.verifyPin(pin)) {
            is PinVerifyOutcome.Success -> {
                lastUserInteractionMillis = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(isLocked = false, failedAttempts = 0),
                        lockErrorMessage = null,
                        lockoutRemainingSeconds = 0
                    )
                }
            }
            is PinVerifyOutcome.WrongPin -> {
                _uiState.update {
                    it.copy(
                        lockErrorMessage = "PIN salah. Sisa percobaan: ${outcome.remainingAttempts}x sebelum jeda 30 detik."
                    )
                }
            }
            is PinVerifyOutcome.LockedOut -> {
                _uiState.update {
                    it.copy(
                        lockoutRemainingSeconds = outcome.remainingSeconds,
                        lockErrorMessage = null
                    )
                }
            }
        }
    }

    fun unlockWithBiometric() {
        appLockService.unlockWithBiometric(
            onUnlocked = {
                lastUserInteractionMillis = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(isLocked = false, failedAttempts = 0),
                        lockErrorMessage = null,
                        lockoutRemainingSeconds = 0
                    )
                }
            },
            onUnavailableOrFailed = { msg ->
                _uiState.update {
                    it.copy(
                        appLockState = it.appLockState.copy(biometricStatusMessage = msg),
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
            expenseCategories = state.expenseCategories
        )
    }

    fun exportHistoryCsv(): String {
        return AllocationEngine.historyToCsv(_uiState.value.snapshot.history)
    }

    fun importBackupJson(jsonContent: String) {
        viewModelScope.launch {
            try {
                val imported = AllocationEngine.fullBackupFromJson(jsonContent)
                repository.importFullBackup(imported)
                notificationService.rescheduleAll()
                _uiState.update { it.copy(lastAllocationResult = null) }
                emitMessage("Data cadangan (termasuk pengingat) berhasil dipulihkan!")
            } catch (_: Exception) {
                emitMessage("Gagal mengimpor file. Pastikan file JSON berasal dari aplikasi ini.")
            }
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            repository.resetToDefault()
            notificationService.clearSentHistory()
            notificationService.rescheduleAll()
            _uiState.update {
                it.copy(
                    lastAllocationResult = null,
                    incomeInput = "",
                    builtInTestResults = emptyList(),
                    activeBannerAlert = null,
                    missedRemindersOnLaunch = emptyList(),
                    aiAdviceState = AiAdviceUiState.Idle
                )
            }
            emitMessage("Data berhasil direset ke kondisi awal.")
        }
    }

    fun requestPersonalizedFinancialAdvice() {
        onUserInteraction()
        if (_uiState.value.aiAdviceState is AiAdviceUiState.Loading) return

        viewModelScope.launch {
            _uiState.update { it.copy(aiAdviceState = AiAdviceUiState.Loading) }
            try {
                val dataContext = repository.loadFinancialAdviceContext()
                val advice = financialAdviceProvider.generateDailyAdvice(dataContext)
                _uiState.update { it.copy(aiAdviceState = AiAdviceUiState.Success(advice)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "AI advice generation timed out", e)
                _uiState.update {
                    it.copy(
                        aiAdviceState = AiAdviceUiState.Error(
                            "Permintaan saran AI melebihi batas waktu 60 detik. Periksa koneksi lalu coba lagi."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Firebase AI advice generation failed", e)
                _uiState.update {
                    it.copy(
                        aiAdviceState = AiAdviceUiState.Error(
                            e.localizedMessage ?: "Gagal memuat saran keuangan AI."
                        )
                    )
                }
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
        private val financialAdviceProvider: FinancialAdviceProvider = FirebaseFinancialAdviceService()
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AturDuitViewModel::class.java)) {
                return AturDuitViewModel(
                    repository = repository,
                    notificationService = notificationService,
                    appLockService = appLockService,
                    financialAdviceProvider = financialAdviceProvider
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
