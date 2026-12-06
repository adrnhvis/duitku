package com.example

import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.ReportAnalyticsAndSearchEngine
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.DailyNote
import com.example.domain.model.GlobalSearchKind
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderType
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportAnalyticsAndSearchEngineTest {

    private fun baseSnapshot() = AllocationEngine.createDefaultSnapshot()

    @Test
    fun buildSalesProfitAnalytics_computesMarginTopItemsAndCashCloseJoin() {
        val dummyAlloc = AllocationEngine.emptyAllocationResult(200_000L)
        val snapshot = baseSnapshot().copy(
            history = listOf(
                DailyHistoryEntry("h1", "2026-12-05", 300_000L, dummyAlloc, 1000L),
                DailyHistoryEntry("h2", "2026-12-04", 200_000L, dummyAlloc, 900L),
                DailyHistoryEntry("h-out", "2026-11-20", 900_000L, dummyAlloc, 500L)
            )
        )
        val dailyExpenses = listOf(
            DailyExpenseRecord("e1", "2026-12-05", 1000L, "Beli Es Batu", 40_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("e2", "2026-12-04", 950L, "beli es batu", 60_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("e3", "2026-12-05", 1100L, "Gula Pasir", 50_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("e4", "2026-12-05", 1200L, "Makan Siang", 35_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.PRIBADI)
        )
        val cashCloses = listOf(
            DailyCashCloseRecord(
                dateIso = "2026-12-05",
                openingCash = 100_000L,
                recordedIncome = 300_000L,
                recordedExpense = 125_000L,
                expectedCash = 275_000L,
                actualCash = 275_000L,
                discrepancy = 0L,
                note = "Pas"
            ),
            DailyCashCloseRecord(
                dateIso = "2026-12-04",
                openingCash = 100_000L,
                recordedIncome = 200_000L,
                recordedExpense = 60_000L,
                expectedCash = 240_000L,
                actualCash = 235_000L,
                discrepancy = -5_000L,
                note = "Kurang receh"
            )
        )

        val analytics = ReportAnalyticsAndSearchEngine.buildSalesProfitAnalytics(
            snapshot = snapshot,
            dailyExpenses = dailyExpenses,
            categories = DailyExpenseEngine.defaultCategories(),
            cashCloses = cashCloses,
            startIso = "2026-12-01",
            endIso = "2026-12-31",
            periodLabel = "Desember 2026"
        )

        assertEquals(500_000L, analytics.totalOmzet)
        assertEquals(150_000L, analytics.totalModalJualan)
        assertEquals(35_000L, analytics.totalPribadiExpense)
        assertEquals(350_000L, analytics.netBusinessProfit)
        assertEquals(315_000L, analytics.netAfterPersonal)
        assertEquals(70.0, analytics.businessMarginPercent ?: 0.0, 0.01)
        assertEquals(10.0, analytics.personalVsProfitRatioPercent ?: 0.0, 0.01)
        assertEquals(2, analytics.cashCloseCount)
        assertEquals(1, analytics.cashCloseBalancedCount)

        // Top jualan groups "Beli Es Batu" + "beli es batu" = 100.000 (2x)
        assertEquals(2, analytics.topJualanItems.size)
        assertEquals(100_000L, analytics.topJualanItems[0].totalAmount)
        assertEquals(2, analytics.topJualanItems[0].count)

        assertEquals(2, analytics.dailyBreakdown.size)
        assertEquals("2026-12-05", analytics.dailyBreakdown[0].dateIso)
        assertEquals(0L, analytics.dailyBreakdown[0].cashCloseDiscrepancy)
        assertEquals(-5_000L, analytics.dailyBreakdown[1].cashCloseDiscrepancy)
    }

    @Test
    fun searchAll_matchesAcrossAllDataTypesAndSupportsKindFilter() {
        val dummyAlloc = AllocationEngine.emptyAllocationResult(100_000L)
        val snapshot = baseSnapshot().copy(
            history = listOf(
                DailyHistoryEntry("h1", "2026-12-05", 250_000L, dummyAlloc, 1000L)
            )
        )
        val expenses = listOf(
            DailyExpenseRecord("e1", "2026-12-05", 1000L, "Beli Kopi Susu", 20_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN)
        )
        val notes = listOf(
            DailyNote(
                id = "n1",
                title = "Belanja Pasar Pagi",
                content = "Cek stok kopi dan gula",
                noteDateIso = "2026-12-05",
                category = NoteCategory.BELANJA,
                checklistItems = listOf(NoteChecklistItem("c1", "Kopi bubuk", false))
            )
        )
        val reminders = listOf(
            ReminderItem(
                id = "r1",
                jenis = ReminderType.PIUTANG,
                judul = "Tagihan Kopi Warung",
                catatan = "Bayar akhir pekan",
                tanggalJatuhTempo = "2026-12-06",
                jam = "10:00",
                prioritas = ReminderPriority.TINGGI,
                namaOrang = "Pak Budi",
                nominalTotal = 150_000L
            )
        )
        val cashCloses = listOf(
            DailyCashCloseRecord(
                dateIso = "2026-12-05",
                openingCash = 50_000L,
                recordedIncome = 250_000L,
                recordedExpense = 20_000L,
                expectedCash = 280_000L,
                actualCash = 280_000L,
                discrepancy = 0L,
                note = "Setoran kopi aman"
            )
        )

        val empty = ReportAnalyticsAndSearchEngine.searchAll(
            query = "",
            kindFilter = null,
            snapshot = snapshot,
            dailyExpenses = expenses,
            categories = DailyExpenseEngine.defaultCategories(),
            dailyNotes = notes,
            reminders = reminders,
            cashCloses = cashCloses
        )
        assertTrue(empty.isEmpty())

        val kopiMatches = ReportAnalyticsAndSearchEngine.searchAll(
            query = "kopi",
            kindFilter = null,
            snapshot = snapshot,
            dailyExpenses = expenses,
            categories = DailyExpenseEngine.defaultCategories(),
            dailyNotes = notes,
            reminders = reminders,
            cashCloses = cashCloses
        )
        assertEquals(4, kopiMatches.size)
        assertTrue(kopiMatches.any { it.kind == GlobalSearchKind.EXPENSE })
        assertTrue(kopiMatches.any { it.kind == GlobalSearchKind.NOTE })
        assertTrue(kopiMatches.any { it.kind == GlobalSearchKind.REMINDER })
        assertTrue(kopiMatches.any { it.kind == GlobalSearchKind.CASH_CLOSE })

        val incomeOnly = ReportAnalyticsAndSearchEngine.searchAll(
            query = "",
            kindFilter = GlobalSearchKind.INCOME,
            snapshot = snapshot,
            dailyExpenses = expenses,
            categories = DailyExpenseEngine.defaultCategories(),
            dailyNotes = notes,
            reminders = reminders,
            cashCloses = cashCloses
        )
        assertEquals(1, incomeOnly.size)
        assertEquals(GlobalSearchKind.INCOME, incomeOnly.first().kind)
        assertEquals(250_000L, incomeOnly.first().amount)
    }

    @Test
    fun buildPeriodReportText_containsKeySectionsAndFormattedNumbers() {
        val dummyAlloc = AllocationEngine.emptyAllocationResult(150_000L)
        val snapshot = baseSnapshot().copy(
            history = listOf(DailyHistoryEntry("h1", "2026-12-05", 150_000L, dummyAlloc, 1000L))
        )
        val expenses = listOf(
            DailyExpenseRecord("e1", "2026-12-05", 1000L, "Beli Cup", 30_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN)
        )
        val range = ReportDateRange(
            mode = ReportPeriodMode.MONTH,
            startIso = "2026-12-01",
            endIso = "2026-12-31",
            displayLabel = "Desember 2026"
        )

        val text = ReportAnalyticsAndSearchEngine.buildPeriodReportText(
            snapshot = snapshot,
            dailyExpenses = expenses,
            categories = DailyExpenseEngine.defaultCategories(),
            cashCloses = emptyList(),
            reportRange = range
        )

        assertNotNull(text)
        assertTrue(text.contains("LAPORAN KEUANGAN ATUR DUIT HARIAN"))
        assertTrue(text.contains("Desember 2026"))
        assertTrue(text.contains("Beli Cup"))
        assertTrue(text.contains("REKAP HARIAN"))
    }
}
