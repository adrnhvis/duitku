package com.example

import com.example.domain.ReminderEngine
import com.example.domain.model.PaymentRecord
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtNetAndWhatsAppTest {

    @Test
    fun `extractNetPersonSummaries combines receivables and debts per person case-insensitively`() {
        val items = listOf(
            ReminderItem(
                id = "r1",
                jenis = ReminderType.PIUTANG,
                judul = "Kasbon beras",
                tanggalJatuhTempo = "2026-08-18",
                jam = "09:00",
                namaOrang = "Budi",
                nominalTotal = 100_000L,
                riwayatPembayaran = listOf(
                    PaymentRecord(id = "p1", dateIso = "2026-08-10", amount = 25_000L)
                ),
                status = ReminderStatus.BELUM
            ),
            ReminderItem(
                id = "r2",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Titip gula",
                tanggalJatuhTempo = "2026-08-15",
                jam = "09:00",
                namaOrang = "budi",
                nominalTotal = 40_000L,
                status = ReminderStatus.BELUM
            ),
            ReminderItem(
                id = "r3",
                jenis = ReminderType.HUTANG_SAYA,
                judul = "Stok kopi",
                tanggalJatuhTempo = "2026-08-20",
                jam = "09:00",
                namaOrang = "Siti",
                nominalTotal = 120_000L,
                status = ReminderStatus.BELUM
            ),
            ReminderItem(
                id = "r4",
                jenis = ReminderType.PIUTANG,
                judul = "Lunas lama",
                tanggalJatuhTempo = "2026-08-01",
                jam = "09:00",
                namaOrang = "Andi",
                nominalTotal = 50_000L,
                status = ReminderStatus.SELESAI
            )
        )

        val summaries = ReminderEngine.extractNetPersonSummaries(items)
        assertEquals(2, summaries.size)

        // Sorted by abs(net) descending -> Siti (120k) first, then Budi (75k - 40k = +35k)
        val siti = summaries[0]
        assertEquals("Siti", siti.personName)
        assertEquals(-120_000L, siti.netReceivableAmount)

        val budi = summaries[1]
        assertEquals("Budi", budi.personName)
        assertEquals(75_000L, budi.totalReceivableRemaining)
        assertEquals(40_000L, budi.totalDebtRemaining)
        assertEquals(35_000L, budi.netReceivableAmount)
        assertEquals("2026-08-15", budi.nearestDueDateIso)
    }

    @Test
    fun `normalizeWhatsAppPhoneNumber converts Indonesian local formats to 62 prefix`() {
        assertEquals("6281234567890", ReminderEngine.normalizeWhatsAppPhoneNumber("0812-3456-7890"))
        assertEquals("6281234567890", ReminderEngine.normalizeWhatsAppPhoneNumber("+62 812 3456 7890"))
        assertEquals("6281234567890", ReminderEngine.normalizeWhatsAppPhoneNumber("81234567890"))
        assertNull(ReminderEngine.normalizeWhatsAppPhoneNumber("1234"))
    }

    @Test
    fun `WhatsApp message builders include person name, remaining amount, and clear breakdown`() {
        val receivable = ReminderItem(
            id = "r1",
            jenis = ReminderType.PIUTANG,
            judul = "Paket snack",
            tanggalJatuhTempo = "2026-08-20",
            jam = "09:00",
            namaOrang = "Rina",
            nominalTotal = 150_000L,
            riwayatPembayaran = listOf(
                PaymentRecord(id = "p1", dateIso = "2026-08-10", amount = 50_000L)
            )
        )
        val itemMessage = ReminderEngine.buildWhatsAppDebtMessage(receivable)
        assertTrue(itemMessage.contains("Halo Rina"))
        assertTrue(itemMessage.contains("Paket snack"))
        assertTrue(itemMessage.contains("Rp 100.000"))

        val netSummary = ReminderEngine.extractNetPersonSummaries(listOf(receivable)).first()
        val netMessage = ReminderEngine.buildPersonNetWhatsAppMessage(netSummary)
        assertTrue(netMessage.contains("Halo Rina"))
        assertTrue(netMessage.contains("Rp 100.000"))
    }
}
