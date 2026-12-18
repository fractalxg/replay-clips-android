package app.replayclips

import android.view.SurfaceView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
internal fun ClipPlayer(clip: Clip, close: () -> Unit, edit: () -> Unit, delete: () -> Unit) {
    var fullscreen by rememberSaveable(clip.uri) { mutableStateOf(false) }
    val context = LocalContext.current
    val player = remember(clip.uri) { ExoPlayer.Builder(context).build() }
    val scope = rememberCoroutineScope()
    var position by rememberSaveable(clip.uri) { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(clip.duration.coerceAtLeast(0L)) }
    var dragging by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var videoAspect by remember(clip.uri) { mutableFloatStateOf(16f / 9f) }
    var ready by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                ready = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                if (player.duration > 0) duration = player.duration
            }
            override fun onPlayerError(error: PlaybackException) { message = "Não foi possível reproduzir o clipe." }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(clip.uri), position)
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

    Dialog(onDismissRequest = {
        if (!saving) {
            if (fullscreen) fullscreen = false else close()
        }
    }, properties = DialogProperties(usePlatformDefaultWidth = !fullscreen, decorFitsSystemWindows = !fullscreen)) {
        val view = LocalView.current
        DisposableEffect(view, fullscreen) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            if (fullscreen) {
                controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { if (fullscreen) controller?.show(WindowInsetsCompat.Type.systemBars()) }
        }
        Surface(
            modifier = if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            shape = if (fullscreen) androidx.compose.ui.graphics.RectangleShape else MaterialTheme.shapes.large,
            color = if (fullscreen) Color.Black else MaterialTheme.colorScheme.surface,
            contentColor = if (fullscreen) Color.White else MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                (if (fullscreen) Modifier.fillMaxSize().displayCutoutPadding() else
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!fullscreen) Text(clip.name, style = MaterialTheme.typography.titleMedium)
                Box(
                    if (fullscreen) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { SurfaceView(it).also(player::setVideoSurfaceView) },
                        modifier = Modifier.pointerInput(player) {
                            detectTapGestures(onTap = {
                                if (player.isPlaying) player.pause() else {
                                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                    player.play()
                                }
                            }, onDoubleTap = { point ->
                                val step = if (point.x < size.width / 2f) -5000 else 5000
                                player.seekTo((player.currentPosition + step).coerceIn(0L, player.duration.coerceAtLeast(0L)))
                            })
                        }.then(if (fullscreen) Modifier.fillMaxSize().wrapContentSize() else Modifier.heightIn(max = 360.dp)).aspectRatio(videoAspect)
                    )
                }
                Text("Toque para pausar ou reproduzir. Dois toques voltam ou avançam 5 s.", style = MaterialTheme.typography.labelSmall)
                Slider(value = position.coerceIn(0, duration).toFloat(), valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    enabled = ready && !saving, onValueChange = {
                        dragging = true
                        position = it.toLong()
                    }, onValueChangeFinished = {
                        player.seekTo(position)
                        dragging = false
                    })
                Text("${clipTime(position)} / ${clipTime(duration)}", style = MaterialTheme.typography.labelMedium)
                val controlsColor = if (fullscreen) Color.White else Color.Unspecified
                Row {
                    LibraryAction(if (playing) LibraryGlyph.PAUSE else LibraryGlyph.PLAY,
                        if (playing) "Pausar" else "Reproduzir", enabled = ready && !saving, color = controlsColor) {
                        if (playing) player.pause() else {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                            player.play()
                        }
                    }
                    LibraryAction(if (fullscreen) LibraryGlyph.EXIT_FULLSCREEN else LibraryGlyph.FULLSCREEN,
                        if (fullscreen) "Sair da tela cheia" else "Tela cheia", enabled = !saving, color = controlsColor) {
                        fullscreen = !fullscreen
                    }
                }
                if (!fullscreen) Row {
                    LibraryAction(LibraryGlyph.EDIT, "Editar", enabled = !saving, click = edit)
                    LibraryAction(LibraryGlyph.DELETE, "Excluir", enabled = !saving, click = delete)
                    TextButton(onClick = close, enabled = !saving) { Text("Fechar") }
                }
                if (!fullscreen) FilledTonalButton(onClick = {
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
