package com.example.pdf_reader.ui.library.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.library.card.DocumentCard

private const val COLLAPSE_MILLIS = 120
private val CollapseSpec = tween<Float>(durationMillis = COLLAPSE_MILLIS)
private val CollapseSizeSpec = tween<IntSize>(durationMillis = COLLAPSE_MILLIS)

// Card callbacks, shared by pinned and recent rows.
internal class DocumentActions(
    val onOpen: (DocumentWithTags) -> Unit,
    val onLongPress: (DocumentWithTags) -> Unit,
    val onTogglePin: (String, Boolean) -> Unit,
    val onAddTag: (String) -> Unit,
    val onRemoveTag: (String, String) -> Unit,
)

@Composable
internal fun LibraryDocumentList(
    pinned: List<DocumentWithTags>,
    recent: List<DocumentWithTags>,
    nowMs: Long,
    isPinnedExpanded: Boolean,
    onTogglePinnedExpanded: () -> Unit,
    actions: DocumentActions,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (pinned.isNotEmpty()) {
            item(key = "pinned-block") {
                Column {
                    SectionHeader(
                        title = stringResource(R.string.library_pinned),
                        isExpanded = isPinnedExpanded,
                        onToggle = onTogglePinnedExpanded,
                    )
                    AnimatedVisibility(
                        visible = isPinnedExpanded,
                        enter = expandVertically(CollapseSizeSpec) + fadeIn(CollapseSpec),
                        exit = shrinkVertically(CollapseSizeSpec) + fadeOut(CollapseSpec),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            pinned.forEach { LibraryCard(it, nowMs, actions) }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item(key = "recent-header") {
                if (pinned.isNotEmpty()) Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.library_recent))
            }
            items(recent, key = { it.document.hash }) { LibraryCard(it, nowMs, actions) }
        }
    }
}

@Composable
private fun LibraryCard(item: DocumentWithTags, nowMs: Long, actions: DocumentActions) {
    val hash = item.document.hash
    DocumentCard(
        item = item,
        nowMs = nowMs,
        onOpen = { actions.onOpen(item) },
        onLongPress = { actions.onLongPress(item) },
        onTogglePin = { actions.onTogglePin(hash, !item.document.isPinned) },
        onAddTag = { actions.onAddTag(hash) },
        onRemoveTag = { actions.onRemoveTag(hash, it) },
    )
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun SectionHeader(title: String, isExpanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(if (isExpanded) R.string.library_collapse else R.string.library_expand),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
