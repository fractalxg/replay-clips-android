package app.replayclips

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbnails = object : LruCache<Uri, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: Uri, value: Bitmap) = value.allocationByteCount
}

@Composable
internal fun ClipThumbnail(uri: Uri) {
    val context = LocalContext.current.applicationContext
    val frame by produceState<Bitmap?>(thumbnails.get(uri), uri) {
        value = thumbnails.get(uri) ?: withContext(Dispatchers.IO) { loadFirstFrame(context, uri) }
    }
    val area = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)
    val bitmap = frame
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), contentDescription = "Primeiro quadro do clipe",
            modifier = area, contentScale = ContentScale.Fit)
    } else {
        Box(area.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

private fun loadFirstFrame(context: Context, uri: Uri): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 216)
            ?.also { thumbnails.put(uri, it) }
    } finally {
        retriever.release()
    }
}.getOrNull()
