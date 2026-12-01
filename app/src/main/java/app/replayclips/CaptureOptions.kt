package app.replayclips

import android.content.Context

enum class VideoQuality(val label: String, val width: Int, val height: Int, val bitrate: Int) {
    LOW("480p • 30 fps • 1,5 Mb/s", 848, 480, 1_500_000),
    MEDIUM("720p • 30 fps • 4 Mb/s", 1280, 720, 4_000_000),
    HIGH("1080p • 30 fps • 8 Mb/s", 1920, 1080, 8_000_000)
}

data class CaptureOptions(
    val seconds: Int = 30,
    val quality: VideoQuality = VideoQuality.MEDIUM,
    val audio: Boolean = true,
    val overlay: Boolean = false,
    val appPalette: Palette = Palette.NEBULA,
    val iconPalette: Palette = Palette.NEBULA,
    val iconSize: FloatingSize = FloatingSize.MEDIUM
) {
    fun store(context: Context) {
        preferences(context).edit()
            .putInt("seconds", seconds).putString("quality", quality.name)
            .putBoolean("audio", audio).putBoolean("overlay", overlay)
            .putString("appPalette", appPalette.name).putString("iconPalette", iconPalette.name)
            .putString("iconSize", iconSize.name).apply()
    }

    companion object {
        internal fun preferences(context: Context) =
            context.getSharedPreferences("capture", Context.MODE_PRIVATE)

        fun read(context: Context): CaptureOptions {
            val prefs = preferences(context)
            return CaptureOptions(
                seconds = prefs.getInt("seconds", 30).coerceIn(5, 180),
                quality = VideoQuality.entries.firstOrNull { it.name == prefs.getString("quality", null) } ?: VideoQuality.MEDIUM,
                audio = prefs.getBoolean("audio", true),
                overlay = prefs.getBoolean("overlay", false),
                appPalette = Palette.entries.firstOrNull { it.name == prefs.getString("appPalette", null) } ?: Palette.NEBULA,
                iconPalette = Palette.entries.firstOrNull { it.name == prefs.getString("iconPalette", null) } ?: Palette.NEBULA,
                iconSize = FloatingSize.entries.firstOrNull { it.name == prefs.getString("iconSize", null) } ?: FloatingSize.MEDIUM
            )
        }
    }
}
