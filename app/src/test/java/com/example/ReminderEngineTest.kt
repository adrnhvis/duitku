package com.example

import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.DebtGroup
import com.example.domain.model.DebtPaymentCashMode
import com.example.domain.model.ReminderGroup
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderRecurrence
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReminderEngineTest {

    @Test
    fun `default offsets match specification per reminder type`() {
        assertEquals(
            listOf(ReminderOffset.TIGA_HARI_SEBELUM, ReminderOffset.SATU_HARI_SEBELUM, ReminderOffset.PADA_WAKTUNYA),
            ReminderOffset.defaultForType(ReminderType.HUTANG_SAYA)
        )
        assertEquals(
            listOf(ReminderOffset.TIGA_HARI_SEBELUM, ReminderOffset.SATU_HARI_SEBELUM, ReminderOffset.PADA_WAKTUNYA),
            ReminderOffset.defaultForType(ReminderType.PIUTANG)
        )
        assertEquals(
            listOf(ReminderOffset.PADA_WAKTUNYA),
            ReminderOffset.defaultForType(ReminderType.TUGAS)
        )
        assertEquals(
            listOf(ReminderOffset.SATU_HARI_SEBELUM, ReminderOffset.SATU_JAM_SEBELUM, ReminderOffset.PADA_WAKTUNYA),
            ReminderOffset.defaultForType(ReminderType.DEADLINE)
        )
    }

    @Test
    fun `installment payments update sisa and auto complete when paid off`() {
        val hutang = ReminderItem(
            id = "rem-1",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Hutang Kulkas",
            tanggalJatuhTempo = "2026-12-01",
            jam = "10:00",
            namaOrang = "Pak Budi",
            nominalTotal = 500_000L
        )
        assertEquals(500_000L, hutang.sisa)

        val afterFirst = ReminderEngine.applyInstallmentPayment(hutang, 200_000L, "2026-11-28", "p1")
        assertEquals(300_000L, afterFirst.sisa)
        assertEquals(ReminderStatus.BELUM, afterFirst.status)

        val afterSecond = ReminderEngine.applyInstallmentPayment(afterFirst, 300_000L, "2026-11-29", "p2")
        assertEquals(0L, afterSecond.sisa)
        assertEquals(ReminderStatus.SELESAI, afterSecond.status)
    }

    @Test
    fun `recurring reminder creates next schedule on completion`() {
        val item = ReminderItem(
            id = "rem-rec",
            jenis = ReminderType.TUGAS,
            judul = "Bayar listrik",
            tanggalJatuhTempo = "2026-11-28",
            jam = "09:00",
            pengulangan = ReminderRecurrence.MINGGUAN
        )
        val next = ReminderEngine.createNextRecurringReminder(item, "rem-rec-2")
        assertNotNull(next)
        assertEquals("2026-12-05", next?.tanggalJatuhTempo)
        assertEquals(ReminderStatus.BELUM, next?.status)
    }

    @Test
    fun `grouping classifies overdue, today, tomorrow, week, future, and completed`() {
        val now = ReminderEngine.parseDueDateTimeMillis("2026-11-28", "12:00")!!
        val items = listOf(
            ReminderItem("1", ReminderType.TUGAS, "Telat", tanggalJatuhTempo = "2026-11-28", jam = "11:00"),
            ReminderItem("2", ReminderType.TUGAS, "Hari ini", tanggalJatuhTempo = "2026-11-28", jam = "15:00"),
            ReminderItem("3", ReminderType.TUGAS, "Besok", tanggalJatuhTempo = "2026-11-29", jam = "08:00"),
            ReminderItem("4", ReminderType.TUGAS, "Minggu ini", tanggalJatuhTempo = "2026-12-02", jam = "08:00"),
            ReminderItem("5", ReminderType.TUGAS, "Mendatang", tanggalJatuhTempo = "2026-12-20", jam = "08:00"),
            ReminderItem("6", ReminderType.TUGAS, "Selesai", tanggalJatuhTempo = "2026-11-28", jam = "10:00", status = ReminderStatus.SELESAI)
        )
        val grouped = ReminderEngine.groupReminders(items, null, now)
        assertEquals(1, grouped[ReminderGroup.TERLAMBAT]?.size)
        assertEquals(1, grouped[ReminderGroup.HARI_INI]?.size)
        assertEquals(1, grouped[ReminderGroup.BESOK]?.size)
        assertEquals(1, grouped[ReminderGroup.MINGGU_INI]?.size)
        assertEquals(1, grouped[ReminderGroup.MENDATANG]?.size)
        assertEquals(1, grouped[ReminderGroup.SELESAI]?.size)
    }

    @Test
    fun `findTriggeredAlerts detects reminders due within 30s check window`() {
        val dueTime = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 28, 14, 2, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val item = ReminderItem(
            id = "rem-due",
            jenis = ReminderType.TUGAS,
            judul = "Cek stok",
            tanggalJatuhTempo = "2026-11-28",
            jam = "14:02",
            daftarPengingat = listOf(ReminderOffset.PADA_WAKTUNYA)
        )

        val windowStart = dueTime - 15_000L
        val windowEnd = dueTime + 15_000L
        val alerts = ReminderEngine.findTriggeredAlerts(listOf(item), windowStart, windowEnd)
        assertEquals(1, alerts.size)
        assertTrue(alerts.first().reminder.judul == "Cek stok")
    }

    @Test
    fun `countUrgentReminders counts only unfinished overdue and today reminders`() {
        val now = ReminderEngine.parseDueDateTimeMillis("2026-11-28", "12:00")!!
        val items = listOf(
            ReminderItem("1", ReminderType.TUGAS, "Telat", tanggalJatuhTempo = "2026-11-28", jam = "11:00", status = ReminderStatus.BELUM),
            ReminderItem("2", ReminderType.HUTANG_SAYA, "Hari ini", tanggalJatuhTempo = "2026-11-28", jam = "15:00", status = ReminderStatus.BELUM),
            ReminderItem("3", ReminderType.TUGAS, "Hari ini selesai", tanggalJatuhTempo = "2026-11-28", jam = "13:00", status = ReminderStatus.SELESAI),
            ReminderItem("4", ReminderType.TUGAS, "Besok", tanggalJatuhTempo = "2026-11-29", jam = "09:00", status = ReminderStatus.BELUM)
        )
        assertEquals(2, ReminderEngine.countUrgentReminders(items, now))
    }

    @Test
    fun `tasks and debts isolate urgent counts and group properly`() {
        val now = ReminderEngine.parseDueDateTimeMillis("2026-11-28", "12:00")!!
        val items = listOf(
            ReminderItem("t1", ReminderType.TUGAS, "Tugas Telat", tanggalJatuhTempo = "2026-11-28", jam = "10:00", status = ReminderStatus.BELUM),
            ReminderItem("t2", ReminderType.DEADLINE, "Deadline Hari Ini", tanggalJatuhTempo = "2026-11-28", jam = "16:00", status = ReminderStatus.BELUM),
            ReminderItem("t3", ReminderType.TUGAS, "Tugas Selesai", tanggalJatuhTempo = "2026-11-28", jam = "09:00", status = ReminderStatus.SELESAI),
            ReminderItem("d1", ReminderType.HUTANG_SAYA, "Hutang Telat", tanggalJatuhTempo = "2026-11-27", jam = "09:00", namaOrang = "Andi", nominalTotal = 100_000L),
            ReminderItem("d2", ReminderType.HUTANG_SAYA, "Hutang Besok", tanggalJatuhTempo = "2026-11-29", jam = "09:00", namaOrang = "Budi", nominalTotal = 50_000L),
            ReminderItem("d3", ReminderType.HUTANG_SAYA, "Hutang Lunas", tanggalJatuhTempo = "2026-11-20", jam = "09:00", namaOrang = "Citra", nominalTotal = 50_000L, status = ReminderStatus.SELESAI),
            ReminderItem("p1", ReminderType.PIUTANG, "Piutang Hari Ini", tanggalJatuhTempo = "2026-11-28", jam = "18:00", namaOrang = "Dedi", nominalTotal = 75_000L)
        )

        assertEquals(2, ReminderEngine.countUrgentTasks(items, now))
        assertEquals(2, ReminderEngine.countUrgentDebtsAndReceivables(items, now))

        val groupedTasks = ReminderEngine.groupTasks(items, null, now)
        assertEquals(1, groupedTasks[ReminderGroup.TERLAMBAT]?.size)
        assertEquals(1, groupedTasks[ReminderGroup.HARI_INI]?.size)
        assertEquals(1, groupedTasks[ReminderGroup.SELESAI]?.size)

        val groupedHutang = ReminderEngine.groupDebtsAndReceivables(items, ReminderType.HUTANG_SAYA, now)
        assertEquals(1, groupedHutang[DebtGroup.TERLAMBAT]?.size)
        assertEquals(1, groupedHutang[DebtGroup.MENDATANG]?.size)
        assertEquals(1, groupedHutang[DebtGroup.LUNAS]?.size)
    }

    @Test
    fun `suggestDefaultDebtPaymentOption picks safe funded source for Hutang and income allocation for Piutang`() {
        val base = AllocationEngine.createDefaultSnapshot()
        val hutang = ReminderItem(
            id = "h1",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Hutang Warung",
            tanggalJatuhTempo = "2026-12-05",
            jam = "10:00",
            namaOrang = "Bu Sari",
            nominalTotal = 20_000L
        )
        val piutang = hutang.copy(id = "p1", jenis = ReminderType.PIUTANG, judul = "Piutang Andi")

        // Piutang selalu default ke ALLOCATE_INCOME
        val piutangDefault = ReminderEngine.suggestDefaultDebtPaymentOption(
            reminder = piutang,
            positions = base.positions,
            bufferBalance = 0L,
            jajanBalance = 0L
        )
        assertEquals(DebtPaymentCashMode.ALLOCATE_INCOME, piutangDefault.mode)

        // Jika semua saldo kosong -> default ke RECORD_ONLY agar tidak langsung memicu peringatan minus
        val emptyDefault = ReminderEngine.suggestDefaultDebtPaymentOption(
            reminder = hutang,
            positions = base.positions,
            bufferBalance = 0L,
            jajanBalance = 0L
        )
        assertEquals(DebtPaymentCashMode.RECORD_ONLY, emptyDefault.mode)

        // Jika Penyangga cukup -> prioritaskan Penyangga dibanding Pos Kewajiban prioritas 1
        val fundedPositions = base.positions.map {
            if (it.id == "pos-1") it.copy(balance = 50_000L) else it
        }
        val bufferDefault = ReminderEngine.suggestDefaultDebtPaymentOption(
            reminder = hutang,
            positions = fundedPositions,
            bufferBalance = 25_000L,
            jajanBalance = 30_000L
        )
        assertEquals(DebtPaymentCashMode.DEDUCT_POS, bufferDefault.mode)
        assertEquals(AllocationEngine.BUFFER_POS_ID, bufferDefault.targetPosId)

        // Jika Penyangga kecil (5rb) dan Jajan cukup (25rb), pilih Jajan yang cukup menutup sisa 20rb
        val jajanDefault = ReminderEngine.suggestDefaultDebtPaymentOption(
            reminder = hutang,
            positions = fundedPositions,
            bufferBalance = 5_000L,
            jajanBalance = 25_000L
        )
        assertEquals(DebtPaymentCashMode.DEDUCT_POS, jajanDefault.mode)
        assertEquals(AllocationEngine.JAJAN_POS_ID, jajanDefault.targetPosId)
    }

    @Test
    fun `applyInstallmentPayment ignores non-positive amounts and parseDueDateTimeMillis rejects invalid inputs`() {
        val hutang = ReminderItem(
            id = "rem-guard",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Cicilan",
            tanggalJatuhTempo = "2026-12-05",
            jam = "09:00",
            nominalTotal = 100_000L
        )
        val unchanged = ReminderEngine.applyInstallmentPayment(hutang, -5_000L, "2026-12-03", "p0")
        assertEquals(0, unchanged.riwayatPembayaran.size)
        assertEquals(100_000L, unchanged.sisa)

        assertEquals(null, ReminderEngine.parseDueDateTimeMillis("2026-02-30", "09:00"))
        assertEquals(null, ReminderEngine.parseDueDateTimeMillis("bad-date", "09:00"))
        assertTrue(!ReminderEngine.isValidTimeHm("25:00"))
        assertTrue(ReminderEngine.isValidTimeHm("09:30"))
    }
}

