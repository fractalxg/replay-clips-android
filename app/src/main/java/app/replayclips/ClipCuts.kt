package app.replayclips

internal data class Cut(val start: Long, val end: Long)

internal fun remaining(duration: Long, cuts: List<Cut>): List<Cut> = buildList {
    var position = 0L
    for (cut in cuts.sortedBy { it.start }) {
        val start = cut.start.coerceIn(0, duration)
        val end = cut.end.coerceIn(start, duration)
        if (start > position) add(Cut(position, start))
        position = maxOf(position, end)
    }
    if (position < duration) add(Cut(position, duration))
}
