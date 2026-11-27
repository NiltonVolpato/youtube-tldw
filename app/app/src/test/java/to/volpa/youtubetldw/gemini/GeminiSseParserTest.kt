package to.volpa.youtubetldw.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSseParserTest {
    @Test
    fun extractsVisibleTextAndSkipsThoughtParts() {
        val payload = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"text": "Internal reasoning...", "thought": true},
                    {"text": "# Real Title\n"},
                    {"text": "Concise answer."}
                  ]
                }
              }]
            }
        """.trimIndent()

        assertEquals("# Real Title\nConcise answer.", GeminiSseParser.parseDataPayload(payload))
    }

    @Test
    fun ignoresThoughtOnlyDoneAndEmptyPayloads() {
        assertNull(GeminiSseParser.parseDataPayload(""))
        assertNull(GeminiSseParser.parseDataPayload("[DONE]"))
        assertNull(
            GeminiSseParser.parseDataPayload(
                """{"candidates":[{"content":{"parts":[{"text":"thinking","thought":true}]}}]}""",
            ),
        )
    }

    @Test
    fun raisesGeminiApiExceptionOnInlineErrorOrMalformedJson() {
        val apiError = assertThrows(GeminiApiException::class.java) {
            GeminiSseParser.parseDataPayload(
                """{"error":{"code":429,"message":"Quota exceeded","status":"RESOURCE_EXHAUSTED"}}""",
            )
        }
        assertEquals(429, apiError.httpCode)
        assertTrue(apiError.message!!.contains("Quota exceeded"))
        assertTrue(apiError.message!!.contains("RESOURCE_EXHAUSTED"))

        assertThrows(GeminiApiException::class.java) {
            GeminiSseParser.parseDataPayload("{not valid json")
        }
    }

    @Test
    fun parsesHttpErrorEnvelopesIncludingArrayWrappedErrors() {
        val single = GeminiSseParser.parseHttpErrorMessage(
            403,
            """{"error":{"code":403,"message":"API key not valid.","status":"PERMISSION_DENIED"}}""",
        )
        assertEquals("API key not valid. (HTTP 403 PERMISSION_DENIED)", single)

        val arrayWrapped = GeminiSseParser.parseHttpErrorMessage(
            404,
            """[{"error":{"code":404,"message":"Model not found","status":"NOT_FOUND"}}]""",
        )
        assertEquals("Model not found (HTTP 404 NOT_FOUND)", arrayWrapped)

        assertEquals(
            "Gemini API request failed (HTTP 502).",
            GeminiSseParser.parseHttpErrorMessage(502, "<html>Bad Gateway</html>"),
        )
    }
}
