package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ReminderEngine
import com.example.ui.theme.LocalSemanticColors

@Composable
fun DebtWhatsAppShareDialog(
    personName: String,
    initialMessage: String,
    onDismiss: () -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val sem = LocalSemanticColors.current

    var message by remember(initialMessage) { mutableStateOf(initialMessage) }
    var phoneInput by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val normalizedPreview = remember(phoneInput) {
        if (phoneInput.isBlank()) null else ReminderEngine.normalizeWhatsAppPhoneNumber(phoneInput)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (personName.isNotBlank()) "Kirim ke $personName" else "Kirim Pengingat WhatsApp",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = {
                        phoneInput = it.take(24)
                        phoneError = null
                    },
                    label = { Text("Nomor WhatsApp (Opsional)") },
                    placeholder = { Text("Contoh: 081234567890 atau 62812...") },
                    singleLine = true,
                    isError = phoneError != null,
                    supportingText = {
                        when {
                            phoneError != null -> Text(phoneError ?: "")
                            normalizedPreview != null -> Text(
                                text = "Siap kirim ke +$normalizedPreview",
                                color = sem.success
                            )
                            else -> Text("Kosongkan untuk memilih kontak langsung saat berbagi.")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wa_phone_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(1500) },
                    label = { Text("Isi Pesan") },
                    minLines = 4,
                    maxLines = 8,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wa_message_input")
                )

                OutlinedButton(
                    onClick = {
                        val cleanMsg = message.trim()
                        if (cleanMsg.isEmpty()) {
                            onNotifyMessage("Isi pesan tidak boleh kosong.")
                            return@OutlinedButton
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Tagihan Atur Duit Harian", cleanMsg))
                        onNotifyMessage("Pesan berhasil disalin ke papan klip.")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wa_copy_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salin Pesan")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanMsg = message.trim()
                    if (cleanMsg.isEmpty()) {
                        onNotifyMessage("Isi pesan tidak boleh kosong.")
                        return@Button
                    }
                    if (phoneInput.isNotBlank()) {
                        val normalized = ReminderEngine.normalizeWhatsAppPhoneNumber(phoneInput)
                        if (normalized == null) {
                            phoneError = "Nomor WhatsApp tidak valid (contoh: 081234567890)."
                            return@Button
                        }
                        val waUrl = "https://wa.me/$normalized?text=${Uri.encode(cleanMsg)}"
                        val viewIntent = Intent(Intent.ACTION_VIEW, waUrl.toUri()).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try {
                            context.startActivity(viewIntent)
                            onDismiss()
                        } catch (_: ActivityNotFoundException) {
                            sharePlainText(context, cleanMsg)
                            onDismiss()
                        } catch (_: Exception) {
                            sharePlainText(context, cleanMsg)
                            onDismiss()
                        }
                    } else {
                        sharePlainText(context, cleanMsg)
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wa_send_button"),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Kirim WhatsApp")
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

private fun sharePlainText(context: Context, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, "Kirim Pengingat via WhatsApp / Aplikasi Lain").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
