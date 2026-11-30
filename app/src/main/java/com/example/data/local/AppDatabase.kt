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
        DailyExpenseEntity::class
    ],
    version = 4,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "atur_duit_harian.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
