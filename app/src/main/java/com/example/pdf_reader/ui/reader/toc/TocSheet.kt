package com.example.pdf_reader.ui.reader.toc

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.TocEntry
import kotlinx.coroutines.CancellationException

// Read again on each open: it is fast, and the document may have been edited meanwhile.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TocSheet(
    manager: PdfDocumentManager,
    onJump: (pageIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val toc by produceState<List<TocEntry>?>(null, manager) {
        value = try {
            manager.tableOfContents()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TocSheet", "Cannot read table of contents", e)
            emptyList()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            stringResource(R.string.toc_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        val entries = toc
        when {
            entries == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            entries.isEmpty() -> Text(
                stringResource(R.string.toc_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
            else -> LazyColumn(Modifier.padding(bottom = 16.dp)) {
                items(entries) { entry -> TocRow(entry, onJump) }
            }
        }
    }
}

@Composable
private fun TocRow(entry: TocEntry, onJump: (Int) -> Unit) {
    val hasTarget = entry.pageIndex >= 0
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = hasTarget) { onJump(entry.pageIndex) }
            .padding(start = 20.dp + INDENT * entry.depth.coerceAtMost(MAX_INDENT_LEVEL), end = 20.dp)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            entry.title.ifBlank { "…" },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (entry.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (hasTarget) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hasTarget) {
            Text(
                "${entry.pageIndex + 1}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

private val INDENT = 16.dp

// Deeper levels stop indenting, so titles stay readable on a phone.
private const val MAX_INDENT_LEVEL = 4
