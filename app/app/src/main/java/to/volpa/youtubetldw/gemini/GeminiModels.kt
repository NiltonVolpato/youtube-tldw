package to.volpa.youtubetldw.gemini

import kotlinx.serialization.Serializable

@Serializable
internal data class GeminiGenerateRequest(
    val contents: List<GeminiContent>,
    val systemInstruction: GeminiContent? = null,
)

@Serializable
internal data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

@Serializable
internal data class GeminiPart(
    val text: String? = null,
    val fileData: GeminiFileData? = null,
)

@Serializable
internal data class GeminiFileData(
    val mimeType: String,
    val fileUri: String,
)

@Serializable
internal data class GeminiStreamChunk(
    val candidates: List<GeminiCandidate>? = null,
    val error: GeminiApiError? = null,
)

@Serializable
internal data class GeminiCandidate(
    val content: GeminiResponseContent? = null,
    val finishReason: String? = null,
)

@Serializable
internal data class GeminiResponseContent(
    val parts: List<GeminiResponsePart>? = null,
)

@Serializable
internal data class GeminiResponsePart(
    val text: String? = null,
    val thought: Boolean = false,
)

@Serializable
internal data class GeminiErrorEnvelope(
    val error: GeminiApiError? = null,
)

@Serializable
internal data class GeminiApiError(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null,
)

/**
 * Explicit error raised when the Gemini API returns an error status or malformed response.
 */
internal class GeminiApiException(
    message: String,
    val httpCode: Int? = null,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
