package app.replayclips

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri

internal object OrbitFrames {
    fun read(context: Context, uri: Uri): List<Bitmap> = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0 } ?: return emptyList()
            listOf(0.25, 0.55, 0.85).mapNotNull { fraction ->
                retriever.getScaledFrameAtTime((duration * 1_000 * fraction).toLong(),
                    MediaMetadataRetriever.OPTION_CLOSEST, 144, 81)
            }
        } finally {
            retriever.release()
        }
    }.getOrDefault(emptyList())

    fun samples(): List<Bitmap> = listOf(0xFF7B49D2, 0xFF247B92, 0xFFBE5548).mapIndexed { index, sky ->
        Bitmap.createBitmap(144, 81, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawColor(sky.toInt())
            paint.color = 0xFFFFE0A5.toInt()
            canvas.drawCircle(30f + 40f * index, 25f, 13f, paint)
            paint.color = 0xFF24203E.toInt()
            for (block in 0..4) {
                val x = block * 30f
                canvas.drawRect(x, 46f - (block + index) % 3 * 8f, x + 26f, 81f, paint)
            }
        }
    }
}
