package to.volpa.youtubetldw.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import to.volpa.youtubetldw.util.YouTubeVideoUrl
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Lightweight video presentation metadata fetched directly from YouTube without an API key.
 */
internal data class VideoMetadata(
    val originalTitle: String? = null,
    val channelName: String? = null,
    val thumbnailBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoMetadata) return false
        return originalTitle == other.originalTitle &&
            channelName == other.channelName &&
            thumbnailBytes.contentEquals(other.thumbnailBytes)
    }

    override fun hashCode(): Int {
        var result = originalTitle?.hashCode() ?: 0
        result = 31 * result + (channelName?.hashCode() ?: 0)
        result = 31 * result + (thumbnailBytes?.contentHashCode() ?: 0)
        return result
    }
}

internal interface VideoMetadataFetcher {
    suspend fun fetch(videoUrl: YouTubeVideoUrl): VideoMetadata
}

@Serializable
private data class YouTubeOEmbedResponse(
    val title: String? = null,
    @SerialName("author_name")
    val authorName: String? = null,
)

/**
 * Fetches original title/channel from YouTube oEmbed and the 16:9 thumbnail (`hq720.jpg` with
 * `hqdefault.jpg` fallback) in parallel. Non-fatal: returns partial metadata on network errors.
 */
internal class OkHttpVideoMetadataClient(
    private val httpClient: OkHttpClient = OkHttpGeminiClient.defaultHttpClient(),
    private val oEmbedBaseUrl: String = "https://www.youtube.com",
    private val thumbnailBaseUrl: String = "https://i.ytimg.com",
) : VideoMetadataFetcher {
    override suspend fun fetch(videoUrl: YouTubeVideoUrl): VideoMetadata = withContext(Dispatchers.IO) {
        coroutineScope {
            val oEmbedDeferred = async { fetchOEmbed(videoUrl.canonicalUrl) }
            val thumbnailDeferred = async { videoUrl.videoId?.let { fetchThumbnail(it) } }
            val oEmbed = oEmbedDeferred.await()
            val thumbnail = thumbnailDeferred.await()
            VideoMetadata(
                originalTitle = oEmbed?.title?.trim()?.takeIf { it.isNotEmpty() },
                channelName = oEmbed?.authorName?.trim()?.takeIf { it.isNotEmpty() },
                thumbnailBytes = thumbnail,
            )
        }
    }

    private fun fetchOEmbed(canonicalUrl: String): YouTubeOEmbedResponse? {
        val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
        val requestUrl = "${oEmbedBaseUrl.trimEnd('/')}/oembed?url=$encodedUrl&format=json"
        val request = Request.Builder().url(requestUrl).get().build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyText = response.body.string()
                GeminiSseParser.json.decodeFromString<YouTubeOEmbedResponse>(bodyText)
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun fetchThumbnail(videoId: String): ByteArray? {
        val base = thumbnailBaseUrl.trimEnd('/')
        val candidates = listOf(
            "$base/vi/$videoId/hq720.jpg",
            "$base/vi/$videoId/hqdefault.jpg",
        )
        for (url in candidates) {
            val bytes = downloadBytes(url)
            if (bytes != null && bytes.isNotEmpty()) {
                return bytes
            }
        }
        return null
    }

    private fun downloadBytes(url: String): ByteArray? {
        val request = Request.Builder().url(url).get().build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body.bytes()
            }
        } catch (_: IOException) {
            null
        }
    }
}
