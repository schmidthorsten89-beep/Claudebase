package de.datenvolumen.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageParserTest {

    private fun gb(v: Double) = (v * Usage.GB).toLong()

    @Test
    fun jsonApi() {
        val body = """
            {"usedVolume": 3221225472, "initialVolume": 10737418240, "usedPercentage": 30,
             "remainingSeconds": 1036800, "passName": "congstar Allnet Flat M",
             "validityPeriod": 3}
        """.trimIndent()
        val u = UsageParser.parseJson(body)!!
        assertEquals(gb(3.0), u.usedBytes)
        assertEquals(gb(10.0), u.totalBytes)
        assertEquals(gb(7.0), u.remainingBytes)
        assertEquals(30, u.usedPercent)
        assertEquals("congstar Allnet Flat M", u.planName)
        assertEquals("noch 12 Tage", u.validText)
    }

    @Test
    fun jsonGarbage() {
        assertNull(UsageParser.parseJson("<html>nope</html>"))
        assertNull(UsageParser.parseJson("""{"error":"not in network"}"""))
    }

    @Test
    fun htmlGermanWithSummation() {
        val html = """
            <title>Datennutzung - MagentaMobil Prepaid XL
            </title>
            <section class="data-pass-instance" id="summationPass">
                <div class="volume fit-text-to-container">
                    <div class="remaining-volume">
                        <div class="remaining-volume-value">38,36
                        </div>
                        <div class="volume-delimiter">/</div>
                    </div>
                    <div class="start-volume">51</div>
                    <div class="volume-unit">GB</div>
                </div>
            </section>
            <section class="data-pass-instance" id="pass-421e47560480000a">
                <div class="data-pass-instance__headline">
                    <h2>MagentaMobil Prepaid XL
                    </h2>
                </div>
                <div class="remaining-volume-value">38,36</div>
                <div class="start-volume">50</div>
                <div class="volume-unit">GB</div>
                <div class="info-row">Gültig bis: 21. Februar 2026
                </div>
            </section>
            <section class="data-pass-instance collapse" id="pass-3ea510781880400a">
                <div class="info-row">Download-Speed: bis zu 64 kbit/s</div>
            </section>
        """.trimIndent()
        val u = UsageParser.parseHtml(html)!!
        assertEquals(gb(51.0), u.totalBytes)
        assertEquals(gb(51.0 - 38.36), u.usedBytes)
        assertEquals("MagentaMobil Prepaid XL", u.planName)
        assertEquals("21. Februar 2026", u.validText)
        assertEquals(24, u.usedPercent)
    }

    @Test
    fun htmlEnglishDotDecimal() {
        val html = """
            <title>Data usage - MagentaMobil Prepaid L</title>
            <section class="data-pass-instance" id="pass-1">
              <div class="data-pass-instance__headline"><h2>MagentaMobil Prepaid L</h2></div>
              <div class="warning remaining-volume">
                <div class="remaining-volume-value">2.88</div>
              </div>
              <div class="start-volume">25</div>
              <div class="info-row">Valid until: 12. February 2026</div>
            </section>
        """.trimIndent()
        val u = UsageParser.parseHtml(html)!!
        assertEquals(gb(25.0), u.totalBytes)
        assertEquals(gb(25.0 - 2.88), u.usedBytes)
        assertEquals("12. February 2026", u.validText)
    }

    @Test
    fun htmlUnlimited() {
        val html = """
            <section class="data-pass-instance" id="summationPass">
                <strong><span class="volume">unlimited</span></strong>
            </section>
        """.trimIndent()
        val u = UsageParser.parseHtml(html)
        assertNotNull(u)
        assertTrue(u!!.unlimited)
    }

    @Test
    fun htmlLoginPage() {
        assertNull(UsageParser.parseHtml("<html><body>Bitte mobile Daten nutzen</body></html>"))
    }

    @Test
    fun storeRoundTrip() {
        val u = Usage(123, 456, "Plan", "noch 3 Tage", fetchedAt = 99)
        assertEquals(u, Usage.fromJson(u.toJson()))
        val n = Usage(1, 2, null, null, fetchedAt = 5)
        assertEquals(n, Usage.fromJson(n.toJson()))
    }

    @Test
    fun formatting() {
        assertEquals("3,00 GB", Usage.formatBytes(gb(3.0)))
        assertEquals("12,6 GB", Usage.formatBytes(gb(12.64)))
        assertEquals("512 MB", Usage.formatBytes((512 * Usage.MB).toLong()))
    }
}
