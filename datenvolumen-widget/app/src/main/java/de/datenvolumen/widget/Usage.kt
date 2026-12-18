package de.datenvolumen.widget

import org.json.JSONObject
import java.util.Locale

/** Ein Stand des Datenvolumens, so wie ihn das Telekom-Datenportal liefert. */
data class Usage(
    val usedBytes: Long,
    val totalBytes: Long,
    val planName: String?,
    /** z. B. "21. Februar 2026" oder "noch 12 Tage", wenn bekannt */
    val validText: String?,
    val unlimited: Boolean = false,
    /** Zeitpunkt der Abfrage (System.currentTimeMillis) */
    val fetchedAt: Long = System.currentTimeMillis(),
) {
    val remainingBytes: Long get() = (totalBytes - usedBytes).coerceAtLeast(0)

    /** Verbrauch in Prozent, 0..100 */
    val usedPercent: Int
        get() = if (totalBytes <= 0) 0
        else ((usedBytes * 100.0) / totalBytes).toInt().coerceIn(0, 100)

    fun toJson(): String = JSONObject().apply {
        put("used", usedBytes)
        put("total", totalBytes)
        put("plan", planName ?: JSONObject.NULL)
        put("valid", validText ?: JSONObject.NULL)
        put("unlimited", unlimited)
        put("at", fetchedAt)
    }.toString()

    companion object {
        const val GB = 1024.0 * 1024.0 * 1024.0
        const val MB = 1024.0 * 1024.0

        fun fromJson(s: String): Usage? = try {
            val o = JSONObject(s)
            Usage(
                usedBytes = o.getLong("used"),
                totalBytes = o.getLong("total"),
                planName = o.optStringOrNull("plan"),
                validText = o.optStringOrNull("valid"),
                unlimited = o.optBoolean("unlimited", false),
                fetchedAt = o.getLong("at"),
            )
        } catch (e: Exception) {
            null
        }

        /** "3,2 GB", "850 MB" */
        fun formatBytes(bytes: Long): String {
            val gb = bytes / GB
            return when {
                gb >= 10 -> String.format(Locale.GERMANY, "%.1f GB", gb)
                gb >= 1 -> String.format(Locale.GERMANY, "%.2f GB", gb)
                else -> String.format(Locale.GERMANY, "%.0f MB", bytes / MB)
            }
        }
    }
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

/** Liest die Antworten des Telekom-Datenportals (gilt auch für congstar). */
object UsageParser {

    /**
     * JSON von https://pass.telekom.de/api/service/generic/v1/status
     * Bekannte Felder: initialVolume, usedVolume (Bytes), usedPercentage,
     * remainingSeconds, passName, validityPeriod.
     */
    fun parseJson(body: String): Usage? {
        val o = try {
            JSONObject(body)
        } catch (e: Exception) {
            return null
        }
        val plan = o.optStringOrNull("passName") ?: o.optStringOrNull("title")
        val valid = o.optLong("remainingSeconds", -1).takeIf { it >= 0 }?.let { remainingText(it) }

        if (!o.has("initialVolume") || !o.has("usedVolume")) {
            // z. B. Tarif ohne Volumengrenze
            return if (plan != null && body.contains("unlimited", ignoreCase = true)) {
                Usage(0, 0, plan, valid, unlimited = true)
            } else null
        }
        val total = o.optLong("initialVolume", -1)
        val used = o.optLong("usedVolume", -1)
        if (total <= 0 || used < 0) return null
        return Usage(used, total, plan, valid)
    }

    /** Die Seite https://datapass.de (bzw. pass.telekom.de) als HTML. */
    fun parseHtml(html: String): Usage? {
        // Bevorzugt die Summe aller Pässe ("summationPass"), sonst den ersten Pass.
        val sections = Regex("""<section[^>]*class="data-pass-instance[^"]*"[^>]*>""")
            .findAll(html).map { it.range.first }.toList()
        if (sections.isEmpty()) return null

        fun sectionAt(i: Int): String {
            val start = sections[i]
            val end = if (i + 1 < sections.size) sections[i + 1] else html.length
            return html.substring(start, end)
        }

        val all = sections.indices.map { sectionAt(it) }
        val summation = all.firstOrNull { it.contains("id=\"summationPass\"") }
        val firstPass = all.firstOrNull { !it.contains("id=\"summationPass\"") }

        val plan = firstPass?.let {
            Regex("""data-pass-instance__headline">\s*<h2>\s*([^<]+?)\s*</h2>""").find(it)
                ?.groupValues?.get(1)?.cleanText()
        } ?: Regex("""<title>\s*[^<-]*-\s*([^<]+?)\s*</title>""").find(html)
            ?.groupValues?.get(1)?.cleanText()

        val valid = (firstPass ?: html).let {
            Regex("""class="info-row">\s*(?:Gültig bis|Valid until):\s*([^<]+?)\s*<""").find(it)
                ?.groupValues?.get(1)?.cleanText()
        }

        val candidates = listOfNotNull(summation, firstPass)
        for (sec in candidates) {
            val remaining = Regex("""remaining-volume-value">\s*([\d.,]+)""").find(sec)
                ?.groupValues?.get(1)?.toNumber()
            val start = Regex("""start-volume">\s*([\d.,]+)""").find(sec)
                ?.groupValues?.get(1)?.toNumber()
            val unit = Regex("""volume-unit">\s*([A-Za-z]+)""").find(sec)
                ?.groupValues?.get(1) ?: "GB"
            if (remaining != null && start != null && start > 0) {
                val factor = if (unit.equals("MB", true)) Usage.MB else Usage.GB
                val total = (start * factor).toLong()
                val used = ((start - remaining) * factor).toLong().coerceAtLeast(0)
                return Usage(used, total, plan, valid)
            }
        }

        val unlimited = candidates.any {
            Regex("""class="volume"[^>]*>\s*(unlimited|unbegrenzt)""", RegexOption.IGNORE_CASE)
                .containsMatchIn(it)
        }
        return if (unlimited) Usage(0, 0, plan, valid, unlimited = true) else null
    }

    fun remainingText(seconds: Long): String {
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        return when {
            days >= 2 -> "noch $days Tage"
            days == 1L -> "noch 1 Tag ${hours} Std."
            else -> "noch $hours Std."
        }
    }

    private fun String.cleanText() =
        replace('\u00A0', ' ').replace(Regex("""\s+"""), " ").trim()

    /** "38,36" -> 38.36, "2.88" -> 2.88, "1.024,5" -> 1024.5 */
    private fun String.toNumber(): Double? {
        val s = trim()
        val normalized = when {
            s.contains(',') -> s.replace(".", "").replace(',', '.')
            else -> s
        }
        return normalized.toDoubleOrNull()
    }
}
