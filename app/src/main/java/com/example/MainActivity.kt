package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.FirebaseFinancialAdviceService
import com.example.ai.configureAppCheck
import com.example.data.local.AppDatabase
import com.example.data.repository.AturDuitRepository
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.FiredReminderAlert
import com.example.notification.AndroidNotificationPlatformAdapter
import com.example.notification.NotificationService
import com.example.security.AndroidAppLockStorage
import com.example.security.AndroidBiometricPlatformAdapter
import com.example.security.AppLockService
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.FloatingGlassBottomNav
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.PageHeader
import com.example.ui.components.appNavItems
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockScreenOverlay
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AturDuitTheme
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.AturDuitViewModel
import com.example.ui.viewmodel.UiMessageEvent

class MainActivity : ComponentActivity() {

    private lateinit var biometricAdapter: AndroidBiometricPlatformAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val db = AppDatabase.getInstance(applicationContext)
        val repository = AturDuitRepository(db)
        val notificationService = NotificationService(
            platform = AndroidNotificationPlatformAdapter(applicationContext),
            remindersLoader = { repository.getRemindersOnce() },
            onCheckTimestampUpdated = { millis -> repository.updateLastReminderCheckMillis(millis) }
        )
        biometricAdapter = AndroidBiometricPlatformAdapter(applicationContext).apply {
            bindActivityContext(this@MainActivity)
        }
        val appLockService = AppLockService(
            storage = AndroidAppLockStorage(applicationContext),
            biometric = biometricAdapter
        )
        val financialAdviceService = FirebaseFinancialAdviceService()

        setContent {
            AturDuitTheme {
                val viewModel: AturDuitViewModel = viewModel(
                    factory = AturDuitViewModel.Factory(
                        repository = repository,
                        notificationService = notificationService,
                        appLockService = appLockService,
                        financialAdviceProvider = financialAdviceService
                    )
                )
                AturDuitApp(viewModel = viewModel)
            }
        }
    }

    override fun onDestroy() {
        if (::biometricAdapter.isInitialized) {
            biometricAdapter.bindActivityContext(null)
        }
        super.onDestroy()
    }
}

@Composable
fun AturDuitApp(viewModel: AturDuitViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshNotificationPermission()
        if (granted) {
            viewModel.notifyMessage("Izin notifikasi berhasil diaktifkan.")
        } else {
            viewModel.notifyMessage("Izin notifikasi ditolak. Banner dalam aplikasi tetap aktif.")
        }
    }

    DisposableEffect(viewModel, lifecycleOwner, context) {
        viewModel.bindBiometricActivityContext(context)
        viewModel.notificationService.bindPermissionRequester {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.refreshNotificationPermission()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.refreshNotificationPermission()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? ComponentActivity
                    if (activity?.isChangingConfigurations != true) {
                        viewModel.onAppBackgrounded()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.notificationService.bindPermissionRequester(null)
            viewModel.bindBiometricActivityContext(null)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiMessageEvent.ShowMessage -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiMessageEvent.ShowUndoExpenseSaved -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Urungkan",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoSavedDailyExpense(event.expenseId)
                    }
                }
            }
        }
    }

    BackHandler(enabled = !uiState.appLockState.isLocked && uiState.activeTab != AppTab.Home) {
        if (uiState.activeTab == AppTab.Settings) {
            viewModel.navigateBackFromSettings()
        } else {
            viewModel.selectTab(AppTab.Home)
        }
    }

    if (!uiState.appLockState.isLocked && uiState.missedRemindersOnLaunch.isNotEmpty()) {
        MissedRemindersDialog(
            missed = uiState.missedRemindersOnLaunch,
            onDismiss = viewModel::dismissMissedRemindersDialog,
            onOpenReminders = {
                viewModel.dismissMissedRemindersDialog()
                viewModel.selectTab(AppTab.Reminders)
            }
        )
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Cadangan JSON (termasuk pengingat) berhasil disimpan.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal menyimpan file JSON.")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportHistoryCsv().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Riwayat CSV berhasil diekspor.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal mengekspor file CSV.")
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                }
                if (content != null) {
                    viewModel.importBackupJson(content)
                } else {
                    viewModel.notifyMessage("File cadangan kosong atau tidak terbaca.")
                }
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal membaca file cadangan JSON.")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.onUserInteraction()
                    }
                }
            }
    ) {
        val urgentReminderCount = remember(uiState.reminders, uiState.reminderCheckNowMillis) {
            ReminderEngine.countUrgentReminders(
                reminders = uiState.reminders,
                nowMillis = uiState.reminderCheckNowMillis
            )
        }
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val showFloatingBottomNav = !useRail && !isImeVisible && uiState.activeTab != AppTab.Settings

            CompositionLocalProvider(
                LocalFloatingNavBottomPadding provides if (useRail || uiState.activeTab == AppTab.Settings) {
                    24.dp
                } else {
                    FloatingBottomNavTotalHeight + 24.dp
                }
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(bottom = if (showFloatingBottomNav) 88.dp else 0.dp)
                        )
                    },
                    topBar = {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PageHeader(
                                title = uiState.activeTab.label,
                                isSettingsScreen = uiState.activeTab == AppTab.Settings,
                                onOpenSettings = { viewModel.selectTab(AppTab.Settings) },
                                onNavigateBack = viewModel::navigateBackFromSettings
                            )
                            AnimatedVisibility(
                                visible = uiState.activeBannerAlert != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                uiState.activeBannerAlert?.let { alert ->
                                    InAppReminderBanner(
                                        alert = alert,
                                        onOpenReminders = {
                                            viewModel.dismissBannerAlert()
                                            viewModel.selectTab(AppTab.Reminders)
                                        },
                                        onDismiss = viewModel::dismissBannerAlert
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .navigationBarsPadding()
                            ) {
                                appNavItems.forEach { item ->
                                    val selected = uiState.activeTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            val showBadge = item.tab == AppTab.Reminders && urgentReminderCount > 0
                                            BadgedBox(
                                                badge = {
                                                    if (showBadge) {
                                                        Badge(containerColor = Color(0xFFFF3B30)) {
                                                            Text(
                                                                text = if (urgentReminderCount > 99) "99+" else urgentReminderCount.toString(),
                                                                color = Color.White,
                                                                fontSize = 12.sp
                                                            )
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = 660.dp)
                                    .fillMaxWidth()
                            ) {
                                when (uiState.activeTab) {
                                    AppTab.Home -> HomeScreen(
                                        uiState = uiState,
                                        onDateChange = viewModel::updateSelectedDate,
                                        onIncomeInputChange = viewModel::updateIncomeInput,
                                        onDivideNowClick = viewModel::divideIncomeNow,
                                        onCoverFromBufferClick = viewModel::coverShortfallsFromBuffer,
                                        onOpenTodayExpenses = viewModel::openTodayExpensesInReports,
                                        onSaveDailyExpense = viewModel::saveDailyExpense,
                                        onRequestAiAdvice = viewModel::requestPersonalizedFinancialAdvice
                                    )

                                    AppTab.Positions -> PositionsScreen(
                                        uiState = uiState,
                                        onSpendConfirm = viewModel::spendFromPos,
                                        onSavePosition = viewModel::savePosition,
                                        onDeletePosition = viewModel::deletePosition
                                    )

                                    AppTab.Reminders -> RemindersScreen(
                                        uiState = uiState,
                                        onFilterChange = viewModel::setReminderFilter,
                                        onSaveReminder = viewModel::saveReminder,
                                        onToggleStatus = viewModel::toggleReminderStatus,
                                        onDeleteReminder = viewModel::deleteReminder,
                                        onRecordPayment = viewModel::recordInstallmentPayment
                                    )

                                    AppTab.Reports -> ReportsScreen(
                                        uiState = uiState,
                                        onSelectSegment = viewModel::selectReportSegment,
                                        onSelectPeriodMode = viewModel::setReportPeriodMode,
                                        onShiftPeriod = viewModel::shiftReportPeriod,
                                        onSelectWeekByDate = viewModel::selectReportWeekByDate,
                                        onSelectMonth = viewModel::selectReportMonth,
                                        onEditHistoryEntry = viewModel::updateHistoryEntry,
                                        onDeleteHistoryEntry = viewModel::deleteHistoryEntry,
                                        onDeleteExpense = viewModel::deleteExpenseEntry,
                                        onShiftExpenseMonth = viewModel::shiftExpenseMonth,
                                        onExpenseTypeFilterChange = viewModel::setExpenseTypeFilter,
                                        onExpenseCategoryFilterChange = viewModel::setExpenseCategoryFilter,
                                        onSaveDailyExpense = viewModel::saveDailyExpense,
                                        onDeleteDailyExpense = viewModel::deleteDailyExpense
                                    )

                                    AppTab.Settings -> SettingsScreen(
                                        uiState = uiState,
                                        onSaveGeneralSettings = viewModel::saveGeneralSettings,
                                        onAddExpenseCategory = viewModel::addExpenseCategory,
                                        onRenameExpenseCategory = viewModel::renameExpenseCategory,
                                        onDeleteExpenseCategory = viewModel::deleteExpenseCategory,
                                        onRequestNotificationPermission = viewModel::requestNotificationPermission,
                                        onEnableAppLock = viewModel::enableAppLock,
                                        onDisableAppLock = viewModel::disableAppLock,
                                        onChangeAppPin = viewModel::changeAppPin,
                                        onSetAutoLockTimeout = viewModel::setAutoLockTimeout,
                                        onRegisterBiometric = viewModel::registerBiometric,
                                        onUnregisterBiometric = viewModel::unregisterBiometric,
                                        onExportJsonClick = {
                                            exportJsonLauncher.launch("cadangan-atur-duit-${AllocationEngine.todayIso()}.json")
                                        },
                                        onExportCsvClick = {
                                            exportCsvLauncher.launch("riwayat-atur-duit-${AllocationEngine.todayIso()}.csv")
                                        },
                                        onImportJsonClick = {
                                            importJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                        onResetAllData = viewModel::resetAllData,
                                        onRunBuiltInTests = viewModel::runBuiltInTests
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Navigasi bawah mengambang bergaya iOS Glassmorphism (4 tab utama)
            AnimatedVisibility(
                visible = showFloatingBottomNav,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                FloatingGlassBottomNav(
                    items = appNavItems,
                    activeTab = uiState.activeTab,
                    reminderBadgeCount = urgentReminderCount,
                    onSelectTab = viewModel::selectTab
                )
            }
        }

        // Layar Kunci Penuh (tampil saat dibuka atau kembali dari latar belakang sesuai opsi)
        if (uiState.appLockState.isLocked) {
            LockScreenOverlay(
                lockState = uiState.appLockState,
                lockErrorMessage = uiState.lockErrorMessage,
                lockoutRemainingSeconds = uiState.lockoutRemainingSeconds,
                onSubmitPin = viewModel::submitUnlockPin,
                onBiometricClick = viewModel::unlockWithBiometric
            )
        }
    }
}

@Composable
private fun InAppReminderBanner(
    alert: FiredReminderAlert,
    onOpenReminders: () -> Unit,
    onDismiss: () -> Unit
) {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("in_app_reminder_banner"),
        color = sem.warningContainer,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "Pengingat tiba",
                tint = sem.warning,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pengingat: ${alert.reminder.judul}",
                    style = MaterialTheme.typography.titleSmall,
                    color = sem.onWarningContainer,
                    fontWeight = FontWeight.Bold
                )
                val debtInfo = if (alert.reminder.jenis.isDebtOrReceivable) {
                    val person = if (alert.reminder.namaOrang.isNotBlank()) "${alert.reminder.namaOrang} • " else ""
                    "$person Sisa ${AllocationEngine.formatRupiah(alert.reminder.sisa)} • "
                } else {
                    ""
                }
                Text(
                    text = "${debtInfo.trimStart()}${alert.reminder.jenis.label} • ${alert.offset.label} (${alert.reminder.jam})",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.onWarningContainer
                )
            }
            TextButton(onClick = onOpenReminders) {
                Text("Lihat", fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup banner pengingat",
                    tint = sem.onWarningContainer
                )
            }
        }
    }
}

@Composable
private fun MissedRemindersDialog(
    missed: List<FiredReminderAlert>,
    onDismiss: () -> Unit,
    onOpenReminders: () -> Unit
) {
    val sem = LocalSemanticColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Pengingat Terlewat (${missed.size})")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Berikut pengingat yang waktunya terlewat sejak aplikasi terakhir dibuka:",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                missed.forEach { alert ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = sem.dangerContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = alert.reminder.judul,
                                style = MaterialTheme.typography.titleSmall,
                                color = sem.onDangerContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${alert.reminder.jenis.label} • ${AllocationEngine.formatFriendlyDate(alert.reminder.tanggalJatuhTempo)} ${alert.reminder.jam} (${alert.offset.label})",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onDangerContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpenReminders) {
                Text("Buka Pengingat")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}
