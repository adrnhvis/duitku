package com.example

import com.example.domain.DailyNoteEngine
import com.example.domain.model.DailyNote
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyNoteEngineTest {

    @Test
    fun noteCategory_fromKey_resolvesCaseInsensitiveAndDefaultsToUmum() {
        assertEquals(NoteCategory.BELANJA, NoteCategory.fromKey("belanja"))
        assertEquals(NoteCategory.JUALAN, NoteCategory.fromKey(" JUALAN "))
        assertEquals(NoteCategory.IDE, NoteCategory.fromKey("Ide"))
        assertEquals(NoteCategory.UMUM, NoteCategory.fromKey(null))
        assertEquals(NoteCategory.UMUM, NoteCategory.fromKey("tidak_ada"))
    }

    @Test
    fun filterAndSortNotes_ordersPinnedFirstAndMatchesTitleBodyChecklistCategory() {
        val notes = listOf(
            DailyNote(
                id = "n1",
                title = "Belanja Pasar",
                content = "Beli beras dan minyak goreng",
                noteDateIso = "2026-12-05",
                category = NoteCategory.BELANJA,
                checklistItems = listOf(
                    NoteChecklistItem("c1", "Telur 2kg", isChecked = false)
                ),
                isPinned = false,
                createdAtMillis = 100L,
                updatedAtMillis = 500L
            ),
            DailyNote(
                id = "n2",
                title = "Ide Promo Jumat",
                content = "Paket hemat kopi susu",
                noteDateIso = "2026-12-05",
                category = NoteCategory.IDE,
                isPinned = true,
                createdAtMillis = 200L,
                updatedAtMillis = 200L
            ),
            DailyNote(
                id = "n3",
                title = "Rekap Laci",
                content = "Uang kecil aman",
                noteDateIso = "2026-12-04",
                category = NoteCategory.JUALAN,
                isPinned = true,
                createdAtMillis = 150L,
                updatedAtMillis = 400L
            )
        )

        val allSorted = DailyNoteEngine.filterAndSortNotes(notes, query = "", categoryFilter = null)
        assertEquals(listOf("n3", "n2", "n1"), allSorted.map { it.id })

        val byChecklist = DailyNoteEngine.filterAndSortNotes(notes, query = "telur", categoryFilter = null)
        assertEquals(listOf("n1"), byChecklist.map { it.id })

        val byCategory = DailyNoteEngine.filterAndSortNotes(notes, query = "", categoryFilter = NoteCategory.IDE)
        assertEquals(listOf("n2"), byCategory.map { it.id })

        val byCategoryLabelQuery = DailyNoteEngine.filterAndSortNotes(notes, query = "jualan", categoryFilter = null)
        assertEquals(listOf("n3"), byCategoryLabelQuery.map { it.id })
    }

    @Test
    fun toggleChecklistItem_flipsTargetItemOnly() {
        val items = listOf(
            NoteChecklistItem("a", "Gula", isChecked = false),
            NoteChecklistItem("b", "Kopi", isChecked = true)
        )
        val toggled = DailyNoteEngine.toggleChecklistItem(items, "a")
        assertTrue(toggled[0].isChecked)
        assertTrue(toggled[1].isChecked)

        val toggledAgain = DailyNoteEngine.toggleChecklistItem(toggled, "b")
        assertTrue(toggledAgain[0].isChecked)
        assertFalse(toggledAgain[1].isChecked)
    }

    @Test
    fun checklistJsonRoundTrip_preservesSpecialCharactersAndHandlesCorruptInput() {
        val original = listOf(
            NoteChecklistItem("chk-1", "Beli \"Gula Aren\"\n2 bungkus \\ merk A", isChecked = true),
            NoteChecklistItem("chk-2", "Plastik\t1 pack", isChecked = false),
            NoteChecklistItem("chk-blank", "   ", isChecked = false)
        )
        val json = DailyNoteEngine.checklistToJson(original)
        val restored = DailyNoteEngine.checklistFromJson(json)

        assertEquals(2, restored.size)
        assertEquals("chk-1", restored[0].id)
        assertEquals("Beli \"Gula Aren\"\n2 bungkus \\ merk A", restored[0].text)
        assertTrue(restored[0].isChecked)
        assertEquals("chk-2", restored[1].id)
        assertEquals("Plastik\t1 pack", restored[1].text)
        assertFalse(restored[1].isChecked)

        assertEquals(emptyList<NoteChecklistItem>(), DailyNoteEngine.checklistFromJson(null))
        assertEquals(emptyList<NoteChecklistItem>(), DailyNoteEngine.checklistFromJson(""))
        assertEquals(emptyList<NoteChecklistItem>(), DailyNoteEngine.checklistFromJson("not-json"))
    }

    @Test
    fun buildQuickExpenseBridgeText_formatsTitleBodyAndChecklist() {
        val note = DailyNote(
            id = "n-bridge",
            title = "Belanja Warung Pagi",
            content = "Beli es batu 15rb",
            noteDateIso = "2026-12-05",
            category = NoteCategory.BELANJA,
            checklistItems = listOf(
                NoteChecklistItem("1", "Susu UHT 35rb", isChecked = true),
                NoteChecklistItem("2", "Sirup melon 22rb", isChecked = false)
            )
        )

        val bridge = DailyNoteEngine.buildQuickExpenseBridgeText(note)
        assertTrue(bridge.contains("Belanja Warung Pagi"))
        assertTrue(bridge.contains("Beli es batu 15rb"))
        assertTrue(bridge.contains("- Susu UHT 35rb"))
        assertTrue(bridge.contains("- Sirup melon 22rb"))
    }
}
