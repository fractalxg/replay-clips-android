package app.replayclips

import android.animation.ValueAnimator
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun BlackHolePreview(options: CaptureOptions, latestClip: Uri?) {
    val context = LocalContext.current.applicationContext
    val previewSource by rememberUpdatedState(latestClip)
    val previewFrames by rememberUpdatedState(options.orbitFrames)
    val previewWaves by rememberUpdatedState(options.gravityRipple)
    var icon by remember { mutableStateOf<FloatingSave.BlackHole?>(null) }
    var demonstration by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf(false) }
    var wave by remember { mutableIntStateOf(0) }
    LaunchedEffect(demonstration, icon) {
        val view = icon ?: return@LaunchedEffect
        if (demonstration == 0) return@LaunchedEffect
        saved = false
        wave = 0
        view.startSaving()
        val animated = ValueAnimator.areAnimatorsEnabled()
        val frames = if (previewFrames && animated) withContext(Dispatchers.IO) {
            previewSource?.let { OrbitFrames.read(context, it) }.orEmpty()
        } else emptyList()
        if (previewWaves && animated) {
            wave = 1
        }
        delay(510)
        delay(view.finishSaving(saved = true, tiles = if (previewFrames) frames else emptyList()))
        wave = if (previewWaves && animated) 2 else 0
        saved = true
        delay(FloatingSave.FEEDBACK_MS - if (animated) FloatingSave.IMPLODE_MS else 0L)
        saved = false
        wave = 0
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant, shape = panelCardShape,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button,
                    onClickLabel = "Testar animação de salvamento") { demonstration++ }
            ) {
                Box(Modifier.fillMaxWidth().height(MAX_ICON_DP.dp + 8.dp), contentAlignment = Alignment.Center) {
                    AndroidView(
                        factory = { FloatingSave.BlackHole(it, options.iconPalette).also { view -> icon = view } },
                        update = { it.updatePalette(options.iconPalette) },
                        modifier = Modifier.size(options.iconSizeDp.dp)
                    )
                    if (options.gravityRipple && wave != 0) {
                        key(demonstration, wave) {
                            AndroidView(
                                factory = {
                                    GravityRipple(it, null, null, null, options.iconPalette, golden = wave == 2) {}
                                },
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                    PreviewSaved(saved)
                    Text("Toque para testar", Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun PreviewSaved(saved: Boolean) {
    AnimatedVisibility(saved, enter = fadeIn() + scaleIn(initialScale = 0.65f), exit = fadeOut()) {
        Text("CLIPE SALVO!", color = Color(0xFFFFF6A6), fontWeight = FontWeight.Black,
            style = MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(Color(0xFF784500), offset = Offset(0f, 2f), blurRadius = 6f)
            ))
    }
}

@Composable
internal fun AppearanceSettings(
    options: CaptureOptions, captured: Palette?, savedPalettes: List<Palette>,
    savePalette: (Palette) -> Unit, change: (CaptureOptions) -> Unit
) {
    Surface(shape = panelCardShape) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Frames na animação", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = options.orbitFrames, onCheckedChange = { change(options.copy(orbitFrames = it)) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Ondulação gravitacional", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = options.gravityRipple, onCheckedChange = { change(options.copy(gravityRipple = it)) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Movimentação do buraco negro", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = options.movingIcon, onCheckedChange = { change(options.copy(movingIcon = it)) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Usar três cores da tela", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = options.screenColors, onCheckedChange = { change(options.copy(screenColors = it)) })
            }
            if (captured != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (color in listOf(captured.base, captured.accent, captured.highlight)) {
                        Box(Modifier.size(22.dp).background(Color(color), CircleShape))
                    }
                }
                FilledTonalButton(onClick = { savePalette(captured) }) { Text("Salvar paleta capturada") }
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
                for (palette in Palette.entries + savedPalettes) {
                    PaletteChoice(palette.label, listOf(Color(palette.base), Color(palette.accent), Color(palette.highlight)),
                        options.iconPalette == palette) { change(options.copy(iconPalette = palette, screenColors = false)) }
                }
            }
            Text("Tamanho do ícone • ${options.iconSizeDp} dp",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Slider(
                value = options.iconSizeDp.toFloat(),
                onValueChange = { change(options.copy(iconSizeDp = it.roundToInt())) },
                valueRange = MIN_ICON_DP.toFloat()..MAX_ICON_DP.toFloat()
            )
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
