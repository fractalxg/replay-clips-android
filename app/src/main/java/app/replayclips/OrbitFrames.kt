package app.replayclips

import android.content.Context
import android.graphics.Bitmap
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
}
