package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitPositionsWidgetProvider : AppWidgetProvider() {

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
        private data class PosRowIds(
            val rowId: Int,
            val nameId: Int,
            val amountId: Int,
            val statusId: Int
        )

        private val ROW_IDS = listOf(
            PosRowIds(R.id.widget_pos_row_1, R.id.widget_pos_name_1, R.id.widget_pos_amount_1, R.id.widget_pos_status_1),
            PosRowIds(R.id.widget_pos_row_2, R.id.widget_pos_name_2, R.id.widget_pos_amount_2, R.id.widget_pos_status_2),
            PosRowIds(R.id.widget_pos_row_3, R.id.widget_pos_name_3, R.id.widget_pos_amount_3, R.id.widget_pos_status_3),
            PosRowIds(R.id.widget_pos_row_4, R.id.widget_pos_name_4, R.id.widget_pos_amount_4, R.id.widget_pos_status_4)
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
            val positions = display.topPositions

            val subtitleText = when {
                !display.hasData -> "Ketuk segarkan untuk memuat Pos"
                display.totalPosShortfall <= 0L -> "Semua Pos prioritas aman"
                else -> "Total kurang ${WidgetDisplayEngine.formatMoney(display.totalPosShortfall, hidden)}"
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit_positions)

                views.setInt(R.id.widget_pos_root, "setBackgroundResource", palette.cardBgRes)
                views.setTextColor(R.id.widget_pos_title, palette.textPrimary)
                views.setTextColor(R.id.widget_pos_subtitle, palette.textSecondary)
                views.setTextColor(R.id.widget_pos_empty_text, palette.textSecondary)
                views.setTextViewText(R.id.widget_pos_subtitle, subtitleText)

                AturDuitWidgetSupport.applyPrivacyAndRefreshButtons(
                    views = views,
                    privacyBtnId = R.id.widget_pos_privacy_btn,
                    refreshBtnId = R.id.widget_pos_refresh_btn,
                    isHidden = hidden,
                    palette = palette,
                    providerClass = AturDuitPositionsWidgetProvider::class.java,
                    context = context,
                    privacyRequestCode = 305,
                    refreshRequestCode = 304
                )

                if (positions.isEmpty()) {
                    views.setViewVisibility(R.id.widget_pos_empty_text, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_pos_empty_text, View.GONE)
                }

                ROW_IDS.forEachIndexed { index, ids ->
                    val item = positions.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(ids.rowId, View.GONE)
                    } else {
                        views.setViewVisibility(ids.rowId, View.VISIBLE)
                        views.setInt(ids.rowId, "setBackgroundResource", palette.pillBgRes)
                        views.setTextColor(ids.nameId, palette.textPrimary)
                        views.setTextColor(ids.amountId, palette.textSecondary)

                        views.setTextViewText(ids.nameId, item.name)
                        val collectedStr = WidgetDisplayEngine.formatMoney(item.currentAmount, hidden)
                        val targetStr = WidgetDisplayEngine.formatMoney(item.targetAmount, hidden)
                        views.setTextViewText(ids.amountId, "Saldo $collectedStr • Target $targetStr/hr")

                        if (item.shortfall <= 0L) {
                            views.setTextViewText(ids.statusId, "Aman")
                            views.setTextColor(ids.statusId, palette.accentGreen)
                        } else {
                            val shortStr = WidgetDisplayEngine.formatMoney(item.shortfall, hidden)
                            views.setTextViewText(ids.statusId, "Kurang $shortStr")
                            views.setTextColor(ids.statusId, palette.accentAmber)
                        }

                        views.setOnClickPendingIntent(
                            ids.rowId,
                            AturDuitWidgetSupport.buildLaunchPendingIntent(
                                context = context,
                                requestCode = 310 + index,
                                action = AturDuitWidgetSupport.LAUNCH_POSITIONS
                            )
                        )
                    }
                }

                views.setOnClickPendingIntent(
                    R.id.widget_pos_root,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 301,
                        action = AturDuitWidgetSupport.LAUNCH_POSITIONS
                    )
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
