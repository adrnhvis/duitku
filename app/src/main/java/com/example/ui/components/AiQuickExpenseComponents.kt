package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiExpenseDraftItem
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.BudgetPosition
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiDraftReviewCard(
    draft: AiExpenseDraftItem,
    categories: List<ExpenseCategory>,
    positions: List<BudgetPosition>,
    existingRecords: List<DailyExpenseRecord>,
    isProcessingTransaction: Boolean,
    onToggleSelected: () -> Unit,
    onEditClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onConfirmSingleClick: () -> Unit,
    modifier: Modifier = Modifier,
    expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
) {
    val sem = LocalSemanticColors.current
    val category = remember(categories, draft.kategoriId) {
        categories.find { it.id == draft.kategoriId }
    }
    val categoryName = category?.nama ?: "Lainnya"
    val cashSourceName = remember(draft.cashSourcePosId, positions) {
        if (draft.cashSourcePosId.isNullOrBlank()) {
            "Hanya Catat"
        } else {
            "Potong: ${DailyExpenseEngine.resolveSourceName(draft.cashSourcePosId, positions)}"
        }
    }
    val limitPreview = remember(category, existingRecords, draft.nominal, draft.tanggalIso, draft.isSaved) {
        if (draft.isSaved || category == null || !category.hasActiveLimit) {
            null
        } else {
            DailyExpenseEngine.previewCategoryLimitStatus(
                category = category,
                records = existingRecords,
                candidateAmount = draft.nominal,
                candidateDateIso = draft.tanggalIso
            )
        }
    }

    SectionCard(
        modifier = modifier.testTag("ai_draft_card_${draft.id}"),
        borderColor = when {
            draft.isSaved -> sem.successBorder
            draft.isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else -> sem.cardBorder
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = if (draft.isSaved) true else draft.isSelected,
                onCheckedChange = { if (!draft.isSaved) onToggleSelected() },
                enabled = !draft.isSaved && !isProcessingTransaction,
                modifier = Modifier.testTag("ai_draft_checkbox_${draft.id}")
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.nama,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                MoneyText(
                    text = AllocationEngine.formatRupiah(draft.nominal),
                    fontSize = 16.sp,
                    color = if (draft.isSaved) sem.success else MaterialTheme.colorScheme.primary
                )
            }
            if (draft.isSaved) {
                StatusPillBadge(text = "Tersimpan", isSuccess = true)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val resolvedType = remember(draft.effectiveTypeKey, expenseTypes) {
                DailyExpenseEngine.resolveExpenseType(draft.effectiveTypeKey, expenseTypes)
            }
            DraftMetaPill(
                label = resolvedType.label,
                highlighted = resolvedType.role == ExpenseTypeRole.BUSINESS
            )
            DraftMetaPill(label = categoryName)
            DraftMetaPill(label = AllocationEngine.formatFriendlyDate(draft.tanggalIso))
            DraftMetaPill(
                label = cashSourceName,
                highlighted = !draft.cashSourcePosId.isNullOrBlank()
            )
        }

        if (draft.catatan.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = draft.catatan,
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
        }

        if (limitPreview != null && limitPreview.tone != CategoryLimitAlertTone.SAFE) {
            Spacer(modifier = Modifier.height(10.dp))
            val isExceeded = limitPreview.tone == CategoryLimitAlertTone.EXCEEDED
            AlertBanner(
                tone = if (isExceeded) BannerTone.Danger else BannerTone.Warning
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isExceeded) {
                            "Melewati batas ${limitPreview.category.nama} (${limitPreview.progressPercent.roundToInt()}%)"
                        } else {
                            "Mendekati batas ${limitPreview.category.nama} (${limitPreview.progressPercent.roundToInt()}%)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (!draft.isSaved) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onEditClick,
                        enabled = !isProcessingTransaction,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_draft_edit_${draft.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ubah")
                    }
                    TextButton(
                        onClick = onRemoveClick,
                        enabled = !isProcessingTransaction,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_draft_remove_${draft.id}"),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = sem.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus", color = sem.mutedText)
                    }
                }

                Button(
                    onClick = onConfirmSingleClick,
                    enabled = !isProcessingTransaction,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_draft_save_${draft.id}"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DraftMetaPill(
    label: String,
    highlighted: Boolean = false
) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else sem.cardBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else sem.mutedText,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditAiDraftSheet(
    draft: AiExpenseDraftItem,
    categories: List<ExpenseCategory>,
    positions: List<BudgetPosition>,
    bufferBalance: Long,
    jajanBalance: Long,
    existingRecords: List<DailyExpenseRecord>,
    expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes(),
    onDismiss: () -> Unit,
    onSave: (
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggalIso: String,
        catatan: String,
        cashSourcePosId: String?,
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
    val sortedPositions = remember(positions) {
        positions.sortedBy { it.priority }
    }

    var nama by remember(draft.id) { mutableStateOf(draft.nama) }
    var nominalDigits by remember(draft.id) { mutableStateOf(draft.nominal.takeIf { it > 0L }?.toString() ?: "") }
    var selectedTypeKey by remember(draft.id) {
        val rawKey = draft.effectiveTypeKey
        val resolved = DailyExpenseEngine.resolveExpenseType(
            typeKey = if (rawKey == DailyExpenseEngine.TYPE_POS_KEY) DailyExpenseEngine.TYPE_PRIBADI_KEY else rawKey,
            expenseTypes = manualTypes
        )
        mutableStateOf(if (resolved.isSystemPos) DailyExpenseEngine.TYPE_PRIBADI_KEY else resolved.key)
    }
    val activeTypeOption = remember(selectedTypeKey, manualTypes) {
        manualTypes.find { it.key == selectedTypeKey }
            ?: manualTypes.firstOrNull()
            ?: DailyExpenseEngine.defaultExpenseTypes().first()
    }
    var selectedKategoriId by remember(draft.id, manualCategories) {
        mutableStateOf(
            if (manualCategories.any { it.id == draft.kategoriId }) {
                draft.kategoriId
            } else {
                DailyExpenseEngine.CAT_LAINNYA_ID
            }
        )
    }
    var selectedDateIso by remember(draft.id) { mutableStateOf(draft.tanggalIso) }
    var catatan by remember(draft.id) { mutableStateOf(draft.catatan) }
    var selectedCashSourceId by remember(draft.id) { mutableStateOf(draft.cashSourcePosId) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedCategory = remember(manualCategories, selectedKategoriId) {
        manualCategories.find { it.id == selectedKategoriId }
    }
    val parsedNominal = nominalDigits.toLongOrNull() ?: 0L
    val limitPreview = remember(selectedCategory, existingRecords, parsedNominal, selectedDateIso) {
        selectedCategory?.let {
            DailyExpenseEngine.previewCategoryLimitStatus(
                category = it,
                records = existingRecords,
                candidateAmount = parsedNominal,
                candidateDateIso = selectedDateIso
            )
        }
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
                    text = "Ubah Draf Pengeluaran",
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

            MoneyInput(
                valueDigits = nominalDigits,
                onValueDigitsChange = {
                    nominalDigits = it
                    errorMsg = null
                },
                label = "Nominal (Rp)",
                isLarge = true,
                imeAction = ImeAction.Next,
                modifier = Modifier.testTag("edit_ai_draft_nominal_input")
            )

            OutlinedTextField(
                value = nama,
                onValueChange = {
                    nama = it
                    errorMsg = null
                },
                label = { Text("Nama pengeluaran") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_ai_draft_name_input"),
                shape = MaterialTheme.shapes.small
            )

            Column {
                Text(
                    text = "Jenis Pengeluaran",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    manualTypes.forEach { type ->
                        FilterChip(
                            selected = activeTypeOption.key == type.key,
                            onClick = { selectedTypeKey = type.key },
                            label = { Text(type.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Column {
                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    manualCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedKategoriId == cat.id,
                            onClick = { selectedKategoriId = cat.id },
                            label = { Text(cat.nama) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            if (limitPreview != null && limitPreview.tone != CategoryLimitAlertTone.SAFE) {
                val isExceeded = limitPreview.tone == CategoryLimitAlertTone.EXCEEDED
                AlertBanner(tone = if (isExceeded) BannerTone.Danger else BannerTone.Warning) {
                    Text(
                        text = if (isExceeded) {
                            "Peringatan: kategori ${limitPreview.category.nama} melebihi batas (${AllocationEngine.formatRupiah(limitPreview.spentAmount)} / ${AllocationEngine.formatRupiah(limitPreview.limitAmount)})."
                        } else {
                            "Perhatian: kategori ${limitPreview.category.nama} mencapai ${limitPreview.progressPercent.roundToInt()}% batas."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column {
                Text(
                    text = "Tanggal",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, sem.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Pilih tanggal",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = AllocationEngine.formatIndonesianDate(selectedDateIso),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Dampak ke Saldo Pos (Opsional)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Default hanya mencatat pengeluaran tanpa memotong saldo pos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCashSourceId == null,
                        onClick = { selectedCashSourceId = null },
                        label = { Text("Hanya Catat") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCashSourceId == AllocationEngine.BUFFER_POS_ID,
                        onClick = { selectedCashSourceId = AllocationEngine.BUFFER_POS_ID },
                        label = {
                            Text("Penyangga (${AllocationEngine.formatRupiah(bufferBalance)})")
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCashSourceId == AllocationEngine.JAJAN_POS_ID,
                        onClick = { selectedCashSourceId = AllocationEngine.JAJAN_POS_ID },
                        label = {
                            Text("Jajan (${AllocationEngine.formatRupiah(jajanBalance)})")
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    sortedPositions.forEach { pos ->
                        FilterChip(
                            selected = selectedCashSourceId == pos.id,
                            onClick = { selectedCashSourceId = pos.id },
                            label = {
                                Text("${pos.name} (${AllocationEngine.formatRupiah(pos.balance)})")
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = catatan,
                onValueChange = { catatan = it },
                label = { Text("Catatan (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.danger,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val err = onSave(
                            nama,
                            parsedNominal,
                            activeTypeOption.legacyType,
                            selectedKategoriId,
                            selectedDateIso,
                            catatan,
                            selectedCashSourceId,
                            activeTypeOption.key
                        )
                        if (err != null) {
                            errorMsg = err
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("edit_ai_draft_save_button")
                ) {
                    Text("Simpan Draf", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
