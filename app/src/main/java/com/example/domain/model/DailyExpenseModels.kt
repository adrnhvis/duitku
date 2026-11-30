package com.example.domain.model

/**
 * Jenis catatan pengeluaran harian.
 * - [PRIBADI]: Pengeluaran pribadi (dibandingkan dengan Jajan terkumpul di ringkasan, tidak mengubah saldo).
 * - [JUALAN]: Pengeluaran operasional/jualan (murni catatan).
 * - [POS]: Catatan otomatis yang dibuat saat tombol "Catat Pemakaian" di halaman Pos dijalankan (terkunci).
 */
enum class DailyExpenseType(val key: String, val label: String, val badgeLabel: String) {
    PRIBADI("pribadi", "Pribadi", "Pribadi"),
    JUALAN("jualan", "Jualan", "Jualan"),
    POS("pos", "Pos", "Dari Pos");

    companion object {
        fun fromKey(raw: String?): DailyExpenseType {
            return entries.find { it.key.equals(raw?.trim(), ignoreCase = true) } ?: PRIBADI
        }
    }
}

/**
 * Kategori pengeluaran harian.
 * Kategori bawaan memiliki [bawaan] = true.
 * Kategori sistem "Pembayaran Pos" memiliki [isSystemPos] = true, tidak bisa diubah/dihapus,
 * dan tidak tampil pada pilihan input manual.
 */
data class ExpenseCategory(
    val id: String,
    val nama: String,
    val bawaan: Boolean,
    val isSystemPos: Boolean = false
)

/**
 * Satu entri Catatan Pengeluaran Harian (murni catatan; tidak memengaruhi saldo pos/penyangga/jajan).
 */
data class DailyExpenseRecord(
    val id: String,
    val tanggal: String,
    val waktuDicatat: Long,
    val nama: String,
    val nominal: Long,
    val kategoriId: String,
    val jenis: DailyExpenseType,
    val catatan: String = "",
    val sumberPosId: String? = null,
    val linkedPosExpenseId: String? = null
)

/**
 * Saran otomatis nama pengeluaran beserta jenis, kategori, dan nominal terakhirnya.
 */
data class DailyExpenseSuggestion(
    val nama: String,
    val jenis: DailyExpenseType,
    val kategoriId: String,
    val nominalTerakhir: Long,
    val frequency: Int,
    val lastRecordedAt: Long
)

data class DailyExpenseDayGroup(
    val tanggal: String,
    val totalHari: Long,
    val items: List<DailyExpenseRecord>
)

data class CategoryBreakdownItem(
    val kategoriId: String,
    val namaKategori: String,
    val totalAmount: Long,
    val percent: Double
)

data class DailyExpenseMonthSummary(
    val monthIso: String,
    val totalAmount: Long,
    val pribadiTotal: Long,
    val jualanTotal: Long,
    val posTotal: Long,
    val activeDayCount: Int,
    val averagePerActiveDay: Long,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val monthlyJajanCollected: Long
)
