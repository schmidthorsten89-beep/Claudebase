package de.datenvolumen.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Kleine Startseite: aktueller Stand, Abfrage-Knopf und Widget hinzufügen. */
class MainActivity : Activity() {

    private val scope = MainScope()
    private lateinit var status: TextView
    private lateinit var refreshButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = dp(20)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(Color.parseColor("#14161A"))
        }

        column.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        })

        status = TextView(this).apply {
            setTextColor(Color.parseColor("#E6E8EB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setPadding(0, dp(16), 0, dp(16))
        }
        column.addView(status)

        refreshButton = Button(this).apply {
            text = "Jetzt abfragen"
            setOnClickListener { refresh() }
        }
        column.addView(refreshButton)

        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            column.addView(Button(this).apply {
                text = "Großes Widget (3×2) hinzufügen"
                setOnClickListener {
                    manager.requestPinAppWidget(ComponentName(this@MainActivity, UsageWidget::class.java), null, null)
                }
            })
            column.addView(Button(this).apply {
                text = "Kleines Widget (2×1) hinzufügen"
                setOnClickListener {
                    manager.requestPinAppWidget(ComponentName(this@MainActivity, UsageWidgetSmall::class.java), null, null)
                }
            })
        }

        column.addView(TextView(this).apply {
            text = HELP
            setTextColor(Color.parseColor("#9AA0A6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(24), 0, 0)
            gravity = Gravity.START
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#14161A"))
            addView(column)
        })

        RefreshWorker.schedule(this)
        showStored()
        refresh()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        val store = Store(this)
        refreshButton.isEnabled = false
        status.text = "Frage das Datenportal ab…"
        scope.launch {
            try {
                store.lastUsage = Fetcher(this@MainActivity).fetch()
                store.lastError = null
            } catch (e: Exception) {
                store.lastError = e.message ?: "Unbekannter Fehler"
            }
            UsageWidget.updateAll(this@MainActivity)
            showStored()
            refreshButton.isEnabled = true
        }
    }

    private fun showStored() {
        val store = Store(this)
        val u = store.lastUsage
        val lines = mutableListOf<String>()
        if (u != null) {
            u.planName?.let { lines += it }
            if (u.unlimited) {
                lines += "Unbegrenztes Datenvolumen"
            } else {
                lines += "Übrig: ${Usage.formatBytes(u.remainingBytes)}"
                lines += "Verbraucht: ${Usage.formatBytes(u.usedBytes)} von ${Usage.formatBytes(u.totalBytes)} (${u.usedPercent} %)"
            }
            u.validText?.let { lines += if (it.startsWith("noch")) it else "Gültig bis $it" }
            lines += "Stand: " + java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.GERMANY)
                .format(java.util.Date(u.fetchedAt))
        }
        store.lastError?.let { lines += "\nLetzte Abfrage fehlgeschlagen:\n$it" }
        status.text = if (lines.isEmpty()) "Noch keine Daten." else lines.joinToString("\n")
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val HELP =
            "So funktioniert's: Die App fragt das Datenportal im Telekom-Netz ab, " +
                "das auch congstar nutzt. Das Portal erkennt deinen Anschluss an der SIM, " +
                "darum ist kein Login nötig. Die Abfrage läuft immer über die mobilen Daten, " +
                "auch wenn du im WLAN bist. Mobile Daten müssen dafür eingeschaltet sein.\n\n" +
                "Das Widget aktualisiert sich etwa alle 30 Minuten. Tippe aufs Widget, " +
                "um sofort zu aktualisieren.\n\n" +
                "Es gibt zwei Größen: groß (3×2) mit allen Angaben und klein (2×1) mit Rest, Balken und Uhrzeit. " +
                "Ein \"!\" vor der Uhrzeit im kleinen Widget heißt: letzte Aktualisierung fehlgeschlagen, " +
                "angezeigt wird der letzte Stand.\n\n" +
                "Widget manuell hinzufügen: lange auf den Startbildschirm tippen → Widgets → Datenvolumen."
    }
}
