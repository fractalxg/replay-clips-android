package app.replayclips

import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertSame
import org.junit.Test

class NativePrintTest {
    @Test fun stripsOnlyPaddingAndKeepsLastPixel() {
        val rows = ByteBuffer.wrap(byteArrayOf(0, 1, 2, 3, 4, 99, 99, 99, 99, 5, 6, 7, 8))
        rows.position(1)
        val pixels = ByteArray(8)
        packedRgba(rows, 1, 2, 8).get(pixels)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), pixels)
    }

    @Test fun contiguousRowsNeedNoCopy() {
        val rows = ByteBuffer.allocate(16)
        assertSame(rows, packedRgba(rows, 2, 2, 8))
    }
}
