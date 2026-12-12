package com.example.data.repository

import androidx.room.withTransaction
import com.example.ai.FinancialAdviceDataContext
import com.example.ai.FinancialAdvicePromptBuilder
import com.example.data.local.AppDao
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettingsEntity
import com.example.data.local.BalanceTransferEntity
import com.example.data.local.DailyCashCloseEntity
import com.example.data.local.DailyExpenseEntity
import com.example.data.local.DailyNoteEntity
import com.example.data.local.ExpenseCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseTypeEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.local.PositionEntity
import com.example.data.local.RecurringTemplateEntity
import com.example.data.local.ReminderEntity
import com.example.domain.AllocationEngine
import com.example.domain.BalanceTransferEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.DailyNoteEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BalanceTransferOutcome
import com.example.domain.model.BalanceTransferRecord
import com.example.domain.model.BudgetPosition
import com.example.domain.model.CategoryLimitPeriod
import com.example.domain.model.CoverFromBufferOutcome
import com.example.domain.model.DailyCashCloseRecord
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.DailyNote
import com.example.domain.model.NoteCategory
import com.example.domain.model.NoteChecklistItem
import com.example.domain.model.DebtInitialCashMode
import com.example.domain.model.DebtInitialCashOption
import com.example.domain.model.DebtPaymentCashMode
import com.example.domain.model.DebtPaymentCashOption
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ExpenseTypeOption
import com.example.domain.model.ExpenseTypeRole
import com.example.domain.model.FullBackupData
import com.example.domain.model.InstallmentPaymentOutcome
import com.example.domain.model.RecurringFlowType
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringTemplate
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

data class ConfirmedAiExpenseInput(
    val nama: String,
    val nominal: Long,
    val jenis: DailyExpenseType,
    val kategoriId: String,
    val tanggalIso: String,
    val catatan: String,
    val cashSourcePosId: String? = null,
    val jenisKey: String = jenis.key
)

data class ConfirmedAiExpenseOutcome(
    val savedCount: Int,
    val deductedTotal: Long
)

class AturDuitRepository(
    private val database: AppDatabase,
    private val dao: AppDao = database.appDao()
) {

    val snapshotFlow: Flow<AppDataSnapshot> = combine(
        dao.observeSettings(),
        dao.observePositions(),
        dao.observeHistory(),
        dao.observeExpenses()
    ) { settings, positionEntities, historyEntities, expenseEntities ->
        if (settings == null) {
            AllocationEngine.createDefaultSnapshot()
        } else {
            AppDataSnapshot(
                totalTarget = settings.totalTarget,
                bufferRatio = settings.bufferRatio,
                bufferBalance = settings.bufferBalance,
                jajanBalance = settings.jajanBalance,
                positions = positionEntities.map { it.toDomain() },
                history = historyEntities.mapNotNull { it.toDomainOrNull() },
                expenses = expenseEntities.map { it.toDomain() }
            )
        }
    }

    val remindersFlow: Flow<List<ReminderItem>> = dao.observeReminders().map { list ->
        list.map { it.toDomain() }
    }

    val expenseTypesFlow: Flow<List<ExpenseTypeOption>> = dao.observeExpenseTypes().map { list ->
        if (list.isEmpty()) {
            DailyExpenseEngine.defaultExpenseTypes()
        } else {
            DailyExpenseEngine.ensureRequiredExpenseTypes(list.map { it.toDomain() })
        }
    }

    val dailyExpensesFlow: Flow<List<DailyExpenseRecord>> = combine(
        dao.observeDailyExpenses(),
        expenseTypesFlow
    ) { list, types ->
        list.map { it.toDomain(types) }
    }

    val expenseCategoriesFlow: Flow<List<ExpenseCategory>> = dao.observeExpenseCategories().map { list ->
        if (list.isEmpty()) {
            DailyExpenseEngine.defaultCategories()
        } else {
            DailyExpenseEngine.ensureRequiredCategories(list.map { it.toDomain() })
        }
    }

    val dailyNotesFlow: Flow<List<DailyNote>> = dao.observeDailyNotes().map { list ->
        list.map { it.toDomain() }
    }

    val recurringTemplatesFlow: Flow<List<RecurringTemplate>> = combine(
        dao.observeRecurringTemplates(),
        expenseTypesFlow
    ) { list, types ->
        list.map { it.toDomain(types) }
    }

    val dailyCashClosesFlow: Flow<List<DailyCashCloseRecord>> = dao.observeDailyCashCloses().map { list ->
        list.map { it.toDomain() }
    }

    val balanceTransfersFlow: Flow<List<BalanceTransferRecord>> = dao.observeBalanceTransfers().map { list ->
        list.map { it.toDomain() }
    }

    val lastReminderCheckMillisFlow: Flow<Long> = dao.observeSettings().map {
        it?.lastReminderCheckMillis ?: 0L
    }

    suspend fun ensureInitialized() {
        database.withTransaction {
            val existing = dao.getSettingsOnce()
            if (existing == null) {
                val defaults = AllocationEngine.createDefaultSnapshot()
                saveBackupInternal(
                    FullBackupData(
                        snapshot = defaults,
                        reminders = emptyList(),
                        lastReminderCheckMillis = 0L,
                        dailyExpenses = emptyList(),
                        expenseCategories = DailyExpenseEngine.defaultCategories(),
                        expenseTypes = DailyExpenseEngine.defaultExpenseTypes()
                    )
                )
            } else {
                dao.insertMissingExpenseCategories(
                    DailyExpenseEngine.defaultCategories().map { it.toEntity() }
                )
                dao.insertMissingExpenseTypes(
                    DailyExpenseEngine.defaultExpenseTypes().map { it.toEntity() }
                )
                val current = loadCurrentSnapshot()
                val reconciled = AllocationEngine.reconcileLegacyMultiEntryDatesIfNeeded(current)
                if (reconciled != null) {
                    dao.upsertSettings(reconciled.toSettingsEntity(existing.lastReminderCheckMillis))
                    dao.upsertPositions(reconciled.positions.map { it.toEntity() })
                    if (reconciled.history.isNotEmpty()) {
                        dao.upsertHistoryEntries(reconciled.history.map { it.toEntity() })
                    }
                }
            }
        }
    }

    suspend fun getLastReminderCheckMillis(): Long =
        dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L

    suspend fun getRemindersOnce(): List<ReminderItem> =
        dao.getRemindersOnce().map { it.toDomain() }

    suspend fun getDailyNotesOnce(): List<DailyNote> =
        dao.getDailyNotesOnce().map { it.toDomain() }

    suspend fun updateLastReminderCheckMillis(millis: Long) {
        dao.updateLastReminderCheckMillis(millis)
    }

    suspend fun loadFinancialAdviceContext(): FinancialAdviceDataContext {
        val snapshot = loadCurrentSnapshot()
        val rawTypes = dao.getExpenseTypesOnce().map { it.toDomain() }
        val expenseTypes = if (rawTypes.isEmpty()) {
            DailyExpenseEngine.defaultExpenseTypes()
        } else {
            DailyExpenseEngine.ensureRequiredExpenseTypes(rawTypes)
        }
        val dailyExpenses = dao.getDailyExpensesOnce().map { it.toDomain(expenseTypes) }
        val rawCategories = dao.getExpenseCategoriesOnce().map { it.toDomain() }
        val categories = if (rawCategories.isEmpty()) {
            DailyExpenseEngine.defaultCategories()
        } else {
            DailyExpenseEngine.ensureRequiredCategories(rawCategories)
        }
        return FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(
            snapshot = snapshot,
            dailyExpenses = dailyExpenses,
            expenseCategories = categories
        )
    }

    suspend fun recordIncome(dateIso: String, income: Long): AllocationResult {
        return database.withTransaction {
            recordIncomeInTx(dateIso, income)
        }
    }

    private suspend fun recordIncomeInTx(dateIso: String, income: Long): AllocationResult {
        val current = loadCurrentSnapshot()
        val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
        val existingForDate = current.history.filter { it.dateIso == dateIso }
        val maxExistingCreatedAt = existingForDate.maxOfOrNull { it.createdAtMillis } ?: 0L
        val nowMillis = maxOf(System.currentTimeMillis(), maxExistingCreatedAt + 1L)

        val newEntry = DailyHistoryEntry(
            id = "tx-${UUID.randomUUID()}",
            dateIso = dateIso,
            income = income,
            result = AllocationEngine.emptyAllocationResult(current.totalTarget),
            createdAtMillis = nowMillis
        )
        val (updated, mappedEntries) = AllocationEngine.recalculateDateAllocation(
            snapshot = current,
            dateIso = dateIso,
            updatedEntriesForDate = existingForDate + newEntry
        )

        dao.upsertSettings(updated.toSettingsEntity(lastCheck))
        dao.upsertPositions(updated.positions.map { it.toEntity() })
        dao.upsertHistoryEntries(mappedEntries.map { it.toEntity() })

        return mappedEntries
            .maxWith(compareBy<DailyHistoryEntry> { it.createdAtMillis }.thenBy { it.id })
            .result
    }

    suspend fun coverShortfallsFromBuffer(): CoverFromBufferOutcome {
        return database.withTransaction {
            val current = loadCurrentSnapshot()
            val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
            val outcome = AllocationEngine.coverShortfallsFromBuffer(current)
            if (outcome.totalCovered > 0L) {
                dao.upsertSettings(outcome.updatedSnapshot.toSettingsEntity(lastCheck))
                dao.upsertPositions(outcome.updatedSnapshot.positions.map { it.toEntity() })
            }
            outcome
        }
    }

    suspend fun executeBalanceTransfer(
        fromId: String,
        toId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = "",
        coverTargetShortfall: Boolean = true
    ): Result<BalanceTransferOutcome> {
        return database.withTransaction {
            val current = loadCurrentSnapshot()
            val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
            val result = BalanceTransferEngine.executeTransfer(
                snapshot = current,
                fromId = fromId,
                toId = toId,
                amount = amount,
                dateIso = dateIso,
                note = note,
                coverTargetShortfall = coverTargetShortfall
            )
            result.onSuccess { outcome ->
                dao.upsertSettings(outcome.updatedSnapshot.toSettingsEntity(lastCheck))
                dao.upsertPositions(outcome.updatedSnapshot.positions.map { it.toEntity() })
                dao.upsertBalanceTransfer(outcome.record.toEntity())
            }
            result
        }
    }

    suspend fun deleteBalanceTransfer(transferId: String): Result<String> {
        return database.withTransaction {
            val entity = dao.getBalanceTransferById(transferId)
                ?: return@withTransaction Result.failure(IllegalArgumentException("Riwayat transfer tidak ditemukan."))
            val record = entity.toDomain()
            val current = loadCurrentSnapshot()
            val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
            val reverted = BalanceTransferEngine.revertTransfer(current, record)
            reverted.map { nextSnapshot ->
                dao.upsertSettings(nextSnapshot.toSettingsEntity(lastCheck))
                dao.upsertPositions(nextSnapshot.positions.map { it.toEntity() })
                dao.deleteBalanceTransferById(transferId)
                "Transfer ${AllocationEngine.formatRupiah(record.amount)} (${record.fromName} → ${record.toName}) dibatalkan & saldo dikembalikan."
            }
        }
    }

    suspend fun spendFromTarget(
        posId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = ""
    ) {
        if (amount <= 0L) return
        val cleanDate = dateIso.ifBlank { AllocationEngine.todayIso() }
        database.withTransaction {
            deductBalanceAndRecordExpenseInTx(
                posId = posId,
                amount = amount,
                cleanDate = cleanDate,
                dailyExpenseTitlePrefix = "Bayar",
                note = note.trim()
            )
        }
    }

    private suspend fun deductBalanceAndRecordExpenseInTx(
        posId: String,
        amount: Long,
        cleanDate: String,
        dailyExpenseTitlePrefix: String,
        note: String,
        customDailyTitle: String? = null
    ): String? {
        val settings = dao.getSettingsOnce() ?: return null
        val resolvedName: String
        val resolvedPriority: Int
        val actualSpent = amount

        when (posId) {
            AllocationEngine.BUFFER_POS_ID -> {
                resolvedName = "Dana Penyangga"
                resolvedPriority = 998
                dao.upsertSettings(settings.copy(bufferBalance = settings.bufferBalance - actualSpent))
            }
            AllocationEngine.JAJAN_POS_ID -> {
                resolvedName = "Jajan"
                resolvedPriority = 999
                dao.upsertSettings(settings.copy(jajanBalance = settings.jajanBalance - actualSpent))
            }
            else -> {
                val positions = dao.getPositionsOnce()
                val target = positions.find { it.id == posId } ?: return null
                resolvedName = target.name
                resolvedPriority = target.priority
                dao.upsertPosition(target.copy(balance = target.balance - actualSpent))
            }
        }

        val posExpenseId = "exp-${UUID.randomUUID()}"
        val nowMillis = System.currentTimeMillis()
        dao.upsertExpense(
            ExpenseEntity(
                id = posExpenseId,
                posId = posId,
                posName = resolvedName,
                priority = resolvedPriority,
                dateIso = cleanDate,
                amount = actualSpent,
                note = note,
                createdAtMillis = nowMillis
            )
        )

        // Buat 1 catatan pengeluaran otomatis dengan nominal yang sama agar sinkron dengan tab Pengeluaran
        dao.insertMissingExpenseCategories(
            DailyExpenseEngine.defaultCategories().map { it.toEntity() }
        )
        dao.upsertDailyExpense(
            DailyExpenseEntity(
                id = "dexp-${UUID.randomUUID()}",
                tanggal = cleanDate,
                waktuDicatat = nowMillis,
                nama = customDailyTitle ?: "$dailyExpenseTitlePrefix: $resolvedName",
                nominal = actualSpent,
                kategoriId = DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID,
                jenis = DailyExpenseType.POS.key,
                catatan = note,
                sumberPosId = posId,
                linkedPosExpenseId = posExpenseId
            )
        )
        return resolvedName
    }

    private suspend fun depositToTargetInTx(posId: String, amount: Long): String? {
        val settings = dao.getSettingsOnce() ?: return null
        return when (posId) {
            AllocationEngine.BUFFER_POS_ID -> {
                dao.upsertSettings(settings.copy(bufferBalance = settings.bufferBalance + amount))
                "Dana Penyangga"
            }
            AllocationEngine.JAJAN_POS_ID -> {
                dao.upsertSettings(settings.copy(jajanBalance = settings.jajanBalance + amount))
                "Jajan"
            }
            else -> {
                val target = dao.getPositionsOnce().find { it.id == posId } ?: return null
                dao.upsertPosition(target.copy(balance = target.balance + amount))
                target.name
            }
        }
    }

    suspend fun deleteExpenseEntry(expenseId: String) {
        database.withTransaction {
            val entity = dao.getExpenseById(expenseId) ?: return@withTransaction
            dao.deleteExpenseById(expenseId)
            // Jika Catat Pemakaian dibatalkan/dihapus lewat fitur yang sudah ada, hapus juga catatan otomatisnya
            dao.deleteDailyExpenseByLinkedPosExpenseId(expenseId)
            val settings = dao.getSettingsOnce()
            when (entity.posId) {
                AllocationEngine.BUFFER_POS_ID -> {
                    if (settings != null) {
                        dao.upsertSettings(
                            settings.copy(bufferBalance = settings.bufferBalance + entity.amount)
                        )
                    }
                }
                AllocationEngine.JAJAN_POS_ID -> {
                    if (settings != null) {
                        dao.upsertSettings(
                            settings.copy(jajanBalance = settings.jajanBalance + entity.amount)
                        )
                    }
                }
                else -> {
                    val target = dao.getPositionsOnce().find { it.id == entity.posId }
                    if (target != null) {
                        dao.upsertPosition(target.copy(balance = target.balance + entity.amount))
                    }
                }
            }
        }
    }

    // ==================== CATATAN PENGELUARAN HARIAN ====================

    suspend fun saveDailyExpense(record: DailyExpenseRecord): String? {
        return database.withTransaction {
            val existingEntity = dao.getDailyExpenseById(record.id)
            if (existingEntity != null && existingEntity.jenis == DailyExpenseType.POS.key) {
                return@withTransaction "Catatan otomatis Dari Pos terkunci dan tidak dapat diubah."
            }

            val currentSettings = dao.getSettingsOnce()
            var bufferBal = currentSettings?.bufferBalance ?: 0L
            var jajanBal = currentSettings?.jajanBalance ?: 0L
            var settingsDirty = false

            // Jika sedang mengedit catatan manual yang sebelumnya memotong Penyangga/Jajan, kembalikan dulu saldo lama
            if (existingEntity != null && existingEntity.linkedPosExpenseId == null) {
                when (existingEntity.sumberPosId) {
                    AllocationEngine.BUFFER_POS_ID -> {
                        bufferBal += existingEntity.nominal
                        settingsDirty = true
                    }
                    AllocationEngine.JAJAN_POS_ID -> {
                        jajanBal += existingEntity.nominal
                        settingsDirty = true
                    }
                }
            }

            val targetSourceId = record.sumberPosId?.takeIf { DailyExpenseEngine.isBalanceSource(it) }
            when (targetSourceId) {
                AllocationEngine.BUFFER_POS_ID -> {
                    if (record.nominal > bufferBal) {
                        val shortage = record.nominal - bufferBal
                        return@withTransaction "Saldo Dana Penyangga tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(bufferBal)}, kurang ${AllocationEngine.formatRupiah(shortage)})."
                    }
                    bufferBal -= record.nominal
                    settingsDirty = true
                }
                AllocationEngine.JAJAN_POS_ID -> {
                    if (record.nominal > jajanBal) {
                        val shortage = record.nominal - jajanBal
                        return@withTransaction "Saldo Jajan tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(jajanBal)}, kurang ${AllocationEngine.formatRupiah(shortage)})."
                    }
                    jajanBal -= record.nominal
                    settingsDirty = true
                }
            }

            if (settingsDirty && currentSettings != null) {
                dao.upsertSettings(
                    currentSettings.copy(
                        bufferBalance = bufferBal,
                        jajanBalance = jajanBal
                    )
                )
            }

            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            dao.upsertDailyExpense(record.copy(sumberPosId = targetSourceId).toEntity())
            null
        }
    }

    suspend fun recordConfirmedAiExpenses(
        items: List<ConfirmedAiExpenseInput>
    ): ConfirmedAiExpenseOutcome {
        val validItems = items.filter { it.nama.trim().isNotEmpty() && it.nominal > 0L }
        if (validItems.isEmpty()) return ConfirmedAiExpenseOutcome(0, 0L)

        return database.withTransaction {
            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            dao.insertMissingExpenseTypes(
                DailyExpenseEngine.defaultExpenseTypes().map { it.toEntity() }
            )
            val currentTypes = dao.getExpenseTypesOnce().map { it.toDomain() }
                .ifEmpty { DailyExpenseEngine.defaultExpenseTypes() }
                .let { DailyExpenseEngine.ensureRequiredExpenseTypes(it) }
            val baseMillis = System.currentTimeMillis()
            var savedCount = 0
            var deductedTotal = 0L

            validItems.forEachIndexed { index, item ->
                val cleanName = item.nama.trim()
                val cleanDate = item.tanggalIso.ifBlank { AllocationEngine.todayIso() }
                val cleanNote = item.catatan.trim()
                val sourceId = item.cashSourcePosId?.takeIf { it.isNotBlank() }

                val deductedName = if (sourceId != null) {
                    deductBalanceAndRecordExpenseInTx(
                        posId = sourceId,
                        amount = item.nominal,
                        cleanDate = cleanDate,
                        dailyExpenseTitlePrefix = "Pengeluaran",
                        note = cleanNote,
                        customDailyTitle = cleanName
                    )
                } else {
                    null
                }

                if (deductedName != null) {
                    deductedTotal += item.nominal
                    savedCount++
                } else {
                    val resolvedType = DailyExpenseEngine.resolveExpenseType(
                        typeKey = item.jenisKey.ifBlank { item.jenis.key },
                        expenseTypes = currentTypes
                    ).let { opt ->
                        if (opt.isSystemPos) {
                            DailyExpenseEngine.resolveExpenseType(DailyExpenseEngine.TYPE_PRIBADI_KEY, currentTypes)
                        } else {
                            opt
                        }
                    }
                    dao.upsertDailyExpense(
                        DailyExpenseRecord(
                            id = "dexp-${UUID.randomUUID()}",
                            tanggal = cleanDate,
                            waktuDicatat = baseMillis + index,
                            nama = cleanName,
                            nominal = item.nominal,
                            kategoriId = item.kategoriId.ifBlank { DailyExpenseEngine.CAT_LAINNYA_ID },
                            jenis = resolvedType.legacyType,
                            catatan = cleanNote,
                            sumberPosId = null,
                            linkedPosExpenseId = null,
                            jenisKey = resolvedType.key
                        ).toEntity()
                    )
                    savedCount++
                }
            }

            ConfirmedAiExpenseOutcome(
                savedCount = savedCount,
                deductedTotal = deductedTotal
            )
        }
    }

    /**
     * Menghapus satu catatan pengeluaran harian.
     * - Catatan otomatis berjenis POS tidak mengubah saldo pos.
     * - Catatan manual yang memotong Dana Penyangga atau Jajan otomatis mengembalikan saldonya.
     * Mengembalikan nama sumber dana yang dikembalikan jika ada.
     */
    suspend fun deleteDailyExpense(expenseId: String): String? {
        return database.withTransaction {
            val existing = dao.getDailyExpenseById(expenseId) ?: return@withTransaction null
            dao.deleteDailyExpenseById(expenseId)
            if (existing.jenis != DailyExpenseType.POS.key && existing.linkedPosExpenseId == null) {
                val settings = dao.getSettingsOnce()
                when (existing.sumberPosId) {
                    AllocationEngine.BUFFER_POS_ID -> {
                        if (settings != null) {
                            dao.upsertSettings(
                                settings.copy(bufferBalance = settings.bufferBalance + existing.nominal)
                            )
                        }
                        return@withTransaction "Dana Penyangga"
                    }
                    AllocationEngine.JAJAN_POS_ID -> {
                        if (settings != null) {
                            dao.upsertSettings(
                                settings.copy(jajanBalance = settings.jajanBalance + existing.nominal)
                            )
                        }
                        return@withTransaction "Jajan"
                    }
                }
            }
            null
        }
    }

    suspend fun addExpenseCategory(category: ExpenseCategory) {
        database.withTransaction {
            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            dao.upsertExpenseCategory(category.toEntity())
        }
    }

    suspend fun renameExpenseCategory(categoryId: String, newName: String) {
        database.withTransaction {
            val existing = dao.getExpenseCategoriesOnce().find { it.id == categoryId } ?: return@withTransaction
            if (existing.isSystemPos || existing.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID) {
                return@withTransaction
            }
            dao.upsertExpenseCategory(existing.copy(nama = newName.trim()))
        }
    }

    suspend fun updateCategoryLimit(
        categoryId: String,
        limitAmount: Long?,
        limitPeriod: CategoryLimitPeriod
    ) {
        database.withTransaction {
            val existing = dao.getExpenseCategoriesOnce().find { it.id == categoryId } ?: return@withTransaction
            if (existing.isSystemPos || existing.id == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID) {
                return@withTransaction
            }
            val cleanPeriod = if (limitAmount == null || limitAmount <= 0L) {
                CategoryLimitPeriod.NONE
            } else {
                limitPeriod
            }
            val cleanAmount = if (cleanPeriod == CategoryLimitPeriod.NONE) null else limitAmount
            dao.upsertExpenseCategory(
                existing.copy(
                    limitAmount = cleanAmount,
                    limitPeriod = cleanPeriod.key
                )
            )
        }
    }

    suspend fun deleteExpenseCategoryAndReassign(
        categoryId: String,
        targetCategoryId: String
    ) {
        if (categoryId == DailyExpenseEngine.CAT_LAINNYA_ID ||
            categoryId == DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID
        ) {
            return
        }
        database.withTransaction {
            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            val safeTarget = targetCategoryId.takeIf { it != categoryId }
                ?: DailyExpenseEngine.CAT_LAINNYA_ID
            dao.reassignDailyExpenseCategory(
                oldCategoryId = categoryId,
                targetCategoryId = safeTarget
            )
            dao.deleteExpenseCategoryById(categoryId)
        }
    }

    suspend fun saveExpenseType(option: ExpenseTypeOption) {
        if (option.isSystemPos || option.key == DailyExpenseEngine.TYPE_POS_KEY) return
        database.withTransaction {
            dao.insertMissingExpenseTypes(
                DailyExpenseEngine.defaultExpenseTypes().map { it.toEntity() }
            )
            val current = dao.getExpenseTypesOnce().map { it.toDomain() }
            val existing = current.find { it.key == option.key }
            val sanitized = when {
                option.key == DailyExpenseEngine.TYPE_PRIBADI_KEY -> ExpenseTypeOption(
                    key = DailyExpenseEngine.TYPE_PRIBADI_KEY,
                    label = option.label.trim().take(30).ifEmpty { "Pribadi" },
                    role = ExpenseTypeRole.PERSONAL,
                    isDefault = true,
                    isSystemPos = false,
                    sortOrder = existing?.sortOrder ?: 0
                )
                option.key == DailyExpenseEngine.TYPE_JUALAN_KEY -> ExpenseTypeOption(
                    key = DailyExpenseEngine.TYPE_JUALAN_KEY,
                    label = option.label.trim().take(30).ifEmpty { "Jualan" },
                    role = ExpenseTypeRole.BUSINESS,
                    isDefault = true,
                    isSystemPos = false,
                    sortOrder = existing?.sortOrder ?: 1
                )
                else -> {
                    val safeRole = if (option.role == ExpenseTypeRole.SYSTEM_POS) {
                        ExpenseTypeRole.PERSONAL
                    } else {
                        option.role
                    }
                    val nextOrder = existing?.sortOrder ?: ((current.filter { !it.isSystemPos }.maxOfOrNull { it.sortOrder } ?: 1) + 1)
                    ExpenseTypeOption(
                        key = option.key,
                        label = option.label.trim().take(30),
                        role = safeRole,
                        isDefault = false,
                        isSystemPos = false,
                        sortOrder = nextOrder
                    )
                }
            }
            dao.upsertExpenseType(sanitized.toEntity())
        }
    }

    suspend fun deleteExpenseTypeAndReassign(
        typeKey: String,
        targetTypeKey: String = DailyExpenseEngine.TYPE_PRIBADI_KEY
    ) {
        if (typeKey == DailyExpenseEngine.TYPE_PRIBADI_KEY ||
            typeKey == DailyExpenseEngine.TYPE_JUALAN_KEY ||
            typeKey == DailyExpenseEngine.TYPE_POS_KEY
        ) {
            return
        }
        database.withTransaction {
            dao.insertMissingExpenseTypes(
                DailyExpenseEngine.defaultExpenseTypes().map { it.toEntity() }
            )
            val safeTarget = targetTypeKey
                .takeIf { it != typeKey && it != DailyExpenseEngine.TYPE_POS_KEY }
                ?: DailyExpenseEngine.TYPE_PRIBADI_KEY
            dao.reassignDailyExpenseType(oldTypeKey = typeKey, targetTypeKey = safeTarget)
            dao.reassignRecurringTemplateExpenseType(oldTypeKey = typeKey, targetTypeKey = safeTarget)
            dao.deleteExpenseTypeByKey(typeKey)
        }
    }

    suspend fun updateHistoryEntry(entryId: String, newDateIso: String, newIncome: Long) {
        database.withTransaction {
            val current = loadCurrentSnapshot()
            val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
            val existingEntry = current.history.find { it.id == entryId } ?: return@withTransaction
            val oldDateIso = existingEntry.dateIso

            if (oldDateIso == newDateIso) {
                val updatedForDate = current.history
                    .filter { it.dateIso == oldDateIso }
                    .map { if (it.id == entryId) it.copy(income = newIncome) else it }
                val (updatedSnap, mappedEntries) = AllocationEngine.recalculateDateAllocation(
                    snapshot = current,
                    dateIso = oldDateIso,
                    updatedEntriesForDate = updatedForDate
                )
                dao.upsertSettings(updatedSnap.toSettingsEntity(lastCheck))
                dao.upsertPositions(updatedSnap.positions.map { it.toEntity() })
                if (mappedEntries.isNotEmpty()) {
                    dao.upsertHistoryEntries(mappedEntries.map { it.toEntity() })
                }
            } else {
                val remainingOldDate = current.history.filter { it.dateIso == oldDateIso && it.id != entryId }
                val (snapAfterOld, mappedOldEntries) = AllocationEngine.recalculateDateAllocation(
                    snapshot = current,
                    dateIso = oldDateIso,
                    updatedEntriesForDate = remainingOldDate
                )
                val existingNewDate = current.history.filter { it.dateIso == newDateIso }
                val movedEntry = existingEntry.copy(dateIso = newDateIso, income = newIncome)
                val snapForNewDate = snapAfterOld.copy(
                    history = current.history.filter { it.id != entryId }
                )
                val (snapAfterNew, mappedNewEntries) = AllocationEngine.recalculateDateAllocation(
                    snapshot = snapForNewDate,
                    dateIso = newDateIso,
                    updatedEntriesForDate = existingNewDate + movedEntry
                )
                dao.upsertSettings(snapAfterNew.toSettingsEntity(lastCheck))
                dao.upsertPositions(snapAfterNew.positions.map { it.toEntity() })
                val allUpdated = mappedOldEntries + mappedNewEntries
                if (allUpdated.isNotEmpty()) {
                    dao.upsertHistoryEntries(allUpdated.map { it.toEntity() })
                }
            }
        }
    }

    suspend fun deleteHistoryEntry(entryId: String) {
        database.withTransaction {
            val current = loadCurrentSnapshot()
            val lastCheck = dao.getSettingsOnce()?.lastReminderCheckMillis ?: 0L
            val existingEntry = current.history.find { it.id == entryId } ?: return@withTransaction
            val dateIso = existingEntry.dateIso
            val remainingForDate = current.history.filter { it.dateIso == dateIso && it.id != entryId }

            val (updatedSnap, mappedEntries) = AllocationEngine.recalculateDateAllocation(
                snapshot = current,
                dateIso = dateIso,
                updatedEntriesForDate = remainingForDate
            )

            dao.upsertSettings(updatedSnap.toSettingsEntity(lastCheck))
            dao.upsertPositions(updatedSnap.positions.map { it.toEntity() })
            dao.deleteHistoryEntryById(entryId)
            if (mappedEntries.isNotEmpty()) {
                dao.upsertHistoryEntries(mappedEntries.map { it.toEntity() })
            }
        }
    }

    suspend fun savePosition(
        editId: String?,
        name: String,
        percent: Double,
        priority: Int,
        goalBalance: Long? = null
    ) {
        val cleanGoal = goalBalance?.takeIf { it > 0L }
        database.withTransaction {
            val positions = dao.getPositionsOnce()
            if (editId != null) {
                val existing = positions.find { it.id == editId }
                if (existing != null) {
                    dao.upsertPosition(
                        existing.copy(
                            name = name.trim(),
                            percent = percent,
                            priority = priority,
                            goalBalance = cleanGoal
                        )
                    )
                }
            } else {
                val newId = "pos-${UUID.randomUUID()}"
                dao.upsertPosition(
                    PositionEntity(
                        id = newId,
                        name = name.trim(),
                        percent = percent,
                        priority = priority,
                        balance = 0L,
                        shortfall = 0L,
                        goalBalance = cleanGoal
                    )
                )
            }
        }
    }

    suspend fun updatePositionGoal(posId: String, goalBalance: Long?) {
        val cleanGoal = goalBalance?.takeIf { it > 0L }
        database.withTransaction {
            val existing = dao.getPositionsOnce().find { it.id == posId } ?: return@withTransaction
            dao.upsertPosition(existing.copy(goalBalance = cleanGoal))
        }
    }

    suspend fun deletePosition(posId: String) {
        database.withTransaction {
            val positions = dao.getPositionsOnce()
            if (positions.size <= 1) return@withTransaction
            dao.deletePositionById(posId)
        }
    }

    suspend fun updateGeneralSettings(totalTarget: Long, bufferRatio: Int) {
        database.withTransaction {
            val current = dao.getSettingsOnce()
                ?: AllocationEngine.createDefaultSnapshot().toSettingsEntity(0L)
            dao.upsertSettings(
                current.copy(
                    totalTarget = totalTarget,
                    bufferRatio = bufferRatio.coerceIn(0, 100)
                )
            )
        }
    }

    // ==================== REMINDER OPERATIONS (ISOLATED) ====================

    suspend fun saveReminder(item: ReminderItem) {
        database.withTransaction {
            dao.upsertReminder(item.toEntity())
        }
    }

    data class InitialDebtCashResult(
        val errorMessage: String? = null,
        val affectedTargetName: String? = null
    )

    suspend fun saveReminderWithInitialCash(
        item: ReminderItem,
        cashOption: DebtInitialCashOption = DebtInitialCashOption()
    ): InitialDebtCashResult {
        return database.withTransaction {
            val targetId = cashOption.targetPosId?.takeIf { it.isNotBlank() }
            if (!item.jenis.isDebtOrReceivable ||
                cashOption.mode == DebtInitialCashMode.RECORD_ONLY ||
                targetId == null ||
                item.nominalTotal <= 0L
            ) {
                dao.upsertReminder(item.toEntity())
                return@withTransaction InitialDebtCashResult()
            }

            var targetName: String? = null
            when {
                item.jenis == ReminderType.HUTANG_SAYA &&
                    cashOption.mode == DebtInitialCashMode.DEPOSIT_BALANCE -> {
                    targetName = depositToTargetInTx(targetId, item.nominalTotal)
                }
                item.jenis == ReminderType.PIUTANG &&
                    cashOption.mode == DebtInitialCashMode.DEDUCT_BALANCE -> {
                    val settings = dao.getSettingsOnce()
                    when (targetId) {
                        AllocationEngine.BUFFER_POS_ID -> {
                            val avail = settings?.bufferBalance ?: 0L
                            if (item.nominalTotal > avail) {
                                return@withTransaction InitialDebtCashResult(
                                    errorMessage = "Saldo Dana Penyangga tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(avail)})."
                                )
                            }
                            if (settings != null) {
                                dao.upsertSettings(settings.copy(bufferBalance = avail - item.nominalTotal))
                            }
                            targetName = "Dana Penyangga"
                        }
                        AllocationEngine.JAJAN_POS_ID -> {
                            val avail = settings?.jajanBalance ?: 0L
                            if (item.nominalTotal > avail) {
                                return@withTransaction InitialDebtCashResult(
                                    errorMessage = "Saldo Jajan tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(avail)})."
                                )
                            }
                            if (settings != null) {
                                dao.upsertSettings(settings.copy(jajanBalance = avail - item.nominalTotal))
                            }
                            targetName = "Jajan"
                        }
                        else -> {
                            val pos = dao.getPositionsOnce().find { it.id == targetId }
                            if (pos == null) {
                                return@withTransaction InitialDebtCashResult(errorMessage = "Pos tujuan tidak ditemukan.")
                            }
                            if (item.nominalTotal > pos.balance) {
                                return@withTransaction InitialDebtCashResult(
                                    errorMessage = "Saldo ${pos.name} tidak mencukupi (tersedia ${AllocationEngine.formatRupiah(pos.balance)})."
                                )
                            }
                            dao.upsertPosition(pos.copy(balance = pos.balance - item.nominalTotal))
                            targetName = pos.name
                        }
                    }
                }
            }

            dao.upsertReminder(item.toEntity())
            InitialDebtCashResult(errorMessage = null, affectedTargetName = targetName)
        }
    }

    suspend fun deleteReminder(reminderId: String) {
        database.withTransaction {
            dao.deleteReminderById(reminderId)
        }
    }

    /**
     * Toggles reminder status between BELUM and SELESAI.
     * If transitioning from BELUM -> SELESAI and the item has recurrence != SEKALI,
     * automatically creates the next scheduled reminder.
     * Returns the newly generated recurring item if created, or null.
     */
    suspend fun toggleReminderStatus(reminderId: String): ReminderItem? {
        return database.withTransaction {
            val entity = dao.getReminderById(reminderId) ?: return@withTransaction null
            val current = entity.toDomain()
            if (current.status == ReminderStatus.BELUM) {
                val completed = current.copy(status = ReminderStatus.SELESAI)
                dao.upsertReminder(completed.toEntity())
                val nextItem = ReminderEngine.createNextRecurringReminder(completed)
                if (nextItem != null) {
                    dao.upsertReminder(nextItem.toEntity())
                }
                nextItem
            } else {
                dao.upsertReminder(current.copy(status = ReminderStatus.BELUM).toEntity())
                null
            }
        }
    }

    /**
     * Records an installment payment for HUTANG_SAYA or PIUTANG.
     * If remaining amount becomes 0, automatically marks status as SELESAI and
     * generates the next recurring item if applicable.
     * Also optionally links the payment to Pos/Penyangga/Jajan balances or daily income allocation.
     */
    suspend fun recordInstallmentPayment(
        reminderId: String,
        amount: Long,
        dateIso: String,
        cashOption: DebtPaymentCashOption = DebtPaymentCashOption(),
        paymentNote: String = ""
    ): InstallmentPaymentOutcome? {
        if (amount <= 0L) return null
        val cleanDate = dateIso.ifBlank { AllocationEngine.todayIso() }
        return database.withTransaction {
            val entity = dao.getReminderById(reminderId) ?: return@withTransaction null
            val current = entity.toDomain()
            val wasIncomplete = current.status == ReminderStatus.BELUM

            var appliedMode = DebtPaymentCashMode.RECORD_ONLY
            var targetPosName: String? = null
            var allocationResult: AllocationResult? = null

            when {
                current.jenis == ReminderType.HUTANG_SAYA &&
                    cashOption.mode == DebtPaymentCashMode.DEDUCT_POS &&
                    !cashOption.targetPosId.isNullOrBlank() -> {
                    val personOrTitle = current.namaOrang.ifBlank { current.judul }
                    val expenseNote = buildString {
                        append(current.judul)
                        if (current.namaOrang.isNotBlank()) append(" (${current.namaOrang})")
                        if (paymentNote.isNotBlank()) append(" • ${paymentNote.trim()}")
                    }
                    val deductedName = deductBalanceAndRecordExpenseInTx(
                        posId = cashOption.targetPosId,
                        amount = amount,
                        cleanDate = cleanDate,
                        dailyExpenseTitlePrefix = "Bayar Hutang",
                        note = expenseNote,
                        customDailyTitle = "Bayar Hutang: $personOrTitle"
                    )
                    if (deductedName != null) {
                        appliedMode = DebtPaymentCashMode.DEDUCT_POS
                        targetPosName = deductedName
                    }
                }
                current.jenis == ReminderType.PIUTANG &&
                    cashOption.mode == DebtPaymentCashMode.ALLOCATE_INCOME -> {
                    allocationResult = recordIncomeInTx(cleanDate, amount)
                    appliedMode = DebtPaymentCashMode.ALLOCATE_INCOME
                }
                current.jenis == ReminderType.PIUTANG &&
                    cashOption.mode == DebtPaymentCashMode.DEPOSIT_POS &&
                    !cashOption.targetPosId.isNullOrBlank() -> {
                    val depositedName = depositToTargetInTx(cashOption.targetPosId, amount)
                    if (depositedName != null) {
                        appliedMode = DebtPaymentCashMode.DEPOSIT_POS
                        targetPosName = depositedName
                    }
                }
            }

            val resolvedSourceLabel = when (appliedMode) {
                DebtPaymentCashMode.DEDUCT_POS -> "Dari ${targetPosName ?: "Pos"}"
                DebtPaymentCashMode.ALLOCATE_INCOME -> "Bagi Pendapatan"
                DebtPaymentCashMode.DEPOSIT_POS -> "Masuk ke ${targetPosName ?: "Saldo"}"
                DebtPaymentCashMode.RECORD_ONLY -> "Catat Saja"
            }

            val updated = ReminderEngine.applyInstallmentPayment(
                reminder = current,
                paymentAmount = amount,
                paymentDateIso = cleanDate,
                note = paymentNote,
                sourceLabel = resolvedSourceLabel
            )
            dao.upsertReminder(updated.toEntity())

            var nextRecurring: ReminderItem? = null
            if (wasIncomplete && updated.status == ReminderStatus.SELESAI) {
                nextRecurring = ReminderEngine.createNextRecurringReminder(updated)
                if (nextRecurring != null) {
                    dao.upsertReminder(nextRecurring.toEntity())
                }
            }

            InstallmentPaymentOutcome(
                updatedReminder = updated,
                nextRecurringReminder = nextRecurring,
                cashMode = appliedMode,
                targetPosName = targetPosName,
                allocationResult = allocationResult
            )
        }
    }

    suspend fun importFullBackup(backup: FullBackupData) {
        database.withTransaction {
            val reconciledSnapshot = AllocationEngine.reconcileLegacyMultiEntryDatesIfNeeded(backup.snapshot)
                ?: backup.snapshot
            saveBackupInternal(backup.copy(snapshot = reconciledSnapshot))
        }
    }

    suspend fun upsertDailyNote(note: DailyNote) {
        dao.upsertDailyNote(note.toEntity())
    }

    suspend fun toggleDailyNotePin(noteId: String): Boolean? {
        val existing = dao.getDailyNoteById(noteId) ?: return null
        val updated = existing.copy(
            isPinned = !existing.isPinned,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertDailyNote(updated)
        return updated.isPinned
    }

    suspend fun toggleDailyNoteChecklistItem(noteId: String, itemId: String) {
        val existing = dao.getDailyNoteById(noteId)?.toDomain() ?: return
        val updatedItems = DailyNoteEngine.toggleChecklistItem(existing.checklistItems, itemId)
        dao.upsertDailyNote(
            existing.copy(
                checklistItems = updatedItems,
                updatedAtMillis = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteDailyNote(noteId: String) {
        dao.deleteDailyNoteById(noteId)
    }

    suspend fun upsertRecurringTemplate(template: RecurringTemplate) {
        dao.upsertRecurringTemplate(template.toEntity())
    }

    suspend fun markRecurringTemplateUsed(templateId: String, dateIso: String) {
        val existing = dao.getRecurringTemplateById(templateId) ?: return
        dao.upsertRecurringTemplate(
            existing.copy(
                lastUsedDateIso = dateIso,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteRecurringTemplate(templateId: String) {
        dao.deleteRecurringTemplateById(templateId)
    }

    suspend fun saveDailyCashClose(record: DailyCashCloseRecord) {
        dao.upsertDailyCashClose(record.toEntity())
    }

    suspend fun deleteDailyCashClose(dateIso: String) {
        dao.deleteDailyCashCloseByDate(dateIso)
    }

    suspend fun resetToDefault() {
        database.withTransaction {
            saveBackupInternal(
                FullBackupData(
                    snapshot = AllocationEngine.createDefaultSnapshot(),
                    reminders = emptyList(),
                    lastReminderCheckMillis = System.currentTimeMillis(),
                    dailyExpenses = emptyList(),
                    expenseCategories = DailyExpenseEngine.defaultCategories(),
                    dailyNotes = emptyList(),
                    recurringTemplates = emptyList(),
                    dailyCashCloses = emptyList(),
                    expenseTypes = DailyExpenseEngine.defaultExpenseTypes()
                )
            )
        }
    }

    suspend fun getSnapshotOnce(): AppDataSnapshot = loadCurrentSnapshot()

    suspend fun loadFullDataOnce(): FullBackupData {
        val snapshot = loadCurrentSnapshot()
        val rawTypes = dao.getExpenseTypesOnce().map { it.toDomain() }
        val expenseTypes = if (rawTypes.isEmpty()) {
            DailyExpenseEngine.defaultExpenseTypes()
        } else {
            DailyExpenseEngine.ensureRequiredExpenseTypes(rawTypes)
        }
        val rawCategories = dao.getExpenseCategoriesOnce().map { it.toDomain() }
        val categories = if (rawCategories.isEmpty()) {
            DailyExpenseEngine.defaultCategories()
        } else {
            DailyExpenseEngine.ensureRequiredCategories(rawCategories)
        }
        val settings = dao.getSettingsOnce()
        return FullBackupData(
            snapshot = snapshot,
            reminders = dao.getRemindersOnce().map { it.toDomain() },
            lastReminderCheckMillis = settings?.lastReminderCheckMillis ?: 0L,
            dailyExpenses = dao.getDailyExpensesOnce().map { it.toDomain(expenseTypes) },
            expenseCategories = categories,
            dailyNotes = dao.getDailyNotesOnce().map { it.toDomain() },
            recurringTemplates = dao.getRecurringTemplatesOnce().map { it.toDomain(expenseTypes) },
            dailyCashCloses = dao.getDailyCashClosesOnce().map { it.toDomain() },
            balanceTransfers = dao.getBalanceTransfersOnce().map { it.toDomain() },
            expenseTypes = expenseTypes
        )
    }

    private suspend fun loadCurrentSnapshot(): AppDataSnapshot {
        val settings = dao.getSettingsOnce()
        if (settings == null) {
            val defaults = AllocationEngine.createDefaultSnapshot()
            saveBackupInternal(
                FullBackupData(
                    snapshot = defaults,
                    reminders = emptyList(),
                    lastReminderCheckMillis = 0L,
                    dailyExpenses = emptyList(),
                    expenseCategories = DailyExpenseEngine.defaultCategories(),
                    dailyNotes = emptyList(),
                    recurringTemplates = emptyList(),
                    dailyCashCloses = emptyList(),
                    expenseTypes = DailyExpenseEngine.defaultExpenseTypes()
                )
            )
            return defaults
        }
        return AppDataSnapshot(
            totalTarget = settings.totalTarget,
            bufferRatio = settings.bufferRatio,
            bufferBalance = settings.bufferBalance,
            jajanBalance = settings.jajanBalance,
            positions = dao.getPositionsOnce().map { it.toDomain() },
            history = dao.getHistoryOnce().mapNotNull { it.toDomainOrNull() },
            expenses = dao.getExpensesOnce().map { it.toDomain() }
        )
    }

    private suspend fun saveBackupInternal(backup: FullBackupData) {
        val ensuredCategories = DailyExpenseEngine.ensureRequiredCategories(backup.expenseCategories)
        val ensuredTypes = DailyExpenseEngine.ensureRequiredExpenseTypes(backup.expenseTypes)
        dao.replaceAllData(
            settings = backup.snapshot.toSettingsEntity(backup.lastReminderCheckMillis),
            positions = backup.snapshot.positions.map { it.toEntity() },
            history = backup.snapshot.history.map { it.toEntity() },
            reminders = backup.reminders.map { it.toEntity() },
            expenses = backup.snapshot.expenses.map { it.toEntity() },
            expenseCategories = ensuredCategories.map { it.toEntity() },
            dailyExpenses = backup.dailyExpenses.map { it.toEntity() },
            dailyNotes = backup.dailyNotes.map { it.toEntity() },
            recurringTemplates = backup.recurringTemplates.map { it.toEntity() },
            dailyCashCloses = backup.dailyCashCloses.map { it.toEntity() },
            balanceTransfers = backup.balanceTransfers.map { it.toEntity() },
            expenseTypes = ensuredTypes.map { it.toEntity() }
        )
    }

    private fun AppDataSnapshot.toSettingsEntity(lastReminderCheckMillis: Long): AppSettingsEntity =
        AppSettingsEntity(
            id = 1,
            totalTarget = totalTarget,
            bufferRatio = bufferRatio,
            bufferBalance = bufferBalance,
            jajanBalance = jajanBalance,
            lastReminderCheckMillis = lastReminderCheckMillis
        )

    private fun BudgetPosition.toEntity(): PositionEntity =
        PositionEntity(
            id = id,
            name = name,
            percent = percent,
            priority = priority,
            balance = balance,
            shortfall = shortfall,
            goalBalance = goalBalance?.takeIf { it > 0L }
        )

    private fun PositionEntity.toDomain(): BudgetPosition =
        BudgetPosition(
            id = id,
            name = name,
            percent = percent,
            priority = priority,
            balance = balance,
            shortfall = shortfall,
            goalBalance = goalBalance?.takeIf { it > 0L }
        )

    private fun DailyHistoryEntry.toEntity(): HistoryEntryEntity =
        HistoryEntryEntity(
            id = id,
            dateIso = dateIso,
            income = income,
            resultJson = AllocationEngine.allocationResultToJson(result),
            createdAtMillis = createdAtMillis
        )

    private fun HistoryEntryEntity.toDomainOrNull(): DailyHistoryEntry? =
        try {
            DailyHistoryEntry(
                id = id,
                dateIso = dateIso,
                income = income,
                result = AllocationEngine.allocationResultFromJson(resultJson),
                createdAtMillis = createdAtMillis
            )
        } catch (_: Exception) {
            null
        }

    private fun ReminderItem.toEntity(): ReminderEntity =
        ReminderEntity(
            id = id,
            jenis = jenis.key,
            judul = judul,
            catatan = catatan,
            tanggalJatuhTempo = tanggalJatuhTempo,
            jam = jam,
            prioritas = prioritas.key,
            status = status.key,
            pengulangan = pengulangan.key,
            daftarPengingatJson = ReminderEngine.reminderOffsetsToJson(daftarPengingat),
            namaOrang = namaOrang,
            nominalTotal = nominalTotal,
            riwayatPembayaranJson = ReminderEngine.paymentsToJson(riwayatPembayaran),
            createdAtMillis = createdAtMillis
        )

    private fun ReminderEntity.toDomain(): ReminderItem {
        val type = ReminderType.fromKey(jenis)
        val offsets = ReminderEngine.reminderOffsetsFromJson(daftarPengingatJson)
        return ReminderItem(
            id = id,
            jenis = type,
            judul = judul,
            catatan = catatan,
            tanggalJatuhTempo = tanggalJatuhTempo,
            jam = jam,
            prioritas = ReminderPriority.fromKey(prioritas),
            status = ReminderStatus.fromKey(status),
            pengulangan = ReminderRecurrence.fromKey(pengulangan),
            daftarPengingat = offsets,
            namaOrang = namaOrang,
            nominalTotal = nominalTotal,
            riwayatPembayaran = ReminderEngine.paymentsFromJson(riwayatPembayaranJson),
            createdAtMillis = createdAtMillis
        )
    }

    private fun ExpenseEntry.toEntity(): ExpenseEntity =
        ExpenseEntity(
            id = id,
            posId = posId,
            posName = posName,
            priority = priority,
            dateIso = dateIso,
            amount = amount,
            note = note,
            createdAtMillis = createdAtMillis
        )

    private fun ExpenseEntity.toDomain(): ExpenseEntry =
        ExpenseEntry(
            id = id,
            posId = posId,
            posName = posName,
            priority = priority,
            dateIso = dateIso,
            amount = amount,
            note = note,
            createdAtMillis = createdAtMillis
        )

    private fun ExpenseCategory.toEntity(): ExpenseCategoryEntity =
        ExpenseCategoryEntity(
            id = id,
            nama = nama,
            bawaan = bawaan,
            isSystemPos = isSystemPos,
            limitAmount = if (hasActiveLimit) limitAmount else null,
            limitPeriod = if (hasActiveLimit) limitPeriod.key else CategoryLimitPeriod.NONE.key
        )

    private fun ExpenseCategoryEntity.toDomain(): ExpenseCategory {
        val parsedPeriod = if (isSystemPos) {
            CategoryLimitPeriod.NONE
        } else {
            CategoryLimitPeriod.fromKey(limitPeriod)
        }
        val validLimit = limitAmount?.takeIf { it > 0L && parsedPeriod != CategoryLimitPeriod.NONE }
        return ExpenseCategory(
            id = id,
            nama = nama,
            bawaan = bawaan,
            isSystemPos = isSystemPos,
            limitAmount = validLimit,
            limitPeriod = if (validLimit == null) CategoryLimitPeriod.NONE else parsedPeriod
        )
    }

    private fun ExpenseTypeOption.toEntity(): ExpenseTypeEntity =
        ExpenseTypeEntity(
            key = key,
            label = label,
            roleKey = role.key,
            isDefault = isDefault,
            isSystemPos = isSystemPos,
            sortOrder = sortOrder
        )

    private fun ExpenseTypeEntity.toDomain(): ExpenseTypeOption =
        ExpenseTypeOption(
            key = key,
            label = label,
            role = ExpenseTypeRole.fromKey(roleKey),
            isDefault = isDefault,
            isSystemPos = isSystemPos,
            sortOrder = sortOrder
        )

    private fun DailyExpenseRecord.toEntity(): DailyExpenseEntity =
        DailyExpenseEntity(
            id = id,
            tanggal = tanggal,
            waktuDicatat = waktuDicatat,
            nama = nama,
            nominal = nominal,
            kategoriId = kategoriId,
            jenis = effectiveTypeKey,
            catatan = catatan,
            sumberPosId = sumberPosId,
            linkedPosExpenseId = linkedPosExpenseId
        )

    private fun DailyExpenseEntity.toDomain(
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): DailyExpenseRecord {
        val resolved = DailyExpenseEngine.resolveExpenseType(jenis, expenseTypes)
        return DailyExpenseRecord(
            id = id,
            tanggal = tanggal,
            waktuDicatat = waktuDicatat,
            nama = nama,
            nominal = nominal,
            kategoriId = kategoriId,
            jenis = resolved.legacyType,
            catatan = catatan,
            sumberPosId = sumberPosId,
            linkedPosExpenseId = linkedPosExpenseId,
            jenisKey = resolved.key
        )
    }

    private fun DailyNote.toEntity(): DailyNoteEntity =
        DailyNoteEntity(
            id = id,
            title = title,
            content = content,
            noteDateIso = noteDateIso,
            categoryKey = category.key,
            checklistJson = DailyNoteEngine.checklistToJson(checklistItems),
            isPinned = isPinned,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )

    private fun DailyNoteEntity.toDomain(): DailyNote =
        DailyNote(
            id = id,
            title = title,
            content = content,
            noteDateIso = noteDateIso,
            category = NoteCategory.fromKey(categoryKey),
            checklistItems = DailyNoteEngine.checklistFromJson(checklistJson),
            isPinned = isPinned,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )

    private fun RecurringTemplate.toEntity(): RecurringTemplateEntity =
        RecurringTemplateEntity(
            id = id,
            name = name,
            defaultAmount = defaultAmount,
            flowTypeKey = flowType.key,
            expenseTypeKey = effectiveExpenseTypeKey,
            kategoriId = kategoriId,
            frequencyKey = frequency.key,
            note = note,
            lastUsedDateIso = lastUsedDateIso,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )

    private fun RecurringTemplateEntity.toDomain(
        expenseTypes: List<ExpenseTypeOption> = DailyExpenseEngine.defaultExpenseTypes()
    ): RecurringTemplate {
        val resolved = DailyExpenseEngine.resolveExpenseType(expenseTypeKey, expenseTypes).let { opt ->
            if (opt.isSystemPos) {
                DailyExpenseEngine.resolveExpenseType(DailyExpenseEngine.TYPE_PRIBADI_KEY, expenseTypes)
            } else {
                opt
            }
        }
        return RecurringTemplate(
            id = id,
            name = name,
            defaultAmount = defaultAmount,
            flowType = RecurringFlowType.fromKey(flowTypeKey),
            expenseType = resolved.legacyType,
            kategoriId = kategoriId,
            frequency = RecurringFrequency.fromKey(frequencyKey),
            note = note,
            lastUsedDateIso = lastUsedDateIso,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
            expenseTypeKey = resolved.key
        )
    }

    private fun DailyCashCloseRecord.toEntity(): DailyCashCloseEntity =
        DailyCashCloseEntity(
            dateIso = dateIso,
            openingCash = openingCash,
            recordedIncome = recordedIncome,
            recordedExpense = recordedExpense,
            expectedCash = expectedCash,
            actualCash = actualCash,
            discrepancy = discrepancy,
            note = note,
            closedAtMillis = closedAtMillis
        )

    private fun DailyCashCloseEntity.toDomain(): DailyCashCloseRecord =
        DailyCashCloseRecord(
            dateIso = dateIso,
            openingCash = openingCash,
            recordedIncome = recordedIncome,
            recordedExpense = recordedExpense,
            expectedCash = expectedCash,
            actualCash = actualCash,
            discrepancy = discrepancy,
            note = note,
            closedAtMillis = closedAtMillis
        )

    private fun BalanceTransferRecord.toEntity(): BalanceTransferEntity =
        BalanceTransferEntity(
            id = id,
            dateIso = dateIso,
            fromId = fromId,
            fromName = fromName,
            toId = toId,
            toName = toName,
            amount = amount,
            shortfallCovered = shortfallCovered,
            note = note,
            createdAtMillis = createdAtMillis
        )

    private fun BalanceTransferEntity.toDomain(): BalanceTransferRecord =
        BalanceTransferRecord(
            id = id,
            dateIso = dateIso,
            fromId = fromId,
            fromName = fromName,
            toId = toId,
            toName = toName,
            amount = amount,
            shortfallCovered = shortfallCovered,
            note = note,
            createdAtMillis = createdAtMillis
        )
}
