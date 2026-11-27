package to.volpa.youtubetldw.util

import java.net.URI
import java.net.URISyntaxException

/**
 * Validated, normalized YouTube video URL ready to send to the Gemini API.
 */
internal data class YouTubeVideoUrl(
    val canonicalUrl: String,
    val videoId: String?,
)

/**
 * Parses and validates YouTube video URLs received from Android Intents.
 */
internal object YouTubeUrlParser {
    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
    )

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    /**
     * Parses a raw URL string into a [YouTubeVideoUrl].
     *
     * @throws IllegalArgumentException if [rawInput] is blank, malformed, or not a YouTube URL.
     */
    fun parse(rawInput: String?): YouTubeVideoUrl {
        val trimmed = rawInput?.trim()
            ?: throw IllegalArgumentException("No video URL was provided.")
        require(trimmed.isNotEmpty()) { "No video URL was provided." }

        val uri = try {
            URI(trimmed)
        } catch (exception: URISyntaxException) {
            throw IllegalArgumentException("Invalid video URL: $trimmed", exception)
        }

        val scheme = uri.scheme?.lowercase()
        require(scheme == "https" || scheme == "http") {
            "Video URL must use http:// or https://."
        }

        val host = uri.host?.lowercase()
        require(host != null && host in ALLOWED_HOSTS) {
            "Only YouTube URLs are supported (received host: ${host ?: "none"})."
        }

        val videoId = extractVideoId(uri, host)
        val canonicalUrl = if (videoId != null) {
            "https://www.youtube.com/watch?v=$videoId"
        } else {
            trimmed
        }

        return YouTubeVideoUrl(canonicalUrl = canonicalUrl, videoId = videoId)
    }

    private fun extractVideoId(uri: URI, host: String): String? {
        if (host == "youtu.be") {
            val candidate = uri.path?.trim('/')?.substringBefore('/')
            return candidate?.takeIf { VIDEO_ID_REGEX.matches(it) }
        }

        val path = uri.path.orEmpty()
        if (path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/")) {
            val candidate = path.trim('/').split('/').getOrNull(1)
            if (candidate != null && VIDEO_ID_REGEX.matches(candidate)) {
                return candidate
            }
        }

        val query = uri.rawQuery.orEmpty()
        for (pair in query.split('&')) {
            val parts = pair.split('=', limit = 2)
            if (parts.size == 2 && parts[0] == "v" && VIDEO_ID_REGEX.matches(parts[1])) {
                return parts[1]
            }
        }
        return null
    }
}
