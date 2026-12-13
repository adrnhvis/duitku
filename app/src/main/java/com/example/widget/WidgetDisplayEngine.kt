package com.example.widget

import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyNote
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class WidgetThemeMode(
    val key: String,
    val label: String
) {
    SYSTEM("system", "Ikuti Sistem"),
    LIGHT("light", "Terang"),
    DARK("dark", "Gelap");

    companion object {
        fun fromKey(raw: String?): WidgetThemeMode {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
        }
    }
}

enum class WidgetMainSummaryStyle(
    val key: String,
    val label: String
) {
    DAILY_TARGET("daily_target", "Progres Target Hari Ini"),
    POS_SHORTFALL("pos_shortfall", "Ringkasan Kekurangan Pos");

    companion object {
        fun fromKey(raw: String?): WidgetMainSummaryStyle {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DAILY_TARGET
        }
    }
}

enum class WidgetVariant(
    val id: String,
    val title: String,
    val sizeBadge: String,
    val description: String
) {
    MAIN(
        id = "main",
        title = "Widget Utama",
        sizeBadge = "4×2",
        description = "Saldo Penyangga & Jajan, progres hari ini atau kekurangan Pos, tombol mata sensor saldo, serta + Masuk & + Keluar."
    ),
    COMPACT(
        id = "compact",
        title = "Widget Ringkas + AI",
        sizeBadge = "2×1",
        description = "Tampilan hemat tempat dengan saldo Jajan, tombol mata privasi, dan pintasan cepat + Masuk, + Keluar, serta Catat AI."
    ),
    POSITIONS(
        id = "positions",
        title = "Widget Daftar Pos Prioritas",
        sizeBadge = "4×3",
        description = "Memantau hingga 4 Pos prioritas tertinggi beserta saldo terkumpul, target, dan nominal kekurangannya."
    ),
    REMINDERS(
        id = "reminders",
        title = "Widget Tagihan & Hutang",
        sizeBadge = "4×3",
        description = "Menampilkan hingga 3 tagihan Hutang Saya atau Piutang terdekat yang belum lunas."
    ),
    TASKS(
        id = "tasks",
        title = "Widget Tugas & Deadline",
        sizeBadge = "4×3",
        description = "Memantau hingga 3 tugas atau deadline terdekat dengan tombol centang selesai langsung dari layar utama."
    ),
    NOTES(
        id = "notes",
        title = "Widget Catatan & Notepad",
        sizeBadge = "4×3",
        description = "Menampilkan catatan disematkan dan terbaru lengkap dengan tombol + Catatan untuk mencatat cepat."
    )
}

data class WidgetPositionItem(
    val id: String,
    val name: String,
    val currentAmount: Long,
    val targetAmount: Long,
    val shortfall: Long
)

data class WidgetReminderItem(
    val id: String,
    val title: String,
    val typeLabel: String,
    val isDebtOrReceivable: Boolean,
    val dueDateIso: String,
    val time: String,
    val amount: Long?,
    val isOverdue: Boolean,
    val dueBadgeText: String
)

data class WidgetTaskItem(
    val id: String,
    val title: String,
    val typeLabel: String,
    val dueDateIso: String,
    val time: String,
    val priorityLabel: String,
    val isOverdue: Boolean,
    val dueBadgeText: String
)

data class WidgetNoteItem(
    val id: String,
    val title: String,
    val preview: String,
    val categoryLabel: String,
    val isPinned: Boolean,
    val dateBadgeText: String
)

object WidgetDisplayEngine {

    const val MASKED_AMOUNT_TEXT = "Rp ••••••"

    fun formatMoney(amount: Long, isHidden: Boolean): String {
        return if (isHidden) {
            MASKED_AMOUNT_TEXT
        } else {
            AllocationEngine.formatRupiah(amount)
        }
    }

    fun selectTopPositions(
        snapshot: AppDataSnapshot,
        limit: Int = 4
    ): List<WidgetPositionItem> {
        if (limit <= 0) return emptyList()
        val breakdown = AllocationEngine.getSortedPositionsWithTargets(
            positions = snapshot.positions,
            totalTarget = snapshot.totalTarget
        )
        return breakdown.items.take(limit).map { item ->
            val pos = item.position
            WidgetPositionItem(
                id = pos.id,
                name = pos.name,
                currentAmount = pos.balance,
                targetAmount = item.target,
                shortfall = pos.shortfall
            )
        }
    }

    fun selectUpcomingReminders(
        reminders: List<ReminderItem>,
        todayIso: String = AllocationEngine.todayIso(),
        nowTime: String = ReminderEngine.currentTimeHm(),
        limit: Int = 3
    ): List<WidgetReminderItem> {
        if (limit <= 0) return emptyList()
        val tomorrowIso = shiftDateIso(todayIso, 1)

        return reminders
            .asSequence()
            .filter { it.status == ReminderStatus.BELUM && it.jenis.isDebtOrReceivable }
            .sortedWith(
                compareBy<ReminderItem> { it.tanggalJatuhTempo }
                    .thenBy { it.jam }
                    .thenBy { priorityWeight(it.prioritas) }
                    .thenBy { it.judul.lowercase() }
            )
            .take(limit)
            .map { r ->
                val isOverdue = r.tanggalJatuhTempo < todayIso ||
                    (r.tanggalJatuhTempo == todayIso && r.jam < nowTime)
                val badge = when {
                    r.tanggalJatuhTempo < todayIso -> "Terlewat"
                    r.tanggalJatuhTempo == todayIso && isOverdue -> "Lewat ${r.jam}"
                    r.tanggalJatuhTempo == todayIso -> "Hari ini ${r.jam}"
                    r.tanggalJatuhTempo == tomorrowIso -> "Besok ${r.jam}"
                    else -> AllocationEngine.formatIndonesianDate(r.tanggalJatuhTempo)
                }
                val displayAmount = if (r.jenis.isDebtOrReceivable) {
                    r.sisa.takeIf { it > 0L }
                } else {
                    r.nominalTotal.takeIf { it > 0L }
                }
                WidgetReminderItem(
                    id = r.id,
                    title = r.judul,
                    typeLabel = r.jenis.label,
                    isDebtOrReceivable = r.jenis.isDebtOrReceivable,
                    dueDateIso = r.tanggalJatuhTempo,
                    time = r.jam,
                    amount = displayAmount,
                    isOverdue = isOverdue,
                    dueBadgeText = badge
                )
            }
            .toList()
    }

    fun selectUpcomingTasksAndDeadlines(
        reminders: List<ReminderItem>,
        todayIso: String = AllocationEngine.todayIso(),
        nowTime: String = ReminderEngine.currentTimeHm(),
        limit: Int = 3
    ): List<WidgetTaskItem> {
        if (limit <= 0) return emptyList()
        val tomorrowIso = shiftDateIso(todayIso, 1)

        return reminders
            .asSequence()
            .filter {
                it.status == ReminderStatus.BELUM &&
                    (it.jenis == ReminderType.TUGAS || it.jenis == ReminderType.DEADLINE)
            }
            .sortedWith(
                compareBy<ReminderItem> { it.tanggalJatuhTempo }
                    .thenBy { it.jam }
                    .thenBy { priorityWeight(it.prioritas) }
                    .thenBy { it.judul.lowercase() }
            )
            .take(limit)
            .map { r ->
                val isOverdue = r.tanggalJatuhTempo < todayIso ||
                    (r.tanggalJatuhTempo == todayIso && r.jam < nowTime)
                val badge = when {
                    r.tanggalJatuhTempo < todayIso -> "Terlewat"
                    r.tanggalJatuhTempo == todayIso && isOverdue -> "Lewat ${r.jam}"
                    r.tanggalJatuhTempo == todayIso -> "Hari ini ${r.jam}"
                    r.tanggalJatuhTempo == tomorrowIso -> "Besok ${r.jam}"
                    else -> AllocationEngine.formatIndonesianDate(r.tanggalJatuhTempo)
                }
                WidgetTaskItem(
                    id = r.id,
                    title = r.judul,
                    typeLabel = r.jenis.label,
                    dueDateIso = r.tanggalJatuhTempo,
                    time = r.jam,
                    priorityLabel = r.prioritas.label,
                    isOverdue = isOverdue,
                    dueBadgeText = badge
                )
            }
            .toList()
    }

    fun selectPinnedAndRecentNotes(
        notes: List<DailyNote>,
        todayIso: String = AllocationEngine.todayIso(),
        limit: Int = 3
    ): List<WidgetNoteItem> {
        if (limit <= 0) return emptyList()
        val yesterdayIso = shiftDateIso(todayIso, -1)

        return notes
            .asSequence()
            .filter { it.hasContent }
            .sortedWith(
                compareByDescending<DailyNote> { it.isPinned }
                    .thenByDescending { it.updatedAtMillis }
                    .thenByDescending { it.createdAtMillis }
            )
            .take(limit)
            .map { note ->
                val cleanTitle = note.title.trim()
                val collapsedContent = note.content.trim().replace(Regex("\\s+"), " ")
                val firstChecklistText = note.checklistItems
                    .firstOrNull { it.text.isNotBlank() }
                    ?.text
                    ?.trim()
                    .orEmpty()

                val resolvedTitle = when {
                    cleanTitle.isNotEmpty() -> cleanTitle
                    collapsedContent.isNotEmpty() -> collapsedContent
                    firstChecklistText.isNotEmpty() -> firstChecklistText
                    else -> "Catatan"
                }

                val checklistSummary = if (note.checklistItems.isNotEmpty()) {
                    "${note.checkedCount}/${note.checklistItems.size} selesai"
                } else {
                    ""
                }

                val resolvedPreview = when {
                    note.checklistItems.isNotEmpty() && collapsedContent.isNotEmpty() -> {
                        if (cleanTitle.isEmpty()) {
                            checklistSummary
                        } else {
                            "$checklistSummary • $collapsedContent"
                        }
                    }
                    note.checklistItems.isNotEmpty() -> {
                        val nextTodo = note.checklistItems.firstOrNull { !it.isChecked && it.text.isNotBlank() }?.text?.trim()
                        if (!nextTodo.isNullOrEmpty() && nextTodo != resolvedTitle) {
                            "$checklistSummary • $nextTodo"
                        } else {
                            "$checklistSummary checklist"
                        }
                    }
                    collapsedContent.isNotEmpty() && cleanTitle.isNotEmpty() -> collapsedContent
                    else -> "Ketuk untuk membuka catatan"
                }

                val dateBadge = when (note.noteDateIso) {
                    todayIso -> "Hari ini"
                    yesterdayIso -> "Kemarin"
                    else -> AllocationEngine.formatIndonesianDate(note.noteDateIso)
                }

                WidgetNoteItem(
                    id = note.id,
                    title = resolvedTitle,
                    preview = resolvedPreview,
                    categoryLabel = note.category.label,
                    isPinned = note.isPinned,
                    dateBadgeText = dateBadge
                )
            }
            .toList()
    }

    private fun priorityWeight(priority: ReminderPriority): Int = when (priority) {
        ReminderPriority.TINGGI -> 0
        ReminderPriority.SEDANG -> 1
        ReminderPriority.RENDAH -> 2
    }

    private fun shiftDateIso(baseIso: String, days: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsed = sdf.parse(baseIso) ?: return baseIso
            val cal = Calendar.getInstance()
            cal.time = parsed
            cal.add(Calendar.DAY_OF_YEAR, days)
            sdf.format(cal.time)
        } catch (_: Exception) {
            baseIso
        }
    }

    fun encodePositions(items: List<WidgetPositionItem>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            listOf(
                escapeField(item.id),
                escapeField(item.name),
                item.currentAmount.toString(),
                item.targetAmount.toString(),
                item.shortfall.toString()
            ).joinToString("\t")
        }
    }

    fun decodePositions(raw: String?): List<WidgetPositionItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val cols = line.split("\t")
                if (cols.size < 5) return@mapNotNull null
                WidgetPositionItem(
                    id = unescapeField(cols[0]),
                    name = unescapeField(cols[1]),
                    currentAmount = cols[2].toLongOrNull() ?: 0L,
                    targetAmount = cols[3].toLongOrNull() ?: 0L,
                    shortfall = cols[4].toLongOrNull() ?: 0L
                )
            }
            .toList()
    }

    fun encodeReminders(items: List<WidgetReminderItem>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            listOf(
                escapeField(item.id),
                escapeField(item.title),
                escapeField(item.typeLabel),
                if (item.isDebtOrReceivable) "1" else "0",
                escapeField(item.dueDateIso),
                escapeField(item.time),
                (item.amount ?: -1L).toString(),
                if (item.isOverdue) "1" else "0",
                escapeField(item.dueBadgeText)
            ).joinToString("\t")
        }
    }

    fun decodeReminders(raw: String?): List<WidgetReminderItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val cols = line.split("\t")
                if (cols.size < 9) return@mapNotNull null
                val rawAmount = cols[6].toLongOrNull() ?: -1L
                WidgetReminderItem(
                    id = unescapeField(cols[0]),
                    title = unescapeField(cols[1]),
                    typeLabel = unescapeField(cols[2]),
                    isDebtOrReceivable = cols[3] == "1",
                    dueDateIso = unescapeField(cols[4]),
                    time = unescapeField(cols[5]),
                    amount = rawAmount.takeIf { it > 0L },
                    isOverdue = cols[7] == "1",
                    dueBadgeText = unescapeField(cols[8])
                )
            }
            .toList()
    }

    fun encodeTasks(items: List<WidgetTaskItem>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            listOf(
                escapeField(item.id),
                escapeField(item.title),
                escapeField(item.typeLabel),
                escapeField(item.dueDateIso),
                escapeField(item.time),
                escapeField(item.priorityLabel),
                if (item.isOverdue) "1" else "0",
                escapeField(item.dueBadgeText)
            ).joinToString("\t")
        }
    }

    fun decodeTasks(raw: String?): List<WidgetTaskItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val cols = line.split("\t")
                if (cols.size < 8) return@mapNotNull null
                WidgetTaskItem(
                    id = unescapeField(cols[0]),
                    title = unescapeField(cols[1]),
                    typeLabel = unescapeField(cols[2]),
                    dueDateIso = unescapeField(cols[3]),
                    time = unescapeField(cols[4]),
                    priorityLabel = unescapeField(cols[5]),
                    isOverdue = cols[6] == "1",
                    dueBadgeText = unescapeField(cols[7])
                )
            }
            .toList()
    }

    fun encodeNotes(items: List<WidgetNoteItem>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { item ->
            listOf(
                escapeField(item.id),
                escapeField(item.title),
                escapeField(item.preview),
                escapeField(item.categoryLabel),
                if (item.isPinned) "1" else "0",
                escapeField(item.dateBadgeText)
            ).joinToString("\t")
        }
    }

    fun decodeNotes(raw: String?): List<WidgetNoteItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val cols = line.split("\t")
                if (cols.size < 6) return@mapNotNull null
                WidgetNoteItem(
                    id = unescapeField(cols[0]),
                    title = unescapeField(cols[1]),
                    preview = unescapeField(cols[2]),
                    categoryLabel = unescapeField(cols[3]),
                    isPinned = cols[4] == "1",
                    dateBadgeText = unescapeField(cols[5])
                )
            }
            .toList()
    }

    private fun escapeField(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "")
    }

    private fun unescapeField(encoded: String): String {
        val sb = StringBuilder(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val c = encoded[i]
            if (c == '\\' && i + 1 < encoded.length) {
                when (val next = encoded[i + 1]) {
                    '\\' -> sb.append('\\')
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
