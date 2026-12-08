package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.repository.AturDuitRepository
import com.example.domain.AllocationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AturDuitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        renderWidgets(appContext, appWidgetManager, appWidgetIds)

        val cached = WidgetSnapshotCache.readCachedDisplay(appContext)
        if (!cached.hasData || cached.todayDateIso != AllocationEngine.todayIso()) {
            refreshFromDatabaseAsync(appContext, appWidgetIds)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, AturDuitWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                refreshFromDatabaseAsync(appContext, ids)
            }
        }
    }

    private fun refreshFromDatabaseAsync(context: Context, widgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = AturDuitRepository(AppDatabase.getInstance(context))
                val snapshot = repo.getSnapshotOnce()
                WidgetSnapshotCache.saveSnapshot(context, snapshot)
                val manager = AppWidgetManager.getInstance(context)
                renderWidgets(context, manager, widgetIds)
            } catch (_: Exception) {
                val manager = AppWidgetManager.getInstance(context)
                renderWidgets(context, manager, widgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.example.widget.ACTION_REFRESH"
        const val EXTRA_WIDGET_ACTION = "extra_widget_action"
        const val LAUNCH_HOME = "open_home"
        const val LAUNCH_QUICK_INCOME = "quick_income"
        const val LAUNCH_QUICK_EXPENSE = "quick_expense"

        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val friendlyDate = AllocationEngine.formatFriendlyDate(todayIso)

            val progressText = when {
                !display.hasData -> "Ketuk segarkan untuk memuat saldo"
                display.totalTarget <= 0L && display.todayIncome <= 0L ->
                    "Hari ini belum ada pemasukan"
                display.totalTarget <= 0L ->
                    "Masuk hari ini ${AllocationEngine.formatRupiah(display.todayIncome)}"
                display.todayIncome <= 0L ->
                    "Target harian ${AllocationEngine.formatRupiah(display.totalTarget)} • Belum dicatat"
                display.todayIncome >= display.totalTarget ->
                    "Hari ini ${AllocationEngine.formatRupiah(display.todayIncome)} • Target terpenuhi"
                else -> {
                    val kur = display.totalTarget - display.todayIncome
                    "Hari ini ${AllocationEngine.formatRupiah(display.todayIncome)} • Kurang ${AllocationEngine.formatRupiah(kur)}"
                }
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit)
                views.setTextViewText(R.id.widget_subtitle_text, friendlyDate)
                views.setTextViewText(
                    R.id.widget_buffer_balance,
                    AllocationEngine.formatRupiah(display.bufferBalance)
                )
                views.setTextViewText(
                    R.id.widget_jajan_balance,
                    AllocationEngine.formatRupiah(display.jajanBalance)
                )
                views.setTextViewText(R.id.widget_today_progress_text, progressText)

                views.setOnClickPendingIntent(
                    R.id.widget_root_container,
                    buildLaunchPendingIntent(context, requestCode = 101, action = LAUNCH_HOME)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_quick_income,
                    buildLaunchPendingIntent(context, requestCode = 102, action = LAUNCH_QUICK_INCOME)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_quick_expense,
                    buildLaunchPendingIntent(context, requestCode = 103, action = LAUNCH_QUICK_EXPENSE)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_refresh_btn,
                    buildRefreshPendingIntent(context)
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildLaunchPendingIntent(
            context: Context,
            requestCode: Int,
            action: String
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WIDGET_ACTION, action)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildRefreshPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, AturDuitWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            return PendingIntent.getBroadcast(
                context,
                104,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
