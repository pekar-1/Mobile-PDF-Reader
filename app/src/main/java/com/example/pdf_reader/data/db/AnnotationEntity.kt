package com.example.pdf_reader.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.pdf_reader.pdfium.NormRect

// Highlight (rects not empty) or a note pinned to a point on the page (rects empty).
// x/y = where the list jumps to: the pin, or the top-left of the first rect.
@Entity(
    tableName = "annotations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["hash"],
            childColumns = ["hash"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("hash")],
)
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hash: String,
    val pageIndex: Int,
    val x: Float,
    val y: Float,
    val rects: List<PageRect>,
    // Char range of a highlight, end inclusive. All null for a pinned note.
    val startChar: Int?,
    val endPageIndex: Int?,
    val endChar: Int?,
    val text: String,
    val note: String,
    val colorArgb: Int,
    val createdAt: Long,
) {
    val isHighlight: Boolean get() = rects.isNotEmpty()
}

data class PageRect(val pageIndex: Int, val rect: NormRect)

// Stored as "page,left,top,right,bottom;..." so the table needs no child table.
class AnnotationConverters {
    @TypeConverter
    fun rectsToString(rects: List<PageRect>): String =
        rects.joinToString(";") { (page, r) -> "$page,${r.left},${r.top},${r.right},${r.bottom}" }

    @TypeConverter
    fun stringToRects(value: String): List<PageRect> =
        if (value.isEmpty()) emptyList() else value.split(";").map { part ->
            val v = part.split(",")
            PageRect(v[0].toInt(), NormRect(v[1].toFloat(), v[2].toFloat(), v[3].toFloat(), v[4].toFloat()))
        }
}
