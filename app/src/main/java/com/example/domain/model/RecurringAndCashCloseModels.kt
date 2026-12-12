package com.example.domain.model

enum class RecurringFlowType(
    val key: String,
    val label: String
) {
    EXPENSE("expense", "Pengeluaran"),
    INCOME("income", "Pemasukan");

    companion object {
        fun fromKey(raw: String?): RecurringFlowType {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: EXPENSE
        }
    }
}

enum class RecurringFrequency(
    val key: String,
    val label: String
) {
    DAILY("daily", "Harian"),
    WEEKLY("weekly", "Mingguan"),
    MONTHLY("monthly", "Bulanan");

    companion object {
        fun fromKey(raw: String?): RecurringFrequency {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: DAILY
        }
    }
}

data class RecurringTemplate(
    val id: String,
    val name: String,
    val defaultAmount: Long,
    val flowType: RecurringFlowType = RecurringFlowType.EXPENSE,
    val expenseType: DailyExpenseType = DailyExpenseType.PRIBADI,
    val kategoriId: String = "cat_lainnya",
    val frequency: RecurringFrequency = RecurringFrequency.DAILY,
    val note: String = "",
    val lastUsedDateIso: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val expenseTypeKey: String = expenseType.key
) {
    val effectiveExpenseTypeKey: String
        get() = expenseTypeKey.ifBlank { expenseType.key }

    fun isUsedOn(dateIso: String): Boolean = lastUsedDateIso == dateIso
}

enum class CashCloseDiscrepancyStatus(val label: String) {
    BALANCED("Cocok Pas"),
    SURPLUS("Lebih"),
    SHORTAGE("Kurang")
}

data class DailyCashCloseRecord(
    val dateIso: String,
    val openingCash: Long = 0L,
    val recordedIncome: Long = 0L,
    val recordedExpense: Long = 0L,
    val expectedCash: Long = 0L,
    val actualCash: Long = 0L,
    val discrepancy: Long = 0L,
    val note: String = "",
    val closedAtMillis: Long = System.currentTimeMillis()
) {
    val status: CashCloseDiscrepancyStatus
        get() = when {
            discrepancy == 0L -> CashCloseDiscrepancyStatus.BALANCED
            discrepancy > 0L -> CashCloseDiscrepancyStatus.SURPLUS
            else -> CashCloseDiscrepancyStatus.SHORTAGE
        }
}

data class DailyCashCloseSummary(
    val dateIso: String,
    val openingCash: Long,
    val recordedIncome: Long,
    val personalExpense: Long,
    val jualanExpense: Long,
    val posExpense: Long,
    val totalManualExpense: Long,
    val expectedCash: Long,
    val savedClose: DailyCashCloseRecord?
) {
    fun discrepancyForActual(actualCash: Long): Long = actualCash - expectedCash

    fun statusForActual(actualCash: Long): CashCloseDiscrepancyStatus {
        val diff = discrepancyForActual(actualCash)
        return when {
            diff == 0L -> CashCloseDiscrepancyStatus.BALANCED
            diff > 0L -> CashCloseDiscrepancyStatus.SURPLUS
            else -> CashCloseDiscrepancyStatus.SHORTAGE
        }
    }
}
