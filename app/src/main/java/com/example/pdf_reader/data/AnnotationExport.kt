package com.example.pdf_reader.data

import com.example.pdf_reader.data.db.AnnotationEntity
import org.json.JSONArray
import org.json.JSONObject

enum class ExportFormat(val mimeType: String, val extension: String) {
    Markdown("text/markdown", "md"),
    Json("application/json", "json"),
}

// Markdown is for reading, JSON keeps everything (rects, char range) for a later import.
object AnnotationExport {
    fun format(format: ExportFormat, documentName: String, annotations: List<AnnotationEntity>): String =
        when (format) {
            ExportFormat.Markdown -> markdown(documentName, annotations)
            ExportFormat.Json -> json(documentName, annotations)
        }

    // Pages are 1-based here, like in the reader. Highlighted text is a quote, the note follows it.
    // The "Note:" label and the --- line show which note belongs to which quote.
    fun markdown(documentName: String, annotations: List<AnnotationEntity>): String = buildString {
        append("# ").append(documentName).append("\n")
        annotations.groupBy { it.pageIndex }.toSortedMap().forEach { (page, onPage) ->
            append("\n## Page ").append(page + 1).append("\n")
            onPage.forEachIndexed { i, a ->
                if (i > 0) append("\n---\n")
                append("\n")
                if (a.text.isNotBlank()) {
                    a.text.trim().lines().forEach { append("> ").append(it).append("\n") }
                    if (a.note.isNotBlank()) append("\n")
                }
                // Two spaces before a newline keep the note's own line breaks in Markdown.
                if (a.note.isNotBlank()) {
                    append("**Note:** ").append(a.note.trim().lines().joinToString("  \n")).append("\n")
                }
            }
        }
    }

    fun json(documentName: String, annotations: List<AnnotationEntity>): String {
        val items = JSONArray()
        annotations.forEach { a ->
            val rects = JSONArray()
            a.rects.forEach { (page, r) ->
                rects.put(
                    JSONObject()
                        .put("page", page)
                        .put("left", r.left.toDouble())
                        .put("top", r.top.toDouble())
                        .put("right", r.right.toDouble())
                        .put("bottom", r.bottom.toDouble()),
                )
            }
            items.put(
                JSONObject()
                    .put("type", if (a.isHighlight) "highlight" else "note")
                    .put("page", a.pageIndex)
                    .put("x", a.x.toDouble())
                    .put("y", a.y.toDouble())
                    .put("text", a.text)
                    .put("note", a.note)
                    .put("color", "#%06X".format(a.colorArgb and 0xFFFFFF))
                    .put("startChar", a.startChar ?: JSONObject.NULL)
                    .put("endPage", a.endPageIndex ?: JSONObject.NULL)
                    .put("endChar", a.endChar ?: JSONObject.NULL)
                    .put("rects", rects)
                    .put("createdAt", a.createdAt),
            )
        }
        return JSONObject()
            .put("document", documentName)
            .put("hash", annotations.firstOrNull()?.hash ?: JSONObject.NULL)
            .put("annotations", items)
            .toString(2)
    }
}
