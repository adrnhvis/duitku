package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ai.AiConnectionMode
import com.example.ai.AiModelPreset
import com.example.domain.AllocationEngine
import com.example.domain.AppUpdateEngine
import com.example.domain.model.CategoryLimitPeriod
import com.example.notification.NotificationPermissionStatus
import com.example.security.AutoLockTimeout
import com.example.ui.components.AiConfigSettingsSection
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.CategoryManager
import com.example.ui.components.MoneyInput
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AturDuitUiState
import com.example.ui.viewmodel.SettingsSection
import com.example.update.AppUpdateStatus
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
    onSelectAiConnectionMode: (AiConnectionMode) -> Unit = {},
    onSaveCustomAiApiKey: (String) -> String? = { null },
    onClearCustomAiApiKey: () -> Unit = {},
    onSelectAiModelPreset: (AiModelPreset, String) -> Unit = { _, _ -> },
    onSaveGeneralSettings: (totalTarget: Long, bufferRatio: Int) -> Unit,
    onAddExpenseCategory: (String) -> String?,
    onRenameExpenseCategory: (String, String) -> String?,
    onUpdateExpenseCategoryLimit: (String, Long?, CategoryLimitPeriod) -> String?,
    onDeleteExpenseCategory: (String, String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onEnableAppLock: (pin: String, confirmPin: String) -> String?,
    onDisableAppLock: (pin: String) -> String?,
    onChangeAppPin: (oldPin: String, newPin: String, confirmNewPin: String) -> String?,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onRegisterBiometric: () -> Unit,
    onUnregisterBiometric: () -> Unit,
    onExportJsonClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    onImportJsonClick: () -> Unit,
    onSaveAppUpdateRepo: (String) -> String? = { null },
    onToggleAutoUpdateCheck: (Boolean) -> Unit = {},
    onCheckForAppUpdate: () -> Unit = {},
    onOpenUpdateDownload: (String) -> Unit = {},
    onResetAllData: () -> Unit,
    onRunBuiltInTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isDark = LocalIsDarkTheme.current
    val lockState = uiState.appLockState

    var showResetConfirm by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showDisableLockDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(true) }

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

        // 0b. KONFIGURASI AI (SUMBER KONEKSI, API KEY, DAN PILIHAN MODEL)
        if (section == SettingsSection.AiConfig) {
            item(key = "settings_ai_config") {
                AiConfigSettingsSection(
                    aiConfig = uiState.aiConfig,
                    onSelectConnectionMode = onSelectAiConnectionMode,
                    onSaveCustomApiKey = onSaveCustomAiApiKey,
                    onClearCustomApiKey = onClearCustomAiApiKey,
                    onSelectModelPreset = onSelectAiModelPreset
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

        // 2. KATEGORI PENGELUARAN
        if (section == SettingsSection.Categories) {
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
                }
                Spacer(modifier = Modifier.height(8.dp))
                SettingsFootnote(
                    text = "Pengingat terlewat tetap muncul otomatis saat aplikasi dibuka.",
                    modifier = Modifier.testTag("notification_settings_footnote")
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

        // 5b. PEMBARUAN APLIKASI (GITHUB RELEASES)
        if (section == SettingsSection.AppUpdate) {
            item(key = "settings_app_update") {
                val updateConfig = uiState.appUpdateConfig
                val updateStatus = uiState.appUpdateStatus
                var repoInput by remember(updateConfig.repoSlug) {
                    mutableStateOf(updateConfig.repoSlug)
                }
                var repoError by remember { mutableStateOf<String?>(null) }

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
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        when (updateStatus) {
                            is AppUpdateStatus.UpdateAvailable -> {
                                StatusPillBadge(
                                    text = "Baru ${updateStatus.release.tagName}",
                                    isSuccess = false
                                )
                            }
                            is AppUpdateStatus.UpToDate -> {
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
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            repoError = null
                        },
                        label = { Text("Repositori GitHub (owner/repo atau URL)") },
                        placeholder = { Text("Contoh: username/atur-duit-harian") },
                        singleLine = true,
                        isError = repoError != null,
                        supportingText = repoError?.let { err -> { Text(err) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_repo_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = {
                                val err = onSaveAppUpdateRepo(repoInput)
                                repoError = err
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("save_update_repo_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("Simpan Repo")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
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
                                text = "Periksa rilis GitHub terbaru saat membuka aplikasi",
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
                        enabled = updateStatus !is AppUpdateStatus.Checking && updateConfig.repoSlug.isNotBlank(),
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
                            Text("Memeriksa GitHub Releases...")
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
                                            text = "Tersedia ${updateStatus.release.title}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Tag rilis: ${updateStatus.release.tagName}" +
                                            if (!updateStatus.release.apkFileName.isNullOrBlank()) {
                                                " • File: ${updateStatus.release.apkFileName}"
                                            } else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sem.mutedText
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = AppUpdateEngine.cleanChangelogSnippet(updateStatus.release.changelog),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            onOpenUpdateDownload(updateStatus.release.preferredDownloadUrl)
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("download_update_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            if (!updateStatus.release.apkDownloadUrl.isNullOrBlank()) {
                                                "Unduh APK di Browser"
                                            } else {
                                                "Buka Halaman Release di Browser"
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        is AppUpdateStatus.UpToDate -> {
                            Spacer(modifier = Modifier.height(12.dp))
                            AlertBanner(tone = BannerTone.Success) {
                                Text(
                                    text = "Anda sudah menggunakan versi terbaru (v${updateStatus.currentVersion}).",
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
                    text = "Saat ada push atau rilis baru di GitHub, GitHub Actions otomatis membuat APK di halaman GitHub Releases. Ketuk tombol unduh untuk mengambil APK terbaru lewat browser."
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
