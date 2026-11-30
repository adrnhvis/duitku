package com.example.data.repository

import androidx.room.withTransaction
import com.example.ai.FinancialAdviceDataContext
import com.example.ai.FinancialAdvicePromptBuilder
import com.example.data.local.AppDao
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettingsEntity
import com.example.data.local.DailyExpenseEntity
import com.example.data.local.ExpenseCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.HistoryEntryEntity
import com.example.data.local.PositionEntity
import com.example.data.local.ReminderEntity
import com.example.domain.AllocationEngine
import com.example.domain.DailyExpenseEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.AllocationResult
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import com.example.domain.model.CoverFromBufferOutcome
import com.example.domain.model.DailyExpenseRecord
import com.example.domain.model.DailyExpenseType
import com.example.domain.model.DailyHistoryEntry
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.FullBackupData
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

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

    val dailyExpensesFlow: Flow<List<DailyExpenseRecord>> = dao.observeDailyExpenses().map { list ->
        list.map { it.toDomain() }
    }

    val expenseCategoriesFlow: Flow<List<ExpenseCategory>> = dao.observeExpenseCategories().map { list ->
        if (list.isEmpty()) {
            DailyExpenseEngine.defaultCategories()
        } else {
            DailyExpenseEngine.ensureRequiredCategories(list.map { it.toDomain() })
        }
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
                        expenseCategories = DailyExpenseEngine.defaultCategories()
                    )
                )
            } else {
                dao.insertMissingExpenseCategories(
                    DailyExpenseEngine.defaultCategories().map { it.toEntity() }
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

    suspend fun updateLastReminderCheckMillis(millis: Long) {
        dao.updateLastReminderCheckMillis(millis)
    }

    suspend fun loadFinancialAdviceContext(): FinancialAdviceDataContext {
        val snapshot = loadCurrentSnapshot()
        return FinancialAdvicePromptBuilder.buildContextFromRoomSnapshot(snapshot)
    }

    suspend fun recordIncome(dateIso: String, income: Long): AllocationResult {
        return database.withTransaction {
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

            mappedEntries
                .maxWith(compareBy<DailyHistoryEntry> { it.createdAtMillis }.thenBy { it.id })
                .result
        }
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

    suspend fun spendFromTarget(
        posId: String,
        amount: Long,
        dateIso: String = AllocationEngine.todayIso(),
        note: String = ""
    ) {
        if (amount <= 0L) return
        database.withTransaction {
            val settings = dao.getSettingsOnce() ?: return@withTransaction
            val resolvedName: String
            val resolvedPriority: Int
            val actualSpent: Long

            when (posId) {
                AllocationEngine.BUFFER_POS_ID -> {
                    actualSpent = amount.coerceAtMost(settings.bufferBalance).coerceAtLeast(0L)
                    if (actualSpent <= 0L) return@withTransaction
                    resolvedName = "Dana Penyangga"
                    resolvedPriority = 998
                    dao.upsertSettings(settings.copy(bufferBalance = settings.bufferBalance - actualSpent))
                }
                AllocationEngine.JAJAN_POS_ID -> {
                    actualSpent = amount.coerceAtMost(settings.jajanBalance).coerceAtLeast(0L)
                    if (actualSpent <= 0L) return@withTransaction
                    resolvedName = "Jajan"
                    resolvedPriority = 999
                    dao.upsertSettings(settings.copy(jajanBalance = settings.jajanBalance - actualSpent))
                }
                else -> {
                    val positions = dao.getPositionsOnce()
                    val target = positions.find { it.id == posId } ?: return@withTransaction
                    actualSpent = amount.coerceAtMost(target.balance).coerceAtLeast(0L)
                    if (actualSpent <= 0L) return@withTransaction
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
                    dateIso = dateIso,
                    amount = actualSpent,
                    note = note.trim(),
                    createdAtMillis = nowMillis
                )
            )

            // Efek tambahan Catat Pemakaian: buat 1 catatan pengeluaran otomatis (tidak mengubah logika saldo)
            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            dao.upsertDailyExpense(
                DailyExpenseEntity(
                    id = "dexp-${UUID.randomUUID()}",
                    tanggal = AllocationEngine.todayIso(),
                    waktuDicatat = nowMillis,
                    nama = "Bayar: $resolvedName",
                    nominal = actualSpent,
                    kategoriId = DailyExpenseEngine.CAT_PEMBAYARAN_POS_ID,
                    jenis = DailyExpenseType.POS.key,
                    catatan = note.trim(),
                    sumberPosId = posId,
                    linkedPosExpenseId = posExpenseId
                )
            )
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

    // ==================== CATATAN PENGELUARAN HARIAN (MURNI CATATAN) ====================

    suspend fun saveDailyExpense(record: DailyExpenseRecord) {
        database.withTransaction {
            dao.insertMissingExpenseCategories(
                DailyExpenseEngine.defaultCategories().map { it.toEntity() }
            )
            dao.upsertDailyExpense(record.toEntity())
        }
    }

    /**
     * Menghapus satu catatan pengeluaran harian.
     * Murni menghapus catatan — TIDAK pernah mengubah saldo pos, Dana Penyangga, atau Jajan.
     */
    suspend fun deleteDailyExpense(expenseId: String) {
        database.withTransaction {
            dao.deleteDailyExpenseById(expenseId)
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

    suspend fun savePosition(editId: String?, name: String, percent: Double, priority: Int) {
        database.withTransaction {
            val positions = dao.getPositionsOnce()
            if (editId != null) {
                val existing = positions.find { it.id == editId }
                if (existing != null) {
                    dao.upsertPosition(
                        existing.copy(
                            name = name.trim(),
                            percent = percent,
                            priority = priority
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
                        shortfall = 0L
                    )
                )
            }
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
     */
    suspend fun recordInstallmentPayment(
        reminderId: String,
        amount: Long,
        dateIso: String
    ): Pair<ReminderItem, ReminderItem?>? {
        return database.withTransaction {
            val entity = dao.getReminderById(reminderId) ?: return@withTransaction null
            val current = entity.toDomain()
            val wasIncomplete = current.status == ReminderStatus.BELUM
            val updated = ReminderEngine.applyInstallmentPayment(current, amount, dateIso)
            dao.upsertReminder(updated.toEntity())

            var nextRecurring: ReminderItem? = null
            if (wasIncomplete && updated.status == ReminderStatus.SELESAI) {
                nextRecurring = ReminderEngine.createNextRecurringReminder(updated)
                if (nextRecurring != null) {
                    dao.upsertReminder(nextRecurring.toEntity())
                }
            }
            updated to nextRecurring
        }
    }

    suspend fun importFullBackup(backup: FullBackupData) {
        database.withTransaction {
            val reconciledSnapshot = AllocationEngine.reconcileLegacyMultiEntryDatesIfNeeded(backup.snapshot)
                ?: backup.snapshot
            saveBackupInternal(backup.copy(snapshot = reconciledSnapshot))
        }
    }

    suspend fun resetToDefault() {
        database.withTransaction {
            saveBackupInternal(
                FullBackupData(
                    snapshot = AllocationEngine.createDefaultSnapshot(),
                    reminders = emptyList(),
                    lastReminderCheckMillis = System.currentTimeMillis(),
                    dailyExpenses = emptyList(),
                    expenseCategories = DailyExpenseEngine.defaultCategories()
                )
            )
        }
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
                    expenseCategories = DailyExpenseEngine.defaultCategories()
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
        dao.replaceAllData(
            settings = backup.snapshot.toSettingsEntity(backup.lastReminderCheckMillis),
            positions = backup.snapshot.positions.map { it.toEntity() },
            history = backup.snapshot.history.map { it.toEntity() },
            reminders = backup.reminders.map { it.toEntity() },
            expenses = backup.snapshot.expenses.map { it.toEntity() },
            expenseCategories = ensuredCategories.map { it.toEntity() },
            dailyExpenses = backup.dailyExpenses.map { it.toEntity() }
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
            shortfall = shortfall
        )

    private fun PositionEntity.toDomain(): BudgetPosition =
        BudgetPosition(
            id = id,
            name = name,
            percent = percent,
            priority = priority,
            balance = balance,
            shortfall = shortfall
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
            isSystemPos = isSystemPos
        )

    private fun ExpenseCategoryEntity.toDomain(): ExpenseCategory =
        ExpenseCategory(
            id = id,
            nama = nama,
            bawaan = bawaan,
            isSystemPos = isSystemPos
        )

    private fun DailyExpenseRecord.toEntity(): DailyExpenseEntity =
        DailyExpenseEntity(
            id = id,
            tanggal = tanggal,
            waktuDicatat = waktuDicatat,
            nama = nama,
            nominal = nominal,
            kategoriId = kategoriId,
            jenis = jenis.key,
            catatan = catatan,
            sumberPosId = sumberPosId,
            linkedPosExpenseId = linkedPosExpenseId
        )

    private fun DailyExpenseEntity.toDomain(): DailyExpenseRecord =
        DailyExpenseRecord(
            id = id,
            tanggal = tanggal,
            waktuDicatat = waktuDicatat,
            nama = nama,
            nominal = nominal,
            kategoriId = kategoriId,
            jenis = DailyExpenseType.fromKey(jenis),
            catatan = catatan,
            sumberPosId = sumberPosId,
            linkedPosExpenseId = linkedPosExpenseId
        )
}
