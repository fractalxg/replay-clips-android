package app.replayclips

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var overlayForSession = false
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val consent = result.data
        if (result.resultCode == Activity.RESULT_OK && consent != null) {
            startForegroundService(Intent(this, CaptureService::class.java).apply {
                action = CaptureService.START
                putExtra(CaptureService.CONSENT, consent)
                putExtra(CaptureService.SESSION_OVERLAY, overlayForSession)
            })
        }
    }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requestCapture()
    }
    private val galleryAccess = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    private val deleteConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        val replacement = pendingReplacement
        if (it.resultCode == Activity.RESULT_OK) {
            val retry = pendingDelete
            val removed = retry == null ||
                runCatching { contentResolver.delete(retry, null, null) > 0 }.getOrDefault(false)
            showDeleteResult(removed, replacement)
            refresh++
        } else if (replacement) {
            showDeleteResult(false, true)
        }
        pendingDelete = null
        pendingReplacement = false
    }
    private var pendingDelete: Uri? = null
    private var pendingReplacement = false
    private var refresh by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        refresh++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overlayForSession = savedInstanceState?.getBoolean("overlayForSession") ?: false
        pendingDelete = savedInstanceState?.getString("pendingDelete")?.let(Uri::parse)
        pendingReplacement = savedInstanceState?.getBoolean("pendingReplacement") ?: false
        enableEdgeToEdge()
        setContent {
            val status by CaptureService.status.collectAsState()
            val saved by CaptureService.saved.collectAsState()
            val clips by produceState(emptyList<Clip>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { readClips() }
            }
            var options by remember { mutableStateOf(CaptureOptions.read(this)) }
            var editing by remember { mutableStateOf<Clip?>(null) }
            var deleting by remember { mutableStateOf<Clip?>(null) }
            var exporting by remember { mutableStateOf(false) }
            var settingsTab by rememberSaveable { mutableStateOf(false) }
            var explainAppCapture by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val overlayAllowed = remember(refresh) { Settings.canDrawOverlays(this) }
            val saveOptions: (CaptureOptions) -> Unit = { next ->
                options = next
                next.store(this@MainActivity)
            }
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = options.appPalette.light
                    isAppearanceLightNavigationBars = options.appPalette.light
                }
            }
            MaterialTheme(colorScheme = options.appPalette.appColors()) {
                Scaffold(
                    topBar = {
                        Surface(Modifier.statusBarsPadding()) {
                            TabRow(selectedTabIndex = if (settingsTab) 1 else 0) {
                                Tab(selected = !settingsTab, onClick = { settingsTab = false }, text = { Text("Clipes") })
                                Tab(selected = settingsTab, onClick = { settingsTab = true }, text = { Text("Opções") })
                            }
                        }
                    }
                ) { padding ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (settingsTab) {
                            item {
                                Text("Aparência", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            item { AppearanceSettings(options, saveOptions) }
                            item {
                                Text("Captura", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.tertiary)
                           }
                            item { CaptureSettings(options, overlayAllowed, saveOptions, ::openOverlaySettings) }
                        } else {
                            item {
                                Text("Replay Clips", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                                Text("${options.seconds} s • ${options.quality.label}")
                            }
                            item {
                                Card {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(status.message, style = MaterialTheme.typography.titleMedium)
                                        if (status.active) {
                                            Button(onClick = { command(CaptureService.SAVE) }, enabled = !status.saving) {
                                                Text("Salvar clipe")
                                            }
                                            OutlinedButton(onClick = { command(CaptureService.STOP) }) {
                                                Text("Parar captura")
                                            }
                                        } else {
                                            Button(onClick = { begin(options, withOverlay = false) }, enabled = !status.saving) {
                                                Text("Iniciar captura")
                                            }
                                            if (Build.VERSION.SDK_INT >= 34 && options.overlay && overlayAllowed) {
                                                OutlinedButton(onClick = { explainAppCapture = true }, enabled = !status.saving) {
                                                    Text("Iniciar com botão flutuante")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item { Text("Clipes salvos", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.tertiary) }
                            if (clips.isEmpty()) item { Text("Os clipes aparecem aqui e na galeria.") }
                            items(clips, key = { it.uri.toString() }) { clip ->
                                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                        Text(clip.name, style = MaterialTheme.typography.titleSmall)
                                        val size = String.format(Locale.forLanguageTag("pt-BR"), "%.2f MB", clip.bytes / 1_000_000.0)
                                        Text("$size • ${clipTime(clip.duration)} • ${DateFormat.format("dd/MM/yy HH:mm", clip.dateMillis)}")
                                        Row {
                                            TextButton(onClick = { play(clip.uri) }) { Text("Reproduzir") }
                                            TextButton(onClick = { editing = clip }, enabled = clip.duration > 0) { Text("Editar") }
                                            TextButton(onClick = { deleting = clip }) { Text("Excluir") }
                                        }
                                    }
                                }
                            }
                            item {
                                val galleryPermissionGranted = refresh.let {
                                    galleryPermissions().any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
                                }
                                if (!galleryPermissionGranted) {
                                    TextButton(onClick = { galleryAccess.launch(galleryPermissions()) }) {
                                        Text("Localizar clipes de uma instalação anterior")
                                    }
                                }
                            }
                        }
                    }
                }
                if (explainAppCapture) {
                    AlertDialog(
                        onDismissRequest = { explainAppCapture = false },
                        title = { Text("Capturar apenas o jogo") },
                        text = {
                            Text("No seletor do Android, escolha Um app e selecione Fortnite. Para capturar a tela inteira, use Iniciar captura e salve pela notificação.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                explainAppCapture = false
                                begin(options, withOverlay = true)
                            }) { Text("Abrir seletor") }
                        },
                        dismissButton = {
                            TextButton(onClick = { explainAppCapture = false }) { Text("Cancelar") }
                        }
                    )
                }
                deleting?.let { clip ->
                    AlertDialog(
                        onDismissRequest = { deleting = null },
                        title = { Text("Excluir clipe?") },
                        text = { Text("${clip.name} será removido da galeria.") },
                        confirmButton = {
                            TextButton(onClick = { deleting = null; deleteClip(clip.uri) }) { Text("Excluir") }
                        },
                        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
                    )
                }
                editing?.let { clip ->
                    ClipEditor(clip, exporting, close = { editing = null }) { kept, replaceOriginal ->
                        exporting = true
                        scope.launch {
                            try {
                                exportEdit(applicationContext, clip, kept)
                                refresh++
                                editing = null
                                if (replaceOriginal) {
                                    deleteClip(clip.uri, replacement = true)
                                } else {
                                    message("Cópia editada salva na galeria.")
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                android.util.Log.e("ReplayClips", "Falha na edição", failure)
                                message("Não foi possível exportar o clipe editado.")
                            } finally {
                                exporting = false
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("overlayForSession", overlayForSession)
        outState.putString("pendingDelete", pendingDelete?.toString())
        outState.putBoolean("pendingReplacement", pendingReplacement)
    }

    private fun begin(options: CaptureOptions, withOverlay: Boolean) {
        overlayForSession = withOverlay
        val needed = buildList {
            if (options.audio) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) requestCapture() else permissions.launch(needed.toTypedArray())
    }

    private fun requestCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        capture.launch(manager.createScreenCaptureIntent())
    }

    private fun openOverlaySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.onFailure { message("Permita a sobreposição nas configurações do Android.") }
    }

    private fun galleryPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun command(actionName: String) {
        startService(Intent(this, CaptureService::class.java).setAction(actionName))
    }

    private fun readClips(): List<Clip> {
        val media = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val id = MediaStore.Video.Media._ID
        val name = MediaStore.Video.Media.DISPLAY_NAME
        val date = MediaStore.Video.Media.DATE_ADDED
        val size = MediaStore.Video.Media.SIZE
        val duration = MediaStore.Video.Media.DURATION
        val path = MediaStore.Video.Media.RELATIVE_PATH
        val pending = MediaStore.Video.Media.IS_PENDING
        return runCatching {
            contentResolver.query(media, arrayOf(id, name, date, size, duration),
                "$path = ? AND $pending = 0", arrayOf(ClipStorage.path), "$date DESC")?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(Clip(ContentUris.withAppendedId(media, cursor.getLong(0)), cursor.getString(1),
                            cursor.getLong(2) * 1000, cursor.getLong(3), cursor.getLong(4)))
                    }
                }
            }.orEmpty()
        }.getOrElse { emptyList() }
    }

    private fun deleteClip(uri: Uri, replacement: Boolean = false) {
        try {
            showDeleteResult(contentResolver.delete(uri, null, null) > 0, replacement)
            refresh++
        } catch (failure: SecurityException) {
            runCatching {
                val request = if (Build.VERSION.SDK_INT >= 30) {
                    MediaStore.createDeleteRequest(contentResolver, listOf(uri))
                } else {
                    pendingDelete = uri
                    (failure as RecoverableSecurityException).userAction.actionIntent
                }
                pendingReplacement = replacement
                deleteConsent.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure {
                pendingDelete = null
                pendingReplacement = false
                showDeleteResult(false, replacement)
            }
        } catch (failure: Exception) {
            showDeleteResult(false, replacement)
        }
    }

    private fun showDeleteResult(removed: Boolean, replacement: Boolean) {
        when {
            replacement && removed -> message("Clipe original substituído.")
            replacement -> message("Edição salva como cópia. O original não foi removido.")
            !removed -> message("Não foi possível excluir o clipe.")
        }
    }

    private fun play(uri: Uri) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { message("Abra o vídeo pela galeria.") }
    }

    private fun message(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun CaptureSettings(options: CaptureOptions, overlayAllowed: Boolean, change: (CaptureOptions) -> Unit, authorize: () -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Duração • ${options.seconds} s", style = MaterialTheme.typography.titleMedium)
            Slider(value = options.seconds.toFloat(), valueRange = 5f..180f,
                onValueChange = { change(options.copy(seconds = it.roundToInt())) })
            Text("De 5 segundos a 3 minutos")
            Text("Qualidade do vídeo", style = MaterialTheme.typography.titleMedium)
            for (quality in VideoQuality.entries) {
                TextButton(onClick = { change(options.copy(quality = quality)) }) {
                    Text(if (quality == options.quality) "✓ ${quality.label}" else quality.label)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Áudio interno do jogo", Modifier.padding(top = 12.dp))
                Switch(options.audio, { change(options.copy(audio = it)) })
            }
            if (Build.VERSION.SDK_INT >= 34) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Botão flutuante", Modifier.padding(top = 12.dp))
                    Switch(options.overlay, {
                        change(options.copy(overlay = it))
                        if (it && !overlayAllowed) authorize()
                    })
                }
                Text("Use o botão flutuante ao compartilhar apenas o jogo.")
                if (options.overlay && !overlayAllowed) {
                    TextButton(onClick = authorize) { Text("Permitir botão sobre outros apps") }
                }
            } else {
                Text("Salve clipes pela notificação de captura.")
            }
        }
    }
}
