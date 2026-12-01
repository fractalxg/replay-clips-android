package app.replayclips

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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
internal fun ClipPlayer(clip: Clip, close: () -> Unit) {
    val context = LocalContext.current
    val player = remember(clip.uri) { ExoPlayer.Builder(context).build() }
    val scope = rememberCoroutineScope()
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(clip.duration.coerceAtLeast(0L)) }
    var dragging by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(playbackState: Int) {
                ready = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                if (player.duration > 0) duration = player.duration
            }
            override fun onPlayerError(error: PlaybackException) { message = "Não foi possível reproduzir o clipe." }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(clip.uri))
        player.prepare()
        player.play()
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            if (!dragging) position = player.currentPosition.coerceAtLeast(0L)
            delay(150L)
        }
    }

    Dialog(onDismissRequest = { if (!saving) close() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(clip.name, style = MaterialTheme.typography.titleMedium)
                AndroidView(
                    factory = { SurfaceView(it).also(player::setVideoSurfaceView) },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
                Slider(value = position.coerceIn(0, duration).toFloat(), valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    enabled = ready && !saving, onValueChange = {
                        dragging = true
                        position = it.toLong()
                    }, onValueChangeFinished = {
                        player.seekTo(position)
                        dragging = false
                    })
                Text("${clipTime(position)} / ${clipTime(duration)}", style = MaterialTheme.typography.labelMedium)
                Row {
                    TextButton(onClick = {
                        if (playing) player.pause() else {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                            player.play()
                        }
                    }, enabled = ready && !saving) { Text(if (playing) "Pausar" else "Reproduzir") }
                    TextButton(onClick = close, enabled = !saving) { Text("Fechar") }
                }
                FilledTonalButton(onClick = {
                    val time = player.currentPosition.coerceIn(0L, (duration - 1).coerceAtLeast(0L))
                    player.pause()
                    saving = true
                    scope.launch {
                        try {
                            saveClipCover(context.applicationContext, clip.uri, time)
                            message = "Capa atualizada."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            message = "Não foi possível salvar este quadro como capa."
                        } finally {
                            saving = false
                        }
                    }
                }, enabled = ready && !saving) {
                    Text(if (saving) "Salvando capa…" else "Usar quadro como capa")
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
