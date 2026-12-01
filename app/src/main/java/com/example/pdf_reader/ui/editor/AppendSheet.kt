package com.example.pdf_reader.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.LocalThumbnailStore
import com.example.pdf_reader.ui.library.card.DocumentThumb
import com.example.pdf_reader.ui.library.card.pageCountLabel
import com.example.pdf_reader.ui.library.list.SectionLabel

// Picks another PDF to append: from the library or from a file.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppendSheet(
    library: List<DocumentWithTags>,
    appended: Set<String>,
    onPickDocument: (DocumentWithTags) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item(key = "title") {
                Text(
                    stringResource(R.string.pages_append),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            item(key = "file") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickFile)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.pages_append_file), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (library.isNotEmpty()) {
                item(key = "library-header") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        SectionLabel(stringResource(R.string.pages_append_library))
                    }
                }
            }
            items(library, key = { it.document.hash }) { item ->
                AppendRow(item, isAppended = item.document.uri in appended, onClick = { onPickDocument(item) })
            }
        }
    }
}

@Composable
private fun AppendRow(item: DocumentWithTags, isAppended: Boolean, onClick: () -> Unit) {
    val doc = item.document
    val thumbnails = LocalThumbnailStore.current
    val thumbFile = remember(doc.hash) { thumbnails.file(doc.hash) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DocumentThumb(thumbFile, doc.thumbnailUpdatedAt, doc.displayName)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(
                doc.displayName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pageCountLabel(LocalResources.current, doc.pageCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isAppended) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.pages_appended),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
