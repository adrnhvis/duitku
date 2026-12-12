package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.RecurringTemplate
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Komponen Bottom Sheet untuk mencatat atau mengubah Catatan Pengeluaran Harian.
 * Mendukung keypad nominal besar dengan pemisah ribuan otomatis, saran otomatis nama
 * beserta jenis/kategori/nominal terakhirnya, chip "Cepat" untuk nama yang sering dipakai,
 * pilihan jenis pengeluaran dinamis ("Pribadi" / "Jualan" / kustom), chip kategori manual, dan pemilih tanggal.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseSheet(
    editingRecord: DailyExpenseRecord?,
    categories: List<ExpenseCategory>,
    existingRecords: List<DailyExpenseRecord>,
    expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes(),
    bufferBalance: Long = 0L,
    jajanBalance: Long = 0L,
    prefillTemplate: RecurringTemplate? = null,
    onSaveExpenseType: ((editKey: String?, label: String, role: ExpenseTypeRole) -> String?)? = null,
    onDeleteExpenseType: ((typeKey: String, reassignTargetKey: String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String,
        sumberPosId: String?,
        jenisKey: String
    ) -> String?
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val manualCategories = remember(categories) {
        DailyExpenseEngine.manualCategories(categories)
    }
    val manualTypes = remember(expenseTypes) {
        DailyExpenseEngine.manualExpenseTypes(expenseTypes)
    }
    val categoryById = remember(categories) { categories.associateBy { it.id } }

    val defaultCategoryId = remember(manualCategories) {
        manualCategories.firstOrNull()?.id ?: DailyExpenseEngine.CAT_LAINNYA_ID
    }
    val keyToken = editingRecord?.id ?: prefillTemplate?.id

    var nominalDigits by remember(keyToken) {
        val initialAmount = editingRecord?.nominal ?: prefillTemplate?.defaultAmount
        mutableStateOf(initialAmount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var nama by remember(keyToken) {
        mutableStateOf(editingRecord?.nama ?: prefillTemplate?.name ?: "")
    }
    var selectedTypeKey by remember(keyToken) {
        val rawKey = editingRecord?.effectiveTypeKey ?: prefillTemplate?.effectiveExpenseTypeKey
        val resolved = DailyExpenseEngine.resolveExpenseType(
            typeKey = if (rawKey == DailyExpenseEngine.TYPE_POS_KEY) DailyExpenseEngine.TYPE_PRIBADI_KEY else rawKey,
            expenseTypes = manualTypes
        )
        mutableStateOf(if (resolved.isSystemPos) DailyExpenseEngine.TYPE_PRIBADI_KEY else resolved.key)
    }
    val activeTypeOption = remember(selectedTypeKey, manualTypes) {
        val candidate = manualTypes.find { it.key == selectedTypeKey }
            ?: manualTypes.firstOrNull()
            ?: DailyExpenseEngine.defaultExpenseTypes().first()
        if (candidate.key != selectedTypeKey) {
            selectedTypeKey = candidate.key
        }
        candidate
    }
    var selectedKategoriId by remember(keyToken, manualCategories) {
        val candidate = editingRecord?.kategoriId ?: prefillTemplate?.kategoriId
        mutableStateOf(
            if (candidate != null && manualCategories.any { it.id == candidate }) {
                candidate
            } else {
                defaultCategoryId
            }
        )
    }
    var selectedSourceId by remember(keyToken) {
        val initialSource = editingRecord?.sumberPosId?.takeIf { DailyExpenseEngine.isBalanceSource(it) }
        mutableStateOf(initialSource)
    }
    var selectedDateIso by remember(keyToken) {
        mutableStateOf(editingRecord?.tanggal ?: AllocationEngine.todayIso())
    }
    var catatan by remember(keyToken) {
        mutableStateOf(editingRecord?.catatan ?: prefillTemplate?.note ?: "")
    }
    var errorMsg by remember(keyToken) { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showManageTypesDialog by remember { mutableStateOf(false) }

    val frequentNames = remember(existingRecords) {
        DailyExpenseEngine.buildFrequentQuickNames(existingRecords)
    }
    val typingSuggestions = remember(existingRecords, nama) {
        if (editingRecord == null) {
            DailyExpenseEngine.buildNameSuggestions(existingRecords, nama)
        } else {
            emptyList()
        }
    }

    if (showManageTypesDialog && onSaveExpenseType != null && onDeleteExpenseType != null) {
        ExpenseTypeManagerDialog(
            expenseTypes = expenseTypes,
            dailyExpenses = existingRecords,
            onDismiss = { showManageTypesDialog = false },
            onSaveExpenseType = onSaveExpenseType,
            onDeleteExpenseType = { deletedKey, reassignKey ->
                onDeleteExpenseType(deletedKey, reassignKey)
                if (selectedTypeKey == deletedKey) {
                    selectedTypeKey = reassignKey
                }
            }
        )
    }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = selectedDateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                selectedDateIso = picked
                showDatePicker = false
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingRecord == null) "Catat Pengeluaran" else "Ubah Pengeluaran",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }

            // Nominal besar dengan keypad angka dan pemisah ribuan otomatis
            MoneyInput(
                valueDigits = nominalDigits,
                onValueDigitsChange = {
                    nominalDigits = it
                    errorMsg = null
                },
                label = "Nominal (Rp)",
                isLarge = true,
                imeAction = ImeAction.Next,
                modifier = Modifier.testTag("expense_sheet_nominal_input")
            )

            // Nama pengeluaran
            OutlinedTextField(
                value = nama,
                onValueChange = {
                    nama = it
                    errorMsg = null
                },
                label = { Text("Nama pengeluaran") },
                placeholder = { Text("Contoh: Nasi goreng, Es teh, Bensin") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_sheet_name_input"),
                shape = MaterialTheme.shapes.small
            )

            // Saran otomatis saat mengetik nama
            if (typingSuggestions.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, sem.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_sheet_suggestions_box")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        typingSuggestions.forEachIndexed { idx, suggestion ->
                            val catName = categoryById[suggestion.kategoriId]?.nama ?: "Lainnya"
                            val suggestionType = DailyExpenseEngine.resolveExpenseType(
                                typeKey = if (suggestion.effectiveTypeKey == DailyExpenseEngine.TYPE_POS_KEY) {
                                    DailyExpenseEngine.TYPE_PRIBADI_KEY
                                } else {
                                    suggestion.effectiveTypeKey
                                },
                                expenseTypes = manualTypes
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        nama = suggestion.nama
                                        selectedTypeKey = suggestionType.key
                                        if (manualCategories.any { it.id == suggestion.kategoriId }) {
                                            selectedKategoriId = suggestion.kategoriId
                                        }
                                        nominalDigits = suggestion.nominalTerakhir.toString()
                                        errorMsg = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("expense_suggestion_item_$idx"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = sem.mutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = suggestion.nama,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${suggestionType.label} • $catName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = sem.mutedText
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                MoneyText(
                                    text = AllocationEngine.formatRupiah(suggestion.nominalTerakhir),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp
                                )
                            }
                            if (idx < typingSuggestions.lastIndex) {
                                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }

            // Chip "Cepat" untuk nama yang sering dipakai
            if (editingRecord == null && frequentNames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Cepat",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        frequentNames.forEach { quick ->
                            val quickType = DailyExpenseEngine.resolveExpenseType(
                                typeKey = if (quick.effectiveTypeKey == DailyExpenseEngine.TYPE_POS_KEY) {
                                    DailyExpenseEngine.TYPE_PRIBADI_KEY
                                } else {
                                    quick.effectiveTypeKey
                                },
                                expenseTypes = manualTypes
                            )
                            AssistChip(
                                onClick = {
                                    nama = quick.nama
                                    selectedTypeKey = quickType.key
                                    if (manualCategories.any { it.id == quick.kategoriId }) {
                                        selectedKategoriId = quick.kategoriId
                                    }
                                    nominalDigits = quick.nominalTerakhir.toString()
                                    errorMsg = null
                                },
                                label = {
                                    Text(
                                        text = "${quick.nama} (${AllocationEngine.formatRupiah(quick.nominalTerakhir)})",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Pilihan Jenis Pengeluaran (mendukung edit label bawaan & tambah jenis kustom)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Jenis Pengeluaran",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (onSaveExpenseType != null && onDeleteExpenseType != null) {
                        TextButton(
                            onClick = { showManageTypesDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_sheet_manage_types_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit / Tambah", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (manualTypes.size <= 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        manualTypes.forEach { type ->
                            val isSelected = activeTypeOption.key == type.key
                            ExpenseTypeSelectCard(
                                type = type,
                                isSelected = isSelected,
                                onClick = { selectedTypeKey = type.key },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("expense_type_${type.key}")
                            )
                        }
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        manualTypes.forEach { type ->
                            val isSelected = activeTypeOption.key == type.key
                            ExpenseTypeSelectCard(
                                type = type,
                                isSelected = isSelected,
                                onClick = { selectedTypeKey = type.key },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("expense_type_${type.key}")
                            )
                        }
                    }
                }
            }

            // Pilihan Sumber Dana (Tanpa Potong Saldo / Dana Penyangga / Jajan)
            val effectiveBufferBalance = remember(bufferBalance, editingRecord) {
                DailyExpenseEngine.effectiveAvailableBalance(
                    sourceId = AllocationEngine.BUFFER_POS_ID,
                    bufferBalance = bufferBalance,
                    jajanBalance = jajanBalance,
                    previousRecord = editingRecord
                ) ?: bufferBalance
            }
            val effectiveJajanBalance = remember(jajanBalance, editingRecord) {
                DailyExpenseEngine.effectiveAvailableBalance(
                    sourceId = AllocationEngine.JAJAN_POS_ID,
                    bufferBalance = bufferBalance,
                    jajanBalance = jajanBalance,
                    previousRecord = editingRecord
                ) ?: jajanBalance
            }
            val candidateNominal = nominalDigits.toLongOrNull() ?: 0L
            val sourceValidationError = remember(
                selectedSourceId,
                candidateNominal,
                bufferBalance,
                jajanBalance,
                editingRecord
            ) {
                DailyExpenseEngine.validateFundingBalance(
                    sourceId = selectedSourceId,
                    nominal = candidateNominal,
                    bufferBalance = bufferBalance,
                    jajanBalance = jajanBalance,
                    previousRecord = editingRecord
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sumber Dana",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sourceChoices = listOf(
                        Triple(null, "Tanpa Potong Saldo", "Catat saja"),
                        Triple(
                            AllocationEngine.BUFFER_POS_ID,
                            "Dana Penyangga",
                            AllocationEngine.formatRupiah(effectiveBufferBalance)
                        ),
                        Triple(
                            AllocationEngine.JAJAN_POS_ID,
                            "Jajan",
                            AllocationEngine.formatRupiah(effectiveJajanBalance)
                        )
                    )
                    sourceChoices.forEach { (srcId, title, subLabel) ->
                        val isSelected = selectedSourceId == srcId
                        val tag = when (srcId) {
                            AllocationEngine.BUFFER_POS_ID -> "expense_source_buffer"
                            AllocationEngine.JAJAN_POS_ID -> "expense_source_jajan"
                            else -> "expense_source_manual"
                        }
                        Surface(
                            onClick = {
                                selectedSourceId = srcId
                                errorMsg = null
                            },
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    sem.cardBorder
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag(tag)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = subLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        sem.mutedText
                                    }
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = selectedSourceId != null) {
                    val activeAvailable = when (selectedSourceId) {
                        AllocationEngine.BUFFER_POS_ID -> effectiveBufferBalance
                        AllocationEngine.JAJAN_POS_ID -> effectiveJajanBalance
                        else -> 0L
                    }
                    val activeName = DailyExpenseEngine.resolveSourceName(selectedSourceId, emptyList())
                    val projected = activeAvailable - candidateNominal
                    val isInsufficient = sourceValidationError != null
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isInsufficient) {
                            sem.dangerContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isInsufficient) sem.dangerBorder else sem.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_source_balance_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Saldo $activeName: ${AllocationEngine.formatRupiah(activeAvailable)} → ${AllocationEngine.formatRupiah(projected)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isInsufficient) sem.onDangerContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = sourceValidationError
                                    ?: "Saldo $activeName akan otomatis berkurang saat disimpan.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isInsufficient) sem.danger else sem.mutedText
                            )
                        }
                    }
                }
            }

            // Kategori berupa chip (kategori sistem "Pembayaran Pos" tidak ikut ditampilkan)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    manualCategories.forEach { cat ->
                        val selected = selectedKategoriId == cat.id
                        FilterChip(
                            selected = selected,
                            onClick = { selectedKategoriId = cat.id },
                            label = { Text(cat.nama) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_category_chip_${cat.id}")
                        )
                    }
                }
            }

            val selectedCategoryObj = categoryById[selectedKategoriId]
            val limitPreview = remember(selectedCategoryObj, existingRecords, candidateNominal, selectedDateIso, editingRecord?.id) {
                if (selectedCategoryObj != null && selectedCategoryObj.hasActiveLimit) {
                    DailyExpenseEngine.previewCategoryLimitStatus(
                        category = selectedCategoryObj,
                        records = existingRecords,
                        candidateAmount = candidateNominal,
                        candidateDateIso = selectedDateIso,
                        editingRecordId = editingRecord?.id
                    )
                } else {
                    null
                }
            }
            if (limitPreview != null) {
                val (bg, border, fg) = when (limitPreview.tone) {
                    CategoryLimitAlertTone.EXCEEDED -> Triple(sem.dangerContainer, sem.dangerBorder, sem.onDangerContainer)
                    CategoryLimitAlertTone.WARNING -> Triple(sem.warningContainer, sem.warningBorder, sem.onWarningContainer)
                    CategoryLimitAlertTone.SAFE -> Triple(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        sem.cardBorder,
                        MaterialTheme.colorScheme.onSurface
                    )
                }
                val barColor = when (limitPreview.tone) {
                    CategoryLimitAlertTone.EXCEEDED -> sem.danger
                    CategoryLimitAlertTone.WARNING -> sem.warning
                    CategoryLimitAlertTone.SAFE -> MaterialTheme.colorScheme.primary
                }
                val statusMsg = when (limitPreview.tone) {
                    CategoryLimitAlertTone.EXCEEDED ->
                        "Melewati batas ${limitPreview.period.label.lowercase()} sebesar ${AllocationEngine.formatRupiah(abs(limitPreview.remainingAmount))}"
                    CategoryLimitAlertTone.WARNING ->
                        "Mendekati batas (${limitPreview.progressPercent.roundToInt()}%) • sisa ${AllocationEngine.formatRupiah(limitPreview.remainingAmount)}"
                    CategoryLimitAlertTone.SAFE ->
                        "Sisa batas ${limitPreview.period.label.lowercase()}: ${AllocationEngine.formatRupiah(limitPreview.remainingAmount)}"
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = bg,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_sheet_limit_preview")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (limitPreview.tone != CategoryLimitAlertTone.SAFE) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelMedium,
                                color = fg,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (limitPreview.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            strokeCap = StrokeCap.Round,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Text(
                            text = "${limitPreview.referenceLabel}: ${AllocationEngine.formatRupiah(limitPreview.spentAmount)} / ${AllocationEngine.formatRupiah(limitPreview.limitAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Tanggal default "Hari ini" + tautan "Ubah tanggal"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = sem.mutedText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AllocationEngine.formatFriendlyDate(selectedDateIso),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("expense_sheet_change_date_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Ubah tanggal", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Catatan opsional
            OutlinedTextField(
                value = catatan,
                onValueChange = { catatan = it },
                label = { Text("Catatan (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            )

            errorMsg?.let { msg ->
                AlertBanner(tone = BannerTone.Danger) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Button(
                onClick = {
                    val amount = nominalDigits.toLongOrNull() ?: 0L
                    val err = onSave(
                        editingRecord?.id,
                        nama,
                        amount,
                        activeTypeOption.legacyType,
                        selectedKategoriId,
                        selectedDateIso,
                        catatan,
                        selectedSourceId,
                        activeTypeOption.key
                    )
                    if (err != null) {
                        errorMsg = err
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("expense_sheet_save_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("Simpan", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ExpenseTypeSelectCard(
    type: ExpenseTypeOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                sem.cardBorder
            }
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = type.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
