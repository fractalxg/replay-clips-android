package app.replayclips

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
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
    val palette = AppPalette
    Surface(color = palette.accent, contentColor = palette.onAccent, shape = panelHeroShape) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(palette.primary, palette.accent))).padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (status.active) "●  CAPTURANDO" else "REPLAY CAPTURAS", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp)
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
internal fun CaptureActions(status: CaptureService.Status, options: CaptureOptions, start: () -> Unit, stop: () -> Unit, recordScreen: () -> Unit) {
    Button(
        onClick = if (status.active) stop else start,
        enabled = status.active || !status.saving && (options.clipsEnabled || options.printsEnabled),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (status.active) "Fechar captura" else "Abrir captura")
    }
    if (!status.active) {
        FilledTonalButton(onClick = recordScreen, modifier = Modifier.fillMaxWidth(),
            enabled = !status.saving && (options.clipsEnabled || options.printsEnabled)) {
            Text("Gravar tela")
        }
    }
}
