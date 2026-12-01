package com.example.pdf_reader.pdfium

// Page index math for delete and reorder, no PDFium, so it runs on JVM.
// An order is a list of old indices in their new positions.
object PageOrder {
    // Selected pages step by delta (-1 or 1). A page stops at the edge or behind
    // another selected page that cannot move, so the selection keeps its shape.
    fun moved(count: Int, selected: Set<Int>, delta: Int): List<Int> {
        require(delta == -1 || delta == 1) { "delta must be -1 or 1" }
        val order = (0 until count).toMutableList()
        val positions = selected.filter { it in 0 until count }.sorted()
        val walk = if (delta < 0) positions else positions.reversed()
        val blocked = HashSet<Int>()
        for (index in walk) {
            val target = index + delta
            if (target !in 0 until count || target in blocked) {
                blocked += index
                continue
            }
            order[index] = order[target].also { order[target] = order[index] }
        }
        return order
    }

    // old index -> new index, for an order from moved().
    fun positions(order: List<Int>): Map<Int, Int> =
        order.withIndex().associate { (newIndex, oldIndex) -> oldIndex to newIndex }

    // old index -> new index of the pages left after deleting [deleted].
    fun afterDelete(count: Int, deleted: Set<Int>): Map<Int, Int> =
        (0 until count).filter { it !in deleted }.withIndex().associate { (newIndex, oldIndex) -> oldIndex to newIndex }

    fun <T> remap(values: Map<Int, T>, positions: Map<Int, Int>): Map<Int, T> =
        values.mapNotNull { (old, value) -> positions[old]?.let { it to value } }.toMap()
}
