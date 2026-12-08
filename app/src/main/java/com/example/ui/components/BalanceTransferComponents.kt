package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.BalanceTransferBucket
import com.example.domain.model.BalanceTransferRecord
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalanceTransferBottomSheet(
    buckets: List<BalanceTransferBucket>,
    initialFromId: String? = null,
    isProcessing: Boolean = false,
    onDismiss: () -> Unit,
    onExecuteTransfer: (
        fromId: String,
        toId: String,
        amount: Long,
        dateIso: String,
        note: String,
        coverTargetShortfall: Boolean
    ) -> String?
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultFrom = remember(buckets, initialFromId) {
        initialFromId?.takeIf { id -> buckets.any { it.id == id } }
            ?: buckets.firstOrNull { it.balance > 0L }?.id
            ?: buckets.firstOrNull()?.id
            ?: ""
    }
    val defaultTo = remember(buckets, defaultFrom) {
        buckets.firstOrNull { it.id != defaultFrom && it.shortfall > 0L }?.id
            ?: buckets.firstOrNull { it.id != defaultFrom }?.id
            ?: ""
    }

    var fromId by remember(defaultFrom) { mutableStateOf(defaultFrom) }
    var toId by remember(defaultTo) { mutableStateOf(defaultTo) }
    var amountDigits by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(AllocationEngine.todayIso()) }
    var note by remember { mutableStateOf("") }
    var coverTargetShortfall by remember { mutableStateOf(true) }
    var showFromMenu by remember { mutableStateOf(false) }
    var showToMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var swapTurns by remember { mutableStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val swapRotation by animateFloatAsState(
        targetValue = swapTurns * 180f,
        animationSpec = if (isReducedMotion) snap() else tween(220),
        label = "transfer_swap_rotation"
    )

    val fromBucket = buckets.find { it.id == fromId }
    val toBucket = buckets.find { it.id == toId }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp)
                .testTag("balance_transfer_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pindah Saldo Antar Pos",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Geser dana antar Pos Wajib, Dana Penyangga, atau Jajan secara instan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }

            // Sumber Saldo
            Box(modifier = Modifier.fillMaxWidth()) {
                BucketSelectorCard(
                    label = "Dari Sumber Dana",
                    bucket = fromBucket,
                    onClick = { showFromMenu = true },
                    modifier = Modifier.testTag("transfer_from_selector")
                )
                DropdownMenu(
                    expanded = showFromMenu,
                    onDismissRequest = { showFromMenu = false }
                ) {
                    buckets.forEach { b ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(b.name, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = AllocationEngine.formatRupiah(b.balance),
                                        fontFamily = JetBrainsMono,
                                        color = if (b.balance > 0L) sem.success else sem.mutedText
                                    )
                                }
                            },
                            onClick = {
                                val oldFrom = fromId
                                fromId = b.id
                                if (toId == b.id) {
                                    toId = oldFrom
                                }
                                errorMsg = null
                                showFromMenu = false
                            },
                            modifier = Modifier.testTag("transfer_from_option_${b.id}")
                        )
                    }
                }
            }

            // Tombol Tukar Sumber <-> Tujuan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    IconButton(
                        onClick = {
                            val temp = fromId
                            fromId = toId
                            toId = temp
                            swapTurns += 1
                            errorMsg = null
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("swap_transfer_buckets_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Tukar sumber dan tujuan saldo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.rotate(swapRotation)
                        )
                    }
                }
            }

            // Tujuan Saldo
            Box(modifier = Modifier.fillMaxWidth()) {
                BucketSelectorCard(
                    label = "Ke Tujuan Dana",
                    bucket = toBucket,
                    onClick = { showToMenu = true },
                    modifier = Modifier.testTag("transfer_to_selector")
                )
                DropdownMenu(
                    expanded = showToMenu,
                    onDismissRequest = { showToMenu = false }
                ) {
                    buckets.forEach { b ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(b.name, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = AllocationEngine.formatRupiah(b.balance),
                                        fontFamily = JetBrainsMono,
                                        color = sem.mutedText
                                    )
                                }
                            },
                            onClick = {
                                val oldTo = toId
                                toId = b.id
                                if (fromId == b.id) {
                                    fromId = oldTo
                                }
                                errorMsg = null
                                showToMenu = false
                            },
                            modifier = Modifier.testTag("transfer_to_option_${b.id}")
                        )
                    }
                }
            }

            // Input Nominal + Chip Cepat (%)
            val avail = (fromBucket?.balance ?: 0L).coerceAtLeast(0L)
            MoneyInput(
                valueDigits = amountDigits,
                onValueDigitsChange = {
                    amountDigits = it
                    errorMsg = null
                },
                label = "Nominal Transfer (Rp)",
                isLarge = true,
                isError = errorMsg != null,
                supportingText = errorMsg ?: "Tersedia di sumber: ${AllocationEngine.formatRupiah(avail)}",
                modifier = Modifier.testTag("transfer_amount_input")
            )

            if (avail > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickPcts = listOf(
                        "25%" to ((avail * 0.25).roundToLong().coerceAtLeast(1L)),
                        "50%" to ((avail * 0.50).roundToLong().coerceAtLeast(1L)),
                        "Semua" to avail
                    )
                    quickPcts.forEach { (label, valAmount) ->
                        FilterChip(
                            selected = amountDigits == valAmount.toString(),
                            onClick = {
                                amountDigits = valAmount.toString()
                                errorMsg = null
                            },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("transfer_quick_${label.lowercase()}")
                        )
                    }
                }
            }

            if (toBucket != null && toBucket.shortfall > 0L) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = sem.warningContainer,
                    border = BorderStroke(1.dp, sem.warningBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tutup Kekurangan Pos Tujuan",
                                style = MaterialTheme.typography.labelLarge,
                                color = sem.onWarningContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${toBucket.name} punya kekurangan ${AllocationEngine.formatRupiah(toBucket.shortfall)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onWarningContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = coverTargetShortfall,
                            onCheckedChange = { coverTargetShortfall = it },
                            modifier = Modifier.testTag("transfer_cover_shortfall_switch")
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("transfer_date_button"),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tanggal: ${AllocationEngine.formatFriendlyDate(dateIso)}")
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(100) },
                label = { Text("Catatan (Opsional)") },
                placeholder = { Text("Misal: Tambal kekurangan angsuran") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transfer_note_input"),
                shape = MaterialTheme.shapes.small
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val parsed = amountDigits.toLongOrNull() ?: 0L
                        val err = onExecuteTransfer(
                            fromId,
                            toId,
                            parsed,
                            dateIso,
                            note.trim(),
                            coverTargetShortfall
                        )
                        if (err != null) {
                            errorMsg = err
                        } else {
                            onDismiss()
                        }
                    },
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_balance_transfer_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Pindahkan Saldo",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BucketSelectorCard(
    label: String,
    bucket: BalanceTransferBucket?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = bucket?.name ?: "Pilih dompet / pos",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bucket != null) {
                    Text(
                        text = AllocationEngine.formatRupiah(bucket.balance),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMono,
                        color = if (bucket.balance > 0L) sem.success else sem.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = sem.mutedText
                )
            }
        }
    }
}

@Composable
fun BalanceTransferHistoryCard(
    transfers: List<BalanceTransferRecord>,
    isProcessing: Boolean = false,
    onRevertTransfer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (transfers.isEmpty()) return

    val sem = LocalSemanticColors.current
    var expanded by remember { mutableStateOf(false) }
    var pendingRevert by remember { mutableStateOf<BalanceTransferRecord?>(null) }

    pendingRevert?.let { tr ->
        AlertDialog(
            onDismissRequest = { pendingRevert = null },
            title = { Text("Batalkan Transfer Saldo?") },
            text = {
                Text(
                    "Saldo sebesar ${AllocationEngine.formatRupiah(tr.amount)} akan ditarik kembali dari ${tr.toName} ke ${tr.fromName}." +
                        if (tr.shortfallCovered > 0L) {
                            " Kekurangan pos ${tr.toName} sebesar ${AllocationEngine.formatRupiah(tr.shortfallCovered)} juga dipulihkan."
                        } else {
                            ""
                        }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!isProcessing) {
                            onRevertTransfer(tr.id)
                            pendingRevert = null
                        }
                    },
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_revert_transfer_button")
                ) {
                    Text("Batalkan Transfer")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRevert = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }
        )
    }

    SectionCard(modifier = modifier.testTag("balance_transfer_history_card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .testTag("toggle_transfer_history_button"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Riwayat Pindah Saldo",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${transfers.size} mutasi tersimpan • Ketuk untuk ${if (expanded) "tutup" else "lihat / batalkan"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Tutup riwayat transfer" else "Buka riwayat transfer",
                tint = sem.mutedText
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                transfers.forEachIndexed { idx, tr ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_history_row_${tr.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${tr.fromName} → ${tr.toName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val detailParts = buildList {
                                add(AllocationEngine.formatFriendlyDate(tr.dateIso))
                                if (tr.shortfallCovered > 0L) {
                                    add("tutup kurang ${AllocationEngine.formatRupiah(tr.shortfallCovered)}")
                                }
                                if (tr.note.isNotBlank()) {
                                    add(tr.note)
                                }
                            }
                            Text(
                                text = detailParts.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        MoneyText(
                            text = AllocationEngine.formatRupiah(tr.amount),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlineDeleteIconButton(
                            contentDescription = "Batalkan transfer ${tr.fromName} ke ${tr.toName}",
                            onClick = { pendingRevert = tr },
                            modifier = Modifier.testTag("revert_transfer_${tr.id}")
                        )
                    }
                    if (idx < transfers.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder)
                    }
                }
            }
        }
    }
}
