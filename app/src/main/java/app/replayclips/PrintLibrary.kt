package app.replayclips

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PrintCard(photo: ScreenPrint, compact: Boolean, open: () -> Unit, edit: () -> Unit, delete: () -> Unit,
    selecting: Boolean, checked: Boolean, toggle: () -> Unit) {
    Surface(shape = panelCardShape, modifier = Modifier.fillMaxWidth().combinedClickable(
        onClick = if (selecting) toggle else open, onLongClick = toggle),
        color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selecting) Checkbox(checked, { toggle() })
                    Column(Modifier.weight(1f)) { PrintDetails(photo) }
                    PrintImage(photo, Modifier.width(96.dp))
                }
            } else {
                if (selecting) Checkbox(checked, { toggle() })
                PrintImage(photo, Modifier.fillMaxWidth(), large = true)
                PrintDetails(photo)
            }
            if (!selecting) Row {
                LibraryAction(LibraryGlyph.EDIT, "Editar", click = edit)
                LibraryAction(LibraryGlyph.DELETE, "Excluir", click = delete)
            }
        }
    }
}

internal sealed interface LibraryCapture {
    val key: String
    val dateMillis: Long

    data class Video(val value: Clip) : LibraryCapture {
        override val key get() = value.uri.toString()
        override val dateMillis get() = value.dateMillis
    }

    data class Photo(val value: ScreenPrint) : LibraryCapture {
        override val key get() = value.uri.toString()
        override val dateMillis get() = value.dateMillis
    }
}

@Composable
private fun PrintDetails(photo: ScreenPrint) {
    Text(photo.name, style = MaterialTheme.typography.titleSmall)
    Text("Print • ${android.text.format.DateFormat.format("dd/MM/yy HH:mm", photo.dateMillis)}",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PrintImage(photo: ScreenPrint, modifier: Modifier, large: Boolean = false) {
    val context = LocalContext.current
    val frame by produceState<Bitmap?>(null, photo.uri, large) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(photo.uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                        inSampleSize = if (large) 1 else 4
                    })
                }
            }.getOrNull()
        }
    }
    val ratio = if (large) frame?.let { it.width.toFloat() / it.height } ?: 16f / 9f else 16f / 9f
    Box(modifier.aspectRatio(ratio), contentAlignment = Alignment.Center) {
        frame?.let {
            Image(it.asImageBitmap(), contentDescription = "Print da partida",
                modifier = Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
internal fun PhotoPackDialog(photos: List<ScreenPrint>, initial: Set<android.net.Uri> = emptySet(), close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(initial) }
    var preview by remember { mutableStateOf<ScreenPrint?>(null) }
    var packName by rememberSaveable { mutableStateOf("Replay-Pack") }
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val grouped = remember(photos) {
        photos.groupBy { android.text.format.DateFormat.format("dd/MM/yyyy 'às' HH' h'", it.dateMillis).toString() }
    }
    val safeName = packName.trim().removeSuffix(".pdf").removeSuffix(".zip")
    val validName = safeName.isNotBlank() && safeName != "." && safeName != ".." &&
        safeName.none { it == '/' || it.code == 92 || it.isISOControl() }
    var exporting by remember { mutableStateOf(false) }
    val canExport = selected.isNotEmpty() && validName && !exporting
    var message by remember { mutableStateOf<String?>(null) }
    fun export(uri: android.net.Uri, pdf: Boolean) {
        val targets = photos.filter { it.uri in selected }
        if (targets.isEmpty()) return
        exporting = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { ScreenPrints.export(context, uri, targets, pdf) }
                message = "Pack exportado."
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                runCatching { withContext(Dispatchers.IO) { context.contentResolver.delete(uri, null, null) } }
                message = "Não foi possível exportar o pack."
            } finally {
                exporting = false
            }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { export(it, true) }
    }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { export(it, false) }
    }
    Dialog(onDismissRequest = { if (!exporting) close() }) {
        Surface(shape = panelCardShape) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Criar pack de fotos", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = packName, onValueChange = { packName = it.take(100) },
                    label = { Text("Nome do pack") }, singleLine = true, enabled = !exporting,
                    isError = !validName, modifier = Modifier.fillMaxWidth()
                )
                Text("${selected.size} selecionados")
                LazyColumn(Modifier.heightIn(max = 290.dp)) {
                    for ((period, photosInPeriod) in grouped) {
                        item(key = "period-$period") {
                            val open = period in expanded
                            TextButton(onClick = {
                                expanded = if (open) expanded - period else expanded + period
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (open) "▾" else "▸")
                                Spacer(Modifier.width(8.dp))
                                Text("$period · ${photosInPeriod.count { it.uri in selected }}/${photosInPeriod.size}",
                                    modifier = Modifier.weight(1f))
                            }
                        }
                        if (period in expanded) items(photosInPeriod, key = { it.uri.toString() }) { photo ->
                            val checked = photo.uri in selected
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked, { enabled ->
                                    selected = if (enabled) selected + photo.uri else selected - photo.uri
                                }, enabled = !exporting)
                                PrintImage(photo, Modifier.width(82.dp).clickable { preview = photo })
                                Column(Modifier.padding(start = 8.dp).clickable { preview = photo }) {
                                    Text(android.text.format.DateFormat.format("HH:mm:ss", photo.dateMillis).toString(),
                                        style = MaterialTheme.typography.labelMedium)
                                    Text(photo.name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { pdf.launch("$safeName.pdf") }, enabled = canExport) { Text("PDF") }
                    FilledTonalButton(onClick = { zip.launch("$safeName.zip") }, enabled = canExport) { Text("ZIP") }
                    TextButton(onClick = close, enabled = !exporting) { Text("Fechar") }
                }
            }
        }
    }
    preview?.let { photo ->
        Dialog(onDismissRequest = { preview = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp), shape = panelCardShape) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PrintImage(photo, Modifier.fillMaxWidth().heightIn(max = 620.dp), large = true)
                    TextButton(onClick = { preview = null }) { Text("Fechar") }
                }
            }
        }
    }
}
