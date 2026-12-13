package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AndroidAiConfigStorage
import com.example.ai.FirebaseAiQuickExpenseService
import com.example.ai.FirebaseFinancialAdviceService
import com.example.ai.configureAppCheck
import com.example.data.local.AppDatabase
import com.example.data.repository.AturDuitRepository
import com.example.domain.AllocationEngine
import com.example.domain.AppUpdateEngine
import com.example.domain.GuideActionRoute
import com.example.domain.RecurringAndCashCloseEngine
import com.example.domain.ReleaseApkAsset
import com.example.domain.ReminderEngine
import com.example.domain.model.FiredReminderAlert
import com.example.notification.AndroidNotificationPlatformAdapter
import com.example.notification.AndroidReminderAlarmScheduler
import com.example.notification.NotificationService
import com.example.report.PdfReportGenerator
import com.example.security.AndroidAppLockStorage
import com.example.security.AndroidBiometricPlatformAdapter
import com.example.security.AppLockService
import com.example.ui.components.AndroidOnboardingStorage
import com.example.ui.components.AppLaunchIntroOverlay
import com.example.ui.components.DailyCashCloseSheet
import com.example.ui.components.ExitAppConfirmationDialog
import com.example.ui.components.FloatingBottomNavTotalHeight
import com.example.ui.components.FloatingGlassBottomNav
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.OnboardingOverlay
import com.example.ui.components.PageHeader
import com.example.ui.components.Sidebar
import com.example.ui.components.appNavItems
import com.example.ui.components.rememberReducedMotion
import com.example.ui.screens.AiQuickExpenseScreen
import com.example.ui.screens.AppGuideScreen
import com.example.ui.screens.DailyNotesScreen
import com.example.ui.screens.DebtsReceivablesScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.GlobalSearchScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockScreenOverlay
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.AndroidThemePreferenceStorage
import com.example.ui.theme.AturDuitTheme
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.resolveIsDarkTheme
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.AturDuitViewModel
import com.example.ui.viewmodel.SettingsSection
import com.example.ui.viewmodel.UiMessageEvent
import com.example.update.AndroidAppUpdateDownloader
import com.example.update.AndroidAppUpdateStorage
import com.example.update.AppUpdateArchiveCheckResult
import com.example.update.AppUpdateConflictState
import com.example.update.AppUpdateDownloadState
import com.example.update.AppUpdateInstaller
import com.example.update.AppUpdateStatus
import com.example.update.GitHubAppUpdateChecker
import com.example.widget.AndroidWidgetPlatformCoordinator
import com.example.widget.AturDuitWidgetProvider
import com.example.widget.WidgetSnapshotCache

class MainActivity : ComponentActivity() {

    private lateinit var biometricAdapter: AndroidBiometricPlatformAdapter
    private val widgetActionState = mutableStateOf<String?>(null)
    private val notificationReminderTypeState = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        val incomingAction = extractWidgetAction(intent)
        if (incomingAction != null) {
            widgetActionState.value = incomingAction
        }
        val incomingNotificationType = extractNotificationReminderType(intent)
        if (incomingNotificationType != null) {
            notificationReminderTypeState.value = incomingNotificationType
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)
        widgetActionState.value = extractWidgetAction(intent)
        notificationReminderTypeState.value = extractNotificationReminderType(intent)
        enableEdgeToEdge()

        val db = AppDatabase.getInstance(applicationContext)
        val repository = AturDuitRepository(db)
        val notificationService = NotificationService(
            platform = AndroidNotificationPlatformAdapter(applicationContext),
            remindersLoader = { repository.getRemindersOnce() },
            onCheckTimestampUpdated = { millis -> repository.updateLastReminderCheckMillis(millis) },
            alarmScheduler = AndroidReminderAlarmScheduler(applicationContext)
        )
        biometricAdapter = AndroidBiometricPlatformAdapter(applicationContext).apply {
            bindActivityContext(this@MainActivity)
        }
        val appLockService = AppLockService(
            storage = AndroidAppLockStorage(applicationContext),
            biometric = biometricAdapter
        )
        val aiConfigStorage = AndroidAiConfigStorage(applicationContext)
        val financialAdviceService = FirebaseFinancialAdviceService(aiConfigStorage)
        val aiQuickExpenseService = FirebaseAiQuickExpenseService(aiConfigStorage)
        val themePreferenceStorage = AndroidThemePreferenceStorage(applicationContext)
        val appUpdateStorage = AndroidAppUpdateStorage(applicationContext)
        val preferDebugApkProvider = { AppUpdateInstaller.isInstalledAppDebugSigned(applicationContext) }
        val appUpdateChecker = GitHubAppUpdateChecker(defaultPreferDebugProvider = preferDebugApkProvider)
        val appUpdateDownloader = AndroidAppUpdateDownloader(applicationContext)
        val widgetCoordinator = AndroidWidgetPlatformCoordinator(applicationContext)

        setContent {
            val viewModel: AturDuitViewModel = viewModel(
                factory = AturDuitViewModel.Factory(
                    repository = repository,
                    notificationService = notificationService,
                    appLockService = appLockService,
                    aiConfigStorage = aiConfigStorage,
                    financialAdviceProvider = financialAdviceService,
                    aiQuickExpenseProvider = aiQuickExpenseService,
                    themePreferenceStorage = themePreferenceStorage,
                    appUpdateStorage = appUpdateStorage,
                    appUpdateChecker = appUpdateChecker,
                    appUpdateDownloader = appUpdateDownloader,
                    preferDebugApkProvider = preferDebugApkProvider,
                    onSnapshotSynced = { snapshot ->
                        WidgetSnapshotCache.saveAndNotifySnapshot(applicationContext, snapshot)
                    },
                    onRemindersSynced = { reminders ->
                        WidgetSnapshotCache.saveAndNotifyReminders(applicationContext, reminders)
                    },
                    onNotesSynced = { notes ->
                        WidgetSnapshotCache.saveAndNotifyNotes(applicationContext, notes)
                    },
                    widgetCoordinator = widgetCoordinator
                )
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val effectiveDarkTheme = resolveIsDarkTheme(
                themeMode = uiState.themeMode,
                isSystemDark = isSystemInDarkTheme()
            )
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !effectiveDarkTheme
                    controller.isAppearanceLightNavigationBars = !effectiveDarkTheme
                }
            }
            AturDuitTheme(darkTheme = effectiveDarkTheme) {
                AturDuitApp(
                    viewModel = viewModel,
                    widgetAction = widgetActionState.value,
                    onWidgetActionConsumed = {
                        widgetActionState.value = null
                        intent?.removeExtra(AturDuitWidgetProvider.EXTRA_WIDGET_ACTION)
                    },
                    notificationReminderType = notificationReminderTypeState.value,
                    onNotificationIntentConsumed = {
                        notificationReminderTypeState.value = null
                        intent?.removeExtra(AndroidNotificationPlatformAdapter.EXTRA_NOTIFICATION_REMINDER_TYPE)
                        intent?.removeExtra(AndroidNotificationPlatformAdapter.EXTRA_NOTIFICATION_REMINDER_ID)
                    }
                )
            }
        }
    }

    private fun extractWidgetAction(launchIntent: Intent?): String? {
        return launchIntent?.getStringExtra(AturDuitWidgetProvider.EXTRA_WIDGET_ACTION)
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractNotificationReminderType(launchIntent: Intent?): String? {
        return launchIntent?.getStringExtra(AndroidNotificationPlatformAdapter.EXTRA_NOTIFICATION_REMINDER_TYPE)
            ?.takeIf { it.isNotBlank() }
    }

    override fun onDestroy() {
        if (::biometricAdapter.isInitialized) {
            biometricAdapter.bindActivityContext(null)
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AturDuitApp(
    viewModel: AturDuitViewModel,
    widgetAction: String? = null,
    onWidgetActionConsumed: () -> Unit = {},
    notificationReminderType: String? = null,
    onNotificationIntentConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isReducedMotion = rememberReducedMotion()
    val onboardingStorage = remember(context) {
        AndroidOnboardingStorage(context.applicationContext)
    }
    var showOnboarding by remember {
        mutableStateOf(!onboardingStorage.hasSeenOnboarding())
    }
    var showLaunchIntro by rememberSaveable {
        mutableStateOf(!isReducedMotion)
    }
    var isActivityResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var showExitDialog by remember { mutableStateOf(false) }
    var isExitingApp by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val triggerReadyApkInstall: (String) -> Unit = { apkPath ->
        val currentTag = (uiState.appUpdateDownloadState as? AppUpdateDownloadState.ReadyToInstall)?.tagName
            ?: (uiState.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)?.release?.tagName
            ?: uiState.appUpdateConfig.downloadedTagName
        val currentFileName = (uiState.appUpdateDownloadState as? AppUpdateDownloadState.ReadyToInstall)?.fileName
            ?: uiState.appUpdateConfig.downloadedFileName.ifBlank { File(apkPath).name }

        val file = File(apkPath)
        if (!file.isFile || file.length() <= 0L) {
            viewModel.reportUpdateArchiveError("Berkas APK pembaruan tidak ditemukan. Silakan unduh ulang.")
        } else if (!AppUpdateInstaller.canRequestPackageInstalls(context)) {
            viewModel.markPendingInstallPermission(currentTag)
            val opened = AppUpdateInstaller.openUnknownSourcesSettings(context)
            if (opened) {
                viewModel.notifyMessage(
                    "Aktifkan izin 'Dari sumber ini' lalu kembali ke aplikasi untuk melanjutkan pemasangan."
                )
            } else {
                viewModel.notifyMessage(
                    "Buka Pengaturan HP dan izinkan pemasangan aplikasi tidak dikenal untuk Atur Duit Harian."
                )
            }
        } else {
            when (val compatibility = AppUpdateInstaller.inspectApkCompatibility(context, apkPath)) {
                is AppUpdateArchiveCheckResult.InvalidArchive -> {
                    viewModel.reportUpdateArchiveError(compatibility.reason)
                }
                is AppUpdateArchiveCheckResult.SignatureMismatch -> {
                    val currentRelease = (uiState.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)?.release
                    val alternateAsset = currentRelease?.findAlternateApkAsset(currentFileName)
                    val installedVariantLabel = if (AppUpdateInstaller.isInstalledAppDebugSigned(context)) {
                        "Debug"
                    } else {
                        "Release"
                    }
                    val reason = if (alternateAsset != null) {
                        "Tanda tangan digital $currentFileName berbeda dengan aplikasi terpasang (sertifikat $installedVariantLabel). Rilis ini menyediakan varian ${alternateAsset.variant.label} (${alternateAsset.fileName}) yang dapat dipasang langsung tanpa menghapus data."
                    } else {
                        "Tanda tangan digital $currentFileName berbeda dengan aplikasi terpasang (sertifikat $installedVariantLabel). Android melarang menimpa aplikasi dengan sertifikat berbeda agar data tetap aman."
                    }
                    viewModel.showUpdateConflict(
                        AppUpdateConflictState(
                            tagName = currentTag.ifBlank { "v${compatibility.apkVersionName}" },
                            fileName = currentFileName,
                            filePath = apkPath,
                            isSignatureMismatch = true,
                            installedVersionName = compatibility.installedVersionName,
                            installedVersionCode = compatibility.installedVersionCode,
                            apkVersionName = compatibility.apkVersionName,
                            apkVersionCode = compatibility.apkVersionCode,
                            reasonMessage = reason,
                            alternateAsset = alternateAsset
                        )
                    )
                }
                is AppUpdateArchiveCheckResult.VersionNotNewer -> {
                    viewModel.showUpdateConflict(
                        AppUpdateConflictState(
                            tagName = currentTag.ifBlank { "v${compatibility.apkVersionName}" },
                            fileName = currentFileName,
                            filePath = apkPath,
                            isSignatureMismatch = false,
                            installedVersionName = compatibility.installedVersionName,
                            installedVersionCode = compatibility.installedVersionCode,
                            apkVersionName = compatibility.apkVersionName,
                            apkVersionCode = compatibility.apkVersionCode,
                            reasonMessage = "Nomor build APK rilis (${compatibility.apkVersionName} • Build ${compatibility.apkVersionCode}) tidak lebih baru dari versi yang terpasang (${compatibility.installedVersionName} • Build ${compatibility.installedVersionCode})."
                        )
                    )
                }
                AppUpdateArchiveCheckResult.Compatible -> {
                    viewModel.clearPendingInstallPermission()
                    viewModel.setUpdatePreparingInstall(
                        tagName = currentTag,
                        fileName = currentFileName,
                        filePath = apkPath
                    )
                    coroutineScope.launch {
                        val sessionResult = AppUpdateInstaller.startPackageInstallerSession(context, apkPath)
                        if (sessionResult.isFailure) {
                            viewModel.resetPreparingInstallToReady()
                            val fallback = AppUpdateInstaller.launchFallbackActionViewInstaller(context, apkPath)
                            if (fallback.isFailure) {
                                viewModel.notifyMessage(
                                    sessionResult.exceptionOrNull()?.message
                                        ?: "Tidak dapat membuka pemasang APK sistem pada perangkat ini."
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(showLaunchIntro, isReducedMotion) {
        if (showLaunchIntro) {
            if (!isReducedMotion) {
                delay(560L)
            }
            showLaunchIntro = false
        }
    }

    LaunchedEffect(uiState.appLockState.isLocked) {
        if (uiState.appLockState.isLocked) {
            showExitDialog = false
        }
    }

    LaunchedEffect(widgetAction) {
        if (!widgetAction.isNullOrBlank()) {
            viewModel.handleWidgetLaunchAction(widgetAction)
            onWidgetActionConsumed()
        }
    }

    LaunchedEffect(notificationReminderType) {
        if (!notificationReminderType.isNullOrBlank()) {
            viewModel.handleNotificationLaunchIntent(notificationReminderType)
            onNotificationIntentConsumed()
        }
    }

    LaunchedEffect(
        showLaunchIntro,
        isActivityResumed,
        uiState.appLockState.isLocked,
        uiState.appLockState.canUseBiometricUnlock,
        uiState.lockSessionId,
        uiState.hasAutoPromptedBiometricForSession
    ) {
        if (!showLaunchIntro &&
            isActivityResumed &&
            uiState.appLockState.isLocked &&
            uiState.appLockState.canUseBiometricUnlock &&
            !uiState.hasAutoPromptedBiometricForSession
        ) {
            if (!isReducedMotion) {
                delay(120L)
            }
            viewModel.triggerAutoBiometricPromptIfEligible()
        }
    }

    LaunchedEffect(isExitingApp, isReducedMotion) {
        if (isExitingApp) {
            if (!isReducedMotion) {
                delay(230L)
            }
            val activity = context as? Activity
            activity?.finish()
            if (activity != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
                } else {
                    @Suppress("DEPRECATION")
                    activity.overridePendingTransition(0, 0)
                }
            }
        }
    }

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
                Lifecycle.Event.ON_RESUME -> {
                    isActivityResumed = true
                    viewModel.refreshNotificationPermission()
                    viewModel.refreshWidgetSettings()
                    if (AppUpdateInstaller.canRequestPackageInstalls(context)) {
                        val resumePath = viewModel.consumePendingInstallIfReady()
                        if (resumePath != null) {
                            triggerReadyApkInstall(resumePath)
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isActivityResumed = false
                }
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

    BackHandler(
        enabled = !uiState.appLockState.isLocked &&
            !showOnboarding &&
            uiState.canHandleBackNavigation
    ) {
        viewModel.navigateBack()
    }

    BackHandler(
        enabled = !uiState.appLockState.isLocked &&
            !uiState.canHandleBackNavigation &&
            !showLaunchIntro &&
            !isExitingApp &&
            !showOnboarding &&
            uiState.activeCashCloseDateIso == null &&
            !showExitDialog
    ) {
        showExitDialog = true
    }

    if (!uiState.appLockState.isLocked && uiState.missedRemindersOnLaunch.isNotEmpty()) {
        MissedRemindersDialog(
            missed = uiState.missedRemindersOnLaunch,
            onDismiss = viewModel::dismissMissedRemindersDialog,
            onOpenReminders = {
                val firstDebt = uiState.missedRemindersOnLaunch.firstOrNull { it.reminder.jenis.isDebtOrReceivable }
                val allDebts = uiState.missedRemindersOnLaunch.all { it.reminder.jenis.isDebtOrReceivable }
                viewModel.dismissMissedRemindersDialog()
                if (allDebts && firstDebt != null) {
                    viewModel.openDebtsAndReceivables(firstDebt.reminder.jenis)
                } else {
                    viewModel.selectTab(AppTab.Tasks)
                }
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
                viewModel.notifyMessage("Cadangan JSON (termasuk pengingat & catatan) berhasil disimpan.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal menyimpan file JSON.")
            }
        }
    }

    val activeConflict = uiState.appUpdateConflict
    if (!uiState.appLockState.isLocked && activeConflict != null) {
        val releaseHtmlUrl = (uiState.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)
            ?.release
            ?.htmlUrl
            ?.takeIf { it.isNotBlank() }
            ?: AppUpdateEngine.DEFAULT_RELEASES_PAGE_URL
        AppUpdateConflictDialog(
            conflict = activeConflict,
            onSwitchToAlternateApk = activeConflict.alternateAsset?.let { altAsset ->
                {
                    viewModel.switchToAlternateApkAndUpdate(
                        asset = altAsset,
                        onOpenBrowserFallback = { url ->
                            openExternalUrl(context, url) { msg ->
                                viewModel.notifyMessage(msg)
                            }
                        },
                        onReadyToInstall = { path ->
                            triggerReadyApkInstall(path)
                        }
                    )
                }
            },
            onRedownloadApk = {
                viewModel.redownloadCurrentUpdate(
                    onOpenBrowserFallback = { url ->
                        openExternalUrl(context, url) { msg ->
                            viewModel.notifyMessage(msg)
                        }
                    },
                    onReadyToInstall = { path ->
                        triggerReadyApkInstall(path)
                    }
                )
            },
            onOpenReleasesPage = {
                viewModel.dismissUpdateConflict()
                openExternalUrl(context, releaseHtmlUrl) { msg ->
                    viewModel.notifyMessage(msg)
                }
            },
            onExportBackup = {
                exportJsonLauncher.launch("cadangan-atur-duit-${AllocationEngine.todayIso()}.json")
            },
            onDismiss = viewModel::dismissUpdateConflict
        )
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

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                val periodLabel = viewModel.uiState.value.activeReportDateRange.displayLabel
                val bodyText = viewModel.buildActivePeriodReportText()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    PdfReportGenerator.writeTextReportPdf(
                        outputStream = out,
                        title = "Laporan Atur Duit Harian • $periodLabel",
                        bodyText = bodyText
                    )
                }
                viewModel.notifyMessage("Laporan PDF berhasil disimpan.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal menyimpan file PDF.")
            }
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.buildActivePeriodReportText().toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyMessage("Ringkasan laporan TXT berhasil disimpan.")
            } catch (_: Exception) {
                viewModel.notifyMessage("Gagal menyimpan file teks laporan.")
            }
        }
    }

    val isContentRevealed = !showLaunchIntro && !uiState.appLockState.isLocked && !isExitingApp
    val shellScale by animateFloatAsState(
        targetValue = when {
            isReducedMotion -> 1f
            isExitingApp -> 0.94f
            isContentRevealed -> 1f
            else -> 0.97f
        },
        animationSpec = if (isReducedMotion) {
            snap()
        } else if (isExitingApp) {
            MotionTokens.tweenSmooth(220)
        } else {
            MotionTokens.tweenSmooth(280)
        },
        label = "app_shell_scale"
    )
    val shellAlpha by animateFloatAsState(
        targetValue = when {
            isReducedMotion && isExitingApp -> 0f
            isReducedMotion -> 1f
            isExitingApp -> 0f
            isContentRevealed -> 1f
            else -> 0f
        },
        animationSpec = if (isReducedMotion) {
            snap()
        } else if (isExitingApp) {
            MotionTokens.tweenExit(210)
        } else {
            MotionTokens.tweenSmooth(240)
        },
        label = "app_shell_alpha"
    )
    val exitOffsetY by animateDpAsState(
        targetValue = if (isExitingApp && !isReducedMotion) 24.dp else 0.dp,
        animationSpec = if (isReducedMotion) snap() else MotionTokens.tweenSmooth(220),
        label = "app_exit_offset_y"
    )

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
        val urgentTaskCount = remember(uiState.reminders, uiState.reminderCheckNowMillis) {
            ReminderEngine.countUrgentTasks(
                reminders = uiState.reminders,
                nowMillis = uiState.reminderCheckNowMillis
            )
        }
        val urgentDebtCount = remember(uiState.reminders, uiState.reminderCheckNowMillis) {
            ReminderEngine.countUrgentDebtsAndReceivables(
                reminders = uiState.reminders,
                nowMillis = uiState.reminderCheckNowMillis
            )
        }
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = shellScale
                    scaleY = shellScale
                    alpha = shellAlpha
                    translationY = exitOffsetY.toPx()
                }
        ) {
            val useRail = maxWidth >= 600.dp
            val showFloatingBottomNav = !useRail && !isImeVisible && !uiState.isSecondaryScreen

            CompositionLocalProvider(
                LocalFloatingNavBottomPadding provides if (useRail || uiState.isSecondaryScreen) {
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
                                title = uiState.currentDestination.headerTitle,
                                isSecondaryScreen = uiState.isSecondaryScreen,
                                onOpenMenu = viewModel::openSidebar,
                                onNavigateBack = viewModel::navigateBack,
                                onOpenSearch = if (uiState.currentDestination != AppDestination.GlobalSearch) {
                                    viewModel::openGlobalSearch
                                } else {
                                    null
                                }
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
                                            if (alert.reminder.jenis.isDebtOrReceivable) {
                                                viewModel.openDebtsAndReceivables(alert.reminder.jenis)
                                            } else {
                                                viewModel.selectTab(AppTab.Tasks)
                                            }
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
                                    val selected = !uiState.isSecondaryScreen && uiState.activeTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(item.tab) },
                                        icon = {
                                            val showBadge = item.tab == AppTab.Tasks && urgentTaskCount > 0
                                            BadgedBox(
                                                badge = {
                                                    if (showBadge) {
                                                        Badge(containerColor = Color(0xFFFF3B30)) {
                                                            Text(
                                                                text = if (urgentTaskCount > 99) "99+" else urgentTaskCount.toString(),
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
                            val pullToRefreshState = rememberPullToRefreshState()
                            PullToRefreshBox(
                                isRefreshing = uiState.isRefreshing,
                                onRefresh = viewModel::reloadAppData,
                                state = pullToRefreshState,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = 660.dp)
                                    .fillMaxWidth()
                                    .testTag("global_pull_to_refresh"),
                                indicator = {
                                    PullToRefreshDefaults.Indicator(
                                        state = pullToRefreshState,
                                        isRefreshing = uiState.isRefreshing,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.align(Alignment.TopCenter)
                                    )
                                }
                            ) {
                                AnimatedContent(
                                    targetState = uiState.currentDestination,
                                    contentKey = { dest ->
                                        when (dest) {
                                            is AppDestination.MainTab -> "tab_${dest.tab.name}"
                                            is AppDestination.Settings -> "settings_${dest.section.name}"
                                            else -> dest.headerTitle
                                        }
                                    },
                                    transitionSpec = {
                                        if (isReducedMotion) {
                                            EnterTransition.None togetherWith ExitTransition.None
                                        } else {
                                            val from = initialState
                                            val to = targetState
                                            when {
                                                from is AppDestination.MainTab && to is AppDestination.MainTab -> {
                                                    val forward = to.tab.ordinal >= from.tab.ordinal
                                                    val enter = fadeIn(MotionTokens.tweenSmooth(220)) +
                                                        slideInHorizontally(MotionTokens.tweenSmooth(220)) { w ->
                                                            if (forward) w / 22 else -w / 22
                                                        }
                                                    val exit = fadeOut(MotionTokens.tweenExit(150)) +
                                                        slideOutHorizontally(MotionTokens.tweenExit(150)) { w ->
                                                            if (forward) -w / 28 else w / 28
                                                        }
                                                    enter togetherWith exit
                                                }
                                                !from.isSecondaryScreen && to.isSecondaryScreen -> {
                                                    (fadeIn(MotionTokens.tweenSmooth(240)) +
                                                        slideInHorizontally(MotionTokens.tweenSmooth(240)) { w -> w / 10 }) togetherWith
                                                        (fadeOut(MotionTokens.tweenExit(170)) +
                                                            slideOutHorizontally(MotionTokens.tweenExit(170)) { w -> -w / 24 })
                                                }
                                                from.isSecondaryScreen && !to.isSecondaryScreen -> {
                                                    (fadeIn(MotionTokens.tweenSmooth(220)) +
                                                        slideInHorizontally(MotionTokens.tweenSmooth(220)) { w -> -w / 16 }) togetherWith
                                                        (fadeOut(MotionTokens.tweenExit(190)) +
                                                            slideOutHorizontally(MotionTokens.tweenExit(190)) { w -> w / 10 })
                                                }
                                                else -> {
                                                    (fadeIn(MotionTokens.tweenSmooth(220)) +
                                                        slideInHorizontally(MotionTokens.tweenSmooth(220)) { w -> w / 14 }) togetherWith
                                                        fadeOut(MotionTokens.tweenExit(160))
                                                }
                                            }
                                        }
                                    },
                                    label = "main_destination_transition"
                                ) { dest ->
                                    when (dest) {
                                        is AppDestination.MainTab -> when (dest.tab) {
                                            AppTab.Home -> HomeScreen(
                                                uiState = uiState,
                                                onDateChange = viewModel::updateSelectedDate,
                                                onIncomeInputChange = viewModel::updateIncomeInput,
                                                onDivideNowClick = viewModel::divideIncomeNow,
                                                onCoverFromBufferClick = viewModel::coverShortfallsFromBuffer,
                                                onAllocationScrollHandled = viewModel::consumeAllocationScroll,
                                                onSaveDailyExpense = viewModel::saveDailyExpense,
                                                onSaveExpenseType = viewModel::saveExpenseType,
                                                onDeleteExpenseType = viewModel::deleteExpenseType,
                                                onOpenQuickExpenseAi = {
                                                    viewModel.navigateToSidebar(AppDestination.QuickExpenseAi)
                                                },
                                                onOpenDailyNotes = {
                                                    viewModel.navigateToSidebar(AppDestination.DailyNotes)
                                                },
                                                onSaveDailyCashClose = viewModel::saveDailyCashClose,
                                                onDeleteDailyCashClose = viewModel::deleteDailyCashClose,
                                                onOpenUpdateSettings = {
                                                    viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.AppUpdate))
                                                },
                                                onStartInAppUpdate = {
                                                    viewModel.startInAppUpdate(
                                                        onOpenBrowserFallback = { url ->
                                                            openExternalUrl(context, url) { msg ->
                                                                viewModel.notifyMessage(msg)
                                                            }
                                                        },
                                                        onReadyToInstall = { path ->
                                                            triggerReadyApkInstall(path)
                                                        }
                                                    )
                                                },
                                                onCancelInAppUpdate = viewModel::cancelInAppUpdateDownload,
                                                onInstallReadyUpdate = {
                                                    viewModel.installReadyAppUpdate(
                                                        onReadyToInstall = { path ->
                                                            triggerReadyApkInstall(path)
                                                        },
                                                        onOpenBrowserFallback = { url ->
                                                            openExternalUrl(context, url) { msg ->
                                                                viewModel.notifyMessage(msg)
                                                            }
                                                        }
                                                    )
                                                },
                                                onOpenUpdateDownload = { url ->
                                                    openExternalUrl(context, url) { msg ->
                                                        viewModel.notifyMessage(msg)
                                                    }
                                                },
                                                onDismissUpdateBanner = viewModel::dismissAppUpdateBanner,
                                                onOpenCashflowCalendar = viewModel::openCashflowCalendar
                                            )

                                            AppTab.Positions -> PositionsScreen(
                                                uiState = uiState,
                                                onSpendConfirm = viewModel::spendFromPos,
                                                onSavePosition = viewModel::savePosition,
                                                onDeletePosition = viewModel::deletePosition,
                                                onUpdatePositionGoal = viewModel::updatePositionGoal,
                                                onExecuteTransfer = viewModel::executeBalanceTransfer,
                                                onDeleteTransfer = viewModel::deleteBalanceTransfer
                                            )

                                            AppTab.Expenses -> ExpensesScreen(
                                                uiState = uiState,
                                                onSelectMonth = viewModel::selectExpenseMonth,
                                                onExpenseTypeFilterChange = viewModel::setExpenseTypeFilter,
                                                onExpenseSourceFilterChange = viewModel::setExpenseSourceFilter,
                                                onExpenseCategoryFilterChange = viewModel::setExpenseCategoryFilter,
                                                onSaveDailyExpense = viewModel::saveDailyExpense,
                                                onDeleteDailyExpense = viewModel::deleteDailyExpense,
                                                onSaveExpenseType = viewModel::saveExpenseType,
                                                onDeleteExpenseType = viewModel::deleteExpenseType,
                                                onOpenCategorySettings = {
                                                    viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.Categories))
                                                },
                                                onSaveRecurringTemplate = viewModel::saveRecurringTemplate,
                                                onDeleteRecurringTemplate = viewModel::deleteRecurringTemplate,
                                                onRecordIncomeFromTemplate = viewModel::recordIncomeFromTemplate,
                                                onConsumeQuickExpenseTrigger = viewModel::consumeQuickExpenseTrigger
                                            )

                                            AppTab.Tasks -> TasksScreen(
                                                uiState = uiState,
                                                onFilterChange = viewModel::setReminderFilter,
                                                onSaveReminder = viewModel::saveReminder,
                                                onToggleStatus = viewModel::toggleReminderStatus,
                                                onDeleteReminder = viewModel::deleteReminder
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
                                                onExportPdf = {
                                                    exportPdfLauncher.launch(viewModel.buildSuggestedReportFilename("pdf"))
                                                },
                                                onExportText = {
                                                    exportTxtLauncher.launch(viewModel.buildSuggestedReportFilename("txt"))
                                                },
                                                onShareText = {
                                                    val reportText = viewModel.buildActivePeriodReportText()
                                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, "Laporan Atur Duit Harian")
                                                        putExtra(Intent.EXTRA_TEXT, reportText)
                                                    }
                                                    context.startActivity(
                                                        Intent.createChooser(sendIntent, "Bagikan Laporan Keuangan")
                                                    )
                                                },
                                                onRequestAiAdvice = viewModel::requestPersonalizedFinancialAdvice,
                                                onOpenAiSettings = {
                                                    viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.AiConfig))
                                                },
                                                onOpenDailyCashClose = {
                                                    viewModel.openDailyCashClose(AllocationEngine.todayIso())
                                                },
                                                onShiftCalendarMonth = viewModel::shiftCalendarMonth,
                                                onSelectCalendarDate = viewModel::selectCalendarDate,
                                                onOpenHomeForDate = viewModel::openHomeForDate,
                                                onOpenExpensesForDate = viewModel::openExpensesForDate
                                            )
                                        }

                                        AppDestination.DebtsReceivables -> DebtsReceivablesScreen(
                                            uiState = uiState,
                                            onSelectDebtType = viewModel::selectDebtType,
                                            onSearchQueryChange = viewModel::setDebtSearchQuery,
                                            onSelectPersonFilter = viewModel::selectDebtPerson,
                                            onSaveDebtReminder = viewModel::saveDebtReminder,
                                            onToggleStatus = viewModel::toggleReminderStatus,
                                            onDeleteReminder = viewModel::deleteReminder,
                                            onRecordPayment = viewModel::recordInstallmentPayment,
                                            onNotifyMessage = viewModel::notifyMessage
                                        )

                                        AppDestination.DailyNotes -> DailyNotesScreen(
                                            uiState = uiState,
                                            onSearchQueryChange = viewModel::setNoteSearchQuery,
                                            onCategoryFilterChange = viewModel::setNoteCategoryFilter,
                                            onSaveNote = viewModel::saveDailyNote,
                                            onTogglePin = viewModel::toggleDailyNotePin,
                                            onToggleChecklistItem = viewModel::toggleDailyNoteChecklistItem,
                                            onDeleteNote = viewModel::deleteDailyNote,
                                            onSendNoteToAi = viewModel::sendNoteToQuickExpenseAi,
                                            onConsumeQuickNoteTrigger = viewModel::consumeQuickNoteTrigger
                                        )

                                        AppDestination.GlobalSearch -> GlobalSearchScreen(
                                            uiState = uiState,
                                            onQueryChange = viewModel::setGlobalSearchQuery,
                                            onKindFilterChange = viewModel::setGlobalSearchKindFilter,
                                            onResultClick = viewModel::openGlobalSearchResult
                                        )

                                        AppDestination.QuickExpenseAi -> AiQuickExpenseScreen(
                                            uiState = uiState,
                                            onInputTextChange = viewModel::updateAiQuickExpenseText,
                                            onImageUriChange = viewModel::setAiQuickExpenseImageUri,
                                            onClearAll = viewModel::clearAiQuickExpenseInput,
                                            onAnalyze = viewModel::analyzeQuickExpense,
                                            onToggleDraftSelected = viewModel::toggleAiDraftSelected,
                                            onUpdateDraft = viewModel::updateAiDraft,
                                            onRemoveDraft = viewModel::removeAiDraft,
                                            onConfirmSingleDraft = viewModel::confirmSingleAiDraft,
                                            onConfirmSelectedDrafts = viewModel::confirmSelectedAiDrafts,
                                            onOpenExpensesTab = viewModel::openTodayExpenses,
                                            onOpenAiSettings = {
                                                viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.AiConfig))
                                            },
                                            onNotifyMessage = viewModel::notifyMessage
                                        )

                                        AppDestination.AppGuide -> AppGuideScreen(
                                            onExecuteAction = { route ->
                                                when (route) {
                                                    GuideActionRoute.HOME -> viewModel.selectTab(AppTab.Home)
                                                    GuideActionRoute.POSITIONS -> viewModel.selectTab(AppTab.Positions)
                                                    GuideActionRoute.EXPENSES -> viewModel.selectTab(AppTab.Expenses)
                                                    GuideActionRoute.CASH_CLOSE -> viewModel.openDailyCashClose(AllocationEngine.todayIso())
                                                    GuideActionRoute.DEBTS_RECEIVABLES -> viewModel.openDebtsAndReceivables()
                                                    GuideActionRoute.TASKS -> viewModel.selectTab(AppTab.Tasks)
                                                    GuideActionRoute.AI_CONFIG -> viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.AiConfig))
                                                    GuideActionRoute.QUICK_AI -> viewModel.navigateToSidebar(AppDestination.QuickExpenseAi)
                                                    GuideActionRoute.REPORTS -> viewModel.selectTab(AppTab.Reports)
                                                    GuideActionRoute.BACKUP -> viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.Backup))
                                                    GuideActionRoute.APP_UPDATE -> viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.AppUpdate))
                                                    GuideActionRoute.SECURITY -> viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.Security))
                                                    GuideActionRoute.WIDGETS -> viewModel.navigateToSidebar(AppDestination.Settings(SettingsSection.Widgets))
                                                }
                                            },
                                            onReplayOnboarding = {
                                                showOnboarding = true
                                            }
                                        )

                                        is AppDestination.Settings -> SettingsScreen(
                                            section = dest.section,
                                            uiState = uiState,
                                            onSelectThemeMode = viewModel::setThemeMode,
                                            onSaveAiCredentials = viewModel::saveAiCredentials,
                                            onClearCustomAiApiKey = viewModel::clearCustomAiApiKey,
                                            onImportAiModels = viewModel::importAiModels,
                                            onSelectAiModel = viewModel::selectAiModel,
                                            onTestAiConnection = viewModel::testAiConnection,
                                            onSaveGeneralSettings = viewModel::saveGeneralSettings,
                                            onAddExpenseCategory = viewModel::addExpenseCategory,
                                            onRenameExpenseCategory = viewModel::renameExpenseCategory,
                                            onUpdateExpenseCategoryLimit = viewModel::updateCategoryLimit,
                                            onDeleteExpenseCategory = viewModel::deleteExpenseCategory,
                                            onSaveExpenseType = viewModel::saveExpenseType,
                                            onDeleteExpenseType = viewModel::deleteExpenseType,
                                            onRequestNotificationPermission = viewModel::requestNotificationPermission,
                                            onOpenExactAlarmSettings = {
                                                openExactAlarmSettings(context) { msg ->
                                                    viewModel.notifyMessage(msg)
                                                }
                                            },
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
                                            onToggleAutoUpdateCheck = viewModel::setAutoUpdateCheckEnabled,
                                            onCheckForAppUpdate = { viewModel.checkForAppUpdate(silent = false) },
                                            onStartInAppUpdate = {
                                                viewModel.startInAppUpdate(
                                                    onOpenBrowserFallback = { url ->
                                                        openExternalUrl(context, url) { msg ->
                                                            viewModel.notifyMessage(msg)
                                                        }
                                                    },
                                                    onReadyToInstall = { path ->
                                                        triggerReadyApkInstall(path)
                                                    }
                                                )
                                            },
                                            onCancelInAppUpdate = viewModel::cancelInAppUpdateDownload,
                                            onInstallReadyUpdate = {
                                                viewModel.installReadyAppUpdate(
                                                    onReadyToInstall = { path ->
                                                        triggerReadyApkInstall(path)
                                                    },
                                                    onOpenBrowserFallback = { url ->
                                                        openExternalUrl(context, url) { msg ->
                                                            viewModel.notifyMessage(msg)
                                                        }
                                                    }
                                                )
                                            },
                                            onClearDownloadedUpdate = viewModel::clearDownloadedApkAndReset,
                                            onOpenUpdateDownload = { url ->
                                                openExternalUrl(context, url) { msg ->
                                                    viewModel.notifyMessage(msg)
                                                }
                                            },
                                            onToggleWidgetPrivacy = viewModel::setWidgetBalanceHidden,
                                            onSelectWidgetThemeMode = viewModel::setWidgetThemeMode,
                                            onSelectWidgetSummaryStyle = viewModel::setWidgetMainSummaryStyle,
                                            onRefreshAllWidgets = viewModel::refreshAllHomeWidgets,
                                            onRequestPinWidget = viewModel::requestPinHomeWidget,
                                            onResetAllData = viewModel::resetAllData,
                                            onRunBuiltInTests = viewModel::runBuiltInTests
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Navigasi bawah mengambang (5 tab utama)
            AnimatedVisibility(
                visible = showFloatingBottomNav,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                FloatingGlassBottomNav(
                    items = appNavItems,
                    activeTab = uiState.activeTab,
                    taskBadgeCount = urgentTaskCount,
                    onSelectTab = viewModel::selectTab
                )
            }
        }

        // Sidebar drawer di atas navigasi & konten, namun DI BAWAH LockScreenOverlay
        Sidebar(
            isOpen = uiState.isSidebarOpen && !uiState.appLockState.isLocked,
            currentDestination = uiState.currentDestination,
            hasUrgentDebtOrReceivable = urgentDebtCount > 0,
            hasAvailableUpdate = uiState.hasAvailableUpdateDot,
            onClose = viewModel::closeSidebar,
            onSelectDestination = viewModel::navigateToSidebar,
            onOpenCashClose = {
                viewModel.openDailyCashClose(AllocationEngine.todayIso())
            }
        )

        val activeCashCloseDateIso = uiState.activeCashCloseDateIso
        if (activeCashCloseDateIso != null && !uiState.appLockState.isLocked) {
            val savedClose = remember(uiState.dailyCashCloses, activeCashCloseDateIso) {
                uiState.dailyCashCloses.find { it.dateIso == activeCashCloseDateIso }
            }
            val cashSummary = remember(
                activeCashCloseDateIso,
                uiState.snapshot.history,
                uiState.dailyExpenses,
                savedClose
            ) {
                RecurringAndCashCloseEngine.calculateCashCloseSummary(
                    dateIso = activeCashCloseDateIso,
                    history = uiState.snapshot.history,
                    dailyExpenses = uiState.dailyExpenses,
                    openingCash = savedClose?.openingCash ?: 0L,
                    savedClose = savedClose
                )
            }
            DailyCashCloseSheet(
                dateIso = activeCashCloseDateIso,
                recordedIncome = cashSummary.recordedIncome,
                personalExpense = cashSummary.personalExpense,
                jualanExpense = cashSummary.jualanExpense,
                existingClose = savedClose,
                onDismiss = viewModel::dismissDailyCashClose,
                onSave = viewModel::saveDailyCashClose,
                onDelete = viewModel::deleteDailyCashClose
            )
        }

        // Panduan pengguna baru (hanya muncul sekali saat pertama membuka aplikasi & tidak terkunci)
        AnimatedVisibility(
            visible = showOnboarding && !showLaunchIntro && !uiState.isLoading && !uiState.appLockState.isLocked && uiState.missedRemindersOnLaunch.isEmpty(),
            enter = if (isReducedMotion) {
                fadeIn(snap())
            } else {
                fadeIn(MotionTokens.tweenSmooth(240)) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = MotionTokens.tweenSmooth(240)
                )
            },
            exit = if (isReducedMotion) {
                fadeOut(snap())
            } else {
                fadeOut(MotionTokens.tweenExit(180)) + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = MotionTokens.tweenExit(180)
                )
            }
        ) {
            OnboardingOverlay(
                onDismiss = {
                    onboardingStorage.markOnboardingSeen()
                    showOnboarding = false
                }
            )
        }

        ExitAppConfirmationDialog(
            visible = showExitDialog && !uiState.appLockState.isLocked && !isExitingApp,
            onDismiss = { showExitDialog = false },
            onConfirmExit = {
                showExitDialog = false
                isExitingApp = true
            }
        )

        // Layar Kunci Penuh dengan transisi buka kunci elegan (selalu di atas konten utama)
        AnimatedVisibility(
            visible = uiState.appLockState.isLocked,
            enter = if (isReducedMotion) {
                fadeIn(snap())
            } else {
                fadeIn(MotionTokens.tweenSmooth(220)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = MotionTokens.tweenSmooth(240)
                )
            },
            exit = if (isReducedMotion) {
                fadeOut(snap())
            } else {
                fadeOut(MotionTokens.tweenSmooth(260)) + scaleOut(
                    targetScale = 1.04f,
                    animationSpec = MotionTokens.tweenSmooth(260)
                )
            }
        ) {
            LockScreenOverlay(
                lockState = uiState.appLockState,
                lockErrorMessage = uiState.lockErrorMessage,
                lockoutRemainingSeconds = uiState.lockoutRemainingSeconds,
                lockAuthMode = uiState.lockAuthMode,
                onSubmitPin = viewModel::submitUnlockPin,
                onBiometricClick = viewModel::unlockWithBiometric,
                onSwitchToPin = viewModel::switchToPinFallback
            )
        }

        // Intro bermerek singkat saat pertama kali aplikasi dibuka
        AppLaunchIntroOverlay(visible = showLaunchIntro)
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
                    "${person}Sisa ${AllocationEngine.formatRupiah(alert.reminder.sisa)} • "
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

@Composable
private fun AppUpdateConflictDialog(
    conflict: AppUpdateConflictState,
    onSwitchToAlternateApk: (() -> Unit)?,
    onRedownloadApk: () -> Unit,
    onOpenReleasesPage: () -> Unit,
    onExportBackup: () -> Unit,
    onDismiss: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val altAsset = conflict.alternateAsset
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (conflict.isSignatureMismatch) {
                    "Tanda Tangan APK Tidak Cocok"
                } else {
                    "Versi Pembaruan Bentrok"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = conflict.reasonMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = sem.dangerContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Terpasang: v${conflict.installedVersionName} (Build ${conflict.installedVersionCode})",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.onDangerContainer
                        )
                        if (conflict.apkVersionCode > 0L) {
                            Text(
                                text = "APK Rilis (${conflict.tagName}): v${conflict.apkVersionName} (Build ${conflict.apkVersionCode})",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.onDangerContainer
                            )
                        } else {
                            Text(
                                text = "APK Rilis: ${conflict.tagName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.onDangerContainer
                            )
                        }
                        if (conflict.fileName.isNotBlank()) {
                            Text(
                                text = "Berkas: ${conflict.fileName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.onDangerContainer
                            )
                        }
                    }
                }
                Text(
                    text = if (conflict.isSignatureMismatch && altAsset != null && onSwitchToAlternateApk != null) {
                        "Ketuk tombol di bawah untuk mengunduh varian ${altAsset.variant.label} dan memasangnya langsung tanpa menghapus data aplikasi."
                    } else if (conflict.isSignatureMismatch) {
                        "Jika ingin berpindah sertifikat rilis secara manual, ekspor cadangan JSON terlebih dahulu agar seluruh catatan keuangan tetap aman."
                    } else {
                        "Anda dapat mengunduh ulang APK terbaru atau mengekspor cadangan JSON untuk keamanan data."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (conflict.isSignatureMismatch && altAsset != null && onSwitchToAlternateApk != null) {
                        Button(
                            onClick = onSwitchToAlternateApk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_conflict_switch_variant_button")
                        ) {
                            Text("Unduh Varian ${altAsset.variant.label} & Pasang")
                        }
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_conflict_export_json_button")
                        ) {
                            Text("Ekspor Cadangan JSON")
                        }
                    } else {
                        Button(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_conflict_export_json_button")
                        ) {
                            Text("Ekspor Cadangan JSON")
                        }
                        OutlinedButton(
                            onClick = onRedownloadApk,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_conflict_redownload_button")
                        ) {
                            Text("Unduh Ulang APK")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onOpenReleasesPage,
                modifier = Modifier.testTag("update_conflict_open_github_button")
            ) {
                Text("Buka GitHub")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("update_conflict_dismiss_button")
            ) {
                Text("Tutup")
            }
        }
    )
}

private fun openExternalUrl(
    context: Context,
    url: String,
    onError: (String) -> Unit
) {
    val cleanUrl = url.trim()
    if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
        !cleanUrl.startsWith("http://", ignoreCase = true)
    ) {
        onError("Tautan unduhan tidak valid.")
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, cleanUrl.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onError("Tidak ada browser yang tersedia untuk membuka tautan pembaruan.")
    }
}

private fun openExactAlarmSettings(
    context: Context,
    onError: (String) -> Unit
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val exactIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = "package:${context.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedExact = runCatching { context.startActivity(exactIntent) }.isSuccess
        if (openedExact) return
    }
    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val openedDetails = runCatching { context.startActivity(appDetailsIntent) }.isSuccess
    if (!openedDetails) {
        onError("Buka Pengaturan HP > Aplikasi > Atur Duit Harian > Alarm & Pengingat.")
    }
}
