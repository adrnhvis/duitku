package com.example

import com.example.ai.AiExpensePromptBuilder
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiExpensePromptBuilderTest {

    @Test
    fun `buildPrompt includes active categories and excludes system Pos category`() {
        val categories = DailyExpenseEngine.defaultCategories() +
            ExpenseCategory(id = "cat_kopi", nama = "Kopi & Snack", bawaan = false, isSystemPos = false)

        val prompt = AiExpensePromptBuilder.buildPrompt(
            userText = "Beli bensin 25rb & kopi susu 15rb",
            hasReceiptImage = true,
            categories = categories,
            todayIso = "2026-12-03"
        )

        assertTrue(prompt.contains("2026-12-03"))
        assertTrue(prompt.contains("id=\"${DailyExpenseEngine.CAT_MAKAN_ID}\""))
        assertTrue(prompt.contains("id=\"cat_kopi\" -> nama=\"Kopi & Snack\""))
        assertFalse(prompt.contains(DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID))
        assertTrue(prompt.contains("foto struk belanja"))
        assertTrue(prompt.contains("Beli bensin 25rb & kopi susu 15rb"))
    }

    @Test
    fun `parseExtractedExpensesJson parses multi-item payload maps categories and leaves cashSourcePosId null`() {
        val categories = DailyExpenseEngine.defaultCategories() +
            ExpenseCategory(id = "cat_bahan", nama = "Bahan Baku", bawaan = false, isSystemPos = false)

        val rawJson = """
            {
              "summaryNote": "Terbaca 2 pengeluaran dari catatan Anda.",
              "items": [
                {
                  "nama": "Pertalite Motor",
                  "nominal": 25000,
                  "jenis": "pribadi",
                  "kategoriId": "${DailyExpenseEngine.CAT_TRANSPORT_ID}",
                  "tanggalIso": "2026-12-02",
                  "catatan": "SPBU"
                },
                {
                  "nama": "Gula Pasir 3kg",
                  "nominal": "45000",
                  "jenis": "jualan",
                  "kategoriId": "bahan baku",
                  "tanggalIso": "invalid-date",
                  "catatan": null
                },
                {
                  "nama": "Item Tidak Valid",
                  "nominal": 0,
                  "jenis": "pribadi",
                  "kategoriId": "${DailyExpenseEngine.CAT_MAKAN_ID}",
                  "tanggalIso": "2026-12-03"
                },
                {
                  "nama": "",
                  "nominal": 10000,
                  "jenis": "pribadi",
                  "kategoriId": "${DailyExpenseEngine.CAT_MAKAN_ID}",
                  "tanggalIso": "2026-12-03"
                }
              ]
            }
        """.trimIndent()

        val result = AiExpensePromptBuilder.parseExtractedExpensesJson(
            jsonString = rawJson,
            categories = categories,
            todayIso = "2026-12-03"
        )

        assertEquals("Terbaca 2 pengeluaran dari catatan Anda.", result.summaryNote)
        assertEquals(2, result.items.size)

        val first = result.items[0]
        assertEquals("Pertalite Motor", first.nama)
        assertEquals(25_000L, first.nominal)
        assertEquals(DailyExpenseType.PRIBADI, first.jenis)
        assertEquals(DailyExpenseEngine.CAT_TRANSPORT_ID, first.kategoriId)
        assertEquals("2026-12-02", first.tanggalIso)
        assertEquals("SPBU", first.catatan)
        assertNull(first.cashSourcePosId)
        assertTrue(first.isSelected)
        assertFalse(first.isSaved)

        val second = result.items[1]
        assertEquals("Gula Pasir 3kg", second.nama)
        assertEquals(45_000L, second.nominal)
        assertEquals(DailyExpenseType.JUALAN, second.jenis)
        assertEquals("cat_bahan", second.kategoriId)
        assertEquals("2026-12-03", second.tanggalIso)
        assertEquals("", second.catatan)
        assertNull(second.cashSourcePosId)
    }

    @Test
    fun `parseExtractedExpensesJson falls back unknown category and handles empty items cleanly`() {
        val categories = DailyExpenseEngine.defaultCategories()
        val unknownCategoryJson = """
            {
              "items": [
                {
                  "nama": "Beli Sapu",
                  "nominal": 20000,
                  "jenis": "pribadi",
                  "kategoriId": "tidak_dikenal",
                  "tanggalIso": "2026-12-03"
                }
              ]
            }
        """.trimIndent()

        val parsed = AiExpensePromptBuilder.parseExtractedExpensesJson(
            jsonString = unknownCategoryJson,
            categories = categories,
            todayIso = "2026-12-03"
        )
        assertEquals(1, parsed.items.size)
        assertEquals(DailyExpenseEngine.CAT_LAINNYA_ID, parsed.items[0].kategoriId)
        assertTrue(parsed.summaryNote.contains("1 draf"))

        val emptyJson = """
            {
              "summaryNote": "Foto struk terlalu buram untuk dibaca.",
              "items": []
            }
        """.trimIndent()
        val emptyParsed = AiExpensePromptBuilder.parseExtractedExpensesJson(
            jsonString = emptyJson,
            categories = categories,
            todayIso = "2026-12-03"
        )
        assertTrue(emptyParsed.items.isEmpty())
        assertEquals("Foto struk terlalu buram untuk dibaca.", emptyParsed.summaryNote)
    }

    @Test
    fun `buildPrompt and parseExtractedExpensesJson handle renamed defaults and custom expense types`() {
        val categories = DailyExpenseEngine.defaultCategories()
        val customTypes = listOf(
            ExpenseTypeOption(DailyExpenseEngine.TYPE_PRIBADI_KEY, "Rumah Tangga", ExpenseTypeRole.PERSONAL, isDefault = true, sortOrder = 0),
            ExpenseTypeOption(DailyExpenseEngine.TYPE_JUALAN_KEY, "Modal Warung", ExpenseTypeRole.BUSINESS, isDefault = true, sortOrder = 1),
            ExpenseTypeOption("type_kurir", "Ongkir & Kurir", ExpenseTypeRole.BUSINESS, isDefault = false, sortOrder = 2),
            ExpenseTypeOption(DailyExpenseEngine.TYPE_POS_KEY, "Dari Pos", ExpenseTypeRole.SYSTEM_POS, isDefault = true, isSystemPos = true, sortOrder = 99)
        )

        val prompt = AiExpensePromptBuilder.buildPrompt(
            userText = "Ongkir JNE 18rb dan susu 22rb",
            hasReceiptImage = false,
            categories = categories,
            todayIso = "2026-12-03",
            expenseTypes = customTypes
        )
        assertTrue(prompt.contains("key=\"${DailyExpenseEngine.TYPE_PRIBADI_KEY}\" -> label=\"Rumah Tangga\""))
        assertTrue(prompt.contains("key=\"type_kurir\" -> label=\"Ongkir & Kurir\""))
        assertFalse(prompt.contains("key=\"${DailyExpenseEngine.TYPE_POS_KEY}\""))

        val rawJson = """
            {
              "items": [
                {
                  "nama": "Kirim Paket JNE",
                  "nominal": 18000,
                  "jenis": "type_kurir",
                  "kategoriId": "${DailyExpenseEngine.CAT_TRANSPORT_ID}",
                  "tanggalIso": "2026-12-03"
                },
                {
                  "nama": "Susu UHT",
                  "nominal": 22000,
                  "jenis": "Rumah Tangga",
                  "kategoriId": "${DailyExpenseEngine.CAT_MINUM_ID}",
                  "tanggalIso": "2026-12-03"
                },
                {
                  "nama": "Coba System Type",
                  "nominal": 10000,
                  "jenis": "pos",
                  "kategoriId": "${DailyExpenseEngine.CAT_LAINNYA_ID}",
                  "tanggalIso": "2026-12-03"
                }
              ]
            }
        """.trimIndent()

        val parsed = AiExpensePromptBuilder.parseExtractedExpensesJson(
            jsonString = rawJson,
            categories = categories,
            todayIso = "2026-12-03",
            expenseTypes = customTypes
        )
        assertEquals(3, parsed.items.size)

        assertEquals("type_kurir", parsed.items[0].effectiveTypeKey)
        assertEquals(DailyExpenseType.JUALAN, parsed.items[0].jenis)

        assertEquals(DailyExpenseEngine.TYPE_PRIBADI_KEY, parsed.items[1].effectiveTypeKey)
        assertEquals(DailyExpenseType.PRIBADI, parsed.items[1].jenis)

        // System 'pos' type tidak boleh dipilih sebagai jenis catatan manual AI
        assertEquals(DailyExpenseEngine.TYPE_PRIBADI_KEY, parsed.items[2].effectiveTypeKey)
        assertEquals(DailyExpenseType.PRIBADI, parsed.items[2].jenis)
    }
}
