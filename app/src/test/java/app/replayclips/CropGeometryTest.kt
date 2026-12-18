package app.replayclips

import org.junit.Assert.assertEquals
import org.junit.Test

class CropGeometryTest {
    @Test fun freeEdgeOnlyChangesOneAxis() {
        val initial = PhotoCrop(0.1f..0.6f, 0.2f..0.7f)
        val result = initial.drag(CropHandle(1, 0), 0.2f, 0.1f, locked = false)
        assertEquals(0.8f, result.x.endInclusive, 0.001f)
        assertEquals(initial.y, result.y)
    }

    @Test fun lockedEdgePreservesProportionAndCentersTheOtherAxis() {
        val initial = PhotoCrop(0.25f..0.75f, 0.25f..0.75f)
        val result = initial.drag(CropHandle(1, 0), 0.2f, 0f, locked = true)
        assertEquals(result.x.endInclusive - result.x.start, result.y.endInclusive - result.y.start, 0.001f)
        assertEquals(0.5f, (result.y.start + result.y.endInclusive) / 2f, 0.001f)
    }
}
