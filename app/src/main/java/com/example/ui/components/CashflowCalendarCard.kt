package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.CalendarDayStatus
import com.example.domain.CalendarDaySummary
import com.example.domain.CashflowCalendarEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors

private val weekdayHeaders = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

@Composable
fun CashflowCalendarCard(
    monthIso: String,
    selectedDateIso: String,
    snapshot: AppDataSnapshot,
    dailyExpenses: List<DailyExpenseRecord>,
    dailyCashCloses: List<DailyCashCloseRecord>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onOpenHomeForDate: (String) -> Unit,
    onOpenExpensesForDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val todayIso = AllocationEngine.todayIso()
    val calendarSummary = remember(monthIso, snapshot, dailyExpenses, dailyCashCloses) {
        CashflowCalendarEngine.buildMonthlyCalendar(
            monthIso = monthIso,
            snapshot = snapshot,
            dailyExpenses = dailyExpenses,
            dailyCashCloses = dailyCashCloses
        )
    }

    val selectedDay = remember(calendarSummary, selectedDateIso) {
        calendarSummary.days.find { it.dateIso == selectedDateIso }
            ?: calendarSummary.days.find { it.dateIso == todayIso }
            ?: calendarSummary.days.firstOrNull()
    }

    SectionCard(modifier = modifier.testTag("cashflow_calendar_card")) {
        // Header + Month navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kalender Arus Kas",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = calendarSummary.monthTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("calendar_month_title")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("calendar_prev_month")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Bulan sebelumnya"
                    )
                }
                IconButton(
                    onClick = { onShiftMonth(1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("calendar_next_month")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Bulan berikutnya"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // KPI ringkas bulan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CalendarMetricChip(
                label = "Target Terpenuhi",
                value = "${calendarSummary.targetMetDaysCount}/${calendarSummary.activeIncomeDaysCount} hr",
                valueColor = if (calendarSummary.targetMetDaysCount > 0) sem.success else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            CalendarMetricChip(
                label = "Total Masuk",
                value = AllocationEngine.formatRupiah(calendarSummary.totalMonthIncome),
                valueColor = sem.success,
                modifier = Modifier.weight(1f)
            )
            CalendarMetricChip(
                label = "Total Keluar",
                value = AllocationEngine.formatRupiah(calendarSummary.totalMonthExpense),
                valueColor = if (calendarSummary.totalMonthExpense > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Header hari Senin - Minggu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weekdayHeaders.forEach { dayName ->
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Grid mingguan (aman di dalam LazyColumn tanpa nested scrolling)
        val totalSlots = calendarSummary.leadingEmptyCells + calendarSummary.days.size
        val rowCount = (totalSlots + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (rowIndex in 0 until rowCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (colIndex in 0 until 7) {
                        val slotIndex = rowIndex * 7 + colIndex
                        val dayIndex = slotIndex - calendarSummary.leadingEmptyCells
                        if (dayIndex in calendarSummary.days.indices) {
                            val day = calendarSummary.days[dayIndex]
                            CalendarDayCell(
                                day = day,
                                isSelected = selectedDay?.dateIso == day.dateIso,
                                isToday = day.dateIso == todayIso,
                                onClick = { onSelectDate(day.dateIso) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Legenda status kalender
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LegendDot(color = sem.success, label = "Target cukup")
            LegendDot(color = sem.warning, label = "Kurang target")
            LegendDot(color = sem.danger, label = "Keluar saja")
        }

        // Detail panel tanggal yang diketuk
        AnimatedVisibility(
            visible = selectedDay != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            selectedDay?.let { day ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = sem.cardBorder)
                    Spacer(modifier = Modifier.height(12.dp))
                    CalendarDayDetailPanel(
                        day = day,
                        onOpenHomeForDate = { onOpenHomeForDate(day.dateIso) },
                        onOpenExpensesForDate = { onOpenExpensesForDate(day.dateIso) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarMetricChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = sem.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    day: CalendarDaySummary,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val bgColor = when (day.status) {
        CalendarDayStatus.TARGET_MET -> sem.successContainer.copy(alpha = 0.55f)
        CalendarDayStatus.UNDER_TARGET -> sem.warningContainer.copy(alpha = 0.6f)
        CalendarDayStatus.OUTFLOW_ONLY -> sem.dangerContainer.copy(alpha = 0.45f)
        CalendarDayStatus.NO_ACTIVITY -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    val dotColor = when (day.status) {
        CalendarDayStatus.TARGET_MET -> sem.success
        CalendarDayStatus.UNDER_TARGET -> sem.warning
        CalendarDayStatus.OUTFLOW_ONLY -> sem.danger
        CalendarDayStatus.NO_ACTIVITY -> Color.Transparent
    }
    val border = when {
        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        else -> BorderStroke(0.5.dp, sem.cardBorder.copy(alpha = 0.7f))
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = border,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("calendar_day_${day.dateIso}")
    ) {
        Box(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = day.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        day.status == CalendarDayStatus.NO_ACTIVITY -> sem.mutedText
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dotColor != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    if (day.hasCashClose) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Sudah tutup kas",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayDetailPanel(
    day: CalendarDaySummary,
    onOpenHomeForDate: () -> Unit,
    onOpenExpensesForDate: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val (statusLabel, isPositiveBadge) = when (day.status) {
        CalendarDayStatus.TARGET_MET -> "Target Terpenuhi" to true
        CalendarDayStatus.UNDER_TARGET -> "Di Bawah Target" to false
        CalendarDayStatus.OUTFLOW_ONLY -> "Hanya Pengeluaran" to false
        CalendarDayStatus.NO_ACTIVITY -> "Belum Ada Transaksi" to true
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_day_detail_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AllocationEngine.formatFriendlyDate(day.dateIso),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                StatusPillBadge(
                    text = statusLabel,
                    isSuccess = day.status == CalendarDayStatus.TARGET_MET || isPositiveBadge && day.status == CalendarDayStatus.NO_ACTIVITY
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pemasukan", style = MaterialTheme.typography.labelSmall, color = sem.mutedText)
                    MoneyText(
                        text = AllocationEngine.formatRupiah(day.totalIncome),
                        color = if (day.totalIncome > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pengeluaran", style = MaterialTheme.typography.labelSmall, color = sem.mutedText)
                    MoneyText(
                        text = AllocationEngine.formatRupiah(day.totalExpense),
                        color = if (day.totalExpense > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
            }

            if (day.shortfallAmount > 0L || day.hasCashClose) {
                Spacer(modifier = Modifier.height(8.dp))
                if (day.shortfallAmount > 0L) {
                    Text(
                        text = "Kurang target pos: ${AllocationEngine.formatRupiah(day.shortfallAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.warning,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (day.hasCashClose) {
                    val disc = day.cashCloseDiscrepancy ?: 0L
                    val closeMsg = when {
                        disc == 0L -> "Tutup kas: Cocok pas"
                        disc > 0L -> "Tutup kas: Lebih ${AllocationEngine.formatRupiah(disc)}"
                        else -> "Tutup kas: Kurang ${AllocationEngine.formatRupiah(-disc)}"
                    }
                    Text(
                        text = closeMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (disc == 0L) sem.success else sem.mutedText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenHomeForDate,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_action_income"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Catat Masuk", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenExpensesForDate,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("calendar_action_expense"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pengeluaran", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}
