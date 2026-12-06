package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.example.domain.ReminderEngine
import com.example.domain.model.DebtGroup
import com.example.domain.model.DebtPaymentCashOption
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderType
import com.example.ui.components.SectionCard
import com.example.ui.components.StatTile
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

private val debtTypes = listOf(ReminderType.HUTANG_SAYA, ReminderType.PIUTANG)

/**
 * Halaman Hutang & Piutang (dibuka dari Sidebar):
 * - Dua kartu ringkas: Total Hutang Saya (merah jika > 0, netral jika 0) dan Total Piutang (hijau jika > 0, netral jika 0).
 * - Kontrol segmen [Hutang Saya | Piutang].
 * - Daftar dikelompokkan: Terlambat, Mendatang, Lunas.
 * - Setiap item menampilkan nama orang, sisa, jatuh tempo, dan tombol "Catat Pembayaran".
 * - Tombol mengambang "+ Hutang/Piutang" membuka form yang hanya menawarkan Hutang Saya / Piutang.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsReceivablesScreen(
    uiState: AturDuitUiState,
    onSelectDebtType: (ReminderType) -> Unit,
    onSaveReminder: (
        editId: String?,
        jenis: ReminderType,
        judul: String,
        catatan: String,
        tanggalJatuhTempo: String,
        jam: String,
        prioritas: ReminderPriority,
        pengulangan: ReminderRecurrence,
        daftarPengingat: List<ReminderOffset>,
        namaOrang: String,
        nominalTotal: Long
    ) -> String?,
    onToggleStatus: (String) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onRecordPayment: (reminderId: String, amount: Long, dateIso: String, cashOption: DebtPaymentCashOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val reminders = uiState.reminders
    val activeType = if (uiState.selectedDebtType.isDebtOrReceivable) {
        uiState.selectedDebtType
    } else {
        ReminderType.HUTANG_SAYA
    }

    var showCreateFlow by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var deletingReminder by remember { mutableStateOf<ReminderItem?>(null) }
    var paymentTarget by remember { mutableStateOf<ReminderItem?>(null) }

    val totalHutang = remember(reminders) { ReminderEngine.totalHutangSaya(reminders) }
    val totalPiutang = remember(reminders) { ReminderEngine.totalPiutang(reminders) }

    val grouped = remember(reminders, activeType, uiState.reminderCheckNowMillis) {
        ReminderEngine.groupDebtsAndReceivables(
            reminders = reminders,
            type = activeType,
            nowMillis = uiState.reminderCheckNowMillis
        )
    }

    if (showCreateFlow || editingReminder != null) {
        ReminderFormDialog(
            editing = editingReminder,
            allowedTypes = debtTypes,
            defaultType = activeType,
            onDismiss = {
                showCreateFlow = false
                editingReminder = null
            },
            onSave = { jenis, judul, catatan, tanggal, jam, prioritas, pengulangan, offsets, namaOrang, nominal ->
                val err = onSaveReminder(
                    editingReminder?.id,
                    jenis,
                    judul,
                    catatan,
                    tanggal,
                    jam,
                    prioritas,
                    pengulangan,
                    offsets,
                    namaOrang,
                    nominal
                )
                if (err == null) {
                    showCreateFlow = false
                    editingReminder = null
                }
                err
            }
        )
    }

    deletingReminder?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingReminder = null },
            title = { Text("Hapus Catatan?") },
            text = { Text("Yakin ingin menghapus \"${target.judul}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        if (!uiState.isProcessingTransaction) {
                            onDeleteReminder(target.id)
                            deletingReminder = null
                        }
                    },
                    enabled = !uiState.isProcessingTransaction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_debt_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingReminder = null }) {
                    Text("Batal")
                }
            }
        )
    }

    paymentTarget?.let { target ->
        InstallmentPaymentDialog(
            reminder = target,
            positions = uiState.snapshot.positions,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, dateIso, cashOption ->
                onRecordPayment(target.id, amount, dateIso, cashOption)
                paymentTarget = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("debts_receivables_list"),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Dua kartu ringkas: Total Hutang Saya & Total Piutang
            item(key = "debts_summary_tiles") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Total Hutang Saya",
                        value = AllocationEngine.formatRupiah(totalHutang),
                        valueColor = if (totalHutang > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_total_hutang")
                    )
                    StatTile(
                        label = "Total Piutang",
                        value = AllocationEngine.formatRupiah(totalPiutang),
                        valueColor = if (totalPiutang > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("summary_total_piutang")
                    )
                }
            }

            // 2. Segmented control [Hutang Saya | Piutang]
            item(key = "debts_segmented_control") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debts_segmented_row")
                ) {
                    debtTypes.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = activeType == type,
                            onClick = { onSelectDebtType(type) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = debtTypes.size
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("debt_segment_${type.key}")
                        ) {
                            Text(
                                text = type.label,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (activeType == type) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            val totalShown = grouped.values.sumOf { it.size }
            if (totalShown == 0) {
                item(key = "debts_empty_state") {
                    SectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = "Belum ada catatan",
                                tint = sem.mutedText,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Belum ada catatan ${activeType.label.lowercase()}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tekan tombol \"+ Hutang/Piutang\" di kanan bawah untuk mencatat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                DebtGroup.entries.forEach { group ->
                    val list = grouped[group].orEmpty()
                    if (list.isNotEmpty()) {
                        val isOverdue = group == DebtGroup.TERLAMBAT
                        item(key = "debt_header_${group.name}") {
                            GroupSectionHeader(
                                title = group.label,
                                count = list.size,
                                isDanger = isOverdue
                            )
                        }
                        items(
                            items = list,
                            key = { it.id }
                        ) { item ->
                            ReminderItemCard(
                                item = item,
                                isOverdue = isOverdue,
                                isProcessing = uiState.isProcessingTransaction,
                                onToggleStatus = { onToggleStatus(item.id) },
                                onEdit = { editingReminder = item },
                                onDelete = { deletingReminder = item },
                                onRecordPayment = { paymentTarget = item }
                            )
                        }
                    }
                }
            }

            // Ruang kosong agar FAB tidak menimpa kartu terakhir
            item(key = "debts_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingReminder = null
                showCreateFlow = true
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    text = "Hutang/Piutang",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 16.dp)
                .testTag("add_debt_fab")
        )
    }
}
