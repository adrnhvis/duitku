package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseDayGroup
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.ui.theme.LocalSemanticColors

/**
 * Komponen daftar Catatan Pengeluaran Harian yang dikelompokkan per hari (terbaru di atas).
 * Setiap hari menampilkan total pengeluarannya, dan setiap item menampilkan nama, kategori,
 * lencana jenis ("Pribadi" / "Jualan" / "Dari Pos" atau kustom), nominal, serta menu titik tiga (Ubah / Hapus).
 * Catatan berjenis "pos" terkunci (tidak bisa diubah) dan menampilkan konfirmasi khusus saat dihapus.
 */
@Composable
fun ExpenseList(
    dayGroups: List<DailyExpenseDayGroup>,
    categories: List<ExpenseCategory>,
    onEditRecord: (DailyExpenseRecord) -> Unit,
    onDeleteRecord: (DailyExpenseRecord) -> Unit,
    modifier: Modifier = Modifier,
    expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
) {
    val sem = LocalSemanticColors.current
    val categoryNameById = remember(categories) {
        categories.associate { it.id to it.nama }
    }
    var pendingDelete by remember { mutableStateOf<DailyExpenseRecord?>(null) }

    pendingDelete?.let { record ->
        val isFromPos = record.jenis == DailyExpenseType.POS
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Catatan?") },
            text = {
                val balanceSourceName = if (!isFromPos && DailyExpenseEngine.isBalanceSource(record.sumberPosId)) {
                    DailyExpenseEngine.resolveSourceName(record.sumberPosId, emptyList())
                } else {
                    null
                }
                Text(
                    when {
                        isFromPos -> "Ini hanya menghapus catatan. Saldo pos tidak berubah."
                        balanceSourceName != null ->
                            "Hapus catatan \"${record.nama}\" sebesar ${AllocationEngine.formatRupiah(record.nominal)} dan kembalikan ke saldo $balanceSourceName?"
                        else ->
                            "Hapus catatan \"${record.nama}\" sebesar ${AllocationEngine.formatRupiah(record.nominal)}?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRecord(record)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_daily_expense_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (dayGroups.isEmpty()) {
        SectionCard(modifier = modifier.testTag("expense_list_empty")) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                    contentDescription = "Belum ada catatan pengeluaran",
                    tint = sem.mutedText,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Belum ada catatan pengeluaran",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tekan tombol \"+ Pengeluaran\" untuk mencatat pengeluaran harianmu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        dayGroups.forEach { group ->
            SectionCard(
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.testTag("expense_day_group_${group.tanggal}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AllocationEngine.formatFriendlyDate(group.tanggal),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${group.items.size} catatan",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(group.totalHari),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp
                    )
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = sem.cardBorder.copy(alpha = 0.65f)
                )

                group.items.forEachIndexed { idx, item ->
                    ExpenseListItemRow(
                        record = item,
                        categoryName = categoryNameById[item.kategoriId] ?: "Lainnya",
                        expenseTypes = expenseTypes,
                        onEdit = { onEditRecord(item) },
                        onDelete = { pendingDelete = item }
                    )
                    if (idx < group.items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = sem.cardBorder.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseListItemRow(
    record: DailyExpenseRecord,
    categoryName: String,
    expenseTypes: List<ExpenseTypeOption>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val isFromPos = record.jenis == DailyExpenseType.POS
    val resolvedType = remember(record.effectiveTypeKey, expenseTypes) {
        DailyExpenseEngine.resolveExpenseType(record.effectiveTypeKey, expenseTypes)
    }
    var menuExpanded by remember(record.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 11.dp, bottom = 11.dp)
            .testTag("daily_expense_item_${record.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.nama,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpenseTypeBadge(type = resolvedType)
                if (!isFromPos && DailyExpenseEngine.isBalanceSource(record.sumberPosId)) {
                    val srcShort = if (record.sumberPosId == AllocationEngine.BUFFER_POS_ID) {
                        "Penyangga"
                    } else {
                        "Jajan"
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = srcShort,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = categoryName,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            if (record.catatan.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = record.catatan,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        MoneyText(
            text = AllocationEngine.formatRupiah(record.nominal),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp
        )

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("daily_expense_menu_${record.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Opsi ${record.nama}",
                    tint = sem.mutedText
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                if (!isFromPos) {
                    DropdownMenuItem(
                        text = { Text("Ubah") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                        modifier = Modifier.testTag("edit_daily_expense_${record.id}")
                    )
                } else {
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = sem.mutedText
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terkunci (Dari Pos)", color = sem.mutedText)
                            }
                        },
                        enabled = false,
                        onClick = {}
                    )
                }
                DropdownMenuItem(
                    text = { Text("Hapus") },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("delete_daily_expense_${record.id}")
                )
            }
        }
    }
}

@Composable
private fun ExpenseTypeBadge(type: ExpenseTypeOption) {
    val sem = LocalSemanticColors.current
    val (bg, border, fg) = when {
        type.isSystemPos || type.role == ExpenseTypeRole.SYSTEM_POS -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        type.role == ExpenseTypeRole.BUSINESS -> Triple(
            sem.warningContainer,
            sem.warningBorder,
            sem.onWarningContainer
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            sem.cardBorder,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(0.5.dp, border.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (type.isSystemPos) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = type.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
