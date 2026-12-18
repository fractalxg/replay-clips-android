package app.replayclips

import android.content.Context

internal enum class VideoQuality(val label: String, val width: Int, val height: Int, val bitrate: Int) {
    LOW("480p • 30 fps • 1,5 Mb/s", 848, 480, 1_500_000),
    MEDIUM("720p • 30 fps • 4 Mb/s", 1280, 720, 4_000_000),
    HIGH("1080p • 30 fps • 8 Mb/s", 1920, 1080, 8_000_000),
    NATIVE("Resolução da tela • 30 fps • 16 Mb/s", 0, 0, 16_000_000)
}

internal data class CaptureOptions(
    val seconds: Int = 30,
    val quality: VideoQuality = VideoQuality.NATIVE,
    val audio: Boolean = true,
    val appPalette: AppPalette = AppPalette.LAVANDA,
    val iconPalette: Palette = Palette.NEBULA,
    val iconSizeDp: Int = 60,
    val orbitFrames: Boolean = true,
    val gravityRipple: Boolean = true,
    val movingIcon: Boolean = false,
    val clipsEnabled: Boolean = true,
    val printsEnabled: Boolean = false,
    val screenColors: Boolean = false,
    val printDelaySeconds: Int = 0
) {
    fun store(context: Context) {
        preferences(context).edit()
            .putInt("seconds", seconds).putString("quality", quality.name)
            .putBoolean("audio", audio)
            .putString("appPalette", appPalette.name).putString("iconPalette", iconPalette.name)
            .putInt("iconSizeDp", iconSizeDp).putBoolean("orbitFrames", orbitFrames)
            .putBoolean("gravityRipple", gravityRipple).putBoolean("movingIcon", movingIcon)
            .putBoolean("clipsEnabled", clipsEnabled).putBoolean("printsEnabled", printsEnabled)
            .putBoolean("screenColors", screenColors).putInt("printDelaySeconds", printDelaySeconds).apply()
    }

    companion object {
        internal fun preferences(context: Context) =
            context.getSharedPreferences("capture", Context.MODE_PRIVATE)

        fun read(context: Context): CaptureOptions {
            val prefs = preferences(context)
            return CaptureOptions(
                seconds = prefs.getInt("seconds", 30).coerceIn(5, 180),
                quality = VideoQuality.entries.firstOrNull { it.name == prefs.getString("quality", null) } ?: VideoQuality.NATIVE,
                audio = prefs.getBoolean("audio", true),
                appPalette = AppPalette.fromPreference(prefs.getString("appPalette", null)),
                iconPalette = (Palette.entries + ScreenPalettes.read(context)).firstOrNull {
                    it.name == prefs.getString("iconPalette", null)
                } ?: Palette.NEBULA,
                iconSizeDp = prefs.getInt("iconSizeDp", when (prefs.getString("iconSize", null)) {
                    "SMALL" -> 48
                    "LARGE" -> 76
                    "EXTRA_LARGE" -> 92
                    else -> 60
                }).coerceIn(MIN_ICON_DP, MAX_ICON_DP),
                orbitFrames = prefs.getBoolean("orbitFrames", true),
                gravityRipple = prefs.getBoolean("gravityRipple", true),
                movingIcon = prefs.getBoolean("movingIcon", false),
                clipsEnabled = prefs.getBoolean("clipsEnabled", true),
                printsEnabled = prefs.getBoolean("printsEnabled", false),
                screenColors = prefs.getBoolean("screenColors", false),
                printDelaySeconds = prefs.getInt("printDelaySeconds", 0).coerceIn(0, 10)
            )
        }
    }
}
