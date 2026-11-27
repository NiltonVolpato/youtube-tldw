package to.volpa.youtubetldw.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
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
import to.volpa.youtubetldw.gemini.SummaryPrompt
import to.volpa.youtubetldw.gemini.VideoMetadata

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
    var questionDraft by remember { mutableStateOf("") }

    // Put D-pad focus on the scrollable right pane as soon as content arrives so Up/Down scrolls immediately.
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

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            VideoContextColumn(
                metadata = state.videoMetadata,
                tldwHeadline = parsed.headline,
                videoUrl = state.videoUrl?.canonicalUrl,
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight(),
            )

            Box(
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                    .focusRequester(readerFocusRequester)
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
                        .padding(top = 2.dp, bottom = 24.dp, end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (state.phase) {
                        SummaryPhase.MISSING_API_KEY -> {
                            MissingApiKeyCard(onOpenSettings = onOpenSettings, onRetry = onRetry)
                        }

                        SummaryPhase.LOADING -> {
                            LoadingSummaryNotice(model = state.model)
                        }

                        else -> {
                            if (parsed.blocks.isNotEmpty()) {
                                MarkdownBlocksView(blocks = parsed.blocks)
                            } else if (state.phase == SummaryPhase.STREAMING) {
                                Text(
                                    text = "Writing summary…",
                                    color = TldwColors.TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Light,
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

                if (scrollState.canScrollBackward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(24.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(TldwColors.Background, Color.Transparent),
                                ),
                            ),
                    )
                }

                if (scrollState.canScrollForward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, TldwColors.Background),
                                ),
                            ),
                    )
                }
            }
        }

        if (state.canAskFollowUp) {
            Spacer(modifier = Modifier.height(12.dp))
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TldwColors.Surface)
            .padding(horizontal = 16.dp, vertical = 10.dp),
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
                    color = TldwColors.TextEmphasis,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = model,
                color = TldwColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
            )
            if (phase == SummaryPhase.STREAMING || isFollowUpStreaming) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "● Streaming…",
                    color = TldwColors.SuccessText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Light,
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Light,
        )
    }
}

@Composable
private fun VideoContextColumn(
    metadata: VideoMetadata?,
    tldwHeadline: String?,
    videoUrl: String?,
    modifier: Modifier = Modifier,
) {
    val thumbnailBitmap = remember(metadata?.thumbnailBytes) {
        metadata?.thumbnailBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(TldwColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnailBitmap != null) {
                Image(
                    bitmap = thumbnailBitmap,
                    contentDescription = metadata?.originalTitle ?: "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = "YouTube Video",
                    color = TldwColors.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Light,
                )
            }
        }

        if (!metadata?.originalTitle.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = metadata.originalTitle,
                    color = TldwColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                )
                if (!metadata.channelName.isNullOrBlank()) {
                    Text(
                        text = metadata.channelName,
                        color = TldwColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Light,
                    )
                }
            }
        } else if (!videoUrl.isNullOrBlank()) {
            Text(
                text = videoUrl,
                color = TldwColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        if (!tldwHeadline.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TldwColors.Divider),
            )
            Text(
                text = tldwHeadline,
                color = TldwColors.TextEmphasis,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun LoadingSummaryNotice(model: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Analyzing video with $model…",
            color = TldwColors.TextEmphasis,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "Gemini is watching the video and preparing a spoiler-forward summary.",
            color = TldwColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Light,
        )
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
            .clip(RoundedCornerShape(10.dp))
            .background(TldwColors.Surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Q: ${turn.question}",
            color = TldwColors.Accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        if (blocks.isNotEmpty()) {
            MarkdownBlocksView(blocks = blocks)
        } else if (isStreaming) {
            Text(
                text = "Thinking…",
                color = TldwColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Light,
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
            .clip(RoundedCornerShape(12.dp))
            .background(TldwColors.Surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Gemini API key not configured",
            color = TldwColors.TextEmphasis,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "Set your key from your computer with ADB, then select Retry:",
            color = TldwColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Light,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(TldwColors.Background)
                .padding(12.dp),
        ) {
            Text(
                text = ADB_CONFIGURE_HINT,
                color = TldwColors.SuccessText,
                fontSize = 12.sp,
                lineHeight = 18.sp,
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
            .clip(RoundedCornerShape(12.dp))
            .background(TldwColors.ErrorSurface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Could not complete request",
            color = TldwColors.ErrorText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = message,
            color = TldwColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Light,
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
            Text("Voice Q", fontSize = 13.sp)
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
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Light,
                )
            }
            BasicTextField(
                value = questionDraft,
                onValueChange = onQuestionDraftChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = TldwColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Light,
                ),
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
            Text("Ask", fontSize = 13.sp)
        }
    }
}
