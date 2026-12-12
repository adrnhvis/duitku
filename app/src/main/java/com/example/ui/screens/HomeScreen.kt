package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.ApkBuildVariant
import com.example.domain.DailyExpenseEngine
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.DailyIncomeGroup
import com.example.domain.model.ExpenseTypeRole
import com.example.ui.components.AnimatedMoneyText
import com.example.ui.components.DailyCashCloseSheet
import com.example.ui.components.ExpenseSheet
import com.example.ui.components.HomeQuickSpeedDialFab
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.MoneyInput
import com.example.ui.components.MoneyText
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens
import com.example.ui.viewmodel.AturDuitUiState
import com.example.update.AppUpdateDownloadState
import com.example.update.AppUpdateStatus

/**
 * Halaman Beranda minimalis & ekstra lega:
 * Fokus penuh pada Status Hari Ini (termasuk ringkasan singkat Penyangga & Kurang Pos),
 * Input Pendapatan Harian, serta Hasil Pembagian Pos.
 * Akses cepat ke Pengeluaran, Input AI, Tutup Kas, dan Catatan tersedia di FAB Aksi Cepat.
 */
@Composable
fun HomeScreen(
    uiState: AturDuitUiState,
    onDateChange: (String) -> Unit,
    onIncomeInputChange: (String) -> Unit,
    onDivideNowClick: () -> Unit,
    onCoverFromBufferClick: () -> Unit,
    onAllocationScrollHandled: () -> Unit = {},
    onSaveDailyExpense: (
        editId: String?,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggal: String,
        catatan: String,
        fromTemplateId: String?,
        sumberPosId: String?,
        jenisKey: String
    ) -> String? = { _, _, _, _, _, _, _, _, _, _ -> null },
    onSaveExpenseType: (editKey: String?, label: String, role: ExpenseTypeRole) -> String? = { _, _, _ -> null },
    onDeleteExpenseType: (typeKey: String, reassignTargetKey: String) -> Unit = { _, _ -> },
    onOpenQuickExpenseAi: () -> Unit = {},
    onOpenDailyNotes: () -> Unit = {},
    onSaveDailyCashClose: (dateIso: String, openingCash: Long, actualCash: Long, note: String) -> String? = { _, _, _, _ -> null },
    onDeleteDailyCashClose: (String) -> Unit = {},
    onOpenUpdateSettings: () -> Unit = {},
    onStartInAppUpdate: () -> Unit = {},
    onCancelInAppUpdate: () -> Unit = {},
    onInstallReadyUpdate: () -> Unit = {},
    onOpenUpdateDownload: (String) -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    onOpenCashflowCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val isReducedMotion = rememberReducedMotion()

    var showDatePicker by remember { mutableStateOf(false) }
    var showExpenseSheet by remember { mutableStateOf(false) }
    var showCashCloseSheet by remember { mutableStateOf(false) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }

    val todayIso = AllocationEngine.todayIso()
    val todayEntries = remember(uiState.snapshot.history, todayIso) {
        uiState.snapshot.history.filter { it.dateIso == todayIso }
    }
    val todayManualExpenseTotal = remember(uiState.dailyExpenses, todayIso) {
        DailyExpenseEngine.todayManualExpenseTotal(uiState.dailyExpenses, todayIso)
    }
    val selectedDateJualanTotal = remember(uiState.dailyExpenses, uiState.selectedDateIso) {
        DailyExpenseEngine.dateJualanExpenseTotal(uiState.dailyExpenses, uiState.selectedDateIso)
    }
    var lastGrossBeforeNetDeduction by remember(uiState.selectedDateIso, selectedDateJualanTotal) {
        mutableStateOf<Long?>(null)
    }

    LaunchedEffect(uiState.pendingAllocationScroll, uiState.hasActiveUpdateBanner) {
        if (uiState.pendingAllocationScroll) {
            onAllocationScrollHandled()
            val resultItemIndex = if (uiState.hasActiveUpdateBanner) 3 else 2
            if (isReducedMotion) {
                listState.scrollToItem(resultItemIndex)
            } else {
                listState.animateScrollToItem(resultItemIndex)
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

    val todaySavedCashClose = remember(uiState.dailyCashCloses, todayIso) {
        uiState.dailyCashCloses.find { it.dateIso == todayIso }
    }
    val todayCashCloseSummary = remember(
        todayIso,
        uiState.snapshot.history,
        uiState.dailyExpenses,
        todaySavedCashClose
    ) {
        RecurringAndCashCloseEngine.calculateCashCloseSummary(
            dateIso = todayIso,
            history = uiState.snapshot.history,
            dailyExpenses = uiState.dailyExpenses,
            openingCash = todaySavedCashClose?.openingCash ?: 0L,
            savedClose = todaySavedCashClose
        )
    }

    if (showExpenseSheet) {
        ExpenseSheet(
            editingRecord = null,
            categories = uiState.expenseCategories,
            existingRecords = uiState.dailyExpenses,
            expenseTypes = uiState.expenseTypes,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            onSaveExpenseType = onSaveExpenseType,
            onDeleteExpenseType = onDeleteExpenseType,
            onDismiss = { showExpenseSheet = false },
            onSave = { editId, nama, nominal, jenis, kategoriId, tanggal, catatan, sumberPosId, jenisKey ->
                val err = onSaveDailyExpense(
                    editId,
                    nama,
                    nominal,
                    jenis,
                    kategoriId,
                    tanggal,
                    catatan,
                    null,
                    sumberPosId,
                    jenisKey
                )
                if (err == null) {
                    showExpenseSheet = false
                }
                err
            }
        )
    }

    if (showCashCloseSheet) {
        DailyCashCloseSheet(
            dateIso = todayIso,
            recordedIncome = todayCashCloseSummary.recordedIncome,
            personalExpense = todayCashCloseSummary.personalExpense,
            jualanExpense = todayCashCloseSummary.jualanExpense,
            existingClose = todaySavedCashClose,
            onDismiss = { showCashCloseSheet = false },
            onSave = onSaveDailyCashClose,
            onDelete = onDeleteDailyCashClose
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 0. Banner pembaruan aplikasi jika tersedia di GitHub Releases (adrnhvis/duitku)
            val updateStatus = uiState.appUpdateStatus
            val downloadState = uiState.appUpdateDownloadState
            if (updateStatus is AppUpdateStatus.UpdateAvailable && !updateStatus.isDismissed) {
                item(key = "home_update_banner") {
                    val release = updateStatus.release
                    SectionCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        modifier = Modifier.testTag("home_update_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append("Pembaruan Tersedia (")
                                        append(release.tagName)
                                        append(")")
                                        if (release.isPreRelease) append(" • Beta")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        !release.apkDownloadUrl.isNullOrBlank() &&
                                            release.selectedApkVariant != ApkBuildVariant.UNKNOWN ->
                                            "Varian ${release.selectedApkVariant.label} siap diunduh dan dipasang langsung di aplikasi."
                                        !release.apkDownloadUrl.isNullOrBlank() ->
                                            "Versi baru siap diunduh dan dipasang langsung di aplikasi."
                                        else ->
                                            "Versi baru tersedia di halaman GitHub Releases."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                            if (downloadState !is AppUpdateDownloadState.Downloading &&
                                downloadState !is AppUpdateDownloadState.VerifyingIntegrity &&
                                downloadState !is AppUpdateDownloadState.PreparingInstall
                            ) {
                                TextButton(
                                    onClick = onDismissUpdateBanner,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("home_update_dismiss_button")
                                ) {
                                    Text("Tutup")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        when (downloadState) {
                            is AppUpdateDownloadState.Downloading -> {
                                val fraction = downloadState.progressFraction
                                val animatedFraction by animateFloatAsState(
                                    targetValue = fraction ?: 0f,
                                    animationSpec = if (isReducedMotion) snap() else MotionTokens.tweenSmooth(160),
                                    label = "home_update_progress"
                                )
                                val progressText = buildString {
                                    if (fraction != null) {
                                        append("${(fraction * 100).toInt()}% • ")
                                    }
                                    append(com.example.domain.AppUpdateEngine.formatBytesReadable(downloadState.downloadedBytes))
                                    val total = downloadState.totalBytes
                                    if (total != null && total > 0L) {
                                        append(" / ")
                                        append(com.example.domain.AppUpdateEngine.formatBytesReadable(total))
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_update_downloading_box")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Mengunduh pembaruan...",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = progressText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = sem.mutedText
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (fraction != null) {
                                        LinearProgressIndicator(
                                            progress = { animatedFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            strokeCap = StrokeCap.Round
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            strokeCap = StrokeCap.Round
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = onCancelInAppUpdate,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_update_cancel_button")
                                        ) {
                                            Text("Batal")
                                        }
                                    }
                                }
                            }

                            is AppUpdateDownloadState.VerifyingIntegrity -> {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("home_update_verifying_button")
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Memverifikasi SHA-256...")
                                }
                            }

                            is AppUpdateDownloadState.ReadyToInstall -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (downloadState.isSha256Verified) {
                                        Text(
                                            text = "Terverifikasi SHA-256 (${com.example.domain.AppUpdateEngine.formatShortSha256(downloadState.sha256Hex)})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = sem.success
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = onInstallReadyUpdate,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("home_update_install_button")
                                        ) {
                                            Text("Pasang Sekarang")
                                        }
                                        TextButton(
                                            onClick = onOpenUpdateSettings,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("home_update_details_button")
                                        ) {
                                            Text("Detail")
                                        }
                                    }
                                }
                            }

                            is AppUpdateDownloadState.PreparingInstall -> {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("home_update_preparing_button")
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Menyiapkan pemasang...")
                                }
                            }

                            else -> {
                                if (downloadState is AppUpdateDownloadState.Error) {
                                    Text(
                                        text = downloadState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.danger,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (!release.apkDownloadUrl.isNullOrBlank()) {
                                                onStartInAppUpdate()
                                            } else {
                                                onOpenUpdateDownload(release.preferredDownloadUrl)
                                            }
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("home_update_download_button")
                                    ) {
                                        Text(
                                            when {
                                                downloadState is AppUpdateDownloadState.Error &&
                                                    !release.apkDownloadUrl.isNullOrBlank() -> "Coba Unduh Ulang"
                                                !release.apkDownloadUrl.isNullOrBlank() -> "Update Sekarang"
                                                else -> "Unduh di GitHub"
                                            }
                                        )
                                    }
                                    TextButton(
                                        onClick = onOpenUpdateSettings,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("home_update_details_button")
                                    ) {
                                        Text("Detail")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1. Hero Status Hari Ini + Pill Singkat Penyangga & Kurang Pos
            item(key = "home_today_status") {
                TodayStatusCard(
                    todayEntries = todayEntries,
                    totalTarget = uiState.snapshot.totalTarget,
                    bufferBalance = uiState.snapshot.bufferBalance,
                    totalShortfall = uiState.totalShortfall,
                    onOpenCalendar = onOpenCashflowCalendar
                )
            }

            // 2. Kartu Input Pendapatan
            item(key = "home_input_card") {
                SectionCard {
                    Text(
                        text = "Pendapatan hari ini",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    MoneyInput(
                        valueDigits = uiState.incomeInput,
                        onValueDigitsChange = { next ->
                            lastGrossBeforeNetDeduction = null
                            onIncomeInputChange(next)
                        },
                        isLarge = true,
                        imeAction = ImeAction.Done,
                        onDone = {
                            focusManager.clearFocus()
                            if (!uiState.isProcessingTransaction) {
                                onDivideNowClick()
                            }
                        },
                        modifier = Modifier.testTag("income_amount_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val quickAdditions = remember {
                        listOf(
                            "+10rb" to 10_000L,
                            "+20rb" to 20_000L,
                            "+50rb" to 50_000L,
                            "+100rb" to 100_000L
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickAdditions.forEach { (label, delta) ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(role = Role.Button) {
                                        runCatching {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        }
                                        lastGrossBeforeNetDeduction = null
                                        val base = uiState.incomeInput.toLongOrNull() ?: 0L
                                        val next = (base + delta).coerceAtMost(999_999_999_999L)
                                        onIncomeInputChange(next.toString())
                                    }
                                    .testTag("quick_add_${delta}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        if (uiState.incomeInput.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(role = Role.Button) {
                                        lastGrossBeforeNetDeduction = null
                                        onIncomeInputChange("")
                                    }
                                    .testTag("quick_clear_income"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Hapus",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = sem.mutedText
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Target hari ini ${AllocationEngine.formatRupiah(uiState.snapshot.totalTarget)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText,
                        modifier = Modifier.testTag("home_target_hint")
                    )

                    if (selectedDateJualanTotal > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val enteredAmount = uiState.incomeInput.toLongOrNull() ?: 0L
                        val expectedNetIfApplied = lastGrossBeforeNetDeduction?.let { gross ->
                            (gross - selectedDateJualanTotal).coerceAtLeast(0L)
                        }
                        val isNetApplied = expectedNetIfApplied != null && enteredAmount == expectedNetIfApplied && enteredAmount > 0L
                        val previewNetProfit = enteredAmount - selectedDateJualanTotal

                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, sem.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_jualan_deduction_helper")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Modal jualan ${AllocationEngine.formatFriendlyDate(uiState.selectedDateIso)}: ${AllocationEngine.formatRupiah(selectedDateJualanTotal)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    when {
                                        isNetApplied -> {
                                            Text(
                                                text = "Nominal sudah dipotong modal (dari omzet ${AllocationEngine.formatRupiah(lastGrossBeforeNetDeduction ?: 0L)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sem.success
                                            )
                                        }
                                        enteredAmount > 0L && previewNetProfit > 0L -> {
                                            Text(
                                                text = "Laba bersih: ${AllocationEngine.formatRupiah(previewNetProfit)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sem.success,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        enteredAmount > 0L -> {
                                            Text(
                                                text = "Belum menutup modal (kurang ${AllocationEngine.formatRupiah(-previewNetProfit)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sem.warning,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                if (isNetApplied) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            lastGrossBeforeNetDeduction?.let { gross ->
                                                onIncomeInputChange(gross.toString())
                                            }
                                            lastGrossBeforeNetDeduction = null
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("restore_gross_income_button"),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text("Omzet", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else if (enteredAmount > 0L && previewNetProfit > 0L) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            lastGrossBeforeNetDeduction = enteredAmount
                                            onIncomeInputChange(previewNetProfit.toString())
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("apply_net_profit_button"),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "Pakai Laba",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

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
                            runCatching {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            }
                            focusManager.clearFocus()
                            onDivideNowClick()
                        },
                        enabled = !uiState.isProcessingTransaction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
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

            // 3. Hasil Pembagian (muncul setelah pengguna membagi pendapatan)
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
                            isProcessing = uiState.isProcessingTransaction,
                            onCoverFromBufferClick = onCoverFromBufferClick
                        )
                    }
                }
            }

            // Ruang aman agar konten terbawah tidak tertutup FAB Aksi Cepat
            item(key = "home_bottom_spacer") {
                Spacer(modifier = Modifier.height(76.dp))
            }
        }

        HomeQuickSpeedDialFab(
            expanded = isQuickMenuOpen,
            todayExpenseTotal = todayManualExpenseTotal,
            todayCashClose = todaySavedCashClose,
            onToggleExpanded = {
                focusManager.clearFocus()
                isQuickMenuOpen = !isQuickMenuOpen
            },
            onDismiss = { isQuickMenuOpen = false },
            onAddExpense = { showExpenseSheet = true },
            onOpenQuickAi = onOpenQuickExpenseAi,
            onOpenCashClose = { showCashCloseSheet = true },
            onOpenDailyNotes = onOpenDailyNotes
        )
    }
}

@Composable
private fun TodayStatusCard(
    todayEntries: List<DailyHistoryEntry>,
    totalTarget: Long,
    bufferBalance: Long,
    totalShortfall: Long,
    onOpenCalendar: () -> Unit
) {
    val todayGroup: DailyIncomeGroup? = remember(todayEntries, totalTarget) {
        AllocationEngine.groupHistoryByDate(todayEntries, totalTarget).firstOrNull()
    }
    val isReducedMotion = rememberReducedMotion()

    val heroBrush = when {
        todayGroup == null -> Brush.linearGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B))
        )
        todayGroup.isEnough -> Brush.linearGradient(
            colors = listOf(Color(0xFF0F2E22), Color(0xFF14532D))
        )
        else -> Brush.linearGradient(
            colors = listOf(Color(0xFF7F1D1D), Color(0xFF991B1B))
        )
    }
    val heroText = Color(0xFFF8FAFC)
    val heroMuted = Color(0xFFF8FAFC).copy(alpha = 0.78f)
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (isReducedMotion) snap() else MotionTokens.springStandard()
            )
            .clip(shape)
            .background(heroBrush)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.maxDimension * 0.42f,
                    center = Offset(size.width * 0.92f, size.height * 0.12f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = size.maxDimension * 0.25f,
                    center = Offset(size.width * 0.10f, size.height * 0.95f)
                )
            }
            .padding(20.dp)
            .testTag("today_status_card")
    ) {
        Column {
            if (todayGroup == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STATUS HARI INI",
                        style = MaterialTheme.typography.labelSmall,
                        color = heroMuted,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )
                    HeroCalendarShortcutButton(
                        heroText = heroText,
                        onClick = onOpenCalendar
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Belum dicatat hari ini",
                    style = MaterialTheme.typography.titleLarge,
                    color = heroText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Masukkan pendapatan di bawah untuk langsung membagi ke seluruh pos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = heroMuted
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Target harian",
                        style = MaterialTheme.typography.bodySmall,
                        color = heroMuted
                    )
                    AnimatedMoneyText(
                        amount = totalTarget,
                        color = heroText,
                        fontSize = 15.sp
                    )
                }
            } else {
                val todayIncome = todayGroup.totalIncome
                val shortAmount = todayGroup.totalShortage
                val isEnough = todayGroup.isEnough
                val rawRatio = if (totalTarget > 0L) {
                    (todayIncome.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val animatedRatio by animateFloatAsState(
                    targetValue = rawRatio,
                    animationSpec = if (isReducedMotion) {
                        snap()
                    } else {
                        tween(durationMillis = 450, easing = MotionTokens.EaseSmooth)
                    },
                    label = "today_target_ratio"
                )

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
                            tint = heroText,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "STATUS HARI INI",
                            style = MaterialTheme.typography.labelSmall,
                            color = heroMuted,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (todayGroup.entries.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${todayGroup.entries.size} kali catat",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = heroText,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        HeroCalendarShortcutButton(
                            heroText = heroText,
                            onClick = onOpenCalendar
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val statusHeadline = if (isEnough) "Cukup" else "Kurang ${AllocationEngine.formatRupiah(shortAmount)}"
                AnimatedContent(
                    targetState = statusHeadline,
                    transitionSpec = {
                        if (isReducedMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(MotionTokens.tweenSmooth(200)) togetherWith fadeOut(MotionTokens.tweenExit(120))
                        }
                    },
                    label = "today_status_headline"
                ) { headline ->
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.displaySmall,
                        color = heroText
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = { animatedRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pendapatan hari ini",
                        style = MaterialTheme.typography.bodySmall,
                        color = heroMuted
                    )
                    AnimatedMoneyText(
                        amount = todayIncome,
                        color = heroText,
                        fontSize = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_buffer_tile")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text(
                            text = "Dana Penyangga",
                            style = MaterialTheme.typography.labelSmall,
                            color = heroMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        AnimatedMoneyText(
                            amount = bufferBalance,
                            color = heroText,
                            fontSize = 14.sp
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (totalShortfall > 0L) {
                        Color(0xFFEF4444).copy(alpha = 0.28f)
                    } else {
                        Color.White.copy(alpha = 0.10f)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_shortfall_tile")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text(
                            text = "Kurang Pos",
                            style = MaterialTheme.typography.labelSmall,
                            color = heroMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        AnimatedMoneyText(
                            amount = totalShortfall,
                            color = heroText,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCalendarShortcutButton(
    heroText: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = "Buka kalender arus kas",
                onClick = onClick
            )
            .testTag("home_open_calendar_button"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Buka kalender arus kas",
                    tint = heroText,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Kalender",
                    style = MaterialTheme.typography.labelSmall,
                    color = heroText,
                    fontWeight = FontWeight.SemiBold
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
    isProcessing: Boolean,
    onCoverFromBufferClick: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()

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
        Spacer(modifier = Modifier.height(10.dp))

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

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            result.rows.forEachIndexed { idx, row ->
                val isShort = row.shortage > 0L
                val rawProgress = if (row.target > 0L) {
                    (row.filled.toFloat() / row.target.toFloat()).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val progress by animateFloatAsState(
                    targetValue = rawProgress,
                    animationSpec = tween(durationMillis = if (isReducedMotion) 0 else 380),
                    label = "alloc_row_progress_${row.posId}"
                )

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
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (isShort) sem.danger else sem.success,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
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
                enabled = !isProcessing,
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
