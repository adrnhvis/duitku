package com.example.domain

import com.example.domain.model.BudgetPosition
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.PositionGoalStatus
import com.example.domain.model.TargetBreakdown
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object PositionGoalEngine {

    /**
     * Mengevaluasi progres dan estimasi waktu tercapai untuk satu Pos Harian
     * yang memiliki [BudgetPosition.goalBalance] aktif (> 0).
     */
    fun evaluatePositionGoal(
        position: BudgetPosition,
        dailyTargetAllocation: Long,
        history: List<DailyHistoryEntry>,
        todayIso: String = AllocationEngine.todayIso()
    ): PositionGoalStatus? {
        val goal = position.goalBalance?.takeIf { it > 0L } ?: return null
        val current = position.balance
        val remaining = max(0L, goal - current)
        val isAchieved = current >= goal
        val progressPct = if (current <= 0L) {
            0.0
        } else {
            (current.toDouble() / goal.toDouble()) * 100.0
        }

        val recentAvgDaily = calculateRecentAverageDailyAllocation(
            posId = position.id,
            history = history,
            todayIso = todayIso
        )

        val daysAtTarget: Int?
        val dateAtTarget: String?
        val daysAtRecent: Int?
        val dateAtRecent: String?

        if (isAchieved) {
            daysAtTarget = 0
            dateAtTarget = todayIso
            daysAtRecent = 0
            dateAtRecent = todayIso
        } else {
            daysAtTarget = if (dailyTargetAllocation > 0L) {
                ceil(remaining.toDouble() / dailyTargetAllocation.toDouble()).toInt().coerceAtLeast(1)
            } else {
                null
            }
            dateAtTarget = daysAtTarget?.let { addDaysIso(todayIso, it) }

            daysAtRecent = if (recentAvgDaily != null && recentAvgDaily > 0L) {
                ceil(remaining.toDouble() / recentAvgDaily.toDouble()).toInt().coerceAtLeast(1)
            } else {
                null
            }
            dateAtRecent = daysAtRecent?.let { addDaysIso(todayIso, it) }
        }

        return PositionGoalStatus(
            position = position,
            goalBalance = goal,
            currentBalance = current,
            remainingAmount = remaining,
            progressPercent = progressPct,
            isAchieved = isAchieved,
            dailyTargetAllocation = dailyTargetAllocation.coerceAtLeast(0L),
            recentAverageDailyGain = recentAvgDaily,
            estimatedDaysAtTargetRate = daysAtTarget,
            estimatedTargetDateIso = dateAtTarget,
            estimatedDaysAtRecentPace = daysAtRecent,
            estimatedRecentDateIso = dateAtRecent
        )
    }

    /**
     * Mengevaluasi seluruh Pos yang memiliki target saldo aktif, terurut dari progres terdekat
     * menuju target (yang belum tercapai lebih dulu agar langsung menonjolkan prioritas dekat,
     * diikuti yang sudah tercapai).
     */
    fun evaluateAllGoals(
        breakdown: TargetBreakdown,
        history: List<DailyHistoryEntry>,
        todayIso: String = AllocationEngine.todayIso()
    ): List<PositionGoalStatus> {
        return breakdown.items
            .mapNotNull { item ->
                evaluatePositionGoal(
                    position = item.position,
                    dailyTargetAllocation = item.target,
                    history = history,
                    todayIso = todayIso
                )
            }
            .sortedWith(
                compareBy<PositionGoalStatus> { it.isAchieved }
                    .thenByDescending { it.progressPercent }
                    .thenBy { it.position.priority }
            )
    }

    /**
     * Menghitung rata-rata dana masuk harian untuk [posId] dalam jendela 30 hari terakhir
     * berdasarkan hari aktif yang memiliki catatan pendapatan di riwayat.
     */
    fun calculateRecentAverageDailyAllocation(
        posId: String,
        history: List<DailyHistoryEntry>,
        todayIso: String = AllocationEngine.todayIso(),
        windowDays: Int = 30
    ): Long? {
        if (history.isEmpty()) return null
        val startIso = addDaysIso(todayIso, -(windowDays.coerceAtLeast(1) - 1))
        val inWindow = history.filter { it.dateIso in startIso..todayIso }
        if (inWindow.isEmpty()) return null

        val activeDatesCount = inWindow.map { it.dateIso }.distinct().size
        if (activeDatesCount <= 0) return null

        var totalAllocated = 0L
        for (entry in inWindow) {
            val rowFilled = entry.result.rows.firstOrNull { it.posId == posId }?.filled ?: 0L
            val shortfallPaid = entry.result.paidShortfalls[posId] ?: 0L
            totalAllocated += (rowFilled + shortfallPaid)
        }

        if (totalAllocated <= 0L) return null
        return (totalAllocated.toDouble() / activeDatesCount.toDouble()).roundToLong().coerceAtLeast(1L)
    }

    fun addDaysIso(baseIso: String, days: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(baseIso) ?: return baseIso
            val cal = Calendar.getInstance(Locale.US).apply {
                time = date
                add(Calendar.DAY_OF_YEAR, days)
            }
            parser.format(cal.time)
        } catch (_: Exception) {
            baseIso
        }
    }

    fun formatDurationEstimate(days: Int): String {
        return when {
            days <= 0 -> "Tercapai"
            days == 1 -> "±1 hari lagi"
            days < 45 -> "±$days hari lagi"
            days < 365 -> {
                val months = (days.toDouble() / 30.0).roundToInt().coerceAtLeast(1)
                "±$months bulan ($days hari)"
            }
            else -> {
                val years = (days.toDouble() / 365.0).roundToInt().coerceAtLeast(1)
                "±$years tahun ($days hari)"
            }
        }
    }
}
