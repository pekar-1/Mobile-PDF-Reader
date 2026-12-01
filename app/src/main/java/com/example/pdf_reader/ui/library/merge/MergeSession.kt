package com.example.pdf_reader.ui.library.merge

enum class MergeStep { Pick, Order }

data class MergeExtra(
    val key: String,
    val uri: String,
    val displayName: String,
)

data class MergeSession(
    val step: MergeStep,
    val anchorKey: String,
    val anchorName: String,
    val selected: Set<String>,
    val extras: List<MergeExtra>,
    val order: List<String>,
    val isSaving: Boolean,
)

fun toggleMergeSelection(selected: Set<String>, anchorKey: String, key: String): Set<String> {
    if (key == anchorKey) return selected
    return if (key in selected) selected - key else selected + key
}

fun initialMergeOrder(anchorKey: String, selected: Set<String>, visualOrder: List<String>): List<String> {
    val rest = visualOrder.filter { it != anchorKey && it in selected }
    val missing = (selected - anchorKey - rest.toSet()).toList()
    return listOf(anchorKey) + rest + missing
}

fun moveMergeItem(order: List<String>, key: String, delta: Int): List<String> {
    val from = order.indexOf(key)
    val to = from + delta
    if (from < 0 || to !in order.indices) return order
    val next = order.toMutableList()
    val item = next.removeAt(from)
    next.add(to, item)
    return next
}

fun suggestedMergeFileName(displayName: String): String {
    val base = displayName.substringBeforeLast('.', displayName).trim().ifEmpty { "document" }
    val safe = base.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "document" }
    return "$safe-merged.pdf"
}

fun visualMergeKeys(
    pinnedHashes: List<String>,
    recentHashes: List<String>,
    extraKeys: List<String>,
): List<String> = pinnedHashes + recentHashes + extraKeys
