package app.replayclips

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun AppearanceSettings(options: CaptureOptions, change: (CaptureOptions) -> Unit) {
    Surface(shape = panelCardShape) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Prévia do buraco negro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 106.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, panelCardShape),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { FloatingSave.BlackHole(it, options.iconPalette) },
                    update = { it.updatePalette(options.iconPalette) },
                    modifier = Modifier.size(options.iconSize.diameterDp.dp)
                )
            }
            Text("Paleta do app", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (palette in AppPalette.entries) {
                    PaletteChoice(palette.label, listOf(palette.page, palette.primary, palette.accent),
                        options.appPalette == palette) { change(options.copy(appPalette = palette)) }
                }
            }
            Text("Cores do buraco negro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (palette in Palette.entries) {
                    PaletteChoice(palette.label, listOf(Color(palette.base), Color(palette.accent), Color(palette.highlight)),
                        options.iconPalette == palette) { change(options.copy(iconPalette = palette)) }
                }
            }
            Text("Tamanho do ícone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            for (group in FloatingSize.entries.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in group) {
                        FilterChip(selected = options.iconSize == size, shape = CircleShape,
                            onClick = { change(options.copy(iconSize = size)) }, label = { Text(size.label) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PaletteChoice(label: String, colors: List<Color>, selected: Boolean, select: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(if (selected) scheme.surfaceVariant else scheme.surface)
            .selectable(selected, role = Role.RadioButton, onClick = select)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        for (color in colors) Box(Modifier.size(13.dp).background(color, CircleShape))
        RadioButton(selected = selected, onClick = null)
    }
}
