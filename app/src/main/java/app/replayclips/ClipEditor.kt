package app.replayclips

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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
internal fun clipTime(ms: Long): String =
    String.format(Locale.ROOT, "%d:%04.1f", ms / 60_000, (ms % 60_000) / 1_000.0)

private fun Clip.mediaItem(portion: Cut): MediaItem =
    MediaItem.Builder().setUri(uri)
        .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(portion.start).apply {
                if (portion.end < duration) setEndPositionMs(portion.end)
            }.build()).build()

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClipEditor(clip: Clip, exporting: Boolean, close: () -> Unit, rename: (String) -> Unit,
    export: (List<Cut>, Boolean) -> Unit) {
    var renameOpen by remember(clip.uri) { mutableStateOf(false) }
    var clipName by remember(clip.uri, clip.name) { mutableStateOf(clip.name) }
    val total = clip.duration
    var selected by remember(clip.uri) {
        mutableStateOf(0f..minOf(3000f, total.toFloat()))
    }
    var cuts by remember(clip.uri) { mutableStateOf(emptyList<Cut>()) }
    val context = LocalContext.current
    val player = remember(clip.uri) { ExoPlayer.Builder(context).build() }
    var playingPreview by remember(clip.uri) { mutableStateOf(false) }
    var videoAspect by remember(clip.uri) { mutableFloatStateOf(16f / 9f) }
    var previewFailed by remember(clip.uri) { mutableStateOf(false) }
    val interval = Cut(selected.start.roundToLong(), selected.endInclusive.roundToLong())
    fun stopPreview() {
        player.pause()
        playingPreview = false
    }
    fun preparePreview(play: Boolean) {
        if (interval.end <= interval.start) return
        previewFailed = false
        player.setMediaItem(clip.mediaItem(interval))
        player.playWhenReady = play
        playingPreview = play
        player.prepare()
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) stopPreview()
            }

            override fun onPlayerError(error: PlaybackException) {
                stopPreview()
                previewFailed = true
            }
        }
        player.addListener(listener)
        preparePreview(play = false)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val kept = selectedPortions(total, cuts)
    var confirmReplace by remember(clip.uri) { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!exporting) close() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Editar clipe", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { stopPreview(); renameOpen = true }, enabled = !exporting) {
                    Text("Renomear clipe")
                }
                AndroidView(
                    factory = { viewContext -> SurfaceView(viewContext).also(player::setVideoSurfaceView) },
                    modifier = Modifier.heightIn(max = 350.dp).aspectRatio(videoAspect)
                )
                Text("Trecho para manter • ${clipTime(selected.start.roundToLong())}–${clipTime(selected.endInclusive.roundToLong())}")
                RangeSlider(
                    value = selected,
                    onValueChange = {
                        stopPreview()
                        selected = it
                    },
                    valueRange = 0f..total.toFloat(), enabled = !exporting,
                    onValueChangeFinished = { preparePreview(play = false) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { if (playingPreview) stopPreview() else preparePreview(play = true) },
                        enabled = !exporting && interval.end > interval.start
                    ) { Text(if (playingPreview) "Parar prévia" else "Prévia do trecho") }
                    OutlinedButton(
                        onClick = {
                            stopPreview()
                            cuts = (cuts + interval)
                                .distinct().sortedBy { it.start }
                        },
                        enabled = !exporting && selected.endInclusive - selected.start >= 100
                    ) { Text("Manter trecho") }
                }
                if (previewFailed) Text("Não foi possível reproduzir a prévia.")
                if (cuts.isNotEmpty()) Text("Trechos selecionados", style = MaterialTheme.typography.titleSmall)
                for (cut in cuts) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${clipTime(cut.start)}–${clipTime(cut.end)}", Modifier.padding(top = 12.dp))
                        TextButton(onClick = { cuts = cuts - cut }, enabled = !exporting) { Text("Desfazer") }
                    }
                }
                if (exporting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Exportando MP4…")
                } else if (kept.isNotEmpty()) {
                    Text("Duração final • ${clipTime(kept.sumOf { it.end - it.start })}")
                } else {
                    Text("Marque ao menos um trecho para manter.")
                }
                Button(
                    onClick = {
                        stopPreview()
                        export(kept, false)
                    },
                    enabled = !exporting && kept.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Salvar como cópia") }
                OutlinedButton(
                    onClick = {
                        stopPreview()
                        confirmReplace = true
                    },
                    enabled = !exporting && kept.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Substituir original") }
                TextButton(onClick = close, enabled = !exporting) { Text("Fechar") }
            }
        }
    }
    if (renameOpen) {
        val trimmed = clipName.trim()
        val filename = if (trimmed.endsWith(".mp4", ignoreCase = true)) trimmed else "$trimmed.mp4"
        val stem = filename.dropLast(4).trim()
        val valid = stem.isNotEmpty() && stem != "." && stem != ".." && filename.length <= 140 &&
            filename.none { it == '/' || it.code == 92 || it.isISOControl() }
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text("Renomear clipe") },
            text = { OutlinedTextField(value = clipName, onValueChange = { clipName = it },
                label = { Text("Nome do clipe") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    renameOpen = false
                    rename(filename)
                }, enabled = valid && filename != clip.name) { Text("Salvar nome") }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) { Text("Cancelar") }
            }
        )
    }
    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Substituir clipe original?") },
            text = { Text("O vídeo original será removido da galeria depois que a edição for salva.") },
            confirmButton = {
                TextButton(onClick = { confirmReplace = false; export(kept, true) }) { Text("Substituir") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancelar") } }
        )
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
            EditedMediaItem.Builder(clip.mediaItem(segment)).build()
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
