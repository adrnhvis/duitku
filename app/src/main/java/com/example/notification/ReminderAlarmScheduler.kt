package com.example.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import com.example.data.local.AppDatabase
import com.example.domain.ReminderEngine
import com.example.widget.WidgetSnapshotCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Penjadwal alarm sistem Android menggunakan AlarmManager (`setExactAndAllowWhileIdle` bila diizinkan,
 * atau fallback ke `setAndAllowWhileIdle` jika izin alarm tepat waktu belum diaktifkan)
 * agar notifikasi pengingat tetap terkirim tepat waktu ketika aplikasi ditutup.
 */
class AndroidReminderAlarmScheduler(
    private val context: Context
) : ReminderAlarmScheduler {

    private val appContext = context.applicationContext
    private val alarmManager: AlarmManager?
        get() = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun isExactAlarmSettingSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    override fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    override fun scheduleNextAlarm(trigger: ScheduledTrigger?) {
        val manager = alarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext)
        runCatching { manager.cancel(pendingIntent) }

        if (trigger == null) return

        val triggerAtMillis = maxOf(trigger.triggerMillis, System.currentTimeMillis() + 250L)
        if (canScheduleExactAlarms()) {
            try {
                AlarmManagerCompat.setExactAndAllowWhileIdle(
                    manager,
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fallback ke alarm hemat daya bila izin dicabut di runtime
            } catch (_: Exception) {
                // Fallback ke alarm hemat daya
            }
        }

        runCatching {
            AlarmManagerCompat.setAndAllowWhileIdle(
                manager,
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    companion object {
        const val ACTION_REMINDER_ALARM = "com.example.notification.ACTION_REMINDER_ALARM"
        private const val ALARM_REQUEST_CODE = 42071

        fun buildAlarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context.applicationContext, ReminderAlarmReceiver::class.java).apply {
                action = ACTION_REMINDER_ALARM
            }
            return PendingIntent.getBroadcast(
                context.applicationContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/**
 * Penerima alarm latar belakang saat waktu pengingat tiba meskipun aplikasi ditutup.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                BackgroundReminderProcessor.processDueAndScheduleNext(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Penerima event perangkat menyala kembali (BOOT_COMPLETED), update aplikasi,
 * serta perubahan jam/zona waktu agar semua jadwal pengingat aktif otomatis dipulihkan.
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                BackgroundReminderProcessor.processDueAndScheduleNext(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}

internal object BackgroundReminderProcessor {

    suspend fun processDueAndScheduleNext(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        val dao = AppDatabase.getInstance(appContext).appDao()
        val reminderEntities = dao.getRemindersOnce()
        val reminders = reminderEntities.map { entity ->
            ReminderEngine.fromStorage(
                id = entity.id,
                jenisKey = entity.jenis,
                judul = entity.judul,
                catatan = entity.catatan,
                tanggalJatuhTempo = entity.tanggalJatuhTempo,
                jam = entity.jam,
                prioritasKey = entity.prioritas,
                statusKey = entity.status,
                pengulanganKey = entity.pengulangan,
                daftarPengingatJson = entity.daftarPengingatJson,
                namaOrang = entity.namaOrang,
                nominalTotal = entity.nominalTotal,
                riwayatPembayaranJson = entity.riwayatPembayaranJson,
                createdAtMillis = entity.createdAtMillis
            )
        }

        val platform = AndroidNotificationPlatformAdapter(appContext)
        val scheduler = AndroidReminderAlarmScheduler(appContext)

        val dueToSend: List<ScheduledTrigger>
        val nextUpcoming: ScheduledTrigger?

        synchronized(NotificationTriggerStore.lock) {
            val sentKeys = platform.loadSentKeys().toMutableSet()
            val allTriggers = NotificationScheduleHelper.collectAllPendingTriggers(reminders, sentKeys)
            dueToSend = NotificationScheduleHelper.selectDueTriggers(
                triggers = allTriggers,
                nowMillis = nowMillis,
                sentKeys = sentKeys
            )
            if (dueToSend.isNotEmpty()) {
                dueToSend.forEach { sentKeys.add(it.triggerKey) }
                platform.saveSentKeys(sentKeys)
            }
            nextUpcoming = NotificationScheduleHelper.selectNextUpcomingTrigger(
                triggers = allTriggers,
                nowMillis = nowMillis,
                sentKeys = sentKeys
            )
        }

        dueToSend.forEach { trigger ->
            val (title, body) = NotificationScheduleHelper.formatNotificationContent(
                reminder = trigger.reminder,
                offset = trigger.offset
            )
            platform.sendReminderNotification(
                notificationId = trigger.triggerKey.hashCode(),
                title = title,
                body = body,
                reminder = trigger.reminder
            )
        }

        scheduler.scheduleNextAlarm(nextUpcoming)
        runCatching { dao.updateLastReminderCheckMillis(nowMillis) }
        runCatching { WidgetSnapshotCache.saveAndNotifyReminders(appContext, reminders) }
    }
}
