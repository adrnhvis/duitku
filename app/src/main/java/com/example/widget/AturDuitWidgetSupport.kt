package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.repository.AturDuitRepository
import com.example.domain.AllocationEngine
import com.example.domain.model.ReminderStatus
import com.example.notification.BackgroundReminderProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class ResolvedWidgetPalette(
    val cardBgRes: Int,
    val pillBgRes: Int,
    val primaryBtnBgRes: Int,
    val secondaryBtnBgRes: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accentGreen: Int,
    val accentAmber: Int,
    val accentRed: Int,
    val accentBlue: Int,
    val primaryBtnText: Int,
    val secondaryBtnText: Int
)

object AturDuitWidgetSupport {
    const val ACTION_REFRESH = "com.example.widget.ACTION_REFRESH"
    const val ACTION_TOGGLE_PRIVACY = "com.example.widget.ACTION_TOGGLE_PRIVACY"
    const val ACTION_TOGGLE_TASK_DONE = "com.example.widget.ACTION_TOGGLE_TASK_DONE"
    const val EXTRA_WIDGET_ACTION = "extra_widget_action"
    const val EXTRA_TASK_ID = "extra_task_id"

    const val LAUNCH_HOME = "open_home"
    const val LAUNCH_QUICK_INCOME = "quick_income"
    const val LAUNCH_QUICK_EXPENSE = "quick_expense"
    const val LAUNCH_QUICK_AI = "quick_ai"
    const val LAUNCH_POSITIONS = "open_positions"
    const val LAUNCH_REMINDERS = "open_reminders"
    const val LAUNCH_DEBTS = "open_debts"
    const val LAUNCH_NOTES = "open_notes"
    const val LAUNCH_QUICK_NOTE = "quick_note"

    fun resolvePalette(context: Context, themeMode: WidgetThemeMode): ResolvedWidgetPalette {
        return when (themeMode) {
            WidgetThemeMode.SYSTEM -> ResolvedWidgetPalette(
                cardBgRes = R.drawable.bg_widget_card,
                pillBgRes = R.drawable.bg_widget_pill,
                primaryBtnBgRes = R.drawable.bg_widget_btn_primary,
                secondaryBtnBgRes = R.drawable.bg_widget_btn_secondary,
                textPrimary = ContextCompat.getColor(context, R.color.widget_text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.widget_text_secondary),
                accentGreen = ContextCompat.getColor(context, R.color.widget_accent_green),
                accentAmber = ContextCompat.getColor(context, R.color.widget_accent_amber),
                accentRed = ContextCompat.getColor(context, R.color.widget_accent_red),
                accentBlue = ContextCompat.getColor(context, R.color.widget_accent_blue),
                primaryBtnText = ContextCompat.getColor(context, R.color.widget_btn_primary_text),
                secondaryBtnText = ContextCompat.getColor(context, R.color.widget_btn_secondary_text)
            )
            WidgetThemeMode.LIGHT -> ResolvedWidgetPalette(
                cardBgRes = R.drawable.bg_widget_card_light,
                pillBgRes = R.drawable.bg_widget_pill_light,
                primaryBtnBgRes = R.drawable.bg_widget_btn_primary_light,
                secondaryBtnBgRes = R.drawable.bg_widget_btn_secondary_light,
                textPrimary = ContextCompat.getColor(context, R.color.widget_light_text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.widget_light_text_secondary),
                accentGreen = ContextCompat.getColor(context, R.color.widget_light_accent_green),
                accentAmber = ContextCompat.getColor(context, R.color.widget_light_accent_amber),
                accentRed = ContextCompat.getColor(context, R.color.widget_light_accent_red),
                accentBlue = ContextCompat.getColor(context, R.color.widget_light_accent_blue),
                primaryBtnText = ContextCompat.getColor(context, R.color.widget_light_btn_primary_text),
                secondaryBtnText = ContextCompat.getColor(context, R.color.widget_light_btn_secondary_text)
            )
            WidgetThemeMode.DARK -> ResolvedWidgetPalette(
                cardBgRes = R.drawable.bg_widget_card_dark,
                pillBgRes = R.drawable.bg_widget_pill_dark,
                primaryBtnBgRes = R.drawable.bg_widget_btn_primary_dark,
                secondaryBtnBgRes = R.drawable.bg_widget_btn_secondary_dark,
                textPrimary = ContextCompat.getColor(context, R.color.widget_dark_text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.widget_dark_text_secondary),
                accentGreen = ContextCompat.getColor(context, R.color.widget_dark_accent_green),
                accentAmber = ContextCompat.getColor(context, R.color.widget_dark_accent_amber),
                accentRed = ContextCompat.getColor(context, R.color.widget_dark_accent_red),
                accentBlue = ContextCompat.getColor(context, R.color.widget_dark_accent_blue),
                primaryBtnText = ContextCompat.getColor(context, R.color.widget_dark_btn_primary_text),
                secondaryBtnText = ContextCompat.getColor(context, R.color.widget_dark_btn_secondary_text)
            )
        }
    }

    fun applyPrivacyAndRefreshButtons(
        views: RemoteViews,
        privacyBtnId: Int,
        refreshBtnId: Int,
        isHidden: Boolean,
        palette: ResolvedWidgetPalette,
        providerClass: Class<out AppWidgetProvider>,
        context: Context,
        privacyRequestCode: Int,
        refreshRequestCode: Int
    ) {
        views.setImageViewResource(
            privacyBtnId,
            if (isHidden) R.drawable.ic_widget_eye_closed else R.drawable.ic_widget_eye_open
        )
        views.setInt(privacyBtnId, "setBackgroundResource", palette.pillBgRes)
        views.setInt(privacyBtnId, "setColorFilter", palette.textSecondary)
        views.setOnClickPendingIntent(
            privacyBtnId,
            buildBroadcastPendingIntent(
                context = context,
                providerClass = providerClass,
                action = ACTION_TOGGLE_PRIVACY,
                requestCode = privacyRequestCode
            )
        )

        applyRefreshButton(
            views = views,
            refreshBtnId = refreshBtnId,
            palette = palette,
            providerClass = providerClass,
            context = context,
            refreshRequestCode = refreshRequestCode
        )
    }

    fun applyRefreshButton(
        views: RemoteViews,
        refreshBtnId: Int,
        palette: ResolvedWidgetPalette,
        providerClass: Class<out AppWidgetProvider>,
        context: Context,
        refreshRequestCode: Int
    ) {
        views.setInt(refreshBtnId, "setBackgroundResource", palette.pillBgRes)
        views.setInt(refreshBtnId, "setColorFilter", palette.textSecondary)
        views.setOnClickPendingIntent(
            refreshBtnId,
            buildBroadcastPendingIntent(
                context = context,
                providerClass = providerClass,
                action = ACTION_REFRESH,
                requestCode = refreshRequestCode
            )
        )
    }

    fun buildLaunchPendingIntent(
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

    fun buildBroadcastPendingIntent(
        context: Context,
        providerClass: Class<out AppWidgetProvider>,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, providerClass).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildTaskTogglePendingIntent(
        context: Context,
        taskId: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AturDuitTasksWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_TASK_DONE
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun handleOnUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        receiver: BroadcastReceiver,
        renderBlock: (Context, AppWidgetManager, IntArray) -> Unit
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        renderBlock(appContext, appWidgetManager, appWidgetIds)

        val cached = WidgetSnapshotCache.readCachedDisplay(appContext)
        if (!cached.hasData ||
            !cached.hasRemindersData ||
            !cached.hasNotesData ||
            cached.todayDateIso != AllocationEngine.todayIso()
        ) {
            refreshAllFromDatabaseAsync(appContext, receiver)
        }
    }

    fun handleActionBroadcast(
        context: Context,
        intent: Intent,
        receiver: BroadcastReceiver
    ) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_REFRESH -> refreshAllFromDatabaseAsync(appContext, receiver)
            ACTION_TOGGLE_PRIVACY -> WidgetSnapshotCache.toggleBalanceHidden(appContext)
            ACTION_TOGGLE_TASK_DONE -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)?.trim().orEmpty()
                if (taskId.isNotEmpty()) {
                    toggleTaskDoneAsync(appContext, taskId, receiver)
                }
            }
        }
    }

    private fun toggleTaskDoneAsync(
        context: Context,
        taskId: String,
        receiver: BroadcastReceiver
    ) {
        val appContext = context.applicationContext
        val pendingResult = receiver.goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = AturDuitRepository(AppDatabase.getInstance(appContext))
                val current = repo.getRemindersOnce().firstOrNull { it.id == taskId }
                if (current != null && current.status == ReminderStatus.BELUM) {
                    repo.toggleReminderStatus(taskId)
                }
                val updatedReminders = repo.getRemindersOnce()
                WidgetSnapshotCache.saveAndNotifyReminders(appContext, updatedReminders)
                if (current != null && current.status == ReminderStatus.BELUM) {
                    runCatching {
                        BackgroundReminderProcessor.processDueAndScheduleNext(appContext)
                    }
                }
            } catch (_: Exception) {
                WidgetSnapshotCache.notifyAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    fun refreshAllFromDatabaseAsync(
        context: Context,
        receiver: BroadcastReceiver
    ) {
        val appContext = context.applicationContext
        val pendingResult = receiver.goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = AturDuitRepository(AppDatabase.getInstance(appContext))
                val snapshot = repo.getSnapshotOnce()
                val reminders = repo.getRemindersOnce()
                val notes = repo.getDailyNotesOnce()
                WidgetSnapshotCache.saveSnapshot(appContext, snapshot)
                WidgetSnapshotCache.saveReminders(appContext, reminders)
                WidgetSnapshotCache.saveNotes(appContext, notes)
                WidgetSnapshotCache.notifyAllWidgets(appContext)
            } catch (_: Exception) {
                WidgetSnapshotCache.notifyAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
