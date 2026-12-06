package com.example.domain

import com.example.domain.model.DailyNote
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import java.util.UUID

object DailyNoteEngine {

    fun filterAndSortNotes(
        notes: List<DailyNote>,
        query: String,
        categoryFilter: NoteCategory?
    ): List<DailyNote> {
        val q = query.trim().lowercase()
        return notes
            .filter { note ->
                val matchesCat = categoryFilter == null || note.category == categoryFilter
                val matchesQuery = q.isEmpty() ||
                    note.title.lowercase().contains(q) ||
                    note.content.lowercase().contains(q) ||
                    note.checklistItems.any { it.text.lowercase().contains(q) } ||
                    note.category.label.lowercase().contains(q)
                matchesCat && matchesQuery
            }
            .sortedWith(
                compareByDescending<DailyNote> { it.isPinned }
                    .thenByDescending { it.updatedAtMillis }
                    .thenByDescending { it.createdAtMillis }
            )
    }

    fun buildQuickExpenseBridgeText(note: DailyNote): String {
        val sb = StringBuilder()
        val cleanTitle = note.title.trim()
        val cleanBody = note.content.trim()
        if (cleanTitle.isNotEmpty()) {
            sb.appendLine(cleanTitle)
        }
        if (cleanBody.isNotEmpty()) {
            sb.appendLine(cleanBody)
        }
        val activeItems = note.checklistItems.filter { it.text.isNotBlank() }
        if (activeItems.isNotEmpty()) {
            activeItems.forEach { item ->
                sb.appendLine("- ${item.text.trim()}")
            }
        }
        return sb.toString().trim().take(1000)
    }

    fun toggleChecklistItem(
        items: List<NoteChecklistItem>,
        itemId: String
    ): List<NoteChecklistItem> {
        return items.map { item ->
            if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
        }
    }

    fun checklistToJson(items: List<NoteChecklistItem>): String {
        val cleanItems = items.filter { it.text.isNotBlank() }
        if (cleanItems.isEmpty()) return "[]"
        val sb = StringBuilder("[")
        cleanItems.forEachIndexed { idx, item ->
            if (idx > 0) sb.append(',')
            sb.append("{\"id\":")
            appendJsonString(sb, item.id.ifBlank { "chk-${UUID.randomUUID()}" })
            sb.append(",\"text\":")
            appendJsonString(sb, item.text.trim())
            sb.append(",\"checked\":").append(item.isChecked)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun checklistFromJson(jsonStr: String?): List<NoteChecklistItem> {
        val raw = jsonStr?.trim().orEmpty()
        if (raw.isEmpty() || raw == "[]") return emptyList()
        return try {
            val arr = PureJsonReader(raw).parseArray()
            arr.mapNotNull { entry ->
                val obj = entry as? Map<*, *> ?: return@mapNotNull null
                val text = (obj["text"] as? String).orEmpty().trim()
                if (text.isEmpty()) return@mapNotNull null
                val id = (obj["id"] as? String).orEmpty().ifBlank { "chk-${UUID.randomUUID()}" }
                val checked = (obj["checked"] as? Boolean) ?: false
                NoteChecklistItem(
                    id = id,
                    text = text,
                    isChecked = checked
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class PureJsonReader(private val src: String) {
        private var pos = 0

        fun parseArray(): List<Any?> {
            skipWhitespace()
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalStateException("JSON array tidak valid pada posisi $pos")
                }
            }
            throw IllegalStateException("JSON array tidak lengkap")
        }

        private fun parseObject(): Map<String, Any?> {
            skipWhitespace()
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalStateException("JSON objek tidak valid pada posisi $pos")
                }
            }
            throw IllegalStateException("JSON objek tidak lengkap")
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalStateException("Akhir JSON tak terduga")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expectLiteral("true")
                    true
                }
                'f' -> {
                    expectLiteral("false")
                    false
                }
                'n' -> {
                    expectLiteral("null")
                    null
                }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalStateException("Karakter tak terduga '$ch' pada posisi $pos")
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalStateException("Escape tidak lengkap")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalStateException("Unicode tidak lengkap")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalStateException("String tidak ditutup")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") {
                pos++
            }
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun expectLiteral(literal: String) {
            if (!src.startsWith(literal, pos)) {
                throw IllegalStateException("Mengharapkan '$literal' pada posisi $pos")
            }
            pos += literal.length
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun expect(expected: Char) {
            if (pos >= src.length || src[pos] != expected) {
                throw IllegalStateException("Mengharapkan '$expected' pada posisi $pos")
            }
            pos++
        }
    }
}
