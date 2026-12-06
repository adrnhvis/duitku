package com.example

import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyExpenseFundingTest {

    @Test
    fun `isBalanceSource identifies Penyangga and Jajan only`() {
        assertTrue(DailyExpenseEngine.isBalanceSource(AllocationEngine.BUFFER_POS_ID))
        assertTrue(DailyExpenseEngine.isBalanceSource(AllocationEngine.JAJAN_POS_ID))
        assertFalse(DailyExpenseEngine.isBalanceSource(null))
        assertFalse(DailyExpenseEngine.isBalanceSource(""))
        assertFalse(DailyExpenseEngine.isBalanceSource("pos_listrik"))
    }

    @Test
    fun `validateFundingBalance blocks insufficient Penyangga or Jajan and allows sufficient amount`() {
        assertNull(
            DailyExpenseEngine.validateFundingBalance(
                sourceId = AllocationEngine.BUFFER_POS_ID,
                nominal = 25_000L,
                bufferBalance = 40_000L,
                jajanBalance = 10_000L
            )
        )

        val err = DailyExpenseEngine.validateFundingBalance(
            sourceId = AllocationEngine.JAJAN_POS_ID,
            nominal = 30_000L,
            bufferBalance = 100_000L,
            jajanBalance = 15_000L
        )
        assertNotNull(err)
        assertTrue(err!!.contains("Jajan"))
        assertTrue(err.contains("kurang"))
    }

    @Test
    fun `validateFundingBalance refunds previous record amount when editing same funding source`() {
        val prev = DailyExpenseRecord(
            id = "exp-1",
            tanggal = "2026-12-06",
            waktuDicatat = 100L,
            nama = "Beli kopi",
            nominal = 20_000L,
            kategoriId = DailyExpenseEngine.CAT_MINUM_ID,
            jenis = DailyExpenseType.PRIBADI,
            sumberPosId = AllocationEngine.JAJAN_POS_ID
        )

        // Saldo Jajan tersisa 10rb + refund 20rb dari entri sebelumnya = 30rb efektif
        assertNull(
            DailyExpenseEngine.validateFundingBalance(
                sourceId = AllocationEngine.JAJAN_POS_ID,
                nominal = 30_000L,
                bufferBalance = 0L,
                jajanBalance = 10_000L,
                previousRecord = prev
            )
        )

        // Jika ganti sumber ke Penyangga (saldo 15rb), tidak ada refund dari Jajan untuk Penyangga -> ditolak
        val swapErr = DailyExpenseEngine.validateFundingBalance(
            sourceId = AllocationEngine.BUFFER_POS_ID,
            nominal = 20_000L,
            bufferBalance = 15_000L,
            jajanBalance = 10_000L,
            previousRecord = prev
        )
        assertNotNull(swapErr)
        assertTrue(swapErr!!.contains("Dana Penyangga"))
    }

    @Test
    fun `manual expenses funded by Penyangga or Jajan keep Pribadi or Jualan type without double counting cashflow`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val alloc = AllocationEngine.allocateIncome(
            100_000L,
            snapshot.totalTarget,
            snapshot.bufferRatio,
            snapshot.positions
        )
        val records = listOf(
            DailyExpenseRecord(
                id = "e1",
                tanggal = "2026-12-06",
                waktuDicatat = 100L,
                nama = "Darurat servis motor",
                nominal = 50_000L,
                kategoriId = DailyExpenseEngine.CAT_TRANSPORT_ID,
                jenis = DailyExpenseType.PRIBADI,
                sumberPosId = AllocationEngine.BUFFER_POS_ID
            ),
            DailyExpenseRecord(
                id = "e2",
                tanggal = "2026-12-06",
                waktuDicatat = 200L,
                nama = "Camilan sore",
                nominal = 12_000L,
                kategoriId = DailyExpenseEngine.CAT_MAKAN_ID,
                jenis = DailyExpenseType.JUALAN,
                sumberPosId = AllocationEngine.JAJAN_POS_ID
            )
        )

        val history = listOf(
            DailyHistoryEntry(
                id = "h1",
                dateIso = "2026-12-06",
                income = 100_000L,
                result = alloc,
                createdAtMillis = 10L
            )
        )
        val posExpenses = emptyList<ExpenseEntry>()

        // Total pengeluaran pribadi = 50rb, jualan = 12rb, pos = 0 -> net cashflow 100rb - 62rb = 38rb
        val cashflow = DailyExpenseEngine.buildMonthNetCashflowSummary(
            history = history,
            dailyExpenses = records,
            posExpenses = posExpenses,
            monthIso = "2026-12"
        )
        assertEquals(50_000L, cashflow.pribadiTotal)
        assertEquals(12_000L, cashflow.jualanTotal)
        assertEquals(0L, cashflow.posUsageTotal)
        assertEquals(38_000L, cashflow.netCashflow)

        // Breakdown sumber tetap memisahkan Dana Penyangga dan Jajan dengan benar
        val sourceBreakdown = DailyExpenseEngine.buildMonthSourceBreakdown(
            records = records,
            positions = emptyList(),
            monthIso = "2026-12"
        )
        assertEquals(2, sourceBreakdown.size)
        assertEquals("Dana Penyangga", sourceBreakdown[0].sourceName)
        assertEquals(50_000L, sourceBreakdown[0].totalAmount)
        assertEquals("Jajan", sourceBreakdown[1].sourceName)
        assertEquals(12_000L, sourceBreakdown[1].totalAmount)
    }
}
