package to.volpa.youtubetldw.gemini

/**
 * Single exchange in a follow-up conversation about a video.
 */
internal data class FollowUpTurn(
    val question: String,
    val answer: String,
)

/**
 * Parsed headline + structured body blocks extracted from Gemini's streamed summary markdown.
 */
internal data class ParsedSummary(
    val headline: String?,
    val blocks: List<MarkdownBlock>,
)

internal sealed interface MarkdownBlock {
    data class Heading(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

/**
 * Prompt templates, multi-turn request assembly, and streaming markdown/title parsing.
 */
internal object SummaryPrompt {
    const val SYSTEM_INSTRUCTION =
        "You summarize YouTube videos for a TV viewer who wants the real substance quickly " +
            "without clickbait, sponsors, intros, or filler. Be direct, factual, and concise."

    const val INITIAL_SUMMARY_PROMPT =
        "Summarize this YouTube video.\n" +
            "- On the very first line, write a clear, factual, non-clickbait title starting with `# `.\n" +
            "- Immediately answer the video's main question, reveal, or takeaway if it has a clickbait hook.\n" +
            "- Then give a concise summary of the useful information, using short paragraphs and/or bullet points where helpful.\n" +
            "- Ignore sponsors, channel plugs, and filler."

    fun buildInitialRequest(videoUrl: String): GeminiGenerateRequest =
        GeminiGenerateRequest(
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = SYSTEM_INSTRUCTION)),
            ),
            contents = listOf(
                GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(
                            fileData = GeminiFileData(
                                mimeType = "video/*",
                                fileUri = videoUrl,
                            ),
                        ),
                        GeminiPart(text = INITIAL_SUMMARY_PROMPT),
                    ),
                ),
            ),
        )

    /**
     * Builds a multi-turn request retaining the original video, initial summary, prior
     * follow-up turns, and [nextQuestion].
     */
    fun buildFollowUpRequest(
        videoUrl: String,
        initialSummary: String,
        previousTurns: List<FollowUpTurn>,
        nextQuestion: String,
    ): GeminiGenerateRequest {
        val cleanedQuestion = nextQuestion.trim()
        require(cleanedQuestion.isNotEmpty()) { "Follow-up question must not be blank." }

        val contents = buildList {
            add(
                GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(
                            fileData = GeminiFileData(
                                mimeType = "video/*",
                                fileUri = videoUrl,
                            ),
                        ),
                        GeminiPart(text = INITIAL_SUMMARY_PROMPT),
                    ),
                ),
            )
            add(
                GeminiContent(
                    role = "model",
                    parts = listOf(GeminiPart(text = initialSummary)),
                ),
            )
            for (turn in previousTurns) {
                add(
                    GeminiContent(
                        role = "user",
                        parts = listOf(GeminiPart(text = turn.question)),
                    ),
                )
                if (turn.answer.isNotBlank()) {
                    add(
                        GeminiContent(
                            role = "model",
                            parts = listOf(GeminiPart(text = turn.answer)),
                        ),
                    )
                }
            }
            add(
                GeminiContent(
                    role = "user",
                    parts = listOf(GeminiPart(text = cleanedQuestion)),
                ),
            )
        }

        return GeminiGenerateRequest(
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = SYSTEM_INSTRUCTION)),
            ),
            contents = contents,
        )
    }

    /**
     * Extracts the optional leading `# Non-clickbait title` and converts the remaining markdown
     * lines into structured [MarkdownBlock]s suitable for TV rendering.
     */
    fun parseSummary(rawMarkdown: String): ParsedSummary {
        val normalized = rawMarkdown.replace("\r\n", "\n").trimStart('\n')
        if (normalized.isBlank()) {
            return ParsedSummary(headline = null, blocks = emptyList())
        }

        val lines = normalized.split('\n')
        var headline: String? = null
        var bodyStartIndex = 0

        val firstNonBlankIndex = lines.indexOfFirst { it.isNotBlank() }
        if (firstNonBlankIndex != -1) {
            val firstLine = lines[firstNonBlankIndex].trim()
            if (firstLine.startsWith("# ")) {
                headline = firstLine.removePrefix("# ").trim().ifEmpty { null }
                bodyStartIndex = firstNonBlankIndex + 1
            }
        }

        val blocks = parseMarkdownBlocks(lines.drop(bodyStartIndex))
        return ParsedSummary(headline = headline, blocks = blocks)
    }

    fun parseMarkdownBlocks(rawMarkdown: String): List<MarkdownBlock> =
        parseMarkdownBlocks(rawMarkdown.replace("\r\n", "\n").split('\n'))

    private fun parseMarkdownBlocks(lines: List<String>): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraphBuffer = StringBuilder()

        fun flushParagraph() {
            val text = paragraphBuffer.toString().trim()
            if (text.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(text)
            }
            paragraphBuffer.clear()
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line.isEmpty() -> flushParagraph()
                line.startsWith("### ") -> {
                    flushParagraph()
                    blocks += MarkdownBlock.Heading(line.removePrefix("### ").trim())
                }
                line.startsWith("## ") -> {
                    flushParagraph()
                    blocks += MarkdownBlock.Heading(line.removePrefix("## ").trim())
                }
                line.startsWith("# ") -> {
                    flushParagraph()
                    blocks += MarkdownBlock.Heading(line.removePrefix("# ").trim())
                }
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                    flushParagraph()
                    blocks += MarkdownBlock.Bullet(line.drop(2).trim())
                }
                else -> {
                    if (paragraphBuffer.isNotEmpty()) {
                        paragraphBuffer.append(' ')
                    }
                    paragraphBuffer.append(line)
                }
            }
        }
        flushParagraph()
        return blocks
    }
}
