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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import com.example.ui.theme.LocalSemanticColors

@Composable
fun RecurringTemplatesCard(
    templates: List<RecurringTemplate>,
    todayIso: String,
    onUseTemplate: (RecurringTemplate) -> Unit,
    onAddTemplateClick: () -> Unit,
    onEditTemplateClick: (RecurringTemplate) -> Unit,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val sorted = remember(templates, todayIso) {
        RecurringAndCashCloseEngine.sortTemplates(templates, todayIso)
    }
    var expanded by remember(collapsible, initiallyExpanded) {
        mutableStateOf(!collapsible || initiallyExpanded)
    }
    val unusedCount = remember(sorted, todayIso) {
        sorted.count { !it.isUsedOn(todayIso) }
    }

    SectionCard(modifier = modifier.testTag("recurring_templates_card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (collapsible) {
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.Button) { expanded = !expanded }
                            .testTag("recurring_toggle_expand_button")
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Template Rutin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitleText = when {
                        collapsible && !expanded && sorted.isEmpty() ->
                            "Belum ada template • ketuk untuk buat"
                        collapsible && !expanded ->
                            "${sorted.size} template ($unusedCount belum dipakai hari ini)"
                        else ->
                            "Catat transaksi berulang 1 ketuk"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!collapsible || expanded) {
                    TextButton(
                        onClick = onAddTemplateClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("recurring_add_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tambah", fontWeight = FontWeight.Bold)
                    }
                }
                if (collapsible) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Lipat template rutin" else "Buka template rutin",
                            tint = sem.mutedText
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))

                if (sorted.isEmpty()) {
                    Surface(
                        onClick = onAddTemplateClick,
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, sem.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recurring_empty_cta")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Belum ada template (Listrik, Kuota, Stok Harian, Sewa). Ketuk untuk buat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Buat template rutin",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        sorted.forEach { tpl ->
                            RecurringTemplatePillCard(
                                template = tpl,
                                usedToday = tpl.isUsedOn(todayIso),
                                onUse = { onUseTemplate(tpl) },
                                onEdit = { onEditTemplateClick(tpl) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringTemplatePillCard(
    template: RecurringTemplate,
    usedToday: Boolean,
    onUse: () -> Unit,
    onEdit: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val isIncome = template.flowType == RecurringFlowType.INCOME

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (usedToday) {
            sem.successContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (usedToday) sem.successBorder else sem.cardBorder
        ),
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onUse)
            .testTag("recurring_template_item_${template.id}")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.padding(end = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (usedToday) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Sudah dipakai hari ini",
                            tint = sem.success,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MoneyText(
                        text = AllocationEngine.formatRupiah(template.defaultAmount),
                        color = if (isIncome) sem.success else MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "• ${template.flowType.label} • ${template.frequency.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("recurring_template_edit_${template.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Ubah template ${template.name}",
                    tint = sem.mutedText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringTemplateEditorSheet(
    editingTemplate: RecurringTemplate?,
    categories: List<ExpenseCategory>,
    expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes(),
    onDismiss: () -> Unit,
    onSave: (
        editId: String?,
        name: String,
        defaultAmount: Long,
        flowType: RecurringFlowType,
        expenseType: DailyExpenseType,
        kategoriId: String,
        frequency: RecurringFrequency,
        note: String,
        expenseTypeKey: String
    ) -> String?,
    onDelete: ((String) -> Unit)? = null
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val manualCategories = remember(categories) {
        DailyExpenseEngine.manualCategories(categories)
    }
    val manualTypes = remember(expenseTypes) {
        DailyExpenseEngine.manualExpenseTypes(expenseTypes)
    }
    val defaultCategoryId = remember(manualCategories) {
        manualCategories.firstOrNull()?.id ?: DailyExpenseEngine.CAT_LAINNYA_ID
    }

    var name by remember(editingTemplate?.id) { mutableStateOf(editingTemplate?.name.orEmpty()) }
    var amountDigits by remember(editingTemplate?.id) {
        mutableStateOf(editingTemplate?.defaultAmount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var flowType by remember(editingTemplate?.id) {
        mutableStateOf(editingTemplate?.flowType ?: RecurringFlowType.EXPENSE)
    }
    var selectedTypeKey by remember(editingTemplate?.id) {
        val rawKey = editingTemplate?.effectiveExpenseTypeKey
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
    var kategoriId by remember(editingTemplate?.id, manualCategories) {
        val candidate = editingTemplate?.kategoriId
        mutableStateOf(
            if (candidate != null && manualCategories.any { it.id == candidate }) {
                candidate
            } else {
                defaultCategoryId
            }
        )
    }
    var frequency by remember(editingTemplate?.id) {
        mutableStateOf(editingTemplate?.frequency ?: RecurringFrequency.DAILY)
    }
    var note by remember(editingTemplate?.id) { mutableStateOf(editingTemplate?.note.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm && editingTemplate != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Template?") },
            text = { Text("Template \"${editingTemplate.name}\" akan dihapus. Transaksi lama tidak ikut terhapus.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingTemplate.id)
                        onDismiss()
                    }
                ) {
                    Text("Hapus", color = sem.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingTemplate == null) "Buat Template Rutin" else "Edit Template Rutin",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (editingTemplate != null && onDelete != null) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("recurring_editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus template",
                            tint = sem.danger
                        )
                    }
                }
            }

            if (editingTemplate == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Contoh cepat:",
                        style = MaterialTheme.typography.labelMedium,
                        color = sem.mutedText
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurringAndCashCloseEngine.quickPresetSuggestions.forEach { (presetName, presetAmount, presetExpType) ->
                            AssistChip(
                                onClick = {
                                    name = presetName
                                    amountDigits = presetAmount.toString()
                                    flowType = RecurringFlowType.EXPENSE
                                    selectedTypeKey = presetExpType.key
                                    errorMsg = null
                                },
                                label = { Text(presetName) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Jenis Aliran: Pengeluaran vs Pemasukan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RecurringFlowType.entries.forEach { ft ->
                    val selected = flowType == ft
                    Surface(
                        onClick = { flowType = ft },
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else sem.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("recurring_flow_${ft.key}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = ft.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMsg = null
                },
                label = { Text("Nama transaksi rutin") },
                placeholder = { Text("Misal: Token Listrik, Kuota, Stok Harian") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recurring_editor_name_input"),
                shape = MaterialTheme.shapes.small
            )

            MoneyInput(
                valueDigits = amountDigits,
                onValueDigitsChange = {
                    amountDigits = it
                    errorMsg = null
                },
                label = "Nominal Bawaan (bisa diubah saat pakai)",
                isLarge = true,
                imeAction = ImeAction.Done,
                modifier = Modifier.testTag("recurring_editor_amount_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Frekuensi",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecurringFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("recurring_freq_${freq.key}")
                        )
                    }
                }
            }

            if (flowType == RecurringFlowType.EXPENSE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Jenis Pengeluaran",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        manualTypes.forEach { type ->
                            FilterChip(
                                selected = activeTypeOption.key == type.key,
                                onClick = { selectedTypeKey = type.key },
                                label = { Text(type.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("recurring_exp_type_${type.key}")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Kategori Pengeluaran",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        manualCategories.forEach { cat ->
                            FilterChip(
                                selected = kategoriId == cat.id,
                                onClick = { kategoriId = cat.id },
                                label = { Text(cat.nama) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Catatan bawaan (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            )

            errorMsg?.let { msg ->
                AlertBanner(tone = BannerTone.Danger) {
                    Text(text = msg, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val amt = amountDigits.toLongOrNull() ?: 0L
                        val err = onSave(
                            editingTemplate?.id,
                            name,
                            amt,
                            flowType,
                            activeTypeOption.legacyType,
                            kategoriId,
                            frequency,
                            note,
                            activeTypeOption.key
                        )
                        if (err == null) {
                            onDismiss()
                        } else {
                            errorMsg = err
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("recurring_editor_save_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Simpan Template", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UseIncomeTemplateSheet(
    template: RecurringTemplate,
    onDismiss: () -> Unit,
    onConfirm: (templateId: String, amount: Long, dateIso: String) -> String?
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountDigits by remember(template.id) {
        mutableStateOf(template.defaultAmount.takeIf { it > 0L }?.toString() ?: "")
    }
    var dateIso by remember(template.id) { mutableStateOf(AllocationEngine.todayIso()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = dateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                dateIso = it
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
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Catat Pemasukan Rutin",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${template.name} (${template.frequency.label}) • langsung dibagi ke pos",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )

            MoneyInput(
                valueDigits = amountDigits,
                onValueDigitsChange = {
                    amountDigits = it
                    errorMsg = null
                },
                label = "Nominal Pemasukan (Rp)",
                isLarge = true,
                imeAction = ImeAction.Done,
                modifier = Modifier.testTag("use_income_template_amount")
            )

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
                        text = AllocationEngine.formatFriendlyDate(dateIso),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ubah tanggal")
                }
            }

            errorMsg?.let { msg ->
                AlertBanner(tone = BannerTone.Danger) {
                    Text(text = msg, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val amt = amountDigits.toLongOrNull() ?: 0L
                        val err = onConfirm(template.id, amt, dateIso)
                        if (err == null) {
                            onDismiss()
                        } else {
                            errorMsg = err
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("use_income_template_confirm_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Simpan & Bagi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
