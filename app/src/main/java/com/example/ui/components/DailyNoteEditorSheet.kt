package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyNote
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import com.example.ui.theme.LocalSemanticColors
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyNoteEditorSheet(
    editingNote: DailyNote?,
    onDismiss: () -> Unit,
    onSave: (
        editId: String?,
        title: String,
        content: String,
        noteDateIso: String,
        category: NoteCategory,
        checklistItems: List<NoteChecklistItem>,
        isPinned: Boolean
    ) -> String?,
    onDelete: ((String) -> Unit)? = null,
    onSendToAi: ((DailyNote) -> Unit)? = null
) {
    val sem = LocalSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(editingNote?.id) { mutableStateOf(editingNote?.title.orEmpty()) }
    var content by remember(editingNote?.id) { mutableStateOf(editingNote?.content.orEmpty()) }
    var noteDateIso by remember(editingNote?.id) {
        mutableStateOf(editingNote?.noteDateIso ?: AllocationEngine.todayIso())
    }
    var category by remember(editingNote?.id) {
        mutableStateOf(editingNote?.category ?: NoteCategory.UMUM)
    }
    var isPinned by remember(editingNote?.id) { mutableStateOf(editingNote?.isPinned ?: false) }
    val checklistItems = remember(editingNote?.id) {
        mutableStateListOf<NoteChecklistItem>().apply {
            addAll(editingNote?.checklistItems.orEmpty())
        }
    }

    var newChecklistText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIsoDate = noteDateIso,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                noteDateIso = picked
                showDatePicker = false
            }
        )
    }

    if (showDeleteConfirm && editingNote != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Catatan?") },
            text = { Text("Catatan \"${editingNote.title}\" akan dihapus permanen dari perangkat ini.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingNote.id)
                        onDismiss()
                    }
                ) {
                    Text("Hapus", color = sem.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    fun appendChecklistEntry() {
        val clean = newChecklistText.trim()
        if (clean.isEmpty()) return
        checklistItems.add(
            NoteChecklistItem(
                id = "chk-${UUID.randomUUID()}",
                text = clean,
                isChecked = false
            )
        )
        newChecklistText = ""
        errorText = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Pin & Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingNote == null) "Catatan Baru" else "Edit Catatan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { isPinned = !isPinned },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("note_editor_pin_button")
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Lepas sematkan" else "Sematkan catatan",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else sem.mutedText
                    )
                }
                if (editingNote != null && onDelete != null) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("note_editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus catatan",
                            tint = sem.danger
                        )
                    }
                }
            }

            // Tanggal & Kategori
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, sem.cardBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("note_editor_date_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AllocationEngine.formatFriendlyDate(noteDateIso),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (isPinned) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Disematkan",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NoteCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("note_editor_cat_${cat.key}")
                    )
                }
            }

            // Judul & Isi Notepad
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorText = null
                },
                label = { Text("Judul catatan (opsional)") },
                placeholder = { Text("Contoh: Daftar kulakan besok / Catatan laci") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_editor_title_input"),
                shape = MaterialTheme.shapes.small
            )

            OutlinedTextField(
                value = content,
                onValueChange = {
                    content = it
                    errorText = null
                },
                label = { Text("Isi catatan bebas") },
                placeholder = { Text("Tulis catatan harian, harga kulakan, pesan pelanggan, atau pengingat bebas di sini...") },
                minLines = 4,
                maxLines = 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_editor_content_input"),
                shape = MaterialTheme.shapes.small
            )

            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.65f))

            // Daftar Ceklis (Belanja / Tugas Harian)
            Text(
                text = "Daftar Ceklis (Opsional)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            checklistItems.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isChecked,
                        onCheckedChange = { checked ->
                            checklistItems[index] = item.copy(isChecked = checked)
                        },
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                        color = if (item.isChecked) sem.mutedText else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { checklistItems.removeAt(index) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hapus item ceklis",
                            tint = sem.mutedText
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newChecklistText,
                    onValueChange = { newChecklistText = it },
                    placeholder = { Text("Tambah item ceklis, mis: Beras 5kg 68rb") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { appendChecklistEntry() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("note_editor_checklist_input"),
                    shape = MaterialTheme.shapes.small
                )
                OutlinedButton(
                    onClick = { appendChecklistEntry() },
                    enabled = newChecklistText.trim().isNotEmpty(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("note_editor_add_checklist_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tambah")
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.danger
                )
            }

            // Tombol Aksi
            val canBridgeToAi = onSendToAi != null &&
                (title.isNotBlank() || content.isNotBlank() || checklistItems.isNotEmpty())
            if (canBridgeToAi) {
                OutlinedButton(
                    onClick = {
                        val draft = DailyNote(
                            id = editingNote?.id ?: "draft-bridge",
                            title = title.trim(),
                            content = content.trim(),
                            noteDateIso = noteDateIso,
                            category = category,
                            checklistItems = checklistItems.toList(),
                            isPinned = isPinned
                        )
                        onDismiss()
                        onSendToAi(draft)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("note_editor_send_to_ai_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekstrak ke Pengeluaran (AI)")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val pendingChecklist = buildList {
                            addAll(checklistItems)
                            val trailing = newChecklistText.trim()
                            if (trailing.isNotEmpty()) {
                                add(
                                    NoteChecklistItem(
                                        id = "chk-${UUID.randomUUID()}",
                                        text = trailing,
                                        isChecked = false
                                    )
                                )
                            }
                        }
                        val err = onSave(
                            editingNote?.id,
                            title,
                            content,
                            noteDateIso,
                            category,
                            pendingChecklist,
                            isPinned
                        )
                        if (err == null) {
                            onDismiss()
                        } else {
                            errorText = err
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("note_editor_save_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Simpan Catatan", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
