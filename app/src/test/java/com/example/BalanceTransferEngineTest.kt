package com.example

import com.example.domain.AllocationEngine
import com.example.domain.BalanceTransferEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceTransferEngineTest {

    private fun sampleSnapshot(
        buffer: Long = 100_000L,
        jajan: Long = 50_000L,
        pos1Balance: Long = 20_000L,
        pos1Shortfall: Long = 15_000L,
        pos2Balance: Long = 30_000L,
        pos2Shortfall: Long = 0L
    ): AppDataSnapshot {
        return AppDataSnapshot(
            totalTarget = 35_000L,
            bufferRatio = 50,
            bufferBalance = buffer,
            jajanBalance = jajan,
            positions = listOf(
                BudgetPosition(
                    id = "pos-1",
                    name = "Angsuran",
                    percent = 60.0,
                    priority = 1,
                    balance = pos1Balance,
                    shortfall = pos1Shortfall
                ),
                BudgetPosition(
                    id = "pos-2",
                    name = "Bensin",
                    percent = 40.0,
                    priority = 2,
                    balance = pos2Balance,
                    shortfall = pos2Shortfall
                )
            ),
            history = emptyList()
        )
    }

    @Test
    fun `executeTransfer moves funds from buffer to pos and reduces shortfall when enabled`() {
        val snap = sampleSnapshot()
        val outcome = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = AllocationEngine.BUFFER_POS_ID,
            toId = "pos-1",
            amount = 10_000L,
            dateIso = "2026-08-15",
            note = "Tambal angsuran",
            coverTargetShortfall = true,
            transferId = "trf-1",
            createdAtMillis = 1234L
        ).getOrThrow()

        assertEquals(90_000L, outcome.updatedSnapshot.bufferBalance)
        val pos1 = outcome.updatedSnapshot.positions.first { it.id == "pos-1" }
        assertEquals(30_000L, pos1.balance)
        assertEquals(5_000L, pos1.shortfall)
        assertEquals(10_000L, outcome.record.shortfallCovered)
        assertEquals("Tambal angsuran", outcome.record.note)
    }

    @Test
    fun `executeTransfer leaves shortfall intact when coverTargetShortfall is false`() {
        val snap = sampleSnapshot()
        val outcome = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = AllocationEngine.JAJAN_POS_ID,
            toId = "pos-1",
            amount = 10_000L,
            dateIso = "2026-08-15",
            coverTargetShortfall = false,
            transferId = "trf-2"
        ).getOrThrow()

        assertEquals(40_000L, outcome.updatedSnapshot.jajanBalance)
        val pos1 = outcome.updatedSnapshot.positions.first { it.id == "pos-1" }
        assertEquals(30_000L, pos1.balance)
        assertEquals(15_000L, pos1.shortfall)
        assertEquals(0L, outcome.record.shortfallCovered)
    }

    @Test
    fun `executeTransfer fails on insufficient source balance or same bucket`() {
        val snap = sampleSnapshot(jajan = 5_000L)

        val insufficient = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = AllocationEngine.JAJAN_POS_ID,
            toId = "pos-2",
            amount = 10_000L
        )
        assertTrue(insufficient.isFailure)

        val sameBucket = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = "pos-1",
            toId = "pos-1",
            amount = 5_000L
        )
        assertTrue(sameBucket.isFailure)
    }

    @Test
    fun `revertTransfer restores balances and shortfall or fails if target depleted`() {
        val snap = sampleSnapshot()
        val outcome = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = AllocationEngine.BUFFER_POS_ID,
            toId = "pos-1",
            amount = 10_000L,
            coverTargetShortfall = true,
            transferId = "trf-3"
        ).getOrThrow()

        val reverted = BalanceTransferEngine.revertTransfer(
            snapshot = outcome.updatedSnapshot,
            record = outcome.record
        ).getOrThrow()

        assertEquals(snap.bufferBalance, reverted.bufferBalance)
        val pos1After = reverted.positions.first { it.id == "pos-1" }
        assertEquals(20_000L, pos1After.balance)
        assertEquals(15_000L, pos1After.shortfall)

        // If target pos balance drops below transferred amount, revert must fail safely
        val depleted = outcome.updatedSnapshot.copy(
            positions = outcome.updatedSnapshot.positions.map {
                if (it.id == "pos-1") it.copy(balance = 3_000L) else it
            }
        )
        val failedRevert = BalanceTransferEngine.revertTransfer(depleted, outcome.record)
        assertTrue(failedRevert.isFailure)
    }

    @Test
    fun `listBuckets orders system buckets first and pos-to-jajan transfer preserves priority`() {
        val snap = sampleSnapshot(buffer = 80_000L, jajan = 25_000L, pos2Balance = 40_000L)
        val buckets = BalanceTransferEngine.listBuckets(snap)
        assertEquals(4, buckets.size)
        assertEquals(AllocationEngine.BUFFER_POS_ID, buckets[0].id)
        assertEquals(AllocationEngine.JAJAN_POS_ID, buckets[1].id)
        assertEquals("pos-1", buckets[2].id)
        assertEquals("pos-2", buckets[3].id)

        val outcome = BalanceTransferEngine.executeTransfer(
            snapshot = snap,
            fromId = "pos-2",
            toId = AllocationEngine.JAJAN_POS_ID,
            amount = 15_000L,
            dateIso = "2026-08-16",
            note = "Sisa bensin ke jajan",
            coverTargetShortfall = true,
            transferId = "trf-4"
        ).getOrThrow()

        assertEquals(25_000L, outcome.updatedSnapshot.positions.first { it.id == "pos-2" }.balance)
        assertEquals(40_000L, outcome.updatedSnapshot.jajanBalance)
        assertEquals(0L, outcome.record.shortfallCovered)
        assertEquals("2026-08-16", outcome.record.dateIso)
    }
}
