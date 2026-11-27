package to.volpa.youtubetldw.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Abstraction for streaming Gemini completions so ViewModel logic can be unit-tested deterministically.
 */
internal interface GeminiStreamer {
    fun streamGenerate(
        apiKey: String,
        model: String,
        request: GeminiGenerateRequest,
    ): Flow<String>
}

/**
 * OkHttp-backed Gemini REST API client using `streamGenerateContent?alt=sse`.
 */
internal class OkHttpGeminiClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
) : GeminiStreamer {
    override fun streamGenerate(
        apiKey: String,
        model: String,
        request: GeminiGenerateRequest,
    ): Flow<String> = flow {
        val cleanedKey = apiKey.trim()
        require(cleanedKey.isNotEmpty()) { "Gemini API key is not configured." }
        val cleanedModel = model.trim()
        require(cleanedModel.isNotEmpty()) { "Gemini model must not be blank." }

        val encodedModel = URLEncoder.encode(cleanedModel, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val endpointUrl = "${baseUrl.trimEnd('/')}/v1beta/models/$encodedModel:streamGenerateContent?alt=sse"
        val jsonBody = GeminiSseParser.json.encodeToString(request)

        val httpRequest = Request.Builder()
            .url(endpointUrl)
            .header("x-goog-api-key", cleanedKey)
            .header("Accept", "text/event-stream")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(httpRequest)
        try {
            call.execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    val errorText = body.string()
                    throw GeminiApiException(
                        message = GeminiSseParser.parseHttpErrorMessage(response.code, errorText),
                        httpCode = response.code,
                    )
                }

                val source = body.source()
                val eventData = StringBuilder()

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.startsWith("data:") -> {
                            val fragment = line.removePrefix("data:").trimStart()
                            if (eventData.isNotEmpty()) {
                                eventData.append('\n')
                            }
                            eventData.append(fragment)
                        }
                        line.isEmpty() -> {
                            if (eventData.isNotEmpty()) {
                                val delta = GeminiSseParser.parseDataPayload(eventData.toString())
                                eventData.clear()
                                if (delta != null) {
                                    emit(delta)
                                }
                            }
                        }
                    }
                }

                if (eventData.isNotEmpty()) {
                    val delta = GeminiSseParser.parseDataPayload(eventData.toString())
                    if (delta != null) {
                        emit(delta)
                    }
                }
            }
        } catch (exception: IOException) {
            currentCoroutineContext().ensureActive()
            throw GeminiApiException(
                message = "Network error while contacting Gemini: ${exception.message ?: "connection failed"}",
                cause = exception,
            )
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build()
    }
}
