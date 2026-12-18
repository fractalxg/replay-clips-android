package app.replayclips

internal data class CropHandle(val x: Int, val y: Int)

internal fun PhotoCrop.originalRatio(): PhotoCrop {
    val span = minOf(x.endInclusive - x.start, y.endInclusive - y.start).coerceAtLeast(MIN_CROP)
    fun centered(range: ClosedFloatingPointRange<Float>): ClosedFloatingPointRange<Float> {
        val start = ((range.start + range.endInclusive - span) / 2f).coerceIn(0f, 1f - span)
        return start..(start + span)
    }
    return PhotoCrop(centered(x), centered(y))
}

internal fun PhotoCrop.drag(handle: CropHandle, dx: Float, dy: Float, locked: Boolean): PhotoCrop {
    val (horizontal, vertical) = handle
    if (horizontal == 0 && vertical == 0) {
        fun shift(r: ClosedFloatingPointRange<Float>, delta: Float): ClosedFloatingPointRange<Float> {
            val offset = delta.coerceIn(-r.start, 1f - r.endInclusive)
            return (r.start + offset)..(r.endInclusive + offset)
        }
        return PhotoCrop(shift(x, dx), shift(y, dy))
    }
    if (!locked) {
        fun resize(r: ClosedFloatingPointRange<Float>, edge: Int, delta: Float) = when {
            edge < 0 -> (r.start + delta).coerceIn(0f, (r.endInclusive - MIN_CROP).coerceAtLeast(0f))..r.endInclusive
            edge > 0 -> r.start..(r.endInclusive + delta).coerceIn((r.start + MIN_CROP).coerceAtMost(1f), 1f)
            else -> r
        }
        return PhotoCrop(resize(x, horizontal, dx), resize(y, vertical, dy))
    }

    // Equal normalized spans preserve the aspect ratio of the oriented image.
    fun anchor(r: ClosedFloatingPointRange<Float>, edge: Int) = when {
        edge < 0 -> r.endInclusive
        edge > 0 -> r.start
        else -> (r.start + r.endInclusive) / 2f
    }
    fun available(anchor: Float, edge: Int) = when {
        edge < 0 -> anchor
        edge > 0 -> 1f - anchor
        else -> 2f * minOf(anchor, 1f - anchor)
    }
    fun interval(anchor: Float, edge: Int, span: Float) = when {
        edge < 0 -> (anchor - span)..anchor
        edge > 0 -> anchor..(anchor + span)
        else -> (anchor - span / 2f)..(anchor + span / 2f)
    }
    val horizontalDelta = dx * horizontal
    val verticalDelta = dy * vertical
    val delta = when {
        horizontal == 0 -> verticalDelta
        vertical == 0 -> horizontalDelta
        else -> (horizontalDelta + verticalDelta) / 2f
    }
    val ax = anchor(x, horizontal)
    val ay = anchor(y, vertical)
    val maximum = minOf(available(ax, horizontal), available(ay, vertical))
    val span = (x.endInclusive - x.start + delta).coerceIn(minOf(MIN_CROP, maximum), maximum)
    return PhotoCrop(interval(ax, horizontal, span), interval(ay, vertical, span))
}

private const val MIN_CROP = 0.025f
