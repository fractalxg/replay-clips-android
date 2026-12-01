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
    val overlay: Boolean = false
) {
    fun store(context: Context) {
        context.getSharedPreferences("capture", Context.MODE_PRIVATE).edit()
            .putInt("seconds", seconds).putString("quality", quality.name)
            .putBoolean("audio", audio).putBoolean("overlay", overlay).apply()
    }

    companion object {
        fun read(context: Context): CaptureOptions {
            val prefs = context.getSharedPreferences("capture", Context.MODE_PRIVATE)
            return CaptureOptions(
                prefs.getInt("seconds", 30).coerceIn(5, 180),
                VideoQuality.entries.firstOrNull { it.name == prefs.getString("quality", null) } ?: VideoQuality.MEDIUM,
                prefs.getBoolean("audio", true), prefs.getBoolean("overlay", false)
            )
        }
    }
}
