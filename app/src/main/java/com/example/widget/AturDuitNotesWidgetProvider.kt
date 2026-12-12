package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.domain.AllocationEngine

class AturDuitNotesWidgetProvider : AppWidgetProvider() {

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
        private data class NoteRowIds(
            val rowId: Int,
            val pinId: Int,
            val titleId: Int,
            val previewId: Int,
            val badgeId: Int
        )

        private val ROW_IDS = listOf(
            NoteRowIds(R.id.widget_note_row_1, R.id.widget_note_pin_1, R.id.widget_note_title_1, R.id.widget_note_preview_1, R.id.widget_note_badge_1),
            NoteRowIds(R.id.widget_note_row_2, R.id.widget_note_pin_2, R.id.widget_note_title_2, R.id.widget_note_preview_2, R.id.widget_note_badge_2),
            NoteRowIds(R.id.widget_note_row_3, R.id.widget_note_pin_3, R.id.widget_note_title_3, R.id.widget_note_preview_3, R.id.widget_note_badge_3)
        )

        fun renderWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val todayIso = AllocationEngine.todayIso()
            val display = WidgetSnapshotCache.readCachedDisplay(context, todayIso)
            val palette = AturDuitWidgetSupport.resolvePalette(context, display.widgetThemeMode)
            val notes = display.upcomingNotes
            val pinnedCount = notes.count { it.isPinned }

            val subtitleText = when {
                !display.hasNotesData -> "Ketuk segarkan untuk memuat catatan"
                notes.isEmpty() -> "Belum ada catatan tersimpan"
                pinnedCount > 0 -> "$pinnedCount disematkan • ${notes.size} catatan"
                else -> "${notes.size} catatan terbaru"
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_atur_duit_notes)

                views.setInt(R.id.widget_notes_root, "setBackgroundResource", palette.cardBgRes)
                views.setTextColor(R.id.widget_notes_title, palette.textPrimary)
                views.setTextColor(R.id.widget_notes_subtitle, palette.textSecondary)
                views.setTextColor(R.id.widget_notes_empty_text, palette.textSecondary)
                views.setTextViewText(R.id.widget_notes_subtitle, subtitleText)

                views.setInt(R.id.widget_notes_add_btn, "setBackgroundResource", palette.primaryBtnBgRes)
                views.setTextColor(R.id.widget_notes_add_btn, palette.primaryBtnText)
                views.setOnClickPendingIntent(
                    R.id.widget_notes_add_btn,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 602,
                        action = AturDuitWidgetSupport.LAUNCH_QUICK_NOTE
                    )
                )

                AturDuitWidgetSupport.applyRefreshButton(
                    views = views,
                    refreshBtnId = R.id.widget_notes_refresh_btn,
                    palette = palette,
                    providerClass = AturDuitNotesWidgetProvider::class.java,
                    context = context,
                    refreshRequestCode = 604
                )

                if (notes.isEmpty()) {
                    views.setViewVisibility(R.id.widget_notes_empty_text, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_notes_empty_text, View.GONE)
                }

                ROW_IDS.forEachIndexed { index, ids ->
                    val item = notes.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(ids.rowId, View.GONE)
                    } else {
                        views.setViewVisibility(ids.rowId, View.VISIBLE)
                        views.setInt(ids.rowId, "setBackgroundResource", palette.pillBgRes)
                        views.setTextColor(ids.titleId, palette.textPrimary)
                        views.setTextColor(ids.previewId, palette.textSecondary)
                        views.setTextColor(ids.badgeId, palette.accentBlue)

                        if (item.isPinned) {
                            views.setViewVisibility(ids.pinId, View.VISIBLE)
                            views.setInt(ids.pinId, "setColorFilter", palette.accentAmber)
                        } else {
                            views.setViewVisibility(ids.pinId, View.GONE)
                        }

                        views.setTextViewText(ids.titleId, item.title)
                        views.setTextViewText(ids.previewId, item.preview)
                        views.setTextViewText(ids.badgeId, "${item.categoryLabel} • ${item.dateBadgeText}")

                        views.setOnClickPendingIntent(
                            ids.rowId,
                            AturDuitWidgetSupport.buildLaunchPendingIntent(
                                context = context,
                                requestCode = 610 + index,
                                action = AturDuitWidgetSupport.LAUNCH_NOTES
                            )
                        )
                    }
                }

                views.setOnClickPendingIntent(
                    R.id.widget_notes_root,
                    AturDuitWidgetSupport.buildLaunchPendingIntent(
                        context = context,
                        requestCode = 601,
                        action = AturDuitWidgetSupport.LAUNCH_NOTES
                    )
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
