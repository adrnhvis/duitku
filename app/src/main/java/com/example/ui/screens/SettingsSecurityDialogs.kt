package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.theme.LocalSemanticColors

/**
 * Dialog pengaturan PIN, ganti PIN, matikan kunci aplikasi, serta dialog konfirmasi Reset Data
 * (yang mewajibkan mengetik kata RESET).
 */
@Composable
internal fun SetPinDialog(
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_setup_pin_button")
            ) {
                Text("Aktifkan Kunci")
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

@Composable
internal fun ChangePinDialog(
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_change_pin_button")
            ) {
                Text("Simpan PIN Baru")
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

@Composable
internal fun DisableLockDialog(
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_disable_lock_button")
            ) {
                Text("Matikan Kunci")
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

/**
 * Dialog konfirmasi Reset ke Data Awal yang mewajibkan mengetik kata "RESET".
 */
@Composable
internal fun ResetConfirmDialog(
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    val sem = LocalSemanticColors.current
    var confirmText by remember { mutableStateOf("") }
    val isReady = confirmText.trim() == "RESET"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Reset Semua Data?",
                color = sem.danger,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Semua catatan pendapatan, pos, pengeluaran, tugas, dan hutang/piutang akan dihapus permanen serta dikembalikan ke pengaturan awal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Text(
                    text = "Ketik kata RESET untuk melanjutkan:",
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = { confirmText = it },
                    placeholder = { Text("RESET") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_confirm_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmReset,
                enabled = isReady,
                colors = ButtonDefaults.buttonColors(
                    containerColor = sem.danger,
                    contentColor = Color.White,
                    disabledContainerColor = sem.danger.copy(alpha = 0.25f),
                    disabledContentColor = Color.White.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_reset_button")
            ) {
                Text("Ya, Reset")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_reset_button")
            ) {
                Text("Batal")
            }
        }
    )
}
