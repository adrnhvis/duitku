package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.domain.AllocationEngine
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.model.CashCloseDiscrepancyStatus
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyCashCloseSummary
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.abs

@Composable
fun DailyCashCloseCard(
    summary: DailyCashCloseSummary,
    onOpenCheckSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val saved = summary.savedClose

    SectionCard(modifier = modifier.testTag("home_daily_cash_close_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Tutup Kas Hari Ini",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = AllocationEngine.formatFriendlyDate(summary.dateIso),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }
            }

            if (saved != null) {
                val (pillBg, pillFg) = when (saved.status) {
                    CashCloseDiscrepancyStatus.BALANCED -> sem.successBadge to sem.onSuccessContainer
                    CashCloseDiscrepancyStatus.SURPLUS -> sem.successBadge to sem.onSuccessContainer
                    CashCloseDiscrepancyStatus.SHORTAGE -> sem.dangerBadge to sem.onDangerContainer
                }
                val pillLabel = when (saved.status) {
                    CashCloseDiscrepancyStatus.BALANCED -> "Cocok Pas"
                    CashCloseDiscrepancyStatus.SURPLUS -> "Lebih ${AllocationEngine.formatRupiah(saved.discrepancy)}"
                    CashCloseDiscrepancyStatus.SHORTAGE -> "Kurang ${AllocationEngine.formatRupiah(-saved.discrepancy)}"
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillBg
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Belum Dicek",
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        CashCloseSummaryRow(
            label = "Pemasukan tercatat",
            amount = summary.recordedIncome,
            color = sem.success
        )
        Spacer(modifier = Modifier.height(6.dp))
        CashCloseSummaryRow(
            label = "Pengeluaran harian (Pribadi + Jualan)",
            amount = -summary.totalManualExpense,
            color = if (summary.totalManualExpense > 0L) sem.danger else sem.mutedText
        )
        if (summary.openingCash > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            CashCloseSummaryRow(
                label = "Modal awal laci",
                amount = summary.openingCash,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Perkiraan kas laci",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            MoneyText(
                text = AllocationEngine.formatRupiah(summary.expectedCash),
                color = if (summary.expectedCash < 0L) sem.danger else MaterialTheme.colorScheme.primary,
                fontSize = 16.sp
            )
        }

        if (summary.posExpense > 0L) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Catatan: pembayaran dari saldo Pos (${AllocationEngine.formatRupiah(summary.posExpense)}) tidak mengurangi kas laci hari ini.",
                style = MaterialTheme.typography.labelSmall,
                color = sem.mutedText
            )
        }

        if (saved != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (saved.discrepancy == 0L) sem.successContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (saved.discrepancy == 0L) sem.successBorder else sem.cardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Kas fisik dihitung (${AllocationEngine.formatTimeHm(saved.closedAtMillis)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                        MoneyText(
                            text = AllocationEngine.formatRupiah(saved.actualCash),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        )
                    }
                    if (saved.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = saved.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = onOpenCheckSheet,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("home_cash_close_button"),
            shape = MaterialTheme.shapes.small
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (saved == null) "Cek & Tutup Kas" else "Perbarui Tutup Kas",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CashCloseSummaryRow(
    label: String,
    amount: Long,
    color: androidx.compose.ui.graphics.Color
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        MoneyText(
            text = AllocationEngine.formatRupiah(amount),
            color = color,
            fontSize = 14.sp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyCashCloseSheet(
    dateIso: String,
    recordedIncome: Long,
    personalExpense: Long,
    jualanExpense: Long,
    existingClose: DailyCashCloseRecord?,
    onDismiss: () -> Unit,
    onSave: (dateIso: String, openingCash: Long, actualCash: Long, note: String) -> String?,
    onDelete: ((String) -> Unit)? = null
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var openingDigits by remember(dateIso, existingClose?.closedAtMillis) {
        mutableStateOf(existingClose?.openingCash?.takeIf { it > 0L }?.toString() ?: "")
    }
    var actualDigits by remember(dateIso, existingClose?.closedAtMillis) {
        mutableStateOf(existingClose?.actualCash?.toString() ?: "")
    }
    var note by remember(dateIso, existingClose?.closedAtMillis) {
        mutableStateOf(existingClose?.note.orEmpty())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val openingAmount = openingDigits.toLongOrNull() ?: 0L
    val totalManualExpense = personalExpense + jualanExpense
    val expectedCash = openingAmount + recordedIncome - totalManualExpense
    val hasActualInput = actualDigits.isNotBlank()
    val actualAmount = actualDigits.toLongOrNull() ?: 0L
    val diff = actualAmount - expectedCash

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tutup Kas Harian",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = AllocationEngine.formatFriendlyDate(dateIso),
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
                if (existingClose != null && onDelete != null) {
                    TextButton(
                        onClick = {
                            onDelete(dateIso)
                            onDismiss()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Reset", color = sem.danger)
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, sem.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CashCloseSummaryRow("Pemasukan hari ini", recordedIncome, sem.success)
                    CashCloseSummaryRow("Pengeluaran Pribadi", -personalExpense, sem.mutedText)
                    CashCloseSummaryRow("Pengeluaran Jualan", -jualanExpense, sem.mutedText)
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kas seharusnya (termasuk modal)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        MoneyText(
                            text = AllocationEngine.formatRupiah(expectedCash),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            MoneyInput(
                valueDigits = openingDigits,
                onValueDigitsChange = {
                    openingDigits = it
                    errorMsg = null
                },
                label = "Modal awal di laci pagi (opsional)",
                isLarge = false,
                imeAction = ImeAction.Next,
                modifier = Modifier.testTag("cash_close_opening_input")
            )

            MoneyInput(
                valueDigits = actualDigits,
                onValueDigitsChange = {
                    actualDigits = it
                    errorMsg = null
                },
                label = "Uang fisik di laci / dompet saat ini (Rp)",
                isLarge = true,
                imeAction = ImeAction.Done,
                modifier = Modifier.testTag("cash_close_actual_input")
            )

            if (hasActualInput) {
                val (bg, border, fg) = when {
                    diff >= 0L -> Triple(sem.successContainer, sem.successBorder, sem.onSuccessContainer)
                    else -> Triple(sem.dangerContainer, sem.dangerBorder, sem.onDangerContainer)
                }
                val message = when {
                    diff == 0L -> "Cocok Pas! Uang fisik sesuai dengan catatan hari ini."
                    diff > 0L -> "Selisih Lebih ${AllocationEngine.formatRupiah(diff)} dibanding catatan."
                    else -> "Selisih Kurang ${AllocationEngine.formatRupiah(abs(diff))} dibanding catatan."
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = bg,
                    border = BorderStroke(1.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cash_close_diff_preview")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (diff == 0L) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = fg
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Catatan tutup kas (opsional)") },
                placeholder = { Text("Misal: Ada uang kembalian receh Rp 5.000") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cash_close_note_input"),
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
                        if (!hasActualInput) {
                            errorMsg = "Masukkan jumlah uang fisik di laci atau dompet terlebih dahulu (isi 0 jika kosong)."
                            return@Button
                        }
                        val err = onSave(dateIso, openingAmount, actualAmount, note)
                        if (err == null) {
                            onDismiss()
                        } else {
                            errorMsg = err
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("cash_close_save_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Simpan Tutup Kas", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
