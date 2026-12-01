package app.replayclips

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class Palette(val label: String, val base: Long, val accent: Long, val highlight: Long, val light: Boolean = false) {
    NEBULA("Nebulosa", 0xFF9E59FF, 0xFFFF76CD, 0xFF60F3F5),
    SOLAR("Solar", 0xFFFA7545, 0xFFFFB651, 0xFFFFEF81),
    AURORA("Aurora", 0xFF29D993, 0xFF73F1B2, 0xFF77DCFF),
    ELECTRIC("Elétrica", 0xFF527EFF, 0xFF62D6FF, 0xFFE898FF),
    DAWN("Alvorada clara", 0xFF694BD0, 0xFFDE63A0, 0xFF27BFCF, light = true)
}

internal fun Palette.appColors() = if (light) lightColorScheme(
    primary = Color(0xFF5632A9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DEFF),
    onPrimaryContainer = Color(0xFF271253),
    secondary = Color(0xFF9D3068),
    onSecondary = Color.White,
    tertiary = Color(0xFF00616F),
    onTertiary = Color.White,
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF211734),
    surface = Color(0xFFFAF4FF),
    surfaceVariant = Color(0xFFEAE1F3),
    onSurface = Color(0xFF211734),
    onSurfaceVariant = Color(0xFF514361),
    outline = Color(0xFF80718F)
) else darkColorScheme(
    primary = lerp(Color(base), Color.White, 0.45f),
    onPrimary = lerp(Color(0xFF10091A), Color(base), 0.17f),
    primaryContainer = lerp(Color(0xFF10091A), Color(base), 0.39f),
    onPrimaryContainer = Color(0xFFF9F0FF),
    secondary = Color(accent),
    tertiary = Color(highlight),
    background = lerp(Color(0xFF0B0812), Color(base), 0.055f),
    surface = lerp(Color(0xFF100D17), Color(base), 0.11f),
    surfaceVariant = lerp(Color(0xFF12101A), Color(base), 0.24f),
    onSurface = Color(0xFFF9F0FF),
    onSurfaceVariant = Color(0xFFE8DAF2),
    outline = lerp(Color(0xFFA59AB1), Color(accent), 0.25f)
)

enum class FloatingSize(val label: String, val diameterDp: Int) {
    SMALL("Pequeno", 48),
    MEDIUM("Médio", 60),
    LARGE("Grande", 76),
    EXTRA_LARGE("Extra grande", 92)
}
