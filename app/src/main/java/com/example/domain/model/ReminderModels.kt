package com.example.domain.model

enum class ReminderType(val key: String, val label: String) {
    TUGAS("tugas", "Tugas"),
    HUTANG_SAYA("hutang_saya", "Hutang Saya"),
    PIUTANG("piutang", "Piutang"),
    DEADLINE("deadline", "Deadline");

    val isDebtOrReceivable: Boolean
        get() = this == HUTANG_SAYA || this == PIUTANG

    companion object {
        fun fromKey(key: String): ReminderType =
            entries.find { it.key == key } ?: TUGAS
    }
}

enum class ReminderPriority(val key: String, val label: String) {
    RENDAH("rendah", "Rendah"),
    SEDANG("sedang", "Sedang"),
    TINGGI("tinggi", "Tinggi");

    companion object {
        fun fromKey(key: String): ReminderPriority =
            entries.find { it.key == key } ?: SEDANG
    }
}

enum class ReminderStatus(val key: String, val label: String) {
    BELUM("belum", "Belum"),
    SELESAI("selesai", "Selesai");

    companion object {
        fun fromKey(key: String): ReminderStatus =
            entries.find { it.key == key } ?: BELUM
    }
}

enum class ReminderRecurrence(val key: String, val label: String) {
    SEKALI("sekali", "Sekali"),
    HARIAN("harian", "Harian"),
    MINGGUAN("mingguan", "Mingguan"),
    BULANAN("bulanan", "Bulanan");

    companion object {
        fun fromKey(key: String): ReminderRecurrence =
            entries.find { it.key == key } ?: SEKALI
    }
}

enum class ReminderOffset(
    val key: String,
    val label: String,
    val offsetMillis: Long
) {
    PADA_WAKTUNYA("pada_waktunya", "Pada waktunya", 0L),
    SATU_JAM_SEBELUM("1_jam", "1 jam sebelum", 60L * 60L * 1000L),
    SATU_HARI_SEBELUM("1_hari", "1 hari sebelum", 24L * 60L * 60L * 1000L),
    TIGA_HARI_SEBELUM("3_hari", "3 hari sebelum", 3L * 24L * 60L * 60L * 1000L),
    TUJUH_HARI_SEBELUM("7_hari", "7 hari sebelum", 7L * 24L * 60L * 60L * 1000L);

    companion object {
        fun fromKey(key: String): ReminderOffset? =
            entries.find { it.key == key }

        fun defaultForType(type: ReminderType): List<ReminderOffset> = when (type) {
            ReminderType.HUTANG_SAYA, ReminderType.PIUTANG -> listOf(
                TIGA_HARI_SEBELUM,
                SATU_HARI_SEBELUM,
                PADA_WAKTUNYA
            )
            ReminderType.TUGAS -> listOf(PADA_WAKTUNYA)
            ReminderType.DEADLINE -> listOf(
                SATU_HARI_SEBELUM,
                SATU_JAM_SEBELUM,
                PADA_WAKTUNYA
            )
        }
    }
}

data class PaymentRecord(
    val id: String,
    val dateIso: String,
    val amount: Long,
    val note: String = "",
    val sourceLabel: String = ""
)

data class DebtPersonSummary(
    val personName: String,
    val itemCount: Int,
    val activeCount: Int,
    val remainingTotal: Long
)

data class PersonNetDebtSummary(
    val personName: String,
    val totalReceivableRemaining: Long,
    val totalDebtRemaining: Long,
    val activeReceivableCount: Int,
    val activeDebtCount: Int,
    val nearestDueDateIso: String?
) {
    /** Positif = orang tersebut berhutang bersih ke pengguna; Negatif = pengguna berhutang bersih ke orang tersebut. */
    val netReceivableAmount: Long
        get() = totalReceivableRemaining - totalDebtRemaining
}

data class ReminderItem(
    val id: String,
    val jenis: ReminderType,
    val judul: String,
    val catatan: String = "",
    val tanggalJatuhTempo: String,
    val jam: String,
    val prioritas: ReminderPriority = ReminderPriority.SEDANG,
    val status: ReminderStatus = ReminderStatus.BELUM,
    val pengulangan: ReminderRecurrence = ReminderRecurrence.SEKALI,
    val daftarPengingat: List<ReminderOffset> = ReminderOffset.defaultForType(jenis),
    val namaOrang: String = "",
    val nominalTotal: Long = 0L,
    val riwayatPembayaran: List<PaymentRecord> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val totalTerbayar: Long
        get() = riwayatPembayaran.sumOf { it.amount }

    val sisa: Long
        get() = if (jenis.isDebtOrReceivable) {
            (nominalTotal - totalTerbayar).coerceAtLeast(0L)
        } else {
            0L
        }
}

enum class ReminderGroup(val label: String) {
    TERLAMBAT("Terlambat"),
    HARI_INI("Hari ini"),
    BESOK("Besok"),
    MINGGU_INI("Minggu ini"),
    MENDATANG("Mendatang"),
    SELESAI("Selesai")
}

enum class DebtGroup(val label: String) {
    TERLAMBAT("Terlambat"),
    MENDATANG("Mendatang"),
    LUNAS("Lunas")
}

data class FiredReminderAlert(
    val triggerKey: String,
    val reminder: ReminderItem,
    val offset: ReminderOffset,
    val triggerMillis: Long
)

/**
 * Mode penyesuaian saldo saat pertama kali mencatat Hutang Saya atau Piutang baru.
 */
enum class DebtInitialCashMode {
    RECORD_ONLY,
    DEPOSIT_BALANCE,
    DEDUCT_BALANCE
}

data class DebtInitialCashOption(
    val mode: DebtInitialCashMode = DebtInitialCashMode.RECORD_ONLY,
    val targetPosId: String? = null
)

/**
 * Mode pencatatan arus kas saat menyimpan pembayaran Hutang Saya atau Piutang.
 */
enum class DebtPaymentCashMode {
    /** Hanya mencatat riwayat cicilan pada hutang/piutang tanpa mengubah saldo pos. */
    RECORD_ONLY,
    /** Hutang Saya: memotong saldo pos/Penyangga/Jajan dan mencatat pengeluaran otomatis. */
    DEDUCT_POS,
    /** Piutang: mencatat penerimaan sebagai pendapatan tanggal bayar dan membaginya ke pos. */
    ALLOCATE_INCOME,
    /** Piutang: menambahkan saldo langsung ke pos/Penyangga/Jajan tanpa lewat pembagian harian. */
    DEPOSIT_POS
}

data class DebtPaymentCashOption(
    val mode: DebtPaymentCashMode = DebtPaymentCashMode.RECORD_ONLY,
    val targetPosId: String? = null
)

data class InstallmentPaymentOutcome(
    val updatedReminder: ReminderItem,
    val nextRecurringReminder: ReminderItem?,
    val cashMode: DebtPaymentCashMode = DebtPaymentCashMode.RECORD_ONLY,
    val targetPosName: String? = null,
    val allocationResult: AllocationResult? = null
)

