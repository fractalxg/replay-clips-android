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
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    private val overlayPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(this)) begin(CaptureOptions.read(this), withOverlay = true)
        else message("Autorize a sobreposição para abrir o botão flutuante.")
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
        if (savedInstanceState == null && updateRequest == 0L && !CaptureService.status.value.active) {
            window.decorView.post {
                if (!isFinishing && !CaptureService.status.value.active) openCapture(CaptureOptions.read(this))
            }
        }
        setContent {
            val updates = rememberReplayUpdates(updateRequest)
            val status by CaptureService.status.collectAsState()
            val saved by CaptureService.saved.collectAsState()
            val allClips by produceState(emptyList<Clip>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { readClips() }
            }
            val allPrints by produceState(emptyList<ScreenPrint>(), refresh, saved) {
                value = withContext(Dispatchers.IO) { runCatching { ScreenPrints.list(this@MainActivity) }.getOrDefault(emptyList()) }
            }
            val screenPalette by CaptureService.screenPalette.collectAsState()
            var captureFilter by rememberSaveable { mutableStateOf("Todos") }
            val folderPrefs = remember { getSharedPreferences("captureFolders", MODE_PRIVATE) }
            var folders by remember {
                mutableStateOf<Folders>(folderPrefs.all.keys.associateWith {
                    folderPrefs.getStringSet(it, emptySet()).orEmpty().toSet()
                })
            }
            var activeFolder by rememberSaveable { mutableStateOf<String?>(null) }
            val members = activeFolder?.let { folders[it] }
            val clips = remember(allClips, members) {
                if (members == null) allClips else allClips.filter { it.uri.toString() in members }
            }
            val prints = remember(allPrints, members) {
                if (members == null) allPrints else allPrints.filter { it.uri.toString() in members }
            }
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
            var selectedCaptures by remember { mutableStateOf(emptySet<Uri>()) }
            var deletionBatch by remember { mutableStateOf<List<Uri>?>(null) }
            var playingUri by rememberSaveable { mutableStateOf<String?>(null) }
            var editing by remember { mutableStateOf<Clip?>(null) }
            var deleting by remember { mutableStateOf<Pair<Uri, String>?>(null) }
            var viewingPhoto by remember { mutableStateOf<Uri?>(null) }
            var editPhoto by remember { mutableStateOf(false) }
            var packSelection by remember { mutableStateOf(emptySet<Uri>()) }
            fun toggleCapture(uri: Uri) {
                selecting = true
                selectedCaptures = if (uri in selectedCaptures) selectedCaptures - uri else selectedCaptures + uri
            }
            var exporting by remember { mutableStateOf(false) }
            var settingsTab by rememberSaveable { mutableStateOf(false) }
            fun openFolder(next: Folders, name: String?) {
                if (next != folders) {
                    val editor = folderPrefs.edit().clear()
                    next.forEach { (folder, ids) -> editor.putStringSet(folder, ids) }
                    editor.apply()
                    folders = next
                }
                activeFolder = name
                captureFilter = "Todos"
                selectedCaptures = emptySet()
                selecting = false
            }
            androidx.activity.compose.BackHandler(!settingsTab && (selecting || activeFolder != null)) {
                openFolder(folders, if (selecting) activeFolder else null)
            }
            val scope = rememberCoroutineScope()
            val saveOptions: (CaptureOptions) -> Unit = { next ->
                options = next
                next.store(this@MainActivity)
            }
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
            val palette = AppPalette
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
                            stickyHeader { BlackHolePreview(if (options.screenColors) options.copy(iconPalette = screenPalette ?: options.iconPalette) else options) }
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
                            item { CaptureSettings(options, saveOptions) }
                            item {
                                Text("Atualizações", style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = updates.check) { Text("Verificar atualizações") }
                                updates.available?.let { tag ->
                                    Button(onClick = updates.install) { Text("Baixar e instalar $tag") }
                                }
                            }
                        } else {
                            updates.available?.let { tag ->
                                item {
                                    Button(onClick = updates.install, modifier = Modifier.fillMaxWidth()) {
                                        Text("Baixar e instalar $tag")
                                    }
                                }
                            }
                            item { CaptureHero(if (options.screenColors) options.copy(iconPalette = screenPalette ?: options.iconPalette) else options, status) }
                            item {
                                CaptureActions(status, options, start = { openCapture(options) },
                                    stop = { command(CaptureService.STOP) },
                                    recordScreen = { begin(options, withOverlay = false) })
                                if (!status.active && Build.VERSION.SDK_INT >= 34) {
                                    Text("No seletor do Android, escolha Um app para capturar sem a sobreposição.",
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            item {
                                Surface(shape = panelCardShape, color = MaterialTheme.colorScheme.surface) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FolderBar(folders, activeFolder, selectedCaptures.map { it.toString() }.toSet(), ::openFolder)
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(activeFolder ?: "Capturas salvas", style = MaterialTheme.typography.titleLarge)
                                                Text("${clips.size} clipes  •  ${prints.size} prints",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            for (compact in listOf(false, true)) {
                                                FilledTonalIconToggleButton(
                                                    checked = compactClips == compact,
                                                    onCheckedChange = {
                                                        compactClips = compact
                                                        displayPreferences.edit().putBoolean("compact", compact).apply()
                                                    },
                                                    modifier = Modifier.semantics {
                                                        contentDescription = if (compact) "Lista" else "Imagem grande"
                                                    }
                                                ) { LibraryIcon(if (compact) LibraryGlyph.LIST else LibraryGlyph.LARGE) }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            for (filter in listOf("Todos", "Clipes", "Prints")) {
                                                FilterChip(selected = captureFilter == filter, onClick = {
                                                    captureFilter = filter
                                                    selecting = false
                                                    selectedCaptures = emptySet()
                                                }, label = { Text(filter) })
                                            }
                                        }
                                        if (selecting) {
                                            Text("${selectedCaptures.size} selecionados", style = MaterialTheme.typography.labelLarge)
                                            Row {
                                                LibraryAction(LibraryGlyph.DELETE, "Excluir", enabled = selectedCaptures.isNotEmpty()) {
                                                    deletionBatch = selectedCaptures.toList()
                                                }
                                                TextButton(onClick = { selecting = false; selectedCaptures = emptySet() }) { Text("Cancelar") }
                                            }
                                            val selectedPhotos = prints.filter { it.uri in selectedCaptures }
                                            if (selectedPhotos.isNotEmpty()) FilledTonalButton(onClick = {
                                                packSelection = selectedPhotos.map { it.uri }.toSet()
                                                photoPack = true
                                            }) { Text("Criar pack de fotos") }
                                        } else if (captures.isNotEmpty()) {
                                            TextButton(onClick = { selecting = true }) { Text("Selecionar capturas") }
                                            if (prints.isNotEmpty()) TextButton(onClick = {
                                                packSelection = emptySet()
                                                photoPack = true
                                            }) { Text("Criar pack de fotos") }
                                        }
                                    }
                                }
                            }
                            if (captures.isEmpty()) item { Text(if (activeFolder != null) "Nenhuma captura nesta seleção. Na biblioteca, segure uma captura e toque em Mover para pasta." else "As capturas salvas aparecem aqui e na galeria.") }
                            items(captures, key = { it.key }) { capture ->
                                when (capture) {
                                    is LibraryCapture.Photo -> {
                                        val photo = capture.value
                                        PrintCard(photo, compactClips,
                                            open = { editPhoto = false; viewingPhoto = photo.uri },
                                            edit = { editPhoto = true; viewingPhoto = photo.uri },
                                            delete = { deleting = photo.uri to photo.name },
                                            selecting = selecting, checked = photo.uri in selectedCaptures,
                                            toggle = { toggleCapture(photo.uri) })
                                    }
                                    is LibraryCapture.Video -> {
                                        val clip = capture.value
                                        ClipCard(clip, compactClips, play = { playingUri = clip.uri.toString() },
                                            edit = { editing = clip }, delete = { deleting = clip.uri to clip.name },
                                            checked = clip.uri in selectedCaptures, selecting = selecting,
                                            toggle = { toggleCapture(clip.uri) })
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
                if (photoPack) PhotoPackDialog(prints, packSelection) { photoPack = false }
                prints.firstOrNull { it.uri == viewingPhoto }?.let { photo ->
                    PrintViewer(photo, close = { viewingPhoto = null },
                        rename = { renameClip(photo.uri, it) }, saved = { refresh++ },
                        startEditing = editPhoto,
                        replace = { viewingPhoto = null; deleteClip(photo.uri, replacement = true) },
                        navigate = { direction ->
                            val index = prints.indexOf(photo)
                            prints.getOrNull(index + direction)?.let { viewingPhoto = it.uri }
                        })
                }
                deleting?.let { (uri, name) ->
                    AlertDialog(
                        onDismissRequest = { deleting = null },
                        title = { Text("Excluir captura?") },
                        text = { Text("$name será removido da galeria.") },
                        confirmButton = {
                            TextButton(onClick = { deleting = null; deleteClip(uri) }) { Text("Excluir") }
                        },
                        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
                    )
                }
                deletionBatch?.let { targets ->
                    AlertDialog(
                        onDismissRequest = { deletionBatch = null },
                        title = { Text("Excluir capturas selecionadas?") },
                        text = { Text("Remover ${targets.size} da galeria?") },
                        confirmButton = {
                            LibraryAction(LibraryGlyph.DELETE, "Excluir") {
                                deletionBatch = null
                                selecting = false
                                selectedCaptures = emptySet()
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
                        deleting = clip.uri to clip.name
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
        if (!overlayForSession && Build.VERSION.SDK_INT >= 34) {
            capture.launch(manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay()))
        } else {
            capture.launch(manager.createScreenCaptureIntent())
        }
    }

    private fun openCapture(options: CaptureOptions) {
        if (!options.clipsEnabled && !options.printsEnabled) return
        if (Build.VERSION.SDK_INT < 34) {
            begin(options, withOverlay = false)
        } else if (Settings.canDrawOverlays(this)) {
            begin(options, withOverlay = true)
        } else {
            runCatching {
                overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            }.onFailure { message("Abra as configurações do Android e permita a sobreposição.") }
        }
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
            replacement && removed -> message("Original substituído.")
            replacement -> message("Edição salva como cópia. O original não foi removido.")
            !removed -> message("Não foi possível excluir o clipe.")
        }
    }

    private fun renameClip(uri: Uri, filename: String, requestPermission: Boolean = true) {
        try {
            val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, filename) }
            check(contentResolver.update(uri, values, null, null) > 0)
            refresh++
            message("Nome atualizado.")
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
                message("Não foi possível renomear a captura.")
            }
        } catch (failure: Exception) {
            message("Não foi possível renomear a captura.")
        }
    }

    private fun message(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun CaptureSettings(options: CaptureOptions, change: (CaptureOptions) -> Unit) {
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
            if (options.printsEnabled) {
                Text(if (options.printDelaySeconds == 0) "Print imediato" else "Atraso do print • ${options.printDelaySeconds} s",
                    style = MaterialTheme.typography.titleMedium)
                Slider(value = options.printDelaySeconds.toFloat(), valueRange = 0f..10f, steps = 9,
                    onValueChange = { change(options.copy(printDelaySeconds = it.roundToInt())) })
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
            if (Build.VERSION.SDK_INT < 34) Text("Salve pela notificação de captura.")
        }
    }
}
