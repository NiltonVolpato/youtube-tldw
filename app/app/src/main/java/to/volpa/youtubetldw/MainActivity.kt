package to.volpa.youtubetldw

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import to.volpa.youtubetldw.config.ConfigStore
import to.volpa.youtubetldw.gemini.OkHttpGeminiClient
import to.volpa.youtubetldw.gemini.OkHttpVideoMetadataClient
import to.volpa.youtubetldw.ui.SettingsScreen
import to.volpa.youtubetldw.ui.SummaryController
import to.volpa.youtubetldw.ui.SummaryScreen
import to.volpa.youtubetldw.ui.YouTubeTldwTheme
import to.volpa.youtubetldw.util.YouTubeUrlParser
import to.volpa.youtubetldw.util.YouTubeVideoUrl

/**
 * Single-activity entry point for YouTube TL;DW on Android TV.
 *
 * <p>When launched via {@link Intent#ACTION_SEND} with a YouTube URL, immediately streams a
 * Gemini summary and supports multi-turn follow-up questions. When launched directly from the
 * Android TV launcher, displays configuration status and model selection.
 */
class MainActivity : ComponentActivity() {
    private lateinit var configStore: ConfigStore
    private lateinit var controller: SummaryController

    private var showSummaryScreen by mutableStateOf(false)

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrEmpty()) {
            controller.askFollowUp(spoken)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configStore = ConfigStore.getInstance(applicationContext)
        val sharedHttpClient = OkHttpGeminiClient.defaultHttpClient()
        controller = SummaryController(
            scope = lifecycleScope,
            streamer = OkHttpGeminiClient(httpClient = sharedHttpClient),
            configProvider = { configStore.current() },
            metadataFetcher = OkHttpVideoMetadataClient(httpClient = sharedHttpClient),
        )

        handleIncomingIntent(intent)

        setContent {
            YouTubeTldwTheme {
                val config by configStore.config.collectAsState()
                val summaryState by controller.state.collectAsState()

                if (showSummaryScreen) {
                    SummaryScreen(
                        state = summaryState,
                        onRetry = { controller.retry() },
                        onAskFollowUp = { question -> controller.askFollowUp(question) },
                        onVoiceFollowUp = { launchVoiceQuestion() },
                        onOpenSettings = { showSummaryScreen = false },
                    )
                } else {
                    SettingsScreen(
                        config = config,
                        onSelectModel = { model -> configStore.update(model = model) },
                        onRunSampleSummary = {
                            showSummaryScreen = true
                            controller.startSummary(SAMPLE_VIDEO)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) {
            return
        }
        val rawUrl = intent.getStringExtra(Intent.EXTRA_TEXT)
        val parsed = try {
            YouTubeUrlParser.parse(rawUrl)
        } catch (exception: IllegalArgumentException) {
            Toast.makeText(this, exception.message ?: "Invalid YouTube URL", Toast.LENGTH_LONG).show()
            showSummaryScreen = false
            return
        }

        showSummaryScreen = true
        controller.startSummary(parsed)
    }

    private fun launchVoiceQuestion() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask a follow-up question")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "Voice input unavailable on this device; use the text box.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    companion object {
        private val SAMPLE_VIDEO = YouTubeVideoUrl(
            canonicalUrl = "https://www.youtube.com/watch?v=9hE5-98ZeCg",
            videoId = "9hE5-98ZeCg",
        )
    }
}
