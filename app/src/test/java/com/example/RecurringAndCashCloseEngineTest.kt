package com.example

import com.example.domain.AllocationEngine
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.model.CashCloseDiscrepancyStatus
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurringAndCashCloseEngineTest {

    @Test
    fun enums_fromKey_resolveCaseInsensitiveWithSafeFallback() {
        assertEquals(RecurringFlowType.INCOME, RecurringFlowType.fromKey("income"))
        assertEquals(RecurringFlowType.EXPENSE, RecurringFlowType.fromKey("EXPENSE"))
        assertEquals(RecurringFlowType.EXPENSE, RecurringFlowType.fromKey("unknown"))

        assertEquals(RecurringFrequency.WEEKLY, RecurringFrequency.fromKey("weekly"))
        assertEquals(RecurringFrequency.MONTHLY, RecurringFrequency.fromKey(" MONTHLY "))
        assertEquals(RecurringFrequency.DAILY, RecurringFrequency.fromKey(null))
    }

    @Test
    fun sortTemplates_placesUnusedTodayFirstThenNewestUpdated() {
        val today = "2026-12-05"
        val templates = listOf(
            RecurringTemplate(
                id = "t1",
                name = "Listrik",
                defaultAmount = 50_000L,
                lastUsedDateIso = today,
                updatedAtMillis = 900L
            ),
            RecurringTemplate(
                id = "t2",
                name = "Kuota",
                defaultAmount = 30_000L,
                lastUsedDateIso = "2026-12-04",
                updatedAtMillis = 500L
            ),
            RecurringTemplate(
                id = "t3",
                name = "Stok Harian",
                defaultAmount = 100_000L,
                lastUsedDateIso = null,
                updatedAtMillis = 700L
            )
        )

        val sorted = RecurringAndCashCloseEngine.sortTemplates(templates, today)
        assertEquals(listOf("t3", "t2", "t1"), sorted.map { it.id })
        assertFalse(sorted[0].isUsedOn(today))
        assertTrue(sorted[2].isUsedOn(today))
    }

    @Test
    fun calculateCashCloseSummary_separatesManualVsPosExpensesAndComputesDiscrepancy() {
        val today = "2026-12-05"
        val dummyResult = AllocationEngine.emptyAllocationResult(100_000L)
        val history = listOf(
            DailyHistoryEntry("h1", today, 250_000L, dummyResult, 1000L),
            DailyHistoryEntry("h2", today, 150_000L, dummyResult, 2000L),
            DailyHistoryEntry("h-old", "2026-12-04", 500_000L, dummyResult, 500L)
        )
        val expenses = listOf(
            DailyExpenseRecord("e1", today, 1100L, "Makan", 25_000L, "cat_makan", DailyExpenseType.PRIBADI),
            DailyExpenseRecord("e2", today, 1200L, "Es batu", 75_000L, "cat_jual", DailyExpenseType.JUALAN),
            DailyExpenseRecord("e3", today, 1300L, "Bayar Pos", 40_000L, "cat_pos", DailyExpenseType.POS),
            DailyExpenseRecord("e-old", "2026-12-04", 900L, "Lama", 99_000L, "cat_makan", DailyExpenseType.PRIBADI)
        )

        val summary = RecurringAndCashCloseEngine.calculateCashCloseSummary(
            dateIso = today,
            history = history,
            dailyExpenses = expenses,
            openingCash = 100_000L
        )

        assertEquals(400_000L, summary.recordedIncome)
        assertEquals(25_000L, summary.personalExpense)
        assertEquals(75_000L, summary.jualanExpense)
        assertEquals(40_000L, summary.posExpense)
        assertEquals(100_000L, summary.totalManualExpense)
        // expected = opening (100k) + income (400k) - manual expenses (100k) = 400k
        assertEquals(400_000L, summary.expectedCash)

        val exactClose = RecurringAndCashCloseEngine.buildCashCloseRecord(summary, 400_000L, "  Pas ")
        assertEquals(0L, exactClose.discrepancy)
        assertEquals(CashCloseDiscrepancyStatus.BALANCED, exactClose.status)
        assertEquals("Pas", exactClose.note)

        val surplusClose = RecurringAndCashCloseEngine.buildCashCloseRecord(summary, 415_000L, "")
        assertEquals(15_000L, surplusClose.discrepancy)
        assertEquals(CashCloseDiscrepancyStatus.SURPLUS, surplusClose.status)

        val shortageClose = RecurringAndCashCloseEngine.buildCashCloseRecord(summary, 380_000L, "")
        assertEquals(-20_000L, shortageClose.discrepancy)
        assertEquals(CashCloseDiscrepancyStatus.SHORTAGE, shortageClose.status)
    }
}
