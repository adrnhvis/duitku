package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettingsOnce(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AppSettingsEntity)

    @Query("UPDATE app_settings SET lastReminderCheckMillis = :millis WHERE id = 1")
    suspend fun updateLastReminderCheckMillis(millis: Long)

    @Query("SELECT * FROM budget_positions ORDER BY priority ASC")
    fun observePositions(): Flow<List<PositionEntity>>

    @Query("SELECT * FROM budget_positions ORDER BY priority ASC")
    suspend fun getPositionsOnce(): List<PositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPositions(positions: List<PositionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosition(position: PositionEntity)

    @Query("DELETE FROM budget_positions WHERE id = :posId")
    suspend fun deletePositionById(posId: String)

    @Query("DELETE FROM budget_positions")
    suspend fun deleteAllPositions()

    @Query("SELECT * FROM daily_history ORDER BY createdAtMillis DESC")
    fun observeHistory(): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM daily_history ORDER BY createdAtMillis DESC")
    suspend fun getHistoryOnce(): List<HistoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryEntry(entry: HistoryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryEntries(entries: List<HistoryEntryEntity>)

    @Query("DELETE FROM daily_history WHERE id = :entryId")
    suspend fun deleteHistoryEntryById(entryId: String)

    @Query("DELETE FROM daily_history")
    suspend fun deleteAllHistory()

    // ==================== EXPENSES ====================

    @Query("SELECT * FROM expenses ORDER BY createdAtMillis DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY createdAtMillis DESC")
    suspend fun getExpensesOnce(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :expenseId")
    suspend fun getExpenseById(expenseId: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenses(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: String)

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()

    // ==================== REMINDERS ====================

    @Query("SELECT * FROM reminders ORDER BY tanggalJatuhTempo ASC, jam ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders")
    suspend fun getRemindersOnce(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :reminderId")
    suspend fun getReminderById(reminderId: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminders(reminders: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE id = :reminderId")
    suspend fun deleteReminderById(reminderId: String)

    @Query("DELETE FROM reminders")
    suspend fun deleteAllReminders()

    // ==================== CATATAN PENGELUARAN HARIAN & KATEGORI ====================

    @Query("SELECT * FROM expense_categories ORDER BY isSystemPos ASC, bawaan DESC, nama ASC")
    fun observeExpenseCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories ORDER BY isSystemPos ASC, bawaan DESC, nama ASC")
    suspend fun getExpenseCategoriesOnce(): List<ExpenseCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseCategory(category: ExpenseCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseCategories(categories: List<ExpenseCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissingExpenseCategories(categories: List<ExpenseCategoryEntity>)

    @Query("DELETE FROM expense_categories WHERE id = :categoryId")
    suspend fun deleteExpenseCategoryById(categoryId: String)

    @Query("DELETE FROM expense_categories")
    suspend fun deleteAllExpenseCategories()

    // ==================== JENIS PENGELUARAN ====================

    @Query("SELECT * FROM expense_types ORDER BY isSystemPos ASC, sortOrder ASC, label ASC")
    fun observeExpenseTypes(): Flow<List<ExpenseTypeEntity>>

    @Query("SELECT * FROM expense_types ORDER BY isSystemPos ASC, sortOrder ASC, label ASC")
    suspend fun getExpenseTypesOnce(): List<ExpenseTypeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseType(type: ExpenseTypeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenseTypes(types: List<ExpenseTypeEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissingExpenseTypes(types: List<ExpenseTypeEntity>)

    @Query("DELETE FROM expense_types WHERE key = :typeKey")
    suspend fun deleteExpenseTypeByKey(typeKey: String)

    @Query("DELETE FROM expense_types")
    suspend fun deleteAllExpenseTypes()

    @Query("UPDATE daily_expense_notes SET jenis = :targetTypeKey WHERE jenis = :oldTypeKey")
    suspend fun reassignDailyExpenseType(oldTypeKey: String, targetTypeKey: String)

    @Query("UPDATE recurring_templates SET expenseTypeKey = :targetTypeKey WHERE expenseTypeKey = :oldTypeKey")
    suspend fun reassignRecurringTemplateExpenseType(oldTypeKey: String, targetTypeKey: String)

    @Query("SELECT * FROM daily_expense_notes ORDER BY tanggal DESC, waktuDicatat DESC")
    fun observeDailyExpenses(): Flow<List<DailyExpenseEntity>>

    @Query("SELECT * FROM daily_expense_notes ORDER BY tanggal DESC, waktuDicatat DESC")
    suspend fun getDailyExpensesOnce(): List<DailyExpenseEntity>

    @Query("SELECT * FROM daily_expense_notes WHERE id = :expenseId")
    suspend fun getDailyExpenseById(expenseId: String): DailyExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyExpense(expense: DailyExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyExpenses(expenses: List<DailyExpenseEntity>)

    @Query("DELETE FROM daily_expense_notes WHERE id = :expenseId")
    suspend fun deleteDailyExpenseById(expenseId: String)

    @Query("DELETE FROM daily_expense_notes WHERE linkedPosExpenseId = :posExpenseId")
    suspend fun deleteDailyExpenseByLinkedPosExpenseId(posExpenseId: String)

    @Query("UPDATE daily_expense_notes SET kategoriId = :targetCategoryId WHERE kategoriId = :oldCategoryId")
    suspend fun reassignDailyExpenseCategory(oldCategoryId: String, targetCategoryId: String)

    @Query("DELETE FROM daily_expense_notes")
    suspend fun deleteAllDailyExpenses()

    // ==================== CATATAN HARIAN (NOTEPAD) ====================

    @Query("SELECT * FROM daily_notes ORDER BY isPinned DESC, updatedAtMillis DESC, createdAtMillis DESC")
    fun observeDailyNotes(): Flow<List<DailyNoteEntity>>

    @Query("SELECT * FROM daily_notes ORDER BY isPinned DESC, updatedAtMillis DESC, createdAtMillis DESC")
    suspend fun getDailyNotesOnce(): List<DailyNoteEntity>

    @Query("SELECT * FROM daily_notes WHERE id = :noteId")
    suspend fun getDailyNoteById(noteId: String): DailyNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyNote(note: DailyNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyNotes(notes: List<DailyNoteEntity>)

    @Query("DELETE FROM daily_notes WHERE id = :noteId")
    suspend fun deleteDailyNoteById(noteId: String)

    @Query("DELETE FROM daily_notes")
    suspend fun deleteAllDailyNotes()

    // ==================== TEMPLATE RUTIN & TUTUP KAS HARIAN ====================

    @Query("SELECT * FROM recurring_templates ORDER BY updatedAtMillis DESC, name ASC")
    fun observeRecurringTemplates(): Flow<List<RecurringTemplateEntity>>

    @Query("SELECT * FROM recurring_templates ORDER BY updatedAtMillis DESC, name ASC")
    suspend fun getRecurringTemplatesOnce(): List<RecurringTemplateEntity>

    @Query("SELECT * FROM recurring_templates WHERE id = :templateId")
    suspend fun getRecurringTemplateById(templateId: String): RecurringTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringTemplate(template: RecurringTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringTemplates(templates: List<RecurringTemplateEntity>)

    @Query("DELETE FROM recurring_templates WHERE id = :templateId")
    suspend fun deleteRecurringTemplateById(templateId: String)

    @Query("DELETE FROM recurring_templates")
    suspend fun deleteAllRecurringTemplates()

    @Query("SELECT * FROM daily_cash_closes ORDER BY dateIso DESC")
    fun observeDailyCashCloses(): Flow<List<DailyCashCloseEntity>>

    @Query("SELECT * FROM daily_cash_closes ORDER BY dateIso DESC")
    suspend fun getDailyCashClosesOnce(): List<DailyCashCloseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyCashClose(record: DailyCashCloseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyCashCloses(records: List<DailyCashCloseEntity>)

    @Query("DELETE FROM daily_cash_closes WHERE dateIso = :dateIso")
    suspend fun deleteDailyCashCloseByDate(dateIso: String)

    @Query("DELETE FROM daily_cash_closes")
    suspend fun deleteAllDailyCashCloses()

    // ==================== TRANSFER SALDO ANTAR POS ====================

    @Query("SELECT * FROM balance_transfers ORDER BY createdAtMillis DESC")
    fun observeBalanceTransfers(): Flow<List<BalanceTransferEntity>>

    @Query("SELECT * FROM balance_transfers ORDER BY createdAtMillis DESC")
    suspend fun getBalanceTransfersOnce(): List<BalanceTransferEntity>

    @Query("SELECT * FROM balance_transfers WHERE id = :transferId")
    suspend fun getBalanceTransferById(transferId: String): BalanceTransferEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalanceTransfer(record: BalanceTransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalanceTransfers(records: List<BalanceTransferEntity>)

    @Query("DELETE FROM balance_transfers WHERE id = :transferId")
    suspend fun deleteBalanceTransferById(transferId: String)

    @Query("DELETE FROM balance_transfers")
    suspend fun deleteAllBalanceTransfers()

    @Transaction
    suspend fun replaceAllData(
        settings: AppSettingsEntity,
        positions: List<PositionEntity>,
        history: List<HistoryEntryEntity>,
        reminders: List<ReminderEntity> = emptyList(),
        expenses: List<ExpenseEntity> = emptyList(),
        expenseCategories: List<ExpenseCategoryEntity> = emptyList(),
        dailyExpenses: List<DailyExpenseEntity> = emptyList(),
        dailyNotes: List<DailyNoteEntity> = emptyList(),
        recurringTemplates: List<RecurringTemplateEntity> = emptyList(),
        dailyCashCloses: List<DailyCashCloseEntity> = emptyList(),
        balanceTransfers: List<BalanceTransferEntity> = emptyList(),
        expenseTypes: List<ExpenseTypeEntity> = emptyList()
    ) {
        deleteAllHistory()
        deleteAllPositions()
        deleteAllReminders()
        deleteAllExpenses()
        deleteAllDailyExpenses()
        deleteAllExpenseCategories()
        deleteAllExpenseTypes()
        deleteAllDailyNotes()
        deleteAllRecurringTemplates()
        deleteAllDailyCashCloses()
        deleteAllBalanceTransfers()
        upsertSettings(settings)
        upsertPositions(positions)
        if (history.isNotEmpty()) {
            upsertHistoryEntries(history)
        }
        if (reminders.isNotEmpty()) {
            upsertReminders(reminders)
        }
        if (expenses.isNotEmpty()) {
            upsertExpenses(expenses)
        }
        if (expenseCategories.isNotEmpty()) {
            upsertExpenseCategories(expenseCategories)
        }
        if (expenseTypes.isNotEmpty()) {
            upsertExpenseTypes(expenseTypes)
        }
        if (dailyExpenses.isNotEmpty()) {
            upsertDailyExpenses(dailyExpenses)
        }
        if (dailyNotes.isNotEmpty()) {
            upsertDailyNotes(dailyNotes)
        }
        if (recurringTemplates.isNotEmpty()) {
            upsertRecurringTemplates(recurringTemplates)
        }
        if (dailyCashCloses.isNotEmpty()) {
            upsertDailyCashCloses(dailyCashCloses)
        }
        if (balanceTransfers.isNotEmpty()) {
            upsertBalanceTransfers(balanceTransfers)
        }
    }
}
