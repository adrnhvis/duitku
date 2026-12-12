package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.example.domain.AllocationEngine
import com.example.domain.ReminderEngine
import com.example.domain.model.AppDataSnapshot
import com.example.domain.model.DailyNote
import com.example.domain.model.ReminderItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class WidgetDisplayData(
    val totalTarget: Long,
    val bufferBalance: Long,
    val jajanBalance: Long,
    val todayIncome: Long,
    val todayDateIso: String,
    val updatedAtMillis: Long,
    val hasData: Boolean,
    val totalPosShortfall: Long = 0L,
    val topPositions: List<WidgetPositionItem> = emptyList(),
    val upcomingReminders: List<WidgetReminderItem> = emptyList(),
    val hasRemindersData: Boolean = false,
    val upcomingTasks: List<WidgetTaskItem> = emptyList(),
    val upcomingNotes: List<WidgetNoteItem> = emptyList(),
    val hasNotesData: Boolean = false,
    val isBalanceHidden: Boolean = false,
    val widgetThemeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val mainSummaryStyle: WidgetMainSummaryStyle = WidgetMainSummaryStyle.DAILY_TARGET
)

object WidgetSettingsBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun emitChanged() {
        _events.tryEmit(Unit)
    }
}

object WidgetSnapshotCache {
    private const val PREFS_NAME = "atur_duit_widget_cache"
    private const val KEY_TOTAL_TARGET = "total_target"
    private const val KEY_BUFFER_BALANCE = "buffer_balance"
    private const val KEY_JAJAN_BALANCE = "jajan_balance"
    private const val KEY_TODAY_INCOME = "today_income"
    private const val KEY_TODAY_DATE_ISO = "today_date_iso"
    private const val KEY_UPDATED_AT_MILLIS = "updated_at_millis"
    private const val KEY_HAS_DATA = "has_data"
    private const val KEY_TOTAL_POS_SHORTFALL = "total_pos_shortfall"
    private const val KEY_TOP_POSITIONS = "top_positions_encoded"
    private const val KEY_UPCOMING_REMINDERS = "upcoming_reminders_encoded"
    private const val KEY_UPCOMING_TASKS = "upcoming_tasks_encoded"
    private const val KEY_HAS_REMINDERS_DATA = "has_reminders_data"
    private const val KEY_UPCOMING_NOTES = "upcoming_notes_encoded"
    private const val KEY_HAS_NOTES_DATA = "has_notes_data"
    private const val KEY_BALANCE_HIDDEN = "widget_balance_hidden"
    private const val KEY_WIDGET_THEME_MODE = "widget_theme_mode"
    private const val KEY_MAIN_SUMMARY_STYLE = "widget_main_summary_style"

    private val privacyLock = Any()

    fun saveSnapshot(
        context: Context,
        snapshot: AppDataSnapshot,
        todayIso: String = AllocationEngine.todayIso(),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val todayIncome = snapshot.history
            .filter { it.dateIso == todayIso }
            .sumOf { it.income }
            .coerceAtLeast(0L)
        val totalShortfall = snapshot.positions.sumOf { it.shortfall.coerceAtLeast(0L) }
        val encodedPositions = WidgetDisplayEngine.encodePositions(
            WidgetDisplayEngine.selectTopPositions(snapshot, limit = 4)
        )

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_TOTAL_TARGET, snapshot.totalTarget)
            .putLong(KEY_BUFFER_BALANCE, snapshot.bufferBalance)
            .putLong(KEY_JAJAN_BALANCE, snapshot.jajanBalance)
            .putLong(KEY_TODAY_INCOME, todayIncome)
            .putString(KEY_TODAY_DATE_ISO, todayIso)
            .putLong(KEY_UPDATED_AT_MILLIS, nowMillis)
            .putBoolean(KEY_HAS_DATA, true)
            .putLong(KEY_TOTAL_POS_SHORTFALL, totalShortfall)
            .putString(KEY_TOP_POSITIONS, encodedPositions)
            .apply()
    }

    fun saveReminders(
        context: Context,
        reminders: List<ReminderItem>,
        todayIso: String = AllocationEngine.todayIso(),
        nowTime: String = ReminderEngine.currentTimeHm()
    ) {
        val encodedReminders = WidgetDisplayEngine.encodeReminders(
            WidgetDisplayEngine.selectUpcomingReminders(
                reminders = reminders,
                todayIso = todayIso,
                nowTime = nowTime,
                limit = 3
            )
        )
        val encodedTasks = WidgetDisplayEngine.encodeTasks(
            WidgetDisplayEngine.selectUpcomingTasksAndDeadlines(
                reminders = reminders,
                todayIso = todayIso,
                nowTime = nowTime,
                limit = 3
            )
        )
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_UPCOMING_REMINDERS, encodedReminders)
            .putString(KEY_UPCOMING_TASKS, encodedTasks)
            .putBoolean(KEY_HAS_REMINDERS_DATA, true)
            .apply()
    }

    fun saveNotes(
        context: Context,
        notes: List<DailyNote>,
        todayIso: String = AllocationEngine.todayIso()
    ) {
        val encodedNotes = WidgetDisplayEngine.encodeNotes(
            WidgetDisplayEngine.selectPinnedAndRecentNotes(
                notes = notes,
                todayIso = todayIso,
                limit = 3
            )
        )
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_UPCOMING_NOTES, encodedNotes)
            .putBoolean(KEY_HAS_NOTES_DATA, true)
            .apply()
    }

    fun readCachedDisplay(
        context: Context,
        todayIso: String = AllocationEngine.todayIso()
    ): WidgetDisplayData {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedDateIso = prefs.getString(KEY_TODAY_DATE_ISO, null) ?: todayIso
        val todayIncome = if (cachedDateIso == todayIso) {
            prefs.getLong(KEY_TODAY_INCOME, 0L)
        } else {
            0L
        }
        val topPositions = WidgetDisplayEngine.decodePositions(prefs.getString(KEY_TOP_POSITIONS, null))
        val upcomingReminders = WidgetDisplayEngine.decodeReminders(prefs.getString(KEY_UPCOMING_REMINDERS, null))
        val upcomingTasks = WidgetDisplayEngine.decodeTasks(prefs.getString(KEY_UPCOMING_TASKS, null))
        val upcomingNotes = WidgetDisplayEngine.decodeNotes(prefs.getString(KEY_UPCOMING_NOTES, null))
        return WidgetDisplayData(
            totalTarget = prefs.getLong(KEY_TOTAL_TARGET, 0L),
            bufferBalance = prefs.getLong(KEY_BUFFER_BALANCE, 0L),
            jajanBalance = prefs.getLong(KEY_JAJAN_BALANCE, 0L),
            todayIncome = todayIncome,
            todayDateIso = todayIso,
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT_MILLIS, 0L),
            hasData = prefs.getBoolean(KEY_HAS_DATA, false),
            totalPosShortfall = prefs.getLong(KEY_TOTAL_POS_SHORTFALL, 0L),
            topPositions = topPositions,
            upcomingReminders = upcomingReminders,
            hasRemindersData = prefs.getBoolean(KEY_HAS_REMINDERS_DATA, false),
            upcomingTasks = upcomingTasks,
            upcomingNotes = upcomingNotes,
            hasNotesData = prefs.getBoolean(KEY_HAS_NOTES_DATA, false),
            isBalanceHidden = prefs.getBoolean(KEY_BALANCE_HIDDEN, false),
            widgetThemeMode = WidgetThemeMode.fromKey(prefs.getString(KEY_WIDGET_THEME_MODE, null)),
            mainSummaryStyle = WidgetMainSummaryStyle.fromKey(prefs.getString(KEY_MAIN_SUMMARY_STYLE, null))
        )
    }

    fun isBalanceHidden(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BALANCE_HIDDEN, false)
    }

    fun setBalanceHidden(context: Context, hidden: Boolean) {
        synchronized(privacyLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_BALANCE_HIDDEN, hidden).commit()
        }
        WidgetSettingsBus.emitChanged()
        notifyAllWidgets(context)
    }

    fun toggleBalanceHidden(context: Context): Boolean {
        val next = synchronized(privacyLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val updated = !prefs.getBoolean(KEY_BALANCE_HIDDEN, false)
            prefs.edit().putBoolean(KEY_BALANCE_HIDDEN, updated).commit()
            updated
        }
        WidgetSettingsBus.emitChanged()
        notifyAllWidgets(context)
        return next
    }

    fun readThemeMode(context: Context): WidgetThemeMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetThemeMode.fromKey(prefs.getString(KEY_WIDGET_THEME_MODE, null))
    }

    fun setWidgetThemeMode(context: Context, mode: WidgetThemeMode) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_WIDGET_THEME_MODE, mode.key).commit()
        WidgetSettingsBus.emitChanged()
        notifyAllWidgets(context)
    }

    fun readMainSummaryStyle(context: Context): WidgetMainSummaryStyle {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetMainSummaryStyle.fromKey(prefs.getString(KEY_MAIN_SUMMARY_STYLE, null))
    }

    fun setMainSummaryStyle(context: Context, style: WidgetMainSummaryStyle) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MAIN_SUMMARY_STYLE, style.key).commit()
        WidgetSettingsBus.emitChanged()
        notifyAllWidgets(context)
    }

    fun notifyAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val mainIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitWidgetProvider::class.java))
        if (mainIds.isNotEmpty()) {
            AturDuitWidgetProvider.renderWidgets(appContext, manager, mainIds)
        }

        val compactIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitCompactWidgetProvider::class.java))
        if (compactIds.isNotEmpty()) {
            AturDuitCompactWidgetProvider.renderWidgets(appContext, manager, compactIds)
        }

        val posIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitPositionsWidgetProvider::class.java))
        if (posIds.isNotEmpty()) {
            AturDuitPositionsWidgetProvider.renderWidgets(appContext, manager, posIds)
        }

        val remIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitRemindersWidgetProvider::class.java))
        if (remIds.isNotEmpty()) {
            AturDuitRemindersWidgetProvider.renderWidgets(appContext, manager, remIds)
        }

        val taskIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitTasksWidgetProvider::class.java))
        if (taskIds.isNotEmpty()) {
            AturDuitTasksWidgetProvider.renderWidgets(appContext, manager, taskIds)
        }

        val noteIds = manager.getAppWidgetIds(ComponentName(appContext, AturDuitNotesWidgetProvider::class.java))
        if (noteIds.isNotEmpty()) {
            AturDuitNotesWidgetProvider.renderWidgets(appContext, manager, noteIds)
        }
    }

    fun notifyWidgets(context: Context) {
        notifyAllWidgets(context)
    }

    fun saveAndNotifySnapshot(context: Context, snapshot: AppDataSnapshot) {
        saveSnapshot(context, snapshot)
        notifyAllWidgets(context)
    }

    fun saveAndNotifyReminders(context: Context, reminders: List<ReminderItem>) {
        saveReminders(context, reminders)
        notifyAllWidgets(context)
    }

    fun saveAndNotifyNotes(context: Context, notes: List<DailyNote>) {
        saveNotes(context, notes)
        notifyAllWidgets(context)
    }

    fun saveAndNotifyWidgets(context: Context, snapshot: AppDataSnapshot) {
        saveAndNotifySnapshot(context, snapshot)
    }
}
