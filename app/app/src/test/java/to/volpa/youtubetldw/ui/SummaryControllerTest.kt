package to.volpa.youtubetldw.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import to.volpa.youtubetldw.config.AppConfig
import to.volpa.youtubetldw.gemini.GeminiApiException
import to.volpa.youtubetldw.gemini.GeminiGenerateRequest
import to.volpa.youtubetldw.gemini.GeminiStreamer
import to.volpa.youtubetldw.gemini.VideoMetadata
import to.volpa.youtubetldw.gemini.VideoMetadataFetcher
import to.volpa.youtubetldw.util.YouTubeVideoUrl

@OptIn(ExperimentalCoroutinesApi::class)
class SummaryControllerTest {
    private val sampleUrl = YouTubeVideoUrl("https://www.youtube.com/watch?v=abc123XYZ_9", "abc123XYZ_9")

    @Test
    fun entersMissingApiKeyPhaseWithoutCallingNetwork() = runTest {
        var calls = 0
        val streamer = object : GeminiStreamer {
            override fun streamGenerate(apiKey: String, model: String, request: GeminiGenerateRequest): Flow<String> {
                calls++
                return flow { emit("unused") }
            }
        }

        val controller = SummaryController(
            scope = this,
            streamer = streamer,
            configProvider = { AppConfig(apiKey = "", model = "gemini-4-hydrogen") },
        )

        controller.startSummary(sampleUrl)
        advanceUntilIdle()

        assertEquals(SummaryPhase.MISSING_API_KEY, controller.state.value.phase)
        assertEquals(0, calls)
    }

    @Test
    fun streamsSummaryAndHandlesMultiTurnFollowUp() = runTest {
        val capturedRequests = mutableListOf<GeminiGenerateRequest>()
        val responses = ArrayDeque(
            listOf(
                listOf("# Plain Title\n", "Key takeaway."),
                listOf("It costs ", "$49."),
            ),
        )
        val streamer = object : GeminiStreamer {
            override fun streamGenerate(apiKey: String, model: String, request: GeminiGenerateRequest): Flow<String> {
                capturedRequests += request
                val chunks = responses.removeFirst()
                return flow { chunks.forEach { emit(it) } }
            }
        }

        val controller = SummaryController(
            scope = this,
            streamer = streamer,
            configProvider = { AppConfig(apiKey = "AIzaTestKey1234", model = "gemini-4-hydrogen") },
        )

        controller.startSummary(sampleUrl)
        advanceUntilIdle()

        assertEquals(SummaryPhase.READY, controller.state.value.phase)
        assertEquals("# Plain Title\nKey takeaway.", controller.state.value.summaryMarkdown)
        assertTrue(controller.state.value.canAskFollowUp)

        controller.askFollowUp("How much does it cost?")
        advanceUntilIdle()

        assertEquals(1, controller.state.value.followUpTurns.size)
        assertEquals("How much does it cost?", controller.state.value.followUpTurns[0].question)
        assertEquals("It costs $49.", controller.state.value.followUpTurns[0].answer)
        assertFalse(controller.state.value.isFollowUpStreaming)
        assertNull(controller.state.value.errorMessage)
        assertEquals(3, capturedRequests[1].contents.size)
    }

    @Test
    fun preservesSummaryOnFollowUpErrorAndRetriesFollowUpCleanly() = runTest {
        var attempt = 0
        val streamer = object : GeminiStreamer {
            override fun streamGenerate(apiKey: String, model: String, request: GeminiGenerateRequest): Flow<String> = flow {
                attempt++
                when (attempt) {
                    1 -> emit("# Initial Title\nBody.")
                    2 -> throw GeminiApiException("Temporary overload", httpCode = 503)
                    else -> emit("Recovered answer.")
                }
            }
        }

        val controller = SummaryController(
            scope = this,
            streamer = streamer,
            configProvider = { AppConfig(apiKey = "AIzaTestKey1234", model = "gemini-flash-lite-latest") },
        )

        controller.startSummary(sampleUrl)
        advanceUntilIdle()

        controller.askFollowUp("Why did it fail?")
        advanceUntilIdle()

        assertEquals(SummaryPhase.READY, controller.state.value.phase)
        assertEquals("# Initial Title\nBody.", controller.state.value.summaryMarkdown)
        assertTrue(controller.state.value.followUpTurns.isEmpty())
        assertEquals("Temporary overload", controller.state.value.errorMessage)

        controller.retry()
        advanceUntilIdle()

        assertNull(controller.state.value.errorMessage)
        assertEquals(1, controller.state.value.followUpTurns.size)
        assertEquals("Recovered answer.", controller.state.value.followUpTurns[0].answer)
    }

    @Test
    fun loadsVideoMetadataInParallelWithSummary() = runTest {
        val expectedMetadata = VideoMetadata(
            originalTitle = "Clickbait Video",
            channelName = "Creator",
            thumbnailBytes = byteArrayOf(1, 2, 3),
        )
        val controller = SummaryController(
            scope = this,
            streamer = object : GeminiStreamer {
                override fun streamGenerate(apiKey: String, model: String, request: GeminiGenerateRequest): Flow<String> =
                    flow { emit("# Real Title\nDone.") }
            },
            configProvider = { AppConfig(apiKey = "AIzaTestKey1234", model = "gemini-flash-lite-latest") },
            metadataFetcher = object : VideoMetadataFetcher {
                override suspend fun fetch(videoUrl: YouTubeVideoUrl): VideoMetadata = expectedMetadata
            },
        )

        controller.startSummary(sampleUrl)
        advanceUntilIdle()

        assertEquals(expectedMetadata, controller.state.value.videoMetadata)
        assertEquals(SummaryPhase.READY, controller.state.value.phase)
    }
}
