package com.example.ai

import android.util.Log
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseEntry
import com.google.firebase.ai.type.Schema
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class PersonalizedTipItem(
    val title: String,
    val detail: String
)

data class PersonalizedFinancialAdvice(
    val headline: String,
    val focusTag: String,
    val tips: List<PersonalizedTipItem>,
    val nextAction: String,
    val analyzedExpenseCount: Int,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class CategoryExpenseSummary(
    val posName: String,
    val totalAmount: Long,
    val count: Int,
    val sharePercent: Double
)

data class FinancialAdviceDataContext(
    val todayIso: String,
    val totalTarget: Long,
    val bufferBalance: Long,
    val jajanBalance: Long,
    val totalShortfall: Long,
    val shortfallPositionNames: List<String>,
    val expenseCount30Days: Int,
    val totalExpense7Days: Long,
    val totalExpense30Days: Long,
    val totalIncome7Days: Long,
    val enoughDays7Days: Int,
    val recordedDays7Days: Int,
    val topCategories30Days: List<CategoryExpenseSummary>,
    val recentExpenses: List<ExpenseEntry>
)

interface FinancialAdviceProvider {
    suspend fun generateDailyAdvice(context: FinancialAdviceDataContext): PersonalizedFinancialAdvice
}

object FinancialAdvicePromptBuilder {

    fun buildContextFromRoomSnapshot(
        snapshot: AppDataSnapshot,
        todayIso: String = AllocationEngine.todayIso(),
        dailyExpenses: List<DailyExpenseRecord> = emptyList(),
        expenseCategories: List<ExpenseCategory> = DailyExpenseEngine.defaultCategories()
    ): FinancialAdviceDataContext {
        val sevenDaysAgoIso = shiftDaysIso(todayIso, -6)
        val thirtyDaysAgoIso = shiftDaysIso(todayIso, -29)

        val categoryNameMap = expenseCategories.associate { it.id to it.nama }
        val posExpenseIds = snapshot.expenses.map { it.id }.toSet()
        val extraDailyAsEntries = dailyExpenses
            .filter { it.linkedPosExpenseId == null || it.linkedPosExpenseId !in posExpenseIds }
            .map { rec ->
                val catName = categoryNameMap[rec.kategoriId] ?: "Lainnya"
                val detailNote = buildString {
                    append(rec.nama.trim())
                    append(" [")
                    append(rec.jenis.label)
                    append("]")
                    if (rec.catatan.isNotBlank()) {
                        append(" — ")
                        append(rec.catatan.trim())
                    }
                }
                ExpenseEntry(
                    id = rec.id,
                    posId = rec.sumberPosId ?: rec.kategoriId,
                    posName = catName,
                    priority = 900,
                    dateIso = rec.tanggal,
                    amount = rec.nominal,
                    note = detailNote,
                    createdAtMillis = rec.waktuDicatat
                )
            }
        val combinedExpenses = snapshot.expenses + extraDailyAsEntries

        val expenses7Days = combinedExpenses.filter { it.dateIso >= sevenDaysAgoIso && it.dateIso <= todayIso }
        val expenses30Days = combinedExpenses.filter { it.dateIso >= thirtyDaysAgoIso && it.dateIso <= todayIso }
        val history7Days = snapshot.history.filter { it.dateIso >= sevenDaysAgoIso && it.dateIso <= todayIso }

        val totalExpense7 = expenses7Days.sumOf { it.amount }
        val totalExpense30 = expenses30Days.sumOf { it.amount }
        val totalIncome7 = history7Days.sumOf { it.income }
        val days7 = AllocationEngine.groupHistoryByDate(history7Days, snapshot.totalTarget)
        val enoughDays7 = days7.count { it.isEnough }

        val topCategories = expenses30Days
            .groupBy { it.posName.ifBlank { "Pos Lainnya" } }
            .map { (name, items) ->
                val sum = items.sumOf { it.amount }
                val share = if (totalExpense30 > 0L) (sum.toDouble() / totalExpense30.toDouble()) * 100.0 else 0.0
                CategoryExpenseSummary(
                    posName = name,
                    totalAmount = sum,
                    count = items.size,
                    sharePercent = share
                )
            }
            .sortedByDescending { it.totalAmount }
            .take(4)

        val shortfallNames = snapshot.positions
            .filter { it.shortfall > 0L }
            .sortedBy { it.priority }
            .map { "${it.name} (${AllocationEngine.formatRupiah(it.shortfall)})" }

        return FinancialAdviceDataContext(
            todayIso = todayIso,
            totalTarget = snapshot.totalTarget,
            bufferBalance = snapshot.bufferBalance,
            jajanBalance = snapshot.jajanBalance,
            totalShortfall = snapshot.positions.sumOf { it.shortfall },
            shortfallPositionNames = shortfallNames,
            expenseCount30Days = expenses30Days.size,
            totalExpense7Days = totalExpense7,
            totalExpense30Days = totalExpense30,
            totalIncome7Days = totalIncome7,
            enoughDays7Days = enoughDays7,
            recordedDays7Days = days7.size,
            topCategories30Days = topCategories,
            recentExpenses = combinedExpenses.sortedByDescending { it.createdAtMillis }.take(5)
        )
    }

    fun buildPrompt(ctx: FinancialAdviceDataContext): String {
        val sb = StringBuilder()
        sb.appendLine("Kamu adalah asisten pengelola keuangan harian untuk pedagang/pekerja harian di Indonesia.")
        sb.appendLine("Berikan saran atau tips keuangan harian yang dipersonalisasi, hangat, praktis, dan singkat berdasarkan data nyata dari database Room pengguna di bawah ini.")
        sb.appendLine()
        sb.appendLine("RINGKASAN DATA PENGGUNA (${ctx.todayIso}):")
        sb.appendLine("- Target pos harian: ${AllocationEngine.formatRupiah(ctx.totalTarget)}")
        sb.appendLine("- Saldo Dana Penyangga: ${AllocationEngine.formatRupiah(ctx.bufferBalance)}")
        sb.appendLine("- Saldo Jajan: ${AllocationEngine.formatRupiah(ctx.jajanBalance)}")
        sb.appendLine("- Kekurangan yang belum ditutup: ${AllocationEngine.formatRupiah(ctx.totalShortfall)}")
        if (ctx.shortfallPositionNames.isNotEmpty()) {
            sb.appendLine("- Pos yang masih kurang: ${ctx.shortfallPositionNames.joinToString(", ")}")
        }
        sb.appendLine("- Pemasukan 7 hari terakhir: ${AllocationEngine.formatRupiah(ctx.totalIncome7Days)} (${ctx.enoughDays7Days} hari cukup dari ${ctx.recordedDays7Days} hari tercatat)")
        sb.appendLine("- Pengeluaran 7 hari terakhir: ${AllocationEngine.formatRupiah(ctx.totalExpense7Days)}")
        sb.appendLine("- Pengeluaran 30 hari terakhir: ${AllocationEngine.formatRupiah(ctx.totalExpense30Days)} (${ctx.expenseCount30Days} transaksi)")

        if (ctx.topCategories30Days.isNotEmpty()) {
            val avgPerDay = (ctx.totalExpense30Days.toDouble() / 30.0).roundToLong()
            sb.appendLine("- Rata-rata pengeluaran 30 hari: ${AllocationEngine.formatRupiah(avgPerDay)}/hari")
            sb.appendLine("- Kategori pengeluaran terbesar (30 hari):")
            ctx.topCategories30Days.forEach { cat ->
                sb.appendLine("  * ${cat.posName}: ${AllocationEngine.formatRupiah(cat.totalAmount)} (${cat.count}x, ${AllocationEngine.formatPercent(cat.sharePercent)})")
            }
        } else {
            sb.appendLine("- Belum ada catatan pengeluaran di database Room dalam 30 hari terakhir.")
        }

        if (ctx.recentExpenses.isNotEmpty()) {
            sb.appendLine("- Catatan pengeluaran terbaru:")
            ctx.recentExpenses.forEach { exp ->
                val notePart = if (exp.note.isNotBlank()) " — \"${exp.note}\"" else ""
                sb.appendLine("  * ${exp.dateIso} | ${exp.posName}: ${AllocationEngine.formatRupiah(exp.amount)}$notePart")
            }
        }

        sb.appendLine()
        sb.appendLine("INSTRUKSI OUTPUT:")
        sb.appendLine("- Gunakan bahasa Indonesia yang jelas, ramah, dan langsung ke inti.")
        sb.appendLine("- Sebutkan angka atau nama pos nyata pengguna agar terasa personal.")
        sb.appendLine("- Buat tepat 3 tips harian yang realistis dilakukan hari ini, plus 1 aksi prioritas.")
        return sb.toString()
    }

    fun parseStructuredAdviceJson(
        jsonString: String,
        analyzedExpenseCount: Int
    ): PersonalizedFinancialAdvice {
        val cleaned = AiModelRunner.extractJsonPayload(jsonString)
        val parsed = SimpleJsonParser(cleaned).parseObject()
        val headline = (parsed["headline"] as? String).orEmpty().trim()
        val focusTag = (parsed["focusTag"] as? String).orEmpty().trim()
        val nextAction = (parsed["nextAction"] as? String).orEmpty().trim()

        val rawTips = parsed["tips"] as? List<*> ?: emptyList<Any?>()
        val tips = rawTips.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val title = (obj["title"] as? String).orEmpty().trim()
            val detail = (obj["detail"] as? String).orEmpty().trim()
            if (title.isNotEmpty() && detail.isNotEmpty()) {
                PersonalizedTipItem(title = title, detail = detail)
            } else {
                null
            }
        }

        if (headline.isEmpty() || tips.isEmpty()) {
            throw IllegalStateException("Format saran AI tidak lengkap.")
        }

        return PersonalizedFinancialAdvice(
            headline = headline,
            focusTag = focusTag.ifEmpty { "Tips Hari Ini" },
            tips = tips,
            nextAction = nextAction,
            analyzedExpenseCount = analyzedExpenseCount
        )
    }

    private fun shiftDaysIso(baseIso: String, deltaDays: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(baseIso) ?: Date()
            val cal = Calendar.getInstance(Locale.US).apply {
                time = date
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            parser.format(cal.time)
        } catch (_: Exception) {
            baseIso
        }
    }

    private class SimpleJsonParser(private val src: String) {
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

class FirebaseFinancialAdviceService(
    private val aiConfigStorage: AiConfigStorage = InMemoryAiConfigStorage()
) : FinancialAdviceProvider {

    private val adviceSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Ringkasan kondisi keuangan hari ini dalam 1 kalimat singkat."),
            "focusTag" to Schema.string(description = "Label fokus singkat 2-3 kata seperti Hemat Pengeluaran atau Perkuat Penyangga."),
            "tips" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Judul singkat tip harian."),
                        "detail" to Schema.string(description = "Penjelasan praktis 1-2 kalimat yang merujuk ke data pengeluaran atau pos pengguna.")
                    )
                ),
                description = "Tepat 3 saran atau tips keuangan harian yang dipersonalisasi."
            ),
            "nextAction" to Schema.string(description = "Satu langkah aksi prioritas yang bisa langsung dilakukan hari ini.")
        )
    )

    private val restAdviceSchema = RestSchemaNode.Obj(
        properties = mapOf(
            "headline" to RestSchemaNode.Str(description = "Ringkasan kondisi keuangan hari ini dalam 1 kalimat singkat."),
            "focusTag" to RestSchemaNode.Str(description = "Label fokus singkat 2-3 kata seperti Hemat Pengeluaran atau Perkuat Penyangga."),
            "tips" to RestSchemaNode.Arr(
                items = RestSchemaNode.Obj(
                    properties = mapOf(
                        "title" to RestSchemaNode.Str(description = "Judul singkat tip harian."),
                        "detail" to RestSchemaNode.Str(description = "Penjelasan praktis 1-2 kalimat yang merujuk ke data pengeluaran atau pos pengguna.")
                    )
                ),
                description = "Tepat 3 saran atau tips keuangan harian yang dipersonalisasi."
            ),
            "nextAction" to RestSchemaNode.Str(description = "Satu langkah aksi prioritas yang bisa langsung dilakukan hari ini.")
        )
    )

    override suspend fun generateDailyAdvice(
        context: FinancialAdviceDataContext
    ): PersonalizedFinancialAdvice {
        val prompt = FinancialAdvicePromptBuilder.buildPrompt(context)
        val config = aiConfigStorage.loadConfig()

        val jsonText = if (config.connectionMode == AiConnectionMode.CUSTOM_API_KEY) {
            GeminiRestClient.generateJson(
                apiKey = aiConfigStorage.loadCustomApiKey(),
                modelId = config.resolvedModelId(),
                prompt = prompt,
                schema = restAdviceSchema,
                maxOutputTokens = MAX_OUTPUT_TOKENS
            )
        } else {
            AiModelRunner.generateFirebaseJsonStream(
                preset = config.modelPreset,
                schema = adviceSchema,
                maxOutputTokens = MAX_OUTPUT_TOKENS
            ) { activeModel ->
                val buffer = StringBuilder()
                activeModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
        return FinancialAdvicePromptBuilder.parseStructuredAdviceJson(
            jsonString = jsonText,
            analyzedExpenseCount = context.expenseCount30Days
        )
    }

    companion object {
        private const val MAX_OUTPUT_TOKENS = 4096
    }
}
