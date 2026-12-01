package app.replayclips

internal data class Cut(val start: Long, val end: Long)

internal fun selectedPortions(duration: Long, selections: List<Cut>): List<Cut> {
    val portions = mutableListOf<Cut>()
    val sorted = selections.map { Cut(it.start.coerceIn(0, duration), it.end.coerceIn(0, duration)) }
        .filter { it.start < it.end }.sortedBy { it.start }
    for (portion in sorted) {
        val previous = portions.lastOrNull()
        if (previous != null && portion.start <= previous.end) {
            portions[portions.lastIndex] = Cut(previous.start, maxOf(previous.end, portion.end))
        } else {
            portions.add(portion)
        }
    }
    return portions
}
