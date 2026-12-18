package de.datenvolumen.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class UsageWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        RefreshWorker.schedule(context)
        RefreshWorker.runNow(context)
    }

    override fun onDisabled(context: Context) {
        RefreshWorker.cancel(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        RefreshWorker.schedule(context)
        render(context, manager, ids)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            RefreshWorker.runNow(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "de.datenvolumen.widget.REFRESH"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, UsageWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val views = buildViews(context)
            for (id in ids) manager.updateAppWidget(id, views)
        }

        private fun buildViews(context: Context): RemoteViews {
            val store = Store(context)
            val usage = store.lastUsage
            val error = store.lastError
            val views = RemoteViews(context.packageName, R.layout.widget)

            views.setTextViewText(R.id.plan, usage?.planName ?: context.getString(R.string.app_name))

            when {
                usage == null -> {
                    views.setTextViewText(R.id.remaining, "–")
                    views.setTextViewText(R.id.used, if (store.loading) "Wird geladen…" else "Noch keine Daten")
                    views.setProgressBar(R.id.bar, 100, 0, false)
                    views.setViewVisibility(R.id.valid, View.GONE)
                }
                usage.unlimited -> {
                    views.setTextViewText(R.id.remaining, "Unbegrenzt")
                    views.setTextViewText(R.id.used, "Kein Volumenlimit")
                    views.setProgressBar(R.id.bar, 100, 0, false)
                }
                else -> {
                    views.setTextViewText(R.id.remaining, "${Usage.formatBytes(usage.remainingBytes)} übrig")
                    views.setTextViewText(
                        R.id.used,
                        "${Usage.formatBytes(usage.usedBytes)} von ${Usage.formatBytes(usage.totalBytes)} verbraucht",
                    )
                    views.setProgressBar(R.id.bar, 100, usage.usedPercent, false)
                }
            }

            val valid = usage?.validText
            if (valid != null) {
                views.setViewVisibility(R.id.valid, View.VISIBLE)
                views.setTextViewText(
                    R.id.valid,
                    if (valid.startsWith("noch")) valid.replaceFirstChar { it.uppercase() } else "Gültig bis $valid",
                )
            } else {
                views.setViewVisibility(R.id.valid, View.GONE)
            }

            views.setTextViewText(R.id.status, statusText(store, usage, error))

            val refresh = Intent(context, UsageWidget::class.java).setAction(ACTION_REFRESH)
            val pending = PendingIntent.getBroadcast(
                context, 0, refresh,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.root, pending)
            return views
        }

        private fun statusText(store: Store, usage: Usage?, error: String?): String {
            if (store.loading) return "Aktualisiere…"
            val stand = usage?.let { "Stand ${formatTime(it.fetchedAt)}" }
            return when {
                error != null && stand != null -> "$stand · Aktualisierung fehlgeschlagen"
                error != null -> error
                stand != null -> stand
                else -> "Tippen zum Aktualisieren"
            }
        }

        private fun formatTime(millis: Long): String {
            val then = Calendar.getInstance().apply { timeInMillis = millis }
            val now = Calendar.getInstance()
            val sameDay = then.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            val pattern = if (sameDay) "HH:mm" else "dd.MM. HH:mm"
            return SimpleDateFormat(pattern, Locale.GERMANY).format(Date(millis))
        }
    }
}
