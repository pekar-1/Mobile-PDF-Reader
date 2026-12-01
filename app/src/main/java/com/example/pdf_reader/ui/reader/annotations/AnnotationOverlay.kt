package com.example.pdf_reader.ui.reader.annotations

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.ui.pdf.overlay.PageOverlay
import com.example.pdf_reader.ui.pdf.overlay.fillNormRect
import kotlin.math.abs

internal object AnnotationColors {
    val palette = listOf(0xFFFFD54F, 0xFF81C784, 0xFF64B5F6, 0xFFF06292).map { it.toInt() }
    val default = palette.first()
}

// Grouped by page once per list change, not on every frame.
internal fun annotationOverlay(annotations: List<AnnotationEntity>): PageOverlay {
    val rectsByPage = annotations
        .flatMap { a -> a.rects.map { it.pageIndex to (Color(a.colorArgb).copy(alpha = HIGHLIGHT_ALPHA) to it.rect) } }
        .groupBy({ it.first }, { it.second })
    val pinsByPage = annotations.filter { !it.isHighlight }.groupBy { it.pageIndex }
    return PageOverlay { pageIndex ->
        rectsByPage[pageIndex]?.forEach { (color, rect) -> fillNormRect(rect, color) }
        pinsByPage[pageIndex]?.forEach { drawPin(it) }
    }
}

// Only notes placed on the page. A highlight with a note is opened by tapping the highlight.
private fun DrawScope.drawPin(annotation: AnnotationEntity) {
    val center = Offset(annotation.x * size.width, annotation.y * size.height)
    val radius = 10.dp.toPx()
    drawCircle(Color.White, radius + 2.dp.toPx(), center)
    drawCircle(Color(annotation.colorArgb), radius, center)
}

// pageAspect = height / width, so the pin touch area is round on screen.
// Pins first: a pin placed on a highlight must stay reachable.
internal fun List<AnnotationEntity>.hitTest(pageIndex: Int, nx: Float, ny: Float, pageAspect: Float): AnnotationEntity? {
    val touchY = PIN_TOUCH / pageAspect
    return lastOrNull {
        !it.isHighlight && it.pageIndex == pageIndex && abs(it.x - nx) < PIN_TOUCH && abs(it.y - ny) < touchY
    } ?: lastOrNull { a ->
        a.rects.any { (page, r) -> page == pageIndex && nx in r.left..r.right && ny in r.top..r.bottom }
    }
}

private const val HIGHLIGHT_ALPHA = 0.4f

// Part of the page width, about a finger on a phone.
private const val PIN_TOUCH = 0.05f
