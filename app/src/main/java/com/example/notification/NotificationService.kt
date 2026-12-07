package com.example.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.FiredReminderAlert
import com.example.domain.model.ReminderItem
import com.example.domain.model.ReminderOffset
import com.example.domain.model.ReminderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Status izin notifikasi sistem pada perangkat.
 */
enum class NotificationPermissionStatus(val label: String) {
    GRANTED("Diizinkan"),
    DENIED("Belum diizinkan"),
    UNAVAILABLE("Tidak tersedia")
}

/**
 * Abstraksi pengiriman notifikasi dan penyimpanan kunci notifikasi terkirim
 * agar logika NotificationService tetap terpisah dari kode UI dan mudah diuji.
 */
interface NotificationPlatformAdapter {
    fun getPermissionStatus(): NotificationPermissionStatus
    fun isNotificationApiAvailable(): Boolean
    fun ensureChannel()
    fun sendNotification(notificationId: Int, title: String, body: String): Boolean
    fun loadSentKeys(): Set<String>
    fun saveSentKeys(keys: Set<String>)
}

/**
 * Implementasi adapter berbasis Android NotificationManagerCompat & SharedPreferences.
 */
class AndroidNotificationPlatformAdapter(
    private val context: Context
) : NotificationPlatformAdapter {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isNotificationApiAvailable(): Boolean {
        return try {
            context.getSystemService(Context.NOTIFICATION_SERVICE) != null
        } catch (_: Exception) {
            false
        }
    }

    override fun getPermissionStatus(): NotificationPermissionStatus {
        if (!isNotificationApiAvailable()) return NotificationPermissionStatus.UNAVAILABLE
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    NotificationPermissionStatus.GRANTED
                } else {
                    NotificationPermissionStatus.DENIED
                }
            } else {
                if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    NotificationPermissionStatus.GRANTED
                } else {
                    NotificationPermissionStatus.DENIED
                }
            }
        } catch (_: Exception) {
            NotificationPermissionStatus.UNAVAILABLE
        }
    }

    override fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Pengingat Atur Duit",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Notifikasi jadwal tugas, hutang, piutang, dan deadline"
                    }
                    manager.createNotificationChannel(channel)
                }
            } catch (_: Exception) {
                // Jika sistem menolak pembuatan channel, aplikasi tetap berjalan dengan banner in-app.
            }
        }
    }

    override fun sendNotification(notificationId: Int, title: String, body: String): Boolean {
        if (getPermissionStatus() != NotificationPermissionStatus.GRANTED) return false
        return try {
            ensureChannel()
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_reminder)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    override fun loadSentKeys(): Set<String> {
        return prefs.getStringSet(KEY_SENT_TRIGGERS, emptySet())?.toSet() ?: emptySet()
    }

    override fun saveSentKeys(keys: Set<String>) {
        // Batasi agar tidak membengkak tanpa batas (simpan 500 kunci terbaru)
        val trimmed = if (keys.size > 500) keys.toList().takeLast(500).toSet() else keys.toSet()
        prefs.edit { putStringSet(KEY_SENT_TRIGGERS, trimmed) }
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_notifications_prefs"
        private const val KEY_SENT_TRIGGERS = "sent_trigger_keys"
        const val CHANNEL_ID = "atur_duit_reminders_channel"
    }
}

/**
 * Representasi satu titik waktu notifikasi terjadwal untuk sebuah pengingat.
 */
data class ScheduledTrigger(
    val triggerKey: String,
    val reminder: ReminderItem,
    val offset: ReminderOffset,
    val triggerMillis: Long
)

/**
 * Modul layanan notifikasi terpisah (non-UI) untuk fitur Pengingat.
 *
 * Tanggung jawab utama:
 * 1. Memeriksa dan meminta izin notifikasi sistem (hanya saat diminta pengguna dari Pengaturan).
 * 2. Menghitung seluruh waktu pemicu dari `daftar_pengingat` pada tiap item (`scheduleReminder`).
 * 3. Membatalkan jadwal per item (`cancelReminder`) maupun menjadwalkan ulang seluruhnya (`rescheduleAll`).
 * 4. Menjalankan pengecekan jadwal setiap 30 detik selagi aplikasi terbuka, memancarkan banner dalam aplikasi,
 *    serta mengirim notifikasi sistem apabila izin diberikan.
 * 5. Mencatat kunci waktu notifikasi yang sudah terkirim agar satu jadwal tidak pernah dikirim dua kali.
 */
class NotificationService(
    private val platform: NotificationPlatformAdapter,
    private val remindersLoader: suspend () -> List<ReminderItem>,
    private val onCheckTimestampUpdated: suspend (Long) -> Unit = {},
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()

    // Peta jadwal aktif di memori: reminderId -> daftar waktu pemicu
    private val scheduledByReminder = linkedMapOf<String, List<ScheduledTrigger>>()

    // Catatan persisten kunci notifikasi yang sudah pernah dikirim (cegah duplikasi)
    private val sentTriggerKeys = mutableSetOf<String>()

    private val _permissionStatus = MutableStateFlow(platform.getPermissionStatus())
    val permissionStatus: StateFlow<NotificationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _scheduledCount = MutableStateFlow(0)
    val scheduledCount: StateFlow<Int> = _scheduledCount.asStateFlow()

    private val _bannerAlerts = MutableSharedFlow<FiredReminderAlert>(extraBufferCapacity = 16)
    val bannerAlerts: SharedFlow<FiredReminderAlert> = _bannerAlerts.asSharedFlow()

    private var pollingJob: Job? = null
    private var permissionRequester: (() -> Unit)? = null

    init {
        sentTriggerKeys.addAll(platform.loadSentKeys())
        if (platform.getPermissionStatus() == NotificationPermissionStatus.GRANTED) {
            platform.ensureChannel()
        }
    }

    /**
     * Menghubungkan peluncur izin sistem (Activity/Compose launcher) agar `requestPermission()`
     * dapat dipanggil tanpa mencampur kode UI ke dalam modul ini.
     */
    fun bindPermissionRequester(requester: (() -> Unit)?) {
        permissionRequester = requester
    }

    /**
     * Memperbarui status izin terkini dari sistem.
     */
    fun refreshPermissionStatus(): NotificationPermissionStatus {
        val status = platform.getPermissionStatus()
        if (status == NotificationPermissionStatus.GRANTED) {
            platform.ensureChannel()
        }
        _permissionStatus.value = status
        return status
    }

    /**
     * Meminta izin notifikasi secara eksplisit atas aksi pengguna di Pengaturan.
     * Jika notifikasi sistem tidak tersedia, tidak melempar error dan tetap mengembalikan status terkini.
     */
    fun requestPermission(): NotificationPermissionStatus {
        val current = refreshPermissionStatus()
        if (current == NotificationPermissionStatus.DENIED) {
            permissionRequester?.invoke()
        }
        return current
    }

    /**
     * Menghitung seluruh waktu notifikasi dari `daftarPengingat` pada sebuah item,
     * lalu menjadwalkannya jika status masih `BELUM` dan kunci pemicunya belum pernah terkirim.
     */
    fun scheduleReminder(reminder: ReminderItem) {
        synchronized(lock) {
            // Hapus jadwal lama untuk id ini terlebih dahulu agar tidak menumpuk
            scheduledByReminder.remove(reminder.id)

            if (reminder.status != ReminderStatus.BELUM) {
                updateScheduledCountLocked()
                return
            }

            val dueMillis = ReminderEngine.parseDueDateTimeMillis(
                reminder.tanggalJatuhTempo,
                reminder.jam
            ) ?: run {
                updateScheduledCountLocked()
                return
            }

            val offsets = reminder.daftarPengingat.ifEmpty {
                listOf(ReminderOffset.PADA_WAKTUNYA)
            }

            val triggers = offsets.mapNotNull { offset ->
                val triggerMillis = dueMillis - offset.offsetMillis
                val key = buildTriggerKey(reminder, offset)
                // Jangan jadwalkan ulang jika waktu notifikasi ini sudah pernah dikirim
                if (key in sentTriggerKeys) {
                    null
                } else {
                    ScheduledTrigger(
                        triggerKey = key,
                        reminder = reminder,
                        offset = offset,
                        triggerMillis = triggerMillis
                    )
                }
            }

            if (triggers.isNotEmpty()) {
                scheduledByReminder[reminder.id] = triggers
            }
            updateScheduledCountLocked()
        }
    }

    /**
     * Membatalkan seluruh jadwal notifikasi untuk ID pengingat tertentu.
     */
    fun cancelReminder(id: String) {
        synchronized(lock) {
            scheduledByReminder.remove(id)
            updateScheduledCountLocked()
        }
    }

    /**
     * Membatalkan semua jadwal aktif, lalu membaca ulang data tersimpan dan menjadwalkan semuanya kembali.
     * Dipanggil saat aplikasi dibuka, serta setelah tambah, edit, hapus, selesai, atau catat pembayaran.
     */
    suspend fun rescheduleAll() {
        val savedReminders = remindersLoader()
        synchronized(lock) {
            scheduledByReminder.clear()
        }
        savedReminders.forEach { reminder ->
            scheduleReminder(reminder)
        }
    }

    /**
     * Memulai pengecekan jadwal otomatis setiap 30 detik selagi aplikasi terbuka.
     * Menggantikan loop 30 detik sebelumnya di ViewModel.
     */
    fun startPolling(scope: CoroutineScope) {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MILLIS)
                checkDueSchedules()
            }
        }
    }

    /**
     * Menandai kunci pemicu tertentu sebagai sudah terkirim (misalnya pengingat terlewat yang sudah
     * ditampilkan saat aplikasi baru dibuka) agar tidak dikirim ulang oleh `rescheduleAll()`.
     */
    fun markAlertsAsSent(alerts: List<FiredReminderAlert>) {
        if (alerts.isEmpty()) return
        synchronized(lock) {
            alerts.forEach { sentTriggerKeys.add(it.triggerKey) }
            platform.saveSentKeys(sentTriggerKeys)
        }
    }

    /**
     * Mengevaluasi seluruh jadwal yang waktunya sudah tiba (`triggerMillis <= now`).
     * Untuk tiap jadwal yang jatuh tempo dan belum pernah dikirim:
     * - Mencatat kunci pemicu sebagai terkirim (tidak akan dikirim dua kali)
     * - Memancarkan banner dalam aplikasi
     * - Mengirim notifikasi sistem jika izin diberikan & API tersedia
     */
    suspend fun checkDueSchedules(nowMillis: Long = timeProvider()): List<FiredReminderAlert> {
        val dueTriggers = mutableListOf<ScheduledTrigger>()

        synchronized(lock) {
            val allTriggers = scheduledByReminder.values.flatten()
                .sortedBy { it.triggerMillis }

            for (trigger in allTriggers) {
                if (trigger.triggerMillis <= nowMillis && trigger.triggerKey !in sentTriggerKeys) {
                    dueTriggers.add(trigger)
                    sentTriggerKeys.add(trigger.triggerKey)
                }
            }

            if (dueTriggers.isNotEmpty()) {
                platform.saveSentKeys(sentTriggerKeys)
                // Bersihkan pemicu yang baru dikirim dari peta jadwal aktif
                val firedKeys = dueTriggers.map { it.triggerKey }.toSet()
                val updatedMap = linkedMapOf<String, List<ScheduledTrigger>>()
                for ((remId, list) in scheduledByReminder) {
                    val remaining = list.filter { it.triggerKey !in firedKeys }
                    if (remaining.isNotEmpty()) {
                        updatedMap[remId] = remaining
                    }
                }
                scheduledByReminder.clear()
                scheduledByReminder.putAll(updatedMap)
                updateScheduledCountLocked()
            }
        }

        val alerts = dueTriggers.map { trigger ->
            val alert = FiredReminderAlert(
                triggerKey = trigger.triggerKey,
                reminder = trigger.reminder,
                offset = trigger.offset,
                triggerMillis = trigger.triggerMillis
            )
            // Selalu tampilkan banner di dalam aplikasi meskipun Notification API tidak tersedia
            _bannerAlerts.tryEmit(alert)

            // Kirim notifikasi sistem jika izin diberikan (aman tanpa error jika tidak tersedia)
            val (title, body) = formatNotificationContent(trigger.reminder, trigger.offset)
            val notifId = trigger.triggerKey.hashCode()
            platform.sendNotification(notifId, title, body)
            alert
        }

        onCheckTimestampUpdated(nowMillis)
        return alerts
    }

    /**
     * Menghapus riwayat kunci terkirim (dipanggil saat pengguna melakukan Reset ke Data Awal).
     */
    fun clearSentHistory() {
        synchronized(lock) {
            sentTriggerKeys.clear()
            platform.saveSentKeys(emptySet())
            scheduledByReminder.clear()
            updateScheduledCountLocked()
        }
    }

    fun formatNotificationContent(
        reminder: ReminderItem,
        offset: ReminderOffset
    ): Pair<String, String> {
        val title = reminder.judul
        val baseDetail = "${reminder.jenis.label} • ${offset.label} (${reminder.jam})"
        val body = if (reminder.jenis.isDebtOrReceivable) {
            val personPart = if (reminder.namaOrang.isNotBlank()) {
                "${reminder.namaOrang} • "
            } else {
                ""
            }
            val sisaFormatted = AllocationEngine.formatRupiah(reminder.sisa)
            "$personPart Sisa: $sisaFormatted • $baseDetail".replace("  ", " ").trim()
        } else {
            baseDetail
        }
        return title to body
    }

    private fun buildTriggerKey(reminder: ReminderItem, offset: ReminderOffset): String {
        return "${reminder.id}|${reminder.tanggalJatuhTempo}|${reminder.jam}|${offset.key}"
    }

    private fun updateScheduledCountLocked() {
        _scheduledCount.value = scheduledByReminder.values.sumOf { it.size }
    }

    companion object {
        const val POLL_INTERVAL_MILLIS = 30_000L
    }
}
