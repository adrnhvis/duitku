package com.example

import com.example.domain.AllocationEngine
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseChartGranularity
import com.example.domain.model.ExpenseEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllocationEngineTest {

    @Test
    fun `default targets match 10000 and 5x5000 summing to 35000`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val breakdown = AllocationEngine.getSortedPositionsWithTargets(
            snapshot.positions,
            snapshot.totalTarget
        )
        assertEquals(35_000L, breakdown.totalMandatoryTarget)
        assertEquals(10_000L, breakdown.items[0].target)
        for (i in 1..5) {
            assertEquals(5_000L, breakdown.items[i].target)
        }
    }

    @Test
    fun `allocate 10000 fills only priority 1 and records shortages`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val result = AllocationEngine.allocateIncome(
            income = 10_000L,
            totalTarget = snapshot.totalTarget,
            bufferRatio = snapshot.bufferRatio,
            positions = snapshot.positions
        )
        assertFalse(result.isEnough)
        assertEquals(10_000L, result.rows[0].filled)
        assertEquals(0L, result.rows[0].shortage)
        for (i in 1..5) {
            assertEquals(0L, result.rows[i].filled)
            assertEquals(5_000L, result.rows[i].shortage)
        }
        assertEquals(0L, result.bufferAdded)
        assertEquals(0L, result.jajanAdded)
    }

    @Test
    fun `allocate 30000 leaves 5000 shortage on priority 6`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val result = AllocationEngine.allocateIncome(
            income = 30_000L,
            totalTarget = snapshot.totalTarget,
            bufferRatio = snapshot.bufferRatio,
            positions = snapshot.positions
        )
        assertFalse(result.isEnough)
        assertEquals(10_000L, result.rows[0].filled)
        for (i in 1..4) {
            assertEquals(5_000L, result.rows[i].filled)
            assertEquals(0L, result.rows[i].shortage)
        }
        assertEquals(0L, result.rows[5].filled)
        assertEquals(5_000L, result.rows[5].shortage)
    }

    @Test
    fun `allocate 80000 after shortfall pays shortfalls first then splits surplus`() {
        val initial = AllocationEngine.createDefaultSnapshot()
        val day1 = AllocationEngine.allocateIncome(
            income = 30_000L,
            totalTarget = initial.totalTarget,
            bufferRatio = initial.bufferRatio,
            positions = initial.positions
        )
        val afterDay1 = AllocationEngine.applyAllocation(initial, day1)
        assertEquals(5_000L, afterDay1.positions.last().shortfall)

        val day2 = AllocationEngine.allocateIncome(
            income = 80_000L,
            totalTarget = afterDay1.totalTarget,
            bufferRatio = afterDay1.bufferRatio,
            positions = afterDay1.positions
        )
        assertTrue(day2.isEnough)
        // Surplus after 35000 = 45000; 5000 pays shortfall -> remaining 40000 -> 20000 buffer, 20000 jajan
        assertEquals(5_000L, day2.paidShortfalls["pos-6"])
        assertEquals(20_000L, day2.bufferAdded)
        assertEquals(20_000L, day2.jajanAdded)

        val afterDay2 = AllocationEngine.applyAllocation(afterDay1, day2)
        assertEquals(0L, afterDay2.positions.last().shortfall)
        assertEquals(20_000L, afterDay2.bufferBalance)
        assertEquals(20_000L, afterDay2.jajanBalance)

        // Reverting day2 restores exact day1 state
        val reverted = AllocationEngine.revertAllocation(afterDay2, day2)
        assertEquals(5_000L, reverted.positions.last().shortfall)
        assertEquals(0L, reverted.bufferBalance)
        assertEquals(0L, reverted.jajanBalance)
    }

    @Test
    fun `cover shortfalls from buffer pays in priority order`() {
        val initial = AllocationEngine.createDefaultSnapshot().copy(bufferBalance = 12_000L)
        val shortDay = AllocationEngine.allocateIncome(
            income = 10_000L,
            totalTarget = initial.totalTarget,
            bufferRatio = initial.bufferRatio,
            positions = initial.positions
        )
        val afterShort = AllocationEngine.applyAllocation(initial, shortDay)
        val outcome = AllocationEngine.coverShortfallsFromBuffer(afterShort)

        assertEquals(12_000L, outcome.totalCovered)
        assertEquals(0L, outcome.updatedSnapshot.bufferBalance)
        assertEquals(0L, outcome.updatedSnapshot.positions[1].shortfall)
        assertEquals(0L, outcome.updatedSnapshot.positions[2].shortfall)
        assertEquals(3_000L, outcome.updatedSnapshot.positions[3].shortfall)
    }

    @Test
    fun `rupiah formatting uses Indonesian dot separators`() {
        assertEquals("Rp 35.000", AllocationEngine.formatRupiah(35_000L))
        assertEquals("Rp 0", AllocationEngine.formatRupiah(0L))
        assertEquals("-Rp 5.000", AllocationEngine.formatRupiah(-5_000L))
    }

    @Test
    fun `buildMonthlyCashflowReport aggregates income and expenses by priority for target month`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val day1Res = AllocationEngine.allocateIncome(30_000L, base.totalTarget, base.bufferRatio, base.positions)
        val afterDay1 = AllocationEngine.applyAllocation(base, day1Res)
        val day2Res = AllocationEngine.allocateIncome(80_000L, afterDay1.totalTarget, afterDay1.bufferRatio, afterDay1.positions)
        val otherMonthRes = AllocationEngine.allocateIncome(50_000L, base.totalTarget, base.bufferRatio, base.positions)

        val history = listOf(
            DailyHistoryEntry("tx-1", "2026-05-02", 30_000L, day1Res, 1000L),
            DailyHistoryEntry("tx-2", "2026-05-03", 80_000L, day2Res, 2000L),
            DailyHistoryEntry("tx-3", "2026-04-29", 50_000L, otherMonthRes, 500L)
        )
        val expenses = listOf(
            ExpenseEntry("exp-1", "pos-1", "Angsuran rumah", 1, "2026-05-05", 15_000L, "Cicilan", 3000L),
            ExpenseEntry("exp-2", AllocationEngine.JAJAN_POS_ID, "Jajan", 999, "2026-05-06", 5_000L, "Kopi", 4000L),
            ExpenseEntry("exp-deleted", "pos-old", "Pos Lama", 2, "2026-05-07", 4_000L, "Lama", 4500L),
            ExpenseEntry("exp-other-month", "pos-1", "Angsuran rumah", 1, "2026-04-20", 10_000L, "Bulan lalu", 100L)
        )

        val snapshot = base.copy(history = history, expenses = expenses)
        val report = AllocationEngine.buildMonthlyCashflowReport(snapshot, "2026-05")

        assertEquals(110_000L, report.totalIncome)
        assertEquals(24_000L, report.totalExpense)
        assertEquals(86_000L, report.netBalance)
        assertEquals(3, report.monthExpenses.size)

        // Priority order: 6 default positions + 1 orphan category + Dana Penyangga + Jajan = 9 categories
        assertEquals(9, report.categories.size)
        assertEquals("pos-1", report.categories[0].posId)
        assertEquals(20_000L, report.categories[0].incomeAllocated)
        assertEquals(15_000L, report.categories[0].expenseTotal)
        assertEquals(5_000L, report.categories[0].netAmount)

        // pos-6 received 0 on day1 + 5000 target + 5000 paidShortfalls on day2 = 10000
        val pos6 = report.categories.first { it.posId == "pos-6" }
        assertEquals(10_000L, pos6.incomeAllocated)

        // Orphan deleted position included cleanly
        val orphan = report.categories.first { it.posId == "pos-old" }
        assertEquals("Pos Lama", orphan.name)
        assertEquals(4_000L, orphan.expenseTotal)

        // Buffer & Jajan at end
        val buffer = report.categories[report.categories.size - 2]
        val jajan = report.categories.last()
        assertEquals(AllocationEngine.BUFFER_POS_ID, buffer.posId)
        assertEquals(20_000L, buffer.incomeAllocated)
        assertEquals(0L, buffer.expenseTotal)
        assertEquals(AllocationEngine.JAJAN_POS_ID, jajan.posId)
        assertEquals(20_000L, jajan.incomeAllocated)
        assertEquals(5_000L, jajan.expenseTotal)
    }

    @Test
    fun `buildMonthlyCashflowReport handles zero income without division error`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val expenses = listOf(
            ExpenseEntry("exp-1", "pos-2", "Simpanan bulanan", 2, "2026-06-01", 5_000L, "", 1000L)
        )
        val report = AllocationEngine.buildMonthlyCashflowReport(base.copy(expenses = expenses), "2026-06")

        assertEquals(0L, report.totalIncome)
        assertEquals(5_000L, report.totalExpense)
        assertEquals(-5_000L, report.netBalance)
        assertEquals(0.0, report.expenseRatioPercent, 0.001)
    }

    @Test
    fun `weekRangeForDate calculates Monday to Sunday across month boundary`() {
        // 2026-11-29 is a Sunday -> week is Mon 2026-11-23 .. Sun 2026-11-29
        assertEquals("2026-11-23" to "2026-11-29", AllocationEngine.weekRangeForDate("2026-11-29"))
        // 2026-12-02 is a Wednesday -> week is Mon 2026-11-30 .. Sun 2026-12-06
        assertEquals("2026-11-30" to "2026-12-06", AllocationEngine.weekRangeForDate("2026-12-02"))
        assertEquals("2026-11-16", AllocationEngine.shiftWeekStartIso("2026-11-23", -1))
        assertEquals("2026-11-30", AllocationEngine.shiftWeekStartIso("2026-11-23", 1))
    }

    @Test
    fun `filterHistoryByRange and buildCashflowReportForRange filter weekly and all-time entries accurately`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val resW1 = AllocationEngine.allocateIncome(40_000L, base.totalTarget, base.bufferRatio, base.positions)
        val resW2 = AllocationEngine.allocateIncome(60_000L, base.totalTarget, base.bufferRatio, base.positions)
        val resOtherMonth = AllocationEngine.allocateIncome(50_000L, base.totalTarget, base.bufferRatio, base.positions)

        val history = listOf(
            DailyHistoryEntry("tx-w1", "2026-11-18", 40_000L, resW1, 1000L),
            DailyHistoryEntry("tx-w2", "2026-11-25", 60_000L, resW2, 2000L),
            DailyHistoryEntry("tx-oct", "2026-10-15", 50_000L, resOtherMonth, 500L)
        )
        val expenses = listOf(
            ExpenseEntry("exp-w1", "pos-1", "Angsuran rumah", 1, "2026-11-19", 5_000L, "W1", 1500L),
            ExpenseEntry("exp-w2", "pos-1", "Angsuran rumah", 1, "2026-11-27", 8_000L, "W2", 2500L),
            ExpenseEntry("exp-oct", "pos-1", "Angsuran rumah", 1, "2026-10-20", 3_000L, "Oct", 600L)
        )
        val snapshot = base.copy(history = history, expenses = expenses)

        // Week of 2026-11-23..2026-11-29
        val weekFiltered = AllocationEngine.filterHistoryByRange(history, "2026-11-23", "2026-11-29")
        assertEquals(listOf("tx-w2"), weekFiltered.map { it.id })

        val weekReport = AllocationEngine.buildCashflowReportForRange(
            snapshot = snapshot,
            startIso = "2026-11-23",
            endIso = "2026-11-29",
            periodKey = "WEEK"
        )
        assertEquals(60_000L, weekReport.totalIncome)
        assertEquals(8_000L, weekReport.totalExpense)
        assertEquals(1, weekReport.monthExpenses.size)

        // All-time (null bounds)
        val allReport = AllocationEngine.buildCashflowReportForRange(
            snapshot = snapshot,
            startIso = null,
            endIso = null,
            periodKey = "ALL"
        )
        assertEquals(150_000L, allReport.totalIncome)
        assertEquals(16_000L, allReport.totalExpense)
        assertEquals(3, allReport.monthExpenses.size)

        // Historical week & month discovery includes October entry
        val weeks = AllocationEngine.availableWeekStarts(history, expenses, "2026-11-23")
        assertTrue(weeks.contains("2026-10-12"))
        val months = AllocationEngine.availableMonths(history, expenses, "2026-11")
        assertTrue(months.contains("2026-10"))
    }

    @Test
    fun `buildExpenseBarSeries aggregates daily expenses across 7-day week and weekly buckets across month`() {
        val expenses = listOf(
            ExpenseEntry("e1", "pos-1", "Angsuran rumah", 1, "2026-11-23", 10_000L, "Cicil", 100L),
            ExpenseEntry("e2", "pos-2", "Simpanan bulanan", 2, "2026-11-23", 4_000L, "Tabung", 200L),
            ExpenseEntry("e3", "pos-3", "Paket bulanan", 3, "2026-11-25", 7_500L, "Kuota", 300L),
            ExpenseEntry("e4", "pos-1", "Angsuran rumah", 1, "2026-11-18", 12_000L, "Minggu lalu", 50L)
        )

        // Daily series inside 7-day week returns all 7 days Mon..Sun
        val dailyWeek = AllocationEngine.buildExpenseBarSeries(
            expenses = expenses,
            granularity = ExpenseChartGranularity.DAILY,
            startIso = "2026-11-23",
            endIso = "2026-11-29"
        )
        assertEquals(7, dailyWeek.size)
        assertEquals("2026-11-23", dailyWeek[0].key)
        assertEquals(14_000L, dailyWeek[0].totalAmount)
        assertEquals(2, dailyWeek[0].transactionCount)
        assertEquals("Angsuran rumah", dailyWeek[0].topCategoryName)
        assertEquals(0L, dailyWeek[1].totalAmount)
        assertEquals(7_500L, dailyWeek[2].totalAmount)

        // Weekly series across November covers weeks from Nov 1 (week 2026-10-26) to Nov 30 (week 2026-11-30)
        val weeklyNov = AllocationEngine.buildExpenseBarSeries(
            expenses = expenses,
            granularity = ExpenseChartGranularity.WEEKLY,
            startIso = "2026-11-01",
            endIso = "2026-11-30"
        )
        val week18 = weeklyNov.first { it.key == "2026-11-16" }
        val week23 = weeklyNov.first { it.key == "2026-11-23" }
        assertEquals(12_000L, week18.totalAmount)
        assertEquals(21_500L, week23.totalAmount)
        assertEquals(3, week23.transactionCount)
        assertEquals("Angsuran rumah", week23.topCategoryName)
    }

    @Test
    fun `multiple income entries on same date allocate from daily total then edit to 0 and delete cleanly`() {
        var snap = AllocationEngine.createDefaultSnapshot()
        val dateIso = "2026-11-29"

        // 1. Input pertama: Rp 10.000 -> Kurang Rp 25.000
        val e1 = DailyHistoryEntry(
            id = "tx-1",
            dateIso = dateIso,
            income = 10_000L,
            result = AllocationEngine.emptyAllocationResult(snap.totalTarget),
            createdAtMillis = 1_000L
        )
        val (snap1, mapped1) = AllocationEngine.recalculateDateAllocation(snap, dateIso, listOf(e1))
        snap = snap1.copy(history = mapped1)

        assertFalse(mapped1.first().result.isEnough)
        assertEquals(10_000L, snap.positions[0].balance)
        assertEquals(25_000L, snap.positions.sumOf { it.shortfall })
        assertEquals(0L, snap.bufferBalance)
        assertEquals(0L, snap.jajanBalance)

        // 2. Input kedua di tanggal sama: Rp 30.000 (total Rp 40.000) -> Cukup, semua pos penuh, Penyangga 2.500, Jajan 2.500
        val e2 = DailyHistoryEntry(
            id = "tx-2",
            dateIso = dateIso,
            income = 30_000L,
            result = AllocationEngine.emptyAllocationResult(snap.totalTarget),
            createdAtMillis = 2_000L
        )
        val (snap2, mapped2) = AllocationEngine.recalculateDateAllocation(snap, dateIso, mapped1 + e2)
        snap = snap2.copy(history = mapped2)

        assertEquals(10_000L, snap.positions[0].balance)
        for (i in 1..5) {
            assertEquals(5_000L, snap.positions[i].balance)
        }
        assertEquals(0L, snap.positions.sumOf { it.shortfall })
        assertEquals(2_500L, snap.bufferBalance)
        assertEquals(2_500L, snap.jajanBalance)

        val dayGroups = AllocationEngine.groupHistoryByDate(snap.history, snap.totalTarget)
        assertEquals(1, dayGroups.size)
        assertTrue(dayGroups[0].isEnough)
        assertEquals(40_000L, dayGroups[0].totalIncome)
        assertEquals(2, dayGroups[0].entries.size)

        // Laporan bulanan tidak boleh menghitung ganda
        val report = AllocationEngine.buildMonthlyCashflowReport(snap, "2026-11")
        assertEquals(40_000L, report.totalIncome)
        assertEquals(10_000L, report.categories.first { it.posId == "pos-1" }.incomeAllocated)
        assertEquals(2_500L, report.categories.first { it.posId == AllocationEngine.BUFFER_POS_ID }.incomeAllocated)
        assertEquals(2_500L, report.categories.first { it.posId == AllocationEngine.JAJAN_POS_ID }.incomeAllocated)

        // 3. Ubah entri pertama menjadi Rp 0 -> total Rp 30.000 -> kembali Kurang Rp 5.000, Penyangga & Jajan kembali 0
        val editedList = snap.history.map { if (it.id == "tx-1") it.copy(income = 0L) else it }
        val (snap3, mapped3) = AllocationEngine.recalculateDateAllocation(snap, dateIso, editedList)
        snap = snap3.copy(history = mapped3)

        assertEquals(10_000L, snap.positions[0].balance)
        for (i in 1..4) {
            assertEquals(5_000L, snap.positions[i].balance)
        }
        assertEquals(0L, snap.positions[5].balance)
        assertEquals(5_000L, snap.positions[5].shortfall)
        assertEquals(0L, snap.bufferBalance)
        assertEquals(0L, snap.jajanBalance)
        assertFalse(AllocationEngine.groupHistoryByDate(snap.history, snap.totalTarget)[0].isEnough)

        // 4. Hapus kedua entri -> seluruh saldo & kekurangan kembali ke 0
        val remainingOnlyE1 = snap.history.filter { it.id == "tx-1" }
        val (snap4, mapped4) = AllocationEngine.recalculateDateAllocation(snap, dateIso, remainingOnlyE1)
        snap = snap4.copy(history = mapped4)
        assertEquals(0L, snap.positions.sumOf { it.balance })
        assertEquals(35_000L, snap.positions.sumOf { it.shortfall })

        val (snap5, mapped5) = AllocationEngine.recalculateDateAllocation(snap, dateIso, emptyList())
        snap = snap5.copy(history = mapped5)
        assertEquals(0L, snap.positions.sumOf { it.balance })
        assertEquals(0L, snap.positions.sumOf { it.shortfall })
        assertEquals(0L, snap.bufferBalance)
        assertEquals(0L, snap.jajanBalance)
    }

    @Test
    fun `delta recalculation preserves prior spending on a position`() {
        var snap = AllocationEngine.createDefaultSnapshot()
        val dateIso = "2026-11-29"

        val e1 = DailyHistoryEntry("tx-1", dateIso, 10_000L, AllocationEngine.emptyAllocationResult(snap.totalTarget), 1000L)
        val (s1, m1) = AllocationEngine.recalculateDateAllocation(snap, dateIso, listOf(e1))
        snap = s1.copy(history = m1)

        // Pengguna memakai Rp 8.000 dari pos-1 (tersisa Rp 2.000)
        val spentPos = snap.positions.map { if (it.id == "pos-1") it.copy(balance = it.balance - 8_000L) else it }
        snap = snap.copy(positions = spentPos)

        // Input kedua Rp 30.000 di tanggal yang sama -> pos-1 delta = 0, sisa Rp 2.000 tetap utuh!
        val e2 = DailyHistoryEntry("tx-2", dateIso, 30_000L, AllocationEngine.emptyAllocationResult(snap.totalTarget), 2000L)
        val (s2, m2) = AllocationEngine.recalculateDateAllocation(snap, dateIso, m1 + e2)
        snap = s2.copy(history = m2)

        assertEquals(2_000L, snap.positions[0].balance)
        assertEquals(5_000L, snap.positions[5].balance)
        assertEquals(2_500L, snap.bufferBalance)
        assertEquals(2_500L, snap.jajanBalance)
    }

    @Test
    fun `reconcileLegacyMultiEntryDatesIfNeeded fixes old per-entry multi-records without touching single-entry dates`() {
        val base = AllocationEngine.createDefaultSnapshot()
        // Tanggal 28: 1 entri (tidak perlu disentuh)
        val day28Res = AllocationEngine.allocateIncome(35_000L, base.totalTarget, base.bufferRatio, base.positions)
        val afterDay28 = AllocationEngine.applyAllocation(base, day28Res)

        // Tanggal 29: 2 entri gaya lama (masing-masing dialokasikan terpisah: pos-1 jadi dobel 20rb + false shortfall 30rb)
        val oldE1Res = AllocationEngine.allocateIncome(10_000L, afterDay28.totalTarget, afterDay28.bufferRatio, afterDay28.positions)
        val afterOldE1 = AllocationEngine.applyAllocation(afterDay28, oldE1Res)
        val oldE2Res = AllocationEngine.allocateIncome(30_000L, afterOldE1.totalTarget, afterOldE1.bufferRatio, afterOldE1.positions)
        val afterOldE2 = AllocationEngine.applyAllocation(afterOldE1, oldE2Res)

        val legacySnapshot = afterOldE2.copy(
            history = listOf(
                DailyHistoryEntry("tx-28", "2026-11-28", 35_000L, day28Res, 500L),
                DailyHistoryEntry("tx-29a", "2026-11-29", 10_000L, oldE1Res, 1000L),
                DailyHistoryEntry("tx-29b", "2026-11-29", 30_000L, oldE2Res, 2000L)
            )
        )

        val reconciled = AllocationEngine.reconcileLegacyMultiEntryDatesIfNeeded(legacySnapshot)!!
        // pos-1 harusnya 10.000 (hari 28) + 10.000 (hari 29) = 20.000 (bukan 30.000!)
        assertEquals(20_000L, reconciled.positions[0].balance)
        // pos-2..6 harusnya 5.000 + 5.000 = 10.000
        for (i in 1..5) {
            assertEquals(10_000L, reconciled.positions[i].balance)
        }
        assertEquals(0L, reconciled.positions.sumOf { it.shortfall })
        assertEquals(2_500L, reconciled.bufferBalance)
        assertEquals(2_500L, reconciled.jajanBalance)
        assertEquals(3, reconciled.history.size)

        // Memanggil ulang pada data yang sudah rapi tidak melakukan perubahan apa pun
        assertEquals(null, AllocationEngine.reconcileLegacyMultiEntryDatesIfNeeded(reconciled))
    }

    @Test
    fun `isObligationPriorityPos matches priority 1 and 2 regular positions only`() {
        assertTrue(AllocationEngine.isObligationPriorityPos("pos-1", 1))
        assertTrue(AllocationEngine.isObligationPriorityPos("pos-2", 2))
        assertFalse(AllocationEngine.isObligationPriorityPos("pos-3", 3))
        assertFalse(AllocationEngine.isObligationPriorityPos("pos-4", null))
        assertFalse(AllocationEngine.isObligationPriorityPos(AllocationEngine.BUFFER_POS_ID, 1))
        assertFalse(AllocationEngine.isObligationPriorityPos(AllocationEngine.JAJAN_POS_ID, 2))
    }

    @Test
    fun `negative balances from overspending are preserved across income add edit and delete`() {
        var snap = AllocationEngine.createDefaultSnapshot()
        val day1 = "2026-12-01"
        val day2 = "2026-12-02"

        // Hari 1: pemasukan Rp 45.000 -> pos-1 = 10.000, buffer = 5.000, jajan = 5.000
        val e1 = DailyHistoryEntry("tx-1", day1, 45_000L, AllocationEngine.emptyAllocationResult(snap.totalTarget), 1000L)
        val (s1, m1) = AllocationEngine.recalculateDateAllocation(snap, day1, listOf(e1))
        snap = s1.copy(history = m1)

        // Simulasikan Catat Pemakaian melebihi saldo (menjadi minus) pada pos-1, Penyangga, dan Jajan
        snap = snap.copy(
            positions = snap.positions.map {
                if (it.id == "pos-1") it.copy(balance = -5_000L) else it
            },
            bufferBalance = -3_000L,
            jajanBalance = -2_000L
        )

        // Tambah pemasukan di Hari 2 sebesar Rp 10.000 (hanya mengisi pos-1 Rp 10.000; delta buffer=0, delta jajan=0)
        val e2 = DailyHistoryEntry("tx-2", day2, 10_000L, AllocationEngine.emptyAllocationResult(snap.totalTarget), 2000L)
        val (s2, m2) = AllocationEngine.recalculateDateAllocation(snap, day2, listOf(e2))
        snap = s2.copy(history = snap.history + m2)

        assertEquals(5_000L, snap.positions.first { it.id == "pos-1" }.balance)
        assertEquals(-3_000L, snap.bufferBalance)
        assertEquals(-2_000L, snap.jajanBalance)

        // Hapus pemasukan Hari 2 -> saldo pos-1 kembali ke -5.000 (tidak boleh terkunci jadi 0)
        val (s3, m3) = AllocationEngine.recalculateDateAllocation(snap, day2, emptyList())
        snap = s3.copy(history = snap.history.filter { it.dateIso != day2 } + m3)

        assertEquals(-5_000L, snap.positions.first { it.id == "pos-1" }.balance)
        assertEquals(-3_000L, snap.bufferBalance)
        assertEquals(-2_000L, snap.jajanBalance)
    }

    @Test
    fun `revertAllocation preserves negative balances when overspending occurred`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val day1 = AllocationEngine.allocateIncome(
            income = 45_000L,
            totalTarget = base.totalTarget,
            bufferRatio = base.bufferRatio,
            positions = base.positions
        )
        val afterDay1 = AllocationEngine.applyAllocation(base, day1)

        // Simulasikan pengeluaran melebihi saldo (saldo pos-1 menjadi Rp 2.000 setelah dipakai Rp 8.000, buffer Rp 1.000, jajan Rp 1.000)
        val afterSpend = afterDay1.copy(
            positions = afterDay1.positions.map {
                if (it.id == "pos-1") it.copy(balance = 2_000L) else it
            },
            bufferBalance = 1_000L,
            jajanBalance = 1_000L
        )

        val reverted = AllocationEngine.revertAllocation(afterSpend, day1)
        assertEquals(-8_000L, reverted.positions.first { it.id == "pos-1" }.balance)
        assertEquals(-4_000L, reverted.bufferBalance)
        assertEquals(-4_000L, reverted.jajanBalance)
    }

    @Test
    fun `backup position and date validators reject NaN, negative, overflowing percent, and sanitize invalid dates`() {
        val valid = AllocationEngine.validateBackupPosition(
            id = " pos-1 ",
            name = " Tabungan ",
            percent = 40.0,
            priority = 0,
            balance = -2_000L,
            shortfall = -500L,
            goalBalance = 0L
        )
        assertEquals("pos-1", valid.id)
        assertEquals("Tabungan", valid.name)
        assertEquals(1, valid.priority)
        assertEquals(-2_000L, valid.balance)
        assertEquals(0L, valid.shortfall)
        assertEquals(null, valid.goalBalance)

        // Invalid percentages (NaN, Infinity, 0, negative, >100) and blank ID/name must throw
        val invalidInputs = listOf(
            Triple("p1", "Valid", Double.NaN),
            Triple("p1", "Valid", Double.POSITIVE_INFINITY),
            Triple("p1", "Valid", 0.0),
            Triple("p1", "Valid", -10.0),
            Triple("p1", "Valid", 101.0),
            Triple(" ", "Valid", 10.0),
            Triple("p1", " ", 10.0)
        )
        invalidInputs.forEach { (id, name, pct) ->
            var threw = false
            try {
                AllocationEngine.validateBackupPosition(id, name, pct, 1, 0L, 0L, null)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected failure for ($id, $name, $pct)", threw)
        }

        // Total percent > 100.05 must throw, while <= 100.0 succeeds
        AllocationEngine.validateBackupPositionsTotalPercent(
            listOf(valid, valid.copy(id = "pos-2", percent = 60.0))
        )
        var threwOverflow = false
        try {
            AllocationEngine.validateBackupPositionsTotalPercent(
                listOf(valid.copy(percent = 60.0), valid.copy(id = "pos-2", percent = 41.0))
            )
        } catch (_: IllegalArgumentException) {
            threwOverflow = true
        }
        assertTrue(threwOverflow)

        // Date sanitization
        assertEquals("2026-12-03", AllocationEngine.sanitizeIsoDateOrFallback(" 2026-12-03 ", "2026-01-01"))
        assertEquals("2026-01-01", AllocationEngine.sanitizeIsoDateOrFallback("2026-02-31", "2026-01-01"))
        assertEquals("2026-01-01", AllocationEngine.sanitizeIsoDateOrFallback("bad-date", "2026-01-01"))
    }
}

