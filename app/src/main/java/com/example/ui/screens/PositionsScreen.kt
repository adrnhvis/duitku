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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.BudgetPosition
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState
import java.util.Locale
import kotlin.math.floor

private data class SpendModalTarget(
    val id: String,
    val title: String,
    val available: Long
)

/**
 * Halaman Pos: menggabungkan saldo terkumpul per pos (Catat Pemakaian)
 * dan pengelolaan Pos Harian (tambah, ubah, hapus lewat menu titik tiga).
 */
@Composable
fun PositionsScreen(
    uiState: AturDuitUiState,
    onSpendConfirm: (posId: String, amount: Long, dateIso: String, note: String) -> Unit,
    onSavePosition: (editId: String?, name: String, percent: Double, priority: Int) -> String?,
    onDeletePosition: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val breakdown = uiState.breakdown

    var spendTarget by remember { mutableStateOf<SpendModalTarget?>(null) }
    var showPosModal by remember { mutableStateOf(false) }
    var editingPosition by remember { mutableStateOf<BudgetPosition?>(null) }
    var deletingPosition by remember { mutableStateOf<BudgetPosition?>(null) }

    spendTarget?.let { target ->
        SpendDialog(
            target = target,
            onDismiss = { spendTarget = null },
            onConfirm = { amount, dateIso, note ->
                onSpendConfirm(target.id, amount, dateIso, note)
                spendTarget = null
            }
        )
    }

    if (showPosModal) {
        PositionEditDialog(
            editing = editingPosition,
            defaultPriority = uiState.snapshot.positions.size + 1,
            totalTarget = uiState.snapshot.totalTarget,
            onDismiss = {
                showPosModal = false
                editingPosition = null
            },
            onSave = { name, percent, priority ->
                val error = onSavePosition(editingPosition?.id, name, percent, priority)
                if (error == null) {
                    showPosModal = false
                    editingPosition = null
                }
                error
            }
        )
    }

    deletingPosition?.let { pos ->
        AlertDialog(
            onDismissRequest = { deletingPosition = null },
            title = { Text("Hapus Pos?") },
            text = {
                Text("Hapus pos \"${pos.name}\"? Persentase yang kosong akan otomatis menjadi Jajan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePosition(pos.id)
                        deletingPosition = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_pos_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPosition = null }) {
                    Text("Batal")
                }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "positions_percent_banner") {
                when {
                    breakdown.totalPercent > 100.01 -> {
                        AlertBanner(tone = BannerTone.Danger) {
                            Text(
                                text = "Total pos harian melebihi 100% (${AllocationEngine.formatPercent(breakdown.totalPercent)}). Harap sesuaikan.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    breakdown.totalPercent < 99.99 -> {
                        AlertBanner(tone = BannerTone.Success) {
                            Text(
                                text = "Sisa ${AllocationEngine.formatRupiah(breakdown.jajanTarget)} per hari masuk ke Jajan",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    else -> {
                        AlertBanner(tone = BannerTone.Success) {
                            Text(
                                text = "Seluruh target harian sudah dibagi ke pos",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            items(
                items = breakdown.items,
                key = { it.position.id }
            ) { item ->
                val pos = item.position
                var menuExpanded by remember(pos.id) { mutableStateOf(false) }

                SectionCard(modifier = Modifier.testTag("balance_card_${pos.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prioritas ${pos.priority}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = pos.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pos_more_menu_${pos.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Opsi ${pos.name}",
                                    tint = sem.mutedText
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Ubah", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        menuExpanded = false
                                        editingPosition = pos
                                        showPosModal = true
                                    },
                                    modifier = Modifier.testTag("edit_pos_${pos.id}")
                                )
                                DropdownMenuItem(
                                    text = { Text("Hapus", style = MaterialTheme.typography.bodyMedium) },
                                    enabled = uiState.snapshot.positions.size > 1,
                                    onClick = {
                                        menuExpanded = false
                                        deletingPosition = pos
                                    },
                                    modifier = Modifier.testTag("delete_pos_${pos.id}")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    MoneyText(
                        text = AllocationEngine.formatRupiah(pos.balance),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 24.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${AllocationEngine.formatRupiah(item.target)} per hari",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )

                    if (pos.shortfall > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusPillBadge(
                            text = "Kurang ${AllocationEngine.formatRupiah(pos.shortfall)}",
                            isSuccess = false
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = pos.id,
                                title = pos.name,
                                available = pos.balance
                            )
                        },
                        enabled = pos.balance > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("spend_button_${pos.id}"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Catat Pemakaian", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Dana Penyangga Card
            item(key = "buffer_pos_card") {
                SectionCard(
                    containerColor = sem.successContainer,
                    borderColor = sem.successBorder,
                    modifier = Modifier.testTag("balance_card_buffer")
                ) {
                    Text(
                        text = "Dana Penyangga",
                        style = MaterialTheme.typography.titleMedium,
                        color = sem.onSuccessContainer
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "cadangan untuk hari sepi",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.onSuccessContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(uiState.snapshot.bufferBalance),
                        color = sem.success,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = AllocationEngine.BUFFER_POS_ID,
                                title = "Dana Penyangga",
                                available = uiState.snapshot.bufferBalance
                            )
                        },
                        enabled = uiState.snapshot.bufferBalance > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("spend_button_buffer"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("Catat Pemakaian", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Jajan Card
            item(key = "jajan_pos_card") {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("balance_card_jajan")
                ) {
                    Text(
                        text = "Jajan (Sisa Bebas)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Dana bebas setelah target & penyangga",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(uiState.snapshot.jajanBalance),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = AllocationEngine.JAJAN_POS_ID,
                                title = "Jajan",
                                available = uiState.snapshot.jajanBalance
                            )
                        },
                        enabled = uiState.snapshot.jajanBalance > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("spend_button_jajan"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("Catat Pemakaian", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            // Ruang kosong di akhir daftar agar kartu terakhir tidak tertimpa tombol "Tambah Pos"
            item(key = "positions_bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        // Tombol mengambang "+ Tambah Pos" diletakkan 16dp di atas bar navigasi
        val fabBottomOffset = if (LocalFloatingNavBottomPadding.current > 24.dp) {
            FloatingBottomNavTotalHeight + 16.dp
        } else {
            16.dp
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingPosition = null
                showPosModal = true
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    text = "Tambah Pos",
                    style = MaterialTheme.typography.labelLarge
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = fabBottomOffset
                )
                .testTag("add_pos_button")
        )
    }
}

@Composable
private fun SpendDialog(
    target: SpendModalTarget,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, dateIso: String, note: String) -> Unit
) {
    var amountStr by remember(target.id) { mutableStateOf(target.available.toString()) }
    var dateIso by remember(target.id) { mutableStateOf(AllocationEngine.todayIso()) }
    var note by remember(target.id) { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = dateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                dateIso = picked
                showDatePicker = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pemakaian") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Saldo tersedia untuk \"${target.title}\": ${AllocationEngine.formatRupiah(target.available)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalSemanticColors.current.mutedText
                )
                MoneyInput(
                    valueDigits = amountStr,
                    onValueDigitsChange = {
                        amountStr = it
                        errorMsg = null
                    },
                    label = "Jumlah yang Dipakai (Rp)",
                    isError = errorMsg != null,
                    supportingText = errorMsg,
                    modifier = Modifier.testTag("spend_amount_input")
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("spend_date_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tanggal: ${AllocationEngine.formatFriendlyDate(dateIso)}")
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(80) },
                    label = { Text("Catatan (Opsional)") },
                    placeholder = { Text("Misal: Bayar cicilan bulan ini") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spend_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountStr.toLongOrNull()
                    if (amount == null || amount <= 0L) {
                        errorMsg = "Masukkan jumlah yang valid."
                    } else if (amount > target.available) {
                        errorMsg = "Melebihi saldo tersedia."
                    } else {
                        onConfirm(amount, dateIso, note.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_spend_button")
            ) {
                Text("Konfirmasi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun PositionEditDialog(
    editing: BudgetPosition?,
    defaultPriority: Int,
    totalTarget: Long,
    onDismiss: () -> Unit,
    onSave: (name: String, percent: Double, priority: Int) -> String?
) {
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var percentStr by remember(editing?.id) {
        mutableStateOf(
            if (editing != null) String.format(Locale.US, "%.2f", editing.percent) else ""
        )
    }
    var priorityStr by remember(editing?.id) {
        mutableStateOf((editing?.priority ?: defaultPriority).toString())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val previewPct = percentStr.replace(',', '.').toDoubleOrNull() ?: 0.0
    val previewNominal = floor((totalTarget.toDouble() * previewPct + 1e-6) / 100.0).toLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (editing == null) "Tambah Pos Harian" else "Ubah Pos Harian")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("Nama Pos") },
                    placeholder = { Text("Contoh: Angsuran rumah") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_name_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = percentStr,
                        onValueChange = { raw ->
                            percentStr = raw
                            errorMsg = null
                        },
                        label = { Text("Persentase (%)") },
                        placeholder = { Text("15") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_percent_input")
                    )
                    OutlinedTextField(
                        value = priorityStr,
                        onValueChange = { raw ->
                            priorityStr = raw.filter { it.isDigit() }
                            errorMsg = null
                        },
                        label = { Text("Prioritas") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_priority_input")
                    )
                }

                Text(
                    text = "Perkiraan jatah: ${AllocationEngine.formatRupiah(previewNominal)} per hari dari ${AllocationEngine.formatRupiah(totalTarget)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalSemanticColors.current.mutedText
                )

                errorMsg?.let { err ->
                    AlertBanner(tone = BannerTone.Danger) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pct = percentStr.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val prio = priorityStr.toIntOrNull() ?: 0
                    val err = onSave(name, pct, prio)
                    if (err != null) {
                        errorMsg = err
                    }
                },
                modifier = Modifier.testTag("save_pos_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
