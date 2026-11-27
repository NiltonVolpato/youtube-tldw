package to.volpa.youtubetldw.gemini

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import to.volpa.youtubetldw.util.YouTubeVideoUrl

class VideoMetadataClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fetchesOEmbedTitleAuthorAndHq720Thumbnail() = runTest {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02)
        val base = server.url("/").toString()

        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse =
                when {
                    request.path!!.startsWith("/oembed") -> MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"title":"Original Video Title","author_name":"Tech Channel"}""")
                    request.path == "/vi/YOsQULgqgNA/hq720.jpg" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(Buffer().write(fakeJpeg))
                    else -> MockResponse().setResponseCode(404)
                }
        }

        val client = OkHttpVideoMetadataClient(oEmbedBaseUrl = base, thumbnailBaseUrl = base)
        val metadata = client.fetch(YouTubeVideoUrl("https://www.youtube.com/watch?v=YOsQULgqgNA", "YOsQULgqgNA"))

        assertEquals("Original Video Title", metadata.originalTitle)
        assertEquals("Tech Channel", metadata.channelName)
        assertArrayEquals(fakeJpeg, metadata.thumbnailBytes)
    }

    @Test
    fun fallsBackToHqDefaultThumbnailWhenHq720MissingAndSurvivesOEmbedFailure() = runTest {
        val fallbackJpeg = byteArrayOf(0x0A, 0x0B, 0x0C)
        val base = server.url("/").toString()

        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse =
                when (request.path) {
                    "/vi/abc123XYZ_9/hq720.jpg" -> MockResponse().setResponseCode(404)
                    "/vi/abc123XYZ_9/hqdefault.jpg" -> MockResponse()
                        .setResponseCode(200)
                        .setBody(Buffer().write(fallbackJpeg))
                    else -> MockResponse().setResponseCode(500)
                }
        }

        val client = OkHttpVideoMetadataClient(oEmbedBaseUrl = base, thumbnailBaseUrl = base)
        val metadata = client.fetch(YouTubeVideoUrl("https://www.youtube.com/watch?v=abc123XYZ_9", "abc123XYZ_9"))

        assertNull(metadata.originalTitle)
        assertNull(metadata.channelName)
        assertArrayEquals(fallbackJpeg, metadata.thumbnailBytes)
    }
}
