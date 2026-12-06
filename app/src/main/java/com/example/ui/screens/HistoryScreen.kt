package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyHistoryEntry
import com.example.ui.components.CardHeaderRow
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.OutlineDeleteIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

@Composable
fun HistoryScreen(
    uiState: AturDuitUiState,
    onEditEntry: (id: String, newDateIso: String, newIncome: Long) -> Unit,
    onDeleteEntry: (id: String) -> Unit,
    onShowAllPeriods: () -> Unit = {},
    dateRangePicker: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val activeRange = uiState.activeReportDateRange
    val allHistory = uiState.snapshot.history
    val history = remember(allHistory, activeRange.startIso, activeRange.endIso) {
        AllocationEngine.filterHistoryByRange(allHistory, activeRange.startIso, activeRange.endIso)
    }
    val dayGroups = remember(history, uiState.snapshot.totalTarget) {
        AllocationEngine.groupHistoryByDate(history, uiState.snapshot.totalTarget)
    }
    var editingEntry by remember { mutableStateOf<DailyHistoryEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<DailyHistoryEntry?>(null) }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val extraBottom = maxOf(LocalFloatingNavBottomPadding.current + navBottom, imeBottom + 16.dp)

    editingEntry?.let { entry ->
        EditHistoryDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { newDate, newIncome ->
                onEditEntry(entry.id, newDate, newIncome)
                editingEntry = null
            }
        )
    }

    deletingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("Hapus Entri Riwayat?") },
            text = {
                Text(
                    "Catatan pendapatan ${AllocationEngine.formatRupiah(entry.income)} (${AllocationEngine.formatFriendlyDate(entry.dateIso)}, pukul ${AllocationEngine.formatTimeHm(entry.createdAtMillis)}) akan dihapus dan alokasi tanggal tersebut akan dihitung ulang."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!uiState.isProcessingTransaction) {
                            onDeleteEntry(entry.id)
                            deletingEntry = null
                        }
                    },
                    enabled = !uiState.isProcessingTransaction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_history_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) {
                    Text("Batal")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = extraBottom),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (dateRangePicker != null) {
            item(key = "history_date_range_picker") {
                dateRangePicker()
            }
        }

        item(key = "history_list_header") {
            CardHeaderRow(
                title = "Riwayat Pendapatan",
                trailing = {
                    Text(
                        text = "${dayGroups.size} tanggal • ${history.size} entri",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText,
                        modifier = Modifier.testTag("filtered_history_count")
                    )
                }
            )
        }

        if (history.isEmpty()) {
            item(key = "history_empty_state") {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = "Riwayat kosong",
                            tint = sem.mutedText,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val hasOtherEntries = allHistory.isNotEmpty()
                        Text(
                            text = if (hasOtherEntries) {
                                "Tidak ada catatan pada periode ini"
                            } else {
                                "Belum ada catatan pendapatan"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (hasOtherEntries) {
                                "Tidak ada pendapatan pada ${activeRange.displayLabel}. Pilih minggu/bulan lain atau lihat semua periode."
                            } else {
                                "Catat pendapatan di Beranda untuk melihat riwayat dan saldo pos."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText,
                            textAlign = TextAlign.Center
                        )
                        if (hasOtherEntries) {
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = onShowAllPeriods,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("history_show_all_periods_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text("Tampilkan Semua Periode", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = dayGroups,
                key = { it.dateIso }
            ) { group ->
                SectionCard(
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.testTag("history_day_card_${group.dateIso}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AllocationEngine.formatFriendlyDate(group.dateIso),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${group.entries.size} catatan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(
                                    text = AllocationEngine.formatRupiah(group.totalIncome),
                                    fontSize = 20.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusPillBadge(
                                    text = if (group.isEnough) "Cukup" else "Kurang",
                                    isSuccess = group.isEnough
                                )
                            }
                        }

                        if (!group.isEnough && group.totalShortage > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Kurang ${AllocationEngine.formatRupiah(group.totalShortage)} dari target ${AllocationEngine.formatRupiah(group.totalTarget)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.danger,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = sem.cardBorder.copy(alpha = 0.65f)
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        group.entries.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("history_card_${item.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    MoneyText(
                                        text = AllocationEngine.formatRupiah(item.income),
                                        fontSize = 16.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Dicatat ${AllocationEngine.formatTimeHm(item.createdAtMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.mutedText
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(
                                        onClick = { editingEntry = item },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("edit_history_${item.id}"),
                                        shape = MaterialTheme.shapes.small,
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Ubah", style = MaterialTheme.typography.labelLarge)
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    OutlineDeleteIconButton(
                                        contentDescription = "Hapus entri ${AllocationEngine.formatFriendlyDate(item.dateIso)}",
                                        onClick = { deletingEntry = item },
                                        modifier = Modifier.testTag("delete_history_${item.id}")
                                    )
                                }
                            }
                            if (idx < group.entries.lastIndex) {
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
    }
}

@Composable
private fun EditHistoryDialog(
    entry: DailyHistoryEntry,
    onDismiss: () -> Unit,
    onSave: (newDateIso: String, newIncome: Long) -> Unit
) {
    var dateIso by remember(entry.id) { mutableStateOf(entry.dateIso) }
    var incomeStr by remember(entry.id) { mutableStateOf(entry.income.toString()) }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Entri Riwayat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Tanggal",
                    style = MaterialTheme.typography.labelLarge
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AllocationEngine.formatFriendlyDate(dateIso),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Pilih tanggal",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                MoneyInput(
                    valueDigits = incomeStr,
                    onValueDigitsChange = {
                        incomeStr = it
                        errorMsg = null
                    },
                    label = "Pendapatan (Rp)",
                    isError = errorMsg != null,
                    supportingText = errorMsg,
                    modifier = Modifier.testTag("edit_history_income_input")
                )
            }
        },
        confirmButton = {
            var isSaving by remember(entry.id) { mutableStateOf(false) }
            Button(
                onClick = {
                    if (isSaving) return@Button
                    val amount = incomeStr.toLongOrNull()
                    if (amount == null || amount < 0L) {
                        errorMsg = "Nominal pendapatan tidak valid."
                    } else {
                        isSaving = true
                        onSave(dateIso, amount)
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("save_edited_history_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
