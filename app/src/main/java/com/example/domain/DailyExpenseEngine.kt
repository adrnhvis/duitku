package com.example.domain

import com.example.domain.model.CategoryBreakdownItem
import com.example.domain.model.DailyExpenseDayGroup
import com.example.domain.model.DailyExpenseMonthSummary
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseSuggestion
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseCategory
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToLong

/**
 * Mesin domain murni untuk Catatan Pengeluaran Harian & Kategori Pengeluaran.
 * Seluruh perhitungan bersifat catatan semata (tidak menyentuh logika pembagian pendapatan,
 * saldo pos, Dana Penyangga, atau saldo Jajan).
 */
object DailyExpenseEngine {

    const val CAT_MAKAN_ID = "cat_makan"
    const val CAT_MINUM_ID = "cat_minum"
    const val CAT_TRANSPORT_ID = "cat_transport"
    const val CAT_RUMAH_ID = "cat_rumah"
    const val CAT_KESEHATAN_ID = "cat_kesehatan"
    const val CAT_LAINNYA_ID = "cat_lainnya"
    const val CAT_PEMBAYARAN_POS_ID = "cat_pembayaran_pos"

    fun defaultCategories(): List<ExpenseCategory> = listOf(
        ExpenseCategory(id = CAT_MAKAN_ID, nama = "Makan", bawaan = true, isSystemPos = false),
        ExpenseCategory(id = CAT_MINUM_ID, nama = "Minum", bawaan = true, isSystemPos = false),
        ExpenseCategory(id = CAT_TRANSPORT_ID, nama = "Transport", bawaan = true, isSystemPos = false),
        ExpenseCategory(id = CAT_RUMAH_ID, nama = "Kebutuhan Rumah", bawaan = true, isSystemPos = false),
        ExpenseCategory(id = CAT_KESEHATAN_ID, nama = "Kesehatan", bawaan = true, isSystemPos = false),
        ExpenseCategory(id = CAT_LAINNYA_ID, nama = "Lainnya", bawaan = true, isSystemPos = false),
        ExpenseCategory(
            id = CAT_PEMBAYARAN_POS_ID,
            nama = "Pembayaran Pos",
            bawaan = true,
            isSystemPos = true
        )
    )

    fun manualCategories(categories: List<ExpenseCategory>): List<ExpenseCategory> {
        return categories.filter { !it.isSystemPos && it.id != CAT_PEMBAYARAN_POS_ID }
    }

    fun ensureRequiredCategories(categories: List<ExpenseCategory>): List<ExpenseCategory> {
        val byId = LinkedHashMap<String, ExpenseCategory>()
        categories.forEach { cat ->
            byId[cat.id] = if (cat.id == CAT_PEMBAYARAN_POS_ID) {
                cat.copy(nama = "Pembayaran Pos", bawaan = true, isSystemPos = true)
            } else {
                cat
            }
        }
        defaultCategories().forEach { def ->
            if (!byId.containsKey(def.id)) {
                byId[def.id] = def
            }
        }
        return byId.values.toList()
    }

    fun canRenameCategory(category: ExpenseCategory): Boolean {
        return !category.isSystemPos && category.id != CAT_PEMBAYARAN_POS_ID
    }

    fun canDeleteCategory(category: ExpenseCategory): Boolean {
        return !category.isSystemPos &&
            category.id != CAT_PEMBAYARAN_POS_ID &&
            category.id != CAT_LAINNYA_ID
    }

    fun validateCategoryName(
        name: String,
        existing: List<ExpenseCategory>,
        editingId: String? = null
    ): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Nama kategori tidak boleh kosong."
        val duplicate = existing.any {
            it.id != editingId && it.nama.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicate) return "Kategori \"$trimmed\" sudah ada."
        return null
    }

    /**
     * Total pengeluaran hari ini pada kartu Beranda: hanya menghitung jenis "pribadi" dan "jualan".
     */
    fun todayManualExpenseTotal(
        records: List<DailyExpenseRecord>,
        todayIso: String = AllocationEngine.todayIso()
    ): Long {
        return records
            .filter {
                it.tanggal == todayIso &&
                    (it.jenis == DailyExpenseType.PRIBADI || it.jenis == DailyExpenseType.JUALAN)
            }
            .sumOf { it.nominal }
    }

    fun filterExpenses(
        records: List<DailyExpenseRecord>,
        monthIso: String,
        jenisFilter: DailyExpenseType? = null,
        kategoriFilterId: String? = null
    ): List<DailyExpenseRecord> {
        return records.filter { rec ->
            val matchMonth = rec.tanggal.startsWith(monthIso)
            val matchJenis = jenisFilter == null || rec.jenis == jenisFilter
            val matchKategori = kategoriFilterId == null || rec.kategoriId == kategoriFilterId
            matchMonth && matchJenis && matchKategori
        }
    }

    fun groupByDayDescending(records: List<DailyExpenseRecord>): List<DailyExpenseDayGroup> {
        return records
            .groupBy { it.tanggal }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, dayItems) ->
                val sortedItems = dayItems.sortedByDescending { it.waktuDicatat }
                DailyExpenseDayGroup(
                    tanggal = dateIso,
                    totalHari = sortedItems.sumOf { it.nominal },
                    items = sortedItems
                )
            }
    }

    /**
     * Menyusun ringkasan pengeluaran bulan terpilih.
     * - Rata-rata dihitung per HARI yang memiliki catatan, bukan per entri transaksi.
     * - Rincian Jajan membaca `jajanAdded` dari riwayat bulan yang sama tanpa mengubah saldo Jajan.
     */
    fun buildMonthSummary(
        records: List<DailyExpenseRecord>,
        categories: List<ExpenseCategory>,
        history: List<DailyHistoryEntry>,
        monthIso: String
    ): DailyExpenseMonthSummary {
        val monthRecords = records.filter { it.tanggal.startsWith(monthIso) }
        val total = monthRecords.sumOf { it.nominal }
        val pribadi = monthRecords.filter { it.jenis == DailyExpenseType.PRIBADI }.sumOf { it.nominal }
        val jualan = monthRecords.filter { it.jenis == DailyExpenseType.JUALAN }.sumOf { it.nominal }
        val pos = monthRecords.filter { it.jenis == DailyExpenseType.POS }.sumOf { it.nominal }

        val activeDays = monthRecords.map { it.tanggal }.distinct().size
        val avgPerActiveDay = if (activeDays > 0) {
            (total.toDouble() / activeDays.toDouble()).roundToLong()
        } else {
            0L
        }

        val catMap = categories.associateBy { it.id }
        val catBreakdown = if (total > 0L) {
            monthRecords
                .groupBy { it.kategoriId }
                .map { (catId, items) ->
                    val sum = items.sumOf { it.nominal }
                    val catName = catMap[catId]?.nama ?: "Lainnya"
                    CategoryBreakdownItem(
                        kategoriId = catId,
                        namaKategori = catName,
                        totalAmount = sum,
                        percent = (sum.toDouble() / total.toDouble()) * 100.0
                    )
                }
                .sortedByDescending { it.totalAmount }
        } else {
            emptyList()
        }

        val monthlyJajan = history
            .filter { it.dateIso.startsWith(monthIso) }
            .sumOf { it.result.jajanAdded }

        return DailyExpenseMonthSummary(
            monthIso = monthIso,
            totalAmount = total,
            pribadiTotal = pribadi,
            jualanTotal = jualan,
            posTotal = pos,
            activeDayCount = activeDays,
            averagePerActiveDay = avgPerActiveDay,
            categoryBreakdown = catBreakdown,
            monthlyJajanCollected = monthlyJajan
        )
    }

    /**
     * Menghasilkan saran nama berdasarkan riwayat catatan manual (non-Pos),
     * menyimpan jenis, kategori, dan nominal terakhir untuk tiap nama unik.
     */
    fun buildNameSuggestions(
        records: List<DailyExpenseRecord>,
        query: String,
        limit: Int = 5
    ): List<DailyExpenseSuggestion> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return aggregateManualNameStats(records)
            .filter {
                it.nama.contains(trimmed, ignoreCase = true) &&
                    !it.nama.equals(trimmed, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<DailyExpenseSuggestion> {
                    it.nama.startsWith(trimmed, ignoreCase = true)
                }.thenByDescending { it.lastRecordedAt }
                    .thenByDescending { it.frequency }
            )
            .take(limit)
    }

    /**
     * Daftar nama yang sering dipakai untuk ditampilkan sebagai chip "Cepat".
     */
    fun buildFrequentQuickNames(
        records: List<DailyExpenseRecord>,
        limit: Int = 6
    ): List<DailyExpenseSuggestion> {
        return aggregateManualNameStats(records)
            .sortedWith(
                compareByDescending<DailyExpenseSuggestion> { it.frequency }
                    .thenByDescending { it.lastRecordedAt }
            )
            .take(limit)
    }

    private fun aggregateManualNameStats(records: List<DailyExpenseRecord>): List<DailyExpenseSuggestion> {
        val manualOnly = records.filter { it.jenis != DailyExpenseType.POS && it.nama.isNotBlank() }
        if (manualOnly.isEmpty()) return emptyList()

        return manualOnly
            .groupBy { it.nama.trim().lowercase() }
            .values
            .mapNotNull { group ->
                val latest = group.maxByOrNull { it.waktuDicatat } ?: return@mapNotNull null
                DailyExpenseSuggestion(
                    nama = latest.nama.trim(),
                    jenis = latest.jenis,
                    kategoriId = latest.kategoriId.ifBlank { CAT_LAINNYA_ID },
                    nominalTerakhir = latest.nominal,
                    frequency = group.size,
                    lastRecordedAt = latest.waktuDicatat
                )
            }
    }

    fun availableMonths(
        records: List<DailyExpenseRecord>,
        selectedMonthIso: String
    ): List<String> {
        val currentMonth = AllocationEngine.currentMonthIso()
        val set = linkedSetOf<String>()
        for (i in 0..5) {
            set.add(AllocationEngine.shiftMonthIso(currentMonth, -i))
        }
        if (selectedMonthIso.length >= 7) {
            set.add(selectedMonthIso.substring(0, 7))
        }
        records.forEach {
            if (it.tanggal.length >= 7) set.add(it.tanggal.substring(0, 7))
        }
        return set.sortedDescending()
    }

    // ==================== BACKUP JSON HELPERS ====================

    fun categoriesToJsonArray(categories: List<ExpenseCategory>): JSONArray {
        val arr = JSONArray()
        categories.forEach { cat ->
            val obj = JSONObject()
            obj.put("id", cat.id)
            obj.put("nama", cat.nama)
            obj.put("bawaan", cat.bawaan)
            obj.put("isSystemPos", cat.isSystemPos)
            arr.put(obj)
        }
        return arr
    }

    fun categoriesFromJsonArray(arr: JSONArray?): List<ExpenseCategory> {
        if (arr == null || arr.length() == 0) {
            return defaultCategories()
        }
        val parsed = mutableListOf<ExpenseCategory>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val nama = obj.optString("nama", obj.optString("name", "")).trim()
            if (id.isNotEmpty() && nama.isNotEmpty()) {
                val isSys = obj.optBoolean("isSystemPos", id == CAT_PEMBAYARAN_POS_ID)
                parsed.add(
                    ExpenseCategory(
                        id = id,
                        nama = nama,
                        bawaan = obj.optBoolean("bawaan", false) || isSys,
                        isSystemPos = isSys
                    )
                )
            }
        }
        return ensureRequiredCategories(parsed)
    }

    fun dailyExpensesToJsonArray(records: List<DailyExpenseRecord>): JSONArray {
        val arr = JSONArray()
        records.forEach { rec ->
            val obj = JSONObject()
            obj.put("id", rec.id)
            obj.put("tanggal", rec.tanggal)
            obj.put("waktu_dicatat", rec.waktuDicatat)
            obj.put("nama", rec.nama)
            obj.put("nominal", rec.nominal)
            obj.put("kategori_id", rec.kategoriId)
            obj.put("jenis", rec.jenis.key)
            obj.put("catatan", rec.catatan)
            if (rec.sumberPosId != null) {
                obj.put("sumber_pos_id", rec.sumberPosId)
            }
            if (rec.linkedPosExpenseId != null) {
                obj.put("linked_pos_expense_id", rec.linkedPosExpenseId)
            }
            arr.put(obj)
        }
        return arr
    }

    fun dailyExpensesFromJsonArray(
        arr: JSONArray?,
        validCategoryIds: Set<String>
    ): List<DailyExpenseRecord> {
        if (arr == null || arr.length() == 0) return emptyList()
        val now = System.currentTimeMillis()
        val parsed = mutableListOf<DailyExpenseRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val nominal = obj.optLong("nominal", obj.optLong("amount", 0L)).coerceAtLeast(0L)
            val nama = obj.optString("nama", obj.optString("name", "Pengeluaran")).trim()
                .ifEmpty { "Pengeluaran" }
            val tanggal = obj.optString("tanggal", obj.optString("date", AllocationEngine.todayIso()))
                .ifBlank { AllocationEngine.todayIso() }
            val jenisRaw = obj.optString("jenis", obj.optString("type", DailyExpenseType.PRIBADI.key))
            val jenis = DailyExpenseType.fromKey(jenisRaw)
            val rawKatId = obj.optString("kategori_id", obj.optString("kategoriId", "")).trim()
            val kategoriId = when {
                jenis == DailyExpenseType.POS -> CAT_PEMBAYARAN_POS_ID
                rawKatId.isNotEmpty() && validCategoryIds.contains(rawKatId) -> rawKatId
                else -> CAT_LAINNYA_ID
            }
            val sumberPosId = if (jenis == DailyExpenseType.POS) {
                obj.optString("sumber_pos_id", obj.optString("sumberPosId", "")).ifBlank { null }
            } else {
                null
            }
            val linkedPosId = obj.optString("linked_pos_expense_id", "").ifBlank { null }

            parsed.add(
                DailyExpenseRecord(
                    id = obj.optString("id", "dexp-${now - i}").ifBlank { "dexp-${now - i}" },
                    tanggal = tanggal,
                    waktuDicatat = obj.optLong("waktu_dicatat", obj.optLong("createdAtMillis", now - i)),
                    nama = nama,
                    nominal = nominal,
                    kategoriId = kategoriId,
                    jenis = jenis,
                    catatan = obj.optString("catatan", obj.optString("note", "")),
                    sumberPosId = sumberPosId,
                    linkedPosExpenseId = linkedPosId
                )
            )
        }
        return parsed
    }
}
