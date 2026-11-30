package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.notification.NotificationPermissionStatus
import com.example.security.AutoLockTimeout
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.CardHeaderRow
import com.example.ui.components.CategoryManager
import com.example.ui.components.MoneyInput
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

/**
 * Halaman Pengaturan bergaya daftar terkelompok iOS Settings:
 * - Keuangan (target harian, Pembagian Sisa Uang Penyangga/Jajan)
 * - Kategori Pengeluaran (CRUD kategori catatan pengeluaran)
 * - Notifikasi
 * - Keamanan (Kunci Aplikasi)
 * - Data (Ekspor / Impor / Reset)
 * - Lanjutan (Uji Logika Otomatis, tersembunyi secara default)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: AturDuitUiState,
    onSaveGeneralSettings: (totalTarget: Long, bufferRatio: Int) -> Unit,
    onAddExpenseCategory: (String) -> String?,
    onRenameExpenseCategory: (String, String) -> String?,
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
    onResetAllData: () -> Unit,
    onRunBuiltInTests: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val lockState = uiState.appLockState

    var showResetConfirm by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showDisableLockDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }

    var targetInput by remember(uiState.snapshot.totalTarget) {
        mutableStateOf(uiState.snapshot.totalTarget.toString())
    }
    var bufferRatioInput by remember(uiState.snapshot.bufferRatio) {
        mutableStateOf(uiState.snapshot.bufferRatio.toString())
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
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Semua Data?") },
            text = {
                Text("Yakin ingin menghapus semua catatan dan kembali ke pengaturan awal?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAllData()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_reset_button")
                ) {
                    Text("Ya, Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. KEUANGAN
        item {
            SettingsGroupHeader("KEUANGAN")
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard {
                MoneyInput(
                    valueDigits = targetInput,
                    onValueDigitsChange = { targetInput = it },
                    label = "Total Target Harian (Rp)",
                    modifier = Modifier.testTag("setting_target_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Pembagian Sisa Uang (Penyangga / Jajan)",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(8.dp))

                val parsedRatio = (bufferRatioInput.toIntOrNull() ?: 0).coerceIn(0, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = bufferRatioInput,
                        onValueChange = { raw ->
                            bufferRatioInput = raw.filter { it.isDigit() }.take(3)
                        },
                        label = { Text("Penyangga (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("setting_buffer_ratio_input")
                    )
                    OutlinedTextField(
                        value = (100 - parsedRatio).toString(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Jajan (%)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        val target = targetInput.toLongOrNull() ?: 0L
                        val ratio = bufferRatioInput.toIntOrNull() ?: -1
                        onSaveGeneralSettings(target, ratio)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("save_general_settings_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Simpan Pengaturan", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // 1b. KATEGORI PENGELUARAN
        item {
            SettingsGroupHeader("KATEGORI PENGELUARAN")
            Spacer(modifier = Modifier.height(8.dp))
            CategoryManager(
                categories = uiState.expenseCategories,
                dailyExpenses = uiState.dailyExpenses,
                onAddCategory = onAddExpenseCategory,
                onRenameCategory = onRenameExpenseCategory,
                onDeleteCategory = onDeleteExpenseCategory
            )
        }

        // 2. NOTIFIKASI
        item {
            SettingsGroupHeader("NOTIFIKASI")
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard(modifier = Modifier.testTag("notification_settings_card")) {
                CardHeaderRow(
                    title = "Notifikasi Pengingat",
                    trailing = {
                        val isGranted = uiState.notificationPermissionStatus == NotificationPermissionStatus.GRANTED
                        StatusPillBadge(
                            text = uiState.notificationPermissionStatus.label,
                            isSuccess = isGranted,
                            modifier = Modifier.testTag("notification_permission_status_badge")
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Status izin saat ini: ${uiState.notificationPermissionStatus.label} • Jadwal aktif: ${uiState.scheduledNotificationCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))
                AlertBanner(tone = BannerTone.Warning) {
                    Text(
                        text = "Notifikasi paling andal saat aplikasi terbuka. Pengingat yang terlewat akan muncul saat aplikasi dibuka.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRequestNotificationPermission,
                    enabled = uiState.notificationPermissionStatus == NotificationPermissionStatus.DENIED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("request_notification_permission_button"),
                    shape = MaterialTheme.shapes.small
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

        // 3. KEAMANAN
        item {
            SettingsGroupHeader("KEAMANAN")
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard(modifier = Modifier.testTag("security_settings_card")) {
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
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Kunci Aplikasi",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Kunci aplikasi dengan PIN & sidik jari",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                    }
                    Switch(
                        checked = lockState.isEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                showSetPinDialog = true
                            } else {
                                showDisableLockDialog = true
                            }
                        },
                        modifier = Modifier.testTag("app_lock_toggle")
                    )
                }

                if (lockState.isEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = sem.cardBorder)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Kunci otomatis setelah tidak aktif:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AutoLockTimeout.entries.forEach { option ->
                            FilterChip(
                                selected = lockState.autoLockTimeout == option,
                                onClick = { onSetAutoLockTimeout(option) },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("autolock_${option.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    val bioRegistered = !lockState.biometricCredentialId.isNullOrBlank()
                    OutlinedButton(
                        onClick = {
                            if (bioRegistered) {
                                onUnregisterBiometric()
                            } else {
                                onRegisterBiometric()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("biometric_register_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (bioRegistered) {
                                "Nonaktifkan Sidik Jari (Terdaftar)"
                            } else {
                                "Aktifkan Sidik Jari / Kunci Layar"
                            }
                        )
                    }

                    if (!lockState.biometricStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        AlertBanner(
                            tone = if (bioRegistered && lockState.isBiometricAvailable) {
                                BannerTone.Success
                            } else {
                                BannerTone.Warning
                            }
                        ) {
                            Text(
                                text = lockState.biometricStatusMessage,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showChangePinDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("change_pin_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("Ganti PIN")
                        }
                        OutlinedButton(
                            onClick = { showDisableLockDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("disable_lock_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("Matikan kunci")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                AlertBanner(tone = BannerTone.Warning) {
                    Text(
                        text = "Kunci ini mencegah orang meminjam HP membuka aplikasi, bukan enkripsi data.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // 4. DATA
        item {
            SettingsGroupHeader("DATA")
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard {
                Text(
                    text = "Cadangan Data (Ekspor / Impor)",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Data tersimpan otomatis di perangkat ini (offline). Ekspor secara berkala untuk cadangan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportJsonClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_json_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ekspor JSON")
                    }
                    OutlinedButton(
                        onClick = onExportCsvClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_csv_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ekspor CSV")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onImportJsonClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("import_json_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Impor Cadangan JSON")
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = sem.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("reset_all_data_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset ke Data Awal")
                }
            }
        }

        // 5. LANJUTAN (Uji Logika Otomatis — tersembunyi secara default)
        item {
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
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onConfirm: (pin: String, confirmPin: String) -> String?
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur PIN Kunci Aplikasi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan PIN 4–6 digit angka untuk mengaktifkan kunci aplikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalSemanticColors.current.mutedText
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("PIN Baru (4–6 digit)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        confirmPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("Ulangi PIN Baru") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_pin_confirm_input")
                )
                errorMsg?.let { err ->
                    AlertBanner(tone = BannerTone.Danger) {
                        Text(text = err, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onConfirm(pin, confirmPin)
                    if (err != null) errorMsg = err
                },
                modifier = Modifier.testTag("confirm_setup_pin_button")
            ) {
                Text("Aktifkan Kunci")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun ChangePinDialog(
    cooldownSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (oldPin: String, newPin: String, confirmNewPin: String) -> String?
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ganti PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = oldPin,
                    onValueChange = { raw ->
                        oldPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("PIN Lama") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = cooldownSeconds == 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("old_pin_input")
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { raw ->
                        newPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("PIN Baru (4–6 digit)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_pin_input")
                )
                OutlinedTextField(
                    value = confirmNewPin,
                    onValueChange = { raw ->
                        confirmNewPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("Konfirmasi PIN Baru") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_new_pin_input")
                )
                if (cooldownSeconds > 0) {
                    AlertBanner(tone = BannerTone.Danger) {
                        Text("Tunggu $cooldownSeconds detik sebelum mencoba lagi.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    errorMsg?.let { err ->
                        AlertBanner(tone = BannerTone.Danger) {
                            Text(text = err, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onConfirm(oldPin, newPin, confirmNewPin)
                    if (err != null) errorMsg = err
                },
                enabled = cooldownSeconds == 0,
                modifier = Modifier.testTag("confirm_change_pin_button")
            ) {
                Text("Simpan PIN Baru")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun DisableLockDialog(
    cooldownSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (pin: String) -> String?
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Matikan Kunci Aplikasi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan PIN saat ini untuk mematikan kunci aplikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalSemanticColors.current.mutedText
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("PIN Saat Ini") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = cooldownSeconds == 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("disable_lock_pin_input")
                )
                if (cooldownSeconds > 0) {
                    AlertBanner(tone = BannerTone.Danger) {
                        Text("Tunggu $cooldownSeconds detik sebelum mencoba lagi.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    errorMsg?.let { err ->
                        AlertBanner(tone = BannerTone.Danger) {
                            Text(text = err, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onConfirm(pin)
                    if (err != null) errorMsg = err
                },
                enabled = cooldownSeconds == 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalSemanticColors.current.danger,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_disable_lock_button")
            ) {
                Text("Matikan Kunci")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
