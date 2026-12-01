package app.replayclips

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun ClipCard(clip: Clip, compact: Boolean, play: () -> Unit, edit: () -> Unit, delete: () -> Unit,
    checked: Boolean = false, onSelect: (() -> Unit)? = null) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = panelCardShape) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 12.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onSelect != null) Checkbox(checked = checked, onCheckedChange = { onSelect() })
                    Column(Modifier.weight(1f)) { ClipDetails(clip, compact = true) }
                    ClipThumbnail(clip.uri, onSelect ?: play, Modifier.width(96.dp),
                        clickLabel = if (onSelect != null) "Alternar seleção do clipe" else "Reproduzir clipe")
                }
            } else {
                ClipThumbnail(clip.uri, play)
                ClipDetails(clip, compact = false)
            }
            if (onSelect == null) {
                Row {
                    LibraryAction(LibraryGlyph.PLAY, "Reproduzir", click = play)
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
