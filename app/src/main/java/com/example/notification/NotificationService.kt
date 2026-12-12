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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    fun sendReminderNotification(
        notificationId: Int,
        title: String,
        body: String,
        reminder: ReminderItem
    ): Boolean = sendNotification(notificationId, title, body)
    fun loadSentKeys(): Set<String>
    fun saveSentKeys(keys: Set<String>)
}

/**
 * Abstraksi penjadwal alarm sistem Android agar NotificationService tetap terisolasi & mudah diuji di JVM.
 */
interface ReminderAlarmScheduler {
    fun scheduleNextAlarm(trigger: ScheduledTrigger?)
    fun canScheduleExactAlarms(): Boolean = true
    fun isExactAlarmSettingSupported(): Boolean = false
}

object NoOpReminderAlarmScheduler : ReminderAlarmScheduler {
    override fun scheduleNextAlarm(trigger: ScheduledTrigger?) = Unit
}

/**
 * Objek sinkronisasi lintas komponen (NotificationService & BroadcastReceiver) dalam proses aplikasi
 * agar pembacaan & penulisan kunci notifikasi terkirim tidak pernah saling menimpa atau mengirim ganda.
 */
object NotificationTriggerStore {
    val lock = Any()
}

/**
 * Implementasi adapter berbasis Android NotificationManagerCompat & SharedPreferences.
 */
class AndroidNotificationPlatformAdapter(
    private val context: Context
) : NotificationPlatformAdapter {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isNotificationApiAvailable(): Boolean {
        return try {
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) != null
        } catch (_: Exception) {
            false
        }
    }

    override fun getPermissionStatus(): NotificationPermissionStatus {
        if (!isNotificationApiAvailable()) return NotificationPermissionStatus.UNAVAILABLE
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted && NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
                    NotificationPermissionStatus.GRANTED
                } else {
                    NotificationPermissionStatus.DENIED
                }
            } else {
                if (NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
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
                val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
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
        return postSystemNotification(
            notificationId = notificationId,
            title = title,
            body = body,
            reminderTypeKey = null,
            reminderId = null
        )
    }

    override fun sendReminderNotification(
        notificationId: Int,
        title: String,
        body: String,
        reminder: ReminderItem
    ): Boolean {
        return postSystemNotification(
            notificationId = notificationId,
            title = title,
            body = body,
            reminderTypeKey = reminder.jenis.key,
            reminderId = reminder.id
        )
    }

    private fun postSystemNotification(
        notificationId: Int,
        title: String,
        body: String,
        reminderTypeKey: String?,
        reminderId: String?
    ): Boolean {
        if (getPermissionStatus() != NotificationPermissionStatus.GRANTED) return false
        return try {
            ensureChannel()
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!reminderTypeKey.isNullOrBlank()) {
                    putExtra(EXTRA_NOTIFICATION_REMINDER_TYPE, reminderTypeKey)
                }
                if (!reminderId.isNullOrBlank()) {
                    putExtra(EXTRA_NOTIFICATION_REMINDER_ID, reminderId)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_reminder)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    override fun loadSentKeys(): Set<String> {
        synchronized(NotificationTriggerStore.lock) {
            return prefs.getStringSet(KEY_SENT_TRIGGERS, emptySet())?.toSet() ?: emptySet()
        }
    }

    override fun saveSentKeys(keys: Set<String>) {
        synchronized(NotificationTriggerStore.lock) {
            // Batasi agar tidak membengkak tanpa batas (simpan 500 kunci terbaru)
            val trimmed = if (keys.size > 500) keys.toList().takeLast(500).toSet() else keys.toSet()
            prefs.edit(commit = true) {
                putStringSet(KEY_SENT_TRIGGERS, trimmed)
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_notifications_prefs"
        private const val KEY_SENT_TRIGGERS = "sent_trigger_keys"
        const val CHANNEL_ID = "atur_duit_reminders_channel"
        const val EXTRA_NOTIFICATION_REMINDER_ID = "extra_notification_reminder_id"
        const val EXTRA_NOTIFICATION_REMINDER_TYPE = "extra_notification_reminder_type"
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
 * Logika murni untuk membangun pemicu jadwal pengingat, memilih jadwal berikutnya,
 * dan memformat isi notifikasi agar dipakai konsisten oleh foreground service,
 * background AlarmReceiver, BootReceiver, maupun unit test JVM.
 */
object NotificationScheduleHelper {

    fun buildTriggerKey(reminder: ReminderItem, offset: ReminderOffset): String {
        return "${reminder.id}|${reminder.tanggalJatuhTempo}|${reminder.jam}|${offset.key}"
    }

    fun buildTriggersForReminder(
        reminder: ReminderItem,
        sentKeys: Set<String>
    ): List<ScheduledTrigger> {
        if (reminder.status != ReminderStatus.BELUM) return emptyList()
        val dueMillis = ReminderEngine.parseDueDateTimeMillis(
            reminder.tanggalJatuhTempo,
            reminder.jam
        ) ?: return emptyList()

        val offsets = reminder.daftarPengingat.ifEmpty {
            listOf(ReminderOffset.PADA_WAKTUNYA)
        }

        return offsets.distinct().mapNotNull { offset ->
            val triggerMillis = dueMillis - offset.offsetMillis
            val key = buildTriggerKey(reminder, offset)
            if (key in sentKeys) {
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
    }

    fun collectAllPendingTriggers(
        reminders: List<ReminderItem>,
        sentKeys: Set<String>
    ): List<ScheduledTrigger> {
        return reminders
            .flatMap { buildTriggersForReminder(it, sentKeys) }
            .sortedBy { it.triggerMillis }
    }

    fun selectDueTriggers(
        triggers: List<ScheduledTrigger>,
        nowMillis: Long,
        sentKeys: Set<String>
    ): List<ScheduledTrigger> {
        return triggers
            .filter { it.triggerMillis <= nowMillis && it.triggerKey !in sentKeys }
            .sortedBy { it.triggerMillis }
    }

    fun selectNextUpcomingTrigger(
        triggers: List<ScheduledTrigger>,
        nowMillis: Long,
        sentKeys: Set<String>
    ): ScheduledTrigger? {
        return triggers
            .filter { it.triggerMillis > nowMillis && it.triggerKey !in sentKeys }
            .minByOrNull { it.triggerMillis }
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
}

/**
 * Modul layanan notifikasi terpisah (non-UI) untuk fitur Pengingat.
 *
 * Tanggung jawab utama:
 * 1. Memeriksa dan meminta izin notifikasi sistem (hanya saat diminta pengguna dari Pengaturan).
 * 2. Menghitung seluruh waktu pemicu dari `daftar_pengingat` pada tiap item (`scheduleReminder`).
 * 3. Menjadwalkan alarm sistem Android (`AlarmManager`) untuk pemicu terdekat agar tetap terkirim
 *    saat aplikasi ditutup maupun setelah perangkat restart.
 * 4. Menjalankan pemantauan adaptif tepat waktu selagi aplikasi terbuka (langsung bangun tepat pada waktu
 *    pemicu tanpa harus menunggu interaksi/klik pengguna), memancarkan banner dalam aplikasi, dan
 *    mengirim notifikasi sistem apabila izin diberikan.
 * 5. Mencatat kunci waktu notifikasi yang sudah terkirim secara atomik agar tidak pernah dikirim dua kali.
 */
class NotificationService(
    private val platform: NotificationPlatformAdapter,
    private val remindersLoader: suspend () -> List<ReminderItem>,
    private val onCheckTimestampUpdated: suspend (Long) -> Unit = {},
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val alarmScheduler: ReminderAlarmScheduler = NoOpReminderAlarmScheduler
) {
    private val lock = NotificationTriggerStore.lock

    // Peta jadwal aktif di memori: reminderId -> daftar waktu pemicu
    private val scheduledByReminder = linkedMapOf<String, List<ScheduledTrigger>>()

    // Catatan persisten kunci notifikasi yang sudah pernah dikirim (cegah duplikasi)
    private val sentTriggerKeys = mutableSetOf<String>()

    private val _permissionStatus = MutableStateFlow(platform.getPermissionStatus())
    val permissionStatus: StateFlow<NotificationPermissionStatus> = _permissionStatus.asStateFlow()

    private val _exactAlarmGranted = MutableStateFlow(alarmScheduler.canScheduleExactAlarms())
    val exactAlarmGranted: StateFlow<Boolean> = _exactAlarmGranted.asStateFlow()

    val isExactAlarmSettingSupported: Boolean
        get() = alarmScheduler.isExactAlarmSettingSupported()

    private val _scheduledCount = MutableStateFlow(0)
    val scheduledCount: StateFlow<Int> = _scheduledCount.asStateFlow()

    private val _bannerAlerts = MutableSharedFlow<FiredReminderAlert>(extraBufferCapacity = 16)
    val bannerAlerts: SharedFlow<FiredReminderAlert> = _bannerAlerts.asSharedFlow()

    private var pollingJob: Job? = null
    private val wakeupSignal = Channel<Unit>(Channel.CONFLATED)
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
     * Memperbarui status izin notifikasi & alarm tepat waktu terkini dari sistem.
     */
    fun refreshPermissionStatus(): NotificationPermissionStatus {
        val status = platform.getPermissionStatus()
        if (status == NotificationPermissionStatus.GRANTED) {
            platform.ensureChannel()
        }
        _permissionStatus.value = status
        _exactAlarmGranted.value = alarmScheduler.canScheduleExactAlarms()
        return status
    }

    /**
     * Meminta izin notifikasi secara eksplisit atas aksi pengguna di Pengaturan.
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
        val nextAlarm: ScheduledTrigger?
        synchronized(lock) {
            sentTriggerKeys.addAll(platform.loadSentKeys())
            scheduledByReminder.remove(reminder.id)

            val triggers = NotificationScheduleHelper.buildTriggersForReminder(reminder, sentTriggerKeys)
            if (triggers.isNotEmpty()) {
                scheduledByReminder[reminder.id] = triggers
            }
            updateScheduledCountLocked()
            nextAlarm = NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = scheduledByReminder.values.flatten(),
                nowMillis = timeProvider(),
                sentKeys = sentTriggerKeys
            )
        }
        alarmScheduler.scheduleNextAlarm(nextAlarm)
        wakeupSignal.trySend(Unit)
    }

    /**
     * Membatalkan seluruh jadwal notifikasi untuk ID pengingat tertentu.
     */
    fun cancelReminder(id: String) {
        val nextAlarm: ScheduledTrigger?
        synchronized(lock) {
            scheduledByReminder.remove(id)
            updateScheduledCountLocked()
            nextAlarm = NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = scheduledByReminder.values.flatten(),
                nowMillis = timeProvider(),
                sentKeys = sentTriggerKeys
            )
        }
        alarmScheduler.scheduleNextAlarm(nextAlarm)
        wakeupSignal.trySend(Unit)
    }

    /**
     * Membatalkan semua jadwal aktif, membaca ulang data & kunci terkirim dari storage,
     * menjadwalkan semuanya kembali, dan mempersenjatai AlarmManager untuk pemicu terdekat.
     */
    suspend fun rescheduleAll() {
        val savedReminders = remindersLoader()
        val nextAlarm: ScheduledTrigger?
        synchronized(lock) {
            sentTriggerKeys.clear()
            sentTriggerKeys.addAll(platform.loadSentKeys())
            scheduledByReminder.clear()
            savedReminders.forEach { reminder ->
                val triggers = NotificationScheduleHelper.buildTriggersForReminder(reminder, sentTriggerKeys)
                if (triggers.isNotEmpty()) {
                    scheduledByReminder[reminder.id] = triggers
                }
            }
            updateScheduledCountLocked()
            nextAlarm = NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = scheduledByReminder.values.flatten(),
                nowMillis = timeProvider(),
                sentKeys = sentTriggerKeys
            )
        }
        alarmScheduler.scheduleNextAlarm(nextAlarm)
        wakeupSignal.trySend(Unit)
    }

    fun nextUpcomingTrigger(nowMillis: Long = timeProvider()): ScheduledTrigger? {
        synchronized(lock) {
            return NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = scheduledByReminder.values.flatten(),
                nowMillis = nowMillis,
                sentKeys = sentTriggerKeys
            )
        }
    }

    fun scheduleNextSystemAlarm(nowMillis: Long = timeProvider()): ScheduledTrigger? {
        val next = nextUpcomingTrigger(nowMillis)
        alarmScheduler.scheduleNextAlarm(next)
        return next
    }

    /**
     * Memulai pemantau jadwal adaptif selama aplikasi terbuka:
     * tidur tepat sampai jadwal pemicu terdekat (maksimal 30 detik sebagai pengaman)
     * dan langsung bangun apabila jadwal baru ditambahkan atau diubah.
     */
    fun startPolling(scope: CoroutineScope) {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val now = timeProvider()
                val nextTrigger = nextUpcomingTrigger(now)
                val waitMillis = if (nextTrigger != null) {
                    (nextTrigger.triggerMillis - now).coerceIn(250L, POLL_INTERVAL_MILLIS)
                } else {
                    POLL_INTERVAL_MILLIS
                }
                withTimeoutOrNull(waitMillis) {
                    wakeupSignal.receive()
                }
                if (!isActive) break
                checkDueSchedules()
            }
        }
    }

    /**
     * Menandai kunci pemicu tertentu sebagai sudah terkirim agar tidak dikirim ulang.
     */
    fun markAlertsAsSent(alerts: List<FiredReminderAlert>) {
        if (alerts.isEmpty()) return
        synchronized(lock) {
            sentTriggerKeys.addAll(platform.loadSentKeys())
            alerts.forEach { sentTriggerKeys.add(it.triggerKey) }
            platform.saveSentKeys(sentTriggerKeys)
        }
    }

    /**
     * Mengevaluasi seluruh jadwal yang waktunya sudah tiba (`triggerMillis <= now`).
     * Untuk tiap jadwal yang jatuh tempo dan belum pernah dikirim:
     * - Mencatat kunci pemicu secara atomik sebagai terkirim (mencegah duplikasi dengan AlarmReceiver)
     * - Memancarkan banner dalam aplikasi
     * - Mengirim notifikasi sistem jika izin diberikan & API tersedia
     * - Memperbarui AlarmManager untuk jadwal berikutnya
     */
    suspend fun checkDueSchedules(nowMillis: Long = timeProvider()): List<FiredReminderAlert> {
        val dueTriggers: List<ScheduledTrigger>
        val nextAlarm: ScheduledTrigger?

        synchronized(lock) {
            // Sinkronkan terlebih dahulu dengan kunci yang mungkin baru ditulis oleh AlarmReceiver di latar belakang
            sentTriggerKeys.addAll(platform.loadSentKeys())

            val allTriggers = scheduledByReminder.values.flatten()
            dueTriggers = NotificationScheduleHelper.selectDueTriggers(
                triggers = allTriggers,
                nowMillis = nowMillis,
                sentKeys = sentTriggerKeys
            )

            if (dueTriggers.isNotEmpty()) {
                dueTriggers.forEach { sentTriggerKeys.add(it.triggerKey) }
                platform.saveSentKeys(sentTriggerKeys)
            }

            // Bersihkan pemicu yang sudah terkirim (baik dari foreground maupun background receiver)
            val updatedMap = linkedMapOf<String, List<ScheduledTrigger>>()
            for ((remId, list) in scheduledByReminder) {
                val remaining = list.filter { it.triggerKey !in sentTriggerKeys }
                if (remaining.isNotEmpty()) {
                    updatedMap[remId] = remaining
                }
            }
            scheduledByReminder.clear()
            scheduledByReminder.putAll(updatedMap)
            updateScheduledCountLocked()

            nextAlarm = NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = scheduledByReminder.values.flatten(),
                nowMillis = nowMillis,
                sentKeys = sentTriggerKeys
            )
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
            platform.sendReminderNotification(notifId, title, body, trigger.reminder)
            alert
        }

        alarmScheduler.scheduleNextAlarm(nextAlarm)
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
        alarmScheduler.scheduleNextAlarm(null)
    }

    fun formatNotificationContent(
        reminder: ReminderItem,
        offset: ReminderOffset
    ): Pair<String, String> {
        return NotificationScheduleHelper.formatNotificationContent(reminder, offset)
    }

    private fun updateScheduledCountLocked() {
        _scheduledCount.value = scheduledByReminder.values.sumOf { it.size }
    }

    companion object {
        const val POLL_INTERVAL_MILLIS = 30_000L
    }
}
