package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitWidgetProvider : AppWidgetProvider() {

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
        const val ACTION_REFRESH = AturDuitWidgetSupport.ACTION_REFRESH
        const val ACTION_TOGGLE_PRIVACY = AturDuitWidgetSupport.ACTION_TOGGLE_PRIVACY
        const val EXTRA_WIDGET_ACTION = AturDuitWidgetSupport.EXTRA_WIDGET_ACTION
        const val LAUNCH_HOME = AturDuitWidgetSupport.LAUNCH_HOME
        const val LAUNCH_QUICK_INCOME = AturDuitWidgetSupport.LAUNCH_QUICK_INCOME
        const val LAUNCH_QUICK_EXPENSE = AturDuitWidgetSupport.LAUNCH_QUICK_EXPENSE
        const val LAUNCH_QUICK_AI = AturDuitWidgetSupport.LAUNCH_QUICK_AI
        const val LAUNCH_POSITIONS = AturDuitWidgetSupport.LAUNCH_POSITIONS
        const val LAUNCH_REMINDERS = AturDuitWidgetSupport.LAUNCH_REMINDERS
        const val LAUNCH_DEBTS = AturDuitWidgetSupport.LAUNCH_DEBTS

        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val friendlyDate = AllocationEngine.formatFriendlyDate(todayIso)
            val palette = AturDuitWidgetSupport.resolvePalette(context, display.widgetThemeMode)
            val hidden = display.isBalanceHidden

            val summaryText = when {
                !display.hasData -> "Ketuk segarkan untuk memuat saldo"
                display.mainSummaryStyle == WidgetMainSummaryStyle.POS_SHORTFALL -> {
                    if (display.totalPosShortfall <= 0L) {
                        "Semua Pos prioritas aman (kurang Rp 0)"
                    } else {
                        "Total kekurangan Pos ${WidgetDisplayEngine.formatMoney(display.totalPosShortfall, hidden)}"
                    }
                }
                display.totalTarget <= 0L && display.todayIncome <= 0L ->
                    "Hari ini belum ada pemasukan"
                display.totalTarget <= 0L ->
                    "Masuk hari ini ${WidgetDisplayEngine.formatMoney(display.todayIncome, hidden)}"
                display.todayIncome <= 0L ->
                    "Target harian ${WidgetDisplayEngine.formatMoney(display.totalTarget, hidden)} • Belum dicatat"
                display.todayIncome >= display.totalTarget ->
                    "Hari ini ${WidgetDisplayEngine.formatMoney(display.todayIncome, hidden)} • Target terpenuhi"
                else -> {
                    val kur = display.totalTarget - display.todayIncome
                    "Hari ini ${WidgetDisplayEngine.formatMoney(display.todayIncome, hidden)} • Kurang ${WidgetDisplayEngine.formatMoney(kur, hidden)}"
                }
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit)

                views.setInt(R.id.widget_root_container, "setBackgroundResource", palette.cardBgRes)
                views.setInt(R.id.widget_buffer_card, "setBackgroundResource", palette.pillBgRes)
                views.setInt(R.id.widget_jajan_card, "setBackgroundResource", palette.pillBgRes)
                views.setInt(R.id.widget_btn_quick_income, "setBackgroundResource", palette.primaryBtnBgRes)
                views.setInt(R.id.widget_btn_quick_expense, "setBackgroundResource", palette.secondaryBtnBgRes)

                views.setTextColor(R.id.widget_title_text, palette.textPrimary)
                views.setTextColor(R.id.widget_subtitle_text, palette.textSecondary)
                views.setTextColor(R.id.widget_buffer_label, palette.textSecondary)
                views.setTextColor(R.id.widget_jajan_label, palette.textSecondary)
                views.setTextColor(R.id.widget_buffer_balance, palette.accentGreen)
                views.setTextColor(R.id.widget_jajan_balance, palette.accentAmber)
                views.setTextColor(R.id.widget_today_progress_text, palette.textSecondary)
                views.setTextColor(R.id.widget_btn_quick_income, palette.primaryBtnText)
                views.setTextColor(R.id.widget_btn_quick_expense, palette.secondaryBtnText)

                views.setTextViewText(R.id.widget_subtitle_text, friendlyDate)
                views.setTextViewText(
                    R.id.widget_buffer_balance,
                    WidgetDisplayEngine.formatMoney(display.bufferBalance, hidden)
                )
                views.setTextViewText(
                    R.id.widget_jajan_balance,
                    WidgetDisplayEngine.formatMoney(display.jajanBalance, hidden)
                )
                views.setTextViewText(R.id.widget_today_progress_text, summaryText)

                AturDuitWidgetSupport.applyPrivacyAndRefreshButtons(
                    views = views,
                    privacyBtnId = R.id.widget_privacy_btn,
                    refreshBtnId = R.id.widget_refresh_btn,
                    isHidden = hidden,
                    palette = palette,
                    providerClass = AturDuitWidgetProvider::class.java,
                    context = context,
                    privacyRequestCode = 105,
                    refreshRequestCode = 104
                )

                views.setOnClickPendingIntent(
                    R.id.widget_root_container,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(context, requestCode = 101, action = LAUNCH_HOME)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_quick_income,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(context, requestCode = 102, action = LAUNCH_QUICK_INCOME)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_btn_quick_expense,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(context, requestCode = 103, action = LAUNCH_QUICK_EXPENSE)
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
