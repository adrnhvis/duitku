package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiConfig
import com.example.ai.AiConnectionMode
import com.example.ai.AiModelPreset
import com.example.ui.theme.LocalSemanticColors

@Composable
fun AiConfigSettingsSection(
    aiConfig: AiConfig,
    onSelectConnectionMode: (AiConnectionMode) -> Unit,
    onSaveCustomApiKey: (String) -> String?,
    onClearCustomApiKey: () -> Unit,
    onSelectModelPreset: (AiModelPreset, String) -> Unit
) {
    val sem = LocalSemanticColors.current

    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var apiKeyError by remember { mutableStateOf<String?>(null) }

    var customModelDraft by remember(aiConfig.customModelId) {
        mutableStateOf(aiConfig.customModelId)
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Status aktif + sumber koneksi & API key
        Column {
            Text(
                text = "SUMBER KONEKSI & API KEY",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard(modifier = Modifier.testTag("ai_config_connection_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Koneksi Asisten AI",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = aiConfig.summaryBadgeLabel(),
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
                            text = if (aiConfig.connectionMode == AiConnectionMode.CUSTOM_API_KEY) {
                                if (aiConfig.hasCustomApiKey) "Key Aktif" else "Perlu Key"
                            } else {
                                "Bawaan"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

                AiConnectionMode.entries.forEachIndexed { idx, mode ->
                    val selected = aiConfig.connectionMode == mode
                    val modeIcon = when (mode) {
                        AiConnectionMode.FIREBASE_DEFAULT -> Icons.Rounded.CloudDone
                        AiConnectionMode.CUSTOM_API_KEY -> Icons.Rounded.Key
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(role = Role.RadioButton) {
                                apiKeyError = null
                                onSelectConnectionMode(mode)
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                            .testTag("ai_connection_mode_${mode.key}"),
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
                        RadioButton(selected = selected, onClick = null)
                    }
                    if (idx < AiConnectionMode.entries.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                    }
                }

                AnimatedVisibility(
                    visible = aiConfig.connectionMode == AiConnectionMode.CUSTOM_API_KEY
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(12.dp))

                        if (aiConfig.hasCustomApiKey) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, sem.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Key tersimpan saat ini: ${aiConfig.maskedApiKey}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
                                apiKeyError = null
                            },
                            label = {
                                Text(
                                    if (aiConfig.hasCustomApiKey) {
                                        "Ganti dengan API Key Gemini baru"
                                    } else {
                                        "Masukkan API Key Gemini"
                                    }
                                )
                            },
                            placeholder = { Text("AIza...") },
                            singleLine = true,
                            isError = apiKeyError != null,
                            supportingText = apiKeyError?.let { msg -> { Text(msg) } },
                            visualTransformation = if (showApiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("toggle_ai_key_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (showApiKey) {
                                            "Sembunyikan API Key"
                                        } else {
                                            "Tampilkan API Key"
                                        }
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_key_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val err = onSaveCustomApiKey(apiKeyDraft)
                                    if (err == null) {
                                        apiKeyDraft = ""
                                        apiKeyError = null
                                    } else {
                                        apiKeyError = err
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_ai_custom_key_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = if (aiConfig.hasCustomApiKey) "Perbarui Key" else "Simpan Key",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (aiConfig.hasCustomApiKey) {
                                OutlinedButton(
                                    onClick = {
                                        apiKeyDraft = ""
                                        apiKeyError = null
                                        onClearCustomApiKey()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("clear_ai_custom_key_button"),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Hapus Key",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "API key disimpan lokal di perangkat ini saja, disamarkan di tampilan, dan langsung aktif untuk Saran Keuangan maupun Input Cepat AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                }
            }
        }

        // 2. Pilihan Model AI
        Column {
            Text(
                text = "PILIHAN MODEL AI",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard(modifier = Modifier.testTag("ai_config_model_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Model AI Utama",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))

                AiModelPreset.entries.forEachIndexed { idx, preset ->
                    val enabled = preset.supportsFirebase ||
                        aiConfig.connectionMode == AiConnectionMode.CUSTOM_API_KEY
                    val selected = aiConfig.modelPreset == preset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(
                                enabled = enabled,
                                role = Role.RadioButton
                            ) {
                                onSelectModelPreset(preset, customModelDraft)
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                            .testTag("ai_model_preset_${preset.key}"),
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
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = if (!enabled) {
                                    sem.mutedText.copy(alpha = 0.5f)
                                } else if (selected) {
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
                                text = preset.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    sem.mutedText.copy(alpha = 0.65f)
                                }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (!enabled) {
                                    "Aktifkan API Key Gemini Sendiri di atas untuk memakai ID model kustom"
                                } else {
                                    preset.description
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            enabled = enabled
                        )
                    }
                    if (idx < AiModelPreset.entries.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                    }
                }

                AnimatedVisibility(
                    visible = aiConfig.connectionMode == AiConnectionMode.CUSTOM_API_KEY &&
                        aiConfig.modelPreset == AiModelPreset.CUSTOM_MODEL
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = customModelDraft,
                            onValueChange = { customModelDraft = it },
                            label = { Text("ID Model Gemini Kustom") },
                            placeholder = { Text("gemini-2.5-flash atau gemini-3.5-flash-lite") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_custom_model_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                onSelectModelPreset(AiModelPreset.CUSTOM_MODEL, customModelDraft)
                            },
                            enabled = customModelDraft.trim().isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_ai_custom_model_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Terapkan Model Kustom",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Perubahan key maupun model langsung berlaku untuk Saran Keuangan Harian dan Input Cepat AI.",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
