package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.R
import com.example.ai.AiExpenseDraftItem
import com.example.ai.ReceiptImageLoader
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyExpenseType
import com.example.ui.components.AiDraftReviewCard
import com.example.ui.components.AiErrorDetailBlock
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.EditAiDraftSheet
import com.example.ui.components.MoneyText
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AiQuickExpenseState
import com.example.ui.viewmodel.AturDuitUiState
import java.io.File

private val SAMPLE_PROMPTS = listOf(
    "Bensin 25rb & makan siang 18rb",
    "Kulak gula 45rb & minyak 32rb",
    "Kopi susu 15rb kemarin"
)

@Composable
fun AiQuickExpenseScreen(
    uiState: AturDuitUiState,
    onInputTextChange: (String) -> Unit,
    onImageUriChange: (String?) -> Unit,
    onClearAll: () -> Unit,
    onAnalyze: (Bitmap?) -> Unit,
    onToggleDraftSelected: (String) -> Unit,
    onUpdateDraft: (
        draftId: String,
        nama: String,
        nominal: Long,
        jenis: DailyExpenseType,
        kategoriId: String,
        tanggalIso: String,
        catatan: String,
        cashSourcePosId: String?,
        jenisKey: String
    ) -> String?,
    onRemoveDraft: (String) -> Unit,
    onConfirmSingleDraft: (String) -> Unit,
    onConfirmSelectedDrafts: () -> Unit,
    onOpenExpensesTab: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sem = LocalSemanticColors.current

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isDecodingImage by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var editingDraft by remember { mutableStateOf<AiExpenseDraftItem?>(null) }

    val imageUriString = uiState.aiQuickExpenseImageUri
    LaunchedEffect(imageUriString) {
        if (imageUriString.isNullOrBlank()) {
            previewBitmap = null
            isDecodingImage = false
        } else {
            isDecodingImage = true
            val decoded = ReceiptImageLoader.loadScaledBitmap(context, imageUriString.toUri())
            previewBitmap = decoded
            isDecodingImage = false
            if (decoded == null) {
                onNotifyMessage("Foto struk tidak dapat dibaca. Coba pilih foto lain.")
                onImageUriChange(null)
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImageUriChange(uri.toString())
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            onImageUriChange(captured.toString())
        }
    }

    editingDraft?.let { draftToEdit ->
        EditAiDraftSheet(
            draft = draftToEdit,
            categories = uiState.expenseCategories,
            positions = uiState.snapshot.positions,
            bufferBalance = uiState.snapshot.bufferBalance,
            jajanBalance = uiState.snapshot.jajanBalance,
            existingRecords = uiState.dailyExpenses,
            expenseTypes = uiState.expenseTypes,
            onDismiss = { editingDraft = null },
            onSave = { nama, nominal, jenis, kategoriId, tanggalIso, catatan, cashSourcePosId, jenisKey ->
                val err = onUpdateDraft(
                    draftToEdit.id,
                    nama,
                    nominal,
                    jenis,
                    kategoriId,
                    tanggalIso,
                    catatan,
                    cashSourcePosId,
                    jenisKey
                )
                if (err == null) {
                    editingDraft = null
                }
                err
            }
        )
    }

    val quickState = uiState.aiQuickExpenseState
    val isAnalyzing = quickState is AiQuickExpenseState.Analyzing
    val hasAnyInput = uiState.aiQuickExpenseInputText.isNotBlank() ||
        uiState.aiQuickExpenseImageUri != null ||
        quickState !is AiQuickExpenseState.Idle

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ai_quick_expense_screen_list"),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "ai_quick_input_card") {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Catat Pengeluaran via AI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = uiState.aiConfig.summaryBadgeLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                    }
                    IconButton(
                        onClick = onOpenAiSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_quick_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Atur Key dan Model AI",
                            tint = sem.mutedText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(id = R.string.ai_quick_expense_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )

                if (!uiState.aiConfig.isConfigured) {
                    Spacer(modifier = Modifier.height(12.dp))
                    AlertBanner(
                        tone = BannerTone.Warning,
                        modifier = Modifier.testTag("ai_quick_missing_config_banner")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "API Key & Model AI Wajib Diatur",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Masukkan Base URL, API Key Anda sendiri, lalu impor atau pilih model terlebih dahulu.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onOpenAiSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_quick_setup_config_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Buka Konfigurasi AI", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.aiQuickExpenseInputText,
                    onValueChange = onInputTextChange,
                    label = { Text("Tulis catatan pengeluaran bebas") },
                    placeholder = { Text("Contoh: Beli bensin 25rb, makan siang 18rb, dan kulak gula 45rb") },
                    minLines = 3,
                    maxLines = 6,
                    enabled = !isAnalyzing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_quick_text_input"),
                    shape = MaterialTheme.shapes.small
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SAMPLE_PROMPTS.forEachIndexed { idx, sample ->
                        AssistChip(
                            onClick = { onInputTextChange(sample) },
                            enabled = !isAnalyzing,
                            label = { Text(sample, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_quick_sample_chip_$idx")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isAnalyzing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_quick_pick_photo_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(id = R.string.ai_quick_expense_pick_photo))
                    }

                    OutlinedButton(
                        onClick = {
                            val uri = createTempReceiptUri(context)
                            if (uri == null) {
                                onNotifyMessage("Tidak dapat menyiapkan file sementara untuk kamera.")
                            } else {
                                pendingCameraUri = uri
                                runCatching {
                                    cameraLauncher.launch(uri)
                                }.onFailure {
                                    pendingCameraUri = null
                                    onNotifyMessage("Kamera tidak tersedia pada perangkat ini.")
                                }
                            }
                        },
                        enabled = !isAnalyzing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_quick_take_photo_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(id = R.string.ai_quick_expense_take_photo))
                    }
                }

                if (imageUriString != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, sem.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pratinjau Foto Struk",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = { onImageUriChange(null) },
                                    enabled = !isAnalyzing,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ai_quick_remove_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hapus Foto")
                                }
                            }

                            when {
                                isDecodingImage -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    }
                                }
                                previewBitmap != null -> {
                                    Image(
                                        bitmap = previewBitmap!!.asImageBitmap(),
                                        contentDescription = "Pratinjau foto struk belanja",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .testTag("ai_quick_receipt_preview")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onAnalyze(previewBitmap) },
                        enabled = !isAnalyzing && !isDecodingImage &&
                            (uiState.aiQuickExpenseInputText.isNotBlank() || previewBitmap != null),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ai_quick_analyze_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAnalyzing) "Menganalisis..." else stringResource(id = R.string.ai_quick_expense_analyze),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (hasAnyInput) {
                        OutlinedButton(
                            onClick = onClearAll,
                            enabled = !isAnalyzing,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ai_quick_clear_button")
                        ) {
                            Text("Bersihkan")
                        }
                    }
                }
            }
        }

        when (quickState) {
            AiQuickExpenseState.Idle -> Unit

            AiQuickExpenseState.Analyzing -> {
                item(key = "ai_quick_analyzing_card") {
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Membaca Catatan & Struk...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "AI sedang menyiapkan daftar draf untuk Anda periksa.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                    }
                }
            }

            is AiQuickExpenseState.Error -> {
                item(key = "ai_quick_error_card") {
                    AlertBanner(
                        tone = BannerTone.Danger,
                        modifier = Modifier.testTag("ai_quick_error_banner")
                    ) {
                        Text(
                            text = "Gagal Menganalisis Masukan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AiErrorDetailBlock(
                            message = quickState.message,
                            technicalDetail = quickState.technicalDetail,
                            detailToggleTag = "ai_quick_error_detail_toggle"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onAnalyze(previewBitmap) },
                                enabled = !isDecodingImage &&
                                    (uiState.aiQuickExpenseInputText.isNotBlank() || previewBitmap != null),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_quick_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenAiSettings,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_quick_error_open_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Atur AI", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            is AiQuickExpenseState.ReviewReady -> {
                val unsavedSelected = quickState.drafts.filter { it.isSelected && !it.isSaved }
                val savedCount = quickState.drafts.count { it.isSaved }
                val selectedTotal = unsavedSelected.sumOf { it.nominal }

                item(key = "ai_quick_review_summary_card") {
                    SectionCard(modifier = Modifier.testTag("ai_quick_review_summary_card")) {
                        Text(
                            text = "Tinjau Sebelum Simpan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (quickState.summaryNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = quickState.summaryNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (unsavedSelected.isNotEmpty()) {
                                        "${unsavedSelected.size} draf siap disimpan"
                                    } else if (savedCount == quickState.drafts.size) {
                                        "Semua draf ($savedCount) sudah tersimpan"
                                    } else {
                                        "Centang draf yang ingin disimpan"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                                if (unsavedSelected.isNotEmpty()) {
                                    MoneyText(
                                        text = AllocationEngine.formatRupiah(selectedTotal),
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (savedCount > 0) {
                                OutlinedButton(
                                    onClick = onOpenExpensesTab,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ai_quick_open_expenses_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Lihat Pengeluaran")
                                }
                            }
                        }

                        if (unsavedSelected.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onConfirmSelectedDrafts,
                                enabled = !uiState.isProcessingTransaction,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_quick_confirm_selected_button")
                            ) {
                                Text(
                                    text = "${stringResource(id = R.string.ai_quick_expense_confirm_selected)} (${unsavedSelected.size})",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                items(
                    items = quickState.drafts,
                    key = { it.id }
                ) { draft ->
                    AiDraftReviewCard(
                        draft = draft,
                        categories = uiState.expenseCategories,
                        positions = uiState.snapshot.positions,
                        existingRecords = uiState.dailyExpenses,
                        isProcessingTransaction = uiState.isProcessingTransaction,
                        expenseTypes = uiState.expenseTypes,
                        onToggleSelected = { onToggleDraftSelected(draft.id) },
                        onEditClick = { editingDraft = draft },
                        onRemoveClick = { onRemoveDraft(draft.id) },
                        onConfirmSingleClick = { onConfirmSingleDraft(draft.id) }
                    )
                }
            }
        }
    }
}

private fun createTempReceiptUri(context: android.content.Context): Uri? {
    return runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File.createTempFile("struk_", ".jpg", dir)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}
