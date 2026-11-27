package to.volpa.youtubetldw.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.tv.material3.Text
import to.volpa.youtubetldw.config.AppConfig
import to.volpa.youtubetldw.updater.AppReleaseInfo

internal sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data object UpToDate : AppUpdateUiState
    data class Available(val release: AppReleaseInfo) : AppUpdateUiState
    data class Downloading(val release: AppReleaseInfo) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

@Composable
internal fun SettingsScreen(
    config: AppConfig,
    appVersion: String,
    updateState: AppUpdateUiState,
    onSelectModel: (String) -> Unit,
    onRunSampleSummary: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onInstallUpdate: (AppReleaseInfo) -> Unit,
) {
    var customModel by remember(config.model) { mutableStateOf(config.model) }
    var customFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TldwColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 56.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "YouTube TL;DW",
                    color = TldwColors.TextEmphasis,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Long-press any video in TizenTube Cobalt and select \"Summarize (TL;DW)\".",
                    color = TldwColors.TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Light,
                )
            }
            Text(
                text = "v$appVersion",
                color = TldwColors.TextMuted,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(TldwColors.Surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Gemini Model",
                color = TldwColors.TextEmphasis,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (preset in AppConfig.MODEL_PRESETS) {
                    val selected = config.model == preset
                    Button(
                        onClick = { onSelectModel(preset) },
                        colors = ButtonDefaults.colors(
                            containerColor = if (selected) TldwColors.Accent else TldwColors.SurfaceHighlight,
                        ),
                    ) {
                        Text(text = if (selected) "✓ $preset" else preset)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TldwColors.Background)
                        .border(
                            width = if (customFocused) 2.dp else 1.dp,
                            color = if (customFocused) TldwColors.FocusBorder else TldwColors.SurfaceHighlight,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                    BasicTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TldwColors.TextPrimary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        cursorBrush = SolidColor(TldwColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (customModel.isNotBlank()) onSelectModel(customModel.trim())
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { customFocused = it.isFocused },
                    )
                }
                Button(
                    onClick = {
                        if (customModel.isNotBlank()) onSelectModel(customModel.trim())
                    },
                ) {
                    Text("Save Model")
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(TldwColors.Surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "API Key:",
                    color = TldwColors.TextEmphasis,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = config.maskedApiKey(),
                    color = if (config.hasApiKey) TldwColors.SuccessText else TldwColors.ErrorText,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = "Set or update via ADB:",
                color = TldwColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Light,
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
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onRunSampleSummary,
                    enabled = config.hasApiKey,
                ) {
                    Text("Test Summary with Sample Video")
                }

                when (updateState) {
                    is AppUpdateUiState.Available -> {
                        Button(
                            onClick = { onInstallUpdate(updateState.release) },
                            colors = ButtonDefaults.colors(containerColor = TldwColors.Accent),
                        ) {
                            Text("Update to ${updateState.release.tagName}")
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        Text(
                            text = "Downloading ${updateState.release.tagName}…",
                            color = TldwColors.SuccessText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Light,
                        )
                    }

                    AppUpdateUiState.Checking -> {
                        Text(
                            text = "Checking for updates…",
                            color = TldwColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Light,
                        )
                    }

                    AppUpdateUiState.UpToDate -> {
                        Button(
                            onClick = onCheckForUpdate,
                            colors = ButtonDefaults.colors(containerColor = TldwColors.SurfaceHighlight),
                        ) {
                            Text("Up to date")
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Button(
                            onClick = onCheckForUpdate,
                            colors = ButtonDefaults.colors(containerColor = TldwColors.SurfaceHighlight),
                        ) {
                            Text("Check Updates")
                        }
                        Text(
                            text = updateState.message,
                            color = TldwColors.ErrorText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Light,
                        )
                    }

                    AppUpdateUiState.Idle -> {
                        Button(
                            onClick = onCheckForUpdate,
                            colors = ButtonDefaults.colors(containerColor = TldwColors.SurfaceHighlight),
                        ) {
                            Text("Check for Updates")
                        }
                    }
                }
            }
        }
    }
}
