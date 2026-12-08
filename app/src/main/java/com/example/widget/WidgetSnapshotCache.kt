package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.example.domain.AllocationEngine
import com.example.domain.model.AppDataSnapshot

data class WidgetDisplayData(
    val totalTarget: Long,
    val bufferBalance: Long,
    val jajanBalance: Long,
    val todayIncome: Long,
    val todayDateIso: String,
    val updatedAtMillis: Long,
    val hasData: Boolean
)

object WidgetSnapshotCache {
    private const val PREFS_NAME = "atur_duit_widget_cache"
    private const val KEY_TOTAL_TARGET = "total_target"
    private const val KEY_BUFFER_BALANCE = "buffer_balance"
    private const val KEY_JAJAN_BALANCE = "jajan_balance"
    private const val KEY_TODAY_INCOME = "today_income"
    private const val KEY_TODAY_DATE_ISO = "today_date_iso"
    private const val KEY_UPDATED_AT_MILLIS = "updated_at_millis"
    private const val KEY_HAS_DATA = "has_data"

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

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_TOTAL_TARGET, snapshot.totalTarget)
            .putLong(KEY_BUFFER_BALANCE, snapshot.bufferBalance)
            .putLong(KEY_JAJAN_BALANCE, snapshot.jajanBalance)
            .putLong(KEY_TODAY_INCOME, todayIncome)
            .putString(KEY_TODAY_DATE_ISO, todayIso)
            .putLong(KEY_UPDATED_AT_MILLIS, nowMillis)
            .putBoolean(KEY_HAS_DATA, true)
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
        return WidgetDisplayData(
            totalTarget = prefs.getLong(KEY_TOTAL_TARGET, 0L),
            bufferBalance = prefs.getLong(KEY_BUFFER_BALANCE, 0L),
            jajanBalance = prefs.getLong(KEY_JAJAN_BALANCE, 0L),
            todayIncome = todayIncome,
            todayDateIso = todayIso,
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT_MILLIS, 0L),
            hasData = prefs.getBoolean(KEY_HAS_DATA, false)
        )
    }

    fun notifyWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, AturDuitWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) {
            AturDuitWidgetProvider.renderWidgets(appContext, manager, ids)
        }
    }

    fun saveAndNotifyWidgets(context: Context, snapshot: AppDataSnapshot) {
        saveSnapshot(context, snapshot)
        notifyWidgets(context)
    }
}
