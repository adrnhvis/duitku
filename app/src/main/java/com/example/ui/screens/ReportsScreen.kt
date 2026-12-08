package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ReportPeriodMode
import com.example.ui.components.ReportDateRangePicker
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.MotionTokens
import com.example.ui.viewmodel.AturDuitUiState
import com.example.ui.viewmodel.ReportSegment

/**
 * Halaman Laporan dengan kontrol segmen [Riwayat | Ringkasan] di bagian atas
 * serta pemilih rentang tanggal (Minggu, Bulan, Semua).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    uiState: AturDuitUiState,
    onSelectSegment: (ReportSegment) -> Unit,
    onSelectPeriodMode: (ReportPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onSelectWeekByDate: (String) -> Unit,
    onSelectMonth: (String) -> Unit,
    onEditHistoryEntry: (id: String, newDateIso: String, newIncome: Long) -> Unit,
    onDeleteHistoryEntry: (id: String) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onExportPdf: () -> Unit = {},
    onExportText: () -> Unit = {},
    onShareText: () -> Unit = {},
    onRequestAiAdvice: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenDailyCashClose: () -> Unit = {},
    onShiftCalendarMonth: (Int) -> Unit = {},
    onSelectCalendarDate: (String) -> Unit = {},
    onOpenHomeForDate: (String) -> Unit = {},
    onOpenExpensesForDate: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isReducedMotion = rememberReducedMotion()
    val activeRange = uiState.activeReportDateRange
    val dateRangePickerSlot: @Composable () -> Unit = {
        ReportDateRangePicker(
            activeRange = activeRange,
            selectedWeekStartIso = uiState.selectedWeekStartIso,
            selectedMonthIso = uiState.selectedMonthIso,
            history = uiState.snapshot.history,
            expenses = uiState.snapshot.expenses,
            onSelectMode = onSelectPeriodMode,
            onShiftPeriod = onShiftPeriod,
            onSelectWeekByDate = onSelectWeekByDate,
            onSelectMonth = onSelectMonth
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("reports_segmented_control")
        ) {
            ReportSegment.entries.forEachIndexed { index, segment ->
                SegmentedButton(
                    selected = uiState.selectedReportSegment == segment,
                    onClick = { onSelectSegment(segment) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ReportSegment.entries.size
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("report_segment_${segment.name.lowercase()}")
                ) {
                    Text(
                        text = segment.label,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (uiState.selectedReportSegment == segment) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Medium
                        }
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = uiState.selectedReportSegment,
                transitionSpec = {
                    if (isReducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val forward = targetState.ordinal >= initialState.ordinal
                        (fadeIn(MotionTokens.tweenSmooth(210)) + slideInHorizontally(
                            MotionTokens.tweenSmooth(210)
                        ) { w -> if (forward) w / 18 else -w / 18 }) togetherWith
                            (fadeOut(MotionTokens.tweenExit(150)) + slideOutHorizontally(
                                MotionTokens.tweenExit(150)
                            ) { w -> if (forward) -w / 24 else w / 24 })
                    }
                },
                label = "reports_segment_transition"
            ) { segment ->
                when (segment) {
                    ReportSegment.History -> HistoryScreen(
                        uiState = uiState,
                        onEditEntry = onEditHistoryEntry,
                        onDeleteEntry = onDeleteHistoryEntry,
                        onShowAllPeriods = { onSelectPeriodMode(ReportPeriodMode.ALL) },
                        dateRangePicker = dateRangePickerSlot
                    )
                    ReportSegment.Summary -> SummaryScreen(
                        uiState = uiState,
                        onDeleteExpense = onDeleteExpense,
                        onExportPdf = onExportPdf,
                        onExportText = onExportText,
                        onShareText = onShareText,
                        onRequestAiAdvice = onRequestAiAdvice,
                        onOpenAiSettings = onOpenAiSettings,
                        onOpenDailyCashClose = onOpenDailyCashClose,
                        onShiftCalendarMonth = onShiftCalendarMonth,
                        onSelectCalendarDate = onSelectCalendarDate,
                        onOpenHomeForDate = onOpenHomeForDate,
                        onOpenExpensesForDate = onOpenExpensesForDate,
                        dateRangePicker = dateRangePickerSlot
                    )
                }
            }
        }
    }
}


