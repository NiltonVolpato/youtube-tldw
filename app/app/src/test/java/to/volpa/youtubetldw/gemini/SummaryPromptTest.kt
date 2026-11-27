package to.volpa.youtubetldw.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SummaryPromptTest {
    @Test
    fun buildsInitialRequestWithVideoFileDataAndPrompt() {
        val request = SummaryPrompt.buildInitialRequest("https://www.youtube.com/watch?v=abc123XYZ_9")

        assertEquals(1, request.contents.size)
        val userTurn = request.contents.single()
        assertEquals("user", userTurn.role)
        assertEquals("video/*", userTurn.parts[0].fileData?.mimeType)
        assertEquals("https://www.youtube.com/watch?v=abc123XYZ_9", userTurn.parts[0].fileData?.fileUri)
        assertEquals(SummaryPrompt.INITIAL_SUMMARY_PROMPT, userTurn.parts[1].text)
    }

    @Test
    fun buildsMultiTurnFollowUpRequestPreservingHistoryAndRoles() {
        val request = SummaryPrompt.buildFollowUpRequest(
            videoUrl = "https://www.youtube.com/watch?v=abc123XYZ_9",
            initialSummary = "# Clear Title\nMain answer.",
            previousTurns = listOf(FollowUpTurn("How long did it take?", "About 3 weeks.")),
            nextQuestion = "  What tool did they use?  ",
        )

        assertEquals(listOf("user", "model", "user", "model", "user"), request.contents.map { it.role })
        assertEquals("# Clear Title\nMain answer.", request.contents[1].parts.single().text)
        assertEquals("How long did it take?", request.contents[2].parts.single().text)
        assertEquals("About 3 weeks.", request.contents[3].parts.single().text)
        assertEquals("What tool did they use?", request.contents[4].parts.single().text)

        assertThrows(IllegalArgumentException::class.java) {
            SummaryPrompt.buildFollowUpRequest(
                videoUrl = "https://www.youtube.com/watch?v=abc123XYZ_9",
                initialSummary = "# Title",
                previousTurns = emptyList(),
                nextQuestion = "   ",
            )
        }
    }

    @Test
    fun parsesHeadlineHeadingsBulletsAndParagraphs() {
        val parsed = SummaryPrompt.parseSummary(
            """
            # Battery test shows 18% longer runtime

            The new cell lasts longer under sustained load.

            ## Key numbers
            - Idle drain dropped by 12%
            * Peak temp stayed under 39C
            """.trimIndent(),
        )

        assertEquals("Battery test shows 18% longer runtime", parsed.headline)
        assertEquals(
            listOf(
                MarkdownBlock.Paragraph("The new cell lasts longer under sustained load."),
                MarkdownBlock.Heading("Key numbers"),
                MarkdownBlock.Bullet("Idle drain dropped by 12%"),
                MarkdownBlock.Bullet("Peak temp stayed under 39C"),
            ),
            parsed.blocks,
        )
    }

    @Test
    fun handlesMissingHeadlineGracefully() {
        val parsed = SummaryPrompt.parseSummary("Just a direct summary paragraph.")
        assertNull(parsed.headline)
        assertEquals(listOf(MarkdownBlock.Paragraph("Just a direct summary paragraph.")), parsed.blocks)
    }
}
