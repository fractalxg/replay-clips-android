package app.replayclips

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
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
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var updateRequest by mutableLongStateOf(0L)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.isReplayUpdate(this)) updateRequest = android.os.SystemClock.elapsedRealtime()
    }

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
            if (removed) pendingCoverDelete?.let { deleteClipCover(this, it) }
            showDeleteResult(removed, replacement)
            refresh++
        } else if (replacement) {
            showDeleteResult(false, true)
        }
        pendingDelete = null
        pendingCoverDelete = null
        pendingReplacement = false
    }
    private val renameConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pending = pendingRename
        pendingRename = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) {
            renameClip(pending.first, pending.second, requestPermission = false)
        }
    }
    private val batchConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val targets = pendingBatch
        pendingBatch = emptyList()
        if (result.resultCode == Activity.RESULT_OK) {
            if (Build.VERSION.SDK_INT >= 30) {
                targets.forEach { deleteClipCover(this, it) }
            } else {
                for (uri in targets) {
                    if (runCatching { contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)) {
                        deleteClipCover(this, uri)
                    }
                }
            }
            continueBatchDelete()
        } else {
            batchQueue.clear()
        }
        refresh++
    }
    private val batchQueue = ArrayDeque<Uri>()
    private var pendingBatch = emptyList<Uri>()
    private var pendingRename: Pair<Uri, String>? = null
    private var pendingCoverDelete: Uri? = null
    private var pendingDelete: Uri? = null
    private var pendingReplacement = false
    private var refresh by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        refresh++
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overlayForSession = savedInstanceState?.getBoolean("overlayForSession") ?: false
        pendingDelete = savedInstanceState?.getString("pendingDelete")?.let(Uri::parse)
        pendingReplacement = savedInstanceState?.getBoolean("pendingReplacement") ?: false
        pendingCoverDelete = savedInstanceState?.getString("pendingCoverDelete")?.let(Uri::parse)
        savedInstanceState?.getStringArrayList("batchQueue")?.mapTo(batchQueue, Uri::parse)
        pendingBatch = savedInstanceState?.getStringArrayList("pendingBatch")?.map(Uri::parse).orEmpty()
        val renameUri = savedInstanceState?.getString("renameUri")?.let(Uri::parse)
        val renameName = savedInstanceState?.getString("renameName")
        pendingRename = if (renameUri != null && renameName != null) renameUri to renameName else null
        if (savedInstanceState == null && intent.isReplayUpdate(this)) {
            updateRequest = android.os.SystemClock.elapsedRealtime()
        }
        enableEdgeToEdge()
        setContent {
            val updates = rememberReplayUpdates(updateRequest)
            val status by CaptureService.status.collectAsState()
            val saved by CaptureService.saved.collectAsState()
            val clips by produceState(emptyList<Clip>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { readClips() }
            }
            val prints by produceState(emptyList<ScreenPrint>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { runCatching { ScreenPrints.list(this@MainActivity) }.getOrDefault(emptyList()) }
            }
            val screenPalette by CaptureService.screenPalette.collectAsState()
            var captureFilter by rememberSaveable { mutableStateOf("Todos") }
            val captures = remember(clips, prints, captureFilter) {
                buildList<LibraryCapture> {
                    if (captureFilter != "Prints") addAll(clips.map { LibraryCapture.Video(it) })
                    if (captureFilter != "Clipes") addAll(prints.map { LibraryCapture.Photo(it) })
                }.sortedByDescending { it.dateMillis }
            }
            var photoPack by rememberSaveable { mutableStateOf(false) }
            var options by remember { mutableStateOf(CaptureOptions.read(this)) }
            var savedPalettes by remember { mutableStateOf(ScreenPalettes.read(this)) }
            val displayPreferences = remember { getSharedPreferences("clipLibrary", MODE_PRIVATE) }
            var compactClips by remember { mutableStateOf(displayPreferences.getBoolean("compact", false)) }
            var selecting by remember { mutableStateOf(false) }
            var selectedClips by remember { mutableStateOf(emptySet<Uri>()) }
            var deletionBatch by remember { mutableStateOf<List<Uri>?>(null) }
            var playingUri by rememberSaveable { mutableStateOf<String?>(null) }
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
            val palette = options.appPalette
            MaterialTheme(colorScheme = remember(palette) { palette.scheme() }) {
                Scaffold(containerColor = palette.page, contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { PanelHeader(settingsTab) { settingsTab = !settingsTab } }
                        if (settingsTab) {
                            item {
                                Text("Aparência", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            stickyHeader { BlackHolePreview(if (options.screenColors) options.copy(iconPalette = screenPalette ?: options.iconPalette) else options, clips.firstOrNull()?.uri) }
                            item {
                                AppearanceSettings(options, screenPalette, savedPalettes, savePalette = { sampled ->
                                    val chosen = ScreenPalettes.save(this@MainActivity, sampled)
                                    savedPalettes = ScreenPalettes.read(this@MainActivity)
                                    saveOptions(options.copy(iconPalette = chosen, screenColors = false))
                                }, change = saveOptions)
                            }
                            item {
                                Text("Captura", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.tertiary)
                           }
                            item { CaptureSettings(options, overlayAllowed, saveOptions, ::openOverlaySettings) }
                            item {
                                Text("Atualizações", style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = updates.check) { Text("Verificar atualizações") }
                            }
                        } else {
                            item { CaptureHero(if (options.screenColors) options.copy(iconPalette = screenPalette ?: options.iconPalette) else options, status) }
                            item {
                                CaptureActions(
                                    status, Build.VERSION.SDK_INT >= 34 && options.overlay && overlayAllowed,
                                    start = { begin(options, withOverlay = false) },
                                    startWithOverlay = { explainAppCapture = true },
                                    options = options,
                                    save = { command(CaptureService.SAVE) },
                                    print = { command(CaptureService.PRINT) },
                                    stop = { command(CaptureService.STOP) }
                                )
                            }
                            item {
                                Column {
                                    Text("Capturas salvas", style = MaterialTheme.typography.titleLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (filter in listOf("Todos", "Clipes", "Prints")) {
                                            FilterChip(selected = captureFilter == filter, onClick = {
                                                captureFilter = filter
                                                selecting = false
                                                selectedClips = emptySet()
                                            }, label = { Text(filter) })
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = !compactClips, onClick = {
                                            compactClips = false
                                            selecting = false
                                            selectedClips = emptySet()
                                            displayPreferences.edit().putBoolean("compact", false).apply()
                                        }, label = { Text("Imagem grande") }, leadingIcon = { LibraryIcon(LibraryGlyph.LARGE) })
                                        FilterChip(selected = compactClips, onClick = {
                                            compactClips = true
                                            displayPreferences.edit().putBoolean("compact", true).apply()
                                        }, label = { Text("Lista") }, leadingIcon = { LibraryIcon(LibraryGlyph.LIST) })
                                    }
                                    if (prints.isNotEmpty()) {
                                        FilledTonalButton(onClick = { photoPack = true }) { Text("Criar pack de fotos") }
                                    }
                                }
                            }
                            if (compactClips && captureFilter != "Prints" && clips.isNotEmpty()) item {
                                if (selecting) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LibraryAction(LibraryGlyph.DELETE, "Excluir (${selectedClips.size})",
                                            enabled = selectedClips.isNotEmpty()) { deletionBatch = selectedClips.toList() }
                                        TextButton(onClick = {
                                            selecting = false
                                            selectedClips = emptySet()
                                        }) { Text("Cancelar seleção") }
                                    }
                                } else {
                                    TextButton(onClick = { selecting = true }) { Text("Selecionar clipes") }
                                }
                            }
                            if (captures.isEmpty()) item { Text("As capturas salvas aparecem aqui e na galeria.") }
                            items(captures, key = { it.key }) { capture ->
                                when (capture) {
                                    is LibraryCapture.Photo -> PrintCard(capture.value, compactClips)
                                    is LibraryCapture.Video -> {
                                        val clip = capture.value
                                        ClipCard(clip, compactClips, play = { playingUri = clip.uri.toString() },
                                            edit = { editing = clip }, delete = { deleting = clip },
                                            checked = clip.uri in selectedClips,
                                            onSelect = if (compactClips && selecting) {
                                                {
                                                    selectedClips = if (clip.uri in selectedClips) selectedClips - clip.uri
                                                        else selectedClips + clip.uri
                                                }
                                            } else null
                                        )
                                    }
                                }
                            }
                            item {
                                val galleryPermissionGranted = refresh.let {
                                    galleryPermissions().any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
                                }
                                if (!galleryPermissionGranted) {
                                    TextButton(onClick = { galleryAccess.launch(galleryPermissions()) }) {
                                        Text("Localizar capturas de uma instalação anterior")
                                    }
                                }
                            }
                        }
                        if (!settingsTab) item {
                            Text("Versão ${updates.version}", style = MaterialTheme.typography.labelMedium)
                            updates.available?.let { tag ->
                                FilledTonalButton(onClick = updates.install) { Text("Atualizar para $tag") }
                            }
                        }
                    }
                }
                if (photoPack) PhotoPackDialog(prints) { photoPack = false }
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
                deletionBatch?.let { targets ->
                    AlertDialog(
                        onDismissRequest = { deletionBatch = null },
                        title = { Text("Excluir clipes selecionados?") },
                        text = { Text("Remover ${targets.size} da galeria?") },
                        confirmButton = {
                            LibraryAction(LibraryGlyph.DELETE, "Excluir") {
                                deletionBatch = null
                                selecting = false
                                selectedClips = emptySet()
                                deleteClips(targets)
                            }
                        },
                        dismissButton = { TextButton(onClick = { deletionBatch = null }) { Text("Cancelar") } }
                    )
                }
                clips.firstOrNull { it.uri.toString() == playingUri }?.let { clip ->
                    ClipPlayer(clip, close = { playingUri = null }, edit = {
                        playingUri = null
                        editing = clip
                    }, delete = {
                        playingUri = null
                        deleting = clip
                    })
                }
                editing?.let { original ->
                    val clip = clips.firstOrNull { it.uri == original.uri } ?: original
                    ClipEditor(clip, exporting, close = { editing = null }, rename = { renameClip(clip.uri, it) }) { kept, replaceOriginal ->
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
        outState.putString("pendingCoverDelete", pendingCoverDelete?.toString())
        outState.putString("renameUri", pendingRename?.first?.toString())
        outState.putString("renameName", pendingRename?.second)
        outState.putStringArrayList("batchQueue", ArrayList(batchQueue.map(Uri::toString)))
        outState.putStringArrayList("pendingBatch", ArrayList(pendingBatch.map(Uri::toString)))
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
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES)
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

    private fun deleteClips(targets: List<Uri>) {
        batchQueue.clear()
        batchQueue.addAll(targets)
        continueBatchDelete()
    }

    private fun continueBatchDelete() {
        val permissionRequired = mutableListOf<Uri>()
        while (batchQueue.isNotEmpty() && permissionRequired.size < 500) {
            val uri = batchQueue.removeFirst()
            try {
                if (contentResolver.delete(uri, null, null) > 0) deleteClipCover(this, uri)
            } catch (failure: SecurityException) {
                if (Build.VERSION.SDK_INT >= 30) {
                    permissionRequired += uri
                } else if (failure is RecoverableSecurityException) {
                    val request = failure.userAction.actionIntent
                    pendingBatch = listOf(uri)
                    if (runCatching {
                        batchConsent.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }.isSuccess) {
                        refresh++
                        return
                    }
                    pendingBatch = emptyList()
                    message("Não foi possível excluir um dos clipes.")
                }
            } catch (failure: Exception) {
                message("Não foi possível excluir um dos clipes.")
            }
        }
        refresh++
        if (Build.VERSION.SDK_INT >= 30 && permissionRequired.isNotEmpty()) {
            pendingBatch = permissionRequired
            runCatching {
                val request = MediaStore.createDeleteRequest(contentResolver, permissionRequired)
                batchConsent.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure {
                pendingBatch = emptyList()
                batchQueue.clear()
                message("Não foi possível excluir os clipes selecionados.")
            }
        }
    }

    private fun deleteClip(uri: Uri, replacement: Boolean = false) {
        try {
            val removed = contentResolver.delete(uri, null, null) > 0
            if (removed) deleteClipCover(this, uri)
            showDeleteResult(removed, replacement)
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
                pendingCoverDelete = uri
                deleteConsent.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure {
                pendingDelete = null
                pendingCoverDelete = null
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

    private fun renameClip(uri: Uri, filename: String, requestPermission: Boolean = true) {
        try {
            val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, filename) }
            check(contentResolver.update(uri, values, null, null) > 0)
            refresh++
            message("Nome do clipe atualizado.")
        } catch (failure: SecurityException) {
            runCatching {
                check(requestPermission)
                val permission = if (Build.VERSION.SDK_INT >= 30) {
                    MediaStore.createWriteRequest(contentResolver, listOf(uri))
                } else {
                    (failure as RecoverableSecurityException).userAction.actionIntent
                }
                pendingRename = uri to filename
                renameConsent.launch(IntentSenderRequest.Builder(permission.intentSender).build())
            }.onFailure {
                pendingRename = null
                message("Não foi possível renomear o clipe.")
            }
        } catch (failure: Exception) {
            message("Não foi possível renomear o clipe.")
        }
    }

    private fun message(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun CaptureSettings(options: CaptureOptions, overlayAllowed: Boolean, change: (CaptureOptions) -> Unit, authorize: () -> Unit) {
    Surface(shape = panelCardShape) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Tirar prints", Modifier.weight(1f))
                Switch(checked = options.printsEnabled, onCheckedChange = { change(options.copy(printsEnabled = it)) })
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Gravar a tela", Modifier.weight(1f))
                Switch(checked = options.clipsEnabled, onCheckedChange = { change(options.copy(clipsEnabled = it)) })
            }
            Text("Duração do clipe • ${options.seconds} s", style = MaterialTheme.typography.titleMedium)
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
