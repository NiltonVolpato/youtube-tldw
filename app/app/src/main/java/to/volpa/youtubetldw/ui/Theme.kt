package to.volpa.youtubetldw.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

internal object TldwColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF111318)
    val SurfaceHighlight = Color(0xFF1D212A)
    val Divider = Color(0xFF1E222B)
    val Accent = Color(0xFFCC2929)
    val TextEmphasis = Color(0xFFE6EAF0)
    val TextPrimary = Color(0xFFCFD6E2)
    val TextSecondary = Color(0xFF8C95A6)
    val TextMuted = Color(0xFF5D6575)
    val ErrorSurface = Color(0xFF261215)
    val ErrorText = Color(0xFFFCA5A5)
    val SuccessText = Color(0xFF86EFAC)
    val FocusBorder = Color(0xFFC8D0DE)
}

private val TldwDarkColorScheme = darkColorScheme(
    primary = TldwColors.Accent,
    onPrimary = TldwColors.TextEmphasis,
    secondary = Color(0xFF60A5FA),
    onSecondary = Color.Black,
    background = TldwColors.Background,
    onBackground = TldwColors.TextPrimary,
    surface = TldwColors.Surface,
    onSurface = TldwColors.TextPrimary,
    surfaceVariant = TldwColors.SurfaceHighlight,
    onSurfaceVariant = TldwColors.TextSecondary,
    error = TldwColors.ErrorText,
)

@Composable
internal fun YouTubeTldwTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TldwDarkColorScheme,
        content = content,
    )
}
