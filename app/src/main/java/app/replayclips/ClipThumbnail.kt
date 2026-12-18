package app.replayclips

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val thumbnails = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}
private val coverUpdates = mutableStateMapOf<Uri, Int>()

@Composable
internal fun ClipThumbnail(uri: Uri, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    clickLabel: String = "Reproduzir clipe", interactive: Boolean = true) {
    val context = LocalContext.current.applicationContext
    val revision = coverUpdates[uri] ?: 0
    val bitmap by produceState<Bitmap?>(null, uri, revision) {
        value = withContext(Dispatchers.IO) {
            val cover = coverFile(context, uri)
            val key = "$uri:${cover.lastModified()}:$revision"
            thumbnails.get(key) ?: (readCover(cover) ?: getFrame(context, uri, 0, 384, 216))
                ?.also { thumbnails.put(key, it) }
        }
    }
    val area = modifier.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .then(if (interactive) Modifier.clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick) else Modifier)
    val frame = bitmap
    Box(area, contentAlignment = Alignment.Center) {
        if (frame != null) {
            Image(frame.asImageBitmap(), contentDescription = null,
                modifier = Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        }
        Box(Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.64f), CircleShape),
            contentAlignment = Alignment.Center) {
            LibraryIcon(LibraryGlyph.PLAY, Color.White)
        }
    }
}

internal suspend fun saveClipCover(context: Context, uri: Uri, positionMs: Long) {
    withContext(Dispatchers.IO) { writeClipCover(context, uri, positionMs) }
    notifyCoverChanged(uri)
}

internal fun writeClipCover(context: Context, uri: Uri, positionMs: Long) {
    val frame = getFrame(context, uri, positionMs, 1280, 720) ?: error("Quadro indisponível")
    try {
        val path = coverFile(context, uri)
        check(path.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val cover = AtomicFile(path)
        val stream = cover.startWrite()
        try {
            check(frame.compress(Bitmap.CompressFormat.JPEG, 94, stream))
            cover.finishWrite(stream)
        } catch (failure: Exception) {
            cover.failWrite(stream)
            throw failure
        }
    } finally {
        frame.recycle()
    }
}

internal fun notifyCoverChanged(uri: Uri) {
    coverUpdates[uri] = (coverUpdates[uri] ?: 0) + 1
}

internal fun deleteClipCover(context: Context, uri: Uri) {
    AtomicFile(coverFile(context, uri)).delete()
    coverUpdates.remove(uri)
}

private fun coverFile(context: Context, uri: Uri): File =
    File(File(context.noBackupFilesDir, "clip-covers"), "${android.content.ContentUris.parseId(uri)}.jpg")

private fun readCover(path: File): Bitmap? = runCatching {
    AtomicFile(path).openRead().use { BitmapFactory.decodeStream(it) }
}.getOrNull()

private fun getFrame(context: Context, uri: Uri, positionMs: Long, width: Int, height: Int): Bitmap? = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.getScaledFrameAtTime(positionMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST, width, height)
    } finally {
        retriever.release()
    }
}.getOrNull()
