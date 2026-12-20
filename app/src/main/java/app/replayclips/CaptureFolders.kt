package app.replayclips

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal typealias Folders = Map<String, Set<String>>

internal fun Folders.move(ids: Set<String>, destination: String?): Folders =
    mapValues { (name, members) -> if (name == destination) members + ids else members - ids }

@Composable
internal fun FolderBar(
    folders: Folders, active: String?, selection: Set<String>,
    update: (Folders, String?) -> Unit
) {
    var dialog by rememberSaveable { mutableStateOf("") }
    var input by rememberSaveable { mutableStateOf("") }
    val name = input.trim()
    val duplicate = folders.keys.any { it.equals(name, ignoreCase = true) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Pastas", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (active != null) TextButton(onClick = { dialog = "delete" }) { Text("Remover pasta") }
        TextButton(onClick = { input = ""; dialog = "new" }) { Text("+ Nova pasta") }
    }
    if (folders.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = active == null, onClick = { update(folders, null) }, label = { Text("Biblioteca") })
            for (folder in folders.keys.sorted()) {
                FilterChip(selected = folder == active, onClick = { update(folders, folder) },
                    label = { Text(folder) })
            }
        }
        if (selection.isNotEmpty()) FilledTonalButton(onClick = { dialog = "move" }) {
            Text("Mover para pasta")
        }
    }
    when (dialog) {
        "new" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Nova pasta") },
            text = {
                OutlinedTextField(input, { if (it.length <= 40) input = it }, singleLine = true,
                    label = { Text("Nome da pasta") }, isError = duplicate,
                    supportingText = { if (duplicate) Text("Esse nome já está em uso.") })
            },
            confirmButton = {
                TextButton(enabled = name.isNotEmpty() && !duplicate, onClick = {
                    update((folders + (name to emptySet<String>())).move(selection, name), name)
                    dialog = ""
                }) { Text(if (selection.isEmpty()) "Criar" else "Criar e mover (${selection.size})") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } })
        "move" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Mover capturas") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (folder in folders.keys.sorted()) {
                        TextButton(onClick = { update(folders.move(selection, folder), folder); dialog = "" }) {
                            Text(folder)
                        }
                    }
                    TextButton(onClick = { update(folders.move(selection, null), null); dialog = "" }) {
                        Text("Retirar das pastas")
                    }
                }
            }, confirmButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } })
        "delete" -> if (active != null) AlertDialog(onDismissRequest = { dialog = "" },
            title = { Text("Remover “$active”?") },
            text = { Text("As capturas continuarão na biblioteca e na galeria.") },
            confirmButton = { TextButton(onClick = { update(folders - active, null); dialog = "" }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancelar") } })
    }
}
