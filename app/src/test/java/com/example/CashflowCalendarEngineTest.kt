package com.example

import com.example.domain.AllocationEngine
import com.example.domain.CalendarDayStatus
import com.example.domain.CashflowCalendarEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CashflowCalendarEngineTest {

    @Test
    fun `shiftMonthIso handles year rollovers cleanly`() {
        assertEquals("2026-01", CashflowCalendarEngine.shiftMonthIso("2025-12", 1))
        assertEquals("2025-12", CashflowCalendarEngine.shiftMonthIso("2026-01", -1))
        assertEquals("Februari 2026", CashflowCalendarEngine.formatMonthTitle("2026-02"))
    }

    @Test
    fun `buildMonthlyCalendar computes Monday-first offset, statuses, expenses deduplication, and cash close`() {
        val positions = listOf(
            BudgetPosition(id = "p1", name = "Kewajiban", percent = 100.0, priority = 1)
        )
        val totalTarget = 35_000L
        val bufferRatio = 50

        // August 2026 starts on Saturday -> Monday-first leading empty cells = 5 (Mon..Fri)
        val snapshot = AppDataSnapshot(
            totalTarget = totalTarget,
            bufferRatio = bufferRatio,
            bufferBalance = 7_500L,
            jajanBalance = 7_500L,
            positions = positions,
            history = listOf(
                DailyHistoryEntry(
                    id = "h1",
                    dateIso = "2026-08-01",
                    income = 50_000L,
                    result = AllocationEngine.allocateIncome(50_000L, totalTarget, bufferRatio, positions),
                    createdAtMillis = 1_000L
                ),
                DailyHistoryEntry(
                    id = "h2",
                    dateIso = "2026-08-02",
                    income = 20_000L,
                    result = AllocationEngine.allocateIncome(20_000L, totalTarget, bufferRatio, positions),
                    createdAtMillis = 2_000L
                )
            ),
            expenses = listOf(
                // Linked to daily expense below -> must not be double-counted
                ExpenseEntry(
                    id = "pos-exp-linked",
                    posId = AllocationEngine.JAJAN_POS_ID,
                    posName = "Jajan",
                    priority = 0,
                    dateIso = "2026-08-01",
                    amount = 12_000L,
                    note = "Es kopi",
                    createdAtMillis = 1_100L
                ),
                // Standalone pos spend -> must be included on 2026-08-03
                ExpenseEntry(
                    id = "pos-exp-standalone",
                    posId = "p1",
                    posName = "Kewajiban",
                    priority = 1,
                    dateIso = "2026-08-03",
                    amount = 25_000L,
                    note = "Bayar tagihan",
                    createdAtMillis = 3_000L
                )
            )
        )

        val dailyExpenses = listOf(
            DailyExpenseRecord(
                id = "de-1",
                tanggal = "2026-08-01",
                waktuDicatat = 1_100L,
                nama = "Es kopi",
                nominal = 12_000L,
                kategoriId = "makan",
                jenis = DailyExpenseType.PRIBADI,
                sumberPosId = AllocationEngine.JAJAN_POS_ID,
                linkedPosExpenseId = "pos-exp-linked"
            ),
            DailyExpenseRecord(
                id = "de-2",
                tanggal = "2026-08-03",
                waktuDicatat = 3_100L,
                nama = "Parkir",
                nominal = 5_000L,
                kategoriId = "operasional",
                jenis = DailyExpenseType.JUALAN
            )
        )

        val cashCloses = listOf(
            DailyCashCloseRecord(
                dateIso = "2026-08-01",
                openingCash = 50_000L,
                recordedIncome = 50_000L,
                recordedExpense = 12_000L,
                expectedCash = 88_000L,
                actualCash = 90_000L,
                discrepancy = 2_000L,
                note = "Lebih receh"
            )
        )

        val summary = CashflowCalendarEngine.buildMonthlyCalendar(
            monthIso = "2026-08",
            snapshot = snapshot,
            dailyExpenses = dailyExpenses,
            dailyCashCloses = cashCloses
        )

        assertEquals(5, summary.leadingEmptyCells)
        assertEquals(31, summary.days.size)
        assertEquals(1, summary.targetMetDaysCount)
        assertEquals(2, summary.activeIncomeDaysCount)
        assertEquals(70_000L, summary.totalMonthIncome)
        assertEquals(42_000L, summary.totalMonthExpense)

        val day1 = summary.days[0]
        assertEquals("2026-08-01", day1.dateIso)
        assertEquals(CalendarDayStatus.TARGET_MET, day1.status)
        assertEquals(12_000L, day1.totalExpense)
        assertTrue(day1.hasCashClose)
        assertEquals(2_000L, day1.cashCloseDiscrepancy)

        val day2 = summary.days[1]
        assertEquals(CalendarDayStatus.UNDER_TARGET, day2.status)
        assertEquals(15_000L, day2.shortfallAmount)

        val day3 = summary.days[2]
        assertEquals(CalendarDayStatus.OUTFLOW_ONLY, day3.status)
        assertEquals(30_000L, day3.totalExpense)

        val day4 = summary.days[3]
        assertEquals(CalendarDayStatus.NO_ACTIVITY, day4.status)
    }
}
