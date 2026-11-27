package to.volpa.youtubetldw.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class YouTubeUrlParserTest {
    @Test
    fun parsesStandardWatchShortAndMobileUrlsToCanonicalWatchUrl() {
        val watch = YouTubeUrlParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s")
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", watch.canonicalUrl)
        assertEquals("dQw4w9WgXcQ", watch.videoId)

        val shortLink = YouTubeUrlParser.parse("  https://youtu.be/abc123XYZ_9?si=foo  ")
        assertEquals("https://www.youtube.com/watch?v=abc123XYZ_9", shortLink.canonicalUrl)
        assertEquals("abc123XYZ_9", shortLink.videoId)

        val shorts = YouTubeUrlParser.parse("https://m.youtube.com/shorts/abc123XYZ_9")
        assertEquals("https://www.youtube.com/watch?v=abc123XYZ_9", shorts.canonicalUrl)
        assertEquals("abc123XYZ_9", shorts.videoId)
    }

    @Test
    fun rejectsBlankMalformedAndNonYouTubeUrls() {
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse(null) }
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse("   ") }
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse("not a url") }
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse("ftp://youtube.com/watch?v=dQw4w9WgXcQ") }
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse("https://example.com/watch?v=dQw4w9WgXcQ") }
        assertThrows(IllegalArgumentException::class.java) { YouTubeUrlParser.parse("https://notyoutube.com/watch?v=dQw4w9WgXcQ") }
    }
}
