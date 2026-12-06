package com.example

import com.example.ai.FinancialAdvicePromptBuilder
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialAdvicePromptBuilderTest {

    @Test
    fun `buildContextFromRoomSnapshot aggregates 7d and 30d expenses and top categories`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val updatedPositions = base.positions.mapIndexed { idx, pos ->
            when (idx) {
                0 -> pos.copy(balance = 20_000L, shortfall = 5_000L)
                1 -> pos.copy(balance = 10_000L, shortfall = 2_000L)
                else -> pos
            }
        }
        val allocationOk = AllocationEngine.allocateIncome(
            income = 40_000L,
            totalTarget = base.totalTarget,
            bufferRatio = base.bufferRatio,
            positions = updatedPositions
        )
        val allocationShort = AllocationEngine.allocateIncome(
            income = 20_000L,
            totalTarget = base.totalTarget,
            bufferRatio = base.bufferRatio,
            positions = updatedPositions
        )

        val snapshot = base.copy(
            bufferBalance = 35_000L,
            jajanBalance = 12_000L,
            positions = updatedPositions,
            history = listOf(
                DailyHistoryEntry("h1", "2026-11-29", 40_000L, allocationOk, 1000L),
                DailyHistoryEntry("h2", "2026-11-24", 20_000L, allocationShort, 900L),
                DailyHistoryEntry("h3", "2026-10-15", 50_000L, allocationOk, 800L)
            ),
            expenses = listOf(
                ExpenseEntry("e1", "pos1", "Makan & Dapur", 1, "2026-11-29", 15_000L, "Beras", 3000L),
                ExpenseEntry("e2", "pos1", "Makan & Dapur", 1, "2026-11-26", 10_000L, "Sayur", 2500L),
                ExpenseEntry("e3", "pos2", "Bensin", 2, "2026-11-10", 25_000L, "Pertalite", 2000L),
                ExpenseEntry("e4", "pos3", "Lama", 3, "2026-10-01", 99_000L, "Di luar 30 hari", 1000L)
            )
        )

        val ctx = FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(
            snapshot = snapshot,
            todayIso = "2026-11-29"
        )

        assertEquals(3, ctx.expenseCount30Days)
        assertEquals(25_000L, ctx.totalExpense7Days)
        assertEquals(50_000L, ctx.totalExpense30Days)
        assertEquals(60_000L, ctx.totalIncome7Days)
        assertEquals(1, ctx.enoughDays7Days)
        assertEquals(2, ctx.recordedDays7Days)
        assertEquals(7_000L, ctx.totalShortfall)
        assertEquals(2, ctx.shortfallPositionNames.size)

        assertEquals(2, ctx.topCategories30Days.size)
        assertEquals("Makan & Dapur", ctx.topCategories30Days[0].posName)
        assertEquals(25_000L, ctx.topCategories30Days[0].totalAmount)
        assertEquals(50.0, ctx.topCategories30Days[0].sharePercent, 0.01)
    }

    @Test
    fun `buildPrompt includes room expense summary and fallback when empty`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val emptyCtx = FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(
            snapshot = base,
            todayIso = "2026-11-29"
        )
        val emptyPrompt = FinancialAdvicePromptBuilder.buildPrompt(emptyCtx)
        assertTrue(emptyPrompt.contains("Belum ada catatan pengeluaran di database Room"))

        val withExpenseCtx = FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(
            snapshot = base.copy(
                expenses = listOf(
                    ExpenseEntry("e1", "pos1", "Belanja Bahan", 1, "2026-11-29", 18_000L, "Gula & kopi", 5000L)
                )
            ),
            todayIso = "2026-11-29"
        )
        val populatedPrompt = FinancialAdvicePromptBuilder.buildPrompt(withExpenseCtx)
        assertTrue(populatedPrompt.contains("Belanja Bahan"))
        assertTrue(populatedPrompt.contains("Gula & kopi"))
        assertTrue(populatedPrompt.contains("Rp 18.000"))
    }

    @Test
    fun `parseStructuredAdviceJson parses valid response and rejects invalid payload`() {
        val validJson = """
            {
              "headline": "Pengeluaran makan minggu ini masih terjaga dengan baik.",
              "focusTag": "Jaga Penyangga",
              "tips": [
                {"title": "Tutup pos yang kurang", "detail": "Sisihkan Rp 5.000 lebih dulu."},
                {"title": "Catat belanja kecil", "detail": "Biasakan input setelah tutup lapak."},
                {"title": "Tahan jajan sore", "detail": "Gunakan sisa jajan secukupnya."}
              ],
              "nextAction": "Sisihkan Rp 10.000 ke Dana Penyangga hari ini."
            }
        """.trimIndent()

        val advice = FinancialAdvicePromptBuilder.parseStructuredAdviceJson(
            jsonString = validJson,
            analyzedExpenseCount = 4
        )
        assertEquals("Jaga Penyangga", advice.focusTag)
        assertEquals(3, advice.tips.size)
        assertEquals(4, advice.analyzedExpenseCount)
        assertEquals("Tutup pos yang kurang", advice.tips[0].title)

        var threw = false
        try {
            FinancialAdvicePromptBuilder.parseStructuredAdviceJson(
                jsonString = """{"headline": "", "focusTag": "A", "tips": [], "nextAction": ""}""",
                analyzedExpenseCount = 0
            )
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `buildContextFromRoomSnapshot merges manual daily expenses and deduplicates linked Pos records`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val snapshot = base.copy(
            expenses = listOf(
                ExpenseEntry("pos-exp-1", "pos-1", "Angsuran rumah", 1, "2026-11-29", 10_000L, "Cicilan", 3000L)
            )
        )
        val dailyExpenses = listOf(
            // Linked to pos-exp-1: must NOT be double counted
            DailyExpenseRecord(
                id = "d-linked",
                tanggal = "2026-11-29",
                waktuDicatat = 3000L,
                nama = "Bayar: Angsuran rumah",
                nominal = 10_000L,
                kategoriId = DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID,
                jenis = DailyExpenseType.POS,
                sumberPosId = "pos-1",
                linkedPosExpenseId = "pos-exp-1"
            ),
            // Manual expenses: must be included
            DailyExpenseRecord(
                id = "d-1",
                tanggal = "2026-11-29",
                waktuDicatat = 4000L,
                nama = "Nasi",
                nominal = 12_000L,
                kategoriId = DailyExpenseEngine.CAT_MAKAN_ID,
                jenis = DailyExpenseType.PRIBADI
            ),
            DailyExpenseRecord(
                id = "d-2",
                tanggal = "2026-11-28",
                waktuDicatat = 2000L,
                nama = "Plastik",
                nominal = 8_000L,
                kategoriId = DailyExpenseEngine.CAT_LAINNYA_ID,
                jenis = DailyExpenseType.JUALAN
            )
        )

        val ctx = FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(
            snapshot = snapshot,
            todayIso = "2026-11-29",
            dailyExpenses = dailyExpenses,
            expenseCategories = DailyExpenseEngine.defaultCategories()
        )

        assertEquals(3, ctx.expenseCount30Days)
        assertEquals(30_000L, ctx.totalExpense7Days)
        assertEquals(30_000L, ctx.totalExpense30Days)
        assertEquals("Makan", ctx.topCategories30Days[0].posName)
        assertEquals(12_000L, ctx.topCategories30Days[0].totalAmount)
        val prompt = FinancialAdvicePromptBuilder.buildPrompt(ctx)
        assertTrue(prompt.contains("Nasi [Pribadi]"))
        assertTrue(prompt.contains("Plastik [Jualan]"))
    }
}
