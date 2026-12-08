package com.example.pdf_reader.ui.reader.annotations

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.ExportFormat
import com.example.pdf_reader.data.db.AnnotationEntity

// Tap a row = jump there. Delete is only in the note dialog, so one stray tap cannot lose a note.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnnotationsSheet(
    annotations: List<AnnotationEntity>,
    onJump: (AnnotationEntity) -> Unit,
    onEdit: (AnnotationEntity) -> Unit,
    onAddNote: () -> Unit,
    onExport: (ExportFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.annotations_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            ExportButton(enabled = annotations.isNotEmpty(), onExport = onExport)
            TextButton(onClick = onAddNote) { Text(stringResource(R.string.annotations_add_note)) }
        }
        if (annotations.isEmpty()) {
            Text(
                stringResource(R.string.annotations_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
        }
        LazyColumn(Modifier.padding(bottom = 16.dp)) {
            items(annotations, key = { it.id }) { annotation ->
                AnnotationRow(annotation, onClick = { onJump(annotation) }, onEdit = { onEdit(annotation) })
            }
        }
    }
}

@Composable
private fun ExportButton(enabled: Boolean, onExport: (ExportFormat) -> Unit) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isMenuOpen = true }, enabled = enabled) {
            Icon(Icons.Outlined.FileDownload, contentDescription = stringResource(R.string.annotations_export))
        }
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.export_markdown)) },
                onClick = {
                    isMenuOpen = false
                    onExport(ExportFormat.Markdown)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.export_json)) },
                onClick = {
                    isMenuOpen = false
                    onExport(ExportFormat.Json)
                },
            )
        }
    }
}

@Composable
private fun AnnotationRow(annotation: AnnotationEntity, onClick: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .height(IntrinsicSize.Min)
            .padding(start = 20.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(Color(annotation.colorArgb)),
        )
        Column(
            Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(R.string.viewer_page_description, annotation.pageIndex + 1),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (annotation.text.isNotBlank()) {
                Text(
                    annotation.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (annotation.note.isNotBlank()) {
                Text(
                    annotation.note,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.annotation_edit))
        }
    }
}
