package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val totalTarget: Long,
    val bufferRatio: Int,
    val bufferBalance: Long,
    val jajanBalance: Long,
    val lastReminderCheckMillis: Long = 0L
)

@Entity(tableName = "budget_positions")
data class PositionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val percent: Double,
    val priority: Int,
    val balance: Long,
    val shortfall: Long,
    val goalBalance: Long? = null
)

@Entity(tableName = "daily_history")
data class HistoryEntryEntity(
    @PrimaryKey val id: String,
    val dateIso: String,
    val income: Long,
    val resultJson: String,
    val createdAtMillis: Long
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val jenis: String,
    val judul: String,
    val catatan: String,
    val tanggalJatuhTempo: String,
    val jam: String,
    val prioritas: String,
    val status: String,
    val pengulangan: String,
    val daftarPengingatJson: String,
    val namaOrang: String,
    val nominalTotal: Long,
    val riwayatPembayaranJson: String,
    val createdAtMillis: Long
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val posId: String,
    val posName: String,
    val priority: Int,
    val dateIso: String,
    val amount: Long,
    val note: String,
    val createdAtMillis: Long
)

@Entity(tableName = "expense_categories")
data class ExpenseCategoryEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val bawaan: Boolean,
    val isSystemPos: Boolean = false,
    val limitAmount: Long? = null,
    val limitPeriod: String = "none"
)

@Entity(tableName = "expense_types")
data class ExpenseTypeEntity(
    @PrimaryKey val key: String,
    val label: String,
    val roleKey: String,
    val isDefault: Boolean,
    val isSystemPos: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "daily_expense_notes")
data class DailyExpenseEntity(
    @PrimaryKey val id: String,
    val tanggal: String,
    val waktuDicatat: Long,
    val nama: String,
    val nominal: Long,
    val kategoriId: String,
    val jenis: String,
    val catatan: String,
    val sumberPosId: String? = null,
    val linkedPosExpenseId: String? = null
)

@Entity(tableName = "daily_notes")
data class DailyNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val noteDateIso: String,
    val categoryKey: String,
    val checklistJson: String,
    val isPinned: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "recurring_templates")
data class RecurringTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val defaultAmount: Long,
    val flowTypeKey: String,
    val expenseTypeKey: String,
    val kategoriId: String,
    val frequencyKey: String,
    val note: String,
    val lastUsedDateIso: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "daily_cash_closes")
data class DailyCashCloseEntity(
    @PrimaryKey val dateIso: String,
    val openingCash: Long,
    val recordedIncome: Long,
    val recordedExpense: Long,
    val expectedCash: Long,
    val actualCash: Long,
    val discrepancy: Long,
    val note: String,
    val closedAtMillis: Long
)

@Entity(tableName = "balance_transfers")
data class BalanceTransferEntity(
    @PrimaryKey val id: String,
    val dateIso: String,
    val fromId: String,
    val fromName: String,
    val toId: String,
    val toName: String,
    val amount: Long,
    val shortfallCovered: Long,
    val note: String,
    val createdAtMillis: Long
)

