package to.volpa.youtubetldw.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import to.volpa.youtubetldw.gemini.FollowUpTurn
import to.volpa.youtubetldw.gemini.MarkdownBlock
import to.volpa.youtubetldw.gemini.SummaryPrompt

internal const val ADB_CONFIGURE_HINT =
    "adb shell am broadcast -a to.volpa.youtubetldw.CONFIGURE \\\n" +
        "  -n to.volpa.youtubetldw/.config.ConfigReceiver \\\n" +
        "  --es api_key \"YOUR_GEMINI_API_KEY\""

@Composable
internal fun SummaryScreen(
    state: SummaryUiState,
    onRetry: () -> Unit,
    onAskFollowUp: (String) -> Unit,
    onVoiceFollowUp: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val parsed = remember(state.summaryMarkdown) {
        SummaryPrompt.parseSummary(state.summaryMarkdown)
    }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val scrollStepPx = with(LocalDensity.current) { 180.dp.toPx() }
    val readerFocusRequester = remember { FocusRequester() }
    var readerFocused by remember { mutableStateOf(false) }
    var questionDraft by remember { mutableStateOf("") }

    // Put D-pad focus on the scrollable summary pane as soon as content arrives so Up/Down scrolls immediately.
    LaunchedEffect(state.phase) {
        if (state.phase == SummaryPhase.STREAMING || state.phase == SummaryPhase.READY) {
            runCatching { readerFocusRequester.requestFocus() }
        }
    }

    // Auto-scroll to newest follow-up turn when submitted or streaming completes.
    LaunchedEffect(state.followUpTurns.size, state.isFollowUpStreaming) {
        if (state.followUpTurns.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TldwColors.Background)
            .padding(horizontal = 36.dp, vertical = 20.dp),
    ) {
        HeaderBar(
            model = state.model,
            phase = state.phase,
            isFollowUpStreaming = state.isFollowUpStreaming,
            canScrollUp = scrollState.canScrollBackward,
            canScrollDown = scrollState.canScrollForward,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (readerFocused) 2.dp else 0.dp,
                    color = if (readerFocused) TldwColors.FocusBorder.copy(alpha = 0.35f) else TldwColors.Background,
                    shape = RoundedCornerShape(14.dp),
                )
                .focusRequester(readerFocusRequester)
                .onFocusChanged { readerFocused = it.isFocused }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) {
                        return@onPreviewKeyEvent false
                    }
                    when (keyEvent.key) {
                        Key.DirectionDown -> {
                            if (scrollState.canScrollForward) {
                                coroutineScope.launch { scrollState.animateScrollBy(scrollStepPx) }
                                true
                            } else {
                                // At bottom of text: let focus move down to Follow-Up bar or Retry button.
                                false
                            }
                        }

                        Key.DirectionUp -> {
                            if (scrollState.canScrollBackward) {
                                coroutineScope.launch { scrollState.animateScrollBy(-scrollStepPx) }
                                true
                            } else {
                                false
                            }
                        }

                        else -> false
                    }
                }
                .focusable(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (state.phase) {
                    SummaryPhase.MISSING_API_KEY -> {
                        MissingApiKeyCard(onOpenSettings = onOpenSettings, onRetry = onRetry)
                    }

                    SummaryPhase.LOADING -> {
                        LoadingSummaryCard(
                            videoUrl = state.videoUrl?.canonicalUrl.orEmpty(),
                            model = state.model,
                        )
                    }

                    else -> {
                        if (parsed.headline != null || parsed.blocks.isNotEmpty()) {
                            SummaryBodyCard(
                                headline = parsed.headline,
                                blocks = parsed.blocks,
                                isStreaming = state.phase == SummaryPhase.STREAMING,
                            )
                        }
                    }
                }

                state.followUpTurns.forEachIndexed { index, turn ->
                    FollowUpTurnCard(
                        turn = turn,
                        isStreaming = state.isFollowUpStreaming && index == state.followUpTurns.lastIndex,
                    )
                }

                if (state.errorMessage != null && state.phase != SummaryPhase.MISSING_API_KEY) {
                    ErrorCard(message = state.errorMessage, onRetry = onRetry)
                }
            }
        }

        if (state.canAskFollowUp) {
            Spacer(modifier = Modifier.height(10.dp))
            FollowUpInputBar(
                questionDraft = questionDraft,
                onQuestionDraftChange = { questionDraft = it },
                onSubmit = {
                    val trimmed = questionDraft.trim()
                    if (trimmed.isNotEmpty()) {
                        questionDraft = ""
                        onAskFollowUp(trimmed)
                    }
                },
                onVoiceClick = onVoiceFollowUp,
            )
        }
    }
}

@Composable
private fun HeaderBar(
    model: String,
    phase: SummaryPhase,
    isFollowUpStreaming: Boolean,
    canScrollUp: Boolean,
    canScrollDown: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TldwColors.Accent)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "TL;DW",
                    color = TldwColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = model,
                color = TldwColors.TextSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
            )
            if (phase == SummaryPhase.STREAMING || isFollowUpStreaming) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "● Streaming…",
                    color = TldwColors.SuccessText,
                    fontSize = 13.sp,
                )
            }
        }
        val hintText = when {
            canScrollUp && canScrollDown -> "▲▼ D-pad to scroll  •  Back to return"
            canScrollDown -> "▼ D-pad down for more  •  Back to return"
            canScrollUp -> "▲ D-pad up to scroll  •  Back to return"
            else -> "Back to return to YouTube"
        }
        Text(
            text = hintText,
            color = TldwColors.TextMuted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun LoadingSummaryCard(
    videoUrl: String,
    model: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.Surface)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Analyzing video with $model…",
            color = TldwColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Gemini is processing the video and generating a spoiler-forward summary.",
            color = TldwColors.TextSecondary,
            fontSize = 15.sp,
        )
        if (videoUrl.isNotBlank()) {
            Text(
                text = videoUrl,
                color = TldwColors.TextMuted,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun SummaryBodyCard(
    headline: String?,
    blocks: List<MarkdownBlock>,
    isStreaming: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.Surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!headline.isNullOrBlank()) {
            Text(
                text = headline,
                color = TldwColors.TextPrimary,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (blocks.isNotEmpty()) {
            MarkdownBlocksView(blocks = blocks)
        } else if (isStreaming) {
            Text(
                text = "Writing summary…",
                color = TldwColors.TextSecondary,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun FollowUpTurnCard(
    turn: FollowUpTurn,
    isStreaming: Boolean,
) {
    val blocks = remember(turn.answer) { SummaryPrompt.parseMarkdownBlocks(turn.answer) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.Surface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Q: ${turn.question}",
            color = TldwColors.Accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (blocks.isNotEmpty()) {
            MarkdownBlocksView(blocks = blocks)
        } else if (isStreaming) {
            Text(
                text = "Thinking…",
                color = TldwColors.TextSecondary,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun MissingApiKeyCard(
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.Surface)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Gemini API key not configured",
            color = TldwColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Set your key from your computer with ADB, then select Retry:",
            color = TldwColors.TextSecondary,
            fontSize = 15.sp,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TldwColors.Background)
                .padding(14.dp),
        ) {
            Text(
                text = ADB_CONFIGURE_HINT,
                color = TldwColors.SuccessText,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.colors(containerColor = TldwColors.SurfaceHighlight),
            ) {
                Text("Open Settings")
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.ErrorSurface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Could not complete request",
            color = TldwColors.ErrorText,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = message,
            color = TldwColors.TextPrimary,
            fontSize = 15.sp,
        )
        Button(onClick = onRetry) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun FollowUpInputBar(
    questionDraft: String,
    onQuestionDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVoiceClick: () -> Unit,
) {
    var inputFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TldwColors.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(onClick = onVoiceClick) {
            Icon(Icons.Default.Mic, contentDescription = "Ask by voice", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Voice Q", fontSize = 14.sp)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(TldwColors.Background)
                .border(
                    width = if (inputFocused) 2.dp else 1.dp,
                    color = if (inputFocused) TldwColors.FocusBorder else TldwColors.SurfaceHighlight,
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (questionDraft.isEmpty()) {
                Text(
                    text = "Ask a follow-up question…",
                    color = TldwColors.TextMuted,
                    fontSize = 14.sp,
                )
            }
            BasicTextField(
                value = questionDraft,
                onValueChange = onQuestionDraftChange,
                singleLine = true,
                textStyle = TextStyle(color = TldwColors.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(TldwColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { inputFocused = it.isFocused },
            )
        }

        Button(
            onClick = onSubmit,
            enabled = questionDraft.isNotBlank(),
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send follow-up", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Ask", fontSize = 14.sp)
        }
    }
}
