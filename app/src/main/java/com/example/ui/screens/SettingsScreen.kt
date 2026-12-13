package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ai.AiApiFormat
import com.example.domain.AllocationEngine
import com.example.domain.ApkBuildVariant
import com.example.domain.AppUpdateEngine
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.ExpenseTypeRole
import com.example.notification.NotificationPermissionStatus
import com.example.security.AutoLockTimeout
import com.example.ui.components.AiConfigSettingsSection
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.CategoryManager
import com.example.ui.components.ExpenseTypeManagerSection
import com.example.ui.components.MoneyInput
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.appScreenContentPadding
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AturDuitUiState
import com.example.ui.viewmodel.SettingsSection
import com.example.update.AppUpdateDownloadState
import com.example.update.AppUpdateStatus
import com.example.widget.WidgetMainSummaryStyle
import com.example.widget.WidgetThemeMode
import com.example.widget.WidgetVariant
import kotlin.math.roundToInt

/**
 * Halaman Pengaturan bergaya daftar terkelompok iOS Settings (satu layar per bagian):
 * - Tampilan: Ikuti Sistem, Mode Terang (Putih), atau Mode Gelap
 * - Keuangan: target harian + satu slider Pembagian Sisa Uang + pratinjau langsung
 * - Kategori Pengeluaran: daftar abjad + grup Sistem (terkunci)
 * - Notifikasi: lencana status, tombol Izinkan notifikasi, catatan satu baris
 * - Keamanan: toggle kontras tinggi, kunci otomatis, sidik jari, ganti PIN, catatan satu baris
 * - Cadangan Data: Ekspor JSON, Ekspor CSV, Impor JSON
 * - Lanjutan: Uji Logika Otomatis + Zona Berbahaya (Reset ke Data Awal dengan konfirmasi RESET)
 */
@Composable
fun SettingsScreen(
    section: SettingsSection,
    uiState: AturDuitUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSaveAiCredentials: (String, AiApiFormat, String, String) -> String? = { _, _, _, _ -> null },
    onClearCustomAiApiKey: () -> Unit = {},
    onImportAiModels: (String, AiApiFormat, String) -> Unit = { _, _, _ -> },
    onSelectAiModel: (String) -> String? = { null },
    onTestAiConnection: (String, AiApiFormat, String, String) -> Unit = { _, _, _, _ -> },
    onSaveGeneralSettings: (totalTarget: Long, bufferRatio: Int) -> Unit,
    onAddExpenseCategory: (String) -> String?,
    onRenameExpenseCategory: (String, String) -> String?,
    onUpdateExpenseCategoryLimit: (String, Long?, CategoryLimitPeriod) -> String?,
    onDeleteExpenseCategory: (String, String) -> Unit,
    onSaveExpenseType: (editKey: String?, label: String, role: ExpenseTypeRole) -> String? = { _, _, _ -> null },
    onDeleteExpenseType: (typeKey: String, reassignTargetKey: String) -> Unit = { _, _ -> },
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit = {},
    onEnableAppLock: (pin: String, confirmPin: String) -> String?,
    onDisableAppLock: (pin: String) -> String?,
    onChangeAppPin: (oldPin: String, newPin: String, confirmNewPin: String) -> String?,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onRegisterBiometric: () -> Unit,
    onUnregisterBiometric: () -> Unit,
    onExportJsonClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    onImportJsonClick: () -> Unit,
    onToggleAutoUpdateCheck: (Boolean) -> Unit = {},
    onCheckForAppUpdate: () -> Unit = {},
    onStartInAppUpdate: () -> Unit = {},
    onCancelInAppUpdate: () -> Unit = {},
    onInstallReadyUpdate: () -> Unit = {},
    onClearDownloadedUpdate: () -> Unit = {},
    onOpenUpdateDownload: (String) -> Unit = {},
    onToggleWidgetPrivacy: (Boolean) -> Unit = {},
    onSelectWidgetThemeMode: (WidgetThemeMode) -> Unit = {},
    onSelectWidgetSummaryStyle: (WidgetMainSummaryStyle) -> Unit = {},
    onRefreshAllWidgets: () -> Unit = {},
    onRequestPinWidget: (WidgetVariant) -> Boolean = { false },
    onResetAllData: () -> Unit,
    onRunBuiltInTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isDark = LocalIsDarkTheme.current
    val isReducedMotion = rememberReducedMotion()
    val lockState = uiState.appLockState

    var showResetConfirm by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showDisableLockDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(true) }
    var manualPinFallbackVariant by remember { mutableStateOf<WidgetVariant?>(null) }

    var targetInput by remember(uiState.snapshot.totalTarget) {
        mutableStateOf(uiState.snapshot.totalTarget.toString())
    }
    var bufferRatioPercent by remember(uiState.snapshot.bufferRatio) {
        mutableIntStateOf(uiState.snapshot.bufferRatio.coerceIn(0, 100))
    }

    if (showSetPinDialog) {
        SetPinDialog(
            onDismiss = { showSetPinDialog = false },
            onConfirm = { pin, confirm ->
                val err = onEnableAppLock(pin, confirm)
                if (err == null) showSetPinDialog = false
                err
            }
        )
    }

    if (showDisableLockDialog) {
        DisableLockDialog(
            cooldownSeconds = uiState.lockoutRemainingSeconds,
            onDismiss = { showDisableLockDialog = false },
            onConfirm = { pin ->
                val err = onDisableAppLock(pin)
                if (err == null) showDisableLockDialog = false
                err
            }
        )
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            cooldownSeconds = uiState.lockoutRemainingSeconds,
            onDismiss = { showChangePinDialog = false },
            onConfirm = { oldPin, newPin, confirmNew ->
                val err = onChangeAppPin(oldPin, newPin, confirmNew)
                if (err == null) showChangePinDialog = false
                err
            }
        )
    }

    if (showResetConfirm) {
        ResetConfirmDialog(
            onDismiss = { showResetConfirm = false },
            onConfirmReset = {
                onResetAllData()
                showResetConfirm = false
            }
        )
    }

    manualPinFallbackVariant?.let { fallbackVariant ->
        AlertDialog(
            onDismissRequest = { manualPinFallbackVariant = null },
            title = { Text("Pasang ${fallbackVariant.title} Secara Manual") },
            text = {
                Text(
                    "Peluncur (launcher) bawaan perangkat ini tidak mendukung pemasangan otomatis dari dalam aplikasi.\n\n" +
                        "Cara pasang manual:\n" +
                        "1. Tekan dan tahan area kosong di layar utama HP.\n" +
                        "2. Ketuk menu Widget.\n" +
                        "3. Cari \"Atur Duit\" lalu pilih ${fallbackVariant.title} (${fallbackVariant.sizeBadge}) dan seret ke layar utama."
                )
            },
            confirmButton = {
                Button(
                    onClick = { manualPinFallbackVariant = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Mengerti")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. TAMPILAN (MODE TERANG / GELAP / SISTEM)
        if (section == SettingsSection.Appearance) {
            item(key = "settings_appearance") {
                SettingsGroupHeader("MODE TAMPILAN")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(modifier = Modifier.testTag("appearance_settings_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tema Aplikasi",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isDark) {
                                    "Sedang menampilkan Mode Gelap"
                                } else {
                                    "Sedang menampilkan Mode Terang (Putih)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, sem.cardBorder)
                        ) {
                            Text(
                                text = uiState.themeMode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        val selected = uiState.themeMode == mode
                        val modeIcon = when (mode) {
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.RadioButton) { onSelectThemeMode(mode) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("theme_mode_option_${mode.key}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        sem.mutedText
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            RadioButton(
                                selected = selected,
                                onClick = null
                            )
                        }
                        if (idx < ThemeMode.entries.lastIndex) {
                            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsFootnote(
                    text = "Pilihan mode tampilan langsung diterapkan ke seluruh layar dan tersimpan di perangkat ini."
                )
            }
        }

        // 0b. KONFIGURASI AI (ENDPOINT, API KEY, DAN IMPORT MODEL)
        if (section == SettingsSection.AiConfig) {
            item(key = "settings_ai_config") {
                AiConfigSettingsSection(
                    aiConfig = uiState.aiConfig,
                    importState = uiState.aiModelImportState,
                    testState = uiState.aiConnectionTestState,
                    onSaveCredentials = onSaveAiCredentials,
                    onClearApiKey = onClearCustomAiApiKey,
                    onImportModels = onImportAiModels,
                    onSelectModel = onSelectAiModel,
                    onTestConnection = onTestAiConnection
                )
            }
        }

        // 1. KEUANGAN
        if (section == SettingsSection.Finance) {
            item(key = "settings_finance") {
                val parsedTarget = targetInput.toLongOrNull()
                val hasChanges = (parsedTarget != uiState.snapshot.totalTarget) ||
                    (bufferRatioPercent != uiState.snapshot.bufferRatio)
                val previewBuffer = (10_000L * bufferRatioPercent) / 100L
                val previewJajan = 10_000L - previewBuffer
                var targetError by remember(uiState.snapshot.totalTarget) {
                    mutableStateOf<String?>(null)
                }

                SettingsGroupHeader("KEUANGAN")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard {
                    MoneyInput(
                        valueDigits = targetInput,
                        onValueDigitsChange = {
                            targetInput = it
                            targetError = null
                        },
                        label = "Total Target Harian (Rp)",
                        isError = targetError != null,
                        supportingText = targetError,
                        modifier = Modifier.testTag("setting_target_input")
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pembagian Sisa Uang",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$bufferRatioPercent% / ${100 - bufferRatioPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Slider(
                        value = bufferRatioPercent.toFloat(),
                        onValueChange = { raw ->
                            bufferRatioPercent = raw.roundToInt().coerceIn(0, 100)
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = sem.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setting_buffer_ratio_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Penyangga $bufferRatioPercent%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("setting_buffer_ratio_label")
                        )
                        Text(
                            text = "Jajan ${100 - bufferRatioPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("setting_jajan_ratio_label")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Dari sisa Rp 10.000: Penyangga ${AllocationEngine.formatRupiah(previewBuffer)}, Jajan ${AllocationEngine.formatRupiah(previewJajan)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText,
                        modifier = Modifier.testTag("setting_ratio_preview_text")
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = {
                                if (parsedTarget == null || parsedTarget < 1000L) {
                                    targetError = "Minimal Total Target Harian adalah Rp 1.000."
                                } else {
                                    targetError = null
                                    onSaveGeneralSettings(parsedTarget, bufferRatioPercent)
                                }
                            },
                            enabled = hasChanges,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.testTag("save_general_settings_button")
                        ) {
                            Text("Simpan", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 2. JENIS & KATEGORI PENGELUARAN
        if (section == SettingsSection.Categories) {
            item(key = "settings_expense_types") {
                ExpenseTypeManagerSection(
                    expenseTypes = uiState.expenseTypes,
                    dailyExpenses = uiState.dailyExpenses,
                    onSaveExpenseType = onSaveExpenseType,
                    onDeleteExpenseType = onDeleteExpenseType
                )
            }
            item(key = "settings_categories") {
                CategoryManager(
                    categories = uiState.expenseCategories,
                    dailyExpenses = uiState.dailyExpenses,
                    onAddCategory = onAddExpenseCategory,
                    onRenameCategory = onRenameExpenseCategory,
                    onUpdateCategoryLimit = onUpdateExpenseCategoryLimit,
                    onDeleteCategory = onDeleteExpenseCategory
                )
            }
        }

        // 3. NOTIFIKASI
        if (section == SettingsSection.Notifications) {
            item(key = "settings_notifications") {
                val isGranted = uiState.notificationPermissionStatus == NotificationPermissionStatus.GRANTED
                SettingsGroupHeader("NOTIFIKASI")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(modifier = Modifier.testTag("notification_settings_card")) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notifikasi Pengingat",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Jadwal aktif: ${uiState.scheduledNotificationCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPillBadge(
                            text = uiState.notificationPermissionStatus.label,
                            isSuccess = isGranted,
                            modifier = Modifier.testTag("notification_permission_status_badge")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = onRequestNotificationPermission,
                            enabled = uiState.notificationPermissionStatus == NotificationPermissionStatus.DENIED,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.testTag("request_notification_permission_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when (uiState.notificationPermissionStatus) {
                                    NotificationPermissionStatus.GRANTED -> "Izin Notifikasi Aktif"
                                    NotificationPermissionStatus.DENIED -> "Izinkan notifikasi"
                                    NotificationPermissionStatus.UNAVAILABLE -> "Notifikasi Tidak Tersedia"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (uiState.isExactAlarmSettingSupported) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alarm Tepat Waktu (Latar Belakang)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.exactAlarmGranted) {
                                        "Aktif — pengingat terkirim tepat menit meski app ditutup"
                                    } else {
                                        "Disarankan agar pengingat tidak tertunda saat layar mati"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPillBadge(
                                text = if (uiState.exactAlarmGranted) "Aktif" else "Belum Aktif",
                                isSuccess = uiState.exactAlarmGranted,
                                modifier = Modifier.testTag("exact_alarm_status_badge")
                            )
                        }

                        if (!uiState.exactAlarmGranted) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = onOpenExactAlarmSettings,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("open_exact_alarm_settings_button")
                                ) {
                                    Text("Izinkan Alarm Tepat Waktu")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SettingsFootnote(
                    text = "Pengingat berjalan otomatis di latar belakang dan dipulihkan kembali setelah perangkat dinyalakan ulang.",
                    modifier = Modifier.testTag("notification_settings_footnote")
                )
            }
        }

        // 3b. WIDGET LAYAR UTAMA
        if (section == SettingsSection.Widgets) {
            item(key = "settings_widgets_controls") {
                val widgetState = uiState.widgetSettings
                SettingsGroupHeader("TAMPILAN & PRIVASI WIDGET")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(modifier = Modifier.testTag("widget_controls_card")) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (widgetState.isBalanceHidden) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Sembunyikan Saldo di Widget",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Tampilkan Rp •••••• dan sinkron dengan ikon mata di widget",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = widgetState.isBalanceHidden,
                            onCheckedChange = onToggleWidgetPrivacy,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = if (isDark) Color(0xFF475569) else Color(0xFFCBD5E1),
                                uncheckedBorderColor = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
                            ),
                            modifier = Modifier.testTag("widget_privacy_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Tema Widget",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    WidgetThemeMode.entries.forEach { mode ->
                        val selected = widgetState.themeMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.RadioButton) { onSelectWidgetThemeMode(mode) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("widget_theme_${mode.key}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Info Ringkas Widget Utama",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    WidgetMainSummaryStyle.entries.forEach { style ->
                        val selected = widgetState.mainSummaryStyle == style
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.RadioButton) { onSelectWidgetSummaryStyle(style) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("widget_summary_${style.key}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRefreshAllWidgets,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("widget_refresh_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Segarkan Semua Widget")
                    }
                }
            }

            item(key = "settings_widgets_list_header") {
                SettingsGroupHeader("PILIH & PASANG WIDGET")
            }

            WidgetVariant.entries.forEach { variant ->
                item(key = "settings_widget_card_${variant.id}") {
                    val count = uiState.widgetSettings.installedCounts[variant] ?: 0
                    SectionCard(modifier = Modifier.testTag("widget_variant_card_${variant.id}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = variant.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, sem.cardBorder)
                                ) {
                                    Text(
                                        text = variant.sizeBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPillBadge(
                                text = if (count > 0) "Terpasang ($count)" else "Belum dipasang",
                                isSuccess = count > 0
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = variant.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val launched = onRequestPinWidget(variant)
                                if (!launched) {
                                    manualPinFallbackVariant = variant
                                }
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pin_widget_button_${variant.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pasang ke Layar Utama")
                        }
                    }
                }
            }

            item(key = "settings_widgets_footnote") {
                SettingsFootnote(
                    text = "Ketuk ikon mata di widget mana pun untuk menyembunyikan saldo secara instan. Jika peluncur HP membatasi pemasangan otomatis, tambahkan widget lewat menu Widget layar utama."
                )
            }
        }

        // 4. KEAMANAN
        if (section == SettingsSection.Security) {
            item(key = "settings_security_toggle") {
                SettingsGroupHeader("KEAMANAN")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(modifier = Modifier.testTag("security_settings_card")) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Kunci Aplikasi",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Lindungi akses dengan PIN & sidik jari",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // Toggle dengan kontras tinggi: mati = abu-abu terang, hidup = teal
                        Switch(
                            checked = lockState.isEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable) {
                                    showSetPinDialog = true
                                } else {
                                    showDisableLockDialog = true
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = if (isDark) Color(0xFF475569) else Color(0xFFCBD5E1),
                                uncheckedBorderColor = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
                            ),
                            modifier = Modifier.testTag("app_lock_toggle")
                        )
                    }
                }
            }

            if (lockState.isEnabled) {
                item(key = "settings_security_autolock") {
                    SettingsGroupHeader("KUNCI OTOMATIS")
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionCard {
                        AutoLockTimeout.entries.forEachIndexed { idx, option ->
                            val selected = lockState.autoLockTimeout == option
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onSetAutoLockTimeout(option) }
                                    .padding(vertical = 6.dp)
                                    .testTag("autolock_${option.name.lowercase()}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Terpilih",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (idx < AutoLockTimeout.entries.lastIndex) {
                                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                            }
                        }
                    }
                }

                item(key = "settings_security_actions") {
                    val bioRegistered = !lockState.biometricCredentialId.isNullOrBlank()
                    SettingsGroupHeader("OPSI KUNCI")
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionCard {
                        SettingsListRow(
                            icon = Icons.Rounded.Fingerprint,
                            title = if (bioRegistered) "Sidik Jari (Aktif)" else "Aktifkan Sidik Jari / Kunci Layar",
                            subtitle = lockState.biometricStatusMessage,
                            onClick = {
                                if (bioRegistered) onUnregisterBiometric() else onRegisterBiometric()
                            },
                            modifier = Modifier.testTag("biometric_register_button")
                        )
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                        SettingsListRow(
                            icon = Icons.Rounded.Password,
                            title = "Ganti PIN",
                            onClick = { showChangePinDialog = true },
                            modifier = Modifier.testTag("change_pin_button")
                        )
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                        SettingsListRow(
                            icon = Icons.Rounded.LockOpen,
                            title = "Matikan Kunci",
                            tint = sem.danger,
                            onClick = { showDisableLockDialog = true },
                            modifier = Modifier.testTag("disable_lock_button")
                        )
                    }
                }
            }

            item(key = "settings_security_footnote") {
                SettingsFootnote(
                    text = "Kunci ini mencegah akses di HP, bukan enkripsi data.",
                    modifier = Modifier.testTag("security_settings_footnote")
                )
            }
        }

        // 5. CADANGAN DATA
        if (section == SettingsSection.Backup) {
            item(key = "settings_backup") {
                SettingsGroupHeader("CADANGAN DATA")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard {
                    SettingsListRow(
                        icon = Icons.Rounded.Download,
                        title = "Ekspor JSON",
                        subtitle = "Simpan seluruh catatan, pos & pengingat",
                        onClick = onExportJsonClick,
                        modifier = Modifier.testTag("export_json_button")
                    )
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                    SettingsListRow(
                        icon = Icons.Rounded.Download,
                        title = "Ekspor CSV",
                        subtitle = "Ekspor tabel riwayat pendapatan harian",
                        onClick = onExportCsvClick,
                        modifier = Modifier.testTag("export_csv_button")
                    )
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                    SettingsListRow(
                        icon = Icons.Rounded.UploadFile,
                        title = "Impor JSON",
                        subtitle = "Pulihkan data dari file cadangan JSON",
                        onClick = onImportJsonClick,
                        modifier = Modifier.testTag("import_json_button")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                SettingsFootnote(
                    text = "Data tersimpan otomatis di perangkat ini (offline)."
                )
            }
        }

        // 5b. PEMBARUAN APLIKASI (GITHUB RELEASES - adrnhvis/duitku)
        if (section == SettingsSection.AppUpdate) {
            item(key = "settings_app_update") {
                val updateConfig = uiState.appUpdateConfig
                val updateStatus = uiState.appUpdateStatus
                val downloadState = uiState.appUpdateDownloadState

                SettingsGroupHeader("PEMBARUAN APLIKASI")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(modifier = Modifier.testTag("app_update_settings_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Versi Terpasang",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = sem.mutedText
                            )
                        }
                        when {
                            downloadState is AppUpdateDownloadState.Downloading -> {
                                StatusPillBadge(
                                    text = "Mengunduh",
                                    isSuccess = false
                                )
                            }
                            downloadState is AppUpdateDownloadState.VerifyingIntegrity -> {
                                StatusPillBadge(
                                    text = "Verifikasi",
                                    isSuccess = false
                                )
                            }
                            downloadState is AppUpdateDownloadState.PreparingInstall -> {
                                StatusPillBadge(
                                    text = "Menyiapkan",
                                    isSuccess = false
                                )
                            }
                            downloadState is AppUpdateDownloadState.ReadyToInstall -> {
                                StatusPillBadge(
                                    text = "Siap Pasang",
                                    isSuccess = true
                                )
                            }
                            updateStatus is AppUpdateStatus.UpdateAvailable -> {
                                StatusPillBadge(
                                    text = "Baru ${updateStatus.release.tagName}",
                                    isSuccess = false
                                )
                            }
                            updateStatus is AppUpdateStatus.UpToDate -> {
                                StatusPillBadge(
                                    text = "Terbaru",
                                    isSuccess = true
                                )
                            }
                            else -> Unit
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sumber Pembaruan Resmi",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "GitHub Releases · ${AppUpdateEngine.DEFAULT_REPO_SLUG}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = sem.mutedText
                            )
                        }
                        TextButton(
                            onClick = {
                                onOpenUpdateDownload(AppUpdateEngine.DEFAULT_RELEASES_PAGE_URL)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_github_releases_link_button")
                        ) {
                            Text("GitHub")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Buka halaman GitHub Releases",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cek Pembaruan Otomatis",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tampilkan peringatan saat ada rilis terbaru di GitHub",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = updateConfig.autoCheckEnabled,
                            onCheckedChange = onToggleAutoUpdateCheck,
                            modifier = Modifier.testTag("auto_update_check_toggle")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onCheckForAppUpdate,
                        enabled = updateStatus !is AppUpdateStatus.Checking &&
                            downloadState !is AppUpdateDownloadState.Downloading &&
                            downloadState !is AppUpdateDownloadState.VerifyingIntegrity &&
                            downloadState !is AppUpdateDownloadState.PreparingInstall,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("check_update_now_button")
                    ) {
                        if (updateStatus is AppUpdateStatus.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Memeriksa Rilis GitHub...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cek Pembaruan Sekarang")
                        }
                    }

                    when (updateStatus) {
                        is AppUpdateStatus.UpdateAvailable -> {
                            val release = updateStatus.release
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_available_card")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = buildString {
                                                append("Tersedia ${release.title}")
                                                if (release.isPreRelease) append(" (Beta)")
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = buildString {
                                            append("Tag: ${release.tagName}")
                                            if (release.selectedApkVariant != ApkBuildVariant.UNKNOWN) {
                                                append(" • Varian ${release.selectedApkVariant.label}")
                                            }
                                            if (!release.apkFileName.isNullOrBlank()) {
                                                append(" • ${release.apkFileName}")
                                            }
                                            val sizeBytes = release.apkSizeBytes
                                            if (sizeBytes != null && sizeBytes > 0L) {
                                                append(" (${AppUpdateEngine.formatBytesReadable(sizeBytes)})")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = sem.mutedText
                                    )
                                    val releaseShortHash = AppUpdateEngine.formatShortSha256(release.apkSha256)
                                    val hasMultipleVariants = release.apkAssets.map { it.variant }.distinct().size > 1
                                    if (releaseShortHash.isNotBlank() || hasMultipleVariants) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = buildString {
                                                if (hasMultipleVariants) {
                                                    append("Otomatis cocok dengan tanda tangan terpasang")
                                                }
                                                if (releaseShortHash.isNotBlank()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append("SHA-256: $releaseShortHash")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = sem.mutedText
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = AppUpdateEngine.cleanChangelogSnippet(release.changelog),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))

                                    AnimatedContent(
                                        targetState = downloadState,
                                        transitionSpec = {
                                            if (isReducedMotion) {
                                                fadeIn() togetherWith fadeOut()
                                            } else {
                                                fadeIn(MotionTokens.tweenSmooth(180)) togetherWith
                                                    fadeOut(MotionTokens.tweenExit(140))
                                            }
                                        },
                                        label = "settings_update_download_state"
                                    ) { dlState ->
                                        when (dlState) {
                                            is AppUpdateDownloadState.Downloading -> {
                                                val fraction = dlState.progressFraction
                                                val animatedFraction by animateFloatAsState(
                                                    targetValue = fraction ?: 0f,
                                                    animationSpec = if (isReducedMotion) snap() else MotionTokens.tweenSmooth(160),
                                                    label = "settings_update_progress"
                                                )
                                                val progressInfo = buildString {
                                                    if (fraction != null) {
                                                        append("${(fraction * 100).toInt()}% • ")
                                                    }
                                                    append(AppUpdateEngine.formatBytesReadable(dlState.downloadedBytes))
                                                    val total = dlState.totalBytes
                                                    if (total != null && total > 0L) {
                                                        append(" / ")
                                                        append(AppUpdateEngine.formatBytesReadable(total))
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("settings_update_downloading_box")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "Mengunduh APK...",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = progressInfo,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                            color = sem.mutedText
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(8.dp))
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
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    OutlinedButton(
                                                        onClick = onCancelInAppUpdate,
                                                        shape = MaterialTheme.shapes.small,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                            .testTag("cancel_update_download_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Batal Mengunduh")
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
                                                        .testTag("settings_update_verifying_button")
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Memverifikasi integritas SHA-256...")
                                                }
                                            }

                                            is AppUpdateDownloadState.ReadyToInstall -> {
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    AlertBanner(tone = BannerTone.Success) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Text(
                                                                text = if (dlState.isSha256Verified) {
                                                                    "APK ${dlState.tagName} terverifikasi SHA-256 dan siap dipasang."
                                                                } else {
                                                                    "APK ${dlState.tagName} selesai diunduh dan siap dipasang."
                                                                },
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                            val shortHash = AppUpdateEngine.formatShortSha256(dlState.sha256Hex)
                                                            if (shortHash.isNotBlank()) {
                                                                Text(
                                                                    text = if (dlState.isSha256Verified) {
                                                                        "SHA-256 cocok: $shortHash"
                                                                    } else {
                                                                        "SHA-256 lokal: $shortHash (rilis tanpa checksum)"
                                                                    },
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Button(
                                                        onClick = onInstallReadyUpdate,
                                                        shape = MaterialTheme.shapes.small,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                            .testTag("install_ready_update_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.InstallMobile,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Pasang Pembaruan")
                                                    }
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    OutlinedButton(
                                                        onClick = onClearDownloadedUpdate,
                                                        shape = MaterialTheme.shapes.small,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                            .testTag("clear_downloaded_apk_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("Hapus Berkas Unduhan")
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
                                                        .testTag("settings_update_preparing_button")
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
                                                Column(modifier = Modifier.fillMaxWidth()) {
                                                    if (dlState is AppUpdateDownloadState.Error) {
                                                        AlertBanner(tone = BannerTone.Danger) {
                                                            Text(
                                                                text = dlState.message,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(10.dp))
                                                    }

                                                    if (!release.apkDownloadUrl.isNullOrBlank()) {
                                                        Button(
                                                            onClick = onStartInAppUpdate,
                                                            shape = MaterialTheme.shapes.small,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .testTag("download_update_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Download,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(
                                                                if (dlState is AppUpdateDownloadState.Error) {
                                                                    "Coba Unduh Ulang"
                                                                } else {
                                                                    "Update Sekarang"
                                                                }
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(8.dp))
                                                        OutlinedButton(
                                                            onClick = { onOpenUpdateDownload(release.htmlUrl) },
                                                            shape = MaterialTheme.shapes.small,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .testTag("open_release_browser_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text("Buka Halaman Release di GitHub")
                                                        }
                                                    } else {
                                                        Button(
                                                            onClick = { onOpenUpdateDownload(release.htmlUrl) },
                                                            shape = MaterialTheme.shapes.small,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 48.dp)
                                                                .testTag("download_update_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text("Buka Halaman Release di GitHub")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is AppUpdateStatus.UpToDate -> {
                            Spacer(modifier = Modifier.height(12.dp))
                            AlertBanner(tone = BannerTone.Success) {
                                Text(
                                    text = buildString {
                                        append("Anda sudah menggunakan versi terbaru (v${updateStatus.currentVersion}).")
                                        if (!updateStatus.latestTag.isNullOrBlank()) {
                                            append(" Rilis GitHub terkini: ${updateStatus.latestTag}.")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is AppUpdateStatus.Error -> {
                            Spacer(modifier = Modifier.height(12.dp))
                            AlertBanner(tone = BannerTone.Danger) {
                                Text(
                                    text = updateStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        else -> Unit
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SettingsFootnote(
                    text = "Aplikasi otomatis memeriksa pembaruan dari github.com/adrnhvis/duitku/releases. Saat ada versi baru, ketuk Update Sekarang untuk mengunduh APK dengan progres di dalam aplikasi lalu memasangnya lewat dialog Android."
                )
            }
        }

        // 6. LANJUTAN + ZONA BERBAHAYA
        if (section == SettingsSection.Advanced) {
            item(key = "settings_advanced_diagnostics") {
                SettingsGroupHeader("LANJUTAN")
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { advancedExpanded = !advancedExpanded }
                            .testTag("toggle_advanced_section"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Science,
                                contentDescription = null,
                                tint = sem.mutedText,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Uji Logika Otomatis",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (advancedExpanded) "Ketuk untuk menyembunyikan" else "Ketuk untuk membuka diagnostik",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                        Icon(
                            imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (advancedExpanded) "Tutup Lanjutan" else "Buka Lanjutan",
                            tint = sem.mutedText
                        )
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Text(
                                text = "Verifikasi aturan pembagian untuk Rp 10.000, Rp 30.000, Rp 35.000, dan Rp 80.000 tanpa mengubah saldo asli.",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = onRunBuiltInTests,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("run_builtin_tests_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Jalankan Pengujian Logika")
                            }

                            if (uiState.builtInTestResults.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    uiState.builtInTestResults.forEach { testCase ->
                                        val res = testCase.result
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, sem.cardBorder)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Uji Pendapatan ${AllocationEngine.formatRupiah(testCase.amount)}",
                                                        style = MaterialTheme.typography.titleSmall
                                                    )
                                                    StatusPillBadge(
                                                        text = if (res.isEnough) "Cukup" else "Kurang",
                                                        isSuccess = res.isEnough
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                val summaryLine = res.rows.joinToString(" | ") { r ->
                                                    "${r.name}: terisi ${AllocationEngine.formatRupiah(r.filled)}, kurang ${AllocationEngine.formatRupiah(r.shortage)}"
                                                }
                                                Text(
                                                    text = summaryLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = sem.mutedText
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = "Penyangga: ${AllocationEngine.formatRupiah(res.bufferAdded)} | Jajan: ${AllocationEngine.formatRupiah(res.jajanAdded)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Zona Berbahaya terpisah dengan tombol Reset berwarna merah
            item(key = "settings_danger_zone") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "ZONA BERBAHAYA",
                    style = MaterialTheme.typography.labelLarge,
                    color = sem.danger,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("danger_zone_header")
                )
                Spacer(modifier = Modifier.height(8.dp))
                SectionCard(
                    borderColor = sem.dangerBorder,
                    containerColor = sem.dangerContainer.copy(alpha = 0.45f)
                ) {
                    SettingsListRow(
                        icon = Icons.Rounded.RestartAlt,
                        title = "Reset ke Data Awal",
                        subtitle = "Hapus semua catatan dan kembalikan setelan awal",
                        tint = sem.danger,
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("reset_all_data_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = LocalSemanticColors.current.mutedText,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsListRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val titleColor = if (tint == sem.danger) sem.danger else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (tint == sem.danger) sem.danger.copy(alpha = 0.7f) else sem.mutedText,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsFootnote(
    text: String,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = sem.mutedText,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText
        )
    }
}
