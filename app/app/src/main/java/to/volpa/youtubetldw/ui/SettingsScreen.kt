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

@Composable
internal fun SettingsScreen(
    config: AppConfig,
    onSelectModel: (String) -> Unit,
    onRunSampleSummary: () -> Unit,
) {
    var customModel by remember(config.model) { mutableStateOf(config.model) }
    var customFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TldwColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 56.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = "YouTube TL;DW",
            color = TldwColors.TextPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Long-press any video in TizenTube Cobalt and select \"Summarize (TL;DW)\".",
            color = TldwColors.TextSecondary,
            fontSize = 18.sp,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(TldwColors.Surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Gemini Model",
                color = TldwColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    BasicTextField(
                        value = customModel,
                        onValueChange = { customModel = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = TldwColors.TextPrimary,
                            fontSize = 16.sp,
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
                .clip(RoundedCornerShape(16.dp))
                .background(TldwColors.Surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "API Key:",
                    color = TldwColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = config.maskedApiKey(),
                    color = if (config.hasApiKey) TldwColors.SuccessText else TldwColors.ErrorText,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = "Set or update via ADB:",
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
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onRunSampleSummary,
                enabled = config.hasApiKey,
            ) {
                Text("Test Summary with Sample Video")
            }
        }
    }
}
