package app.replayclips

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal object AppPalette {
    val page = Color(0xFF101419)
    val card = Color(0xFF1C232C)
    val ink = Color(0xFFF2F6FA)
    val muted = Color(0xFFBCCADA)
    val primary = Color(0xFF8DF2CE)
    val onPrimary = Color(0xFF092720)
    val tint = Color(0xFF293543)
    val accent = Color(0xFF91B7FF)
    val onAccent = Color(0xFF101D34)

    fun scheme() = darkColorScheme().copy(
        background = page, onBackground = ink, surface = card, onSurface = ink,
        primary = primary, onPrimary = onPrimary, primaryContainer = accent, onPrimaryContainer = onAccent,
        secondary = primary, onSecondary = onPrimary, secondaryContainer = tint, onSecondaryContainer = ink,
        tertiary = primary, onTertiary = onPrimary, surfaceVariant = tint, onSurfaceVariant = muted,
        outline = muted, outlineVariant = muted.copy(alpha = 0.42f), surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = tint, surfaceTint = primary
    )

}

internal data class Palette(val name: String, val label: String, val base: Long, val accent: Long, val highlight: Long) {
    companion object {
        val DEFAULT = Palette("DEFAULT", "Fractal", 0xFF91B7FF, 0xFF8DF2CE, 0xFFD1A4FF)
    }
}

internal const val MIN_ICON_DP = 36
internal const val MAX_ICON_DP = 144

internal val panelHeroShape = RoundedCornerShape(24.dp)
internal val panelCardShape = RoundedCornerShape(20.dp)
