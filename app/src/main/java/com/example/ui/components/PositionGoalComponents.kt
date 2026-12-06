package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.domain.PositionGoalEngine
import com.example.domain.model.BudgetPosition
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.PositionGoalStatus
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Kartu ringkasan seluruh Pos yang memiliki target saldo aktif,
 * menampilkan jumlah target tercapai dan estimasi waktu terdekat.
 */
@Composable
fun PositionGoalsOverviewCard(
    goalStatuses: List<PositionGoalStatus>,
    onSelectGoalPos: (PositionGoalStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    if (goalStatuses.isEmpty()) return
    val sem = LocalSemanticColors.current
    val achievedCount = goalStatuses.count { it.isAchieved }

    SectionCard(modifier = modifier.testTag("pos_goals_overview_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Target Saldo Pos",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            StatusPillBadge(
                text = "$achievedCount/${goalStatuses.size} tercapai",
                isSuccess = achievedCount == goalStatuses.size
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            goalStatuses.forEachIndexed { idx, status ->
                val fraction = (status.progressPercent / 100.0).toFloat().coerceIn(0f, 1f)
                val pctInt = status.progressPercent.roundToInt()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectGoalPos(status) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .heightIn(min = 48.dp)
                        .testTag("goal_overview_row_${status.position.id}"),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = status.position.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (status.isAchieved) sem.successContainer
                                    else MaterialTheme.colorScheme.primaryContainer
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (status.isAchieved) "Tercapai" else "$pctInt%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (status.isAchieved) sem.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (status.isAchieved) sem.success else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val etaText = when {
                        status.isAchieved ->
                            "Target ${AllocationEngine.formatRupiah(status.goalBalance)} sudah tercapai"
                        status.estimatedDaysAtTargetRate != null && status.estimatedTargetDateIso != null ->
                            "Kurang ${AllocationEngine.formatRupiah(status.remainingAmount)} • ${PositionGoalEngine.formatDurationEstimate(status.estimatedDaysAtTargetRate)} (${AllocationEngine.formatIndonesianDate(status.estimatedTargetDateIso)})"
                        else ->
                            "Kurang ${AllocationEngine.formatRupiah(status.remainingAmount)} • Atur jatah harian"
                    }

                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isAchieved) sem.success else sem.mutedText
                    )
                }

                if (idx < goalStatuses.lastIndex) {
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.4f))
                }
            }
        }
    }
}

/**
 * Blok rincian target saldo & estimasi waktu tercapai di dalam kartu Pos.
 */
@Composable
fun PositionGoalInlineBlock(
    goalStatus: PositionGoalStatus,
    onEditGoal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val pctInt = goalStatus.progressPercent.roundToInt()

    val containerBg = if (goalStatus.isAchieved) sem.successContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val borderColor = if (goalStatus.isAchieved) sem.successBorder else sem.cardBorder
    val titleColor = if (goalStatus.isAchieved) sem.onSuccessContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onEditGoal)
            .heightIn(min = 48.dp)
            .testTag("pos_goal_block_${goalStatus.position.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (goalStatus.isAchieved) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = if (goalStatus.isAchieved) sem.success else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Target: ${AllocationEngine.formatRupiah(goalStatus.goalBalance)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    )
                }
                Text(
                    text = if (goalStatus.isAchieved) "Tercapai" else "$pctInt%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (goalStatus.isAchieved) sem.success else MaterialTheme.colorScheme.primary
                )
            }

            if (goalStatus.isAchieved) {
                Text(
                    text = "Target saldo tercapai! Siap dipakai kapan saja.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.onSuccessContainer
                )
            } else if (goalStatus.estimatedDaysAtTargetRate != null && goalStatus.estimatedTargetDateIso != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = sem.mutedText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Kurang ${AllocationEngine.formatRupiah(goalStatus.remainingAmount)} • ${PositionGoalEngine.formatDurationEstimate(goalStatus.estimatedDaysAtTargetRate)} (${AllocationEngine.formatIndonesianDate(goalStatus.estimatedTargetDateIso)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val recentGain = goalStatus.recentAverageDailyGain
                val recentDays = goalStatus.estimatedDaysAtRecentPace
                if (recentGain != null &&
                    recentDays != null &&
                    abs(recentDays - goalStatus.estimatedDaysAtTargetRate) >= 2
                ) {
                    Text(
                        text = "Ritme 30 hari terakhir: ${AllocationEngine.formatRupiah(recentGain)}/hari (${PositionGoalEngine.formatDurationEstimate(recentDays)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }
            } else {
                Text(
                    text = "Kurang ${AllocationEngine.formatRupiah(goalStatus.remainingAmount)} • Belum ada jatah harian",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
        }
    }
}

/**
 * Dialog untuk memasang, mengubah, atau menghapus Target Saldo sebuah Pos Harian,
 * lengkap dengan chip cepat dan pratinjau estimasi waktu tercapai secara langsung.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PositionGoalDialog(
    position: BudgetPosition,
    dailyTargetAllocation: Long,
    history: List<DailyHistoryEntry>,
    onDismiss: () -> Unit,
    onSaveGoal: (Long?) -> String?
) {
    val sem = LocalSemanticColors.current
    var amountDigits by remember(position.id, position.goalBalance) {
        mutableStateOf(position.goalBalance?.takeIf { it > 0L }?.toString() ?: "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountDigits.toLongOrNull()
    val previewStatus = remember(position, parsedAmount, dailyTargetAllocation, history) {
        val candidatePos = position.copy(goalBalance = parsedAmount?.takeIf { it > 0L })
        PositionGoalEngine.evaluatePositionGoal(
            position = candidatePos,
            dailyTargetAllocation = dailyTargetAllocation,
            history = history
        )
    }

    val quickPresets = remember(dailyTargetAllocation) {
        buildList {
            if (dailyTargetAllocation > 0L) {
                add("7 Hari" to (dailyTargetAllocation * 7L))
                add("30 Hari" to (dailyTargetAllocation * 30L))
            }
            add("Rp 500rb" to 500_000L)
            add("Rp 1jt" to 1_000_000L)
            add("Rp 5jt" to 5_000_000L)
        }.distinctBy { it.second }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Target Saldo: ${position.name}")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Saldo saat ini: ${AllocationEngine.formatRupiah(position.balance)} • Jatah: ${AllocationEngine.formatRupiah(dailyTargetAllocation)}/hari",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )

                MoneyInput(
                    valueDigits = amountDigits,
                    onValueDigitsChange = {
                        amountDigits = it
                        errorMsg = null
                    },
                    label = "Target Saldo (Rp)",
                    isError = errorMsg != null,
                    supportingText = errorMsg ?: if (position.goalBalance != null && position.goalBalance > 0L) {
                        "Isi nominal baru untuk mengubah target, atau tekan Hapus Target di bawah."
                    } else {
                        "Contoh: Rp 500.000 atau pilih nominal cepat di bawah."
                    },
                    modifier = Modifier.testTag("pos_goal_amount_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPresets.forEach { (label, presetAmount) ->
                        FilterChip(
                            selected = parsedAmount == presetAmount,
                            onClick = {
                                amountDigits = presetAmount.toString()
                                errorMsg = null
                            },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                previewStatus?.let { status ->
                    val previewText = when {
                        status.isAchieved ->
                            "Saldo saat ini sudah memenuhi target ${AllocationEngine.formatRupiah(status.goalBalance)}!"
                        status.estimatedDaysAtTargetRate != null && status.estimatedTargetDateIso != null ->
                            "Estimasi tercapai: ${PositionGoalEngine.formatDurationEstimate(status.estimatedDaysAtTargetRate)} (${AllocationEngine.formatIndonesianDate(status.estimatedTargetDateIso)}) dengan jatah ${AllocationEngine.formatRupiah(status.dailyTargetAllocation)}/hari."
                        else ->
                            "Kurang ${AllocationEngine.formatRupiah(status.remainingAmount)} lagi untuk mencapai target."
                    }
                    if (status.isAchieved) {
                        AlertBanner(
                            tone = BannerTone.Success,
                            modifier = Modifier.testTag("pos_goal_preview_banner")
                        ) {
                            Text(
                                text = previewText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_goal_preview_banner")
                        ) {
                            Text(
                                text = previewText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                if (position.goalBalance != null && position.goalBalance > 0L) {
                    OutlinedButton(
                        onClick = {
                            val err = onSaveGoal(null)
                            if (err != null) {
                                errorMsg = err
                            } else {
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                        border = BorderStroke(1.dp, sem.danger.copy(alpha = 0.5f)),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clear_pos_goal_button")
                    ) {
                        Text("Hapus Target")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val raw = amountDigits.toLongOrNull()
                    if (raw == null || raw <= 0L) {
                        errorMsg = "Masukkan nominal target saldo lebih dari Rp 0."
                    } else {
                        val err = onSaveGoal(raw)
                        if (err != null) {
                            errorMsg = err
                        } else {
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_pos_goal_button")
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
