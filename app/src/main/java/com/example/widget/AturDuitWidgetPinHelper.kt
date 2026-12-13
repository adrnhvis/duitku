package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object WidgetPinSuccessBus {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun emitPinned(variantTitle: String) {
        _events.tryEmit(variantTitle)
    }
}

class WidgetPinSuccessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_WIDGET_TITLE) ?: "Widget"
        WidgetSnapshotCache.notifyAllWidgets(context.applicationContext)
        WidgetPinSuccessBus.emitPinned(title)
    }

    companion object {
        const val EXTRA_WIDGET_TITLE = "extra_pinned_widget_title"
    }
}

object AturDuitWidgetPinHelper {

    fun isPinSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context.applicationContext)
        return runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
    }

    fun getInstalledCounts(context: Context): Map<WidgetVariant, Int> {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        return WidgetVariant.entries.associateWith { variant ->
            val component = componentFor(appContext, variant)
            runCatching { manager.getAppWidgetIds(component).size }.getOrDefault(0)
        }
    }

    fun requestPinWidget(context: Context, variant: WidgetVariant): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val isSupported = runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
        if (!isSupported) return false
        val provider = componentFor(appContext, variant)

        val callbackIntent = Intent(appContext, WidgetPinSuccessReceiver::class.java).apply {
            putExtra(WidgetPinSuccessReceiver.EXTRA_WIDGET_TITLE, variant.title)
        }
        val successCallback = PendingIntent.getBroadcast(
            appContext,
            900 + variant.ordinal,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return runCatching {
            manager.requestPinAppWidget(provider, null, successCallback)
        }.getOrDefault(false)
    }

    private fun componentFor(context: Context, variant: WidgetVariant): ComponentName {
        val clazz = when (variant) {
            WidgetVariant.MAIN -> AturDuitWidgetProvider::class.java
            WidgetVariant.COMPACT -> AturDuitCompactWidgetProvider::class.java
            WidgetVariant.POSITIONS -> AturDuitPositionsWidgetProvider::class.java
            WidgetVariant.REMINDERS -> AturDuitRemindersWidgetProvider::class.java
            WidgetVariant.TASKS -> AturDuitTasksWidgetProvider::class.java
            WidgetVariant.NOTES -> AturDuitNotesWidgetProvider::class.java
        }
        return ComponentName(context, clazz)
    }
}
