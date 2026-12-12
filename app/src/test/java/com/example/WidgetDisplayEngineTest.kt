package com.example

import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.BudgetPosition
import com.example.domain.model.PaymentRecord
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderPriority
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.widget.WidgetDisplayEngine
import com.example.widget.WidgetMainSummaryStyle
import com.example.widget.WidgetPositionItem
import com.example.widget.WidgetReminderItem
import com.example.widget.WidgetThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetDisplayEngineTest {

    @Test
    fun `formatMoney masks amount when hidden and formats rupiah when visible`() {
        assertEquals(
            WidgetDisplayEngine.MASKED_AMOUNT_TEXT,
            WidgetDisplayEngine.formatMoney(150_000L, isHidden = true)
        )
        val visible = WidgetDisplayEngine.formatMoney(150_000L, isHidden = false)
        assertTrue(visible.contains("150.000"))
    }

    @Test
    fun `selectTopPositions sorts by priority and caps at limit`() {
        val snapshot = AppDataSnapshot(
            totalTarget = 100_000L,
            bufferRatio = 50,
            bufferBalance = 200_000L,
            jajanBalance = 50_000L,
            positions = listOf(
                BudgetPosition(id = "p5", name = "Cadangan", percent = 10.0, priority = 5, balance = 10_000L, shortfall = 0L),
                BudgetPosition(id = "p2", name = "Tabungan", percent = 20.0, priority = 2, balance = 30_000L, shortfall = 5_000L),
                BudgetPosition(id = "p1", name = "Cicilan", percent = 30.0, priority = 1, balance = 50_000L, shortfall = 15_000L),
                BudgetPosition(id = "p4", name = "Pulsa", percent = 10.0, priority = 4, balance = 12_000L, shortfall = 0L),
                BudgetPosition(id = "p3", name = "Listrik", percent = 30.0, priority = 3, balance = 40_000L, shortfall = 10_000L)
            ),
            history = emptyList()
        )

        val top = WidgetDisplayEngine.selectTopPositions(snapshot, limit = 4)
        assertEquals(4, top.size)
        assertEquals(listOf("Cicilan", "Tabungan", "Listrik", "Pulsa"), top.map { it.name })
        assertEquals(30_000L, top[0].targetAmount)
        assertEquals(50_000L, top[0].currentAmount)
        assertEquals(15_000L, top[0].shortfall)
    }

    @Test
    fun `selectUpcomingReminders filters done items, sorts by date time priority, and formats overdue badges`() {
        val reminders = listOf(
            ReminderItem(
                id = "done-1",
                jenis = ReminderType.TUGAS,
                judul = "Sudah selesai",
                tanggalJatuhTempo = "2026-12-10",
                jam = "08:00",
                status = ReminderStatus.SELESAI
            ),
            ReminderItem(
                id = "future-1",
                jenis = ReminderType.DEADLINE,
                judul = "Bayar Pajak",
                tanggalJatuhTempo = "2026-12-15",
                jam = "10:00",
                status = ReminderStatus.BELUM
            ),
            ReminderItem(
                id = "overdue-yesterday",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Hutang Budi",
                tanggalJatuhTempo = "2026-12-10",
                jam = "09:00",
                prioritas = ReminderPriority.TINGGI,
                status = ReminderStatus.BELUM,
                nominalTotal = 200_000L,
                riwayatPembayaran = listOf(PaymentRecord("pay-1", "2026-12-09", 50_000L))
            ),
            ReminderItem(
                id = "today-late",
                jenis = ReminderType.TUGAS,
                judul = "Bayar Listrik",
                tanggalJatuhTempo = "2026-12-11",
                jam = "08:30",
                status = ReminderStatus.BELUM
            ),
            ReminderItem(
                id = "tomorrow-1",
                jenis = ReminderType.PIUTANG,
                judul = "Piutang Ani",
                tanggalJatuhTempo = "2026-12-12",
                jam = "17:00",
                status = ReminderStatus.BELUM,
                nominalTotal = 100_000L
            )
        )

        val selected = WidgetDisplayEngine.selectUpcomingReminders(
            reminders = reminders,
            todayIso = "2026-12-11",
            nowTime = "12:00",
            limit = 3
        )

        assertEquals(3, selected.size)
        assertEquals("Hutang Budi", selected[0].title)
        assertTrue(selected[0].isOverdue)
        assertEquals("Terlewat", selected[0].dueBadgeText)
        assertEquals(150_000L, selected[0].amount)

        assertEquals("Bayar Listrik", selected[1].title)
        assertTrue(selected[1].isOverdue)
        assertEquals("Lewat 08:30", selected[1].dueBadgeText)

        assertEquals("Piutang Ani", selected[2].title)
        assertFalse(selected[2].isOverdue)
        assertEquals("Besok 17:00", selected[2].dueBadgeText)
        assertEquals(100_000L, selected[2].amount)
    }

    @Test
    fun `encode and decode positions and reminders preserve special characters`() {
        val posItems = listOf(
            WidgetPositionItem("id\\1", "Pos\tA\nBaris", 12_000L, 25_000L, 13_000L)
        )
        val decodedPos = WidgetDisplayEngine.decodePositions(WidgetDisplayEngine.encodePositions(posItems))
        assertEquals(posItems, decodedPos)

        val remItems = listOf(
            WidgetReminderItem(
                id = "rem-1",
                title = "Tagihan\tWi-Fi\nRumah\\Utama",
                typeLabel = "Deadline",
                isDebtOrReceivable = false,
                dueDateIso = "2026-12-11",
                time = "19:30",
                amount = null,
                isOverdue = false,
                dueBadgeText = "Hari ini 19:30"
            )
        )
        val decodedRem = WidgetDisplayEngine.decodeReminders(WidgetDisplayEngine.encodeReminders(remItems))
        assertEquals(remItems, decodedRem)
    }

    @Test
    fun `widget preference enums fall back safely on unknown keys`() {
        assertEquals(WidgetThemeMode.DARK, WidgetThemeMode.fromKey("dark"))
        assertEquals(WidgetThemeMode.SYSTEM, WidgetThemeMode.fromKey("unknown"))
        assertEquals(WidgetMainSummaryStyle.POS_SHORTFALL, WidgetMainSummaryStyle.fromKey("pos_shortfall"))
        assertEquals(WidgetMainSummaryStyle.DAILY_TARGET, WidgetMainSummaryStyle.fromKey(null))
    }
}
