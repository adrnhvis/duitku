package com.example.domain.model

data class BudgetPosition(
    val id: String,
    val name: String,
    val percent: Double,
    val priority: Int,
    val balance: Long = 0L,
    val shortfall: Long = 0L,
    val goalBalance: Long? = null
)

data class PositionGoalStatus(
    val position: BudgetPosition,
    val goalBalance: Long,
    val currentBalance: Long,
    val remainingAmount: Long,
    val progressPercent: Double,
    val isAchieved: Boolean,
    val dailyTargetAllocation: Long,
    val recentAverageDailyGain: Long?,
    val estimatedDaysAtTargetRate: Int?,
    val estimatedTargetDateIso: String?,
    val estimatedDaysAtRecentPace: Int?,
    val estimatedRecentDateIso: String?
)

data class PositionWithTarget(
    val position: BudgetPosition,
    val target: Long
)

data class TargetBreakdown(
    val items: List<PositionWithTarget>,
    val totalPercent: Double,
    val totalMandatoryTarget: Long,
    val jajanPercent: Double,
    val jajanTarget: Long
)

data class AllocationRow(
    val posId: String,
    val name: String,
    val percent: Double,
    val priority: Int,
    val target: Long,
    val filled: Long,
    val shortage: Long
)

data class AllocationResult(
    val income: Long,
    val totalTarget: Long,
    val isEnough: Boolean,
    val rows: List<AllocationRow>,
    val paidShortfalls: Map<String, Long>,
    val bufferAdded: Long,
    val jajanAdded: Long,
    val jajanTargetFromPercent: Long
)

data class DailyHistoryEntry(
    val id: String,
    val dateIso: String,
    val income: Long,
    val result: AllocationResult,
    val createdAtMillis: Long
)

data class DailyIncomeGroup(
    val dateIso: String,
    val totalIncome: Long,
    val totalTarget: Long,
    val isEnough: Boolean,
    val totalShortage: Long,
    val dateResult: AllocationResult,
    val entries: List<DailyHistoryEntry>
)

data class ExpenseEntry(
    val id: String,
    val posId: String,
    val posName: String,
    val priority: Int,
    val dateIso: String,
    val amount: Long,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class CategoryCashflowItem(
    val posId: String,
    val name: String,
    val priority: Int,
    val isMandatoryPos: Boolean,
    val incomeAllocated: Long,
    val expenseTotal: Long
) {
    val netAmount: Long
        get() = incomeAllocated - expenseTotal
}

data class MonthlyCashflowReport(
    val monthIso: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val categories: List<CategoryCashflowItem>,
    val monthExpenses: List<ExpenseEntry>
) {
    val netBalance: Long
        get() = totalIncome - totalExpense

    val expenseRatioPercent: Double
        get() = if (totalIncome > 0L) (totalExpense.toDouble() / totalIncome.toDouble()) * 100.0 else 0.0
}

enum class ReportPeriodMode(val label: String) {
    WEEK("Minggu"),
    MONTH("Bulan"),
    ALL("Semua")
}

data class ReportDateRange(
    val mode: ReportPeriodMode,
    val startIso: String?,
    val endIso: String?,
    val displayLabel: String,
    val subtitleLabel: String? = null
)

enum class ExpenseChartGranularity(val label: String) {
    DAILY("Harian"),
    WEEKLY("Mingguan")
}

data class ExpenseBarPoint(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val totalAmount: Long,
    val transactionCount: Int,
    val topCategoryName: String? = null
)

data class AppDataSnapshot(
    val totalTarget: Long,
    val bufferRatio: Int,
    val bufferBalance: Long,
    val jajanBalance: Long,
    val positions: List<BudgetPosition>,
    val history: List<DailyHistoryEntry>,
    val expenses: List<ExpenseEntry> = emptyList()
)

data class CoveredShortfallItem(
    val posId: String,
    val name: String,
    val amount: Long
)

data class CoverFromBufferOutcome(
    val updatedSnapshot: AppDataSnapshot,
    val coveredItems: List<CoveredShortfallItem>,
    val totalCovered: Long
)

data class BalanceTransferBucket(
    val id: String,
    val name: String,
    val priority: Int,
    val balance: Long,
    val shortfall: Long,
    val isSystemBucket: Boolean
)

data class BalanceTransferRecord(
    val id: String,
    val dateIso: String,
    val fromId: String,
    val fromName: String,
    val toId: String,
    val toName: String,
    val amount: Long,
    val shortfallCovered: Long = 0L,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class BalanceTransferOutcome(
    val updatedSnapshot: AppDataSnapshot,
    val record: BalanceTransferRecord,
    val message: String
)

data class FullBackupData(
    val snapshot: AppDataSnapshot,
    val reminders: List<ReminderItem>,
    val lastReminderCheckMillis: Long = 0L,
    val dailyExpenses: List<DailyExpenseRecord> = emptyList(),
    val expenseCategories: List<ExpenseCategory> = emptyList(),
    val dailyNotes: List<DailyNote> = emptyList(),
    val recurringTemplates: List<RecurringTemplate> = emptyList(),
    val dailyCashCloses: List<DailyCashCloseRecord> = emptyList(),
    val balanceTransfers: List<BalanceTransferRecord> = emptyList(),
    val expenseTypes: List<ExpenseTypeOption> = emptyList()
)
