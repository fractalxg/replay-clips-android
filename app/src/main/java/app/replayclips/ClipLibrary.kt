package app.replayclips

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ClipCard(clip: Clip, compact: Boolean, play: () -> Unit, edit: () -> Unit, delete: () -> Unit,
    checked: Boolean, selecting: Boolean, toggle: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().combinedClickable(
        onClick = if (selecting) toggle else play, onLongClick = toggle),
        color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        shape = panelCardShape) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 12.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) Checkbox(checked = checked, onCheckedChange = { toggle() })
                    Column(Modifier.weight(1f)) { ClipDetails(clip, compact = true) }
                    ClipThumbnail(clip.uri, play, Modifier.width(96.dp), interactive = false)
                }
            } else {
                if (selecting) Checkbox(checked, { toggle() })
                ClipThumbnail(clip.uri, play, interactive = false)
                ClipDetails(clip, compact = false)
            }
            if (!selecting) {
                Row {
                    LibraryAction(LibraryGlyph.EDIT, "Editar", click = edit)
                    LibraryAction(LibraryGlyph.DELETE, "Excluir", click = delete)
                }
            }
        }
    }
}

@Composable
private fun ClipDetails(clip: Clip, compact: Boolean) {
    Text(clip.name, style = MaterialTheme.typography.titleSmall,
        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
    val size = String.format(Locale.forLanguageTag("pt-BR"), "%.2f MB", clip.bytes / 1_000_000.0)
    Text("$size • ${clipTime(clip.duration)}", color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall)
    Text(DateFormat.format("dd/MM/yy HH:mm", clip.dateMillis).toString(),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
