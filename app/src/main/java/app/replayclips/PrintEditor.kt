package app.replayclips

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor

internal data class PhotoCrop(val x: ClosedFloatingPointRange<Float>, val y: ClosedFloatingPointRange<Float>) {
    val valid get() = x.endInclusive - x.start >= 0.02f && y.endInclusive - y.start >= 0.02f
    val changed get() = x != 0f..1f || y != 0f..1f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrintViewer(photo: ScreenPrint, close: () -> Unit, rename: (String) -> Unit, saved: () -> Unit,
    startEditing: Boolean = false, replace: () -> Unit = {}, navigate: (Int) -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val image by produceState<Bitmap?>(null, photo.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(photo.uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    var fullscreen by rememberSaveable(photo.uri) { mutableStateOf(false) }
    var editing by rememberSaveable(photo.uri) { mutableStateOf(startEditing) }
    var renaming by remember { mutableStateOf(false) }
    var filename by remember(photo.name) { mutableStateOf(photo.name) }
    var crop by remember(photo.uri) { mutableStateOf(PhotoCrop(0f..1f, 0f..1f)) }
    var locked by rememberSaveable(photo.uri) { mutableStateOf(false) }
    var turns by remember(photo.uri) { mutableIntStateOf(0) }
    var replacePending by remember { mutableStateOf(false) }
    val oriented = remember(image, turns) {
        image?.let { original ->
            if (turns == 0) original else Bitmap.createBitmap(original, 0, 0, original.width, original.height,
                android.graphics.Matrix().apply { postRotate(turns * 90f) }, true)
        }
    }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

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
        if (fullscreen) {
            Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().displayCutoutPadding()) {
                    oriented?.let { ZoomablePrint(it, navigate) }
                    LibraryAction(LibraryGlyph.EXIT_FULLSCREEN, "Sair da tela cheia", color = Color.White) { fullscreen = false }
                }
            }
        } else {
            Surface(shape = panelCardShape) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(photo.name, style = MaterialTheme.typography.titleMedium)
                    val bitmap = oriented
                    if (bitmap != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            PhotoSelection(bitmap, crop, editing && !saving, locked) { crop = it }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9), contentAlignment = Alignment.Center) {
                            Text("Carregando print…")
                        }
                    }
                    Row {
                        LibraryAction(LibraryGlyph.FULLSCREEN, "Tela cheia", enabled = bitmap != null && !saving) {
                            fullscreen = true
                        }
                        LibraryAction(LibraryGlyph.EDIT, "Renomear", enabled = !saving) { renaming = true }
                    }
                    if (!editing) {
                        FilledTonalButton(onClick = {
                            message = null
                            editing = true
                        }, enabled = bitmap != null) { LibraryIcon(LibraryGlyph.CROP_FREE); Spacer(Modifier.width(8.dp)); Text("Recortar") }
                    } else {
                        Text("Puxe as alças para redimensionar. Arraste dentro da área para mover.",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !locked, enabled = !saving, onClick = { locked = false },
                                label = { Text("Livre") }, leadingIcon = { LibraryIcon(LibraryGlyph.CROP_FREE) })
                            FilterChip(selected = locked, enabled = !saving, onClick = {
                                locked = true
                                crop = crop.originalRatio()
                            }, label = { Text("Proporção original") }, leadingIcon = { LibraryIcon(LibraryGlyph.CROP_LOCK) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CropTool(LibraryGlyph.ROTATE_LEFT, "Girar à esquerda", !saving) {
                                turns = (turns + 3) % 4
                                crop = PhotoCrop(0f..1f, 0f..1f)
                            }
                            CropTool(LibraryGlyph.ROTATE_RIGHT, "Girar à direita", !saving) {
                                turns = (turns + 1) % 4
                                crop = PhotoCrop(0f..1f, 0f..1f)
                            }
                            CropTool(LibraryGlyph.RESET, "Redefinir recorte", !saving) {
                                turns = 0
                                crop = PhotoCrop(0f..1f, 0f..1f)
                            }
                        }
                        Button(enabled = bitmap != null && crop.valid && (crop.changed || turns != 0) && !saving, onClick = {
                            val target = bitmap ?: return@Button
                            val selection = crop
                            saving = true
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { saveCroppedPrint(context, target, selection) }
                                    saved()
                                    editing = false
                                    turns = 0
                                    crop = PhotoCrop(0f..1f, 0f..1f)
                                    message = "Recorte salvo como cópia."
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = "Não foi possível salvar o recorte."
                                } finally {
                                    saving = false
                                }
                            }
                        }) { LibraryIcon(LibraryGlyph.COPY); Spacer(Modifier.width(8.dp)); Text(if (saving) "Salvando…" else "Salvar como cópia") }
                        OutlinedButton(enabled = bitmap != null && crop.valid && (crop.changed || turns != 0) && !saving,
                            onClick = { replacePending = true }) { LibraryIcon(LibraryGlyph.REPLACE); Spacer(Modifier.width(8.dp)); Text("Substituir original") }
                    }
                    message?.let { Text(it) }
                    TextButton(onClick = close, enabled = !saving) { Text("Fechar") }
                }
            }
        }
    }

    if (replacePending) AlertDialog(
        onDismissRequest = { replacePending = false },
        title = { Text("Substituir print?") },
        text = { Text("O original será excluído após salvar a imagem editada.") },
        confirmButton = { TextButton(onClick = {
            replacePending = false
            val bitmap = oriented ?: return@TextButton
            val selection = crop
            saving = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { saveCroppedPrint(context, bitmap, selection) }
                    saved()
                    replace()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = "Não foi possível salvar a imagem editada."
                } finally {
                    saving = false
                }
            }
        }) { Text("Substituir") } },
        dismissButton = { TextButton(onClick = { replacePending = false }) { Text("Cancelar") } }
    )

    if (renaming) {
        val name = filename.trim()
        val png = if (name.endsWith(".png", ignoreCase = true)) name else "$name.png"
        val stem = png.dropLast(4).trim()
        val valid = stem.isNotBlank() && stem != "." && stem != ".." && png.length <= 140 &&
            png.none { it == '/' || it.code == 92 || it.isISOControl() }
        AlertDialog(onDismissRequest = { renaming = false }, title = { Text("Renomear print") },
            text = { OutlinedTextField(filename, { filename = it }, label = { Text("Nome do print") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = valid && png != photo.name, onClick = {
                    renaming = false
                    rename(png)
                }) { Text("Salvar nome") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancelar") } })
    }
}

@Composable
private fun ZoomablePrint(image: Bitmap, navigate: (Int) -> Unit) {
    val onNavigate by rememberUpdatedState(navigate)
    var zoom by remember(image) { mutableFloatStateOf(1f) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(image) {
        detectTransformGestures { _, pan, factor, _ ->
            zoom = (zoom * factor).coerceIn(1f, 5f)
            val limitX = size.width * (zoom - 1f) / 2f
            val limitY = size.height * (zoom - 1f) / 2f
            offset = Offset((offset.x + pan.x).coerceIn(-limitX, limitX), (offset.y + pan.y).coerceIn(-limitY, limitY))
        }
    }.pointerInput(image) {
        detectTapGestures { if (zoom == 1f) onNavigate(if (it.x < size.width / 2f) -1 else 1) }
    }) {
        Image(image.asImageBitmap(), "Print em tela cheia", Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoom
            scaleY = zoom
            translationX = offset.x
            translationY = offset.y
        }, contentScale = ContentScale.Fit)
    }
}

@Composable
private fun CropTool(glyph: LibraryGlyph, label: String, enabled: Boolean, action: () -> Unit) {
    FilledTonalIconButton(onClick = action, enabled = enabled, modifier = Modifier.semantics {
        contentDescription = label
    }) {
        LibraryIcon(glyph)
    }
}

@Composable
private fun PhotoSelection(image: Bitmap, crop: PhotoCrop, editing: Boolean, locked: Boolean,
    onChange: (PhotoCrop) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val currentCrop by rememberUpdatedState(crop)
    val ratio = image.width.toFloat() / image.height
    val interactions = if (editing) Modifier.pointerInput(image, locked) {
        var box: PhotoCrop? = null
        var handle = CropHandle(0, 0)
        var delta = Offset.Zero
        fun edge(position: Float, start: Float, end: Float, hit: Float): Int {
            val first = kotlin.math.abs(position - start)
            val last = kotlin.math.abs(position - end)
            return when {
                minOf(first, last) > hit -> 0
                first <= last -> -1
                else -> 1
            }
        }
        detectDragGestures(onDragStart = { point ->
            val current = currentCrop
            val x = point.x / size.width
            val y = point.y / size.height
            val hitX = 20.dp.toPx() / size.width
            val hitY = 20.dp.toPx() / size.height
            handle = CropHandle(edge(x, current.x.start, current.x.endInclusive, hitX),
                edge(y, current.y.start, current.y.endInclusive, hitY))
            box = current.takeIf {
                x in (it.x.start - hitX)..(it.x.endInclusive + hitX) &&
                    y in (it.y.start - hitY)..(it.y.endInclusive + hitY)
            }
            delta = Offset.Zero
        }) { input, amount ->
            val base = box ?: return@detectDragGestures
            input.consume()
            delta += amount
            change(base.drag(handle, delta.x / size.width, delta.y / size.height, locked))
        }
    } else Modifier
    Image(image.asImageBitmap(), "Print", contentScale = ContentScale.FillBounds,
        modifier = Modifier.heightIn(max = 360.dp).aspectRatio(ratio).then(interactions)
            .drawWithContent {
                drawContent()
                if (editing) {
                    val left = crop.x.start * size.width
                    val top = crop.y.start * size.height
                    val right = crop.x.endInclusive * size.width
                    val bottom = crop.y.endInclusive * size.height
                    val w = right - left
                    val h = bottom - top
                    val dim = Color.Black.copy(alpha = 0.58f)
                    drawRect(dim, Offset.Zero, Size(size.width, top))
                    drawRect(dim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                    drawRect(dim, Offset(0f, top), Size(left, h))
                    drawRect(dim, Offset(right, top), Size(size.width - right, h))
                    drawRect(Color.White, Offset(left, top), Size(w, h), style = Stroke(1.dp.toPx()))
                    val grid = Color.White.copy(alpha = 0.55f)
                    for (line in 1..2) {
                        val x = left + w * line / 3f
                        val y = top + h * line / 3f
                        drawLine(grid, Offset(x, top), Offset(x, bottom), 1.dp.toPx())
                        drawLine(grid, Offset(left, y), Offset(right, y), 1.dp.toPx())
                    }
                    val grip = minOf(14.dp.toPx(), w / 3f, h / 3f)
                    val stroke = 3.dp.toPx()
                    for (sideX in listOf(-1, 1)) for (sideY in listOf(-1, 1)) {
                        val p = Offset(if (sideX < 0) left else right, if (sideY < 0) top else bottom)
                        drawLine(Color.White, p, p - Offset(sideX * grip, 0f), stroke)
                        drawLine(Color.White, p, p - Offset(0f, sideY * grip), stroke)
                    }
                    for (y in listOf(top, bottom)) {
                        val mid = (left + right) / 2f
                        drawLine(Color.White, Offset(mid - grip / 2f, y), Offset(mid + grip / 2f, y), stroke)
                    }
                    for (x in listOf(left, right)) {
                        val mid = (top + bottom) / 2f
                        drawLine(Color.White, Offset(x, mid - grip / 2f), Offset(x, mid + grip / 2f), stroke)
                    }
                }
            })
}

private fun saveCroppedPrint(context: android.content.Context, image: Bitmap, crop: PhotoCrop) {
    val left = floor(crop.x.start * image.width).toInt().coerceIn(0, image.width - 1)
    val top = floor(crop.y.start * image.height).toInt().coerceIn(0, image.height - 1)
    val right = ceil(crop.x.endInclusive * image.width).toInt().coerceIn(left + 1, image.width)
    val bottom = ceil(crop.y.endInclusive * image.height).toInt().coerceIn(top + 1, image.height)
    val cropped = Bitmap.createBitmap(image, left, top, right - left, bottom - top)
    try { ScreenPrints.save(context, cropped) } finally { if (cropped !== image) cropped.recycle() }
}
