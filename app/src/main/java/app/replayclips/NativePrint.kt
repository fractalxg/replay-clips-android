package app.replayclips

import android.graphics.Bitmap
import android.media.Image
import java.nio.ByteBuffer

// ImageReader can pad each row, including a shorter final row without trailing padding.
internal fun packedRgba(source: ByteBuffer, width: Int, height: Int, stride: Int): ByteBuffer {
    val row = width * 4
    require(stride >= row)
    if (stride == row) return source
    val pixels = ByteBuffer.allocateDirect(row * height)
    val start = source.position()
    repeat(height) { y ->
        val offset = start + y * stride
        source.limit(offset + row).position(offset)
        pixels.put(source)
    }
    pixels.rewind()
    return pixels
}

internal fun Image.toPrint(): Bitmap {
    val plane = planes.single()
    require(plane.pixelStride == 4)
    val pixels = packedRgba(plane.buffer, width, height, plane.rowStride)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        it.copyPixelsFromBuffer(pixels)
        it.setHasAlpha(false)
    }
}
