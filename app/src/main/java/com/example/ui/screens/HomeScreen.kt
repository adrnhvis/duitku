package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.DailyIncomeGroup
import com.example.ui.components.AiFinancialAdviceCard
import com.example.ui.components.ExpenseSheet
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.SectionCard
import com.example.ui.components.StatTile
import com.example.ui.components.appScreenContentPadding
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

@Composable
fun HomeScreen(
    uiState: AturDuitUiState,
    onDateChange: (String) -> Unit,
    onIncomeInputChange: (String) -> Unit,
    onDivideNowClick: () -> Unit,
    onCoverFromBufferClick: () -> Unit,
    onOpenTodayExpenses: () -> Unit = {},
    onSaveDailyExpense: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String
    ) -> String? = { _, _, _, _, _, _, _ -> null },
    onRequestAiAdvice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val isReducedMotion = rememberReducedMotion()
    var showDatePicker by remember { mutableStateOf(false) }
    var showExpenseSheet by remember { mutableStateOf(false) }

    val todayIso = AllocationEngine.todayIso()
    val todayEntries = remember(uiState.snapshot.history, todayIso) {
        uiState.snapshot.history.filter { it.dateIso == todayIso }
    }
    val todayManualExpenseTotal = remember(uiState.dailyExpenses, todayIso) {
        DailyExpenseEngine.todayManualExpenseTotal(uiState.dailyExpenses, todayIso)
    }

    // Gulir otomatis ke kartu hasil pembagian setiap kali selesai menekan "Bagi Sekarang"
    LaunchedEffect(uiState.lastAllocationResult) {
        if (uiState.lastAllocationResult != null) {
            if (isReducedMotion) {
                listState.scrollToItem(4)
            } else {
                listState.animateScrollToItem(4)
            }
        }
    }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = uiState.selectedDateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                onDateChange(it)
                showDatePicker = false
            }
        )
    }

    if (showExpenseSheet) {
        ExpenseSheet(
            editingRecord = null,
            categories = uiState.expenseCategories,
            existingRecords = uiState.dailyExpenses,
            onDismiss = { showExpenseSheet = false },
            onSave = { editId, nama, nominal, jenis, kategoriId, tanggal, catatan ->
                val err = onSaveDailyExpense(editId, nama, nominal, jenis, kategoriId, tanggal, catatan)
                if (err == null) {
                    showExpenseSheet = false
                }
                err
            }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Kartu status hari ini (besar) — dihitung dari total pendapatan hari ini
        item(key = "home_today_status") {
            TodayStatusCard(
                todayEntries = todayEntries,
                totalTarget = uiState.snapshot.totalTarget
            )
        }

        // 2. Dua kartu kecil sejajar: Dana Penyangga & Kurang yang Belum Ditutup
        item(key = "home_quick_summary") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = "Dana Penyangga",
                    helperText = "cadangan untuk hari sepi",
                    value = AllocationEngine.formatRupiah(uiState.snapshot.bufferBalance),
                    valueColor = if (uiState.snapshot.bufferBalance > 0L) {
                        sem.success
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_buffer_tile")
                )
                StatTile(
                    label = "Kurang yang Belum Ditutup",
                    value = AllocationEngine.formatRupiah(uiState.totalShortfall),
                    valueColor = if (uiState.totalShortfall > 0L) {
                        sem.danger
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_shortfall_tile")
                )
            }
        }

        // 3. Kartu input pendapatan
        item(key = "home_input_card") {
            SectionCard {
                Text(
                    text = "Pendapatan hari ini",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                MoneyInput(
                    valueDigits = uiState.incomeInput,
                    onValueDigitsChange = onIncomeInputChange,
                    isLarge = true,
                    imeAction = ImeAction.Done,
                    onDone = {
                        focusManager.clearFocus()
                        onDivideNowClick()
                    },
                    modifier = Modifier.testTag("income_amount_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Target hari ini ${AllocationEngine.formatRupiah(uiState.snapshot.totalTarget)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText,
                    modifier = Modifier.testTag("home_target_hint")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = sem.mutedText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = AllocationEngine.formatFriendlyDate(uiState.selectedDateIso),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("selected_date_label")
                        )
                    }
                    TextButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("income_date_picker_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "Ubah tanggal",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onDivideNowClick()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("divide_now_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Bagi Sekarang",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        // 3b. Input cepat Catatan Pengeluaran Harian & ringkasan pengeluaran hari ini (Pribadi + Jualan)
        item(key = "home_daily_expense_quick") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = {
                        focusManager.clearFocus()
                        showExpenseSheet = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("home_add_expense_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pengeluaran",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    onClick = onOpenTodayExpenses,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, sem.cardBorder),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("home_today_expense_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Pengeluaran hari ini:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = sem.mutedText
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MoneyText(
                                text = AllocationEngine.formatRupiah(todayManualExpenseTotal),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Buka daftar pengeluaran",
                                tint = sem.mutedText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Hasil pembagian muncul langsung di bawah tombol setelah ditekan
        item(key = "home_result_card") {
            val result = uiState.lastAllocationResult
            AnimatedVisibility(
                visible = result != null,
                enter = if (isReducedMotion) {
                    fadeIn(tween(0))
                } else {
                    fadeIn(tween(220)) + expandVertically(tween(240))
                }
            ) {
                if (result != null) {
                    AllocationResultCard(
                        result = result,
                        dateIso = uiState.lastAllocationDateIso,
                        canCoverFromBuffer = uiState.totalShortfall > 0L && uiState.snapshot.bufferBalance > 0L,
                        onCoverFromBufferClick = onCoverFromBufferClick
                    )
                }
            }
        }

        // 5. Kartu Saran Keuangan Harian AI berbasis data pengeluaran di Room database
        item(key = "home_ai_advice_card") {
            AiFinancialAdviceCard(
                adviceState = uiState.aiAdviceState,
                expenseCount = uiState.snapshot.expenses.size,
                onRequestAdvice = onRequestAiAdvice
            )
        }
    }
}

@Composable
private fun TodayStatusCard(
    todayEntries: List<DailyHistoryEntry>,
    totalTarget: Long
) {
    val sem = LocalSemanticColors.current
    val todayGroup: DailyIncomeGroup? = remember(todayEntries, totalTarget) {
        AllocationEngine.groupHistoryByDate(todayEntries, totalTarget).firstOrNull()
    }

    if (todayGroup == null) {
        SectionCard(
            modifier = Modifier.testTag("today_status_card")
        ) {
            Text(
                text = "Status Hari Ini",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Belum dicatat hari ini",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Catat pendapatan di bawah untuk membagi ke pos harian.",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
        }
    } else {
        val todayIncome = todayGroup.totalIncome
        val shortAmount = todayGroup.totalShortage
        val isEnough = todayGroup.isEnough

        val bg = if (isEnough) sem.successContainer else sem.dangerContainer
        val border = if (isEnough) sem.successBorder else sem.dangerBorder
        val fg = if (isEnough) sem.onSuccessContainer else sem.onDangerContainer
        val accent = if (isEnough) sem.success else sem.danger

        SectionCard(
            containerColor = bg,
            borderColor = border,
            modifier = Modifier.testTag("today_status_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isEnough) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Status Hari Ini",
                        style = MaterialTheme.typography.bodySmall,
                        color = fg,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (todayGroup.entries.size > 1) {
                    Text(
                        text = "${todayGroup.entries.size} kali catat",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isEnough) "Cukup" else "Kurang ${AllocationEngine.formatRupiah(shortAmount)}",
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pendapatan hari ini",
                    style = MaterialTheme.typography.bodySmall,
                    color = fg
                )
                MoneyText(
                    text = AllocationEngine.formatRupiah(todayIncome),
                    color = fg,
                    fontSize = 18.sp
                )
            }
        }
    }
}

@Composable
private fun AllocationResultCard(
    result: AllocationResult,
    dateIso: String?,
    canCoverFromBuffer: Boolean,
    onCoverFromBufferClick: () -> Unit
) {
    val sem = LocalSemanticColors.current

    val summarySentence = remember(result) {
        buildSummarySentence(result)
    }

    SectionCard(modifier = Modifier.testTag("allocation_result_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hasil Pembagian",
                style = MaterialTheme.typography.titleMedium
            )
            if (!dateIso.isNullOrBlank()) {
                Text(
                    text = "Total ${AllocationEngine.formatFriendlyDate(dateIso)}: ${AllocationEngine.formatRupiah(result.income)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            shape = MaterialTheme.shapes.small,
            color = if (result.isEnough) sem.successContainer else sem.dangerContainer,
            border = BorderStroke(1.dp, if (result.isEnough) sem.successBorder else sem.dangerBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = summarySentence,
                style = MaterialTheme.typography.bodyMedium,
                color = if (result.isEnough) sem.onSuccessContainer else sem.onDangerContainer,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Daftar pos ringkas: nama, bar progres terisi/target, dan angka
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            result.rows.forEachIndexed { idx, row ->
                val isShort = row.shortage > 0L
                val progress = if (row.target > 0L) {
                    (row.filled.toFloat() / row.target.toFloat()).coerceIn(0f, 1f)
                } else {
                    1f
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = row.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isShort) sem.danger else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        MoneyText(
                            text = "${AllocationEngine.formatRupiah(row.filled)} / ${AllocationEngine.formatRupiah(row.target)}",
                            color = if (isShort) sem.danger else MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (isShort) sem.danger else sem.success,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    if (isShort) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "kurang ${AllocationEngine.formatRupiah(row.shortage)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.danger,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (idx < result.rows.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 4.dp),
                        color = sem.cardBorder.copy(alpha = 0.6f)
                    )
                }
            }
        }

        if (canCoverFromBuffer) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onCoverFromBufferClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cover_from_buffer_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = sem.warning,
                    contentColor = Color.White
                ),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tutup kekurangan dari penyangga",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

private fun buildSummarySentence(result: AllocationResult): String {
    if (result.isEnough) {
        val paidTotal = result.paidShortfalls.values.sum()
        val surplus = result.bufferAdded + result.jajanAdded
        return when {
            paidTotal > 0L && surplus > 0L ->
                "Semua pos terisi dan menutup kurang ${AllocationEngine.formatRupiah(paidTotal)}. Sisa ${AllocationEngine.formatRupiah(surplus)}: Penyangga ${AllocationEngine.formatRupiah(result.bufferAdded)}, Jajan ${AllocationEngine.formatRupiah(result.jajanAdded)}."
            surplus > 0L ->
                "Semua pos terisi. Sisa ${AllocationEngine.formatRupiah(surplus)}: Penyangga ${AllocationEngine.formatRupiah(result.bufferAdded)}, Jajan ${AllocationEngine.formatRupiah(result.jajanAdded)}."
            paidTotal > 0L ->
                "Semua pos terisi penuh dan menutup kurang ${AllocationEngine.formatRupiah(paidTotal)}."
            else ->
                "Semua pos hari ini terisi penuh."
        }
    } else {
        val fullCount = result.rows.count { it.shortage == 0L }
        val totalShort = result.rows.sumOf { it.shortage }
        return "$fullCount dari ${result.rows.size} pos terisi penuh, kurang ${AllocationEngine.formatRupiah(totalShort)}."
    }
}
