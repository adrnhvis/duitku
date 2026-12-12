package com.example.domain

import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyNote
import com.example.domain.model.DailySalesProfitRow
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.GlobalSearchKind
import com.example.domain.model.GlobalSearchResult
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReportDateRange
import com.example.domain.model.SalesProfitAnalytics
import com.example.domain.model.TopExpenseItemRow

object ReportAnalyticsAndSearchEngine {

    fun buildSalesProfitAnalytics(
        snapshot: AppDataSnapshot,
        dailyExpenses: List<DailyExpenseRecord>,
        categories: List<ExpenseCategory>,
        cashCloses: List<DailyCashCloseRecord>,
        startIso: String?,
        endIso: String?,
        periodLabel: String
    ): SalesProfitAnalytics {
        val inRange: (String) -> Boolean = { dateIso ->
            startIso == null || endIso == null || (dateIso >= startIso && dateIso <= endIso)
        }

        val periodHistory = snapshot.history.filter { inRange(it.dateIso) }
        val periodDailyExpenses = dailyExpenses.filter { inRange(it.tanggal) }
        val periodPosExpenses = snapshot.expenses.filter { inRange(it.dateIso) }
        val periodCloses = cashCloses.filter { inRange(it.dateIso) }

        val totalOmzet = periodHistory.sumOf { it.income.coerceAtLeast(0L) }
        val jualanRecords = periodDailyExpenses.filter { it.jenis == DailyExpenseType.JUALAN }
        val pribadiRecords = periodDailyExpenses.filter { it.jenis == DailyExpenseType.PRIBADI }

        val totalModalJualan = jualanRecords.sumOf { it.nominal.coerceAtLeast(0L) }
        val totalPribadiExpense = pribadiRecords.sumOf { it.nominal.coerceAtLeast(0L) }
        val totalPosExpense = periodPosExpenses.sumOf { it.amount.coerceAtLeast(0L) }

        val netBusinessProfit = totalOmzet - totalModalJualan
        val businessMarginPercent = if (totalOmzet > 0L) {
            (netBusinessProfit.toDouble() / totalOmzet.toDouble()) * 100.0
        } else {
            null
        }
        val netAfterPersonal = netBusinessProfit - totalPribadiExpense
        val personalVsProfitRatioPercent = if (netBusinessProfit > 0L) {
            (totalPribadiExpense.toDouble() / netBusinessProfit.toDouble()) * 100.0
        } else {
            null
        }

        val incomeByDate = periodHistory.groupBy { it.dateIso }.mapValues { (_, list) ->
            list.sumOf { it.income.coerceAtLeast(0L) }
        }
        val jualanByDate = jualanRecords.groupBy { it.tanggal }.mapValues { (_, list) ->
            list.sumOf { it.nominal.coerceAtLeast(0L) }
        }
        val pribadiByDate = pribadiRecords.groupBy { it.tanggal }.mapValues { (_, list) ->
            list.sumOf { it.nominal.coerceAtLeast(0L) }
        }
        val posByDate = periodPosExpenses.groupBy { it.dateIso }.mapValues { (_, list) ->
            list.sumOf { it.amount.coerceAtLeast(0L) }
        }
        val closeByDate = periodCloses.associateBy { it.dateIso }

        val allDates = (incomeByDate.keys + jualanByDate.keys + pribadiByDate.keys + posByDate.keys + closeByDate.keys)
            .distinct()
            .sortedDescending()

        val dailyBreakdown = allDates.map { dateIso ->
            val omzet = incomeByDate[dateIso] ?: 0L
            val modal = jualanByDate[dateIso] ?: 0L
            val pribadi = pribadiByDate[dateIso] ?: 0L
            val pos = posByDate[dateIso] ?: 0L
            DailySalesProfitRow(
                dateIso = dateIso,
                omzet = omzet,
                modalJualan = modal,
                pribadiExpense = pribadi,
                posExpense = pos,
                labaUsaha = omzet - modal,
                cashCloseDiscrepancy = closeByDate[dateIso]?.discrepancy
            )
        }

        val catNameMap = categories.associate { it.id to it.nama }
        val topJualanItems = buildTopItems(jualanRecords, catNameMap)
        val topPribadiItems = buildTopItems(pribadiRecords, catNameMap)

        return SalesProfitAnalytics(
            periodLabel = periodLabel,
            totalOmzet = totalOmzet,
            totalModalJualan = totalModalJualan,
            totalPribadiExpense = totalPribadiExpense,
            totalPosExpense = totalPosExpense,
            netBusinessProfit = netBusinessProfit,
            businessMarginPercent = businessMarginPercent,
            netAfterPersonal = netAfterPersonal,
            personalVsProfitRatioPercent = personalVsProfitRatioPercent,
            dailyBreakdown = dailyBreakdown,
            topJualanItems = topJualanItems,
            topPribadiItems = topPribadiItems,
            cashCloseCount = periodCloses.size,
            cashCloseBalancedCount = periodCloses.count { it.discrepancy == 0L }
        )
    }

    private fun buildTopItems(
        records: List<DailyExpenseRecord>,
        catNameMap: Map<String, String>
    ): List<TopExpenseItemRow> {
        if (records.isEmpty()) return emptyList()
        return records
            .groupBy { it.nama.trim().lowercase() }
            .map { (_, items) ->
                val sample = items.maxByOrNull { it.waktuDicatat } ?: items.first()
                TopExpenseItemRow(
                    name = sample.nama.trim(),
                    totalAmount = items.sumOf { it.nominal.coerceAtLeast(0L) },
                    count = items.size,
                    categoryName = catNameMap[sample.kategoriId] ?: "Lainnya"
                )
            }
            .sortedByDescending { it.totalAmount }
            .take(5)
    }

    fun searchAll(
        query: String,
        kindFilter: GlobalSearchKind?,
        snapshot: AppDataSnapshot,
        dailyExpenses: List<DailyExpenseRecord>,
        categories: List<ExpenseCategory>,
        dailyNotes: List<DailyNote>,
        reminders: List<ReminderItem>,
        cashCloses: List<DailyCashCloseRecord>,
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): List<GlobalSearchResult> {
        val q = query.trim().lowercase()
        if (q.isEmpty() && kindFilter == null) {
            return emptyList()
        }

        val catNameMap = categories.associate { it.id to it.nama }
        val results = mutableListOf<GlobalSearchResult>()

        if (kindFilter == null || kindFilter == GlobalSearchKind.INCOME) {
            snapshot.history.forEach { entry ->
                val formattedAmount = AllocationEngine.formatRupiah(entry.income)
                val statusLabel = if (entry.result.isEnough) "Target terpenuhi" else "Ada kekurangan pos"
                val searchable = "${entry.dateIso} ${AllocationEngine.formatFriendlyDate(entry.dateIso)} $formattedAmount ${entry.income} $statusLabel".lowercase()
                if (q.isEmpty() || searchable.contains(q)) {
                    results.add(
                        GlobalSearchResult(
                            id = "inc_${entry.id}",
                            kind = GlobalSearchKind.INCOME,
                            title = "Pemasukan ${AllocationEngine.formatFriendlyDate(entry.dateIso)}",
                            subtitle = "$statusLabel • Penyangga +${AllocationEngine.formatRupiah(entry.result.bufferAdded)}",
                            dateIso = entry.dateIso,
                            amount = entry.income,
                            isPositiveAmount = true,
                            secondaryId = entry.id
                        )
                    )
                }
            }
        }

        if (kindFilter == null || kindFilter == GlobalSearchKind.EXPENSE) {
            dailyExpenses.forEach { exp ->
                val catName = catNameMap[exp.kategoriId] ?: "Lainnya"
                val typeLabel = DailyExpenseEngine.resolveTypeLabel(exp.effectiveTypeKey, expenseTypes)
                val formattedAmount = AllocationEngine.formatRupiah(exp.nominal)
                val searchable = "${exp.nama} ${exp.catatan} $catName $typeLabel ${exp.tanggal} $formattedAmount ${exp.nominal}".lowercase()
                if (q.isEmpty() || searchable.contains(q)) {
                    val noteSuffix = if (exp.catatan.isNotBlank()) " • ${exp.catatan}" else ""
                    results.add(
                        GlobalSearchResult(
                            id = "exp_${exp.id}",
                            kind = GlobalSearchKind.EXPENSE,
                            title = exp.nama,
                            subtitle = "$typeLabel • $catName$noteSuffix",
                            dateIso = exp.tanggal,
                            amount = exp.nominal,
                            isPositiveAmount = false,
                            secondaryId = exp.id
                        )
                    )
                }
            }
        }

        if (kindFilter == null || kindFilter == GlobalSearchKind.NOTE) {
            dailyNotes.forEach { note ->
                val checklistText = note.checklistItems.joinToString(" ") { it.text }
                val searchable = "${note.title} ${note.content} $checklistText ${note.category.label} ${note.noteDateIso}".lowercase()
                if (q.isEmpty() || searchable.contains(q)) {
                    val snippet = when {
                        note.content.isNotBlank() -> note.content.lineSequence().firstOrNull().orEmpty().take(70)
                        note.checklistItems.isNotEmpty() -> "${note.checkedCount}/${note.checklistItems.size} ceklis selesai"
                        else -> note.category.label
                    }
                    results.add(
                        GlobalSearchResult(
                            id = "note_${note.id}",
                            kind = GlobalSearchKind.NOTE,
                            title = note.title,
                            subtitle = "${note.category.label} • $snippet",
                            dateIso = note.noteDateIso,
                            amount = null,
                            secondaryId = note.id
                        )
                    )
                }
            }
        }

        if (kindFilter == null || kindFilter == GlobalSearchKind.REMINDER) {
            reminders.forEach { rem ->
                val amtStr = if (rem.nominalTotal > 0L) AllocationEngine.formatRupiah(rem.nominalTotal) else ""
                val searchable = "${rem.judul} ${rem.namaOrang} ${rem.catatan} ${rem.jenis.label} ${rem.tanggalJatuhTempo} $amtStr".lowercase()
                if (q.isEmpty() || searchable.contains(q)) {
                    val personPrefix = if (rem.namaOrang.isNotBlank()) "${rem.namaOrang} • " else ""
                    results.add(
                        GlobalSearchResult(
                            id = "rem_${rem.id}",
                            kind = GlobalSearchKind.REMINDER,
                            title = rem.judul,
                            subtitle = "$personPrefix${rem.jenis.label} • ${rem.status.label}",
                            dateIso = rem.tanggalJatuhTempo,
                            amount = rem.nominalTotal.takeIf { it > 0L },
                            isPositiveAmount = rem.jenis == com.example.domain.model.ReminderType.PIUTANG,
                            secondaryId = rem.jenis.key
                        )
                    )
                }
            }
        }

        if (kindFilter == null || kindFilter == GlobalSearchKind.CASH_CLOSE) {
            cashCloses.forEach { close ->
                val statusLabel = close.status.label
                val searchable = "${close.dateIso} $statusLabel ${close.note} ${close.actualCash} ${close.expectedCash}".lowercase()
                if (q.isEmpty() || searchable.contains(q)) {
                    val diffText = when {
                        close.discrepancy == 0L -> "Cocok pas"
                        close.discrepancy > 0L -> "Lebih ${AllocationEngine.formatRupiah(close.discrepancy)}"
                        else -> "Kurang ${AllocationEngine.formatRupiah(-close.discrepancy)}"
                    }
                    results.add(
                        GlobalSearchResult(
                            id = "close_${close.dateIso}",
                            kind = GlobalSearchKind.CASH_CLOSE,
                            title = "Tutup Kas ${AllocationEngine.formatFriendlyDate(close.dateIso)}",
                            subtitle = "$diffText • Fisik ${AllocationEngine.formatRupiah(close.actualCash)}",
                            dateIso = close.dateIso,
                            amount = close.actualCash,
                            isPositiveAmount = close.discrepancy >= 0L,
                            secondaryId = close.dateIso
                        )
                    )
                }
            }
        }

        return results.sortedByDescending { it.dateIso }.take(60)
    }

    fun buildPeriodReportText(
        snapshot: AppDataSnapshot,
        dailyExpenses: List<DailyExpenseRecord>,
        categories: List<ExpenseCategory>,
        cashCloses: List<DailyCashCloseRecord>,
        reportRange: ReportDateRange
    ): String {
        val analytics = buildSalesProfitAnalytics(
            snapshot = snapshot,
            dailyExpenses = dailyExpenses,
            categories = categories,
            cashCloses = cashCloses,
            startIso = reportRange.startIso,
            endIso = reportRange.endIso,
            periodLabel = reportRange.displayLabel
        )
        val sb = StringBuilder()
        sb.appendLine("LAPORAN KEUANGAN ATUR DUIT HARIAN")
        sb.appendLine("Periode: ${reportRange.displayLabel} (${reportRange.mode.label})")
        if (!reportRange.subtitleLabel.isNullOrBlank()) {
            sb.appendLine("Rentang: ${reportRange.subtitleLabel}")
        }
        sb.appendLine("----------------------------------------")
        sb.appendLine("RINGKASAN LABA & ARUS KAS")
        sb.appendLine("• Total Omzet / Masuk   : ${AllocationEngine.formatRupiah(analytics.totalOmzet)}")
        sb.appendLine("• Modal / Belanja Jualan: ${AllocationEngine.formatRupiah(analytics.totalModalJualan)}")
        val marginSuffix = analytics.businessMarginPercent?.let {
            " (Margin ${AllocationEngine.formatPercent(it)})"
        } ?: ""
        sb.appendLine("• Laba Usaha Bersih     : ${AllocationEngine.formatRupiah(analytics.netBusinessProfit)}$marginSuffix")
        sb.appendLine("• Pengeluaran Pribadi   : ${AllocationEngine.formatRupiah(analytics.totalPribadiExpense)}")
        sb.appendLine("• Pemakaian Saldo Pos   : ${AllocationEngine.formatRupiah(analytics.totalPosExpense)}")
        sb.appendLine("• Sisa Setelah Pribadi  : ${AllocationEngine.formatRupiah(analytics.netAfterPersonal)}")
        sb.appendLine()
        sb.appendLine("SALDO POS & CADANGAN SAAT INI")
        snapshot.positions.sortedBy { it.priority }.forEach { pos ->
            val shortText = if (pos.shortfall > 0L) " (Kurang ${AllocationEngine.formatRupiah(pos.shortfall)})" else ""
            sb.appendLine("• ${pos.name}: ${AllocationEngine.formatRupiah(pos.balance)}$shortText")
        }
        sb.appendLine("• Dana Penyangga: ${AllocationEngine.formatRupiah(snapshot.bufferBalance)}")
        sb.appendLine("• Saldo Jajan   : ${AllocationEngine.formatRupiah(snapshot.jajanBalance)}")

        if (analytics.topJualanItems.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("POS BELANJA JUALAN TERBESAR")
            analytics.topJualanItems.forEach { item ->
                sb.appendLine("• ${item.name} (${item.count}x): ${AllocationEngine.formatRupiah(item.totalAmount)}")
            }
        }

        if (analytics.topPribadiItems.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("PENGELUARAN PRIBADI TERBESAR")
            analytics.topPribadiItems.forEach { item ->
                sb.appendLine("• ${item.name} (${item.count}x): ${AllocationEngine.formatRupiah(item.totalAmount)}")
            }
        }

        if (analytics.dailyBreakdown.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("REKAP HARIAN (${analytics.dailyBreakdown.size} HARI AKTIF)")
            analytics.dailyBreakdown.take(15).forEach { row ->
                val closeSuffix = row.cashCloseDiscrepancy?.let { diff ->
                    when {
                        diff == 0L -> " | Tutup Kas: Pas"
                        diff > 0L -> " | Tutup Kas: +${AllocationEngine.formatRupiah(diff)}"
                        else -> " | Tutup Kas: -${AllocationEngine.formatRupiah(-diff)}"
                    }
                } ?: ""
                sb.appendLine(
                    "• ${row.dateIso}: Omzet ${AllocationEngine.formatRupiah(row.omzet)}, " +
                        "Modal ${AllocationEngine.formatRupiah(row.modalJualan)}, " +
                        "Laba ${AllocationEngine.formatRupiah(row.labaUsaha)}$closeSuffix"
                )
            }
        }

        return sb.toString().trim()
    }
}
