package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.ExpenseCategory
import com.example.ui.theme.LocalSemanticColors

/**
 * Komponen manajemen kategori pengeluaran (CRUD) di Pengaturan > Kategori Pengeluaran.
 * - Tambah, ubah nama, dan hapus kategori (validasi tidak boleh kosong atau kembar).
 * - Menghapus kategori yang sudah dipakai menampilkan dialog pemindahan catatan ("N catatan memakai kategori ini, pindahkan ke:") dengan default "Lainnya".
 * - Kategori "Lainnya" tidak dapat dihapus; kategori sistem "Pembayaran Pos" tidak bisa diubah atau dihapus.
 */
@Composable
fun CategoryManager(
    categories: List<ExpenseCategory>,
    dailyExpenses: List<DailyExpenseRecord>,
    onAddCategory: (String) -> String?,
    onRenameCategory: (categoryId: String, newName: String) -> String?,
    onDeleteCategory: (categoryId: String, reassignTargetCategoryId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var newCategoryName by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }

    var editingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var deletingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }

    editingCategory?.let { cat ->
        var editName by remember(cat.id) { mutableStateOf(cat.nama) }
        var editError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("Ubah Nama Kategori") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = {
                            editName = it
                            editError = null
                        },
                        label = { Text("Nama kategori") },
                        singleLine = true,
                        isError = editError != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_category_input")
                    )
                    editError?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.danger
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val err = onRenameCategory(cat.id, editName)
                        if (err != null) {
                            editError = err
                        } else {
                            editingCategory = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_rename_category_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text("Batal")
                }
            }
        )
    }

    deletingCategory?.let { cat ->
        val usedCount = remember(dailyExpenses, cat.id) {
            dailyExpenses.count { it.kategoriId == cat.id }
        }
        val targetChoices = remember(categories, cat.id) {
            DailyExpenseEngine.manualCategories(categories).filter { it.id != cat.id }
        }
        val defaultTarget = remember(targetChoices) {
            targetChoices.find { it.id == DailyExpenseEngine.CAT_LAINNYA_ID }?.id
                ?: targetChoices.firstOrNull()?.id
                ?: DailyExpenseEngine.CAT_LAINNYA_ID
        }
        var selectedTargetId by remember(cat.id) { mutableStateOf(defaultTarget) }

        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Hapus Kategori?") },
            text = {
                if (usedCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "$usedCount catatan memakai kategori ini, pindahkan ke:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        targetChoices.forEach { target ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { selectedTargetId = target.id }
                                    .padding(vertical = 4.dp)
                                    .testTag("reassign_target_${target.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedTargetId == target.id,
                                    onClick = { selectedTargetId = target.id }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = target.nama,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                } else {
                    Text("Hapus kategori \"${cat.nama}\"?")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(cat.id, selectedTargetId)
                        deletingCategory = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_category_button")
                ) {
                    Text(if (usedCount > 0) "Pindahkan & Hapus" else "Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) {
                    Text("Batal")
                }
            }
        )
    }

    SectionCard(modifier = modifier.testTag("category_manager_card")) {
        Text(
            text = "Kategori Pengeluaran",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Kelola kategori untuk catatan pengeluaran manual. Kategori sistem \"Pembayaran Pos\" bersifat otomatis dan terkunci.",
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText
        )
        Spacer(modifier = Modifier.height(12.dp))

        // Tambah kategori baru
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newCategoryName,
                onValueChange = {
                    newCategoryName = it
                    addError = null
                },
                label = { Text("Kategori baru") },
                placeholder = { Text("Mis: Parkir") },
                singleLine = true,
                isError = addError != null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_category_input")
            )
            Button(
                onClick = {
                    val err = onAddCategory(newCategoryName)
                    if (err != null) {
                        addError = err
                    } else {
                        newCategoryName = ""
                        addError = null
                    }
                },
                modifier = Modifier
                    .padding(top = 6.dp)
                    .heightIn(min = 48.dp)
                    .testTag("add_category_button"),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Tambah kategori",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tambah")
            }
        }

        addError?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = sem.danger,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

        categories.forEachIndexed { idx, cat ->
            val usedCount = dailyExpenses.count { it.kategoriId == cat.id }
            val canRename = DailyExpenseEngine.canRenameCategory(cat)
            val canDelete = DailyExpenseEngine.canDeleteCategory(cat)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("category_row_${cat.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cat.nama,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val meta = buildString {
                        if (cat.isSystemPos) {
                            append("Sistem otomatis • Terkunci")
                        } else if (cat.bawaan) {
                            append("Bawaan")
                        } else {
                            append("Buatan sendiri")
                        }
                        if (usedCount > 0) {
                            append(" • $usedCount catatan")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }

                if (canRename) {
                    IconButton(
                        onClick = { editingCategory = cat },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rename_category_${cat.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Ubah nama ${cat.nama}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Terkunci",
                        tint = sem.mutedText,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .size(18.dp)
                    )
                }

                if (canDelete) {
                    OutlineDeleteIconButton(
                        contentDescription = "Hapus ${cat.nama}",
                        onClick = { deletingCategory = cat },
                        modifier = Modifier.testTag("delete_category_${cat.id}")
                    )
                }
            }
            if (idx < categories.lastIndex) {
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.5f))
            }
        }
    }
}
