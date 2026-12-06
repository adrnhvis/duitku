package com.example

import com.example.domain.ReminderEngine
import com.example.domain.model.DebtGroup
import com.example.domain.model.PaymentRecord
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderEngineUpgradeTest {

    @Test
    fun `extractPersonSummaries aggregates counts and remaining totals case-insensitively`() {
        val items = listOf(
            ReminderItem(
                id = "h1",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Pinjam bensin",
                tanggalJatuhTempo = "2026-12-10",
                jam = "09:00",
                namaOrang = "Pak Budi",
                nominalTotal = 100_000L,
                riwayatPembayaran = listOf(PaymentRecord("p1", "2026-12-01", 40_000L))
            ),
            ReminderItem(
                id = "h2",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Pinjam belanja",
                tanggalJatuhTempo = "2026-12-12",
                jam = "10:00",
                namaOrang = "pak budi",
                nominalTotal = 50_000L
            ),
            ReminderItem(
                id = "h3",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Sudah lunas",
                tanggalJatuhTempo = "2026-12-01",
                jam = "08:00",
                status = ReminderStatus.SELESAI,
                namaOrang = "Ani",
                nominalTotal = 25_000L,
                riwayatPembayaran = listOf(PaymentRecord("p2", "2026-12-01", 25_000L))
            ),
            ReminderItem(
                id = "p1",
                jenis = ReminderType.PIUTANG,
                judul = "Piutang Pak Budi",
                tanggalJatuhTempo = "2026-12-15",
                jam = "09:00",
                namaOrang = "Pak Budi",
                nominalTotal = 200_000L
            )
        )

        val summaries = ReminderEngine.extractPersonSummaries(items, ReminderType.HUTANG_SAYA)
        assertEquals(2, summaries.size)
        // Pak Budi memiliki sisa terbanyak (60rb + 50rb = 110rb) sehingga muncul pertama
        assertEquals("Pak Budi", summaries[0].personName)
        assertEquals(2, summaries[0].itemCount)
        assertEquals(2, summaries[0].activeCount)
        assertEquals(110_000L, summaries[0].remainingTotal)

        assertEquals("Ani", summaries[1].personName)
        assertEquals(1, summaries[1].itemCount)
        assertEquals(0, summaries[1].activeCount)
        assertEquals(0L, summaries[1].remainingTotal)
    }

    @Test
    fun `groupDebtsAndReceivables filters by search query and selected person`() {
        val now = ReminderEngine.parseDueDateTimeMillis("2026-12-06", "10:00")!!
        val items = listOf(
            ReminderItem(
                id = "d1",
                jenis = ReminderType.PIUTANG,
                judul = "Kasbon Beras",
                catatan = "Transfer menyusul",
                tanggalJatuhTempo = "2026-12-10",
                jam = "09:00",
                namaOrang = "Bu Siti",
                nominalTotal = 80_000L
            ),
            ReminderItem(
                id = "d2",
                jenis = ReminderType.PIUTANG,
                judul = "Pinjam Modal",
                tanggalJatuhTempo = "2026-12-01",
                jam = "09:00",
                namaOrang = "Mas Joko",
                nominalTotal = 150_000L
            )
        )

        val byQuery = ReminderEngine.groupDebtsAndReceivables(
            reminders = items,
            type = ReminderType.PIUTANG,
            nowMillis = now,
            searchQuery = "beras"
        )
        assertEquals(1, byQuery[DebtGroup.MENDATANG]?.size)
        assertTrue(byQuery[DebtGroup.TERLAMBAT].isNullOrEmpty())

        val byPerson = ReminderEngine.groupDebtsAndReceivables(
            reminders = items,
            type = ReminderType.PIUTANG,
            nowMillis = now,
            selectedPersonName = "mas joko"
        )
        assertEquals(1, byPerson[DebtGroup.TERLAMBAT]?.size)
        assertTrue(byPerson[DebtGroup.MENDATANG].isNullOrEmpty())
    }

    @Test
    fun `applyInstallmentPayment stores trimmed note and sourceLabel and completes on zero sisa`() {
        val base = ReminderItem(
            id = "h-note",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Cicilan Alat",
            tanggalJatuhTempo = "2026-12-20",
            jam = "10:00",
            namaOrang = "Toko Maju",
            nominalTotal = 300_000L
        )
        val first = ReminderEngine.applyInstallmentPayment(
            reminder = base,
            paymentAmount = 100_000L,
            paymentDateIso = "2026-12-06",
            paymentId = "pay-1",
            note = "  Cicilan ke-1 via QRIS  ",
            sourceLabel = "  Dari Dana Penyangga  "
        )

        assertEquals(200_000L, first.sisa)
        assertEquals(ReminderStatus.BELUM, first.status)
        assertEquals(1, first.riwayatPembayaran.size)
        assertEquals("Cicilan ke-1 via QRIS", first.riwayatPembayaran[0].note)
        assertEquals("Dari Dana Penyangga", first.riwayatPembayaran[0].sourceLabel)

        val second = ReminderEngine.applyInstallmentPayment(
            reminder = first,
            paymentAmount = 200_000L,
            paymentDateIso = "2026-12-07",
            paymentId = "pay-2",
            note = "Pelunasan",
            sourceLabel = "Dari Jajan"
        )
        assertEquals(0L, second.sisa)
        assertEquals(ReminderStatus.SELESAI, second.status)
        assertEquals(2, second.riwayatPembayaran.size)
        assertEquals("Dari Jajan", second.riwayatPembayaran[1].sourceLabel)
    }
}
