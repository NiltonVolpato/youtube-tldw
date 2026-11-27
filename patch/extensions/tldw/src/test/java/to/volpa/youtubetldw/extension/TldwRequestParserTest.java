package to.volpa.youtubetldw.extension;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TldwRequestParserTest {
    @Test
    void matchesExactSentinelTitleOnly() {
        assertTrue(TldwRequestParser.isTldwSentinel("__TLDW__"));
        assertFalse(TldwRequestParser.isTldwSentinel("Error"));
        assertFalse(TldwRequestParser.isTldwSentinel("__tldw__"));
        assertFalse(TldwRequestParser.isTldwSentinel(" __TLDW__ "));
        assertFalse(TldwRequestParser.isTldwSentinel(null));
    }

    @Test
    void acceptsValidYouTubeUrls() {
        assertEquals(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                TldwRequestParser.parseYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        );
        assertEquals(
                "https://youtu.be/dQw4w9WgXcQ",
                TldwRequestParser.parseYouTubeUrl("  https://youtu.be/dQw4w9WgXcQ  ")
        );
        assertEquals(
                "https://m.youtube.com/watch?v=abc123",
                TldwRequestParser.parseYouTubeUrl("https://m.youtube.com/watch?v=abc123")
        );
        assertEquals(
                "http://youtube.com/shorts/xyz789",
                TldwRequestParser.parseYouTubeUrl("http://youtube.com/shorts/xyz789")
        );
    }

    @Test
    void rejectsInvalidOrNonYouTubeUrls() {
        assertNull(TldwRequestParser.parseYouTubeUrl(null));
        assertNull(TldwRequestParser.parseYouTubeUrl(""));
        assertNull(TldwRequestParser.parseYouTubeUrl("   "));
        assertNull(TldwRequestParser.parseYouTubeUrl("not a url"));
        assertNull(TldwRequestParser.parseYouTubeUrl("javascript:alert(1)"));
        assertNull(TldwRequestParser.parseYouTubeUrl("https://evil.example.com/watch?v=abc"));
        assertNull(TldwRequestParser.parseYouTubeUrl("https://notyoutube.com/watch?v=abc"));
        assertNull(TldwRequestParser.parseYouTubeUrl("ftp://www.youtube.com/watch?v=abc"));
    }
}
