package to.volpa.youtubetldw.extension;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Pure-Java parser and validator for TL;DW bridge payloads passed from JavaScript.
 */
final class TldwRequestParser {
    static final String SENTINEL_TITLE = "__TLDW__";
    static final String TARGET_PACKAGE = "to.volpa.youtubetldw";

    private TldwRequestParser() {
    }

    static boolean isTldwSentinel(String title) {
        return SENTINEL_TITLE.equals(title);
    }

    /**
     * Parses and validates a YouTube video URL received from the userscript bridge.
     *
     * @param message Raw message string passed from JavaScript.
     * @return Trimmed, validated YouTube URL, or {@code null} if invalid.
     */
    static String parseYouTubeUrl(String message) {
        if (message == null) {
            return null;
        }
        String trimmed = message.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException exception) {
            return null;
        }

        String scheme = uri.getScheme();
        if (scheme == null) {
            return null;
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if (!"https".equals(lowerScheme) && !"http".equals(lowerScheme)) {
            return null;
        }

        String host = uri.getHost();
        if (host == null) {
            return null;
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        boolean isYouTubeHost =
                "youtube.com".equals(lowerHost)
                        || "www.youtube.com".equals(lowerHost)
                        || "m.youtube.com".equals(lowerHost)
                        || "music.youtube.com".equals(lowerHost)
                        || "youtu.be".equals(lowerHost);
        if (!isYouTubeHost) {
            return null;
        }

        return trimmed;
    }
}
