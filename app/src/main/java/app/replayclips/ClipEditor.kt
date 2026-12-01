package app.replayclips

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.VideoView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

internal data class Clip(val uri: Uri, val name: String, val dateMillis: Long, val bytes: Long, val duration: Long)
internal data class Cut(val start: Long, val end: Long)

internal fun remaining(duration: Long, cuts: List<Cut>): List<Cut> = buildList {
    var position = 0L
    for (cut in cuts.sortedBy { it.start }) {
        val start = cut.start.coerceIn(0, duration)
        val end = cut.end.coerceIn(start, duration)
        if (start > position) add(Cut(position, start))
        position = maxOf(position, end)
    }
    if (position < duration) add(Cut(position, duration))
}

internal fun clipTime(ms: Long): String =
    String.format(Locale.ROOT, "%d:%04.1f", ms / 60_000, (ms % 60_000) / 1_000.0)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClipEditor(clip: Clip, exporting: Boolean, close: () -> Unit, export: (List<Cut>) -> Unit) {
    val total = clip.duration
    var selected by remember(clip.uri) {
        mutableStateOf(0f..minOf(3000f, total.toFloat()))
    }
    var cuts by remember(clip.uri) { mutableStateOf(emptyList<Cut>()) }
    var player by remember(clip.uri) { mutableStateOf<VideoView?>(null) }
    val kept = remaining(total, cuts)
    Dialog(onDismissRequest = { if (!exporting) close() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Editar clipe", style = MaterialTheme.typography.titleLarge)
                AndroidView(
                    factory = { context ->
                        VideoView(context).apply {
                            setVideoURI(clip.uri)
                            setOnPreparedListener { seekTo(1) }
                            player = this
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9),
                    onReset = null,
                    onRelease = { it.stopPlayback() },
                    update = {}
                )
                Text("Trecho para remover • ${clipTime(selected.start.roundToLong())}–${clipTime(selected.endInclusive.roundToLong())}")
                RangeSlider(
                    value = selected, onValueChange = { selected = it },
                    valueRange = 0f..total.toFloat(), enabled = !exporting,
                    onValueChangeFinished = {
                        player?.pause()
                        player?.seekTo(selected.start.toInt())
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { player?.apply { if (isPlaying) pause() else start() } },
                        enabled = !exporting
                    ) { Text("Prévia") }
                    OutlinedButton(
                        onClick = {
                            player?.pause()
                            cuts = (cuts + Cut(selected.start.roundToLong(), selected.endInclusive.roundToLong()))
                                .distinct().sortedBy { it.start }
                        },
                        enabled = !exporting && selected.endInclusive - selected.start >= 100
                    ) { Text("Marcar corte") }
                }
                for (cut in cuts) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${clipTime(cut.start)}–${clipTime(cut.end)}", Modifier.padding(top = 12.dp))
                        TextButton(onClick = { cuts = cuts - cut }, enabled = !exporting) { Text("Desfazer") }
                    }
                }
                if (exporting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Exportando MP4…")
                } else if (cuts.isNotEmpty()) {
                    Text(if (kept.isEmpty()) "Mantenha pelo menos uma parte do clipe."
                        else "Duração após os cortes • ${clipTime(kept.sumOf { it.end - it.start })}")
                }
                Row {
                    TextButton(onClick = close, enabled = !exporting) { Text("Fechar") }
                    Button(
                        onClick = { player?.pause(); export(kept) },
                        enabled = !exporting && cuts.isNotEmpty() && kept.isNotEmpty()
                    ) { Text("Salvar cópia") }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal suspend fun exportEdit(context: Context, clip: Clip, portions: List<Cut>) {
    val directory = withContext(Dispatchers.IO) {
        java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "replay-edit-").toFile()
    }
    val file = File(directory, "edit.mp4")
    try {
        val items = portions.map { segment ->
            EditedMediaItem.Builder(
                MediaItem.Builder().setUri(clip.uri)
                    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(segment.start).apply {
                            if (segment.end < clip.duration) setEndPositionMs(segment.end)
                        }.build()).build()
            ).build()
        }
        suspendCancellableCoroutine { result ->
            val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (result.isActive) result.resume(Unit)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (result.isActive) result.resumeWithException(exportException)
                }
            }).build()
            result.invokeOnCancellation {
                if (android.os.Looper.myLooper() == transformer.applicationLooper) {
                    transformer.cancel()
                } else {
                    android.os.Handler(transformer.applicationLooper).post { transformer.cancel() }
                }
            }
            if (items.size == 1) transformer.start(items.single(), file.absolutePath)
            else transformer.start(Composition.Builder(EditedMediaItemSequence.Builder(items).build()).build(), file.absolutePath)
        }
        withContext(Dispatchers.IO) {
            ClipStorage.write(context, "Replay_editado") { descriptor ->
                val duplicate = ParcelFileDescriptor.dup(descriptor)
                ParcelFileDescriptor.AutoCloseOutputStream(duplicate).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                }
            }
        }
    } finally {
        file.delete()
        directory.delete()
    }
}
