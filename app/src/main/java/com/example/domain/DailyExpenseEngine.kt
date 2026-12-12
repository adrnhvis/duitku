package com.example.domain

import com.example.domain.model.BudgetPosition
import com.example.domain.model.CategoryBreakdownItem
import com.example.domain.model.CategoryBudgetStatus
import com.example.domain.model.CategoryLimitAlertTone
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.DailyExpenseDayGroup
import com.example.domain.model.DailyExpenseMonthSummary
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseSuggestion
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ExpenseSourceOption
import com.example.domain.model.ExpenseTypeBreakdownItem
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.NetCashflowSummary
import com.example.domain.model.SourceBreakdownItem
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
    const val SOURCE_MANUAL_ID = "__manual__"

    const val TYPE_PRIBADI_KEY = "pribadi"
    const val TYPE_JUALAN_KEY = "jualan"
    const val TYPE_POS_KEY = "pos"

    fun defaultExpenseTypes(): List<ExpenseTypeOption> = listOf(
        ExpenseTypeOption(
            key = TYPE_PRIBADI_KEY,
            label = "Pribadi",
            role = ExpenseTypeRole.PERSONAL,
            isDefault = true,
            isSystemPos = false,
            sortOrder = 0
        ),
        ExpenseTypeOption(
            key = TYPE_JUALAN_KEY,
            label = "Jualan",
            role = ExpenseTypeRole.BUSINESS,
            isDefault = true,
            isSystemPos = false,
            sortOrder = 1
        ),
        ExpenseTypeOption(
            key = TYPE_POS_KEY,
            label = "Dari Pos",
            role = ExpenseTypeRole.SYSTEM_POS,
            isDefault = true,
            isSystemPos = true,
            sortOrder = 99
        )
    )

    fun manualExpenseTypes(types: List<ExpenseTypeOption>): List<ExpenseTypeOption> {
        return ensureRequiredExpenseTypes(types)
            .filter { !it.isSystemPos && it.key != TYPE_POS_KEY }
            .sortedWith(compareBy<ExpenseTypeOption> { it.sortOrder }.thenBy { it.label.lowercase() })
    }

    fun ensureRequiredExpenseTypes(types: List<ExpenseTypeOption>): List<ExpenseTypeOption> {
        val byKey = LinkedHashMap<String, ExpenseTypeOption>()
        types.forEach { raw ->
            val cleanKey = raw.key.trim()
            if (cleanKey.isEmpty()) return@forEach
            val cleanLabel = raw.label.trim()
            val normalized = when (cleanKey) {
                TYPE_POS_KEY -> ExpenseTypeOption(
                    key = TYPE_POS_KEY,
                    label = "Dari Pos",
                    role = ExpenseTypeRole.SYSTEM_POS,
                    isDefault = true,
                    isSystemPos = true,
                    sortOrder = 99
                )
                TYPE_PRIBADI_KEY -> raw.copy(
                    key = TYPE_PRIBADI_KEY,
                    label = cleanLabel.ifEmpty { "Pribadi" },
                    role = ExpenseTypeRole.PERSONAL,
                    isDefault = true,
                    isSystemPos = false
                )
                TYPE_JUALAN_KEY -> raw.copy(
                    key = TYPE_JUALAN_KEY,
                    label = cleanLabel.ifEmpty { "Jualan" },
                    role = ExpenseTypeRole.BUSINESS,
                    isDefault = true,
                    isSystemPos = false
                )
                else -> {
                    val safeRole = if (raw.role == ExpenseTypeRole.SYSTEM_POS) {
                        ExpenseTypeRole.PERSONAL
                    } else {
                        raw.role
                    }
                    raw.copy(
                        key = cleanKey,
                        label = cleanLabel.ifEmpty { "Lainnya" },
                        role = safeRole,
                        isDefault = false,
                        isSystemPos = false
                    )
                }
            }
            byKey[cleanKey] = normalized
        }
        defaultExpenseTypes().forEach { def ->
            if (!byKey.containsKey(def.key)) {
                byKey[def.key] = def
            }
        }
        return byKey.values.sortedWith(
            compareBy<ExpenseTypeOption> { it.isSystemPos }
                .thenBy { it.sortOrder }
                .thenBy { it.label.lowercase() }
        )
    }

    fun canEditExpenseType(type: ExpenseTypeOption): Boolean {
        return !type.isSystemPos && type.key != TYPE_POS_KEY
    }

    fun canChangeExpenseTypeRole(type: ExpenseTypeOption): Boolean {
        return !type.isSystemPos && !type.isDefault && type.key != TYPE_POS_KEY
    }

    fun canDeleteExpenseType(type: ExpenseTypeOption): Boolean {
        return !type.isSystemPos &&
            !type.isDefault &&
            type.key != TYPE_PRIBADI_KEY &&
            type.key != TYPE_JUALAN_KEY &&
            type.key != TYPE_POS_KEY
    }

    fun validateExpenseTypeLabel(
        label: String,
        existing: List<ExpenseTypeOption>,
        editingKey: String? = null
    ): String? {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return "Nama jenis pengeluaran tidak boleh kosong."
        if (trimmed.length > 30) return "Nama jenis maksimal 30 karakter."
        val duplicate = existing.any {
            it.key != editingKey && it.label.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicate) return "Jenis pengeluaran \"$trimmed\" sudah ada."
        return null
    }

    fun resolveExpenseType(
        typeKey: String?,
        expenseTypes: List<ExpenseTypeOption>
    ): ExpenseTypeOption {
        val ensured = ensureRequiredExpenseTypes(expenseTypes)
        val cleanKey = typeKey?.trim().orEmpty()
        return ensured.find { it.key.equals(cleanKey, ignoreCase = true) }
            ?: when {
                cleanKey.equals(TYPE_POS_KEY, ignoreCase = true) ->
                    ensured.first { it.key == TYPE_POS_KEY }
                cleanKey.equals(TYPE_JUALAN_KEY, ignoreCase = true) ->
                    ensured.first { it.key == TYPE_JUALAN_KEY }
                else ->
                    ensured.first { it.key == TYPE_PRIBADI_KEY }
            }
    }

    fun resolveTypeLabel(
        typeKey: String?,
        expenseTypes: List<ExpenseTypeOption>
    ): String = resolveExpenseType(typeKey, expenseTypes).label

    fun resolveLegacyType(
        typeKey: String?,
        expenseTypes: List<ExpenseTypeOption>
    ): DailyExpenseType = resolveExpenseType(typeKey, expenseTypes).legacyType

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

    fun isBalanceSource(sumberPosId: String?): Boolean {
        return sumberPosId == AllocationEngine.BUFFER_POS_ID ||
            sumberPosId == AllocationEngine.JAJAN_POS_ID
    }

    fun effectiveAvailableBalance(
        sourceId: String?,
        bufferBalance: Long,
        jajanBalance: Long,
        previousRecord: DailyExpenseRecord? = null
    ): Long? {
        val refund = if (previousRecord != null &&
            previousRecord.linkedPosExpenseId == null &&
            previousRecord.sumberPosId == sourceId
        ) {
            previousRecord.nominal
        } else {
            0L
        }
        return when (sourceId) {
            AllocationEngine.BUFFER_POS_ID -> bufferBalance + refund
            AllocationEngine.JAJAN_POS_ID -> jajanBalance + refund
            else -> null
        }
    }

    fun validateFundingBalance(
        sourceId: String?,
        nominal: Long,
        bufferBalance: Long,
        jajanBalance: Long,
        previousRecord: DailyExpenseRecord? = null
    ): String? {
        if (!isBalanceSource(sourceId) || nominal <= 0L) return null
        val available = effectiveAvailableBalance(
            sourceId = sourceId,
            bufferBalance = bufferBalance,
            jajanBalance = jajanBalance,
            previousRecord = previousRecord
        ) ?: return null
        if (nominal > available) {
            val sourceLabel = resolveSourceName(sourceId, emptyList())
            val shortage = nominal - available
            return "Saldo $sourceLabel tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(available)}, kurang ${AllocationEngine.formatRupiah(shortage)})."
        }
        return null
    }

    fun resolveSourceId(sumberPosId: String?): String {
        return sumberPosId?.takeIf { it.isNotBlank() } ?: SOURCE_MANUAL_ID
    }

    fun resolveSourceName(
        sumberPosId: String?,
        positions: List<BudgetPosition>
    ): String {
        val cleanId = sumberPosId?.takeIf { it.isNotBlank() } ?: return "Catatan Manual"
        return when (cleanId) {
            SOURCE_MANUAL_ID -> "Catatan Manual"
            AllocationEngine.BUFFER_POS_ID -> "Dana Penyangga"
            AllocationEngine.JAJAN_POS_ID -> "Jajan"
            else -> positions.find { it.id == cleanId }?.name ?: "Pos Lainnya"
        }
    }

    fun availableSourceOptions(
        records: List<DailyExpenseRecord>,
        positions: List<BudgetPosition>
    ): List<ExpenseSourceOption> {
        val options = linkedMapOf<String, String>()
        options[SOURCE_MANUAL_ID] = "Catatan Manual"
        positions.sortedBy { it.priority }.forEach { pos ->
            options[pos.id] = pos.name
        }
        options[AllocationEngine.BUFFER_POS_ID] = "Dana Penyangga"
        options[AllocationEngine.JAJAN_POS_ID] = "Jajan"
        records.forEach { rec ->
            val srcId = resolveSourceId(rec.sumberPosId)
            if (!options.containsKey(srcId)) {
                options[srcId] = resolveSourceName(rec.sumberPosId, positions)
            }
        }
        return options.map { (id, name) -> ExpenseSourceOption(id, name) }
    }

    fun buildMonthSourceBreakdown(
        records: List<DailyExpenseRecord>,
        positions: List<BudgetPosition>,
        monthIso: String
    ): List<SourceBreakdownItem> {
        val monthRecords = records.filter { it.tanggal.startsWith(monthIso) }
        if (monthRecords.isEmpty()) return emptyList()
        return monthRecords
            .groupBy { resolveSourceId(it.sumberPosId) }
            .map { (sourceId, items) ->
                SourceBreakdownItem(
                    sourceId = sourceId,
                    sourceName = resolveSourceName(sourceId, positions),
                    totalAmount = items.sumOf { it.nominal }
                )
            }
            .filter { it.totalAmount > 0L }
            .sortedByDescending { it.totalAmount }
    }

    fun filterExpenses(
        records: List<DailyExpenseRecord>,
        monthIso: String,
        jenisFilter: DailyExpenseType? = null,
        kategoriFilterId: String? = null,
        sumberFilterId: String? = null,
        jenisKeyFilter: String? = null
    ): List<DailyExpenseRecord> {
        return records.filter { rec ->
            val matchMonth = rec.tanggal.startsWith(monthIso)
            val matchJenis = when {
                !jenisKeyFilter.isNullOrBlank() ->
                    rec.effectiveTypeKey.equals(jenisKeyFilter.trim(), ignoreCase = true)
                jenisFilter != null ->
                    rec.jenis == jenisFilter
                else -> true
            }
            val matchKategori = kategoriFilterId == null || rec.kategoriId == kategoriFilterId
            val matchSumber = sumberFilterId == null || resolveSourceId(rec.sumberPosId) == sumberFilterId
            matchMonth && matchJenis && matchKategori && matchSumber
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
        monthIso: String,
        expenseTypes: List<ExpenseTypeOption> = defaultExpenseTypes()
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

        val ensuredTypes = ensureRequiredExpenseTypes(expenseTypes)
        val totalsByTypeKey = monthRecords.groupBy { it.effectiveTypeKey }
            .mapValues { (_, items) -> items.sumOf { it.nominal } }
        val typeBreakdown = ensuredTypes.map { option ->
            ExpenseTypeBreakdownItem(
                typeKey = option.key,
                label = option.label,
                role = option.role,
                totalAmount = totalsByTypeKey[option.key] ?: 0L
            )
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
            monthlyJajanCollected = monthlyJajan,
            typeBreakdown = typeBreakdown
        )
    }

    /**
     * Total belanja operasional/modal (jenis Jualan) pada tanggal tertentu.
     */
    fun dateJualanExpenseTotal(
        records: List<DailyExpenseRecord>,
        dateIso: String
    ): Long {
        return records
            .filter { it.tanggal == dateIso && it.jenis == DailyExpenseType.JUALAN }
            .sumOf { it.nominal }
    }

    /**
     * Menghitung Arus Kas Bersih & Laba Usaha untuk rentang tanggal [startIso]..[endIso]
     * (atau semua waktu jika salah satu null) tanpa menghitung ganda catatan otomatis Pos.
     */
    fun buildNetCashflowSummary(
        history: List<DailyHistoryEntry>,
        dailyExpenses: List<DailyExpenseRecord>,
        posExpenses: List<ExpenseEntry>,
        startIso: String?,
        endIso: String?
    ): NetCashflowSummary {
        val inRange: (String) -> Boolean = { dateIso ->
            startIso == null || endIso == null || (dateIso >= startIso && dateIso <= endIso)
        }

        val totalIncome = history
            .filter { inRange(it.dateIso) }
            .sumOf { it.income }

        val filteredDaily = dailyExpenses.filter { inRange(it.tanggal) }
        val jualanTotal = filteredDaily
            .filter { it.jenis == DailyExpenseType.JUALAN }
            .sumOf { it.nominal }
        val pribadiTotal = filteredDaily
            .filter { it.jenis == DailyExpenseType.PRIBADI }
            .sumOf { it.nominal }

        val posUsageTotal = posExpenses
            .filter { inRange(it.dateIso) }
            .sumOf { it.amount }

        val netBusinessProfit = totalIncome - jualanTotal
        val totalOutflow = jualanTotal + pribadiTotal + posUsageTotal
        val netCashflow = totalIncome - totalOutflow

        val businessMarginPercent = if (totalIncome > 0L) {
            (netBusinessProfit.toDouble() / totalIncome.toDouble()) * 100.0
        } else {
            null
        }
        val netCashflowPercent = if (totalIncome > 0L) {
            (netCashflow.toDouble() / totalIncome.toDouble()) * 100.0
        } else {
            null
        }

        return NetCashflowSummary(
            totalIncome = totalIncome,
            jualanTotal = jualanTotal,
            pribadiTotal = pribadiTotal,
            posUsageTotal = posUsageTotal,
            netBusinessProfit = netBusinessProfit,
            totalOutflow = totalOutflow,
            netCashflow = netCashflow,
            businessMarginPercent = businessMarginPercent,
            netCashflowPercent = netCashflowPercent
        )
    }

    fun buildMonthNetCashflowSummary(
        history: List<DailyHistoryEntry>,
        dailyExpenses: List<DailyExpenseRecord>,
        posExpenses: List<ExpenseEntry>,
        monthIso: String
    ): NetCashflowSummary {
        val (startIso, endIso) = AllocationEngine.monthDateRange(monthIso)
        return buildNetCashflowSummary(
            history = history,
            dailyExpenses = dailyExpenses,
            posExpenses = posExpenses,
            startIso = startIso,
            endIso = endIso
        )
    }

    /**
     * Mengevaluasi seluruh kategori yang memiliki batas aktif (Harian atau Bulanan).
     * Mengembalikan daftar terurut dari tingkat peringatan tertinggi (Terlampaui -> Mendekati -> Aman).
     */
    fun evaluateCategoryLimits(
        categories: List<ExpenseCategory>,
        records: List<DailyExpenseRecord>,
        referenceMonthIso: String = AllocationEngine.currentMonthIso(),
        todayIso: String = AllocationEngine.todayIso()
    ): List<CategoryBudgetStatus> {
        return categories
            .filter { it.hasActiveLimit }
            .map { cat ->
                val limit = (cat.limitAmount ?: 0L).coerceAtLeast(1L)
                val spent = when (cat.limitPeriod) {
                    CategoryLimitPeriod.DAILY -> records
                        .filter { it.kategoriId == cat.id && it.tanggal == todayIso }
                        .sumOf { it.nominal }
                    CategoryLimitPeriod.MONTHLY -> records
                        .filter { it.kategoriId == cat.id && it.tanggal.startsWith(referenceMonthIso) }
                        .sumOf { it.nominal }
                    CategoryLimitPeriod.NONE -> 0L
                }
                val refLabel = when (cat.limitPeriod) {
                    CategoryLimitPeriod.DAILY -> "Hari ini"
                    CategoryLimitPeriod.MONTHLY -> AllocationEngine.formatIndonesianMonth(referenceMonthIso)
                    CategoryLimitPeriod.NONE -> ""
                }
                buildBudgetStatus(
                    category = cat,
                    limitAmount = limit,
                    period = cat.limitPeriod,
                    referenceLabel = refLabel,
                    spentAmount = spent
                )
            }
            .sortedWith(
                compareByDescending<CategoryBudgetStatus> { statusPriority(it.tone) }
                    .thenByDescending { it.progressPercent }
                    .thenBy { it.category.nama.lowercase() }
            )
    }

    /**
     * Menghitung pratinjau pemakaian batas kategori saat pengguna mengetik di formulir pengeluaran,
     * mengecualikan [editingRecordId] agar nominal lama tidak terhitung ganda saat mengubah catatan.
     */
    fun previewCategoryLimitStatus(
        category: ExpenseCategory,
        records: List<DailyExpenseRecord>,
        candidateAmount: Long,
        candidateDateIso: String,
        editingRecordId: String? = null
    ): CategoryBudgetStatus? {
        if (!category.hasActiveLimit) return null
        val limit = (category.limitAmount ?: 0L).coerceAtLeast(1L)
        val cleanDate = candidateDateIso.ifBlank { AllocationEngine.todayIso() }
        val monthIso = if (cleanDate.length >= 7) cleanDate.substring(0, 7) else AllocationEngine.currentMonthIso()

        val existingSpent = when (category.limitPeriod) {
            CategoryLimitPeriod.DAILY -> records
                .filter { it.id != editingRecordId && it.kategoriId == category.id && it.tanggal == cleanDate }
                .sumOf { it.nominal }
            CategoryLimitPeriod.MONTHLY -> records
                .filter { it.id != editingRecordId && it.kategoriId == category.id && it.tanggal.startsWith(monthIso) }
                .sumOf { it.nominal }
            CategoryLimitPeriod.NONE -> 0L
        }
        val refLabel = when (category.limitPeriod) {
            CategoryLimitPeriod.DAILY -> AllocationEngine.formatFriendlyDate(cleanDate)
            CategoryLimitPeriod.MONTHLY -> AllocationEngine.formatIndonesianMonth(monthIso)
            CategoryLimitPeriod.NONE -> ""
        }
        val projectedSpent = existingSpent + candidateAmount.coerceAtLeast(0L)
        return buildBudgetStatus(
            category = category,
            limitAmount = limit,
            period = category.limitPeriod,
            referenceLabel = refLabel,
            spentAmount = projectedSpent
        )
    }

    private fun buildBudgetStatus(
        category: ExpenseCategory,
        limitAmount: Long,
        period: CategoryLimitPeriod,
        referenceLabel: String,
        spentAmount: Long
    ): CategoryBudgetStatus {
        val percent = (spentAmount.toDouble() / limitAmount.toDouble()) * 100.0
        val tone = when {
            percent >= 100.0 -> CategoryLimitAlertTone.EXCEEDED
            percent >= 80.0 -> CategoryLimitAlertTone.WARNING
            else -> CategoryLimitAlertTone.SAFE
        }
        return CategoryBudgetStatus(
            category = category,
            limitAmount = limitAmount,
            period = period,
            referenceLabel = referenceLabel,
            spentAmount = spentAmount,
            remainingAmount = limitAmount - spentAmount,
            progressPercent = percent,
            tone = tone
        )
    }

    private fun statusPriority(tone: CategoryLimitAlertTone): Int = when (tone) {
        CategoryLimitAlertTone.EXCEEDED -> 3
        CategoryLimitAlertTone.WARNING -> 2
        CategoryLimitAlertTone.SAFE -> 1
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
                    lastRecordedAt = latest.waktuDicatat,
                    jenisKey = latest.effectiveTypeKey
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
            if (cat.hasActiveLimit && cat.limitAmount != null) {
                obj.put("limitAmount", cat.limitAmount)
                obj.put("limitPeriod", cat.limitPeriod.key)
            }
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
                val parsedPeriod = if (isSys) {
                    CategoryLimitPeriod.NONE
                } else {
                    CategoryLimitPeriod.fromKey(obj.optString("limitPeriod", CategoryLimitPeriod.NONE.key))
                }
                val rawLimit = if (obj.has("limitAmount") && !obj.isNull("limitAmount")) {
                    obj.optLong("limitAmount", 0L).takeIf { it > 0L }
                } else {
                    null
                }
                val finalPeriod = if (rawLimit == null) CategoryLimitPeriod.NONE else parsedPeriod
                val finalLimit = if (finalPeriod == CategoryLimitPeriod.NONE) null else rawLimit

                parsed.add(
                    ExpenseCategory(
                        id = id,
                        nama = nama,
                        bawaan = obj.optBoolean("bawaan", false) || isSys,
                        isSystemPos = isSys,
                        limitAmount = finalLimit,
                        limitPeriod = finalPeriod
                    )
                )
            }
        }
        return ensureRequiredCategories(parsed)
    }

    fun expenseTypesToJsonArray(types: List<ExpenseTypeOption>): JSONArray {
        val arr = JSONArray()
        ensureRequiredExpenseTypes(types).forEach { type ->
            val obj = JSONObject()
            obj.put("key", type.key)
            obj.put("label", type.label)
            obj.put("role", type.role.key)
            obj.put("isDefault", type.isDefault)
            obj.put("isSystemPos", type.isSystemPos)
            obj.put("sortOrder", type.sortOrder)
            arr.put(obj)
        }
        return arr
    }

    fun expenseTypesFromJsonArray(arr: JSONArray?): List<ExpenseTypeOption> {
        if (arr == null || arr.length() == 0) {
            return defaultExpenseTypes()
        }
        val parsed = mutableListOf<ExpenseTypeOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val key = obj.optString("key", "").trim()
            val label = obj.optString("label", "").trim()
            if (key.isEmpty() || label.isEmpty()) continue
            val isSys = obj.optBoolean("isSystemPos", key == TYPE_POS_KEY)
            val role = if (isSys) {
                ExpenseTypeRole.SYSTEM_POS
            } else {
                ExpenseTypeRole.fromKey(obj.optString("role", ExpenseTypeRole.PERSONAL.key))
                    .let { if (it == ExpenseTypeRole.SYSTEM_POS) ExpenseTypeRole.PERSONAL else it }
            }
            parsed.add(
                ExpenseTypeOption(
                    key = key,
                    label = label.take(30),
                    role = role,
                    isDefault = obj.optBoolean("isDefault", key == TYPE_PRIBADI_KEY || key == TYPE_JUALAN_KEY || isSys),
                    isSystemPos = isSys,
                    sortOrder = obj.optInt("sortOrder", i)
                )
            )
        }
        return ensureRequiredExpenseTypes(parsed)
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
            obj.put("jenis", rec.effectiveTypeKey)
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
        validCategoryIds: Set<String>,
        expenseTypes: List<ExpenseTypeOption> = defaultExpenseTypes()
    ): List<DailyExpenseRecord> {
        if (arr == null || arr.length() == 0) return emptyList()
        val now = System.currentTimeMillis()
        val parsed = mutableListOf<DailyExpenseRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val nominal = obj.optLong("nominal", obj.optLong("amount", 0L))
            if (nominal <= 0L) continue
            val nama = obj.optString("nama", obj.optString("name", "Pengeluaran")).trim()
                .ifEmpty { "Pengeluaran" }
            val rawTanggal = obj.optString("tanggal", obj.optString("date", "")).trim()
            val tanggal = if (Regex("""\d{4}-\d{2}-\d{2}""").matches(rawTanggal) &&
                ReminderEngine.parseDueDateTimeMillis(rawTanggal, "00:00") != null
            ) {
                rawTanggal
            } else {
                AllocationEngine.todayIso()
            }
            val jenisRaw = obj.optString("jenis", obj.optString("type", TYPE_PRIBADI_KEY))
            val resolvedType = resolveExpenseType(jenisRaw, expenseTypes)
            val jenis = resolvedType.legacyType
            val rawKatId = obj.optString("kategori_id", obj.optString("kategoriId", "")).trim()
            val kategoriId = when {
                jenis == DailyExpenseType.POS -> CAT_PEMBAYARAN_POS_ID
                rawKatId.isNotEmpty() && validCategoryIds.contains(rawKatId) -> rawKatId
                else -> CAT_LAINNYA_ID
            }
            val rawSourceId = obj.optString("sumber_pos_id", obj.optString("sumberPosId", ""))
                .trim()
                .ifBlank { null }
            val sumberPosId = when {
                jenis == DailyExpenseType.POS -> rawSourceId
                isBalanceSource(rawSourceId) -> rawSourceId
                else -> null
            }
            val linkedPosId = obj.optString("linked_pos_expense_id", "").ifBlank { null }

            parsed.add(
                DailyExpenseRecord(
                    id = obj.optString("id", "dexp-${now - i}").ifBlank { "dexp-${now - i}" },
                    tanggal = tanggal,
                    waktuDicatat = obj.optLong("waktu_dicatat", obj.optLong("createdAtMillis", now - i)).coerceAtLeast(0L),
                    nama = nama,
                    nominal = nominal,
                    kategoriId = kategoriId,
                    jenis = jenis,
                    catatan = obj.optString("catatan", obj.optString("note", "")),
                    sumberPosId = sumberPosId,
                    linkedPosExpenseId = linkedPosId,
                    jenisKey = resolvedType.key
                )
            )
        }
        return parsed
    }
}
