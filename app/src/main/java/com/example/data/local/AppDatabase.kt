package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppSettingsEntity::class,
        PositionEntity::class,
        HistoryEntryEntity::class,
        ReminderEntity::class,
        ExpenseEntity::class,
        ExpenseCategoryEntity::class,
        DailyExpenseEntity::class,
        DailyNoteEntity::class,
        RecurringTemplateEntity::class,
        DailyCashCloseEntity::class,
        BalanceTransferEntity::class,
        ExpenseTypeEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN lastReminderCheckMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reminders (
                        id TEXT NOT NULL PRIMARY KEY,
                        jenis TEXT NOT NULL,
                        judul TEXT NOT NULL,
                        catatan TEXT NOT NULL,
                        tanggalJatuhTempo TEXT NOT NULL,
                        jam TEXT NOT NULL,
                        prioritas TEXT NOT NULL,
                        status TEXT NOT NULL,
                        pengulangan TEXT NOT NULL,
                        daftarPengingatJson TEXT NOT NULL,
                        namaOrang TEXT NOT NULL,
                        nominalTotal INTEGER NOT NULL,
                        riwayatPembayaranJson TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expenses (
                        id TEXT NOT NULL PRIMARY KEY,
                        posId TEXT NOT NULL,
                        posName TEXT NOT NULL,
                        priority INTEGER NOT NULL,
                        dateIso TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expense_categories (
                        id TEXT NOT NULL PRIMARY KEY,
                        nama TEXT NOT NULL,
                        bawaan INTEGER NOT NULL,
                        isSystemPos INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_expense_notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        tanggal TEXT NOT NULL,
                        waktuDicatat INTEGER NOT NULL,
                        nama TEXT NOT NULL,
                        nominal INTEGER NOT NULL,
                        kategoriId TEXT NOT NULL,
                        jenis TEXT NOT NULL,
                        catatan TEXT NOT NULL,
                        sumberPosId TEXT,
                        linkedPosExpenseId TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expense_categories ADD COLUMN limitAmount INTEGER")
                db.execSQL("ALTER TABLE expense_categories ADD COLUMN limitPeriod TEXT NOT NULL DEFAULT 'none'")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE budget_positions ADD COLUMN goalBalance INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        noteDateIso TEXT NOT NULL,
                        categoryKey TEXT NOT NULL,
                        checklistJson TEXT NOT NULL,
                        isPinned INTEGER NOT NULL DEFAULT 0,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recurring_templates (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        defaultAmount INTEGER NOT NULL,
                        flowTypeKey TEXT NOT NULL,
                        expenseTypeKey TEXT NOT NULL,
                        kategoriId TEXT NOT NULL,
                        frequencyKey TEXT NOT NULL,
                        note TEXT NOT NULL,
                        lastUsedDateIso TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_cash_closes (
                        dateIso TEXT NOT NULL PRIMARY KEY,
                        openingCash INTEGER NOT NULL,
                        recordedIncome INTEGER NOT NULL,
                        recordedExpense INTEGER NOT NULL,
                        expectedCash INTEGER NOT NULL,
                        actualCash INTEGER NOT NULL,
                        discrepancy INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        closedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS balance_transfers (
                        id TEXT NOT NULL PRIMARY KEY,
                        dateIso TEXT NOT NULL,
                        fromId TEXT NOT NULL,
                        fromName TEXT NOT NULL,
                        toId TEXT NOT NULL,
                        toName TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        shortfallCovered INTEGER NOT NULL DEFAULT 0,
                        note TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expense_types (
                        key TEXT NOT NULL PRIMARY KEY,
                        label TEXT NOT NULL,
                        roleKey TEXT NOT NULL,
                        isDefault INTEGER NOT NULL,
                        isSystemPos INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO expense_types (key, label, roleKey, isDefault, isSystemPos, sortOrder) VALUES ('pribadi', 'Pribadi', 'personal', 1, 0, 0)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO expense_types (key, label, roleKey, isDefault, isSystemPos, sortOrder) VALUES ('jualan', 'Jualan', 'business', 1, 0, 1)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO expense_types (key, label, roleKey, isDefault, isSystemPos, sortOrder) VALUES ('pos', 'Dari Pos', 'system_pos', 1, 1, 99)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "atur_duit_harian.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
