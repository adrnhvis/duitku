package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseTypeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draf satu item pengeluaran hasil ekstraksi AI sebelum dikonfirmasi manual oleh pengguna.
 */
data class AiExpenseDraftItem(
    val id: String = "aidraft-${UUID.randomUUID()}",
    val nama: String,
    val nominal: Long,
    val jenis: DailyExpenseType,
    val kategoriId: String,
    val tanggalIso: String,
    val catatan: String = "",
    val cashSourcePosId: String? = null,
    val isSelected: Boolean = true,
    val isSaved: Boolean = false,
    val jenisKey: String = jenis.key
) {
    val effectiveTypeKey: String
        get() = jenisKey.ifBlank { jenis.key }
}

data class AiExpenseParseResult(
    val summaryNote: String,
    val items: List<AiExpenseDraftItem>
)

interface AiQuickExpenseProvider {
    suspend fun extractExpenses(
        userText: String,
        receiptBitmap: Bitmap?,
        categories: List<ExpenseCategory>,
        todayIso: String = AllocationEngine.todayIso(),
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): AiExpenseParseResult
}

object AiExpensePromptBuilder {

    private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")

    fun buildPrompt(
        userText: String,
        hasReceiptImage: Boolean,
        categories: List<ExpenseCategory>,
        todayIso: String = AllocationEngine.todayIso(),
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): String {
        val selectableCategories = categories.filter {
            !it.isSystemPos && it.id != DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID
        }.ifEmpty {
            DailyExpenseEngine.defaultCategories().filter { !it.isSystemPos }
        }
        val selectableTypes = DailyExpenseEngine.manualExpenseTypes(expenseTypes)

        val sb = StringBuilder()
        sb.appendLine("Kamu adalah asisten pencatat pengeluaran harian Indonesia untuk aplikasi Atur Duit.")
        sb.appendLine("Tugasmu: ekstrak semua item pengeluaran yang jelas dari teks pengguna dan/atau foto struk belanja menjadi JSON terstruktur.")
        sb.appendLine()
        sb.appendLine("ATURAN PENTING:")
        sb.appendLine("- Tanggal hari ini: $todayIso. Gunakan format YYYY-MM-DD. Jika struk atau teks menyebut tanggal tertentu (atau 'kemarin'), konversikan dengan tepat; jika tidak disebut, gunakan $todayIso.")
        sb.appendLine("- Nominal harus bilangan bulat positif dalam Rupiah (misal '25rb' -> 25000, '15k' -> 15000, '1.5jt' -> 1500000, 'Rp 12.500' -> 12500).")
        sb.appendLine("- Jika foto struk memuat daftar belanja toko/warung dan memiliki total bersih atau item terpisah, ekstrak item pengeluaran yang jelas tanpa menggandakan subtotal + total akhir.")
        sb.appendLine("- Pilih tepat satu kunci 'jenis' paling cocok dari daftar jenis pengeluaran berikut:")
        selectableTypes.forEach { type ->
            sb.appendLine("  * key=\"${type.key}\" -> label=\"${type.label}\" (${type.role.label})")
        }
        sb.appendLine("- Pilih tepat satu 'kategoriId' paling cocok dari daftar kategori berikut:")
        selectableCategories.forEach { cat ->
            sb.appendLine("  * id=\"${cat.id}\" -> nama=\"${cat.nama}\"")
        }
        sb.appendLine("- Jika tidak ada kategori yang pas, gunakan id=\"${DailyExpenseEngine.CAT_LAINNYA_ID}\".")
        sb.appendLine("- Jangan pernah mengarang nominal jika teks/gambar tidak memuat transaksi pengeluaran; kembalikan array items kosong dan jelaskan singkat di summaryNote.")
        sb.appendLine()
        if (hasReceiptImage) {
            sb.appendLine("LAMPIRAN: Pengguna melampirkan foto struk belanja.")
        }
        if (userText.isNotBlank()) {
            sb.appendLine("CATATAN PENGGUNA:")
            sb.appendLine(userText.trim())
        } else if (hasReceiptImage) {
            sb.appendLine("CATATAN PENGGUNA: (tidak ada teks tambahan, baca seluruh informasi dari foto struk)")
        }
        return sb.toString()
    }

    fun parseExtractedExpensesJson(
        jsonString: String,
        categories: List<ExpenseCategory>,
        todayIso: String = AllocationEngine.todayIso(),
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): AiExpenseParseResult {
        val raw = AiModelRunner.extractJsonPayload(jsonString)
        if (raw.isEmpty()) {
            throw IllegalStateException("Respons AI kosong.")
        }

        val parsed = StrictJsonReader(raw).parseObject()
        val summaryNote = (parsed["summaryNote"] as? String).orEmpty().trim()
        val validCategoryIds = categories
            .filter { !it.isSystemPos && it.id != DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }
            .map { it.id }
            .toSet()
        val categoryByLowerName = categories
            .filter { !it.isSystemPos && it.id != DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID }
            .associateBy { it.nama.trim().lowercase() }

        val selectableTypes = DailyExpenseEngine.manualExpenseTypes(expenseTypes)
        val typeByLowerKey = selectableTypes.associateBy { it.key.lowercase() }
        val typeByLowerLabel = selectableTypes.associateBy { it.label.trim().lowercase() }

        val rawItems = parsed["items"] as? List<*> ?: emptyList<Any?>()
        val drafts = mutableListOf<AiExpenseDraftItem>()

        rawItems.forEachIndexed { index, entry ->
            val obj = entry as? Map<*, *> ?: return@forEachIndexed
            val nama = (obj["nama"] as? String).orEmpty().trim()
            val nominalLong = when (val rawNominal = obj["nominal"]) {
                is Number -> rawNominal.toLong()
                is String -> rawNominal.filter { it.isDigit() }.toLongOrNull() ?: 0L
                else -> 0L
            }
            if (nama.isEmpty() || nominalLong <= 0L) return@forEachIndexed

            val rawJenis = (obj["jenis"] as? String).orEmpty().trim()
            val lowerJenis = rawJenis.lowercase()
            val matchedType = typeByLowerKey[lowerJenis]
                ?: typeByLowerLabel[lowerJenis]
                ?: if (lowerJenis == DailyExpenseType.JUALAN.key || lowerJenis.contains("jual") || lowerJenis.contains("modal")) {
                    selectableTypes.find { it.key == DailyExpenseEngine.TYPE_JUALAN_KEY }
                } else {
                    selectableTypes.find { it.key == DailyExpenseEngine.TYPE_PRIBADI_KEY }
                }
                ?: selectableTypes.first()

            val rawCategory = (obj["kategoriId"] as? String).orEmpty().trim()
            val kategoriId = when {
                rawCategory in validCategoryIds -> rawCategory
                categoryByLowerName.containsKey(rawCategory.lowercase()) ->
                    categoryByLowerName.getValue(rawCategory.lowercase()).id
                else -> DailyExpenseEngine.CAT_LAINNYA_ID
            }

            val rawDate = (obj["tanggalIso"] as? String).orEmpty().trim()
            val tanggalIso = if (DATE_REGEX.matches(rawDate) &&
                ReminderEngine.parseDueDateTimeMillis(rawDate, "00:00") != null
            ) {
                rawDate
            } else {
                todayIso
            }

            val catatan = (obj["catatan"] as? String).orEmpty().trim()

            drafts.add(
                AiExpenseDraftItem(
                    id = "aidraft-${index}-${UUID.randomUUID()}",
                    nama = nama.take(80),
                    nominal = nominalLong,
                    jenis = matchedType.legacyType,
                    kategoriId = kategoriId,
                    tanggalIso = tanggalIso,
                    catatan = catatan.take(140),
                    cashSourcePosId = null,
                    isSelected = true,
                    isSaved = false,
                    jenisKey = matchedType.key
                )
            )
        }

        val resolvedSummary = summaryNote.ifBlank {
            if (drafts.isEmpty()) {
                "Tidak ditemukan transaksi pengeluaran yang jelas dari masukan tersebut."
            } else {
                "Ditemukan ${drafts.size} draf pengeluaran. Periksa lalu simpan."
            }
        }

        return AiExpenseParseResult(
            summaryNote = resolvedSummary,
            items = drafts
        )
    }

    private class StrictJsonReader(private val src: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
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

        private fun parseArray(): List<Any?> {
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
                else -> throw IllegalStateException("Karakter JSON tak terduga '$ch' pada posisi $pos")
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
                        if (pos >= src.length) throw IllegalStateException("Escape JSON tidak lengkap")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalStateException("Escape unicode tidak lengkap")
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
            throw IllegalStateException("String JSON tidak ditutup")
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

class FirebaseAiQuickExpenseService(
    private val aiConfigStorage: AiConfigStorage = InMemoryAiConfigStorage()
) : AiQuickExpenseProvider {

    private val restExtractionSchema = RestSchemaNode.Obj(
        properties = mapOf(
            "summaryNote" to RestSchemaNode.Str(
                description = "Ringkasan singkat 1 kalimat atas struk atau catatan pengeluaran yang dibaca."
            ),
            "items" to RestSchemaNode.Arr(
                items = RestSchemaNode.Obj(
                    properties = mapOf(
                        "nama" to RestSchemaNode.Str(description = "Nama pengeluaran singkat dan jelas."),
                        "nominal" to RestSchemaNode.IntNum(description = "Nominal pengeluaran dalam Rupiah bulat positif."),
                        "jenis" to RestSchemaNode.Str(
                            description = "Key jenis pengeluaran dari daftar jenis pengguna (misal pribadi, jualan, atau key kustom)."
                        ),
                        "kategoriId" to RestSchemaNode.Str(description = "ID kategori dari daftar kategori pengguna."),
                        "tanggalIso" to RestSchemaNode.Str(description = "Tanggal transaksi format YYYY-MM-DD."),
                        "catatan" to RestSchemaNode.Str(
                            description = "Catatan tambahan singkat seperti nama toko atau kuantitas.",
                            nullable = true
                        )
                    ),
                    required = listOf("nama", "nominal", "jenis", "kategoriId", "tanggalIso")
                ),
                description = "Daftar draf pengeluaran yang berhasil diekstrak."
            )
        ),
        required = listOf("items")
    )

    override suspend fun extractExpenses(
        userText: String,
        receiptBitmap: Bitmap?,
        categories: List<ExpenseCategory>,
        todayIso: String,
        expenseTypes: List<ExpenseTypeOption>
    ): AiExpenseParseResult {
        val prompt = AiExpensePromptBuilder.buildPrompt(
            userText = userText,
            hasReceiptImage = receiptBitmap != null,
            categories = categories,
            todayIso = todayIso,
            expenseTypes = expenseTypes
        )
        val config = aiConfigStorage.loadConfig()
        val encodedImage = receiptBitmap?.let { GeminiRestClient.encodeBitmapToJpegBase64(it) }
        val jsonText = GeminiRestClient.generateJson(
            baseUrl = config.normalizedBaseUrl,
            apiFormat = config.apiFormat,
            apiKey = aiConfigStorage.loadCustomApiKey(),
            modelId = config.resolvedModelId(),
            prompt = prompt,
            schema = restExtractionSchema,
            maxOutputTokens = MAX_OUTPUT_TOKENS,
            imageBase64Jpeg = encodedImage
        )

        if (jsonText.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }

        return AiExpensePromptBuilder.parseExtractedExpensesJson(
            jsonString = jsonText,
            categories = categories,
            todayIso = todayIso,
            expenseTypes = expenseTypes
        )
    }

    companion object {
        private const val MAX_OUTPUT_TOKENS = 8192
    }
}

object ReceiptImageLoader {

    suspend fun loadScaledBitmap(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 1600
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val longest = max(width, height)
                    if (longest > maxEdgePx && longest > 0) {
                        val ratio = maxEdgePx.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (width * ratio).roundToInt().coerceAtLeast(1),
                            (height * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val longest = max(bounds.outWidth, bounds.outHeight)
                var sampleSize = 1
                while (longest / sampleSize > maxEdgePx) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }
        } catch (e: Exception) {
            Log.e("ReceiptImageLoader", "Gagal memuat gambar struk", e)
            null
        }
    }
}
