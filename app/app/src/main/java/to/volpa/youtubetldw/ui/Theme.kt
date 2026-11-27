package to.volpa.youtubetldw.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

internal object TldwColors {
    val Background = Color(0xFF0E1014)
    val Surface = Color(0xFF181C23)
    val SurfaceHighlight = Color(0xFF232936)
    val Accent = Color(0xFFE53935)
    val AccentSoft = Color(0xFF3A1A1B)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFFA0A8B8)
    val TextMuted = Color(0xFF6B7280)
    val ErrorSurface = Color(0xFF2D1619)
    val ErrorText = Color(0xFFFCA5A5)
    val SuccessText = Color(0xFF86EFAC)
    val FocusBorder = Color(0xFFF3F4F6)
}

private val TldwDarkColorScheme = darkColorScheme(
    primary = TldwColors.Accent,
    onPrimary = Color.White,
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
