package app.replayclips

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun AppearanceSettings(options: CaptureOptions, change: (CaptureOptions) -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Prévia do buraco negro", style = MaterialTheme.typography.titleMedium)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 106.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { FloatingSave.BlackHole(it, options.iconPalette) },
                    update = { it.updatePalette(options.iconPalette) },
                    modifier = Modifier.size(options.iconSize.diameterDp.dp)
                )
            }
            PalettePicker("Cores do app", options.appPalette) { change(options.copy(appPalette = it)) }
            PalettePicker("Cores do buraco negro", options.iconPalette) { change(options.copy(iconPalette = it)) }
            Text("Tamanho do ícone", style = MaterialTheme.typography.titleMedium)
            for (group in FloatingSize.entries.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (size in group) {
                        FilterChip(
                            selected = options.iconSize == size,
                            onClick = { change(options.copy(iconSize = size)) },
                            label = { Text(size.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PalettePicker(title: String, value: Palette, select: (Palette) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    for (group in Palette.entries.chunked(2)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (palette in group) {
                FilterChip(
                    selected = palette == value,
                    onClick = { select(palette) },
                    label = { Text(palette.label) },
                    leadingIcon = {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (color in listOf(palette.base, palette.accent, palette.highlight)) {
                                Box(Modifier.size(6.dp).background(Color(color), CircleShape))
                            }
                        }
                    }
                )
            }
        }
    }
}
