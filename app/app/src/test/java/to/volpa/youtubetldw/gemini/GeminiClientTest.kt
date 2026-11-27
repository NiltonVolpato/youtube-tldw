package to.volpa.youtubetldw.gemini

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiClientTest {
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
    fun streamsSseChunksAndSendsApiKeyInHeaderOnly() = runTest {
        val sseBody = buildString {
            append("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking\",\"thought\":true}]}}]}\n\n")
            append("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"# Real Title\\n\"}]}}]}\n\n")
            append("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Summary body.\"}]}}]}\n\n")
        }
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody),
        )

        val client = OkHttpGeminiClient(baseUrl = server.url("/").toString())
        val request = SummaryPrompt.buildInitialRequest("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        val chunks = client.streamGenerate("secret-key-123", "gemini-4-hydrogen", request).toList()

        assertEquals(listOf("# Real Title\n", "Summary body."), chunks)

        val recorded = server.takeRequest()
        assertEquals("/v1beta/models/gemini-4-hydrogen:streamGenerateContent?alt=sse", recorded.path)
        assertEquals("secret-key-123", recorded.getHeader("x-goog-api-key"))
        assertFalse(recorded.path!!.contains("secret-key-123"))
        assertTrue(recorded.body.readUtf8().contains("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun surfacesHttpErrorDetailsAsGeminiApiException() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error":{"code":400,"message":"Video is private","status":"INVALID_ARGUMENT"}}"""),
        )

        val client = OkHttpGeminiClient(baseUrl = server.url("/").toString())
        val request = SummaryPrompt.buildInitialRequest("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

        var caught: GeminiApiException? = null
        try {
            client.streamGenerate("secret-key-123", "gemini-4-hydrogen", request).toList()
        } catch (exception: GeminiApiException) {
            caught = exception
        }

        assertEquals(400, caught?.httpCode)
        assertTrue(caught?.message.orEmpty().contains("Video is private"))
    }

    @Test
    fun rejectsBlankApiKeyBeforeNetworkCall() {
        val client = OkHttpGeminiClient(baseUrl = server.url("/").toString())
        val request = SummaryPrompt.buildInitialRequest("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertThrows(IllegalArgumentException::class.java) {
            runTest {
                client.streamGenerate("   ", "gemini-4-hydrogen", request).toList()
            }
        }
        assertEquals(0, server.requestCount)
    }
}
