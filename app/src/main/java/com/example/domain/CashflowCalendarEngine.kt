package com.example.domain

import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class CalendarDayStatus {
    TARGET_MET,
    UNDER_TARGET,
    OUTFLOW_ONLY,
    NO_ACTIVITY
}

data class CalendarDaySummary(
    val dateIso: String,
    val dayOfMonth: Int,
    val totalIncome: Long,
    val totalTarget: Long,
    val totalExpense: Long,
    val shortfallAmount: Long,
    val hasCashClose: Boolean,
    val cashCloseDiscrepancy: Long?,
    val status: CalendarDayStatus
)

data class MonthlyCalendarSummary(
    val monthIso: String,
    val monthTitle: String,
    val leadingEmptyCells: Int,
    val days: List<CalendarDaySummary>,
    val targetMetDaysCount: Int,
    val activeIncomeDaysCount: Int,
    val totalMonthIncome: Long,
    val totalMonthExpense: Long
)

/**
 * Mesin murni penyusun kalender arus kas bulanan (Senin–Minggu) dari riwayat pendapatan,
 * pengeluaran harian/pos, dan catatan tutup kas harian.
 */
object CashflowCalendarEngine {

    private val indonesianMonths = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    fun currentMonthIso(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(java.util.Date(nowMillis))
    }

    fun shiftMonthIso(monthIso: String, deltaMonths: Int): String {
        val (year, month) = parseYearMonth(monthIso)
        val cal = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(
            Locale.US,
            "%04d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1
        )
    }

    fun formatMonthTitle(monthIso: String): String {
        val (year, month) = parseYearMonth(monthIso)
        val monthName = indonesianMonths.getOrElse(month - 1) { "Bulan $month" }
        return "$monthName $year"
    }

    fun buildMonthlyCalendar(
        monthIso: String,
        snapshot: AppDataSnapshot,
        dailyExpenses: List<DailyExpenseRecord>,
        dailyCashCloses: List<DailyCashCloseRecord>
    ): MonthlyCalendarSummary {
        val (year, month) = parseYearMonth(monthIso)
        val safeMonthIso = String.format(Locale.US, "%04d-%02d", year, month)

        val cal = Calendar.getInstance(Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        // Monday = 0, Tuesday = 1, ..., Sunday = 6
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val leadingEmpty = when (firstDayOfWeek) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }

        val monthHistory = snapshot.history.filter { it.dateIso.startsWith(safeMonthIso) }
        val incomeGroupsByDate = AllocationEngine
            .groupHistoryByDate(monthHistory, snapshot.totalTarget)
            .associateBy { it.dateIso }

        val dailyExpenseByDate = dailyExpenses
            .filter { it.tanggal.startsWith(safeMonthIso) }
            .groupBy { it.tanggal }
            .mapValues { (_, list) -> list.sumOf { it.nominal } }

        val posOnlyExpenseByDate = snapshot.expenses
            .filter { it.dateIso.startsWith(safeMonthIso) }
            .filter { posExp ->
                dailyExpenses.none { it.linkedPosExpenseId == posExp.id }
            }
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val cashCloseByDate = dailyCashCloses
            .filter { it.dateIso.startsWith(safeMonthIso) }
            .associateBy { it.dateIso }

        val days = ArrayList<CalendarDaySummary>(daysInMonth)
        var targetMetCount = 0
        var activeIncomeCount = 0
        var totalMonthIncome = 0L
        var totalMonthExpense = 0L

        for (day in 1..daysInMonth) {
            val dateIso = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
            val incomeGroup = incomeGroupsByDate[dateIso]
            val dayIncome = incomeGroup?.totalIncome ?: 0L
            val dayTarget = incomeGroup?.totalTarget ?: snapshot.totalTarget
            val dayShortfall = incomeGroup?.totalShortage ?: 0L
            val dayExpense = (dailyExpenseByDate[dateIso] ?: 0L) + (posOnlyExpenseByDate[dateIso] ?: 0L)
            val close = cashCloseByDate[dateIso]

            if (dayIncome > 0L) {
                activeIncomeCount++
                totalMonthIncome += dayIncome
            }
            totalMonthExpense += dayExpense

            val status = when {
                dayIncome > 0L && incomeGroup?.isEnough == true -> {
                    targetMetCount++
                    CalendarDayStatus.TARGET_MET
                }
                dayIncome > 0L -> CalendarDayStatus.UNDER_TARGET
                dayExpense > 0L -> CalendarDayStatus.OUTFLOW_ONLY
                else -> CalendarDayStatus.NO_ACTIVITY
            }

            days.add(
                CalendarDaySummary(
                    dateIso = dateIso,
                    dayOfMonth = day,
                    totalIncome = dayIncome,
                    totalTarget = dayTarget,
                    totalExpense = dayExpense,
                    shortfallAmount = dayShortfall,
                    hasCashClose = close != null,
                    cashCloseDiscrepancy = close?.discrepancy,
                    status = status
                )
            )
        }

        return MonthlyCalendarSummary(
            monthIso = safeMonthIso,
            monthTitle = formatMonthTitle(safeMonthIso),
            leadingEmptyCells = leadingEmpty,
            days = days,
            targetMetDaysCount = targetMetCount,
            activeIncomeDaysCount = activeIncomeCount,
            totalMonthIncome = totalMonthIncome,
            totalMonthExpense = totalMonthExpense
        )
    }

    private fun parseYearMonth(raw: String): Pair<Int, Int> {
        val parts = raw.trim().split("-")
        if (parts.size >= 2) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            if (y != null && m != null && y in 1970..2100 && m in 1..12) {
                return y to m
            }
        }
        val cal = Calendar.getInstance(Locale.US)
        return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }
}
