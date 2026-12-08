package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.BalanceTransferEngine
import com.example.domain.PositionGoalEngine
import com.example.domain.model.BudgetPosition
import com.example.domain.model.PositionWithTarget
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.example.ui.components.AlertBanner
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.BalanceTransferBottomSheet
import com.example.ui.components.BalanceTransferHistoryCard
import com.example.ui.components.BannerTone
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.PositionGoalDialog
import com.example.ui.components.PositionGoalInlineBlock
import com.example.ui.components.PositionGoalsOverviewCard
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
    val available: Long,
    val priority: Int? = null
)

private data class PendingSpendConfirmation(
    val amount: Long,
    val dateIso: String,
    val note: String,
    val isObligation: Boolean,
    val exceedsBalance: Boolean
)

/**
 * Halaman Pos: menggabungkan saldo terkumpul per pos (Catat Pemakaian lewat bottom sheet)
 * dan pengelolaan Pos Harian (tambah, ubah, hapus lewat menu titik tiga).
 */
@Composable
fun PositionsScreen(
    uiState: AturDuitUiState,
    onSpendConfirm: (posId: String, amount: Long, dateIso: String, note: String) -> Unit,
    onSavePosition: (editId: String?, name: String, percent: Double, priority: Int, goalBalance: Long?) -> String?,
    onDeletePosition: (String) -> Unit,
    onUpdatePositionGoal: (posId: String, goalBalance: Long?) -> String? = { _, _ -> null },
    onExecuteTransfer: (fromId: String, toId: String, amount: Long, dateIso: String, note: String, coverTargetShortfall: Boolean) -> String? = { _, _, _, _, _, _ -> null },
    onDeleteTransfer: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val breakdown = uiState.breakdown
    val transferBuckets = remember(uiState.snapshot) {
        BalanceTransferEngine.listBuckets(uiState.snapshot)
    }
    val goalStatuses = remember(breakdown, uiState.snapshot.history) {
        PositionGoalEngine.evaluateAllGoals(breakdown, uiState.snapshot.history)
    }
    val goalStatusById = remember(goalStatuses) {
        goalStatuses.associateBy { it.position.id }
    }

    var spendTarget by remember { mutableStateOf<SpendModalTarget?>(null) }
    var showPosModal by remember { mutableStateOf(false) }
    var editingPosition by remember { mutableStateOf<BudgetPosition?>(null) }
    var deletingPosition by remember { mutableStateOf<BudgetPosition?>(null) }
    var editingGoalItem by remember { mutableStateOf<PositionWithTarget?>(null) }
    var showTransferSheet by remember { mutableStateOf(false) }
    var transferInitialFromId by remember { mutableStateOf<String?>(null) }

    if (showTransferSheet) {
        BalanceTransferBottomSheet(
            buckets = transferBuckets,
            initialFromId = transferInitialFromId,
            isProcessing = uiState.isProcessingTransaction,
            onDismiss = {
                showTransferSheet = false
                transferInitialFromId = null
            },
            onExecuteTransfer = onExecuteTransfer
        )
    }

    spendTarget?.let { target ->
        SpendBottomSheet(
            target = target,
            onDismiss = { spendTarget = null },
            onConfirm = { amount, dateIso, note ->
                onSpendConfirm(target.id, amount, dateIso, note)
                spendTarget = null
            }
        )
    }

    editingGoalItem?.let { item ->
        PositionGoalDialog(
            position = item.position,
            dailyTargetAllocation = item.target,
            history = uiState.snapshot.history,
            onDismiss = { editingGoalItem = null },
            onSaveGoal = { newGoal ->
                onUpdatePositionGoal(item.position.id, newGoal)
            }
        )
    }

    if (showPosModal) {
        PositionEditDialog(
            editing = editingPosition,
            defaultPriority = (uiState.snapshot.positions.maxOfOrNull { it.priority } ?: 0) + 1,
            totalTarget = uiState.snapshot.totalTarget,
            onDismiss = {
                showPosModal = false
                editingPosition = null
            },
            onSave = { name, percent, priority, goalBalance ->
                val error = onSavePosition(editingPosition?.id, name, percent, priority, goalBalance)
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
            verticalArrangement = Arrangement.spacedBy(18.dp)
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

            item(key = "positions_composition_summary") {
                val posSum = remember(uiState.snapshot.positions) {
                    uiState.snapshot.positions.sumOf { it.balance }
                }
                CompositionSummaryCard(
                    posTotal = posSum,
                    bufferBalance = uiState.snapshot.bufferBalance,
                    jajanBalance = uiState.snapshot.jajanBalance,
                    onTransferClick = {
                        transferInitialFromId = null
                        showTransferSheet = true
                    }
                )
            }

            if (goalStatuses.isNotEmpty()) {
                item(key = "positions_goals_overview") {
                    PositionGoalsOverviewCard(
                        goalStatuses = goalStatuses,
                        onSelectGoalPos = { status ->
                            val matched = breakdown.items.find { it.position.id == status.position.id }
                            if (matched != null) {
                                editingGoalItem = matched
                            }
                        }
                    )
                }
            }

            items(
                items = breakdown.items,
                key = { it.position.id }
            ) { item ->
                val pos = item.position
                var menuExpanded by remember(pos.id) { mutableStateOf(false) }
                val accentColor = rememberPosAccentColor(priority = pos.priority)
                val goalStatus = goalStatusById[pos.id]
                val targetWeek = (item.target * 7L).coerceAtLeast(1L)
                val rawProgress = when {
                    goalStatus != null -> (goalStatus.progressPercent / 100.0).toFloat().coerceIn(0f, 1f)
                    item.target > 0L && pos.balance > 0L -> (pos.balance.toFloat() / targetWeek.toFloat()).coerceIn(0f, 1f)
                    else -> 0f
                }
                val animatedProgress by animateFloatAsState(
                    targetValue = rawProgress,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                    label = "pos_balance_progress_${pos.id}"
                )
                val coveredDays = if (item.target > 0L && pos.balance > 0L) {
                    pos.balance / item.target
                } else {
                    0L
                }

                SectionCard(modifier = Modifier.testTag("balance_card_${pos.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Text(
                                    text = "Prioritas ${pos.priority} • ${AllocationEngine.formatPercent(pos.percent)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = pos.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { editingGoalItem = item },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pos_flag_button_${pos.id}")
                            ) {
                                Icon(
                                    imageVector = if (goalStatus != null) Icons.Rounded.Flag else Icons.Outlined.Flag,
                                    contentDescription = "Target saldo ${pos.name}",
                                    tint = when {
                                        goalStatus?.isAchieved == true -> sem.success
                                        goalStatus != null -> MaterialTheme.colorScheme.primary
                                        else -> sem.mutedText
                                    }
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
                                        text = {
                                            Text(
                                                text = "Pindahkan Saldo",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            transferInitialFromId = pos.id
                                            showTransferSheet = true
                                        },
                                        modifier = Modifier.testTag("transfer_from_pos_${pos.id}")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (pos.goalBalance != null) "Atur Target Saldo" else "Pasang Target Saldo",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            editingGoalItem = item
                                        },
                                        modifier = Modifier.testTag("goal_pos_${pos.id}")
                                    )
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
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    AnimatedMoneyText(
                        amount = pos.balance,
                        color = if (pos.balance < 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        fontSize = 26.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = when {
                            pos.balance < 0L -> sem.danger
                            goalStatus?.isAchieved == true -> sem.success
                            else -> accentColor
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${AllocationEngine.formatRupiah(item.target)} per hari",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                        if (coveredDays > 0L) {
                            Text(
                                text = "Setara $coveredDays hari target",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (goalStatus != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        PositionGoalInlineBlock(
                            goalStatus = goalStatus,
                            onEditGoal = { editingGoalItem = item }
                        )
                    }

                    if (pos.shortfall > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusPillBadge(
                            text = "Kurang ${AllocationEngine.formatRupiah(pos.shortfall)}",
                            isSuccess = false
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    PosUsageActionButton(
                        availableBalance = pos.balance,
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = pos.id,
                                title = pos.name,
                                available = pos.balance,
                                priority = pos.priority
                            )
                        },
                        buttonTag = "spend_button_${pos.id}",
                        helperTag = "spend_empty_helper_${pos.id}",
                        showIcon = true
                    )
                }
            }

            // Kartu Dana Penyangga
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
                    AnimatedMoneyText(
                        amount = uiState.snapshot.bufferBalance,
                        color = if (uiState.snapshot.bufferBalance < 0L) sem.danger else sem.success,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PosUsageActionButton(
                        availableBalance = uiState.snapshot.bufferBalance,
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = AllocationEngine.BUFFER_POS_ID,
                                title = "Dana Penyangga",
                                available = uiState.snapshot.bufferBalance
                            )
                        },
                        buttonTag = "spend_button_buffer",
                        helperTag = "spend_empty_helper_buffer",
                        showIcon = false
                    )
                }
            }

            // Kartu Jajan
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
                    AnimatedMoneyText(
                        amount = uiState.snapshot.jajanBalance,
                        color = if (uiState.snapshot.jajanBalance < 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        fontSize = 24.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PosUsageActionButton(
                        availableBalance = uiState.snapshot.jajanBalance,
                        onClick = {
                            spendTarget = SpendModalTarget(
                                id = AllocationEngine.JAJAN_POS_ID,
                                title = "Jajan",
                                available = uiState.snapshot.jajanBalance
                            )
                        },
                        buttonTag = "spend_button_jajan",
                        helperTag = "spend_empty_helper_jajan",
                        showIcon = false
                    )
                }
            }

            if (uiState.balanceTransfers.isNotEmpty()) {
                item(key = "balance_transfer_history_section") {
                    BalanceTransferHistoryCard(
                        transfers = uiState.balanceTransfers,
                        isProcessing = uiState.isProcessingTransaction,
                        onRevertTransfer = onDeleteTransfer
                    )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompositionSummaryCard(
    posTotal: Long,
    bufferBalance: Long,
    jajanBalance: Long,
    onTransferClick: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val totalActual = posTotal + bufferBalance + jajanBalance

    val posPositive = posTotal.coerceAtLeast(0L)
    val bufPositive = bufferBalance.coerceAtLeast(0L)
    val jajPositive = jajanBalance.coerceAtLeast(0L)
    val positiveSum = posPositive + bufPositive + jajPositive

    val posColor = MaterialTheme.colorScheme.primary
    val bufColor = sem.success
    val jajColor = sem.info

    SectionCard(modifier = Modifier.testTag("pos_composition_bar")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Total Saldo Terkumpul",
                    style = MaterialTheme.typography.labelLarge,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(4.dp))
                MoneyText(
                    text = AllocationEngine.formatRupiah(totalActual),
                    color = if (totalActual < 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                    fontSize = 26.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onTransferClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_balance_transfer_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pindah Saldo", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (positiveSum > 0L) {
            val segments = listOf(
                Triple("Pos", posPositive, posColor),
                Triple("Penyangga", bufPositive, bufColor),
                Triple("Jajan", jajPositive, jajColor)
            ).filter { it.second > 0L }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                segments.forEach { (label, value, color) ->
                    val fraction = (value.toFloat() / positiveSum.toFloat()).coerceAtLeast(0.03f)
                    val animatedWeight by animateFloatAsState(
                        targetValue = fraction,
                        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                        label = "comp_weight_$label"
                    )
                    Box(
                        modifier = Modifier
                            .weight(animatedWeight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(color)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CompositionLegendItem(
                    label = "Pos",
                    pct = ((posPositive * 100.0) / positiveSum).roundToInt(),
                    color = posColor
                )
                CompositionLegendItem(
                    label = "Penyangga",
                    pct = ((bufPositive * 100.0) / positiveSum).roundToInt(),
                    color = bufColor
                )
                CompositionLegendItem(
                    label = "Jajan",
                    pct = ((jajPositive * 100.0) / positiveSum).roundToInt(),
                    color = jajColor
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Mulai catat pendapatan untuk melihat komposisi saldo pos.",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
        }
    }
}

@Composable
private fun CompositionLegendItem(
    label: String,
    pct: Int,
    color: Color
) {
    val sem = LocalSemanticColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label $pct%",
            style = MaterialTheme.typography.labelSmall,
            color = sem.mutedText,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun rememberPosAccentColor(priority: Int): Color {
    val sem = LocalSemanticColors.current
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        sem.info,
        sem.success,
        sem.warning
    )
    return palette[((priority - 1).coerceAtLeast(0)) % palette.size]
}

/**
 * Tombol "Catat Pemakaian": aktif jika saldo > 0, nonaktif abu-abu dengan
 * teks bantu "Belum ada saldo" jika saldo <= 0.
 */
@Composable
private fun PosUsageActionButton(
    availableBalance: Long,
    onClick: () -> Unit,
    buttonTag: String,
    helperTag: String,
    showIcon: Boolean
) {
    val sem = LocalSemanticColors.current
    val view = LocalView.current
    val isActive = availableBalance > 0L

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedButton(
            onClick = {
                runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                onClick()
            },
            enabled = isActive,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                disabledContainerColor = sem.cardBorder.copy(alpha = 0.4f),
                disabledContentColor = sem.mutedText.copy(alpha = 0.75f)
            ),
            border = BorderStroke(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) MaterialTheme.colorScheme.primary else sem.cardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(buttonTag),
            shape = MaterialTheme.shapes.small
        ) {
            if (showIcon) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("Catat Pemakaian", style = MaterialTheme.typography.labelLarge)
        }

        if (!isActive) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Belum ada saldo",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                modifier = Modifier.testTag(helperTag)
            )
        }
    }
}

/**
 * Bottom Sheet Catat Pemakaian Pos:
 * - Kolom nominal (default seluruh saldo pos, keypad angka, pemisah ribuan)
 * - Teks bantu "Saldo: Rp X"
 * - Peringatan jika nominal melebihi saldo (diperbolehkan minus dengan konfirmasi)
 * - Konfirmasi khusus jika pos prioritas 1 atau 2 (kewajiban)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpendBottomSheet(
    target: SpendModalTarget,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, dateIso: String, note: String) -> Unit
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var amountStr by remember(target.id) { mutableStateOf(target.available.coerceAtLeast(0L).toString()) }
    var dateIso by remember(target.id) { mutableStateOf(AllocationEngine.todayIso()) }
    var note by remember(target.id) { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingConfirm by remember(target.id) {
        mutableStateOf<PendingSpendConfirmation?>(null)
    }
    var isSubmitting by remember(target.id) { mutableStateOf(false) }

    val parsedAmount = amountStr.toLongOrNull() ?: 0L
    val exceedsBalance = parsedAmount > target.available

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

    pendingConfirm?.let { pending ->
        val message = when {
            pending.isObligation && pending.exceedsBalance ->
                "Pos ini untuk kewajiban dan nominal melebihi saldo (${AllocationEngine.formatRupiah(target.available)}). Saldo pos akan menjadi ${AllocationEngine.formatRupiah(target.available - pending.amount)}. Yakin dipakai untuk pengeluaran ini?"
            pending.isObligation ->
                "Pos ini untuk kewajiban. Yakin dipakai untuk pengeluaran ini?"
            else ->
                "Nominal ${AllocationEngine.formatRupiah(pending.amount)} melebihi saldo (${AllocationEngine.formatRupiah(target.available)}). Saldo pos akan menjadi ${AllocationEngine.formatRupiah(target.available - pending.amount)}. Yakin tetap dipakai?"
        }

        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Peringatan pemakaian pos",
                    tint = sem.warning
                )
            },
            title = {
                Text(
                    if (pending.isObligation) "Konfirmasi Pemakaian Pos" else "Nominal Melebihi Saldo"
                )
            },
            text = {
                Text(
                    text = message,
                    modifier = Modifier.testTag("obligation_pos_confirm_message")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSubmitting) return@Button
                        isSubmitting = true
                        pendingConfirm = null
                        onConfirm(pending.amount, pending.dateIso, pending.note)
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.warning,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_obligation_pos_button")
                ) {
                    Text("Ya, pakai")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirm = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_obligation_pos_button")
                ) {
                    Text("Batal")
                }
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Catat Pemakaian",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sumber: ${target.title}",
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

            MoneyInput(
                valueDigits = amountStr,
                onValueDigitsChange = {
                    amountStr = it
                    errorMsg = null
                },
                label = "Nominal Pemakaian (Rp)",
                isLarge = true,
                isError = errorMsg != null,
                supportingText = errorMsg ?: "Saldo: ${AllocationEngine.formatRupiah(target.available)}",
                modifier = Modifier.testTag("spend_amount_input")
            )

            if (exceedsBalance) {
                AlertBanner(
                    tone = BannerTone.Warning,
                    modifier = Modifier.testTag("spend_overbalance_warning")
                ) {
                    Text(
                        text = "Nominal melebihi saldo (${AllocationEngine.formatRupiah(target.available)}). Saldo pos akan menjadi ${AllocationEngine.formatRupiah(target.available - parsedAmount)}.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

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
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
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
                    .testTag("spend_note_input"),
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
                        if (isSubmitting) return@Button
                        val amount = amountStr.toLongOrNull()
                        val isObligation = AllocationEngine.isObligationPriorityPos(target.id, target.priority)
                        val overLimit = amount != null && amount > target.available
                        if (amount == null || amount <= 0L) {
                            errorMsg = "Masukkan nominal yang valid (lebih dari Rp 0)."
                        } else if (isObligation || overLimit) {
                            pendingConfirm = PendingSpendConfirmation(
                                amount = amount,
                                dateIso = dateIso,
                                note = note.trim(),
                                isObligation = isObligation,
                                exceedsBalance = overLimit
                            )
                        } else {
                            isSubmitting = true
                            onConfirm(amount, dateIso, note.trim())
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_spend_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Catat Pemakaian", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PositionEditDialog(
    editing: BudgetPosition?,
    defaultPriority: Int,
    totalTarget: Long,
    onDismiss: () -> Unit,
    onSave: (name: String, percent: Double, priority: Int, goalBalance: Long?) -> String?
) {
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var percentStr by remember(editing?.id) {
        mutableStateOf(
            if (editing != null) formatEditablePercent(editing.percent) else ""
        )
    }
    var priorityStr by remember(editing?.id) {
        mutableStateOf((editing?.priority ?: defaultPriority).toString())
    }
    var goalDigits by remember(editing?.id) {
        mutableStateOf(editing?.goalBalance?.takeIf { it > 0L }?.toString() ?: "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val previewPct = percentStr.replace(',', '.').toDoubleOrNull() ?: 0.0
    val previewNominal = floor((totalTarget.toDouble() * previewPct + 1e-6) / 100.0).toLong()
    val parsedGoal = goalDigits.toLongOrNull()?.takeIf { it > 0L }
    val currentBal = editing?.balance ?: 0L
    val goalPreviewHelper = when {
        parsedGoal == null -> "Kosongkan jika belum ingin memasang target saldo."
        currentBal >= parsedGoal -> "Saldo saat ini sudah memenuhi target."
        previewNominal > 0L -> {
            val days = ceil((parsedGoal - currentBal).toDouble() / previewNominal.toDouble()).toInt().coerceAtLeast(1)
            "Estimasi tercapai: ${PositionGoalEngine.formatDurationEstimate(days)} dari jatah ${AllocationEngine.formatRupiah(previewNominal)}/hari."
        }
        else -> "Isi persentase untuk melihat estimasi waktu tercapai."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (editing == null) "Tambah Pos Harian" else "Ubah Pos Harian")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

                MoneyInput(
                    valueDigits = goalDigits,
                    onValueDigitsChange = {
                        goalDigits = it
                        errorMsg = null
                    },
                    label = "Target Saldo (Opsional)",
                    supportingText = goalPreviewHelper,
                    modifier = Modifier.testTag("pos_edit_goal_input")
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
                    val goal = goalDigits.toLongOrNull()?.takeIf { it > 0L }
                    val err = onSave(name, pct, prio, goal)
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

private fun formatEditablePercent(percent: Double): String {
    return String.format(Locale.US, "%.8f", percent).replace(Regex("\\.?0+$"), "")
}
