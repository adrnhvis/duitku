package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import com.example.ui.theme.LocalSemanticColors

/**
 * Komponen pemilih rentang waktu (Minggu, Bulan, atau Semua) untuk tab Laporan.
 * Menggabungkan segmented selector mode dan dropdown pemilih minggu/bulan spesifik
 * beserta tombol geser cepat (< / >) dan pilihan kalender.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDateRangePicker(
    activeRange: ReportDateRange,
    selectedWeekStartIso: String,
    selectedMonthIso: String,
    history: List<DailyHistoryEntry>,
    expenses: List<ExpenseEntry>,
    onSelectMode: (ReportPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onSelectWeekByDate: (String) -> Unit,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()

    var dropdownExpanded by remember { mutableStateOf(false) }
    var showCalendarPicker by remember { mutableStateOf(false) }

    if (showCalendarPicker) {
        val initialDate = when (activeRange.mode) {
            ReportPeriodMode.WEEK -> selectedWeekStartIso
            ReportPeriodMode.MONTH -> "${selectedMonthIso}-01"
            ReportPeriodMode.ALL -> AllocationEngine.todayIso()
        }
        IsoDatePickerDialog(
            initialIsoDate = initialDate,
            onDismiss = { showCalendarPicker = false },
            onDateSelected = { pickedIso ->
                showCalendarPicker = false
                when (activeRange.mode) {
                    ReportPeriodMode.WEEK -> onSelectWeekByDate(pickedIso)
                    ReportPeriodMode.MONTH -> {
                        if (pickedIso.length >= 7) {
                            onSelectMonth(pickedIso.substring(0, 7))
                        }
                    }
                    ReportPeriodMode.ALL -> Unit
                }
            }
        )
    }

    val weekOptions = remember(history, expenses, selectedWeekStartIso) {
        AllocationEngine.availableWeekStarts(history, expenses, selectedWeekStartIso)
    }
    val monthOptions = remember(history, expenses, selectedMonthIso) {
        AllocationEngine.availableMonths(history, expenses, selectedMonthIso)
    }

    SectionCard(
        modifier = modifier.testTag("report_date_range_picker")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Periode Laporan",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            activeRange.subtitleLabel?.let { badge ->
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("report_period_mode_selector")
        ) {
            ReportPeriodMode.entries.forEachIndexed { index, mode ->
                val isSelected = activeRange.mode == mode
                SegmentedButton(
                    selected = isSelected,
                    onClick = { onSelectMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ReportPeriodMode.entries.size
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("report_period_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = activeRange.mode != ReportPeriodMode.ALL,
            enter = if (isReducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)) + expandVertically(tween(220)),
            exit = if (isReducedMotion) fadeOut(tween(0)) else fadeOut(tween(180)) + shrinkVertically(tween(200))
        ) {
            Column {
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftPeriod(-1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("report_period_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = if (activeRange.mode == ReportPeriodMode.WEEK) {
                                "Minggu sebelumnya"
                            } else {
                                "Bulan sebelumnya"
                            }
                        )
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, sem.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable { dropdownExpanded = true }
                                .testTag("report_period_dropdown_trigger")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DateRange,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = activeRange.displayLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Pilih periode dari daftar",
                                    tint = sem.mutedText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false },
                            modifier = Modifier.testTag("report_period_dropdown_menu")
                        ) {
                            if (activeRange.mode == ReportPeriodMode.WEEK) {
                                weekOptions.forEach { weekStart ->
                                    val (wStart, wEnd) = AllocationEngine.weekRangeForDate(weekStart)
                                    val label = AllocationEngine.formatWeekRangeLabel(wStart, wEnd)
                                    val rel = AllocationEngine.formatWeekRelativeBadge(wStart)
                                    val fullText = if (rel != null) "$label ($rel)" else label
                                    val isCurrent = wStart == selectedWeekStartIso

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = fullText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (isCurrent) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Terpilih",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            dropdownExpanded = false
                                            onSelectWeekByDate(wStart)
                                        }
                                    )
                                }
                                HorizontalDivider(color = sem.cardBorder)
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = "Pilih minggu di kalender...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        dropdownExpanded = false
                                        showCalendarPicker = true
                                    }
                                )
                            } else if (activeRange.mode == ReportPeriodMode.MONTH) {
                                monthOptions.forEach { monthIso ->
                                    val label = AllocationEngine.formatIndonesianMonth(monthIso)
                                    val isCurrent = monthIso == selectedMonthIso

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (isCurrent) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Terpilih",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            dropdownExpanded = false
                                            onSelectMonth(monthIso)
                                        }
                                    )
                                }
                                HorizontalDivider(color = sem.cardBorder)
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = "Pilih bulan di kalender...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        dropdownExpanded = false
                                        showCalendarPicker = true
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onShiftPeriod(1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("report_period_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = if (activeRange.mode == ReportPeriodMode.WEEK) {
                                "Minggu berikutnya"
                            } else {
                                "Bulan berikutnya"
                            }
                        )
                    }
                }
            }
        }
    }
}
