package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import com.example.domain.model.SourceBreakdownItem
import com.example.ui.components.CategoryBudgetMonitorCard
import com.example.ui.components.CategoryLimitEarlyWarningBanner
import com.example.ui.components.ExpenseList
import com.example.ui.components.ExpenseSheet
import com.example.ui.components.ExpenseSummary
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyText
import com.example.ui.components.RecurringTemplateEditorSheet
import com.example.ui.components.RecurringTemplatesCard
import com.example.ui.components.SectionCard
import com.example.ui.components.UseIncomeTemplateSheet
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

/**
 * Halaman Pengeluaran (tab utama baru):
 * 1. Kartu ringkas "Pengeluaran bulan ini" (total + rincian per sumber dana + ringkasan jenis/kategori).
 * 2. Satu baris filter yang dapat digulir horizontal (Bulan, Jenis, Sumber, Kategori).
 * 3. Daftar catatan pengeluaran dikelompokkan per hari.
 * 4. Tombol mengambang "+ Pengeluaran" 16.dp di atas bar navigasi.
 */
@Composable
fun ExpensesScreen(
    uiState: AturDuitUiState,
    onSelectMonth: (String) -> Unit,
    onExpenseTypeFilterChange: (String?) -> Unit,
    onExpenseSourceFilterChange: (String?) -> Unit,
    onExpenseCategoryFilterChange: (String?) -> Unit,
    onSaveDailyExpense: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String,
        fromTemplateId: String?,
        sumberPosId: String?,
        jenisKey: String
    ) -> String?,
    onDeleteDailyExpense: (String) -> Unit,
    onSaveExpenseType: (editKey: String?, label: String, role: ExpenseTypeRole) -> String? = { _, _, _ -> null },
    onDeleteExpenseType: (typeKey: String, reassignTargetKey: String) -> Unit = { _, _ -> },
    onOpenCategorySettings: () -> Unit = {},
    onSaveRecurringTemplate: (
        editId: String?,
        name: String,
        defaultAmount: Long,
        flowType: RecurringFlowType,
        expenseType: DailyExpenseType,
        kategoriId: String,
        frequency: RecurringFrequency,
        note: String,
        expenseTypeKey: String
    ) -> String? = { _, _, _, _, _, _, _, _, _ -> null },
    onDeleteRecurringTemplate: (String) -> Unit = {},
    onRecordIncomeFromTemplate: (templateId: String, amount: Long, dateIso: String) -> String? = { _, _, _ -> null },
    onConsumeQuickExpenseTrigger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current

    var showCreateSheet by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<DailyExpenseRecord?>(null) }
    var prefillTemplate by remember { mutableStateOf<RecurringTemplate?>(null) }
    var activeIncomeTemplate by remember { mutableStateOf<RecurringTemplate?>(null) }
    var showTemplateEditor by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<RecurringTemplate?>(null) }
    val todayIso = AllocationEngine.todayIso()

    LaunchedEffect(uiState.quickExpenseTriggerToken) {
        if (uiState.quickExpenseTriggerToken > 0L) {
            editingRecord = null
            prefillTemplate = null
            showCreateSheet = true
            onConsumeQuickExpenseTrigger()
        }
    }

    val availableMonths = remember(uiState.dailyExpenses, uiState.selectedExpenseMonthIso) {
        DailyExpenseEngine.availableMonths(uiState.dailyExpenses, uiState.selectedExpenseMonthIso)
    }
    val sourceOptions = remember(uiState.dailyExpenses, uiState.snapshot.positions) {
        DailyExpenseEngine.availableSourceOptions(uiState.dailyExpenses, uiState.snapshot.positions)
    }
    val sourceBreakdown = remember(
        uiState.dailyExpenses,
        uiState.snapshot.positions,
        uiState.selectedExpenseMonthIso
    ) {
        DailyExpenseEngine.buildMonthSourceBreakdown(
            records = uiState.dailyExpenses,
            positions = uiState.snapshot.positions,
            monthIso = uiState.selectedExpenseMonthIso
        )
    }
    val summary = remember(
        uiState.dailyExpenses,
        uiState.expenseCategories,
        uiState.expenseTypes,
        uiState.snapshot.history,
        uiState.selectedExpenseMonthIso
    ) {
        DailyExpenseEngine.buildMonthSummary(
            records = uiState.dailyExpenses,
            categories = uiState.expenseCategories,
            history = uiState.snapshot.history,
            monthIso = uiState.selectedExpenseMonthIso,
            expenseTypes = uiState.expenseTypes
        )
    }
    val filteredRecords = remember(
        uiState.dailyExpenses,
        uiState.selectedExpenseMonthIso,
        uiState.expenseTypeFilter,
        uiState.expenseSourceFilterId,
        uiState.expenseCategoryFilterId
    ) {
        DailyExpenseEngine.filterExpenses(
            records = uiState.dailyExpenses,
            monthIso = uiState.selectedExpenseMonthIso,
            jenisFilter = null,
            kategoriFilterId = uiState.expenseCategoryFilterId,
            sumberFilterId = uiState.expenseSourceFilterId,
            jenisKeyFilter = uiState.expenseTypeFilter
        )
    }
    val dayGroups = remember(filteredRecords) {
        DailyExpenseEngine.groupByDayDescending(filteredRecords)
    }
    val categoryBudgetStatuses = remember(
        uiState.expenseCategories,
        uiState.dailyExpenses,
        uiState.selectedExpenseMonthIso
    ) {
        DailyExpenseEngine.evaluateCategoryLimits(
            categories = uiState.expenseCategories,
            records = uiState.dailyExpenses,
            referenceMonthIso = uiState.selectedExpenseMonthIso
        )
    }

    if (showCreateSheet || editingRecord != null || prefillTemplate != null) {
        val activeTpl = if (editingRecord == null) prefillTemplate else null
        ExpenseSheet(
            editingRecord = editingRecord,
            categories = uiState.expenseCategories,
            existingRecords = uiState.dailyExpenses,
            expenseTypes = uiState.expenseTypes,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            prefillTemplate = activeTpl,
            onSaveExpenseType = onSaveExpenseType,
            onDeleteExpenseType = onDeleteExpenseType,
            onDismiss = {
                showCreateSheet = false
                editingRecord = null
                prefillTemplate = null
            },
            onSave = { editId, nama, nominal, jenis, kategoriId, tanggal, catatan, sumberPosId, jenisKey ->
                val err = onSaveDailyExpense(
                    editId,
                    nama,
                    nominal,
                    jenis,
                    kategoriId,
                    tanggal,
                    catatan,
                    activeTpl?.id,
                    sumberPosId,
                    jenisKey
                )
                if (err == null) {
                    showCreateSheet = false
                    editingRecord = null
                    prefillTemplate = null
                }
                err
            }
        )
    }

    activeIncomeTemplate?.let { tpl ->
        UseIncomeTemplateSheet(
            template = tpl,
            onDismiss = { activeIncomeTemplate = null },
            onConfirm = onRecordIncomeFromTemplate
        )
    }

    if (showTemplateEditor) {
        RecurringTemplateEditorSheet(
            editingTemplate = editingTemplate,
            categories = uiState.expenseCategories,
            expenseTypes = uiState.expenseTypes,
            onDismiss = {
                showTemplateEditor = false
                editingTemplate = null
            },
            onSave = onSaveRecurringTemplate,
            onDelete = onDeleteRecurringTemplate
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("expenses_screen_list"),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Kartu ringkas "Pengeluaran bulan ini" (total + rincian per sumber dana)
            item(key = "expenses_month_source_card") {
                MonthSourceSummaryCard(
                    monthIso = uiState.selectedExpenseMonthIso,
                    totalAmount = summary.totalAmount,
                    sourceBreakdown = sourceBreakdown
                )
            }

            // 2. Satu baris filter (Bulan, Jenis, Sumber, Kategori) yang dapat digulir
            item(key = "expenses_filter_row") {
                ExpenseSingleRowFilters(
                    selectedMonthIso = uiState.selectedExpenseMonthIso,
                    availableMonths = availableMonths,
                    selectedTypeKey = uiState.expenseTypeFilter,
                    expenseTypes = uiState.expenseTypes,
                    selectedSourceId = uiState.expenseSourceFilterId,
                    sourceOptions = sourceOptions,
                    selectedCategoryId = uiState.expenseCategoryFilterId,
                    categories = uiState.expenseCategories,
                    onSelectMonth = onSelectMonth,
                    onSelectType = onExpenseTypeFilterChange,
                    onSelectSource = onExpenseSourceFilterChange,
                    onSelectCategory = onExpenseCategoryFilterChange
                )
            }

            // 2b. Baris cepat Template Rutin (dapat dilipat agar layar tetap lega)
            item(key = "expenses_recurring_templates") {
                RecurringTemplatesCard(
                    templates = uiState.recurringTemplates,
                    todayIso = todayIso,
                    onUseTemplate = { tpl ->
                        if (tpl.flowType == RecurringFlowType.INCOME) {
                            activeIncomeTemplate = tpl
                        } else {
                            editingRecord = null
                            prefillTemplate = tpl
                        }
                    },
                    onAddTemplateClick = {
                        editingTemplate = null
                        showTemplateEditor = true
                    },
                    onEditTemplateClick = { tpl ->
                        editingTemplate = tpl
                        showTemplateEditor = true
                    },
                    collapsible = true,
                    initiallyExpanded = false
                )
            }

            if (categoryBudgetStatuses.any { it.tone != CategoryLimitAlertTone.SAFE }) {
                item(key = "expenses_category_limit_warning") {
                    CategoryLimitEarlyWarningBanner(
                        statuses = categoryBudgetStatuses,
                        onOpenSettings = onOpenCategorySettings
                    )
                }
            }

            // 3. Daftar catatan pengeluaran per hari
            item(key = "expenses_day_list") {
                ExpenseList(
                    dayGroups = dayGroups,
                    categories = uiState.expenseCategories,
                    expenseTypes = uiState.expenseTypes,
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

            // 4. Pemantau batas pengeluaran per kategori
            item(key = "expenses_category_budget_monitor") {
                CategoryBudgetMonitorCard(
                    statuses = categoryBudgetStatuses,
                    onOpenSettings = onOpenCategorySettings
                )
            }

            // 5. Ringkasan kategori & informasi Jajan (tanpa kartu Laba & Arus Kas ganda)
            item(key = "expenses_detail_summary") {
                ExpenseSummary(
                    summary = summary,
                    netCashflow = null
                )
            }

            // Ruang kosong agar FAB tidak menimpa kartu terakhir
            item(key = "expenses_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        val fabBottomOffset = if (LocalFloatingNavBottomPadding.current > 24.dp) {
            FloatingBottomNavTotalHeight + 16.dp
        } else {
            16.dp
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingRecord = null
                showCreateSheet = true
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    text = "Pengeluaran",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomOffset)
                .testTag("add_expense_fab")
        )
    }
}

@Composable
private fun MonthSourceSummaryCard(
    monthIso: String,
    totalAmount: Long,
    sourceBreakdown: List<SourceBreakdownItem>
) {
    val sem = LocalSemanticColors.current

    SectionCard(modifier = Modifier.testTag("expenses_month_compact_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pengeluaran bulan ini",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AllocationEngine.formatIndonesianMonth(monthIso),
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            MoneyText(
                text = AllocationEngine.formatRupiah(totalAmount),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 20.sp
            )
        }

        if (sourceBreakdown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Rincian per sumber dana",
                style = MaterialTheme.typography.labelMedium,
                color = sem.mutedText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sourceBreakdown.forEach { src ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, sem.cardBorder.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = src.sourceName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            MoneyText(
                                text = AllocationEngine.formatRupiah(src.totalAmount),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseSingleRowFilters(
    selectedMonthIso: String,
    availableMonths: List<String>,
    selectedTypeKey: String?,
    expenseTypes: List<ExpenseTypeOption>,
    selectedSourceId: String?,
    sourceOptions: List<com.example.domain.model.ExpenseSourceOption>,
    selectedCategoryId: String?,
    categories: List<com.example.domain.model.ExpenseCategory>,
    onSelectMonth: (String) -> Unit,
    onSelectType: (String?) -> Unit,
    onSelectSource: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit
) {
    var showMonthMenu by remember { mutableStateOf(false) }
    var showTypeMenu by remember { mutableStateOf(false) }
    var showSourceMenu by remember { mutableStateOf(false) }
    var showCategoryMenu by remember { mutableStateOf(false) }

    val ensuredTypes = remember(expenseTypes) {
        DailyExpenseEngine.ensureRequiredExpenseTypes(expenseTypes)
    }
    val selectedTypeLabel = selectedTypeKey?.let { key ->
        ensuredTypes.find { it.key.equals(key, ignoreCase = true) }?.label
    }
    val selectedSourceLabel = sourceOptions.find { it.sourceId == selectedSourceId }?.sourceName ?: "Semua"
    val selectedCategoryLabel = categories.find { it.id == selectedCategoryId }?.nama ?: "Semua"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("expenses_single_filter_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Filter 1: Bulan
        Box {
            FilterChip(
                selected = true,
                onClick = { showMonthMenu = true },
                label = {
                    Text(
                        text = AllocationEngine.formatIndonesianMonth(selectedMonthIso),
                        maxLines = 1
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Pilih bulan",
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("expense_filter_month_chip")
            )
            DropdownMenu(
                expanded = showMonthMenu,
                onDismissRequest = { showMonthMenu = false }
            ) {
                availableMonths.forEach { monthIso ->
                    DropdownMenuItem(
                        text = { Text(AllocationEngine.formatIndonesianMonth(monthIso)) },
                        onClick = {
                            onSelectMonth(monthIso)
                            showMonthMenu = false
                        }
                    )
                }
            }
        }

        // Filter 2: Jenis
        Box {
            FilterChip(
                selected = selectedTypeLabel != null,
                onClick = { showTypeMenu = true },
                label = {
                    Text(
                        text = if (selectedTypeLabel == null) "Jenis: Semua" else "Jenis: $selectedTypeLabel",
                        maxLines = 1
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Filter jenis",
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("expense_filter_type_chip")
            )
            DropdownMenu(
                expanded = showTypeMenu,
                onDismissRequest = { showTypeMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Semua") },
                    onClick = {
                        onSelectType(null)
                        showTypeMenu = false
                    }
                )
                ensuredTypes.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.label) },
                        onClick = {
                            onSelectType(type.key)
                            showTypeMenu = false
                        }
                    )
                }
            }
        }

        // Filter 3: Sumber
        Box {
            FilterChip(
                selected = selectedSourceId != null,
                onClick = { showSourceMenu = true },
                label = {
                    Text(
                        text = if (selectedSourceId == null) "Sumber: Semua" else "Sumber: $selectedSourceLabel",
                        maxLines = 1
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Filter sumber dana",
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("expense_filter_source_chip")
            )
            DropdownMenu(
                expanded = showSourceMenu,
                onDismissRequest = { showSourceMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Semua") },
                    onClick = {
                        onSelectSource(null)
                        showSourceMenu = false
                    }
                )
                sourceOptions.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.sourceName) },
                        onClick = {
                            onSelectSource(option.sourceId)
                            showSourceMenu = false
                        }
                    )
                }
            }
        }

        // Filter 4: Kategori
        Box {
            FilterChip(
                selected = selectedCategoryId != null,
                onClick = { showCategoryMenu = true },
                label = {
                    Text(
                        text = if (selectedCategoryId == null) "Kategori: Semua" else "Kategori: $selectedCategoryLabel",
                        maxLines = 1
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Filter kategori",
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("expense_filter_category_chip")
            )
            DropdownMenu(
                expanded = showCategoryMenu,
                onDismissRequest = { showCategoryMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Semua") },
                    onClick = {
                        onSelectCategory(null)
                        showCategoryMenu = false
                    }
                )
                categories.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat.nama) },
                        onClick = {
                            onSelectCategory(cat.id)
                            showCategoryMenu = false
                        }
                    )
                }
            }
        }
    }
}
