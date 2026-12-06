package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.ExpenseCategory
import com.example.ui.theme.LocalSemanticColors
import java.util.Locale

/**
 * Komponen manajemen kategori pengeluaran (CRUD) bergaya daftar iOS Settings:
 * - Kategori manual/bawaan terurut abjad A–Z dengan label "Bawaan" kecil.
 * - Kategori sistem ("Pembayaran Pos") dipisah ke grup tersendiri "SISTEM (TERKUNCI)".
 * - Tombol hapus berupa ikon outline kecil, penghapusan selalu meminta konfirmasi
 *   serta pemindahan catatan jika kategori sudah dipakai.
 */
@Composable
fun CategoryManager(
    categories: List<ExpenseCategory>,
    dailyExpenses: List<DailyExpenseRecord>,
    onAddCategory: (String) -> String?,
    onRenameCategory: (categoryId: String, newName: String) -> String?,
    onUpdateCategoryLimit: (categoryId: String, limitAmount: Long?, limitPeriod: CategoryLimitPeriod) -> String?,
    onDeleteCategory: (categoryId: String, reassignTargetCategoryId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val idLocale = remember { Locale.forLanguageTag("id-ID") }

    var newCategoryName by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }

    var editingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var limitingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var deletingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }

    val sortedManualCategories = remember(categories) {
        categories
            .filter { !it.isSystemPos && it.id != DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }
            .sortedBy { it.nama.trim().lowercase(idLocale) }
    }
    val sortedSystemCategories = remember(categories) {
        categories
            .filter { it.isSystemPos || it.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }
            .sortedBy { it.nama.trim().lowercase(idLocale) }
    }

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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_rename_category_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingCategory = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    limitingCategory?.let { cat ->
        CategoryLimitDialog(
            category = cat,
            onDismiss = { limitingCategory = null },
            onSave = { amount, period ->
                val err = onUpdateCategoryLimit(cat.id, amount, period)
                if (err == null) {
                    limitingCategory = null
                }
                err
            }
        )
    }

    deletingCategory?.let { cat ->
        val usedCount = remember(dailyExpenses, cat.id) {
            dailyExpenses.count { it.kategoriId == cat.id }
        }
        val targetChoices = remember(sortedManualCategories, cat.id) {
            sortedManualCategories.filter { it.id != cat.id }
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
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                    Text("Yakin ingin menghapus kategori \"${cat.nama}\"?")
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_category_button")
                ) {
                    Text(if (usedCount > 0) "Pindahkan & Hapus" else "Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingCategory = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Grup 1: Tambah + Daftar Kategori (terurut abjad)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "KATEGORI PENGELUARAN",
                style = MaterialTheme.typography.labelLarge,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            SectionCard(modifier = Modifier.testTag("category_manager_card")) {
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

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

                sortedManualCategories.forEachIndexed { idx, cat ->
                    val usedCount = dailyExpenses.count { it.kategoriId == cat.id }
                    val canRename = DailyExpenseEngine.canRenameCategory(cat)
                    val canDelete = DailyExpenseEngine.canDeleteCategory(cat)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(vertical = 6.dp)
                            .testTag("category_row_${cat.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = cat.nama,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (cat.bawaan) {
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
                            val limitSummary = if (cat.hasActiveLimit && cat.limitAmount != null) {
                                "Batas: ${AllocationEngine.formatRupiah(cat.limitAmount)}/${if (cat.limitPeriod == CategoryLimitPeriod.DAILY) "hari" else "bulan"}"
                            } else {
                                null
                            }
                            if (usedCount > 0 || !cat.bawaan || limitSummary != null) {
                                val sub = buildString {
                                    if (!cat.bawaan) append("Buatan sendiri")
                                    if (usedCount > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("$usedCount catatan")
                                    }
                                    if (limitSummary != null) {
                                        if (isNotEmpty()) append(" • ")
                                        append(limitSummary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (limitSummary != null) MaterialTheme.colorScheme.primary else sem.mutedText,
                                    fontWeight = if (limitSummary != null) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }

                        IconButton(
                            onClick = { limitingCategory = cat },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("limit_category_${cat.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Atur batas ${cat.nama}",
                                tint = if (cat.hasActiveLimit) MaterialTheme.colorScheme.primary else sem.mutedText,
                                modifier = Modifier.size(18.dp)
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
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (canDelete) {
                            OutlineDeleteIconButton(
                                contentDescription = "Hapus ${cat.nama}",
                                onClick = { deletingCategory = cat },
                                modifier = Modifier.testTag("delete_category_${cat.id}")
                            )
                        }
                    }
                    if (idx < sortedManualCategories.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                    }
                }
            }
        }

        // Grup 2: Kategori Sistem (terkunci) terpisah
        if (sortedSystemCategories.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SISTEM (TERKUNCI)",
                    style = MaterialTheme.typography.labelLarge,
                    color = sem.mutedText,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("category_system_group_header")
                )
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("category_system_group_card")
                ) {
                    sortedSystemCategories.forEachIndexed { idx, cat ->
                        val usedCount = dailyExpenses.count { it.kategoriId == cat.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 4.dp)
                                .testTag("category_row_${cat.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.nama,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (usedCount > 0) {
                                        "Otomatis saat Catat Pemakaian • $usedCount catatan"
                                    } else {
                                        "Otomatis saat Catat Pemakaian"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Kategori sistem terkunci",
                                tint = sem.mutedText,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp)
                                    .size(18.dp)
                            )
                        }
                        if (idx < sortedSystemCategories.lastIndex) {
                            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryLimitDialog(
    category: ExpenseCategory,
    onDismiss: () -> Unit,
    onSave: (limitAmount: Long?, limitPeriod: CategoryLimitPeriod) -> String?
) {
    val sem = LocalSemanticColors.current
    var selectedPeriod by remember(category.id) {
        mutableStateOf(
            if (category.hasActiveLimit) category.limitPeriod else CategoryLimitPeriod.DAILY
        )
    }
    var amountDigits by remember(category.id) {
        mutableStateOf(category.limitAmount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val presets = remember(selectedPeriod) {
        when (selectedPeriod) {
            CategoryLimitPeriod.DAILY -> listOf(
                "25rb" to 25_000L,
                "50rb" to 50_000L,
                "100rb" to 100_000L
            )
            CategoryLimitPeriod.MONTHLY -> listOf(
                "300rb" to 300_000L,
                "500rb" to 500_000L,
                "1jt" to 1_000_000L
            )
            CategoryLimitPeriod.NONE -> emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batas: ${category.nama}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Pilih periode batas pengeluaran",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CategoryLimitPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = {
                                selectedPeriod = period
                                errorMsg = null
                            },
                            label = { Text(period.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("limit_period_${period.key}")
                        )
                    }
                }

                if (selectedPeriod != CategoryLimitPeriod.NONE) {
                    MoneyInput(
                        valueDigits = amountDigits,
                        onValueDigitsChange = {
                            amountDigits = it
                            errorMsg = null
                        },
                        label = if (selectedPeriod == CategoryLimitPeriod.DAILY) {
                            "Batas per hari (Rp)"
                        } else {
                            "Batas per bulan (Rp)"
                        },
                        isError = errorMsg != null,
                        supportingText = errorMsg,
                        modifier = Modifier.testTag("category_limit_amount_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (label, amount) ->
                            FilterChip(
                                selected = amountDigits == amount.toString(),
                                onClick = {
                                    amountDigits = amount.toString()
                                    errorMsg = null
                                },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text(
                        text = "Peringatan dini tampil otomatis saat pemakaian mencapai 80% dan 100%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                } else {
                    Text(
                        text = "Kategori ini tidak akan dibatasi atau memunculkan peringatan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = if (selectedPeriod == CategoryLimitPeriod.NONE) {
                        null
                    } else {
                        amountDigits.toLongOrNull()
                    }
                    val err = onSave(amount, selectedPeriod)
                    if (err != null) {
                        errorMsg = err
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_category_limit_button")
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
