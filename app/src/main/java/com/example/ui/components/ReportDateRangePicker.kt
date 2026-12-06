package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import com.example.ui.theme.LocalSemanticColors

/**
 * Pemilih periode laporan satu baris kompak (maksimal 56.dp):
 * - Chip [Minggu | Bulan | Semua]
 * - Pemilih bulan "‹ Desember 2026 ›" hanya muncul saat memilih mode Bulan
 *   (dengan ketuk nama bulan untuk membuka daftar bulan / kalender).
 */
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

    val monthOptions = remember(history, expenses, selectedMonthIso) {
        AllocationEngine.availableMonths(history, expenses, selectedMonthIso)
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .testTag("report_date_range_picker")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Chip kompak [Minggu | Bulan | Semua]
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("report_period_mode_selector")
            ) {
                ReportPeriodMode.entries.forEach { mode ->
                    val isSelected = activeRange.mode == mode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Tab) { onSelectMode(mode) }
                            .testTag("report_period_mode_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    sem.mutedText
                                }
                            )
                        }
                    }
                }
            }

            // Pemilih bulan satu baris "‹ Desember 2026 ›" hanya tampil jika memilih Bulan
            if (activeRange.mode == ReportPeriodMode.MONTH) {
                Spacer(modifier = Modifier.width(2.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Bulan sebelumnya"
                            ) { onShiftPeriod(-1) }
                            .testTag("report_period_prev_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Bulan sebelumnya",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { dropdownExpanded = true }
                            .padding(horizontal = 2.dp)
                            .testTag("report_period_dropdown_trigger"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeRange.displayLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )

                        DropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false },
                            modifier = Modifier.testTag("report_period_dropdown_menu")
                        ) {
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

                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Bulan berikutnya"
                            ) { onShiftPeriod(1) }
                            .testTag("report_period_next_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Bulan berikutnya",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
