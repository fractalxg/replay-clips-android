package app.replayclips

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.ln

internal object ScreenPalettes {
    private const val KEY = "savedScreenPalettes"

    fun read(context: Context): List<Palette> {
        val raw = CaptureOptions.preferences(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val item = array.getJSONObject(i)
                Palette(item.getString("id"), item.getString("label"),
                    item.getLong("base"), item.getLong("accent"), item.getLong("highlight"))
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, captured: Palette): Palette {
        val existing = read(context)
        existing.firstOrNull {
            it.base == captured.base && it.accent == captured.accent && it.highlight == captured.highlight
        }?.let { return it }
        val palette = captured.copy(name = UUID.randomUUID().toString(), label = "Paleta da tela ${existing.size + 1}")
        val array = JSONArray()
        for (item in existing + palette) {
            array.put(JSONObject().put("id", item.name).put("label", item.label)
                .put("base", item.base).put("accent", item.accent).put("highlight", item.highlight))
        }
        CaptureOptions.preferences(context).edit().putString(KEY, array.toString()).apply()
        return palette
    }
}

private data class ScreenSwatch(val color: Int, val population: Int, val lab: DoubleArray)

internal fun colorsFromFrame(frame: Bitmap): Palette? {
    val populations = mutableMapOf<Int, Int>()
    val representatives = mutableMapOf<Int, Int>()
    for (y in 0 until 36) for (x in 0 until 48) {
        val pixel = frame.getPixel((x * frame.width + frame.width / 2) / 48,
            (y * frame.height + frame.height / 2) / 36)
        val bucket = pixel and 0x00F0F0F0
        populations[bucket] = (populations[bucket] ?: 0) + 1
        representatives.putIfAbsent(bucket, pixel)
    }
    val candidates = populations.entries.sortedByDescending { it.value }.take(100).map { (bucket, count) ->
        val rgb = representatives.getValue(bucket)
        ScreenSwatch(rgb, count, DoubleArray(3).also { ColorUtils.colorToLAB(rgb, it) })
    }
    val first = candidates.firstOrNull() ?: return null
    val selected = mutableListOf(first)
    repeat(2) {
        val next = candidates.asSequence().map { candidate ->
            candidate to selected.minOf { ColorUtils.distanceEuclidean(it.lab, candidate.lab) }
        }.filter { (_, distance) -> distance >= 15.0 }
            .maxByOrNull { (candidate, distance) -> distance * ln(2.0 + candidate.population) }?.first
            ?: return null
        selected.add(next)
    }
    val (base, accent, highlight) = selected.map { it.color.toLong() and 0xFFFFFFFFL }
    return Palette("SCREEN", "Cores da tela", base, accent, highlight)
}
