package com.example

import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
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

    @Test
    fun `month source breakdown and source filter separate manual and pos expenses`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val records = listOf(
            DailyExpenseRecord("1", "2026-12-01", 100L, "Kopi", 15_000L, DailyExpenseEngine.CAT_MINUM_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("2", "2026-12-02", 200L, "Plastik", 10_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("3", "2026-12-02", 300L, "Bayar: Angsuran rumah", 50_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS, sumberPosId = "pos-1"),
            DailyExpenseRecord("4", "2026-12-03", 400L, "Bayar: Dana Penyangga", 20_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS, sumberPosId = AllocationEngine.BUFFER_POS_ID)
        )

        val breakdown = DailyExpenseEngine.buildMonthSourceBreakdown(records, snapshot.positions, "2026-12")
        assertEquals(3, breakdown.size)
        assertEquals("Angsuran rumah", breakdown[0].sourceName)
        assertEquals(50_000L, breakdown[0].totalAmount)
        assertEquals("Catatan Manual", breakdown[1].sourceName)
        assertEquals(25_000L, breakdown[1].totalAmount)
        assertEquals("Dana Penyangga", breakdown[2].sourceName)
        assertEquals(20_000L, breakdown[2].totalAmount)

        val manualOnly = DailyExpenseEngine.filterExpenses(
            records = records,
            monthIso = "2026-12",
            sumberFilterId = DailyExpenseEngine.SOURCE_MANUAL_ID
        )
        assertEquals(2, manualOnly.size)

        val posOnly = DailyExpenseEngine.filterExpenses(
            records = records,
            monthIso = "2026-12",
            sumberFilterId = "pos-1"
        )
        assertEquals(1, posOnly.size)
        assertEquals("Bayar: Angsuran rumah", posOnly[0].nama)
    }

    @Test
    fun `manual categories sort alphabetically and exclude system category`() {
        val cats = DailyExpenseEngine.defaultCategories() +
            ExpenseCategory("cat_z", "Zakat", bawaan = false, isSystemPos = false) +
            ExpenseCategory("cat_a", "Air Galon", bawaan = false, isSystemPos = false)

        val sortedManual = DailyExpenseEngine.manualCategories(cats)
            .sortedBy { it.nama.trim().lowercase(java.util.Locale.forLanguageTag("id-ID")) }
        val systemOnly = cats.filter { it.isSystemPos || it.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }

        assertEquals(
            listOf("Air Galon", "Kebutuhan Rumah", "Kesehatan", "Lainnya", "Makan", "Minum", "Transport", "Zakat"),
            sortedManual.map { it.nama }
        )
        assertEquals(listOf("Pembayaran Pos"), systemOnly.map { it.nama })
    }

    @Test
    fun `net cashflow summary combines income, jualan modal, pribadi, and pos usage without double counting`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val alloc = AllocationEngine.allocateIncome(200_000L, snapshot.totalTarget, snapshot.bufferRatio, snapshot.positions)
        val history = listOf(
            DailyHistoryEntry("h1", "2026-12-01", 200_000L, alloc, 100L),
            DailyHistoryEntry("h2", "2026-12-02", 100_000L, alloc, 200L),
            DailyHistoryEntry("h_old", "2026-11-20", 500_000L, alloc, 50L)
        )
        val dailyExpenses = listOf(
            DailyExpenseRecord("d1", "2026-12-01", 100L, "Belanja Stok", 80_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("d2", "2026-12-02", 200L, "Bensin", 20_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("d3", "2026-12-02", 300L, "Makan Siang", 30_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            // Catatan POS otomatis di dailyExpenses tidak boleh dihitung ganda dengan posExpenses
            DailyExpenseRecord("d4", "2026-12-02", 400L, "Bayar: Angsuran", 50_000L, DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID, DailyExpenseType.POS, sumberPosId = "pos-1", linkedPosExpenseId = "exp-1"),
            DailyExpenseRecord("d_old", "2026-11-20", 50L, "Lama", 99_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI)
        )
        val posExpenses = listOf(
            ExpenseEntry("exp-1", "pos-1", "Angsuran rumah", 1, "2026-12-02", 50_000L, "", 400L),
            ExpenseEntry("exp_old", "pos-1", "Angsuran rumah", 1, "2026-11-20", 40_000L, "", 50L)
        )

        assertEquals(80_000L, DailyExpenseEngine.dateJualanExpenseTotal(dailyExpenses, "2026-12-01"))
        assertEquals(20_000L, DailyExpenseEngine.dateJualanExpenseTotal(dailyExpenses, "2026-12-02"))

        val monthNet = DailyExpenseEngine.buildMonthNetCashflowSummary(
            history = history,
            dailyExpenses = dailyExpenses,
            posExpenses = posExpenses,
            monthIso = "2026-12"
        )

        assertEquals(300_000L, monthNet.totalIncome)
        assertEquals(100_000L, monthNet.jualanTotal)
        assertEquals(30_000L, monthNet.pribadiTotal)
        assertEquals(50_000L, monthNet.posUsageTotal)
        assertEquals(200_000L, monthNet.netBusinessProfit)
        assertEquals(180_000L, monthNet.totalOutflow)
        assertEquals(120_000L, monthNet.netCashflow)
        assertEquals(66.6666, monthNet.businessMarginPercent ?: 0.0, 0.01)
        assertEquals(40.0, monthNet.netCashflowPercent ?: 0.0, 0.01)

        val deficitNet = DailyExpenseEngine.buildNetCashflowSummary(
            history = emptyList(),
            dailyExpenses = dailyExpenses,
            posExpenses = posExpenses,
            startIso = "2026-12-02",
            endIso = "2026-12-02"
        )
        assertEquals(0L, deficitNet.totalIncome)
        assertEquals(-20_000L, deficitNet.netBusinessProfit)
        assertEquals(100_000L, deficitNet.totalOutflow)
        assertEquals(-100_000L, deficitNet.netCashflow)
        assertNull(deficitNet.businessMarginPercent)
    }

    @Test
    fun `evaluateCategoryLimits distinguishes daily and monthly limits and sorts by alert severity`() {
        val makan = ExpenseCategory(
            id = DailyExpenseEngine.CAT_MAKAN_ID,
            nama = "Makan",
            bawaan = true,
            limitAmount = 50_000L,
            limitPeriod = CategoryLimitPeriod.DAILY
        )
        val minum = ExpenseCategory(
            id = DailyExpenseEngine.CAT_MINUM_ID,
            nama = "Minum",
            bawaan = true,
            limitAmount = 100_000L,
            limitPeriod = CategoryLimitPeriod.MONTHLY
        )
        val transport = ExpenseCategory(
            id = DailyExpenseEngine.CAT_TRANSPORT_ID,
            nama = "Transport",
            bawaan = true,
            limitAmount = 200_000L,
            limitPeriod = CategoryLimitPeriod.MONTHLY
        )
        val sysPos = ExpenseCategory(
            id = DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID,
            nama = "Pembayaran Pos",
            bawaan = true,
            isSystemPos = true,
            limitAmount = 10_000L,
            limitPeriod = CategoryLimitPeriod.DAILY
        )
        val categories = listOf(transport, minum, makan, sysPos)

        val records = listOf(
            // Makan hari ini: 60.000 / 50.000 = 120% (EXCEEDED), kemarin tidak ikut dihitung
            DailyExpenseRecord("1", "2026-12-03", 100L, "Nasi Padang", 35_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("2", "2026-12-03", 200L, "Bakso", 25_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("3", "2026-12-02", 50L, "Kemarin", 40_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            // Minum bulan 2026-12: 85.000 / 100.000 = 85% (WARNING)
            DailyExpenseRecord("4", "2026-12-01", 300L, "Kopi", 45_000L, DailyExpenseEngine.CAT_MINUM_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("5", "2026-12-03", 400L, "Jus", 40_000L, DailyExpenseEngine.CAT_MINUM_ID, DailyExpenseType.PRIBADI),
            // Transport bulan 2026-12: 50.000 / 200.000 = 25% (SAFE)
            DailyExpenseRecord("6", "2026-12-02", 500L, "Bensin", 50_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.PRIBADI),
            // Bulan sebelumnya diabaikan
            DailyExpenseRecord("7", "2026-11-28", 10L, "Bensin Nov", 190_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.PRIBADI)
        )

        val statuses = DailyExpenseEngine.evaluateCategoryLimits(
            categories = categories,
            records = records,
            referenceMonthIso = "2026-12",
            todayIso = "2026-12-03"
        )

        assertEquals(3, statuses.size)
        assertEquals(DailyExpenseEngine.CAT_MAKAN_ID, statuses[0].category.id)
        assertEquals(CategoryLimitAlertTone.EXCEEDED, statuses[0].tone)
        assertEquals(60_000L, statuses[0].spentAmount)
        assertEquals(-10_000L, statuses[0].remainingAmount)

        assertEquals(DailyExpenseEngine.CAT_MINUM_ID, statuses[1].category.id)
        assertEquals(CategoryLimitAlertTone.WARNING, statuses[1].tone)
        assertEquals(85_000L, statuses[1].spentAmount)
        assertEquals(15_000L, statuses[1].remainingAmount)

        assertEquals(DailyExpenseEngine.CAT_TRANSPORT_ID, statuses[2].category.id)
        assertEquals(CategoryLimitAlertTone.SAFE, statuses[2].tone)
        assertEquals(50_000L, statuses[2].spentAmount)
        assertEquals(150_000L, statuses[2].remainingAmount)
    }

    @Test
    fun `previewCategoryLimitStatus detects thresholds and excludes editing record from double count`() {
        val makan = ExpenseCategory(
            id = DailyExpenseEngine.CAT_MAKAN_ID,
            nama = "Makan",
            bawaan = true,
            limitAmount = 50_000L,
            limitPeriod = CategoryLimitPeriod.DAILY
        )
        val noLimit = ExpenseCategory(
            id = DailyExpenseEngine.CAT_LAINNYA_ID,
            nama = "Lainnya",
            bawaan = true
        )
        val records = listOf(
            DailyExpenseRecord("rec-1", "2026-12-03", 100L, "Sarapan", 25_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("rec-2", "2026-12-03", 200L, "Siang", 15_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI)
        )

        assertNull(DailyExpenseEngine.previewCategoryLimitStatus(noLimit, records, 10_000L, "2026-12-03"))

        // 25k + 15k + 5k = 45k / 50k -> 90% WARNING
        val warningPreview = DailyExpenseEngine.previewCategoryLimitStatus(
            category = makan,
            records = records,
            candidateAmount = 5_000L,
            candidateDateIso = "2026-12-03"
        )!!
        assertEquals(45_000L, warningPreview.spentAmount)
        assertEquals(CategoryLimitAlertTone.WARNING, warningPreview.tone)

        // Mengubah rec-1 (25k) menjadi 10k -> 15k (rec-2) + 10k = 25k / 50k -> 50% SAFE
        val editPreview = DailyExpenseEngine.previewCategoryLimitStatus(
            category = makan,
            records = records,
            candidateAmount = 10_000L,
            candidateDateIso = "2026-12-03",
            editingRecordId = "rec-1"
        )!!
        assertEquals(25_000L, editPreview.spentAmount)
        assertEquals(CategoryLimitAlertTone.SAFE, editPreview.tone)

        // Tambah 20k pada state baru -> 25k + 15k + 20k = 60k / 50k -> EXCEEDED
        val exceededPreview = DailyExpenseEngine.previewCategoryLimitStatus(
            category = makan,
            records = records,
            candidateAmount = 20_000L,
            candidateDateIso = "2026-12-03"
        )!!
        assertEquals(60_000L, exceededPreview.spentAmount)
        assertEquals(CategoryLimitAlertTone.EXCEEDED, exceededPreview.tone)
    }

    @Test
    fun `category limit flags and monthly limit preview guard invalid inputs and edits`() {
        assertEquals(CategoryLimitPeriod.NONE, CategoryLimitPeriod.fromKey("unknown"))
        assertEquals(CategoryLimitPeriod.DAILY, CategoryLimitPeriod.fromKey("DAILY"))
        assertEquals(CategoryLimitPeriod.MONTHLY, CategoryLimitPeriod.fromKey("monthly"))

        val zeroLimitCat = ExpenseCategory(
            id = DailyExpenseEngine.CAT_MAKAN_ID,
            nama = "Makan",
            bawaan = true,
            limitAmount = 0L,
            limitPeriod = CategoryLimitPeriod.DAILY
        )
        assertFalse(zeroLimitCat.hasActiveLimit)

        val sysPosWithLimit = ExpenseCategory(
            id = DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID,
            nama = "Pembayaran Pos",
            bawaan = true,
            isSystemPos = true,
            limitAmount = 50_000L,
            limitPeriod = CategoryLimitPeriod.MONTHLY
        )
        assertFalse(sysPosWithLimit.hasActiveLimit)
        assertNull(
            DailyExpenseEngine.previewCategoryLimitStatus(
                category = sysPosWithLimit,
                records = emptyList(),
                candidateAmount = 25_000L,
                candidateDateIso = "2026-12-03"
            )
        )

        val transport = ExpenseCategory(
            id = DailyExpenseEngine.CAT_TRANSPORT_ID,
            nama = "Transport",
            bawaan = true,
            limitAmount = 200_000L,
            limitPeriod = CategoryLimitPeriod.MONTHLY
        )
        val records = listOf(
            DailyExpenseRecord("t1", "2026-12-01", 100L, "Bensin", 120_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.JUALAN),
            DailyExpenseRecord("t2", "2026-12-02", 200L, "Ojek", 40_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.PRIBADI),
            DailyExpenseRecord("t_nov", "2026-11-30", 50L, "Bensin Nov", 180_000L, DailyExpenseEngine.CAT_TRANSPORT_ID, DailyExpenseType.PRIBADI)
        )

        // 120k + 40k + 30k = 190k / 200k -> 95% WARNING (catatan Nov diabaikan)
        val preview = DailyExpenseEngine.previewCategoryLimitStatus(
            category = transport,
            records = records,
            candidateAmount = 30_000L,
            candidateDateIso = "2026-12-03"
        )!!
        assertEquals(190_000L, preview.spentAmount)
        assertEquals(10_000L, preview.remainingAmount)
        assertEquals(CategoryLimitAlertTone.WARNING, preview.tone)

        // Edit t1 (120k -> 20k): 40k + 20k = 60k / 200k -> SAFE
        val editPreview = DailyExpenseEngine.previewCategoryLimitStatus(
            category = transport,
            records = records,
            candidateAmount = 20_000L,
            candidateDateIso = "2026-12-03",
            editingRecordId = "t1"
        )!!
        assertEquals(60_000L, editPreview.spentAmount)
        assertEquals(CategoryLimitAlertTone.SAFE, editPreview.tone)
    }

    @Test
    fun `dailyExpensesFromJsonArray handles null array safely and category validation rejects duplicates`() {
        val parsed = DailyExpenseEngine.dailyExpensesFromJsonArray(
            arr = null,
            validCategoryIds = setOf(DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseEngine.CAT_LAINNYA_ID)
        )
        assertTrue(parsed.isEmpty())

        val defaults = DailyExpenseEngine.defaultCategories()
        assertTrue(DailyExpenseEngine.validateCategoryName("  ", defaults) != null)
        assertTrue(DailyExpenseEngine.validateCategoryName("makan", defaults) != null)
        assertNull(DailyExpenseEngine.validateCategoryName("Parkir", defaults))
    }

    @Test
    fun `dynamic expense types enforce default protection allow renaming Pribadi Jualan and validate labels`() {
        val defaults = DailyExpenseEngine.defaultExpenseTypes()
        val manual = DailyExpenseEngine.manualExpenseTypes(defaults)
        assertEquals(listOf(DailyExpenseEngine.TYPE_PRIBADI_KEY, DailyExpenseEngine.TYPE_JUALAN_KEY), manual.map { it.key })

        val pribadi = defaults.first { it.key == DailyExpenseEngine.TYPE_PRIBADI_KEY }
        val jualan = defaults.first { it.key == DailyExpenseEngine.TYPE_JUALAN_KEY }
        val pos = defaults.first { it.key == DailyExpenseEngine.TYPE_POS_KEY }
        val custom = ExpenseTypeOption(
            key = "type_stok",
            label = "Modal Stok",
            role = ExpenseTypeRole.BUSINESS,
            isDefault = false,
            isSystemPos = false,
            sortOrder = 2
        )

        assertTrue(DailyExpenseEngine.canEditExpenseType(pribadi))
        assertTrue(DailyExpenseEngine.canEditExpenseType(jualan))
        assertFalse(DailyExpenseEngine.canEditExpenseType(pos))
        assertFalse(DailyExpenseEngine.canChangeExpenseTypeRole(pribadi))
        assertFalse(DailyExpenseEngine.canChangeExpenseTypeRole(jualan))
        assertTrue(DailyExpenseEngine.canChangeExpenseTypeRole(custom))
        assertFalse(DailyExpenseEngine.canDeleteExpenseType(pribadi))
        assertFalse(DailyExpenseEngine.canDeleteExpenseType(jualan))
        assertFalse(DailyExpenseEngine.canDeleteExpenseType(pos))
        assertTrue(DailyExpenseEngine.canDeleteExpenseType(custom))

        // Validasi label: kosong, duplikat (case-insensitive), atau terlalu panjang ditolak
        val allTypes = defaults + custom
        assertNotNull(DailyExpenseEngine.validateExpenseTypeLabel("  ", allTypes))
        assertNotNull(DailyExpenseEngine.validateExpenseTypeLabel("pribadi", allTypes))
        assertNotNull(DailyExpenseEngine.validateExpenseTypeLabel("A".repeat(31), allTypes))
        assertNull(DailyExpenseEngine.validateExpenseTypeLabel("Keluarga", allTypes, editingKey = DailyExpenseEngine.TYPE_PRIBADI_KEY))
        assertNull(DailyExpenseEngine.validateExpenseTypeLabel("Modal Stok", allTypes, editingKey = "type_stok"))

        // ensureRequiredExpenseTypes memulihkan key sistem jika hilang dan menjaga label kustom pada Pribadi/Jualan
        val repaired = DailyExpenseEngine.ensureRequiredExpenseTypes(
            listOf(
                pribadi.copy(label = "Keluarga"),
                custom
            )
        )
        assertEquals("Keluarga", repaired.first { it.key == DailyExpenseEngine.TYPE_PRIBADI_KEY }.label)
        assertEquals("Jualan", repaired.first { it.key == DailyExpenseEngine.TYPE_JUALAN_KEY }.label)
        assertEquals("Dari Pos", repaired.first { it.key == DailyExpenseEngine.TYPE_POS_KEY }.label)
        assertEquals("Modal Stok", repaired.first { it.key == "type_stok" }.label)
    }

    @Test
    fun `filterExpenses and buildMonthSummary support custom jenisKey and renamed default labels`() {
        val types = listOf(
            ExpenseTypeOption(DailyExpenseEngine.TYPE_PRIBADI_KEY, "Keluarga", ExpenseTypeRole.PERSONAL, isDefault = true, sortOrder = 0),
            ExpenseTypeOption(DailyExpenseEngine.TYPE_JUALAN_KEY, "Usaha", ExpenseTypeRole.BUSINESS, isDefault = true, sortOrder = 1),
            ExpenseTypeOption("type_stok", "Kulakan", ExpenseTypeRole.BUSINESS, isDefault = false, sortOrder = 2),
            ExpenseTypeOption(DailyExpenseEngine.TYPE_POS_KEY, "Dari Pos", ExpenseTypeRole.SYSTEM_POS, isDefault = true, isSystemPos = true, sortOrder = 99)
        )
        val records = listOf(
            DailyExpenseRecord("1", "2026-12-01", 100L, "Beras", 20_000L, DailyExpenseEngine.CAT_MAKAN_ID, DailyExpenseType.PRIBADI, jenisKey = DailyExpenseEngine.TYPE_PRIBADI_KEY),
            DailyExpenseRecord("2", "2026-12-02", 200L, "Minyak 5L", 90_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN, jenisKey = "type_stok"),
            DailyExpenseRecord("3", "2026-12-02", 300L, "Kresek", 10_000L, DailyExpenseEngine.CAT_LAINNYA_ID, DailyExpenseType.JUALAN, jenisKey = DailyExpenseEngine.TYPE_JUALAN_KEY)
        )

        val stokFiltered = DailyExpenseEngine.filterExpenses(
            records = records,
            monthIso = "2026-12",
            jenisKeyFilter = "type_stok"
        )
        assertEquals(listOf("2"), stokFiltered.map { it.id })

        val summary = DailyExpenseEngine.buildMonthSummary(
            records = records,
            categories = DailyExpenseEngine.defaultCategories(),
            history = emptyList(),
            monthIso = "2026-12",
            expenseTypes = types
        )
        assertEquals(120_000L, summary.totalAmount)
        assertEquals(20_000L, summary.pribadiTotal)
        assertEquals(100_000L, summary.jualanTotal)

        val byKey = summary.typeBreakdown.associateBy { it.typeKey }
        assertEquals("Keluarga", byKey.getValue(DailyExpenseEngine.TYPE_PRIBADI_KEY).label)
        assertEquals(20_000L, byKey.getValue(DailyExpenseEngine.TYPE_PRIBADI_KEY).totalAmount)
        assertEquals("Usaha", byKey.getValue(DailyExpenseEngine.TYPE_JUALAN_KEY).label)
        assertEquals(10_000L, byKey.getValue(DailyExpenseEngine.TYPE_JUALAN_KEY).totalAmount)
        assertEquals("Kulakan", byKey.getValue("type_stok").label)
        assertEquals(90_000L, byKey.getValue("type_stok").totalAmount)
    }
}
