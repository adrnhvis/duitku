package com.example

import com.example.domain.ReminderEngine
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
}
