package app.replayclips

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun PanelHeader(settings: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (settings) "Opções" else "Minhas capturas", Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
        if (settings) FilledTonalButton(onClick = toggle, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Voltar")
        } else FilledTonalIconButton(onClick = toggle, modifier = Modifier.size(48.dp).semantics {
            contentDescription = "Configurações"
        }) {
            LibraryIcon(LibraryGlyph.SETTINGS)
        }
    }
}

@Composable
internal fun CaptureHero(options: CaptureOptions, status: CaptureService.Status) {
    val palette = options.appPalette
    Surface(color = palette.accent, contentColor = palette.onAccent, shape = panelHeroShape) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("REPLAY CAPTURAS", style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp)
                    Text("${options.seconds} s", style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Black, letterSpacing = (-3).sp)
                    Text(options.quality.label, style = MaterialTheme.typography.labelMedium)
                }
                AndroidView(
                    factory = { FloatingSave.BlackHole(it, options.iconPalette) },
                    update = { it.updatePalette(options.iconPalette) },
                    modifier = Modifier.size(88.dp)
                )
            }
            Text(status.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun CaptureActions(status: CaptureService.Status, overlayAvailable: Boolean, start: () -> Unit,
    startWithOverlay: () -> Unit, options: CaptureOptions, save: () -> Unit, print: () -> Unit, stop: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (status.active) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (options.clipsEnabled) Button(onClick = save, enabled = !status.saving, modifier = Modifier.weight(1f)) { Text("Salvar clipe") }
                if (options.printsEnabled) Button(onClick = print, enabled = !status.saving, modifier = Modifier.weight(1f)) { Text("Tirar print") }
                FilledTonalButton(onClick = stop, modifier = Modifier.weight(1f)) { Text("Parar captura") }
            }
        } else {
            Button(onClick = start, enabled = !status.saving && (options.clipsEnabled || options.printsEnabled), modifier = Modifier.fillMaxWidth()) { Text("Iniciar captura") }
            if (overlayAvailable) {
                FilledTonalButton(onClick = startWithOverlay, enabled = !status.saving && (options.clipsEnabled || options.printsEnabled), modifier = Modifier.fillMaxWidth()) {
                    Text("Iniciar com botão flutuante")
                }
            }
        }
    }
}
