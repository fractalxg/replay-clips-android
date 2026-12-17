package app.replayclips

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

internal data class ScreenPrint(val uri: Uri, val name: String, val dateMillis: Long)

internal object ScreenPrints {
    private const val DIRECTORY = "Pictures/ReplayClips/"
    private val collection get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    fun save(context: Context, image: Bitmap) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Replay_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, DIRECTORY)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
    }

    fun list(context: Context): List<ScreenPrint> {
        val id = MediaStore.Images.Media._ID
        val name = MediaStore.Images.Media.DISPLAY_NAME
        return context.contentResolver.query(collection, arrayOf(id, name, MediaStore.Images.Media.DATE_ADDED),
            "relative_path = ? AND is_pending = 0", arrayOf(DIRECTORY), "date_added DESC, _id DESC")
            ?.use { cursor -> buildList {
                while (cursor.moveToNext()) add(ScreenPrint(ContentUris.withAppendedId(collection, cursor.getLong(0)), cursor.getString(1), cursor.getLong(2) * 1000))
            } }.orEmpty()
    }

    fun export(context: Context, output: Uri, photos: List<ScreenPrint>, pdf: Boolean) {
        val resolver = context.contentResolver
        checkNotNull(resolver.openOutputStream(output, "wt")).use { stream ->
            if (pdf) {
                val document = PdfDocument()
                try {
                    photos.forEachIndexed { index, photo ->
                        val image = checkNotNull(checkNotNull(resolver.openInputStream(photo.uri)).use {
                            BitmapFactory.decodeStream(it)
                        })
                        val landscape = image.width >= image.height
                        val width = if (landscape) 842 else 595
                        val height = if (landscape) 595 else 842
                        val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, index + 1).create())
                        try { fitPrint(page.canvas, image, width, height) } finally { document.finishPage(page) }
                    }
                    document.writeTo(stream)
                } finally { document.close() }
            } else {
                ZipOutputStream(stream).use { zip ->
                    photos.forEachIndexed { index, photo ->
                        zip.putNextEntry(ZipEntry("${index + 1}.png"))
                        checkNotNull(resolver.openInputStream(photo.uri)).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }
}

private fun fitPrint(canvas: Canvas, bitmap: Bitmap, width: Int, height: Int) {
    val scale = minOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
    val w = bitmap.width * scale
    val h = bitmap.height * scale
    val x = (width - w) / 2f
    val y = (height - h) / 2f
    canvas.drawBitmap(bitmap, null, RectF(x, y, x + w, y + h), android.graphics.Paint(3))
}

internal fun colorsFromFrame(frame: Bitmap): Palette? {
    val bins = mutableMapOf<Int, Int>()
    for (y in 0 until 24) for (x in 0 until 32) {
        val pixel = frame.getPixel(x * frame.width / 32, y * frame.height / 24)
        val key = pixel and 0x00E0E0E0
        bins[key] = (bins[key] ?: 0) + 1
    }
    fun distance(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) +
        abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))
    val selected = mutableListOf<Int>()
    for (key in bins.keys.sortedByDescending { bins[it] }) {
        if (selected.all { distance(it, key) >= 80 }) selected.add(key)
        if (selected.size == 3) break
    }
    for (key in bins.keys.sortedByDescending { bins[it] }) {
        if (selected.size == 3) break
        if (key !in selected) selected.add(key)
    }
    if (selected.size < 3) return null
    val colors = selected.map { 0xFF000000L or (it or 0x00101010).toLong() }
    return Palette("SCREEN", "Cores da tela", colors[0], colors[1], colors[2])
}
