package de.datenvolumen.widget

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * Holt den Verbrauch vom Telekom-Datenportal. Das Portal erkennt den Anschluss
 * an der SIM-Verbindung, darum geht die Abfrage immer über die mobilen Daten,
 * auch wenn das Handy gerade im WLAN ist.
 */
class Fetcher(private val context: Context) {

    class FetchException(message: String) : Exception(message)

    private val cm = context.getSystemService(ConnectivityManager::class.java)

    suspend fun fetch(): Usage {
        val result = withCellular { network -> tryAll(network) }
        return result ?: throw FetchException(
            "Mobile Daten nicht erreichbar. Sind mobile Daten eingeschaltet?"
        )
    }

    private fun tryAll(network: Network): Usage {
        val errors = mutableListOf<String>()
        for (source in SOURCES) {
            try {
                val body = get(network, source.url)
                val usage = if (source.json) UsageParser.parseJson(body) else UsageParser.parseHtml(body)
                if (usage != null) return usage
                errors += "${source.name}: keine Daten"
            } catch (e: Exception) {
                errors += "${source.name}: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        throw FetchException("Portal hat keine Verbrauchsdaten geliefert (${errors.joinToString("; ")})")
    }

    private fun get(network: Network, url: String): String {
        val conn = network.openConnection(URL(url)) as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
            conn.setRequestProperty("Accept-Language", "de-DE,de;q=0.9")
            conn.setRequestProperty("Cache-Control", "no-cache")
            val code = conn.responseCode
            if (code !in 200..299) throw FetchException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Fordert die Mobilfunk-Verbindung an, führt [block] darüber aus und gibt sie wieder frei. */
    private suspend fun <T> withCellular(block: (Network) -> T): T? {
        var callback: ConnectivityManager.NetworkCallback? = null
        try {
            val network = withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<Network?> { cont ->
                    val cb = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (cont.isActive) cont.resume(network)
                        }

                        override fun onUnavailable() {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    callback = cb
                    val request = NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                        .build()
                    cm.requestNetwork(request, cb, 18_000)
                }
            } ?: return null
            return withContext(Dispatchers.IO) { block(network) }
        } finally {
            callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        }
    }

    private data class Source(val name: String, val url: String, val json: Boolean)

    companion object {
        private val SOURCES = listOf(
            Source("API", "https://pass.telekom.de/api/service/generic/v1/status", json = true),
            Source("datapass.de", "https://datapass.de/", json = false),
            Source("pass.telekom.de", "https://pass.telekom.de/", json = false),
        )

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
