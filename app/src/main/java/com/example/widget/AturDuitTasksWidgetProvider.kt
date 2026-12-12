package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitTasksWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        AturDuitWidgetSupport.handleOnUpdate(
            context = context,
            appWidgetManager = appWidgetManager,
            appWidgetIds = appWidgetIds,
            receiver = this,
            renderBlock = ::renderWidgets
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        AturDuitWidgetSupport.handleActionBroadcast(context, intent, this)
    }

    companion object {
        private data class TaskRowIds(
            val rowId: Int,
            val titleId: Int,
            val metaId: Int,
            val doneBtnId: Int
        )

        private val ROW_IDS = listOf(
            TaskRowIds(R.id.widget_task_row_1, R.id.widget_task_title_1, R.id.widget_task_meta_1, R.id.widget_task_done_btn_1),
            TaskRowIds(R.id.widget_task_row_2, R.id.widget_task_title_2, R.id.widget_task_meta_2, R.id.widget_task_done_btn_2),
            TaskRowIds(R.id.widget_task_row_3, R.id.widget_task_title_3, R.id.widget_task_meta_3, R.id.widget_task_done_btn_3)
        )

        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val palette = AturDuitWidgetSupport.resolvePalette(context, display.widgetThemeMode)
            val tasks = display.upcomingTasks

            val subtitleText = when {
                !display.hasRemindersData -> "Ketuk segarkan untuk memuat tugas"
                tasks.isEmpty() -> "Semua tugas & deadline selesai"
                else -> "${tasks.size} tugas/deadline terdekat"
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit_tasks)

                views.setInt(R.id.widget_tasks_root, "setBackgroundResource", palette.cardBgRes)
                views.setTextColor(R.id.widget_tasks_title, palette.textPrimary)
                views.setTextColor(R.id.widget_tasks_subtitle, palette.textSecondary)
                views.setTextColor(R.id.widget_tasks_empty_text, palette.textSecondary)
                views.setTextViewText(R.id.widget_tasks_subtitle, subtitleText)

                AturDuitWidgetSupport.applyRefreshButton(
                    views = views,
                    refreshBtnId = R.id.widget_tasks_refresh_btn,
                    palette = palette,
                    providerClass = AturDuitTasksWidgetProvider::class.java,
                    context = context,
                    refreshRequestCode = 504
                )

                if (tasks.isEmpty()) {
                    views.setViewVisibility(R.id.widget_tasks_empty_text, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_tasks_empty_text, View.GONE)
                }

                ROW_IDS.forEachIndexed { index, ids ->
                    val item = tasks.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(ids.rowId, View.GONE)
                    } else {
                        views.setViewVisibility(ids.rowId, View.VISIBLE)
                        views.setInt(ids.rowId, "setBackgroundResource", palette.pillBgRes)
                        views.setTextColor(ids.titleId, palette.textPrimary)
                        views.setTextColor(
                            ids.metaId,
                            if (item.isOverdue) palette.accentRed else palette.textSecondary
                        )
                        views.setInt(ids.doneBtnId, "setColorFilter", palette.accentGreen)

                        views.setTextViewText(ids.titleId, item.title)
                        views.setTextViewText(ids.metaId, "${item.typeLabel} • ${item.dueBadgeText}")

                        views.setOnClickPendingIntent(
                            ids.rowId,
                            AturDuitWidgetSupport.buildLaunchPendingIntent(
                                context = context,
                                requestCode = 510 + index,
                                action = AturDuitWidgetSupport.LAUNCH_REMINDERS
                            )
                        )
                        views.setOnClickPendingIntent(
                            ids.doneBtnId,
                            AturDuitWidgetSupport.buildTaskTogglePendingIntent(
                                context = context,
                                taskId = item.id,
                                requestCode = 520 + index
                            )
                        )
                    }
                }

                views.setOnClickPendingIntent(
                    R.id.widget_tasks_root,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 501,
                        action = AturDuitWidgetSupport.LAUNCH_REMINDERS
                    )
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
