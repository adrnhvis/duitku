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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.ui.theme.LocalSemanticColors

@Composable
fun ExpenseTypeManagerSection(
    expenseTypes: List<ExpenseTypeOption>,
    dailyExpenses: List<DailyExpenseRecord>,
    onSaveExpenseType: (editKey: String?, label: String, role: ExpenseTypeRole) -> String?,
    onDeleteExpenseType: (typeKey: String, reassignTargetKey: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val ensured = remember(expenseTypes) { DailyExpenseEngine.ensureRequiredExpenseTypes(expenseTypes) }
    val manualTypes = remember(ensured) { ensured.filter { !it.isSystemPos } }
    val systemTypes = remember(ensured) { ensured.filter { it.isSystemPos } }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingType by remember { mutableStateOf<ExpenseTypeOption?>(null) }
    var deletingType by remember { mutableStateOf<ExpenseTypeOption?>(null) }

    if (showCreateDialog || editingType != null) {
        ExpenseTypeEditorDialog(
            editingType = editingType,
            onDismiss = {
                showCreateDialog = false
                editingType = null
            },
            onSave = { editKey, label, role ->
                val err = onSaveExpenseType(editKey, label, role)
                if (err == null) {
                    showCreateDialog = false
                    editingType = null
                }
                err
            }
        )
    }

    deletingType?.let { target ->
        DeleteExpenseTypeDialog(
            target = target,
            allTypes = manualTypes,
            dailyExpenses = dailyExpenses,
            onDismiss = { deletingType = null },
            onConfirmDelete = { reassignKey ->
                onDeleteExpenseType(target.key, reassignKey)
                deletingType = null
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "JENIS PENGELUARAN",
            style = MaterialTheme.typography.labelLarge,
            color = sem.mutedText,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        SectionCard(modifier = Modifier.testTag("expense_type_manager_card")) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kelola Jenis Pengeluaran",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ubah label bawaan atau tambah jenis baru.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_expense_type_button"),
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Tambah jenis pengeluaran",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tambah")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

            manualTypes.forEachIndexed { idx, type ->
                val usedCount = dailyExpenses.count { it.effectiveTypeKey == type.key }
                ExpenseTypeManagerRow(
                    type = type,
                    usedCount = usedCount,
                    onEdit = { editingType = type },
                    onDelete = if (DailyExpenseEngine.canDeleteExpenseType(type)) {
                        { deletingType = type }
                    } else {
                        null
                    }
                )
                if (idx < manualTypes.lastIndex || systemTypes.isNotEmpty()) {
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                }
            }

            systemTypes.forEach { sysType ->
                val usedCount = dailyExpenses.count { it.effectiveTypeKey == sysType.key }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(vertical = 6.dp)
                        .testTag("expense_type_row_${sysType.key}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sysType.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (usedCount > 0) {
                                "Sistem (terkunci) • $usedCount catatan"
                            } else {
                                "Sistem (terkunci) • otomatis dari saldo Pos"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Jenis sistem terkunci",
                        tint = sem.mutedText,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ExpenseTypeManagerDialog(
    expenseTypes: List<ExpenseTypeOption>,
    dailyExpenses: List<DailyExpenseRecord>,
    onDismiss: () -> Unit,
    onSaveExpenseType: (editKey: String?, label: String, role: ExpenseTypeRole) -> String?,
    onDeleteExpenseType: (typeKey: String, reassignTargetKey: String) -> Unit
) {
    val sem = LocalSemanticColors.current
    val manualTypes = remember(expenseTypes) {
        DailyExpenseEngine.manualExpenseTypes(expenseTypes)
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingType by remember { mutableStateOf<ExpenseTypeOption?>(null) }
    var deletingType by remember { mutableStateOf<ExpenseTypeOption?>(null) }

    if (showCreateDialog || editingType != null) {
        ExpenseTypeEditorDialog(
            editingType = editingType,
            onDismiss = {
                showCreateDialog = false
                editingType = null
            },
            onSave = { editKey, label, role ->
                val err = onSaveExpenseType(editKey, label, role)
                if (err == null) {
                    showCreateDialog = false
                    editingType = null
                }
                err
            }
        )
    }

    deletingType?.let { target ->
        DeleteExpenseTypeDialog(
            target = target,
            allTypes = manualTypes,
            dailyExpenses = dailyExpenses,
            onDismiss = { deletingType = null },
            onConfirmDelete = { reassignKey ->
                onDeleteExpenseType(target.key, reassignKey)
                deletingType = null
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kelola Jenis Pengeluaran") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Anda bisa mengubah nama jenis bawaan atau menambah jenis baru sesuai kebutuhan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
                manualTypes.forEachIndexed { idx, type ->
                    val usedCount = dailyExpenses.count { it.effectiveTypeKey == type.key }
                    ExpenseTypeManagerRow(
                        type = type,
                        usedCount = usedCount,
                        onEdit = { editingType = type },
                        onDelete = if (DailyExpenseEngine.canDeleteExpenseType(type)) {
                            { deletingType = type }
                        } else {
                            null
                        }
                    )
                    if (idx < manualTypes.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.5f))
                    }
                }
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("dialog_add_expense_type_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Jenis Baru")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("close_expense_type_manager_dialog")
            ) {
                Text("Selesai")
            }
        }
    )
}

@Composable
private fun ExpenseTypeManagerRow(
    type: ExpenseTypeOption,
    usedCount: Int,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp)
            .testTag("expense_type_row_${type.key}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = type.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (type.isDefault) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, sem.cardBorder)
                    ) {
                        Text(
                            text = "Bawaan",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = sem.mutedText,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            val roleText = type.role.label
            val sub = if (usedCount > 0) "$roleText • $usedCount catatan" else roleText
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
        }

        IconButton(
            onClick = onEdit,
            modifier = Modifier
                .size(48.dp)
                .testTag("edit_expense_type_${type.key}")
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Ubah ${type.label}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }

        if (onDelete != null) {
            OutlineDeleteIconButton(
                contentDescription = "Hapus ${type.label}",
                onClick = onDelete,
                modifier = Modifier.testTag("delete_expense_type_${type.key}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseTypeEditorDialog(
    editingType: ExpenseTypeOption?,
    onDismiss: () -> Unit,
    onSave: (editKey: String?, label: String, role: ExpenseTypeRole) -> String?
) {
    val sem = LocalSemanticColors.current
    val canChangeRole = editingType == null || DailyExpenseEngine.canChangeExpenseTypeRole(editingType)
    var label by remember(editingType?.key) { mutableStateOf(editingType?.label.orEmpty()) }
    var selectedRole by remember(editingType?.key) {
        mutableStateOf(
            editingType?.role?.takeIf { it != ExpenseTypeRole.SYSTEM_POS } ?: ExpenseTypeRole.PERSONAL
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (editingType == null) "Tambah Jenis Pengeluaran" else "Ubah Jenis Pengeluaran")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        errorMsg = null
                    },
                    label = { Text("Nama jenis pengeluaran") },
                    placeholder = { Text("Contoh: Keluarga, Toko, Operasional") },
                    singleLine = true,
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_type_label_input")
                )

                Text(
                    text = "Kelompok Perhitungan Laporan",
                    style = MaterialTheme.typography.labelLarge
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(ExpenseTypeRole.PERSONAL, ExpenseTypeRole.BUSINESS).forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            enabled = canChangeRole,
                            onClick = {
                                if (canChangeRole) {
                                    selectedRole = role
                                    errorMsg = null
                                }
                            },
                            label = { Text(role.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_type_role_${role.key}")
                        )
                    }
                }

                Text(
                    text = if (canChangeRole) {
                        "Pilih apakah jenis ini dihitung sebagai pengeluaran pribadi atau modal/usaha."
                    } else {
                        "Kelompok perhitungan jenis bawaan dikunci agar laporan tetap konsisten."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.danger,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onSave(editingType?.key, label, selectedRole)
                    if (err != null) {
                        errorMsg = err
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_save_expense_type_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun DeleteExpenseTypeDialog(
    target: ExpenseTypeOption,
    allTypes: List<ExpenseTypeOption>,
    dailyExpenses: List<DailyExpenseRecord>,
    onDismiss: () -> Unit,
    onConfirmDelete: (reassignTargetKey: String) -> Unit
) {
    val sem = LocalSemanticColors.current
    val usedCount = remember(dailyExpenses, target.key) {
        dailyExpenses.count { it.effectiveTypeKey == target.key }
    }
    val targetChoices = remember(allTypes, target.key) {
        allTypes.filter { it.key != target.key && !it.isSystemPos }
    }
    val defaultTargetKey = remember(targetChoices) {
        targetChoices.find { it.key == DailyExpenseEngine.TYPE_PRIBADI_KEY }?.key
            ?: targetChoices.firstOrNull()?.key
            ?: DailyExpenseEngine.TYPE_PRIBADI_KEY
    }
    var selectedTargetKey by remember(target.key) { mutableStateOf(defaultTargetKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Jenis Pengeluaran?") },
        text = {
            if (usedCount > 0) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$usedCount catatan memakai jenis \"${target.label}\", pindahkan ke:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    targetChoices.forEach { choice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { selectedTargetKey = choice.key }
                                .padding(vertical = 4.dp)
                                .testTag("reassign_expense_type_${choice.key}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedTargetKey == choice.key,
                                onClick = { selectedTargetKey = choice.key }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = choice.label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                Text("Yakin ingin menghapus jenis \"${target.label}\"?")
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(selectedTargetKey) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = sem.danger,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_delete_expense_type_button")
            ) {
                Text(if (usedCount > 0) "Pindahkan & Hapus" else "Hapus")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}
