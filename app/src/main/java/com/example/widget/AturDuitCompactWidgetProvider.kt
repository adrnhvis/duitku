package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitCompactWidgetProvider : AppWidgetProvider() {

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
        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val palette = AturDuitWidgetSupport.resolvePalette(context, display.widgetThemeMode)
            val hidden = display.isBalanceHidden

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit_compact)

                views.setInt(R.id.widget_compact_root, "setBackgroundResource", palette.cardBgRes)
                views.setInt(R.id.widget_compact_btn_income, "setBackgroundResource", palette.primaryBtnBgRes)
                views.setInt(R.id.widget_compact_btn_expense, "setBackgroundResource", palette.secondaryBtnBgRes)
                views.setInt(R.id.widget_compact_btn_ai, "setBackgroundResource", palette.secondaryBtnBgRes)

                views.setTextColor(R.id.widget_compact_label, palette.textSecondary)
                views.setTextColor(R.id.widget_compact_balance, palette.accentAmber)
                views.setTextColor(R.id.widget_compact_btn_income, palette.primaryBtnText)
                views.setTextColor(R.id.widget_compact_btn_expense, palette.secondaryBtnText)
                views.setTextColor(R.id.widget_compact_btn_ai, palette.accentBlue)

                views.setTextViewText(
                    R.id.widget_compact_balance,
                    WidgetDisplayEngine.formatMoney(display.jajanBalance, hidden)
                )

                AturDuitWidgetSupport.applyPrivacyAndRefreshButtons(
                    views = views,
                    privacyBtnId = R.id.widget_compact_privacy_btn,
                    refreshBtnId = R.id.widget_compact_refresh_btn,
                    isHidden = hidden,
                    palette = palette,
                    providerClass = AturDuitCompactWidgetProvider::class.java,
                    context = context,
                    privacyRequestCode = 205,
                    refreshRequestCode = 204
                )

                views.setOnClickPendingIntent(
                    R.id.widget_compact_root,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 201,
                        action = AturDuitWidgetSupport.LAUNCH_HOME
                    )
                )
                views.setOnClickPendingIntent(
                    R.id.widget_compact_btn_income,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 202,
                        action = AturDuitWidgetSupport.LAUNCH_QUICK_INCOME
                    )
                )
                views.setOnClickPendingIntent(
                    R.id.widget_compact_btn_expense,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 203,
                        action = AturDuitWidgetSupport.LAUNCH_QUICK_EXPENSE
                    )
                )
                views.setOnClickPendingIntent(
                    R.id.widget_compact_btn_ai,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 206,
                        action = AturDuitWidgetSupport.LAUNCH_QUICK_AI
                    )
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
