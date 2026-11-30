package com.example

import com.example.domain.ReminderEngine
import com.example.domain.model.PaymentRecord
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderStatus
import com.example.domain.model.ReminderType
import com.example.notification.NotificationPermissionStatus
import com.example.notification.NotificationPlatformAdapter
import com.example.notification.NotificationService
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeNotificationPlatform(
    var status: NotificationPermissionStatus = NotificationPermissionStatus.GRANTED,
    var apiAvailable: Boolean = true
) : NotificationPlatformAdapter {

    val sentNotifications = mutableListOf<Triple<Int, String, String>>()
    private var persistedKeys = setOf<String>()

    override fun getPermissionStatus(): NotificationPermissionStatus = status
    override fun isNotificationApiAvailable(): Boolean = apiAvailable
    override fun ensureChannel() {}

    override fun sendNotification(notificationId: Int, title: String, body: String): Boolean {
        if (!apiAvailable || status != NotificationPermissionStatus.GRANTED) return false
        sentNotifications.add(Triple(notificationId, title, body))
        return true
    }

    override fun loadSentKeys(): Set<String> = persistedKeys

    override fun saveSentKeys(keys: Set<String>) {
        persistedKeys = keys.toSet()
    }
}

class NotificationServiceTest {

    @Test
    fun `scheduleReminder schedules all offsets and cancelReminder removes them`() = runTest {
        val platform = FakeNotificationPlatform()
        val dueMillis = ReminderEngine.parseDueDateTimeMillis("2026-12-10", "10:00")!!
        val reminder = ReminderItem(
            id = "rem-1",
            jenis = ReminderType.DEADLINE,
            judul = "Kirim laporan",
            tanggalJatuhTempo = "2026-12-10",
            jam = "10:00",
            daftarPengingat = listOf(
                ReminderOffset.SATU_HARI_SEBELUM,
                ReminderOffset.SATU_JAM_SEBELUM,
                ReminderOffset.PADA_WAKTUNYA
            )
        )
        val service = NotificationService(
            platform = platform,
            remindersLoader = { listOf(reminder) },
            timeProvider = { dueMillis - 2 * 24 * 60 * 60 * 1000L }
        )

        service.scheduleReminder(reminder)
        assertEquals(3, service.scheduledCount.value)

        service.cancelReminder("rem-1")
        assertEquals(0, service.scheduledCount.value)
    }

    @Test
    fun `rescheduleAll never duplicates already sent notifications`() = runTest {
        val platform = FakeNotificationPlatform()
        val dueMillis = ReminderEngine.parseDueDateTimeMillis("2026-11-29", "10:00")!!
        val reminder = ReminderItem(
            id = "rem-2",
            jenis = ReminderType.HUTANG_SAYA,
            judul = "Bayar supplier",
            tanggalJatuhTempo = "2026-11-29",
            jam = "10:00",
            namaOrang = "Bu Sari",
            nominalTotal = 80_000L,
            riwayatPembayaran = listOf(PaymentRecord("p1", "2026-11-28", 30_000L)),
            daftarPengingat = listOf(
                ReminderOffset.SATU_JAM_SEBELUM,
                ReminderOffset.PADA_WAKTUNYA
            )
        )
        var currentNow = dueMillis - 30 * 60 * 1000L // 09:30 -> 1 jam sebelum already due, pada waktunya still upcoming
        val service = NotificationService(
            platform = platform,
            remindersLoader = { listOf(reminder) },
            timeProvider = { currentNow }
        )

        service.rescheduleAll()
        assertEquals(2, service.scheduledCount.value)

        // First check at 09:30 fires ONLY "1 jam sebelum"
        val firstAlerts = service.checkDueSchedules(currentNow)
        assertEquals(1, firstAlerts.size)
        assertEquals(1, platform.sentNotifications.size)
        val (_, title, body) = platform.sentNotifications.first()
        assertEquals("Bayar supplier", title)
        assertTrue(body.contains("Bu Sari"))
        assertTrue(body.contains("Rp 50.000"))

        // Calling rescheduleAll again (e.g. after refresh/edit) must NOT duplicate the already-sent trigger
        service.rescheduleAll()
        assertEquals(1, service.scheduledCount.value)
        val secondAlerts = service.checkDueSchedules(currentNow)
        assertEquals(0, secondAlerts.size)
        assertEquals(1, platform.sentNotifications.size)

        // When 10:00 arrives, the second trigger fires once
        currentNow = dueMillis
        val thirdAlerts = service.checkDueSchedules(currentNow)
        assertEquals(1, thirdAlerts.size)
        assertEquals(2, platform.sentNotifications.size)
    }

    @Test
    fun `unavailable notification API does not crash and still emits in-app banner`() = runTest {
        val platform = FakeNotificationPlatform(
            status = NotificationPermissionStatus.UNAVAILABLE,
            apiAvailable = false
        )
        val dueMillis = ReminderEngine.parseDueDateTimeMillis("2026-11-29", "10:00")!!
        val reminder = ReminderItem(
            id = "rem-3",
            jenis = ReminderType.TUGAS,
            judul = "Cek barang",
            tanggalJatuhTempo = "2026-11-29",
            jam = "10:00",
            status = ReminderStatus.BELUM,
            daftarPengingat = listOf(ReminderOffset.PADA_WAKTUNYA)
        )
        val service = NotificationService(
            platform = platform,
            remindersLoader = { listOf(reminder) },
            timeProvider = { dueMillis }
        )

        var emittedBannerTitle: String? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            emittedBannerTitle = service.bannerAlerts.first().reminder.judul
        }

        service.rescheduleAll()
        val alerts = service.checkDueSchedules(dueMillis)
        assertEquals(1, alerts.size)
        assertEquals(0, platform.sentNotifications.size)

        job.join()
        assertEquals("Cek barang", emittedBannerTitle)
        assertEquals(NotificationPermissionStatus.UNAVAILABLE, service.requestPermission())
    }
}
