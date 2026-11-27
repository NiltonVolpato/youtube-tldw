package to.volpa.youtubetldw.gemini

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Pure parser for Gemini SSE (`streamGenerateContent?alt=sse`) data payloads and error bodies.
 */
internal object GeminiSseParser {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    /**
     * Parses one SSE `data:` JSON payload and returns any non-thought text fragments.
     *
     * @return Concatenated text delta, or `null` if the chunk carried no visible text
     *         (e.g. thought-only chunk, metadata-only chunk, or `[DONE]`).
     * @throws GeminiApiException if the chunk contains a Gemini API error or invalid JSON.
     */
    fun parseDataPayload(payload: String): String? {
        val trimmed = payload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") {
            return null
        }

        val chunk = try {
            json.decodeFromString<GeminiStreamChunk>(trimmed)
        } catch (exception: SerializationException) {
            throw GeminiApiException("Malformed response chunk from Gemini API.", cause = exception)
        }

        chunk.error?.let { apiError ->
            throw GeminiApiException(
                message = formatApiError(apiError),
                httpCode = apiError.code,
            )
        }

        val textBuilder = StringBuilder()
        chunk.candidates.orEmpty().forEach { candidate ->
            candidate.content?.parts.orEmpty().forEach { part ->
                if (!part.thought && !part.text.isNullOrEmpty()) {
                    textBuilder.append(part.text)
                }
            }
        }

        return textBuilder.toString().ifEmpty { null }
    }

    /**
     * Extracts a user-readable error message from a non-2xx Gemini HTTP response body.
     */
    fun parseHttpErrorMessage(httpCode: Int, responseBody: String?): String {
        val raw = responseBody?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            // Gemini may return either an object {"error": ...} or a single-element array [{"error": ...}].
            val normalized = if (raw.startsWith("[") && raw.endsWith("]")) {
                raw.removePrefix("[").removeSuffix("]").trim()
            } else {
                raw
            }
            val parsed = runCatching { json.decodeFromString<GeminiErrorEnvelope>(normalized) }.getOrNull()
            val error = parsed?.error
            if (error != null) {
                return formatApiError(error, fallbackCode = httpCode)
            }
        }
        return "Gemini API request failed (HTTP $httpCode)."
    }

    private fun formatApiError(error: GeminiApiError, fallbackCode: Int? = null): String {
        val code = error.code ?: fallbackCode
        val status = error.status?.takeIf { it.isNotBlank() }
        val message = error.message?.takeIf { it.isNotBlank() } ?: "Unknown Gemini API error"
        return buildString {
            append(message)
            if (code != null || status != null) {
                append(" (")
                if (code != null) append("HTTP ").append(code)
                if (code != null && status != null) append(" ")
                if (status != null) append(status)
                append(")")
            }
        }
    }
}
