package com.example

import com.example.domain.AllocationEngine
import com.example.domain.PositionGoalEngine
import com.example.domain.model.BudgetPosition
import com.example.domain.model.DailyHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionGoalEngineTest {

    @Test
    fun `evaluatePositionGoal returns null when goalBalance is null or non-positive`() {
        val noGoal = BudgetPosition("pos-1", "Angsuran", 25.0, 1, balance = 50_000L, goalBalance = null)
        val zeroGoal = BudgetPosition("pos-2", "Tabungan", 25.0, 2, balance = 50_000L, goalBalance = 0L)

        assertNull(PositionGoalEngine.evaluatePositionGoal(noGoal, 10_000L, emptyList(), "2026-12-03"))
        assertNull(PositionGoalEngine.evaluatePositionGoal(zeroGoal, 10_000L, emptyList(), "2026-12-03"))
    }

    @Test
    fun `evaluatePositionGoal calculates remaining days and target date accurately`() {
        val pos = BudgetPosition(
            id = "pos-1",
            name = "Angsuran rumah",
            percent = 28.57,
            priority = 1,
            balance = 25_000L,
            shortfall = 0L,
            goalBalance = 100_000L
        )
        // Kurang 75.000 dengan jatah 10.000/hari -> ceil(7.5) = 8 hari lagi -> 2026-12-11
        val status = PositionGoalEngine.evaluatePositionGoal(
            position = pos,
            dailyTargetAllocation = 10_000L,
            history = emptyList(),
            todayIso = "2026-12-03"
        )!!

        assertFalse(status.isAchieved)
        assertEquals(75_000L, status.remainingAmount)
        assertEquals(25.0, status.progressPercent, 0.01)
        assertEquals(8, status.estimatedDaysAtTargetRate)
        assertEquals("2026-12-11", status.estimatedTargetDateIso)
        assertNull(status.recentAverageDailyGain)
    }

    @Test
    fun `evaluatePositionGoal marks achieved when balance meets or exceeds goal`() {
        val pos = BudgetPosition(
            id = "pos-2",
            name = "Dana darurat",
            percent = 20.0,
            priority = 2,
            balance = 550_000L,
            shortfall = 0L,
            goalBalance = 500_000L
        )
        val status = PositionGoalEngine.evaluatePositionGoal(
            position = pos,
            dailyTargetAllocation = 10_000L,
            history = emptyList(),
            todayIso = "2026-12-03"
        )!!

        assertTrue(status.isAchieved)
        assertEquals(0L, status.remainingAmount)
        assertEquals(110.0, status.progressPercent, 0.01)
        assertEquals(0, status.estimatedDaysAtTargetRate)
        assertEquals("2026-12-03", status.estimatedTargetDateIso)
    }

    @Test
    fun `evaluatePositionGoal computes recent 30-day average pace including paidShortfalls`() {
        val snapshot = AllocationEngine.createDefaultSnapshot()
        val pos1 = snapshot.positions.first().copy(balance = 40_000L, goalBalance = 100_000L)
        // Hari 1: dapat 10.000, Hari 2: dapat 20.000 (rata-rata = 15.000/hari aktif), 1 entri >30 hari lalu diabaikan
        val alloc1 = AllocationEngine.allocateIncome(35_000L, snapshot.totalTarget, snapshot.bufferRatio, snapshot.positions)
        val alloc2 = AllocationEngine.allocateIncome(60_000L, snapshot.totalTarget, snapshot.bufferRatio, snapshot.positions)
            .let { base ->
                base.copy(paidShortfalls = mapOf(pos1.id to 10_000L))
            }

        val history = listOf(
            DailyHistoryEntry("h1", "2026-12-01", 35_000L, alloc1, 100L),
            DailyHistoryEntry("h2", "2026-12-03", 60_000L, alloc2, 200L),
            DailyHistoryEntry("h_old", "2026-10-01", 50_000L, alloc1, 50L)
        )

        val status = PositionGoalEngine.evaluatePositionGoal(
            position = pos1,
            dailyTargetAllocation = 10_000L,
            history = history,
            todayIso = "2026-12-03"
        )!!

        // Sisa 60.000 -> jatah target 10k/hari = 6 hari; ritme nyata 15k/hari = 4 hari
        assertEquals(15_000L, status.recentAverageDailyGain)
        assertEquals(6, status.estimatedDaysAtTargetRate)
        assertEquals(4, status.estimatedDaysAtRecentPace)
        assertEquals("2026-12-07", status.estimatedRecentDateIso)
    }

    @Test
    fun `evaluateAllGoals sorts in-progress goals closest to completion first and achieved last`() {
        val posA = BudgetPosition("pos-a", "A", 30.0, 1, balance = 20_000L, goalBalance = 100_000L) // 20%
        val posB = BudgetPosition("pos-b", "B", 30.0, 2, balance = 80_000L, goalBalance = 100_000L) // 80%
        val posC = BudgetPosition("pos-c", "C", 20.0, 3, balance = 100_000L, goalBalance = 100_000L) // 100% achieved
        val posD = BudgetPosition("pos-d", "D", 20.0, 4, balance = 10_000L, goalBalance = null) // no goal

        val breakdown = AllocationEngine.getSortedPositionsWithTargets(listOf(posA, posB, posC, posD), 100_000L)
        val goals = PositionGoalEngine.evaluateAllGoals(breakdown, emptyList(), "2026-12-03")

        assertEquals(listOf("pos-b", "pos-a", "pos-c"), goals.map { it.position.id })
    }

    @Test
    fun `formatDurationEstimate produces natural Indonesian estimates`() {
        assertEquals("Tercapai", PositionGoalEngine.formatDurationEstimate(0))
        assertEquals("±1 hari lagi", PositionGoalEngine.formatDurationEstimate(1))
        assertEquals("±14 hari lagi", PositionGoalEngine.formatDurationEstimate(14))
        assertEquals("±2 bulan (60 hari)", PositionGoalEngine.formatDurationEstimate(60))
        assertEquals("±1 tahun (400 hari)", PositionGoalEngine.formatDurationEstimate(400))
    }
}
