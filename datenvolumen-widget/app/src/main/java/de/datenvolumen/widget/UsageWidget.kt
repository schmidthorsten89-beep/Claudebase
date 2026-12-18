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

/** Gemeinsame Logik beider Widget-Größen. */
abstract class BaseUsageWidget : AppWidgetProvider() {

    protected abstract fun buildViews(context: Context, store: Store): RemoteViews

    override fun onEnabled(context: Context) {
        RefreshWorker.schedule(context)
        RefreshWorker.runNow(context)
    }

    override fun onDisabled(context: Context) {
        // Hintergrund-Abfrage nur beenden, wenn gar kein Widget mehr da ist
        if (UsageWidget.widgetCount(context) == 0) RefreshWorker.cancel(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        RefreshWorker.schedule(context)
        render(context, manager, ids)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == UsageWidget.ACTION_REFRESH) {
            RefreshWorker.runNow(context)
        }
    }

    fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = buildViews(context, Store(context))
        for (id in ids) manager.updateAppWidget(id, views)
    }

    protected fun refreshIntent(context: Context): PendingIntent {
        val refresh = Intent(context, javaClass).setAction(UsageWidget.ACTION_REFRESH)
        return PendingIntent.getBroadcast(
            context, 0, refresh,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Großes Widget (3×2): Tarif, Rest, Balken, Verbrauch, Laufzeit, Stand. */
class UsageWidget : BaseUsageWidget() {

    override fun buildViews(context: Context, store: Store): RemoteViews {
        val usage = store.lastUsage
        val error = store.lastError
        val views = RemoteViews(context.packageName, R.layout.widget)

        views.setTextViewText(R.id.plan, usage?.planName ?: context.getString(R.string.app_name))

        when {
            usage == null -> {
                views.setTextViewText(R.id.remaining, "–")
                views.setTextViewText(R.id.used, if (store.loading) "Wird geladen…" else "Noch keine Daten")
                views.setProgressBar(R.id.bar, 100, 0, false)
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
        views.setOnClickPendingIntent(R.id.root, refreshIntent(context))
        return views
    }

    companion object {
        const val ACTION_REFRESH = "de.datenvolumen.widget.REFRESH"

        private val PROVIDERS = listOf(UsageWidget::class.java, UsageWidgetSmall::class.java)

        /** Zeichnet alle Widgets beider Größen neu. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            for (cls in PROVIDERS) {
                val ids = manager.getAppWidgetIds(ComponentName(context, cls))
                if (ids.isNotEmpty()) cls.getDeclaredConstructor().newInstance().render(context, manager, ids)
            }
        }

        fun widgetCount(context: Context): Int {
            val manager = AppWidgetManager.getInstance(context)
            return PROVIDERS.sumOf { manager.getAppWidgetIds(ComponentName(context, it)).size }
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

        /** "14:32" heute, sonst "17.12. 14:32" (bzw. "17.12." mit [short]) */
        fun formatTime(millis: Long, short: Boolean = false): String {
            val then = Calendar.getInstance().apply { timeInMillis = millis }
            val now = Calendar.getInstance()
            val sameDay = then.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            val pattern = when {
                sameDay -> "HH:mm"
                short -> "dd.MM."
                else -> "dd.MM. HH:mm"
            }
            return SimpleDateFormat(pattern, Locale.GERMANY).format(Date(millis))
        }
    }
}

/** Kleines Widget (2×1): Rest, Gesamtvolumen, Balken und Uhrzeit des Stands. */
class UsageWidgetSmall : BaseUsageWidget() {

    override fun buildViews(context: Context, store: Store): RemoteViews {
        val usage = store.lastUsage
        val views = RemoteViews(context.packageName, R.layout.widget_small)

        when {
            usage == null -> {
                views.setTextViewText(R.id.remaining, "–")
                views.setTextViewText(R.id.total, if (store.loading) "lädt…" else "Tippen")
                views.setProgressBar(R.id.bar, 100, 0, false)
            }
            usage.unlimited -> {
                views.setTextViewText(R.id.remaining, "∞")
                views.setTextViewText(R.id.total, "unbegrenzt")
                views.setProgressBar(R.id.bar, 100, 0, false)
            }
            else -> {
                views.setTextViewText(R.id.remaining, Usage.formatBytes(usage.remainingBytes))
                views.setTextViewText(R.id.total, "/ ${Usage.formatBytes(usage.totalBytes)}")
                views.setProgressBar(R.id.bar, 100, usage.usedPercent, false)
            }
        }

        val time = when {
            store.loading -> "…"
            usage == null -> ""
            store.lastError != null -> "! " + UsageWidget.formatTime(usage.fetchedAt, short = true)
            else -> UsageWidget.formatTime(usage.fetchedAt, short = true)
        }
        views.setTextViewText(R.id.time, time)
        views.setOnClickPendingIntent(R.id.root, refreshIntent(context))
        return views
    }
}
