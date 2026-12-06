package com.example.domain

import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyCashCloseSummary
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.RecurringTemplate

object RecurringAndCashCloseEngine {

    val quickPresetSuggestions: List<Triple<String, Long, DailyExpenseType>> = listOf(
        Triple("Token Listrik", 50_000L, DailyExpenseType.JUALAN),
        Triple("Kuota Internet", 30_000L, DailyExpenseType.PRIBADI),
        Triple("Stok Harian", 100_000L, DailyExpenseType.JUALAN),
        Triple("Sewa Kios", 50_000L, DailyExpenseType.JUALAN),
        Triple("Transport / Bensin", 25_000L, DailyExpenseType.PRIBADI)
    )

    fun sortTemplates(
        templates: List<RecurringTemplate>,
        todayIso: String
    ): List<RecurringTemplate> {
        return templates.sortedWith(
            compareBy<RecurringTemplate> { it.isUsedOn(todayIso) }
                .thenByDescending { it.updatedAtMillis }
                .thenBy { it.name.lowercase() }
        )
    }

    fun calculateCashCloseSummary(
        dateIso: String,
        history: List<DailyHistoryEntry>,
        dailyExpenses: List<DailyExpenseRecord>,
        openingCash: Long = 0L,
        savedClose: DailyCashCloseRecord? = null
    ): DailyCashCloseSummary {
        val safeOpening = openingCash.coerceAtLeast(0L)
        val recordedIncome = history
            .filter { it.dateIso == dateIso }
            .sumOf { it.income.coerceAtLeast(0L) }

        val dateExpenses = dailyExpenses.filter { it.tanggal == dateIso }
        val personalExpense = dateExpenses
            .filter { it.jenis == DailyExpenseType.PRIBADI }
            .sumOf { it.nominal.coerceAtLeast(0L) }
        val jualanExpense = dateExpenses
            .filter { it.jenis == DailyExpenseType.JUALAN }
            .sumOf { it.nominal.coerceAtLeast(0L) }
        val posExpense = dateExpenses
            .filter { it.jenis == DailyExpenseType.POS }
            .sumOf { it.nominal.coerceAtLeast(0L) }

        val totalManualExpense = personalExpense + jualanExpense
        val expectedCash = safeOpening + recordedIncome - totalManualExpense

        return DailyCashCloseSummary(
            dateIso = dateIso,
            openingCash = safeOpening,
            recordedIncome = recordedIncome,
            personalExpense = personalExpense,
            jualanExpense = jualanExpense,
            posExpense = posExpense,
            totalManualExpense = totalManualExpense,
            expectedCash = expectedCash,
            savedClose = savedClose
        )
    }

    fun buildCashCloseRecord(
        summary: DailyCashCloseSummary,
        actualCash: Long,
        note: String,
        closedAtMillis: Long = System.currentTimeMillis()
    ): DailyCashCloseRecord {
        val safeActual = actualCash.coerceAtLeast(0L)
        val discrepancy = safeActual - summary.expectedCash
        return DailyCashCloseRecord(
            dateIso = summary.dateIso,
            openingCash = summary.openingCash,
            recordedIncome = summary.recordedIncome,
            recordedExpense = summary.totalManualExpense,
            expectedCash = summary.expectedCash,
            actualCash = safeActual,
            discrepancy = discrepancy,
            note = note.trim().take(300),
            closedAtMillis = closedAtMillis
        )
    }
}
