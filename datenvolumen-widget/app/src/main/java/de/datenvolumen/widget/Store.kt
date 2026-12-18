package de.datenvolumen.widget

import android.content.Context

/** Merkt sich den letzten Stand, damit das Widget auch im WLAN / Funkloch etwas zeigt. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("datenvolumen", Context.MODE_PRIVATE)

    var lastUsage: Usage?
        get() = prefs.getString(KEY_USAGE, null)?.let { Usage.fromJson(it) }
        set(value) = prefs.edit().putString(KEY_USAGE, value?.toJson()).apply()

    /** Fehlermeldung des letzten Versuchs, oder null wenn er geklappt hat */
    var lastError: String?
        get() = prefs.getString(KEY_ERROR, null)
        set(value) = prefs.edit().putString(KEY_ERROR, value).apply()

    /** true, solange eine Abfrage läuft (höchstens 90 s, falls die App dabei beendet wurde) */
    var loading: Boolean
        get() = System.currentTimeMillis() - prefs.getLong(KEY_LOADING, 0) < 90_000
        set(value) = prefs.edit().putLong(KEY_LOADING, if (value) System.currentTimeMillis() else 0).apply()

    private companion object {
        const val KEY_USAGE = "usage"
        const val KEY_ERROR = "error"
        const val KEY_LOADING = "loading_since"
    }
}
