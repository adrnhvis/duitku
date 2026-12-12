package com.example.domain

import com.example.domain.model.AllocationResult
import com.example.domain.model.AllocationRow
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import com.example.domain.model.CategoryCashflowItem
import com.example.domain.model.CoverFromBufferOutcome
import com.example.domain.model.CoveredShortfallItem
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.DailyIncomeGroup
import com.example.domain.model.ExpenseBarPoint
import com.example.domain.model.ExpenseChartGranularity
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.MonthlyCashflowReport
import com.example.domain.model.PositionWithTarget
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import com.example.domain.model.TargetBreakdown
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object AllocationEngine {

    const val BUFFER_POS_ID = "__buffer__"
    const val JAJAN_POS_ID = "__jajan__"

    fun isObligationPriorityPos(posId: String, priority: Int?): Boolean {
        if (posId == BUFFER_POS_ID || posId == JAJAN_POS_ID) return false
        return priority == 1 || priority == 2
    }

    fun createDefaultSnapshot(): AppDataSnapshot {
        val target = 35_000L
        val defaultPositions = listOf(
            BudgetPosition("pos-1", "Angsuran rumah", (10_000.0 / target) * 100.0, 1, 0L, 0L),
            BudgetPosition("pos-2", "Simpanan bulanan", (5_000.0 / target) * 100.0, 2, 0L, 0L),
            BudgetPosition("pos-3", "Paket bulanan", (5_000.0 / target) * 100.0, 3, 0L, 0L),
            BudgetPosition("pos-4", "Dana darurat", (5_000.0 / target) * 100.0, 4, 0L, 0L),
            BudgetPosition("pos-5", "Oli motor", (5_000.0 / target) * 100.0, 5, 0L, 0L),
            BudgetPosition("pos-6", "Beli pakaian", (5_000.0 / target) * 100.0, 6, 0L, 0L)
        )
        return AppDataSnapshot(
            totalTarget = target,
            bufferRatio = 50,
            bufferBalance = 0L,
            jajanBalance = 0L,
            positions = defaultPositions,
            history = emptyList()
        )
    }

    fun getSortedPositionsWithTargets(
        positions: List<BudgetPosition>,
        totalTarget: Long
    ): TargetBreakdown {
        val sorted = positions.sortedBy { it.priority }
        val totalPercent = sorted.sumOf { it.percent }

        var sumAllocatedTarget = 0L
        val rawItems = sorted.map { p ->
            val nominal = floor((totalTarget.toDouble() * p.percent + 1e-6) / 100.0).toLong()
            sumAllocatedTarget += nominal
            PositionWithTarget(position = p, target = nominal)
        }.toMutableList()

        if (rawItems.isNotEmpty() && abs(100.0 - totalPercent) < 0.01) {
            val diff = totalTarget - sumAllocatedTarget
            if (diff != 0L) {
                val last = rawItems.last()
                rawItems[rawItems.lastIndex] = last.copy(target = last.target + diff)
                sumAllocatedTarget += diff
            }
        }

        val jajanPercent = max(0.0, 100.0 - totalPercent)
        val jajanTarget = max(0L, totalTarget - sumAllocatedTarget)

        return TargetBreakdown(
            items = rawItems,
            totalPercent = totalPercent,
            totalMandatoryTarget = sumAllocatedTarget,
            jajanPercent = jajanPercent,
            jajanTarget = jajanTarget
        )
    }

    fun allocateIncome(
        income: Long,
        totalTarget: Long,
        bufferRatio: Int,
        positions: List<BudgetPosition>
    ): AllocationResult {
        val cleanIncome = max(0L, income)
        val breakdown = getSortedPositionsWithTargets(positions, totalTarget)
        val posList = breakdown.items
        val rows = mutableListOf<AllocationRow>()
        val paidShortfalls = linkedMapOf<String, Long>()
        var bufferAdded = 0L
        var jajanAdded = 0L
        val isEnough = cleanIncome >= totalTarget

        if (!isEnough) {
            var remaining = cleanIncome
            for (item in posList) {
                val filled = min(remaining, item.target)
                val shortage = item.target - filled
                remaining -= filled
                rows.add(
                    AllocationRow(
                        posId = item.position.id,
                        name = item.position.name,
                        percent = item.position.percent,
                        priority = item.position.priority,
                        target = item.target,
                        filled = filled,
                        shortage = shortage
                    )
                )
            }
            if (remaining > 0L) {
                jajanAdded += remaining
            }
            return AllocationResult(
                income = cleanIncome,
                totalTarget = totalTarget,
                isEnough = false,
                rows = rows,
                paidShortfalls = emptyMap(),
                bufferAdded = bufferAdded,
                jajanAdded = jajanAdded,
                jajanTargetFromPercent = breakdown.jajanTarget
            )
        }

        // Kondisi B: Pendapatan >= totalTarget
        for (item in posList) {
            rows.add(
                AllocationRow(
                    posId = item.position.id,
                    name = item.position.name,
                    percent = item.position.percent,
                    priority = item.position.priority,
                    target = item.target,
                    filled = item.target,
                    shortage = 0L
                )
            )
        }

        var remaining = cleanIncome - breakdown.totalMandatoryTarget

        for (item in posList) {
            val prevShortfall = max(0L, item.position.shortfall)
            if (prevShortfall > 0L && remaining > 0L) {
                val pay = min(remaining, prevShortfall)
                paidShortfalls[item.position.id] = pay
                remaining -= pay
            }
        }

        if (breakdown.jajanPercent > 0.0 && breakdown.jajanTarget > 0L && remaining > 0L) {
            val autoJajan = min(remaining, breakdown.jajanTarget)
            jajanAdded += autoJajan
            remaining -= autoJajan
        }

        if (remaining > 0L) {
            val toBuffer = floor((remaining.toDouble() * bufferRatio.toDouble()) / 100.0).toLong()
            val toJajan = remaining - toBuffer
            bufferAdded += toBuffer
            jajanAdded += toJajan
        }

        return AllocationResult(
            income = cleanIncome,
            totalTarget = totalTarget,
            isEnough = true,
            rows = rows,
            paidShortfalls = paidShortfalls,
            bufferAdded = bufferAdded,
            jajanAdded = jajanAdded,
            jajanTargetFromPercent = breakdown.jajanTarget
        )
    }

    fun applyAllocation(snapshot: AppDataSnapshot, result: AllocationResult): AppDataSnapshot {
        val rowById = result.rows.associateBy { it.posId }
        val updatedPositions = snapshot.positions.map { pos ->
            val row = rowById[pos.id]
            val paid = result.paidShortfalls[pos.id] ?: 0L
            val filled = row?.filled ?: 0L
            val newShortage = row?.shortage ?: 0L
            pos.copy(
                balance = pos.balance + filled + paid,
                shortfall = max(0L, pos.shortfall + newShortage - paid)
            )
        }
        return snapshot.copy(
            positions = updatedPositions,
            bufferBalance = snapshot.bufferBalance + result.bufferAdded,
            jajanBalance = snapshot.jajanBalance + result.jajanAdded
        )
    }

    fun revertAllocation(snapshot: AppDataSnapshot, result: AllocationResult): AppDataSnapshot {
        val rowById = result.rows.associateBy { it.posId }
        val updatedPositions = snapshot.positions.map { pos ->
            val row = rowById[pos.id]
            val paid = result.paidShortfalls[pos.id] ?: 0L
            val filled = row?.filled ?: 0L
            val oldShortage = row?.shortage ?: 0L
            pos.copy(
                balance = pos.balance - filled - paid,
                shortfall = max(0L, pos.shortfall - oldShortage) + paid
            )
        }
        return snapshot.copy(
            positions = updatedPositions,
            bufferBalance = snapshot.bufferBalance - result.bufferAdded,
            jajanBalance = snapshot.jajanBalance - result.jajanAdded
        )
    }

    fun emptyAllocationResult(
        totalTarget: Long,
        isEnough: Boolean = false
    ): AllocationResult = AllocationResult(
        income = 0L,
        totalTarget = totalTarget,
        isEnough = isEnough,
        rows = emptyList(),
        paidShortfalls = emptyMap(),
        bufferAdded = 0L,
        jajanAdded = 0L,
        jajanTargetFromPercent = 0L
    )

    /**
     * Menggabungkan kontribusi alokasi dari semua entri pada satu tanggal
     * (mendukung data baru yang terpusat di entri terbaru maupun data lama per-entri).
     */
    fun combineHistoryResults(entries: List<DailyHistoryEntry>): AllocationResult {
        if (entries.isEmpty()) return emptyAllocationResult(0L)
        val rowAccum = linkedMapOf<String, AllocationRow>()
        val paidAccum = linkedMapOf<String, Long>()
        var bufferSum = 0L
        var jajanSum = 0L
        var totalIncome = 0L

        for (entry in entries) {
            totalIncome += entry.income
            for (row in entry.result.rows) {
                val prev = rowAccum[row.posId]
                rowAccum[row.posId] = if (prev == null) {
                    row
                } else {
                    prev.copy(
                        target = max(prev.target, row.target),
                        filled = prev.filled + row.filled,
                        shortage = prev.shortage + row.shortage
                    )
                }
            }
            for ((posId, paid) in entry.result.paidShortfalls) {
                paidAccum[posId] = (paidAccum[posId] ?: 0L) + paid
            }
            bufferSum += entry.result.bufferAdded
            jajanSum += entry.result.jajanAdded
        }

        val latest = entries.maxWith(compareBy<DailyHistoryEntry> { it.createdAtMillis }.thenBy { it.id })
        val totalTarget = entries.maxOfOrNull { it.result.totalTarget } ?: 0L
        return AllocationResult(
            income = totalIncome,
            totalTarget = totalTarget,
            isEnough = latest.result.isEnough,
            rows = rowAccum.values.toList(),
            paidShortfalls = paidAccum,
            bufferAdded = bufferSum,
            jajanAdded = jajanSum,
            jajanTargetFromPercent = latest.result.jajanTargetFromPercent
        )
    }

    /**
     * Mengembalikan posisi dengan nilai shortfall sebelum tanggal yang sedang dihitung ulang,
     * agar logika penutupan kekurangan hanya melihat kekurangan dari tanggal lain.
     */
    fun baselinePositionsForDateRecalc(
        positions: List<BudgetPosition>,
        oldDateAlloc: AllocationResult
    ): List<BudgetPosition> {
        val oldRowById = oldDateAlloc.rows.associateBy { it.posId }
        return positions.map { pos ->
            val oldShortAdded = oldRowById[pos.id]?.shortage ?: 0L
            val oldShortPaid = oldDateAlloc.paidShortfalls[pos.id] ?: 0L
            pos.copy(shortfall = max(0L, pos.shortfall - oldShortAdded + oldShortPaid))
        }
    }

    /**
     * Menerapkan HANYA selisih (delta) antara alokasi baru dan alokasi lama suatu tanggal
     * ke saldo pos, Dana Penyangga, Jajan, dan Kurang yang Belum Ditutup.
     */
    fun applyAllocationDelta(
        snapshot: AppDataSnapshot,
        oldDateAlloc: AllocationResult,
        newDateAlloc: AllocationResult
    ): AppDataSnapshot {
        val oldRowById = oldDateAlloc.rows.associateBy { it.posId }
        val newRowById = newDateAlloc.rows.associateBy { it.posId }

        val updatedPositions = snapshot.positions.map { pos ->
            val oldRow = oldRowById[pos.id]
            val newRow = newRowById[pos.id]
            val oldPaid = oldDateAlloc.paidShortfalls[pos.id] ?: 0L
            val newPaid = newDateAlloc.paidShortfalls[pos.id] ?: 0L

            val oldIn = (oldRow?.filled ?: 0L) + oldPaid
            val newIn = (newRow?.filled ?: 0L) + newPaid
            val deltaBalance = newIn - oldIn

            val oldShortAdded = oldRow?.shortage ?: 0L
            val newShortAdded = newRow?.shortage ?: 0L
            val deltaShortfall = (newShortAdded - newPaid) - (oldShortAdded - oldPaid)

            pos.copy(
                balance = pos.balance + deltaBalance,
                shortfall = max(0L, pos.shortfall + deltaShortfall)
            )
        }

        val deltaBuffer = newDateAlloc.bufferAdded - oldDateAlloc.bufferAdded
        val deltaJajan = newDateAlloc.jajanAdded - oldDateAlloc.jajanAdded

        return snapshot.copy(
            positions = updatedPositions,
            bufferBalance = snapshot.bufferBalance + deltaBuffer,
            jajanBalance = snapshot.jajanBalance + deltaJajan
        )
    }

    /**
     * Menghitung ulang alokasi satu tanggal berdasarkan TOTAL pendapatan tanggal tersebut,
     * lalu menerapkan selisihnya terhadap alokasi sebelumnya tanpa mengubah tanggal lain.
     * Hasil alokasi tanggal ditempatkan pada entri terbaru tanggal tersebut agar laporan
     * tidak pernah menghitung ganda.
     */
    fun recalculateDateAllocation(
        snapshot: AppDataSnapshot,
        dateIso: String,
        updatedEntriesForDate: List<DailyHistoryEntry>
    ): Pair<AppDataSnapshot, List<DailyHistoryEntry>> {
        val existingEntriesForDate = snapshot.history.filter { it.dateIso == dateIso }
        val oldAlloc = combineHistoryResults(existingEntriesForDate)

        if (updatedEntriesForDate.isEmpty()) {
            val zeroAlloc = emptyAllocationResult(snapshot.totalTarget)
            val updatedSnap = applyAllocationDelta(snapshot, oldAlloc, zeroAlloc)
            return updatedSnap to emptyList()
        }

        val newTotalIncome = updatedEntriesForDate.sumOf { it.income }
        val baselinePositions = baselinePositionsForDateRecalc(snapshot.positions, oldAlloc)
        val newAlloc = allocateIncome(
            income = newTotalIncome,
            totalTarget = snapshot.totalTarget,
            bufferRatio = snapshot.bufferRatio,
            positions = baselinePositions
        )
        val updatedSnap = applyAllocationDelta(snapshot, oldAlloc, newAlloc)

        val canonicalId = updatedEntriesForDate
            .maxWith(compareBy<DailyHistoryEntry> { it.createdAtMillis }.thenBy { it.id })
            .id

        val placeholder = emptyAllocationResult(
            totalTarget = newAlloc.totalTarget,
            isEnough = newAlloc.isEnough
        )
        val mappedEntries = updatedEntriesForDate.map { entry ->
            if (entry.id == canonicalId) {
                entry.copy(result = newAlloc)
            } else {
                entry.copy(result = placeholder)
            }
        }
        return updatedSnap to mappedEntries
    }

    /**
     * Memperbaiki saldo & hasil alokasi data lama HANYA jika ditemukan tanggal yang memiliki
     * lebih dari 1 entri dengan perhitungan per-entri lama. Tanggal lain dan seluruh riwayat
     * tetap utuh tanpa menghapus data apa pun.
     */
    fun reconcileLegacyMultiEntryDatesIfNeeded(snapshot: AppDataSnapshot): AppDataSnapshot? {
        val byDate = snapshot.history.groupBy { it.dateIso }
        val dirtyDates = byDate.entries
            .filter { (_, entries) ->
                if (entries.size <= 1) return@filter false
                val totalIncome = entries.sumOf { it.income }
                val canonical = entries.maxWith(
                    compareBy<DailyHistoryEntry> { it.createdAtMillis }.thenBy { it.id }
                )
                val othersClean = entries
                    .filter { it.id != canonical.id }
                    .all {
                        it.result.rows.isEmpty() &&
                            it.result.paidShortfalls.isEmpty() &&
                            it.result.bufferAdded == 0L &&
                            it.result.jajanAdded == 0L &&
                            it.result.income == 0L
                    }
                val canonicalValid = canonical.result.income == totalIncome &&
                    canonical.result.rows.isNotEmpty()
                !(othersClean && canonicalValid)
            }
            .map { it.key }
            .sorted()

        if (dirtyDates.isEmpty()) return null

        var runningSnapshot = snapshot
        val updatedHistoryById = snapshot.history.associateBy { it.id }.toMutableMap()

        for (dateIso in dirtyDates) {
            val entries = runningSnapshot.history.filter { it.dateIso == dateIso }
            val (nextSnap, mappedEntries) = recalculateDateAllocation(
                snapshot = runningSnapshot,
                dateIso = dateIso,
                updatedEntriesForDate = entries
            )
            mappedEntries.forEach { updatedHistoryById[it.id] = it }
            val updatedHistoryList = runningSnapshot.history.map { updatedHistoryById[it.id] ?: it }
            runningSnapshot = nextSnap.copy(history = updatedHistoryList)
        }
        return runningSnapshot
    }

    /**
     * Mengelompokkan entri riwayat pendapatan per tanggal (urutan tanggal terbaru lebih dulu).
     */
    fun groupHistoryByDate(
        history: List<DailyHistoryEntry>,
        fallbackTotalTarget: Long = 0L
    ): List<DailyIncomeGroup> {
        if (history.isEmpty()) return emptyList()
        return history
            .groupBy { it.dateIso }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, entries) ->
                val sortedEntries = entries.sortedWith(
                    compareByDescending<DailyHistoryEntry> { it.createdAtMillis }
                        .thenByDescending { it.id }
                )
                val totalIncome = sortedEntries.sumOf { it.income }
                val canonical = sortedEntries.firstOrNull {
                    it.result.rows.isNotEmpty() || it.result.income == totalIncome
                } ?: sortedEntries.first()

                val target = canonical.result.totalTarget.takeIf { it > 0L } ?: fallbackTotalTarget
                val hasDateLevelResult = canonical.result.income == totalIncome &&
                    (canonical.result.rows.isNotEmpty() || sortedEntries.size == 1)

                val isEnough = if (hasDateLevelResult) {
                    canonical.result.isEnough
                } else {
                    totalIncome >= target
                }
                val totalShortage = if (isEnough) {
                    0L
                } else if (hasDateLevelResult) {
                    val rowShort = canonical.result.rows.sumOf { it.shortage }
                    if (rowShort > 0L) rowShort else max(0L, target - totalIncome)
                } else {
                    max(0L, target - totalIncome)
                }

                DailyIncomeGroup(
                    dateIso = dateIso,
                    totalIncome = totalIncome,
                    totalTarget = target,
                    isEnough = isEnough,
                    totalShortage = totalShortage,
                    dateResult = canonical.result,
                    entries = sortedEntries
                )
            }
    }

    fun coverShortfallsFromBuffer(snapshot: AppDataSnapshot): CoverFromBufferOutcome {
        var remainingBuffer = max(0L, snapshot.bufferBalance)
        if (remainingBuffer <= 0L) {
            return CoverFromBufferOutcome(snapshot, emptyList(), 0L)
        }

        val sortedIds = snapshot.positions.sortedBy { it.priority }.map { it.id }
        val coveredMap = linkedMapOf<String, Long>()
        val coveredItems = mutableListOf<CoveredShortfallItem>()
        val posById = snapshot.positions.associateBy { it.id }

        for (id in sortedIds) {
            val pos = posById[id] ?: continue
            if (pos.shortfall > 0L && remainingBuffer > 0L) {
                val pay = min(remainingBuffer, pos.shortfall)
                remainingBuffer -= pay
                coveredMap[id] = pay
                coveredItems.add(CoveredShortfallItem(id, pos.name, pay))
            }
        }

        val updatedPositions = snapshot.positions.map { pos ->
            val pay = coveredMap[pos.id] ?: 0L
            if (pay > 0L) {
                pos.copy(
                    balance = pos.balance + pay,
                    shortfall = max(0L, pos.shortfall - pay)
                )
            } else {
                pos
            }
        }

        val totalCovered = coveredItems.sumOf { it.amount }
        val updated = snapshot.copy(
            bufferBalance = remainingBuffer,
            positions = updatedPositions
        )
        return CoverFromBufferOutcome(updated, coveredItems, totalCovered)
    }

    /**
     * Menyusun laporan arus kas bulanan (total pendapatan vs pengeluaran)
     * yang dikelompokkan per kategori prioritas kebutuhan, Dana Penyangga, dan Jajan.
     */
    fun buildMonthlyCashflowReport(
        snapshot: AppDataSnapshot,
        monthIso: String
    ): MonthlyCashflowReport {
        val monthHistory = snapshot.history.filter { it.dateIso.startsWith(monthIso) }
        val monthExpenses = snapshot.expenses
            .filter { it.dateIso.startsWith(monthIso) }
            .sortedByDescending { it.createdAtMillis }
        return aggregateCashflowReport(snapshot, monthHistory, monthExpenses, monthIso)
    }

    /**
     * Menyusun laporan arus kas berdasarkan rentang tanggal inklusif [startIso]..[endIso]
     * (atau seluruh waktu jika null).
     */
    fun buildCashflowReportForRange(
        snapshot: AppDataSnapshot,
        startIso: String?,
        endIso: String?,
        periodKey: String
    ): MonthlyCashflowReport {
        val filteredHistory = filterHistoryByRange(snapshot.history, startIso, endIso)
        val filteredExpenses = filterExpensesByRange(snapshot.expenses, startIso, endIso)
            .sortedByDescending { it.createdAtMillis }
        return aggregateCashflowReport(snapshot, filteredHistory, filteredExpenses, periodKey)
    }

    fun filterHistoryByRange(
        history: List<DailyHistoryEntry>,
        startIso: String?,
        endIso: String?
    ): List<DailyHistoryEntry> {
        if (startIso == null || endIso == null) return history
        return history.filter { it.dateIso >= startIso && it.dateIso <= endIso }
    }

    fun filterExpensesByRange(
        expenses: List<ExpenseEntry>,
        startIso: String?,
        endIso: String?
    ): List<ExpenseEntry> {
        if (startIso == null || endIso == null) return expenses
        return expenses.filter { it.dateIso >= startIso && it.dateIso <= endIso }
    }

    private fun aggregateCashflowReport(
        snapshot: AppDataSnapshot,
        periodHistory: List<DailyHistoryEntry>,
        periodExpenses: List<ExpenseEntry>,
        periodKey: String
    ): MonthlyCashflowReport {
        val totalIncome = periodHistory.sumOf { it.income }
        val totalExpense = periodExpenses.sumOf { it.amount }

        val incomeByPos = linkedMapOf<String, Long>()
        val historicalNames = linkedMapOf<String, String>()
        val historicalPriorities = linkedMapOf<String, Int>()
        var bufferIncome = 0L
        var jajanIncome = 0L

        for (entry in periodHistory) {
            for (row in entry.result.rows) {
                incomeByPos[row.posId] = (incomeByPos[row.posId] ?: 0L) + row.filled
                historicalNames.putIfAbsent(row.posId, row.name)
                historicalPriorities.putIfAbsent(row.posId, row.priority)
            }
            for ((posId, paid) in entry.result.paidShortfalls) {
                incomeByPos[posId] = (incomeByPos[posId] ?: 0L) + paid
            }
            bufferIncome += entry.result.bufferAdded
            jajanIncome += entry.result.jajanAdded
        }

        val expenseByPos = linkedMapOf<String, Long>()
        for (exp in periodExpenses) {
            expenseByPos[exp.posId] = (expenseByPos[exp.posId] ?: 0L) + exp.amount
            historicalNames.putIfAbsent(exp.posId, exp.posName)
            historicalPriorities.putIfAbsent(exp.posId, exp.priority)
        }

        val categories = mutableListOf<CategoryCashflowItem>()
        val activeIds = mutableSetOf<String>()

        snapshot.positions.sortedBy { it.priority }.forEach { pos ->
            activeIds.add(pos.id)
            categories.add(
                CategoryCashflowItem(
                    posId = pos.id,
                    name = pos.name,
                    priority = pos.priority,
                    isMandatoryPos = true,
                    incomeAllocated = incomeByPos[pos.id] ?: 0L,
                    expenseTotal = expenseByPos[pos.id] ?: 0L
                )
            )
        }

        // Sertakan kategori lama yang sudah dihapus namun punya transaksi pada bulan ini
        val orphanIds = (incomeByPos.keys + expenseByPos.keys)
            .filter { it !in activeIds && it != BUFFER_POS_ID && it != JAJAN_POS_ID }
            .sortedBy { historicalPriorities[it] ?: 900 }

        for (orphanId in orphanIds) {
            categories.add(
                CategoryCashflowItem(
                    posId = orphanId,
                    name = historicalNames[orphanId] ?: "Pos Lainnya",
                    priority = historicalPriorities[orphanId] ?: 900,
                    isMandatoryPos = true,
                    incomeAllocated = incomeByPos[orphanId] ?: 0L,
                    expenseTotal = expenseByPos[orphanId] ?: 0L
                )
            )
        }

        categories.add(
            CategoryCashflowItem(
                posId = BUFFER_POS_ID,
                name = "Dana Penyangga",
                priority = 998,
                isMandatoryPos = false,
                incomeAllocated = bufferIncome,
                expenseTotal = expenseByPos[BUFFER_POS_ID] ?: 0L
            )
        )

        categories.add(
            CategoryCashflowItem(
                posId = JAJAN_POS_ID,
                name = "Jajan",
                priority = 999,
                isMandatoryPos = false,
                incomeAllocated = jajanIncome,
                expenseTotal = expenseByPos[JAJAN_POS_ID] ?: 0L
            )
        )

        return MonthlyCashflowReport(
            monthIso = periodKey,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            categories = categories,
            monthExpenses = periodExpenses
        )
    }

    fun formatRupiah(amount: Long): String {
        val sign = if (amount < 0L) "-" else ""
        val absStr = abs(amount).toString()
        val sb = StringBuilder()
        var count = 0
        for (i in absStr.length - 1 downTo 0) {
            sb.append(absStr[i])
            count++
            if (count % 3 == 0 && i > 0) {
                sb.append('.')
            }
        }
        return "${sign}Rp ${sb.reverse()}"
    }

    fun formatPercent(pct: Double): String {
        val formatted = String.format(Locale.US, "%.2f", pct)
        return formatted.replace(Regex("\\.?0+$"), "") + "%"
    }

    fun todayIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun currentMonthIso(): String = todayIso().substring(0, 7)

    fun yesterdayIso(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun tomorrowIso(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun formatFriendlyDate(isoDate: String): String {
        return when (isoDate) {
            todayIso() -> "Hari ini"
            yesterdayIso() -> "Kemarin"
            tomorrowIso() -> "Besok"
            else -> formatIndonesianDate(isoDate)
        }
    }

    fun formatIndonesianDate(isoDate: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoDate) ?: return isoDate
            val formatter = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
            formatter.format(date)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatTimeHm(millis: Long): String {
        return try {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
        } catch (_: Exception) {
            "--:--"
        }
    }

    fun formatIndonesianMonth(isoMonth: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(isoMonth) ?: return isoMonth
            val formatter = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID"))
            formatter.format(date)
        } catch (_: Exception) {
            isoMonth
        }
    }

    fun shiftMonthIso(isoMonth: String, deltaMonths: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(isoMonth) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = date
            cal.add(Calendar.MONTH, deltaMonths)
            parser.format(cal.time)
        } catch (_: Exception) {
            currentMonthIso()
        }
    }

    fun weekRangeForDate(isoDate: String): Pair<String, String> {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(isoDate) ?: Date()
            val cal = Calendar.getInstance(Locale.US).apply {
                firstDayOfWeek = Calendar.MONDAY
                time = date
            }
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            val diffToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else (Calendar.MONDAY - dayOfWeek)
            cal.add(Calendar.DAY_OF_YEAR, diffToMonday)
            val startIso = parser.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 6)
            val endIso = parser.format(cal.time)
            startIso to endIso
        } catch (_: Exception) {
            val today = todayIso()
            today to today
        }
    }

    fun shiftWeekStartIso(weekStartIso: String, deltaWeeks: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val normalizedStart = weekRangeForDate(weekStartIso).first
            val date = parser.parse(normalizedStart) ?: Date()
            val cal = Calendar.getInstance(Locale.US).apply {
                time = date
                add(Calendar.DAY_OF_YEAR, deltaWeeks * 7)
            }
            weekRangeForDate(parser.format(cal.time)).first
        } catch (_: Exception) {
            weekRangeForDate(todayIso()).first
        }
    }

    fun monthDateRange(monthIso: String): Pair<String, String> {
        return try {
            val monthParser = SimpleDateFormat("yyyy-MM", Locale.US)
            val dateParser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = monthParser.parse(monthIso) ?: Date()
            val cal = Calendar.getInstance(Locale.US).apply {
                time = date
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val startIso = dateParser.format(cal.time)
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            val endIso = dateParser.format(cal.time)
            startIso to endIso
        } catch (_: Exception) {
            val curMonth = currentMonthIso()
            "$curMonth-01" to "$curMonth-28"
        }
    }

    fun formatWeekRangeLabel(startIso: String, endIso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val startDate = parser.parse(startIso) ?: return "$startIso – $endIso"
            val endDate = parser.parse(endIso) ?: return "$startIso – $endIso"
            val idLocale = Locale.forLanguageTag("id-ID")

            val calStart = Calendar.getInstance(Locale.US).apply { time = startDate }
            val calEnd = Calendar.getInstance(Locale.US).apply { time = endDate }
            val sameYear = calStart.get(Calendar.YEAR) == calEnd.get(Calendar.YEAR)
            val sameMonth = sameYear && calStart.get(Calendar.MONTH) == calEnd.get(Calendar.MONTH)

            when {
                sameMonth -> {
                    val dayFmt = SimpleDateFormat("d", idLocale)
                    val endFmt = SimpleDateFormat("d MMM yyyy", idLocale)
                    "${dayFmt.format(startDate)}–${endFmt.format(endDate)}"
                }
                sameYear -> {
                    val startFmt = SimpleDateFormat("d MMM", idLocale)
                    val endFmt = SimpleDateFormat("d MMM yyyy", idLocale)
                    "${startFmt.format(startDate)} – ${endFmt.format(endDate)}"
                }
                else -> {
                    val fullFmt = SimpleDateFormat("d MMM yyyy", idLocale)
                    "${fullFmt.format(startDate)} – ${fullFmt.format(endDate)}"
                }
            }
        } catch (_: Exception) {
            "$startIso – $endIso"
        }
    }

    fun formatWeekRelativeBadge(weekStartIso: String): String? {
        val currentWeekStart = weekRangeForDate(todayIso()).first
        return when (weekStartIso) {
            currentWeekStart -> "Minggu ini"
            shiftWeekStartIso(currentWeekStart, -1) -> "Minggu lalu"
            shiftWeekStartIso(currentWeekStart, 1) -> "Minggu depan"
            else -> null
        }
    }

    fun resolveReportDateRange(
        mode: ReportPeriodMode,
        weekStartIso: String,
        monthIso: String
    ): ReportDateRange {
        return when (mode) {
            ReportPeriodMode.WEEK -> {
                val (start, end) = weekRangeForDate(weekStartIso)
                ReportDateRange(
                    mode = ReportPeriodMode.WEEK,
                    startIso = start,
                    endIso = end,
                    displayLabel = formatWeekRangeLabel(start, end),
                    subtitleLabel = formatWeekRelativeBadge(start) ?: "Senin – Minggu"
                )
            }
            ReportPeriodMode.MONTH -> {
                val (start, end) = monthDateRange(monthIso)
                val idLocale = Locale.forLanguageTag("id-ID")
                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val shortRange = try {
                    val s = parser.parse(start)
                    val e = parser.parse(end)
                    if (s != null && e != null) {
                        val dFmt = SimpleDateFormat("d", idLocale)
                        val mFmt = SimpleDateFormat("d MMM", idLocale)
                        "${dFmt.format(s)}–${mFmt.format(e)}"
                    } else null
                } catch (_: Exception) {
                    null
                }
                val currentMonth = currentMonthIso()
                val rel = when (monthIso) {
                    currentMonth -> "Bulan ini"
                    shiftMonthIso(currentMonth, -1) -> "Bulan lalu"
                    else -> null
                }
                val subtitle = listOfNotNull(rel, shortRange).joinToString(" • ").ifBlank { null }
                ReportDateRange(
                    mode = ReportPeriodMode.MONTH,
                    startIso = start,
                    endIso = end,
                    displayLabel = formatIndonesianMonth(monthIso),
                    subtitleLabel = subtitle
                )
            }
            ReportPeriodMode.ALL -> ReportDateRange(
                mode = ReportPeriodMode.ALL,
                startIso = null,
                endIso = null,
                displayLabel = "Semua Waktu",
                subtitleLabel = "Seluruh riwayat tercatat"
            )
        }
    }

    fun availableWeekStarts(
        history: List<DailyHistoryEntry>,
        expenses: List<ExpenseEntry>,
        selectedWeekStartIso: String
    ): List<String> {
        val currentWeekStart = weekRangeForDate(todayIso()).first
        val set = linkedSetOf<String>()
        for (i in 0..5) {
            set.add(shiftWeekStartIso(currentWeekStart, -i))
        }
        set.add(weekRangeForDate(selectedWeekStartIso).first)
        history.forEach { set.add(weekRangeForDate(it.dateIso).first) }
        expenses.forEach { set.add(weekRangeForDate(it.dateIso).first) }
        return set.sortedDescending()
    }

    fun availableMonths(
        history: List<DailyHistoryEntry>,
        expenses: List<ExpenseEntry>,
        selectedMonthIso: String
    ): List<String> {
        val currentMonth = currentMonthIso()
        val set = linkedSetOf<String>()
        for (i in 0..5) {
            set.add(shiftMonthIso(currentMonth, -i))
        }
        if (selectedMonthIso.length >= 7) {
            set.add(selectedMonthIso.substring(0, 7))
        }
        history.forEach { if (it.dateIso.length >= 7) set.add(it.dateIso.substring(0, 7)) }
        expenses.forEach { if (it.dateIso.length >= 7) set.add(it.dateIso.substring(0, 7)) }
        return set.sortedDescending()
    }

    /**
     * Menyusun seri data grafik batang pengeluaran harian atau mingguan
     * pada rentang tanggal opsional [startIso]..[endIso].
     */
    fun buildExpenseBarSeries(
        expenses: List<ExpenseEntry>,
        granularity: ExpenseChartGranularity,
        startIso: String? = null,
        endIso: String? = null
    ): List<ExpenseBarPoint> {
        val filtered = filterExpensesByRange(expenses, startIso, endIso)
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        return when (granularity) {
            ExpenseChartGranularity.DAILY -> {
                val grouped = filtered.groupBy { it.dateIso }
                val dateKeys: List<String> = if (startIso != null && endIso != null) {
                    val daysBetween = countDaysInclusive(startIso, endIso)
                    if (daysBetween in 1..7) {
                        enumerateDatesInclusive(startIso, endIso)
                    } else {
                        grouped.keys.sorted()
                    }
                } else {
                    grouped.keys.sorted()
                }

                dateKeys.map { dateIso ->
                    val items = grouped[dateIso].orEmpty()
                    val shortLabel = if (dateIso.length >= 10) {
                        "${dateIso.substring(8, 10)}/${dateIso.substring(5, 7)}"
                    } else {
                        dateIso
                    }
                    val topCat = items
                        .groupBy { it.posName }
                        .maxByOrNull { (_, list) -> list.sumOf { it.amount } }
                        ?.key
                    ExpenseBarPoint(
                        key = dateIso,
                        shortLabel = shortLabel,
                        fullLabel = formatFriendlyDate(dateIso),
                        totalAmount = items.sumOf { it.amount },
                        transactionCount = items.size,
                        topCategoryName = topCat
                    )
                }
            }

            ExpenseChartGranularity.WEEKLY -> {
                val grouped = filtered.groupBy { weekRangeForDate(it.dateIso).first }
                val weekStarts: List<String> = if (startIso != null && endIso != null) {
                    val startWeek = weekRangeForDate(startIso).first
                    val endWeek = weekRangeForDate(endIso).first
                    val weeks = mutableListOf<String>()
                    var cursor = startWeek
                    var guard = 0
                    while (cursor <= endWeek && guard < 12) {
                        weeks.add(cursor)
                        cursor = shiftWeekStartIso(cursor, 1)
                        guard++
                    }
                    if (weeks.isEmpty()) grouped.keys.sorted() else weeks
                } else {
                    grouped.keys.sorted()
                }

                weekStarts.map { weekStart ->
                    val (wStart, wEnd) = weekRangeForDate(weekStart)
                    val items = grouped[wStart].orEmpty()
                    val startShort = try {
                        val d = parser.parse(wStart)
                        if (d != null) {
                            SimpleDateFormat("d/M", Locale.US).format(d)
                        } else wStart
                    } catch (_: Exception) {
                        wStart
                    }
                    val topCat = items
                        .groupBy { it.posName }
                        .maxByOrNull { (_, list) -> list.sumOf { it.amount } }
                        ?.key
                    ExpenseBarPoint(
                        key = wStart,
                        shortLabel = startShort,
                        fullLabel = formatWeekRangeLabel(wStart, wEnd),
                        totalAmount = items.sumOf { it.amount },
                        transactionCount = items.size,
                        topCategoryName = topCat
                    )
                }
            }
        }
    }

    private fun countDaysInclusive(startIso: String, endIso: String): Int {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val s = parser.parse(startIso)?.time ?: return 0
            val e = parser.parse(endIso)?.time ?: return 0
            if (e < s) return 0
            (((e - s) / 86_400_000L) + 1L).toInt()
        } catch (_: Exception) {
            0
        }
    }

    private fun enumerateDatesInclusive(startIso: String, endIso: String): List<String> {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val s = parser.parse(startIso) ?: return emptyList()
            val cal = Calendar.getInstance(Locale.US).apply { time = s }
            val result = mutableListOf<String>()
            var guard = 0
            while (guard < 31) {
                val cur = parser.format(cal.time)
                if (cur > endIso) break
                result.add(cur)
                cal.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun allocationResultToJson(result: AllocationResult): String {
        val obj = JSONObject()
        obj.put("income", result.income)
        obj.put("totalTarget", result.totalTarget)
        obj.put("isEnough", result.isEnough)
        obj.put("bufferAdded", result.bufferAdded)
        obj.put("jajanAdded", result.jajanAdded)
        obj.put("jajanTargetFromPercent", result.jajanTargetFromPercent)

        val rowsArr = JSONArray()
        for (row in result.rows) {
            val rObj = JSONObject()
            rObj.put("id", row.posId)
            rObj.put("name", row.name)
            rObj.put("percent", row.percent)
            rObj.put("priority", row.priority)
            rObj.put("target", row.target)
            rObj.put("filled", row.filled)
            rObj.put("shortage", row.shortage)
            rowsArr.put(rObj)
        }
        obj.put("rows", rowsArr)

        val paidObj = JSONObject()
        for ((k, v) in result.paidShortfalls) {
            paidObj.put(k, v)
        }
        obj.put("paidShortfalls", paidObj)
        return obj.toString()
    }

    internal fun sanitizeIsoDateOrFallback(raw: String?, fallback: String = todayIso()): String {
        val candidate = raw?.trim().orEmpty()
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(candidate)) return fallback
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
            }
            if (parser.parse(candidate) != null) candidate else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    internal fun validateBackupPosition(
        id: String,
        name: String,
        percent: Double,
        priority: Int,
        balance: Long,
        shortfall: Long,
        goalBalance: Long?
    ): BudgetPosition {
        val cleanId = id.trim()
        val cleanName = name.trim()
        if (cleanId.isEmpty() || cleanName.isEmpty() || !percent.isFinite() || percent <= 0.0 || percent > 100.0) {
            throw IllegalArgumentException("Data pos pada cadangan tidak valid.")
        }
        return BudgetPosition(
            id = cleanId,
            name = cleanName,
            percent = percent,
            priority = priority.coerceAtLeast(1),
            balance = balance,
            shortfall = max(0L, shortfall),
            goalBalance = goalBalance?.takeIf { it > 0L }
        )
    }

    internal fun validateBackupPositionsTotalPercent(positions: List<BudgetPosition>) {
        if (positions.isEmpty()) throw IllegalArgumentException("Daftar pos kosong.")
        val totalPercent = positions.sumOf { it.percent }
        if (!totalPercent.isFinite() || totalPercent > 100.05) {
            throw IllegalArgumentException("Total persentase pos melebihi 100%.")
        }
    }

    fun allocationResultFromJson(jsonStr: String): AllocationResult {
        val obj = JSONObject(jsonStr)
        val rowsArr = obj.optJSONArray("rows") ?: JSONArray()
        val rows = mutableListOf<AllocationRow>()
        for (i in 0 until rowsArr.length()) {
            val rObj = rowsArr.optJSONObject(i) ?: continue
            val rawPercent = rObj.optDouble("percent", 0.0)
            val safePercent = if (rawPercent.isFinite() && rawPercent >= 0.0) rawPercent else 0.0
            rows.add(
                AllocationRow(
                    posId = rObj.optString("id", rObj.optString("posId")).ifBlank { "pos-${i + 1}" },
                    name = rObj.optString("name", "Pos"),
                    percent = safePercent,
                    priority = rObj.optInt("priority", i + 1).coerceAtLeast(1),
                    target = max(0L, rObj.optLong("target", 0L)),
                    filled = max(0L, rObj.optLong("filled", 0L)),
                    shortage = max(0L, rObj.optLong("shortage", 0L))
                )
            )
        }

        val paidObj = obj.optJSONObject("paidShortfalls")
        val paidMap = linkedMapOf<String, Long>()
        if (paidObj != null) {
            val keys = paidObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                paidMap[key] = max(0L, paidObj.optLong(key, 0L))
            }
        }

        return AllocationResult(
            income = max(0L, obj.optLong("income", 0L)),
            totalTarget = max(0L, obj.optLong("totalTarget", 0L)),
            isEnough = obj.optBoolean("isEnough", false),
            rows = rows,
            paidShortfalls = paidMap,
            bufferAdded = max(0L, obj.optLong("bufferAdded", 0L)),
            jajanAdded = max(0L, obj.optLong("jajanAdded", 0L)),
            jajanTargetFromPercent = max(0L, obj.optLong("jajanTargetFromPercent", 0L))
        )
    }

    /**
     * Produces JSON compatible with the web version's localStorage backup format
     * (`totalTarget`, `bufferRatio`, `positions`, `balances`, `shortfalls`, `bufferBalance`, `jajanBalance`, `history`).
     */
    fun snapshotToBackupJson(snapshot: AppDataSnapshot): String {
        val root = JSONObject()
        root.put("totalTarget", snapshot.totalTarget)
        root.put("bufferRatio", snapshot.bufferRatio)
        root.put("bufferBalance", snapshot.bufferBalance)
        root.put("jajanBalance", snapshot.jajanBalance)

        val posArr = JSONArray()
        val balancesObj = JSONObject()
        val shortfallsObj = JSONObject()

        for (pos in snapshot.positions.sortedBy { it.priority }) {
            val pObj = JSONObject()
            pObj.put("id", pos.id)
            pObj.put("name", pos.name)
            pObj.put("percent", pos.percent)
            pObj.put("priority", pos.priority)
            pos.goalBalance?.takeIf { it > 0L }?.let { pObj.put("goalBalance", it) }
            posArr.put(pObj)
            balancesObj.put(pos.id, pos.balance)
            shortfallsObj.put(pos.id, pos.shortfall)
        }
        root.put("positions", posArr)
        root.put("balances", balancesObj)
        root.put("shortfalls", shortfallsObj)

        val histArr = JSONArray()
        for (h in snapshot.history) {
            val hObj = JSONObject()
            hObj.put("id", h.id)
            hObj.put("date", h.dateIso)
            hObj.put("income", h.income)
            hObj.put("createdAtMillis", h.createdAtMillis)
            hObj.put("result", JSONObject(allocationResultToJson(h.result)))
            histArr.put(hObj)
        }
        root.put("history", histArr)

        val expArr = JSONArray()
        for (e in snapshot.expenses) {
            val eObj = JSONObject()
            eObj.put("id", e.id)
            eObj.put("posId", e.posId)
            eObj.put("posName", e.posName)
            eObj.put("priority", e.priority)
            eObj.put("date", e.dateIso)
            eObj.put("amount", e.amount)
            eObj.put("note", e.note)
            eObj.put("createdAtMillis", e.createdAtMillis)
            expArr.put(eObj)
        }
        root.put("expenses", expArr)
        return root.toString(2)
    }

    fun snapshotFromBackupJson(jsonStr: String): AppDataSnapshot {
        val root = JSONObject(jsonStr)
        if (!root.has("positions") || !root.has("totalTarget") || root.isNull("totalTarget")) {
            throw IllegalArgumentException("Format JSON tidak sesuai.")
        }
        val totalTarget = root.optLong("totalTarget", -1L)
        if (totalTarget < 1000L) throw IllegalArgumentException("Target harian tidak valid.")
        val bufferRatio = root.optInt("bufferRatio", 50).coerceIn(0, 100)
        val bufferBalance = root.optLong("bufferBalance", 0L)
        val jajanBalance = root.optLong("jajanBalance", 0L)

        val balancesObj = root.optJSONObject("balances") ?: JSONObject()
        val shortfallsObj = root.optJSONObject("shortfalls") ?: JSONObject()

        val posArr = root.optJSONArray("positions")
            ?: throw IllegalArgumentException("Daftar pos tidak valid.")
        val positions = mutableListOf<BudgetPosition>()
        for (i in 0 until posArr.length()) {
            val pObj = posArr.optJSONObject(i) ?: continue
            val id = pObj.optString("id", "").trim()
            val name = pObj.optString("name", "").trim()
            val percent = pObj.optDouble("percent", Double.NaN)
            val priority = pObj.optInt("priority", i + 1)
            val goalBalance = if (pObj.has("goalBalance") && !pObj.isNull("goalBalance")) {
                pObj.optLong("goalBalance", 0L).takeIf { it > 0L }
            } else {
                null
            }
            positions.add(
                validateBackupPosition(
                    id = id,
                    name = name,
                    percent = percent,
                    priority = priority,
                    balance = pObj.optLong("balance", balancesObj.optLong(id, 0L)),
                    shortfall = pObj.optLong("shortfall", shortfallsObj.optLong(id, 0L)),
                    goalBalance = goalBalance
                )
            )
        }
        validateBackupPositionsTotalPercent(positions)

        val histArr = root.optJSONArray("history") ?: JSONArray()
        val history = mutableListOf<DailyHistoryEntry>()
        val now = System.currentTimeMillis()
        for (i in 0 until histArr.length()) {
            val hObj = histArr.optJSONObject(i) ?: continue
            val resObj = hObj.optJSONObject("result")
            val parsedResult = if (resObj != null) {
                allocationResultFromJson(resObj.toString())
            } else {
                emptyAllocationResult(totalTarget)
            }
            history.add(
                DailyHistoryEntry(
                    id = hObj.optString("id", "").ifBlank { "tx-${now - i}" },
                    dateIso = sanitizeIsoDateOrFallback(hObj.optString("date", "")),
                    income = max(0L, hObj.optLong("income", 0L)),
                    result = parsedResult,
                    createdAtMillis = hObj.optLong("createdAtMillis", now - i).coerceAtLeast(0L)
                )
            )
        }

        val expArr = root.optJSONArray("expenses") ?: JSONArray()
        val expenses = mutableListOf<ExpenseEntry>()
        for (i in 0 until expArr.length()) {
            val eObj = expArr.optJSONObject(i) ?: continue
            val amount = eObj.optLong("amount", 0L)
            if (amount <= 0L) continue
            expenses.add(
                ExpenseEntry(
                    id = eObj.optString("id", "").ifBlank { "exp-${now - i}" },
                    posId = eObj.optString("posId", ""),
                    posName = eObj.optString("posName", "Pos").ifBlank { "Pos" },
                    priority = eObj.optInt("priority", 999),
                    dateIso = sanitizeIsoDateOrFallback(eObj.optString("date", "")),
                    amount = amount,
                    note = eObj.optString("note", ""),
                    createdAtMillis = eObj.optLong("createdAtMillis", now - i).coerceAtLeast(0L)
                )
            )
        }

        return AppDataSnapshot(
            totalTarget = totalTarget,
            bufferRatio = bufferRatio,
            bufferBalance = bufferBalance,
            jajanBalance = jajanBalance,
            positions = positions,
            history = history,
            expenses = expenses
        )
    }

    fun fullBackupToJson(
        snapshot: AppDataSnapshot,
        reminders: List<com.example.domain.model.ReminderItem>,
        lastReminderCheckMillis: Long,
        dailyExpenses: List<com.example.domain.model.DailyExpenseRecord> = emptyList(),
        expenseCategories: List<com.example.domain.model.ExpenseCategory> = emptyList(),
        dailyNotes: List<com.example.domain.model.DailyNote> = emptyList(),
        recurringTemplates: List<com.example.domain.model.RecurringTemplate> = emptyList(),
        dailyCashCloses: List<com.example.domain.model.DailyCashCloseRecord> = emptyList(),
        balanceTransfers: List<com.example.domain.model.BalanceTransferRecord> = emptyList(),
        expenseTypes: List<com.example.domain.model.ExpenseTypeOption> = emptyList()
    ): String {
        val root = JSONObject(snapshotToBackupJson(snapshot))
        val remArr = JSONArray()
        reminders.forEach { remArr.put(ReminderEngine.reminderToJsonObject(it)) }
        root.put("reminders", remArr)
        root.put("lastReminderCheckMillis", lastReminderCheckMillis)
        val categoriesToSave = if (expenseCategories.isEmpty()) {
            DailyExpenseEngine.defaultCategories()
        } else {
            DailyExpenseEngine.ensureRequiredCategories(expenseCategories)
        }
        val typesToSave = if (expenseTypes.isEmpty()) {
            DailyExpenseEngine.defaultExpenseTypes()
        } else {
            DailyExpenseEngine.ensureRequiredExpenseTypes(expenseTypes)
        }
        root.put("expenseTypes", DailyExpenseEngine.expenseTypesToJsonArray(typesToSave))
        root.put("expenseCategories", DailyExpenseEngine.categoriesToJsonArray(categoriesToSave))
        root.put("dailyExpenses", DailyExpenseEngine.dailyExpensesToJsonArray(dailyExpenses))

        val notesArr = JSONArray()
        dailyNotes.forEach { note ->
            val obj = JSONObject().apply {
                put("id", note.id)
                put("title", note.title)
                put("content", note.content)
                put("noteDateIso", note.noteDateIso)
                put("categoryKey", note.category.key)
                put("checklistJson", DailyNoteEngine.checklistToJson(note.checklistItems))
                put("isPinned", note.isPinned)
                put("createdAtMillis", note.createdAtMillis)
                put("updatedAtMillis", note.updatedAtMillis)
            }
            notesArr.put(obj)
        }
        root.put("dailyNotes", notesArr)

        val templatesArr = JSONArray()
        recurringTemplates.forEach { tpl ->
            val obj = JSONObject().apply {
                put("id", tpl.id)
                put("name", tpl.name)
                put("defaultAmount", tpl.defaultAmount)
                put("flowTypeKey", tpl.flowType.key)
                put("expenseTypeKey", tpl.effectiveExpenseTypeKey)
                put("kategoriId", tpl.kategoriId)
                put("frequencyKey", tpl.frequency.key)
                put("note", tpl.note)
                if (!tpl.lastUsedDateIso.isNullOrBlank()) {
                    put("lastUsedDateIso", tpl.lastUsedDateIso)
                }
                put("createdAtMillis", tpl.createdAtMillis)
                put("updatedAtMillis", tpl.updatedAtMillis)
            }
            templatesArr.put(obj)
        }
        root.put("recurringTemplates", templatesArr)

        val closesArr = JSONArray()
        dailyCashCloses.forEach { close ->
            val obj = JSONObject().apply {
                put("dateIso", close.dateIso)
                put("openingCash", close.openingCash)
                put("recordedIncome", close.recordedIncome)
                put("recordedExpense", close.recordedExpense)
                put("expectedCash", close.expectedCash)
                put("actualCash", close.actualCash)
                put("discrepancy", close.discrepancy)
                put("note", close.note)
                put("closedAtMillis", close.closedAtMillis)
            }
            closesArr.put(obj)
        }
        root.put("dailyCashCloses", closesArr)

        val transfersArr = JSONArray()
        balanceTransfers.forEach { tr ->
            val obj = JSONObject().apply {
                put("id", tr.id)
                put("dateIso", tr.dateIso)
                put("fromId", tr.fromId)
                put("fromName", tr.fromName)
                put("toId", tr.toId)
                put("toName", tr.toName)
                put("amount", tr.amount)
                put("shortfallCovered", tr.shortfallCovered)
                put("note", tr.note)
                put("createdAtMillis", tr.createdAtMillis)
            }
            transfersArr.put(obj)
        }
        root.put("balanceTransfers", transfersArr)

        return root.toString(2)
    }

    fun fullBackupFromJson(jsonStr: String): com.example.domain.model.FullBackupData {
        val snapshot = snapshotFromBackupJson(jsonStr)
        val root = JSONObject(jsonStr)
        val remArr = root.optJSONArray("reminders")
        val reminders = mutableListOf<com.example.domain.model.ReminderItem>()
        if (remArr != null) {
            for (i in 0 until remArr.length()) {
                val rObj = remArr.optJSONObject(i) ?: continue
                val parsed = ReminderEngine.reminderFromJsonObject(rObj)
                if (parsed.judul.isNotBlank()) {
                    reminders.add(parsed)
                }
            }
        }
        val lastCheck = root.optLong("lastReminderCheckMillis", 0L).coerceAtLeast(0L)
        val expenseTypes = DailyExpenseEngine.expenseTypesFromJsonArray(root.optJSONArray("expenseTypes"))
        val categories = DailyExpenseEngine.categoriesFromJsonArray(root.optJSONArray("expenseCategories"))
        val validCategoryIds = categories.map { it.id }.toSet()
        val dailyExpenses = DailyExpenseEngine.dailyExpensesFromJsonArray(
            arr = root.optJSONArray("dailyExpenses"),
            validCategoryIds = validCategoryIds,
            expenseTypes = expenseTypes
        )

        val notesArr = root.optJSONArray("dailyNotes")
        val dailyNotes = mutableListOf<com.example.domain.model.DailyNote>()
        if (notesArr != null) {
            val now = System.currentTimeMillis()
            for (i in 0 until notesArr.length()) {
                val nObj = notesArr.optJSONObject(i) ?: continue
                val checklist = DailyNoteEngine.checklistFromJson(nObj.optString("checklistJson", "[]"))
                val title = nObj.optString("title", "").trim()
                val content = nObj.optString("content", "").trim()
                if (title.isEmpty() && content.isEmpty() && checklist.isEmpty()) continue
                val noteDateIso = sanitizeIsoDateOrFallback(nObj.optString("noteDateIso", ""))
                val created = nObj.optLong("createdAtMillis", now - i).coerceAtLeast(0L)
                val updated = nObj.optLong("updatedAtMillis", created).coerceAtLeast(created)
                dailyNotes.add(
                    com.example.domain.model.DailyNote(
                        id = nObj.optString("id", "note-$i").ifBlank { "note-$i" },
                        title = title,
                        content = content,
                        noteDateIso = noteDateIso,
                        category = com.example.domain.model.NoteCategory.fromKey(nObj.optString("categoryKey", "umum")),
                        checklistItems = checklist,
                        isPinned = nObj.optBoolean("isPinned", false),
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        }

        val templatesArr = root.optJSONArray("recurringTemplates")
        val recurringTemplates = mutableListOf<com.example.domain.model.RecurringTemplate>()
        if (templatesArr != null) {
            val now = System.currentTimeMillis()
            for (i in 0 until templatesArr.length()) {
                val tObj = templatesArr.optJSONObject(i) ?: continue
                val name = tObj.optString("name", "").trim()
                val amount = tObj.optLong("defaultAmount", 0L)
                if (name.isEmpty() || amount <= 0L) continue
                val rawCat = tObj.optString("kategoriId", DailyExpenseEngine.CAT_LAINNYA_ID)
                val safeCat = if (rawCat in validCategoryIds) rawCat else DailyExpenseEngine.CAT_LAINNYA_ID
                val resolvedType = DailyExpenseEngine.resolveExpenseType(
                    typeKey = tObj.optString("expenseTypeKey", DailyExpenseEngine.TYPE_PRIBADI_KEY),
                    expenseTypes = expenseTypes
                )
                val safeOption = if (resolvedType.isSystemPos) {
                    DailyExpenseEngine.resolveExpenseType(DailyExpenseEngine.TYPE_PRIBADI_KEY, expenseTypes)
                } else {
                    resolvedType
                }
                val lastUsedRaw = tObj.optString("lastUsedDateIso", "").trim()
                val lastUsed = if (lastUsedRaw.isEmpty()) null else sanitizeIsoDateOrFallback(lastUsedRaw, "")
                    .ifEmpty { null }
                val created = tObj.optLong("createdAtMillis", now - i).coerceAtLeast(0L)
                val updated = tObj.optLong("updatedAtMillis", created).coerceAtLeast(created)
                recurringTemplates.add(
                    com.example.domain.model.RecurringTemplate(
                        id = tObj.optString("id", "tpl-$i").ifBlank { "tpl-$i" },
                        name = name,
                        defaultAmount = amount,
                        flowType = com.example.domain.model.RecurringFlowType.fromKey(tObj.optString("flowTypeKey", "expense")),
                        expenseType = safeOption.legacyType,
                        kategoriId = safeCat,
                        frequency = com.example.domain.model.RecurringFrequency.fromKey(tObj.optString("frequencyKey", "daily")),
                        note = tObj.optString("note", "").trim(),
                        lastUsedDateIso = lastUsed,
                        createdAtMillis = created,
                        updatedAtMillis = updated,
                        expenseTypeKey = safeOption.key
                    )
                )
            }
        }

        val closesArr = root.optJSONArray("dailyCashCloses")
        val dailyCashCloses = mutableListOf<com.example.domain.model.DailyCashCloseRecord>()
        if (closesArr != null) {
            val now = System.currentTimeMillis()
            for (i in 0 until closesArr.length()) {
                val cObj = closesArr.optJSONObject(i) ?: continue
                val rawDate = cObj.optString("dateIso", "").trim()
                if (rawDate.isEmpty()) continue
                val safeDate = sanitizeIsoDateOrFallback(rawDate, "")
                if (safeDate.isEmpty()) continue
                val opening = max(0L, cObj.optLong("openingCash", 0L))
                val income = max(0L, cObj.optLong("recordedIncome", 0L))
                val expense = max(0L, cObj.optLong("recordedExpense", 0L))
                val expected = cObj.optLong("expectedCash", opening + income - expense)
                val actual = max(0L, cObj.optLong("actualCash", 0L))
                val discrepancy = cObj.optLong("discrepancy", actual - expected)
                dailyCashCloses.add(
                    com.example.domain.model.DailyCashCloseRecord(
                        dateIso = safeDate,
                        openingCash = opening,
                        recordedIncome = income,
                        recordedExpense = expense,
                        expectedCash = expected,
                        actualCash = actual,
                        discrepancy = discrepancy,
                        note = cObj.optString("note", "").trim(),
                        closedAtMillis = cObj.optLong("closedAtMillis", now - i).coerceAtLeast(0L)
                    )
                )
            }
        }

        val transfersArr = root.optJSONArray("balanceTransfers")
        val balanceTransfers = mutableListOf<com.example.domain.model.BalanceTransferRecord>()
        if (transfersArr != null) {
            val now = System.currentTimeMillis()
            for (i in 0 until transfersArr.length()) {
                val trObj = transfersArr.optJSONObject(i) ?: continue
                val amount = trObj.optLong("amount", 0L)
                val fromId = trObj.optString("fromId", "").trim()
                val toId = trObj.optString("toId", "").trim()
                if (amount <= 0L || fromId.isEmpty() || toId.isEmpty() || fromId == toId) continue
                balanceTransfers.add(
                    com.example.domain.model.BalanceTransferRecord(
                        id = trObj.optString("id", "trf-$i").ifBlank { "trf-$i" },
                        dateIso = sanitizeIsoDateOrFallback(trObj.optString("dateIso", "")),
                        fromId = fromId,
                        fromName = trObj.optString("fromName", "Pos Asal").ifBlank { "Pos Asal" },
                        toId = toId,
                        toName = trObj.optString("toName", "Pos Tujuan").ifBlank { "Pos Tujuan" },
                        amount = amount,
                        shortfallCovered = max(0L, trObj.optLong("shortfallCovered", 0L)),
                        note = trObj.optString("note", "").trim(),
                        createdAtMillis = trObj.optLong("createdAtMillis", now - i).coerceAtLeast(0L)
                    )
                )
            }
        }

        return com.example.domain.model.FullBackupData(
            snapshot = snapshot,
            reminders = reminders,
            lastReminderCheckMillis = lastCheck,
            dailyExpenses = dailyExpenses,
            expenseCategories = categories,
            dailyNotes = dailyNotes,
            recurringTemplates = recurringTemplates,
            dailyCashCloses = dailyCashCloses,
            balanceTransfers = balanceTransfers,
            expenseTypes = expenseTypes
        )
    }

    fun historyToCsv(history: List<DailyHistoryEntry>): String {
        val header = "Tanggal,Jam,Pendapatan,Total Harian,Status Harian,Masuk Penyangga,Masuk Jajan,Rincian Pos"
        val groupsByDate = groupHistoryByDate(history).associateBy { it.dateIso }
        val rows = history
            .sortedWith(compareByDescending<DailyHistoryEntry> { it.dateIso }.thenByDescending { it.createdAtMillis })
            .map { h ->
                val group = groupsByDate[h.dateIso]
                val status = if (group?.isEnough ?: h.result.isEnough) "Cukup" else "Kurang"
                val totalDay = group?.totalIncome ?: h.income
                val isPrimary = h.result.rows.isNotEmpty() || group?.entries?.firstOrNull()?.id == h.id
                val detail = if (isPrimary) {
                    h.result.rows.joinToString(" | ") { r ->
                        val shortSuffix = if (r.shortage > 0L) " (kurang ${r.shortage})" else ""
                        "${r.name}: terisi ${r.filled}$shortSuffix"
                    }
                } else {
                    "Tergabung dalam total harian ${h.dateIso}"
                }
                val escapedDetail = detail.replace("\"", "\"\"")
                val timeStr = formatTimeHm(h.createdAtMillis)
                "${h.dateIso},$timeStr,${h.income},$totalDay,$status,${h.result.bufferAdded},${h.result.jajanAdded},\"$escapedDetail\""
            }
        return (listOf(header) + rows).joinToString("\n")
    }
}
