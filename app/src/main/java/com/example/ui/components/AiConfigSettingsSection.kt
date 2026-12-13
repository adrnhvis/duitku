package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiApiFormat
import com.example.ai.AiConfig
import com.example.ai.AiProviderPreset
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AiConnectionTestState
import com.example.ui.viewmodel.AiModelImportState

@Composable
fun AiConfigSettingsSection(
    aiConfig: AiConfig,
    importState: AiModelImportState,
    testState: AiConnectionTestState = AiConnectionTestState.Idle,
    onSaveCredentials: (baseUrl: String, apiFormat: AiApiFormat, apiKey: String, manualModelId: String) -> String?,
    onClearApiKey: () -> Unit,
    onImportModels: (baseUrl: String, apiFormat: AiApiFormat, apiKey: String) -> Unit,
    onSelectModel: (String) -> String?,
    onTestConnection: (baseUrl: String, apiFormat: AiApiFormat, apiKey: String, modelId: String) -> Unit = { _, _, _, _ -> }
) {
    val sem = LocalSemanticColors.current

    var baseUrlDraft by remember(aiConfig.baseUrl) {
        mutableStateOf(aiConfig.normalizedBaseUrl)
    }
    var apiFormatDraft by remember(aiConfig.apiFormat) {
        mutableStateOf(aiConfig.apiFormat)
    }
    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var credentialError by remember { mutableStateOf<String?>(null) }

    var manualModelDraft by remember(aiConfig.selectedModelId) {
        mutableStateOf(aiConfig.selectedModelId)
    }
    var manualModelError by remember { mutableStateOf<String?>(null) }
    var modelSearchQuery by remember(aiConfig.importedModels) { mutableStateOf("") }

    val activePreset = remember(baseUrlDraft, apiFormatDraft) {
        val norm = AiConfig.normalizeBaseUrl(baseUrlDraft)
        AiProviderPreset.entries.find { preset ->
            norm.equals(preset.baseUrl, ignoreCase = true)
        }
    }
    val keyPlaceholder = activePreset?.keyPlaceholder ?: when (AiConfig.resolveApiFormat(baseUrlDraft, apiFormatDraft)) {
        AiApiFormat.GEMINI, AiApiFormat.AUTO -> "AIza..."
        AiApiFormat.OPENAI_COMPATIBLE -> "sk-..."
        AiApiFormat.ANTHROPIC_CLAUDE -> "sk-ant-..."
    }
    val modelPlaceholder = activePreset?.modelPlaceholder ?: when (AiConfig.resolveApiFormat(baseUrlDraft, apiFormatDraft)) {
        AiApiFormat.GEMINI, AiApiFormat.AUTO -> "gemini-2.5-flash"
        AiApiFormat.OPENAI_COMPATIBLE -> "gpt-4o-mini"
        AiApiFormat.ANTHROPIC_CLAUDE -> "claude-sonnet-4-20250514"
    }

    val filteredImportedModels = remember(aiConfig.importedModels, modelSearchQuery) {
        val q = modelSearchQuery.trim().lowercase()
        if (q.isEmpty()) {
            aiConfig.importedModels
        } else {
            aiConfig.importedModels.filter {
                it.id.lowercase().contains(q) || it.displayName.lowercase().contains(q)
            }
        }
    }

    val isImporting = importState is AiModelImportState.Loading
    val isTesting = testState is AiConnectionTestState.Testing
    val isBusy = isImporting || isTesting
    val isLocalHttpDraft = remember(baseUrlDraft) {
        AiConfig.normalizeBaseUrl(baseUrlDraft).startsWith("http://", ignoreCase = true)
    }

    LaunchedEffect(importState, testState, aiConfig.hasCustomApiKey) {
        if ((importState is AiModelImportState.Success || testState is AiConnectionTestState.Success) &&
            aiConfig.hasCustomApiKey &&
            apiKeyDraft.isNotBlank()
        ) {
            apiKeyDraft = ""
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Base URL, Format API & API Key Sendiri (Wajib)
        Column {
            Text(
                text = "ENDPOINT & API KEY (WAJIB)",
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Koneksi Asisten AI",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = aiConfig.summaryBadgeLabel(),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPillBadge(
                        text = when {
                            aiConfig.isConfigured -> "Siap Pakai"
                            aiConfig.hasCustomApiKey || aiConfig.isLocalHttpEndpoint -> "Pilih Model"
                            else -> "Perlu Key"
                        },
                        isSuccess = aiConfig.isConfigured
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Preset Cepat Penyedia",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProviderPreset.entries.forEach { preset ->
                        val selected = activePreset == preset
                        InputChip(
                            selected = selected,
                            onClick = {
                                baseUrlDraft = preset.baseUrl
                                apiFormatDraft = preset.apiFormat
                                credentialError = null
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_provider_preset_${preset.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrlDraft,
                    onValueChange = {
                        baseUrlDraft = it
                        credentialError = null
                    },
                    label = { Text("Base URL Endpoint") },
                    placeholder = { Text(AiConfig.DEFAULT_GEMINI_BASE_URL) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_base_url_input")
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Format API",
                    style = MaterialTheme.typography.labelMedium,
                    color = sem.mutedText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiApiFormat.entries.forEach { format ->
                        FilterChip(
                            selected = apiFormatDraft == format,
                            onClick = {
                                apiFormatDraft = format
                                credentialError = null
                            },
                            label = { Text(format.shortLabel) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_api_format_${format.key}")
                        )
                    }
                }
                Text(
                    text = apiFormatDraft.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )

                Spacer(modifier = Modifier.height(12.dp))
                if (aiConfig.hasCustomApiKey) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, sem.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_saved_key_badge")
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
                        credentialError = null
                    },
                    label = {
                        Text(
                            when {
                                aiConfig.hasCustomApiKey -> "Ganti API Key (kosongkan jika tetap)"
                                isLocalHttpDraft -> "API Key (opsional untuk http:// lokal)"
                                else -> "Masukkan API Key Sendiri (Wajib)"
                            }
                        )
                    },
                    placeholder = { Text(keyPlaceholder) },
                    singleLine = true,
                    isError = credentialError != null,
                    supportingText = credentialError?.let { msg -> { Text(msg) } },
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

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val err = onSaveCredentials(
                                baseUrlDraft,
                                apiFormatDraft,
                                apiKeyDraft,
                                manualModelDraft
                            )
                            if (err == null) {
                                apiKeyDraft = ""
                                credentialError = null
                            } else {
                                credentialError = err
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_ai_custom_key_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (aiConfig.hasCustomApiKey || isLocalHttpDraft) {
                                "Simpan Konfigurasi"
                            } else {
                                "Simpan Key & URL"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (aiConfig.hasCustomApiKey) {
                        OutlinedButton(
                            onClick = {
                                apiKeyDraft = ""
                                credentialError = null
                                onClearApiKey()
                            },
                            enabled = !isBusy,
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
                    text = "Semua permintaan AI memakai Base URL dan API Key Anda sendiri yang disimpan lokal di perangkat ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
        }

        // 2. Import & Pilih Model AI
        Column {
            Text(
                text = "IMPORT & PILIH MODEL AI",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            SectionCard(modifier = Modifier.testTag("ai_config_model_card")) {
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
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Model AI Aktif",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = aiConfig.resolvedModelId().ifBlank { "Belum ada model dipilih" },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (aiConfig.resolvedModelId().isNotEmpty()) {
                                        FontFamily.Monospace
                                    } else {
                                        FontFamily.Default
                                    }
                                ),
                                color = if (aiConfig.resolvedModelId().isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    sem.mutedText
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        credentialError = null
                        onImportModels(baseUrlDraft, apiFormatDraft, apiKeyDraft)
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_import_models_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mengimpor Daftar Model...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (aiConfig.importedModels.isEmpty()) {
                                "Import Model Otomatis"
                            } else {
                                "Import Ulang Daftar Model"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                when (importState) {
                    is AiModelImportState.Success -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AlertBanner(tone = BannerTone.Success) {
                            Text(
                                text = "${importState.importedCount} model berhasil diimpor dari server. Pilih salah satu dari daftar di bawah atau ketik ID manual.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    is AiModelImportState.Error -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AlertBanner(
                            tone = BannerTone.Danger,
                            modifier = Modifier.testTag("ai_import_error_banner")
                        ) {
                            AiErrorDetailBlock(
                                message = importState.message,
                                technicalDetail = importState.technicalDetail,
                                detailToggleTag = "ai_import_error_detail_toggle"
                            )
                        }
                    }

                    else -> Unit
                }

                if (aiConfig.importedModels.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = modelSearchQuery,
                        onValueChange = { modelSearchQuery = it },
                        label = { Text("Cari model (${aiConfig.importedModels.size} tersedia)") },
                        placeholder = { Text("Ketik nama model, mis. flash / gpt-4o / claude") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_model_search_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredImportedModels.isEmpty()) {
                        Text(
                            text = "Tidak ada model yang cocok dengan \"$modelSearchQuery\". Anda tetap bisa mengetik ID model manual di bawah.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    } else {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, sem.cardBorder),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                filteredImportedModels.forEachIndexed { idx, model ->
                                    val selected = model.id.equals(aiConfig.resolvedModelId(), ignoreCase = true)
                                    val secondary = model.secondaryLabel()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                } else {
                                                    MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                                }
                                            )
                                            .clickable(role = Role.RadioButton) {
                                                manualModelDraft = model.id
                                                manualModelError = null
                                                onSelectModel(model.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("ai_imported_model_item_$idx"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = model.id,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!secondary.isNullOrBlank()) {
                                                Text(
                                                    text = secondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sem.mutedText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Model terpilih",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (idx < filteredImportedModels.lastIndex) {
                                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.55f))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = manualModelDraft,
                    onValueChange = {
                        manualModelDraft = it
                        manualModelError = null
                    },
                    label = { Text("Atau Ketik ID Model Manual") },
                    placeholder = { Text(modelPlaceholder) },
                    singleLine = true,
                    isError = manualModelError != null,
                    supportingText = manualModelError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_custom_model_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val err = onSelectModel(manualModelDraft)
                            manualModelError = err
                        },
                        enabled = !isBusy && manualModelDraft.trim().isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_ai_custom_model_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "Terapkan Model",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            credentialError = null
                            manualModelError = null
                            onTestConnection(
                                baseUrlDraft,
                                apiFormatDraft,
                                apiKeyDraft,
                                manualModelDraft
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_test_connection_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Menguji...",
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tes Koneksi",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                when (testState) {
                    is AiConnectionTestState.Success -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AlertBanner(
                            tone = BannerTone.Success,
                            modifier = Modifier.testTag("ai_test_success_banner")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Koneksi berhasil • ${testState.formatLabel} • ${testState.modelId} (${testState.latencyMs} ms)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Respons uji: \"${testState.replyPreview}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    is AiConnectionTestState.Error -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        AlertBanner(
                            tone = BannerTone.Danger,
                            modifier = Modifier.testTag("ai_test_error_banner")
                        ) {
                            AiErrorDetailBlock(
                                message = testState.message,
                                technicalDetail = testState.technicalDetail,
                                detailToggleTag = "ai_test_error_detail_toggle"
                            )
                        }
                    }

                    else -> Unit
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Perubahan Base URL, API key, dan model langsung berlaku untuk Saran Keuangan Harian dan Input Cepat AI.",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
