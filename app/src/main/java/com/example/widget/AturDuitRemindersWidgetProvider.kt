package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitRemindersWidgetProvider : AppWidgetProvider() {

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
        private data class RemRowIds(
            val rowId: Int,
            val titleId: Int,
            val metaId: Int,
            val badgeId: Int
        )

        private val ROW_IDS = listOf(
            RemRowIds(R.id.widget_rem_row_1, R.id.widget_rem_title_1, R.id.widget_rem_meta_1, R.id.widget_rem_badge_1),
            RemRowIds(R.id.widget_rem_row_2, R.id.widget_rem_title_2, R.id.widget_rem_meta_2, R.id.widget_rem_badge_2),
            RemRowIds(R.id.widget_rem_row_3, R.id.widget_rem_title_3, R.id.widget_rem_meta_3, R.id.widget_rem_badge_3)
        )

        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val palette = AturDuitWidgetSupport.resolvePalette(context, display.widgetThemeMode)
            val hidden = display.isBalanceHidden
            val reminders = display.upcomingReminders

            val subtitleText = when {
                !display.hasRemindersData -> "Ketuk segarkan untuk memuat hutang"
                reminders.isEmpty() -> "Semua hutang & piutang lunas"
                else -> "${reminders.size} hutang/piutang terdekat"
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit_reminders)

                views.setInt(R.id.widget_rem_root, "setBackgroundResource", palette.cardBgRes)
                views.setTextColor(R.id.widget_rem_title, palette.textPrimary)
                views.setTextColor(R.id.widget_rem_subtitle, palette.textSecondary)
                views.setTextColor(R.id.widget_rem_empty_text, palette.textSecondary)
                views.setTextViewText(R.id.widget_rem_subtitle, subtitleText)

                AturDuitWidgetSupport.applyPrivacyAndRefreshButtons(
                    views = views,
                    privacyBtnId = R.id.widget_rem_privacy_btn,
                    refreshBtnId = R.id.widget_rem_refresh_btn,
                    isHidden = hidden,
                    palette = palette,
                    providerClass = AturDuitRemindersWidgetProvider::class.java,
                    context = context,
                    privacyRequestCode = 405,
                    refreshRequestCode = 404
                )

                if (reminders.isEmpty()) {
                    views.setViewVisibility(R.id.widget_rem_empty_text, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_rem_empty_text, View.GONE)
                }

                ROW_IDS.forEachIndexed { index, ids ->
                    val item = reminders.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(ids.rowId, View.GONE)
                    } else {
                        views.setViewVisibility(ids.rowId, View.VISIBLE)
                        views.setInt(ids.rowId, "setBackgroundResource", palette.pillBgRes)
                        views.setTextColor(ids.titleId, palette.textPrimary)
                        views.setTextColor(ids.metaId, palette.textSecondary)

                        views.setTextViewText(ids.titleId, item.title)
                        val meta = if (item.amount != null && item.amount > 0L) {
                            "${item.typeLabel} • ${WidgetDisplayEngine.formatMoney(item.amount, hidden)}"
                        } else {
                            item.typeLabel
                        }
                        views.setTextViewText(ids.metaId, meta)
                        views.setTextViewText(ids.badgeId, item.dueBadgeText)
                        views.setTextColor(
                            ids.badgeId,
                            if (item.isOverdue) palette.accentRed else palette.accentAmber
                        )

                        views.setOnClickPendingIntent(
                            ids.rowId,
                            AturDuitWidgetSupport.buildLaunchPendingIntent(
                                context = context,
                                requestCode = 410 + index,
                                action = if (item.isDebtOrReceivable) {
                                    AturDuitWidgetSupport.LAUNCH_DEBTS
                                } else {
                                    AturDuitWidgetSupport.LAUNCH_REMINDERS
                                }
                            )
                        )
                    }
                }

                views.setOnClickPendingIntent(
                    R.id.widget_rem_root,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 401,
                        action = AturDuitWidgetSupport.LAUNCH_DEBTS
                    )
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
