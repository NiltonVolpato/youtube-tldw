package to.volpa.youtubetldw.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import to.volpa.youtubetldw.config.AppConfig
import to.volpa.youtubetldw.gemini.FollowUpTurn
import to.volpa.youtubetldw.gemini.GeminiStreamer
import to.volpa.youtubetldw.gemini.SummaryPrompt
import to.volpa.youtubetldw.gemini.VideoMetadata
import to.volpa.youtubetldw.gemini.VideoMetadataFetcher
import to.volpa.youtubetldw.util.YouTubeVideoUrl

internal enum class SummaryPhase {
    IDLE,
    MISSING_API_KEY,
    LOADING,
    STREAMING,
    READY,
    ERROR,
}

internal data class SummaryUiState(
    val videoUrl: YouTubeVideoUrl? = null,
    val videoMetadata: VideoMetadata? = null,
    val model: String = AppConfig.DEFAULT_MODEL,
    val phase: SummaryPhase = SummaryPhase.IDLE,
    val summaryMarkdown: String = "",
    val followUpTurns: List<FollowUpTurn> = emptyList(),
    val isFollowUpStreaming: Boolean = false,
    val errorMessage: String? = null,
) {
    val canAskFollowUp: Boolean
        get() = phase == SummaryPhase.READY && !isFollowUpStreaming && summaryMarkdown.isNotBlank()
}

/**
 * Pure coroutine state holder for video summarization and multi-turn follow-up Q&A.
 */
internal class SummaryController(
    private val scope: CoroutineScope,
    private val streamer: GeminiStreamer,
    private val configProvider: () -> AppConfig,
    private val metadataFetcher: VideoMetadataFetcher? = null,
) {
    private val _state = MutableStateFlow(SummaryUiState())
    val state: StateFlow<SummaryUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var metadataJob: Job? = null
    private var lastFailedFollowUp: String? = null

    fun startSummary(videoUrl: YouTubeVideoUrl) {
        activeJob?.cancel()
        metadataJob?.cancel()
        lastFailedFollowUp = null

        val config = configProvider()
        if (!config.hasApiKey) {
            _state.value = SummaryUiState(
                videoUrl = videoUrl,
                model = config.model,
                phase = SummaryPhase.MISSING_API_KEY,
                errorMessage = "Gemini API key is not configured yet.",
            )
            launchMetadataFetch(videoUrl)
            return
        }

        _state.value = SummaryUiState(
            videoUrl = videoUrl,
            model = config.model,
            phase = SummaryPhase.LOADING,
        )
        launchMetadataFetch(videoUrl)

        activeJob = scope.launch {
            val request = SummaryPrompt.buildInitialRequest(videoUrl.canonicalUrl)
            val buffer = StringBuilder()
            try {
                streamer.streamGenerate(config.apiKey, config.model, request).collect { delta ->
                    buffer.append(delta)
                    _state.update { current ->
                        current.copy(
                            phase = SummaryPhase.STREAMING,
                            summaryMarkdown = buffer.toString(),
                            errorMessage = null,
                        )
                    }
                }
                if (buffer.isBlank()) {
                    _state.update { current ->
                        current.copy(
                            phase = SummaryPhase.ERROR,
                            errorMessage = "Gemini returned an empty summary. Make sure the video is public.",
                        )
                    }
                } else {
                    _state.update { current ->
                        current.copy(phase = SummaryPhase.READY, errorMessage = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update { current ->
                    current.copy(
                        phase = SummaryPhase.ERROR,
                        errorMessage = error.message ?: "Failed to summarize video.",
                    )
                }
            }
        }
    }

    fun askFollowUp(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return

        val snapshot = _state.value
        val videoUrl = snapshot.videoUrl ?: return
        if (snapshot.summaryMarkdown.isBlank() || snapshot.isFollowUpStreaming) return

        val config = configProvider()
        if (!config.hasApiKey) {
            _state.update { it.copy(errorMessage = "Gemini API key is not configured.") }
            return
        }

        activeJob?.cancel()
        lastFailedFollowUp = null

        val priorTurns = snapshot.followUpTurns
        val turnIndex = priorTurns.size
        _state.update { current ->
            current.copy(
                model = config.model,
                followUpTurns = priorTurns + FollowUpTurn(question = question, answer = ""),
                isFollowUpStreaming = true,
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            val request = SummaryPrompt.buildFollowUpRequest(
                videoUrl = videoUrl.canonicalUrl,
                initialSummary = snapshot.summaryMarkdown,
                previousTurns = priorTurns,
                nextQuestion = question,
            )
            val buffer = StringBuilder()
            try {
                streamer.streamGenerate(config.apiKey, config.model, request).collect { delta ->
                    buffer.append(delta)
                    _state.update { current ->
                        val updatedTurns = current.followUpTurns.toMutableList()
                        if (turnIndex in updatedTurns.indices) {
                            updatedTurns[turnIndex] = updatedTurns[turnIndex].copy(answer = buffer.toString())
                        }
                        current.copy(followUpTurns = updatedTurns)
                    }
                }
                if (buffer.isBlank()) {
                    lastFailedFollowUp = question
                    _state.update { current ->
                        current.copy(
                            followUpTurns = priorTurns,
                            isFollowUpStreaming = false,
                            errorMessage = "Gemini returned an empty answer.",
                        )
                    }
                } else {
                    _state.update { current ->
                        current.copy(isFollowUpStreaming = false, errorMessage = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                lastFailedFollowUp = question
                _state.update { current ->
                    current.copy(
                        followUpTurns = priorTurns,
                        isFollowUpStreaming = false,
                        errorMessage = error.message ?: "Follow-up request failed.",
                    )
                }
            }
        }
    }

    fun retry() {
        val snapshot = _state.value
        val pendingFollowUp = lastFailedFollowUp
        if (pendingFollowUp != null && snapshot.phase == SummaryPhase.READY) {
            askFollowUp(pendingFollowUp)
        } else {
            val videoUrl = snapshot.videoUrl ?: return
            startSummary(videoUrl)
        }
    }

    fun cancel() {
        activeJob?.cancel()
        metadataJob?.cancel()
    }

    private fun launchMetadataFetch(videoUrl: YouTubeVideoUrl) {
        val fetcher = metadataFetcher ?: return
        metadataJob = scope.launch {
            val metadata = runCatching { fetcher.fetch(videoUrl) }.getOrNull() ?: return@launch
            _state.update { current ->
                if (current.videoUrl == videoUrl) {
                    current.copy(videoMetadata = metadata)
                } else {
                    current
                }
            }
        }
    }
}
