package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.domain.DailyNoteEngine
import com.example.domain.model.DailyNote
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import com.example.ui.components.DailyNoteEditorSheet
import com.example.ui.components.SectionCard
import com.example.ui.components.appScreenContentPadding
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState

@Composable
fun DailyNotesScreen(
    uiState: AturDuitUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategoryFilterChange: (NoteCategory?) -> Unit,
    onSaveNote: (
        editId: String?,
        title: String,
        content: String,
        noteDateIso: String,
        category: NoteCategory,
        checklistItems: List<NoteChecklistItem>,
        isPinned: Boolean
    ) -> String?,
    onTogglePin: (String) -> Unit,
    onToggleChecklistItem: (noteId: String, itemId: String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSendNoteToAi: (DailyNote) -> Unit,
    onConsumeQuickNoteTrigger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current

    var showEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<DailyNote?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<DailyNote?>(null) }

    LaunchedEffect(uiState.quickNoteTriggerToken) {
        if (uiState.quickNoteTriggerToken > 0L) {
            editingNote = null
            showEditor = true
            onConsumeQuickNoteTrigger()
        }
    }

    val filteredNotes = remember(
        uiState.dailyNotes,
        uiState.noteSearchQuery,
        uiState.selectedNoteCategoryFilter
    ) {
        DailyNoteEngine.filterAndSortNotes(
            notes = uiState.dailyNotes,
            query = uiState.noteSearchQuery,
            categoryFilter = uiState.selectedNoteCategoryFilter
        )
    }

    val pinnedNotes = remember(filteredNotes) { filteredNotes.filter { it.isPinned } }
    val regularNotes = remember(filteredNotes) { filteredNotes.filter { !it.isPinned } }

    if (showEditor) {
        DailyNoteEditorSheet(
            editingNote = editingNote,
            onDismiss = {
                showEditor = false
                editingNote = null
            },
            onSave = onSaveNote,
            onDelete = onDeleteNote,
            onSendToAi = onSendNoteToAi
        )
    }

    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("Hapus Catatan?") },
            text = { Text("Catatan \"${target.title}\" akan dihapus permanen dari perangkat ini.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(target.id)
                        pendingDeleteNote = null
                    }
                ) {
                    Text("Hapus", color = sem.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) {
                    Text("Batal")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("daily_notes_screen_list"),
        contentPadding = appScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Kartu Ringkasan + Pencarian + Filter + Tombol Catatan Baru
        item(key = "daily_notes_header_card") {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notepad Harian Offline",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${uiState.dailyNotes.size} catatan tersimpan lokal di perangkat",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                    Button(
                        onClick = {
                            editingNote = null
                            showEditor = true
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("daily_notes_add_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Catatan Baru", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = uiState.noteSearchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari judul, isi catatan, atau daftar belanja...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (uiState.noteSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Bersihkan pencarian"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_notes_search_input"),
                    shape = MaterialTheme.shapes.small
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedNoteCategoryFilter == null,
                        onClick = { onCategoryFilterChange(null) },
                        label = { Text("Semua") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("daily_notes_filter_all")
                    )
                    NoteCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedNoteCategoryFilter == cat,
                            onClick = { onCategoryFilterChange(cat) },
                            label = { Text(cat.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("daily_notes_filter_${cat.key}")
                        )
                    }
                }
            }
        }

        // 2. Empty State
        if (filteredNotes.isEmpty()) {
            item(key = "daily_notes_empty_card") {
                SectionCard(modifier = Modifier.testTag("daily_notes_empty_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.dailyNotes.isEmpty()) {
                                "Belum Ada Catatan Harian"
                            } else {
                                "Tidak Ada Catatan yang Cocok"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.dailyNotes.isEmpty()) {
                                "Catat ide jualan, daftar belanja pasar, atau catatan laci harianmu di sini. Semua aman tersimpan offline."
                            } else {
                                "Coba ubah kata kunci pencarian atau pilih filter kategori Semua."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                }
            }
        }

        // 3. Grup Disematkan
        if (pinnedNotes.isNotEmpty()) {
            item(key = "daily_notes_pinned_header") {
                Text(
                    text = "DISEMATKAN (${pinnedNotes.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = sem.mutedText,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(pinnedNotes, key = { "pinned_${it.id}" }) { note ->
                DailyNoteCard(
                    note = note,
                    onClick = {
                        editingNote = note
                        showEditor = true
                    },
                    onTogglePin = { onTogglePin(note.id) },
                    onToggleChecklistItem = { itemId -> onToggleChecklistItem(note.id, itemId) },
                    onSendToAi = { onSendNoteToAi(note) },
                    onDeleteClick = { pendingDeleteNote = note }
                )
            }
        }

        // 4. Grup Catatan Lainnya
        if (regularNotes.isNotEmpty()) {
            if (pinnedNotes.isNotEmpty()) {
                item(key = "daily_notes_regular_header") {
                    Text(
                        text = "CATATAN LAINNYA (${regularNotes.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = sem.mutedText,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
            items(regularNotes, key = { it.id }) { note ->
                DailyNoteCard(
                    note = note,
                    onClick = {
                        editingNote = note
                        showEditor = true
                    },
                    onTogglePin = { onTogglePin(note.id) },
                    onToggleChecklistItem = { itemId -> onToggleChecklistItem(note.id, itemId) },
                    onSendToAi = { onSendNoteToAi(note) },
                    onDeleteClick = { pendingDeleteNote = note }
                )
            }
        }
    }
}

@Composable
private fun DailyNoteCard(
    note: DailyNote,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleChecklistItem: (String) -> Unit,
    onSendToAi: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val sem = LocalSemanticColors.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("daily_note_card_${note.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (note.isPinned) 1.5.dp else 1.dp,
            color = if (note.isPinned) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                sem.cardBorder
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = note.category.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = AllocationEngine.formatFriendlyDate(note.noteDateIso),
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("daily_note_pin_${note.id}")
                ) {
                    Icon(
                        imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (note.isPinned) "Lepas sematkan" else "Sematkan catatan",
                        tint = if (note.isPinned) MaterialTheme.colorScheme.primary else sem.mutedText
                    )
                }
            }

            if (note.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (note.checklistItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(6.dp))

                val previewItems = note.checklistItems.take(3)
                previewItems.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Checkbox) { onToggleChecklistItem(item.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.isChecked,
                            onCheckedChange = { onToggleChecklistItem(item.id) },
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                            color = if (item.isChecked) sem.mutedText else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val remaining = note.checklistItems.size - previewItems.size
                Text(
                    text = buildString {
                        append("${note.checkedCount}/${note.checklistItems.size} selesai")
                        if (remaining > 0) append(" • +$remaining item lainnya")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (note.hasContent) {
                    TextButton(
                        onClick = onSendToAi,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("daily_note_to_ai_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kirim ke AI")
                    }
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("daily_note_delete_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus catatan",
                        tint = sem.danger
                    )
                }
            }
        }
    }
}
