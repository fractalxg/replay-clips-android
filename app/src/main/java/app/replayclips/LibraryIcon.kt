package app.replayclips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal enum class LibraryGlyph { LARGE, LIST, PLAY, PAUSE, EDIT, DELETE, FULLSCREEN, EXIT_FULLSCREEN, SETTINGS, CROP_FREE, CROP_LOCK, ROTATE_LEFT, ROTATE_RIGHT, RESET, COPY, REPLACE }

@Composable
internal fun LibraryIcon(glyph: LibraryGlyph, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(18.dp)) {
        val u = size.minDimension / 24
        fun dot(x: Int, y: Int) = Offset(x * u, y * u)
        fun segment(x: Int, y: Int, endX: Int, endY: Int) =
            drawLine(color, dot(x, y), dot(endX, endY), strokeWidth = 2 * u, cap = StrokeCap.Round)
        fun box(x: Int, y: Int, width: Int, height: Int) =
            drawRect(color, dot(x, y), Size(width * u, height * u), style = Stroke(1.8f * u))
        when (glyph) {
            LibraryGlyph.CROP_FREE, LibraryGlyph.CROP_LOCK -> {
                segment(5, 3, 5, 19)
                segment(5, 19, 21, 19)
                segment(3, 5, 19, 5)
                segment(19, 5, 19, 21)
                if (glyph == LibraryGlyph.CROP_LOCK) box(9, 9, 6, 6)
            }
            LibraryGlyph.ROTATE_LEFT, LibraryGlyph.ROTATE_RIGHT, LibraryGlyph.RESET -> {
                val left = glyph != LibraryGlyph.ROTATE_RIGHT
                val start = if (left) 205f else -25f
                val sweep = if (left) -275f else 275f
                drawArc(color, start, sweep, false, dot(5, 5), Size(14f * u, 14f * u),
                    style = Stroke(2f * u, cap = StrokeCap.Round))
                if (left) {
                    segment(4, 5, 4, 11)
                    segment(4, 11, 10, 11)
                } else {
                    segment(20, 5, 20, 11)
                    segment(20, 11, 14, 11)
                }
                if (glyph == LibraryGlyph.RESET) drawCircle(color, 1.8f * u, dot(12, 12))
            }
            LibraryGlyph.COPY -> {
                box(7, 7, 13, 13)
                segment(4, 4, 14, 4)
                segment(4, 4, 4, 14)
            }
            LibraryGlyph.REPLACE -> {
                segment(4, 8, 20, 8)
                segment(20, 8, 16, 4)
                segment(4, 16, 20, 16)
                segment(4, 16, 8, 20)
            }
            LibraryGlyph.SETTINGS -> {
                drawCircle(color, 7f * u, dot(12, 12), style = Stroke(2f * u))
                drawCircle(color, 2.3f * u, dot(12, 12), style = Stroke(1.8f * u))
                for (index in 0..7) {
                    val angle = index * kotlin.math.PI / 4
                    val x = kotlin.math.cos(angle).toFloat() * u
                    val y = kotlin.math.sin(angle).toFloat() * u
                    drawLine(color, dot(12, 12) + Offset(7f * x, 7f * y),
                        dot(12, 12) + Offset(10f * x, 10f * y), 2.8f * u, StrokeCap.Round)
                }
            }
            LibraryGlyph.LARGE -> {
                box(3, 4, 18, 12)
                segment(5, 20, 19, 20)
            }
            LibraryGlyph.LIST -> {
                for (row in 0..2) {
                    val y = 5 + row * 7
                    segment(3, y, 14, y)
                    box(17, y - 2, 4, 4)
                }
            }
            LibraryGlyph.PLAY -> {
                val triangle = Path().apply {
                    moveTo(7 * u, 4 * u)
                    lineTo(20 * u, 12 * u)
                    lineTo(7 * u, 20 * u)
                    close()
                }
                drawPath(triangle, color)
            }
            LibraryGlyph.PAUSE -> {
                segment(9, 5, 9, 19)
                segment(15, 5, 15, 19)
            }
            LibraryGlyph.EDIT -> {
                segment(5, 19, 8, 18)
                segment(8, 18, 20, 6)
                segment(20, 6, 17, 3)
                segment(17, 3, 5, 15)
                segment(5, 15, 5, 19)
                segment(14, 6, 17, 9)
            }
            LibraryGlyph.DELETE -> {
                segment(4, 6, 20, 6)
                segment(9, 3, 15, 3)
                segment(6, 7, 7, 20)
                segment(18, 7, 17, 20)
                segment(7, 20, 17, 20)
                segment(10, 10, 10, 16)
                segment(14, 10, 14, 16)
            }
            LibraryGlyph.FULLSCREEN, LibraryGlyph.EXIT_FULLSCREEN -> {
                val inset = glyph == LibraryGlyph.EXIT_FULLSCREEN
                for (x in listOf(1, -1)) for (y in listOf(1, -1)) {
                    val cornerX = 12 + x * if (inset) 3 else 8
                    val cornerY = 12 + y * if (inset) 3 else 8
                    val direction = if (inset) 1 else -1
                    segment(cornerX, cornerY, cornerX + x * direction * 5, cornerY)
                    segment(cornerX, cornerY, cornerX, cornerY + y * direction * 5)
                }
            }
        }
    }
}

@Composable
internal fun LibraryAction(glyph: LibraryGlyph, label: String, enabled: Boolean = true, color: Color = Color.Unspecified, click: () -> Unit) {
    TextButton(onClick = click, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LibraryIcon(glyph)
            Text(label, maxLines = 1)
        }
    }
}
