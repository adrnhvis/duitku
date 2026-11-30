package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ReportPeriodMode
import com.example.ui.components.ExpenseList
import com.example.ui.components.ExpenseSheet
import com.example.ui.components.ExpenseSummary
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.ReportDateRangePicker
import com.example.ui.components.SectionCard
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState
import com.example.ui.viewmodel.ReportSegment

/**
 * Halaman Laporan dengan kontrol segmen [Riwayat | Pengeluaran | Ringkasan] di bagian atas
 * serta pemilih rentang tanggal (Minggu, Bulan, Semua) dan analitik Catatan Pengeluaran Harian.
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
    onShiftExpenseMonth: (Int) -> Unit,
    onExpenseTypeFilterChange: (DailyExpenseType?) -> Unit,
    onExpenseCategoryFilterChange: (String?) -> Unit,
    onSaveDailyExpense: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String
    ) -> String?,
    onDeleteDailyExpense: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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
                .padding(horizontal = 16.dp, vertical = 12.dp)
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
            when (uiState.selectedReportSegment) {
                ReportSegment.History -> HistoryScreen(
                    uiState = uiState,
                    onEditEntry = onEditHistoryEntry,
                    onDeleteEntry = onDeleteHistoryEntry,
                    onShowAllPeriods = { onSelectPeriodMode(ReportPeriodMode.ALL) },
                    dateRangePicker = dateRangePickerSlot
                )
                ReportSegment.Expenses -> DailyExpensesReportContent(
                    uiState = uiState,
                    onShiftExpenseMonth = onShiftExpenseMonth,
                    onExpenseTypeFilterChange = onExpenseTypeFilterChange,
                    onExpenseCategoryFilterChange = onExpenseCategoryFilterChange,
                    onSaveDailyExpense = onSaveDailyExpense,
                    onDeleteDailyExpense = onDeleteDailyExpense
                )
                ReportSegment.Summary -> SummaryScreen(
                    uiState = uiState,
                    onDeleteExpense = onDeleteExpense,
                    dateRangePicker = dateRangePickerSlot
                )
            }
        }
    }
}

@Composable
private fun DailyExpensesReportContent(
    uiState: AturDuitUiState,
    onShiftExpenseMonth: (Int) -> Unit,
    onExpenseTypeFilterChange: (DailyExpenseType?) -> Unit,
    onExpenseCategoryFilterChange: (String?) -> Unit,
    onSaveDailyExpense: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String
    ) -> String?,
    onDeleteDailyExpense: (String) -> Unit
) {
    val sem = LocalSemanticColors.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val extraBottom = maxOf(LocalFloatingNavBottomPadding.current + navBottom, imeBottom + 16.dp)

    var editingRecord by remember { mutableStateOf<DailyExpenseRecord?>(null) }

    val summary = remember(
        uiState.dailyExpenses,
        uiState.expenseCategories,
        uiState.snapshot.history,
        uiState.selectedExpenseMonthIso
    ) {
        DailyExpenseEngine.buildMonthSummary(
            records = uiState.dailyExpenses,
            categories = uiState.expenseCategories,
            history = uiState.snapshot.history,
            monthIso = uiState.selectedExpenseMonthIso
        )
    }

    val filteredRecords = remember(
        uiState.dailyExpenses,
        uiState.selectedExpenseMonthIso,
        uiState.expenseTypeFilter,
        uiState.expenseCategoryFilterId
    ) {
        DailyExpenseEngine.filterExpenses(
            records = uiState.dailyExpenses,
            monthIso = uiState.selectedExpenseMonthIso,
            jenisFilter = uiState.expenseTypeFilter,
            kategoriFilterId = uiState.expenseCategoryFilterId
        )
    }

    val dayGroups = remember(filteredRecords) {
        DailyExpenseEngine.groupByDayDescending(filteredRecords)
    }

    editingRecord?.let { rec ->
        ExpenseSheet(
            editingRecord = rec,
            categories = uiState.expenseCategories,
            existingRecords = uiState.dailyExpenses,
            onDismiss = { editingRecord = null },
            onSave = { editId, nama, nominal, jenis, kategoriId, tanggal, catatan ->
                val err = onSaveDailyExpense(editId, nama, nominal, jenis, kategoriId, tanggal, catatan)
                if (err == null) {
                    editingRecord = null
                }
                err
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("daily_expenses_report_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = extraBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Filter Bulan (panah kiri-kanan), Filter Jenis, dan Filter Kategori
        item(key = "expense_filters_card") {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onShiftExpenseMonth(-1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("expense_prev_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Bulan sebelumnya"
                        )
                    }

                    Text(
                        text = AllocationEngine.formatIndonesianMonth(uiState.selectedExpenseMonthIso),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("expense_selected_month_label")
                    )

                    IconButton(
                        onClick = { onShiftExpenseMonth(1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("expense_next_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Bulan berikutnya"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Jenis",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.expenseTypeFilter == null,
                        onClick = { onExpenseTypeFilterChange(null) },
                        label = { Text("Semua") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("expense_filter_type_all")
                    )
                    DailyExpenseType.entries.forEach { type ->
                        FilterChip(
                            selected = uiState.expenseTypeFilter == type,
                            onClick = { onExpenseTypeFilterChange(type) },
                            label = { Text(type.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_filter_type_${type.key}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.expenseCategoryFilterId == null,
                        onClick = { onExpenseCategoryFilterChange(null) },
                        label = { Text("Semua") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("expense_filter_cat_all")
                    )
                    uiState.expenseCategories.forEach { cat ->
                        FilterChip(
                            selected = uiState.expenseCategoryFilterId == cat.id,
                            onClick = { onExpenseCategoryFilterChange(cat.id) },
                            label = { Text(cat.nama) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_filter_cat_${cat.id}")
                        )
                    }
                }
            }
        }

        // Ringkasan Bulan Ini di atas daftar
        item(key = "expense_month_summary") {
            ExpenseSummary(summary = summary)
        }

        // Daftar Catatan Pengeluaran Harian dikelompokkan per hari
        item(key = "expense_day_list") {
            ExpenseList(
                dayGroups = dayGroups,
                categories = uiState.expenseCategories,
                onEditRecord = { record ->
                    if (record.jenis != DailyExpenseType.POS) {
                        editingRecord = record
                    }
                },
                onDeleteRecord = { record ->
                    onDeleteDailyExpense(record.id)
                }
            )
        }
    }
}

