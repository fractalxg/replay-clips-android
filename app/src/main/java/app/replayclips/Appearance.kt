package app.replayclips

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal enum class AppPalette(
    val label: String, val page: Color, val card: Color, val ink: Color, val muted: Color,
    val primary: Color, val onPrimary: Color, val tint: Color, val accent: Color, val onAccent: Color
) {
    LAVANDA("Lavanda", Color(0xFFF9F2FB), Color(0xFFFFFBFF), Color(0xFF2C1835), Color(0xFF67556F),
        Color(0xFF62338B), Color.White, Color(0xFFEDDAFA), Color(0xFFC79AFF), Color(0xFF30114F)),
    CORAL("Coral", Color(0xFFFFF3ED), Color(0xFFFFFBF8), Color(0xFF341D24), Color(0xFF71585D),
        Color(0xFF8E3646), Color.White, Color(0xFFFFDBD4), Color(0xFFFFAB9E), Color(0xFF501B2A)),
    OCEANO("Oceano", Color(0xFFF0F6FB), Color(0xFFFAFCFF), Color(0xFF152C3C), Color(0xFF4A6170),
        Color(0xFF205A80), Color.White, Color(0xFFD5EAF9), Color(0xFF92CAEE), Color(0xFF102F48)),
    PISTACHE("Pistache", Color(0xFFF3F7EB), Color(0xFFFCFDF6), Color(0xFF233019), Color(0xFF56634B),
        Color(0xFF3B6132), Color.White, Color(0xFFE1EACF), Color(0xFFB3DA86), Color(0xFF243B10)),
    AMEIXA("Ameixa escura", Color(0xFF19141F), Color(0xFF251D2E), Color(0xFFF6EBFC), Color(0xFFCAB7D4),
        Color(0xFFD6B1FF), Color(0xFF352044), Color(0xFF3F314B), Color(0xFF55356B), Color(0xFFF5E7FF));

    val light get() = this != AMEIXA

    fun scheme() = (if (light) lightColorScheme() else darkColorScheme()).copy(
        background = page, onBackground = ink, surface = card, onSurface = ink,
        primary = primary, onPrimary = onPrimary, primaryContainer = accent, onPrimaryContainer = onAccent,
        secondary = primary, onSecondary = onPrimary, secondaryContainer = tint, onSecondaryContainer = ink,
        tertiary = primary, onTertiary = onPrimary, surfaceVariant = tint, onSurfaceVariant = muted,
        outline = muted, outlineVariant = muted.copy(alpha = 0.42f), surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = tint, surfaceTint = primary
    )

    companion object {
        fun fromPreference(value: String?): AppPalette = entries.firstOrNull { it.name == value } ?: when (value) {
            "SOLAR" -> CORAL
            "ELECTRIC" -> OCEANO
            "AURORA" -> PISTACHE
            else -> LAVANDA
        }
    }
}

internal data class Palette(val name: String, val label: String, val base: Long, val accent: Long, val highlight: Long) {
    companion object {
        val NEBULA = Palette("NEBULA", "Nebulosa", 0xFF9E59FF, 0xFFFF76CD, 0xFF60F3F5)
        val entries = listOf(NEBULA,
            Palette("SOLAR", "Solar", 0xFFFA7545, 0xFFFFB651, 0xFFFFEF81),
            Palette("AURORA", "Aurora", 0xFF29D993, 0xFF73F1B2, 0xFF77DCFF),
            Palette("ELECTRIC", "Elétrica", 0xFF527EFF, 0xFF62D6FF, 0xFFE898FF),
            Palette("DAWN", "Alvorada clara", 0xFF694BD0, 0xFFDE63A0, 0xFF27BFCF))
    }
}

internal const val MIN_ICON_DP = 36
internal const val MAX_ICON_DP = 144

internal val panelHeroShape = RoundedCornerShape(topStart = 32.dp, topEnd = 64.dp, bottomEnd = 32.dp, bottomStart = 12.dp)
internal val panelCardShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomEnd = 26.dp, bottomStart = 10.dp)
