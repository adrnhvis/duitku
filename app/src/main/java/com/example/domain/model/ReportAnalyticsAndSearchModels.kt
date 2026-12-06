package com.example.domain.model

data class DailySalesProfitRow(
    val dateIso: String,
    val omzet: Long,
    val modalJualan: Long,
    val pribadiExpense: Long,
    val posExpense: Long,
    val labaUsaha: Long,
    val cashCloseDiscrepancy: Long? = null
)

data class TopExpenseItemRow(
    val name: String,
    val totalAmount: Long,
    val count: Int,
    val categoryName: String
)

data class SalesProfitAnalytics(
    val periodLabel: String,
    val totalOmzet: Long,
    val totalModalJualan: Long,
    val totalPribadiExpense: Long,
    val totalPosExpense: Long,
    val netBusinessProfit: Long,
    val businessMarginPercent: Double?,
    val netAfterPersonal: Long,
    val personalVsProfitRatioPercent: Double?,
    val dailyBreakdown: List<DailySalesProfitRow>,
    val topJualanItems: List<TopExpenseItemRow>,
    val topPribadiItems: List<TopExpenseItemRow>,
    val cashCloseCount: Int,
    val cashCloseBalancedCount: Int
) {
    val hasAnyData: Boolean
        get() = totalOmzet > 0L || totalModalJualan > 0L || totalPribadiExpense > 0L || totalPosExpense > 0L
}

enum class GlobalSearchKind(val label: String) {
    INCOME("Pendapatan"),
    EXPENSE("Pengeluaran"),
    NOTE("Catatan"),
    REMINDER("Tugas & Hutang"),
    CASH_CLOSE("Tutup Kas")
}

data class GlobalSearchResult(
    val id: String,
    val kind: GlobalSearchKind,
    val title: String,
    val subtitle: String,
    val dateIso: String,
    val amount: Long? = null,
    val isPositiveAmount: Boolean = false,
    val secondaryId: String? = null
)
