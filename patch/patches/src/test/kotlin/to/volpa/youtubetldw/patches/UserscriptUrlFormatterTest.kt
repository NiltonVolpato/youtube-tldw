package to.volpa.youtubetldw.patches

import org.junit.jupiter.api.Test
import java.net.URI
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class UserscriptUrlFormatterTest {
    private val expectedLength = UserscriptUrlFormatter.ORIGINAL_USERSCRIPT_URL.length

    @Test
    fun padsDefaultUrlToExactLengthAndProducesValidUri() {
        val padded = UserscriptUrlFormatter.formatPaddedUserscriptUrl(
            UserscriptUrlFormatter.DEFAULT_USERSCRIPT_URL
        )

        assertEquals(expectedLength, padded.length)
        assertTrue(padded.startsWith("https://tldw.volpa.to/js/tldw.js?"))
        assertTrue(padded.endsWith("&v="))

        val withTimestamp = URI("${padded}1764226000000")
        assertEquals("tldw.volpa.to", withTimestamp.host)
        assertEquals("/js/tldw.js", withTimestamp.path)
        assertTrue(withTimestamp.query.endsWith("&v=1764226000000"))
    }

    @Test
    fun resolvesCspHostReplacementOnlyForCustom13ByteHosts() {
        assertEquals(
            "tldw.volpa.to",
            UserscriptUrlFormatter.resolveCspHostReplacement("https://tldw.volpa.to/js/tldw.js?v=")
        )
        assertEquals(
            null,
            UserscriptUrlFormatter.resolveCspHostReplacement(
                "https://cdn.jsdelivr.net/gh/NiltonVolpato/youtube-tldw/js/tldw.js?v="
            )
        )
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.resolveCspHostReplacement("https://youtube-tldw.volpa.to/tldw.js?v=")
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.resolveCspHostReplacement("http://127.0.0.1:8765/tldw.js?v=")
        }
    }

    @Test
    fun padsLocalDevUrlWithoutVersionParam() {
        val padded = UserscriptUrlFormatter.formatPaddedUserscriptUrl("http://127.0.0.1:8765/tldw.js")

        assertEquals(expectedLength, padded.length)
        assertTrue(padded.startsWith("http://127.0.0.1:8765/tldw.js?p="))
        assertTrue(padded.endsWith("&v="))
    }

    @Test
    fun handlesAllSmallPaddingRemainders() {
        val baseUrl = "https://a.to/"
        // Remaining bytes = 0, 1, 2, 3, 4
        for (remaining in 0..4) {
            val fillerLength = expectedLength - baseUrl.length - "?v=".length - remaining
            val rawUrl = "$baseUrl${"x".repeat(fillerLength)}?v="
            val padded = UserscriptUrlFormatter.formatPaddedUserscriptUrl(rawUrl)

            assertEquals(expectedLength, padded.length, "Failed for remaining=$remaining")
            assertTrue(padded.endsWith("v="), "Missing trailing v= for remaining=$remaining: $padded")
            val uri = URI("${padded}12345")
            assertEquals("a.to", uri.host)
        }
    }

    @Test
    fun preservesExistingQueryParameters() {
        val padded = UserscriptUrlFormatter.formatPaddedUserscriptUrl("https://a.to/u.js?env=dev")

        assertEquals(expectedLength, padded.length)
        assertTrue(padded.startsWith("https://a.to/u.js?env=dev&p="))
        assertTrue(padded.endsWith("&v="))
    }

    @Test
    fun rejectsOversizedOrMalformedUrls() {
        val tooLong = "https://cdn.jsdelivr.net/gh/NiltonVolpato/youtube-tldw@main/userscript/tldw.js?v="
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl(tooLong)
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl("")
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl("ftp://youtube-tldw.volpa.to/tldw.js")
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl("https://youtube-tldw.volpa.to/tldw.js#frag")
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl("https://youtube-tldw.volpa.to/tl dw.js")
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.formatPaddedUserscriptUrl("https://youtube-tldw.volpa.to/tl\u00e9.js")
        }
    }

    @Test
    fun replacesExactSingleMatchWithoutTouchingHealthcheckUrl() {
        val needle = UserscriptUrlFormatter.ORIGINAL_USERSCRIPT_URL.toByteArray(Charsets.US_ASCII)
        val replacement = UserscriptUrlFormatter
            .formatPaddedUserscriptUrl(UserscriptUrlFormatter.DEFAULT_USERSCRIPT_URL)
            .toByteArray(Charsets.US_ASCII)
        val healthcheckUrl = "https://cdn.jsdelivr.net/npm/@foxreis/tizentube/dist/userScript.js"

        val prefix = byteArrayOf(0x00, 0x01, 0x02)
        val middle = "\u0000fetch('$healthcheckUrl', { method: 'HEAD' })\u0000".toByteArray(Charsets.US_ASCII)
        val haystack = prefix + needle + middle

        val patched = UserscriptUrlFormatter.replaceBytesExactlyOnce(haystack, needle, replacement)

        assertContentEquals(prefix + replacement + middle, patched)
        assertTrue(patched.toString(Charsets.US_ASCII).contains(healthcheckUrl))
    }

    @Test
    fun failsFastWhenNeedleMissingOrDuplicated() {
        val needle = "abc".toByteArray()
        val replacement = "xyz".toByteArray()

        assertFailsWith<IllegalStateException> {
            UserscriptUrlFormatter.replaceBytesExactlyOnce("defghi".toByteArray(), needle, replacement)
        }
        assertFailsWith<IllegalStateException> {
            UserscriptUrlFormatter.replaceBytesExactlyOnce("abc_abc".toByteArray(), needle, replacement)
        }
        assertFailsWith<IllegalArgumentException> {
            UserscriptUrlFormatter.replaceBytesExactlyOnce("abc".toByteArray(), needle, "xy".toByteArray())
        }
    }
}
