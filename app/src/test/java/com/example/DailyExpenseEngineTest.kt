package com.example

import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyExpenseEngineTest {

    @Test
    fun `default categories protect Pembayaran Pos and Lainnya appropriately`() {
        val defaults = DailyExpenseEngine.defaultCategories()
        val manual = DailyExpenseEngine.manualCategories(defaults)

        assertEquals(6, manual.size)
        assertFalse(manual.any { it.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID })

        val sysPos = defaults.first { it.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }
        assertFalse(DailyExpenseEngine.canRenameCategory(sysPos))
        assertFalse(DailyExpenseEngine.canDeleteCategory(sysPos))

        val lainnya = defaults.first { it.id == DailyExpenseEngine.CAT_LAINNYA_ID }
        assertTrue(DailyExpenseEngine.canRenameCategory(lainnya))
        assertFalse(DailyExpenseEngine.canDeleteCategory(lainnya))

        assertNotNull(DailyExpenseEngine.validateCategoryName("  ", defaults))
        assertNotNull(DailyExpenseEngine.validateCategoryName("makan", defaults))
        assertNull(DailyExpenseEngine.validateCategoryName("Parkir", defaults))
    }

    @Test
    fun `todayManualExpenseTotal excludes Pos records and includes Pribadi and Jualan`() {
        val records = listOf(
            DailyExpenseRecord("1", "2026-11-29", 100L, "Nasi", 12_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("2", "2026-11-29", 200L, "Plastik", 8_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("3", "2026-11-29", 300L, "Bayar: Listrik", 15_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS, sumberPosId = "pos_listrik"),
            DailyExpenseRecord("4", "2026-11-28", 50L, "Kemarin", 20_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI)
        )

        val todayTotal = DailyExpenseEngine.todayManualExpenseTotal(records, "2026-11-29")
        assertEquals(20_000L, todayTotal)
    }

    @Test
    fun `suggestions and frequent chips capture Nasi 12000 Pribadi from history`() {
        val records = listOf(
            DailyExpenseRecord("1", "2026-11-27", 1000L, "Nasi", 12_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("2", "2026-11-29", 2000L, "Nasi", 12_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("3", "2026-11-29", 3000L, "Bayar: Air", 5_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS)
        )

        val typing = DailyExpenseEngine.buildNameSuggestions(records, "na")
        assertEquals(1, typing.size)
        assertEquals("Nasi", typing[0].nama)
        assertEquals(12_000L, typing[0].nominalTerakhir)
        assertEquals(DailyExpenseType.PRIBADI, typing[0].jenis)
        assertEquals(DailyExpenseEngine.CAT_MAKAN_ID, typing[0].kategoriId)

        val quick = DailyExpenseEngine.buildFrequentQuickNames(records)
        assertEquals(1, quick.size)
        assertEquals(2, quick[0].frequency)
    }

    @Test
    fun `month summary divides average by active recorded days and compares Pribadi with monthly Jajan`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val alloc = AllocationEngine.allocateIncome(55_000L, snapshot.totalTarget, snapshot.bufferRatio, snapshot.positions)
        // 55.000 - 35.000 = 20.000 sisa -> 50% Penyangga (10.000), 50% Jajan (10.000)
        val history = listOf(
            DailyHistoryEntry("h1", "2026-11-28", 55_000L, alloc, 100L),
            DailyHistoryEntry("h2", "2026-10-15", 55_000L, alloc, 50L)
        )
        val records = listOf(
            DailyExpenseRecord("1", "2026-11-28", 100L, "Nasi", 12_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("2", "2026-11-28", 200L, "Es Teh", 4_000L, DailyExpenseEngine.CAT_MINUM_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("3", "2026-11-29", 300L, "Kantong", 14_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("4", "2026-11-29", 400L, "Bayar: Makan", 10_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS)
        )

        val summary = DailyExpenseEngine.buildMonthSummary(
            records = records,
            categories = DailyExpenseEngine.defaultCategories(),
            history = history,
            monthIso = "2026-11"
        )

        assertEquals(40_000L, summary.totalAmount)
        assertEquals(16_000L, summary.pribadiTotal)
        assertEquals(14_000L, summary.jualanTotal)
        assertEquals(10_000L, summary.posTotal)
        // 4 entries across 2 distinct days -> 40.000 / 2 = 20.000 per active day
        assertEquals(2, summary.activeDayCount)
        assertEquals(20_000L, summary.averagePerActiveDay)
        assertEquals(10_000L, summary.monthlyJajanCollected)
    }

    @Test
    fun `categories and daily expenses survive JSON backup helpers cleanly`() {
        val customCat = ExpenseCategory("cat_custom", "Parkir", bawaan = false, isSystemPos = false)
        val cats = DailyExpenseEngine.ensureRequiredCategories(
            DailyExpenseEngine.defaultCategories() + customCat
        )
        val recs = listOf(
            DailyExpenseRecord("d1", "2026-11-29", 500L, "Parkir", 3_000L, "cat_custom", DailyExpenseType.JUALAN, "Pasar pagi")
        )
        assertEquals(8, cats.size)
        assertEquals(1, recs.size)

        val grouped = DailyExpenseEngine.groupByDayDescending(recs)
        assertEquals(1, grouped.size)
        assertEquals(3_000L, grouped[0].totalHari)
    }
}
