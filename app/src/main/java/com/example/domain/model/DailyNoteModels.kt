package com.example.domain.model

enum class NoteCategory(
    val key: String,
    val label: String
) {
    UMUM("umum", "Umum"),
    BELANJA("belanja", "Belanja"),
    JUALAN("jualan", "Jualan"),
    PRIBADI("pribadi", "Pribadi"),
    IDE("ide", "Ide");

    companion object {
        fun fromKey(raw: String?): NoteCategory {
            val clean = raw?.trim()
            return entries.find { it.key.equals(clean, ignoreCase = true) } ?: UMUM
        }
    }
}

data class NoteChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

data class DailyNote(
    val id: String,
    val title: String,
    val content: String,
    val noteDateIso: String,
    val category: NoteCategory = NoteCategory.UMUM,
    val checklistItems: List<NoteChecklistItem> = emptyList(),
    val isPinned: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val checkedCount: Int
        get() = checklistItems.count { it.isChecked }

    val hasContent: Boolean
        get() = title.isNotBlank() || content.isNotBlank() || checklistItems.any { it.text.isNotBlank() }
}
