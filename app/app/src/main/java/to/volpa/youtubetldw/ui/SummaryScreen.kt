package to.volpa.youtubetldw.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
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
import to.volpa.youtubetldw.gemini.FollowUpTurn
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
    val listState = rememberLazyListState()
    var questionDraft by remember { mutableStateOf("") }

    LaunchedEffect(state.followUpTurns.size) {
        if (state.followUpTurns.isNotEmpty()) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TldwColors.Background)
            .padding(horizontal = 48.dp, vertical = 28.dp),
    ) {
        HeaderBar(model = state.model, phase = state.phase, isFollowUpStreaming = state.isFollowUpStreaming)

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state.phase) {
                SummaryPhase.MISSING_API_KEY -> {
                    item(key = "missing_key") {
                        MissingApiKeyCard(onOpenSettings = onOpenSettings, onRetry = onRetry)
                    }
                }

                SummaryPhase.LOADING -> {
                    item(key = "loading") {
                        LoadingSummaryCard(videoUrl = state.videoUrl?.canonicalUrl.orEmpty(), model = state.model)
                    }
                }

                else -> {
                    if (parsed.headline != null || parsed.blocks.isNotEmpty()) {
                        item(key = "summary_card") {
                            SummaryBodyCard(
                                headline = parsed.headline,
                                blocks = parsed.blocks,
                                isStreaming = state.phase == SummaryPhase.STREAMING,
                            )
                        }
                    }
                }
            }

            itemsIndexed(
                items = state.followUpTurns,
                key = { index, turn -> "turn_${index}_${turn.question.hashCode()}" },
            ) { index, turn ->
                FollowUpTurnCard(
                    turn = turn,
                    isStreaming = state.isFollowUpStreaming && index == state.followUpTurns.lastIndex,
                )
            }

            if (state.errorMessage != null && state.phase != SummaryPhase.MISSING_API_KEY) {
                item(key = "error_card") {
                    ErrorCard(message = state.errorMessage, onRetry = onRetry)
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
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "TL;DW",
                    color = TldwColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = model,
                color = TldwColors.TextSecondary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace,
            )
            if (phase == SummaryPhase.STREAMING || isFollowUpStreaming) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "● Streaming…",
                    color = TldwColors.SuccessText,
                    fontSize = 14.sp,
                )
            }
        }
        Text(
            text = "Back to return to YouTube",
            color = TldwColors.TextMuted,
            fontSize = 14.sp,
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
            .clip(RoundedCornerShape(16.dp))
            .background(TldwColors.Surface)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Analyzing video with $model…",
            color = TldwColors.TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Gemini is processing the video and generating a spoiler-forward summary.",
            color = TldwColors.TextSecondary,
            fontSize = 17.sp,
        )
        if (videoUrl.isNotBlank()) {
            Text(
                text = videoUrl,
                color = TldwColors.TextMuted,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun SummaryBodyCard(
    headline: String?,
    blocks: List<to.volpa.youtubetldw.gemini.MarkdownBlock>,
    isStreaming: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TldwColors.Surface)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) TldwColors.FocusBorder.copy(alpha = 0.35f) else TldwColors.Surface,
                shape = RoundedCornerShape(16.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!headline.isNullOrBlank()) {
            Text(
                text = headline,
                color = TldwColors.TextPrimary,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (blocks.isNotEmpty()) {
            MarkdownBlocksView(blocks = blocks)
        } else if (isStreaming) {
            Text(
                text = "Writing summary…",
                color = TldwColors.TextSecondary,
                fontSize = 17.sp,
            )
        }
    }
}

@Composable
private fun FollowUpTurnCard(
    turn: FollowUpTurn,
    isStreaming: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    val blocks = remember(turn.answer) { SummaryPrompt.parseMarkdownBlocks(turn.answer) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TldwColors.Surface)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) TldwColors.FocusBorder.copy(alpha = 0.35f) else TldwColors.Surface,
                shape = RoundedCornerShape(16.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Q: ${turn.question}",
            color = TldwColors.Accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (blocks.isNotEmpty()) {
            MarkdownBlocksView(blocks = blocks)
        } else if (isStreaming) {
            Text(
                text = "Thinking…",
                color = TldwColors.TextSecondary,
                fontSize = 17.sp,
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
            .clip(RoundedCornerShape(16.dp))
            .background(TldwColors.Surface)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Gemini API key not configured",
            color = TldwColors.TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Set your key from your computer with ADB, then select Retry:",
            color = TldwColors.TextSecondary,
            fontSize = 17.sp,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TldwColors.Background)
                .padding(16.dp),
        ) {
            Text(
                text = ADB_CONFIGURE_HINT,
                color = TldwColors.SuccessText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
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
            .clip(RoundedCornerShape(16.dp))
            .background(TldwColors.ErrorSurface)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Could not complete request",
            color = TldwColors.ErrorText,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = message,
            color = TldwColors.TextPrimary,
            fontSize = 17.sp,
        )
        Button(onClick = onRetry) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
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
            .clip(RoundedCornerShape(14.dp))
            .background(TldwColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = onVoiceClick) {
            Icon(Icons.Default.Mic, contentDescription = "Ask by voice", modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Voice Q")
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(TldwColors.Background)
                .border(
                    width = if (inputFocused) 2.dp else 1.dp,
                    color = if (inputFocused) TldwColors.FocusBorder else TldwColors.SurfaceHighlight,
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (questionDraft.isEmpty()) {
                Text(
                    text = "Ask a follow-up question…",
                    color = TldwColors.TextMuted,
                    fontSize = 16.sp,
                )
            }
            BasicTextField(
                value = questionDraft,
                onValueChange = onQuestionDraftChange,
                singleLine = true,
                textStyle = TextStyle(color = TldwColors.TextPrimary, fontSize = 16.sp),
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
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send follow-up", modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Ask")
        }
    }
}
