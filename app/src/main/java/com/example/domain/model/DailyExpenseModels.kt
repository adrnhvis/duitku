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

enum class CategoryLimitPeriod(val key: String, val label: String) {
    NONE("none", "Tanpa batas"),
    DAILY("daily", "Harian"),
    MONTHLY("monthly", "Bulanan");

    companion object {
        fun fromKey(raw: String?): CategoryLimitPeriod {
            return entries.find { it.key.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

enum class CategoryLimitAlertTone {
    SAFE,
    WARNING,
    EXCEEDED
}

/**
 * Kategori pengeluaran harian.
 * Kategori bawaan memiliki [bawaan] = true.
 * Kategori sistem "Pembayaran Pos" memiliki [isSystemPos] = true, tidak bisa diubah/dihapus,
 * dan tidak tampil pada pilihan input manual.
 * Dapat menyimpan batas pengeluaran opsional ([limitAmount] per [limitPeriod]).
 */
data class ExpenseCategory(
    val id: String,
    val nama: String,
    val bawaan: Boolean,
    val isSystemPos: Boolean = false,
    val limitAmount: Long? = null,
    val limitPeriod: CategoryLimitPeriod = CategoryLimitPeriod.NONE
) {
    val hasActiveLimit: Boolean
        get() = !isSystemPos && limitPeriod != CategoryLimitPeriod.NONE && (limitAmount ?: 0L) > 0L
}

data class CategoryBudgetStatus(
    val category: ExpenseCategory,
    val limitAmount: Long,
    val period: CategoryLimitPeriod,
    val referenceLabel: String,
    val spentAmount: Long,
    val remainingAmount: Long,
    val progressPercent: Double,
    val tone: CategoryLimitAlertTone
)

enum class ExpenseTypeRole(val key: String, val label: String) {
    PERSONAL("personal", "Pribadi / Konsumsi"),
    BUSINESS("business", "Usaha / Modal"),
    SYSTEM_POS("system_pos", "Dari Pos");

    companion object {
        fun fromKey(raw: String?): ExpenseTypeRole {
            return entries.find { it.key.equals(raw?.trim(), ignoreCase = true) } ?: PERSONAL
        }
    }
}

/**
 * Konfigurasi jenis pengeluaran yang dapat ditambah atau diubah labelnya oleh pengguna.
 * Jenis bawaan (`pribadi` dan `jualan`) dapat diubah namanya, sedangkan jenis kustom
 * dapat ditambah, diubah nama & perannya, atau dihapus. Jenis sistem `pos` terkunci.
 */
data class ExpenseTypeOption(
    val key: String,
    val label: String,
    val role: ExpenseTypeRole = ExpenseTypeRole.PERSONAL,
    val isDefault: Boolean = false,
    val isSystemPos: Boolean = false,
    val sortOrder: Int = 0
) {
    val legacyType: DailyExpenseType
        get() = when {
            isSystemPos || role == ExpenseTypeRole.SYSTEM_POS -> DailyExpenseType.POS
            role == ExpenseTypeRole.BUSINESS -> DailyExpenseType.JUALAN
            else -> DailyExpenseType.PRIBADI
        }
}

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
    val linkedPosExpenseId: String? = null,
    val jenisKey: String = jenis.key
) {
    val effectiveTypeKey: String
        get() = jenisKey.ifBlank { jenis.key }
}

/**
 * Saran otomatis nama pengeluaran beserta jenis, kategori, dan nominal terakhirnya.
 */
data class DailyExpenseSuggestion(
    val nama: String,
    val jenis: DailyExpenseType,
    val kategoriId: String,
    val nominalTerakhir: Long,
    val frequency: Int,
    val lastRecordedAt: Long,
    val jenisKey: String = jenis.key
) {
    val effectiveTypeKey: String
        get() = jenisKey.ifBlank { jenis.key }
}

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

data class ExpenseSourceOption(
    val sourceId: String,
    val sourceName: String
)

data class SourceBreakdownItem(
    val sourceId: String,
    val sourceName: String,
    val totalAmount: Long
)

data class ExpenseTypeBreakdownItem(
    val typeKey: String,
    val label: String,
    val role: ExpenseTypeRole,
    val totalAmount: Long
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
    val monthlyJajanCollected: Long,
    val typeBreakdown: List<ExpenseTypeBreakdownItem> = emptyList()
)

/**
 * Ringkasan Arus Kas Bersih & Laba Usaha untuk periode tertentu:
 * menyatukan pendapatan tercatat, belanja operasional/jualan, pengeluaran pribadi, dan pemakaian saldo pos.
 */
data class NetCashflowSummary(
    val totalIncome: Long,
    val jualanTotal: Long,
    val pribadiTotal: Long,
    val posUsageTotal: Long,
    val netBusinessProfit: Long,
    val totalOutflow: Long,
    val netCashflow: Long,
    val businessMarginPercent: Double?,
    val netCashflowPercent: Double?
)
