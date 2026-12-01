package com.example.pdf_reader.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.PdfMerger
import com.example.pdf_reader.ui.theme.SCRIM_ALPHA
import com.example.pdf_reader.ui.LocalThumbnailStore
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.data.db.TagEntity
import java.io.File

private val RowShape = RoundedCornerShape(14.dp)

@Composable
fun MergeScreen(
    documents: List<DocumentWithTags>,
    session: MergeSession,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onAddFile: () -> Unit,
    onContinue: () -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !session.isSaving, onBack = onBack)

    val title = stringResource(
        if (session.step == MergeStep.Pick) R.string.merge_title else R.string.merge_order_title,
    )
    val hint = stringResource(
        if (session.step == MergeStep.Pick) R.string.merge_pick_hint else R.string.merge_order_hint,
    )

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, enabled = !session.isSaving) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.reader_back),
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            when (session.step) {
                MergeStep.Pick -> PickList(
                    documents = documents,
                    session = session,
                    onToggle = onToggle,
                    modifier = Modifier.weight(1f),
                )

                MergeStep.Order -> OrderList(
                    documents = documents,
                    session = session,
                    onMoveUp = onMoveUp,
                    onMoveDown = onMoveDown,
                    modifier = Modifier.weight(1f),
                )
            }
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (session.step == MergeStep.Pick) {
                        OutlinedButton(
                            onClick = onAddFile,
                            enabled = !session.isSaving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.merge_add_file))
                        }
                        Button(
                            onClick = onContinue,
                            enabled = session.selected.size >= PdfMerger.MIN_SOURCES && !session.isSaving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.merge_combine, session.selected.size))
                        }
                    } else {
                        Button(
                            onClick = onSave,
                            enabled = session.order.size >= PdfMerger.MIN_SOURCES && !session.isSaving,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.merge_save_copy))
                        }
                    }
                }
            }
        }

        if (session.isSaving) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = SCRIM_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun PickList(
    documents: List<DocumentWithTags>,
    session: MergeSession,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pinned = documents.filter { it.document.isPinned }
    val recent = documents.filter { !it.document.isPinned }
    val known = documents.map { it.document.hash }.toSet()
    val anchorMissing = session.anchorKey !in known
    val nowMs = remember { System.currentTimeMillis() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (anchorMissing) {
            item(key = "anchor") {
                MergeLibraryCard(
                    name = session.anchorName,
                    openedAt = null,
                    pageCount = 0,
                    tags = emptyList(),
                    thumbKey = null,
                    thumbVersion = null,
                    selected = true,
                    isLocked = true,
                    nowMs = nowMs,
                    onClick = {},
                )
            }
        }
        if (pinned.isNotEmpty()) {
            item(key = "pinned-header") { SectionLabel(stringResource(R.string.library_pinned)) }
            items(pinned, key = { it.document.hash }) { item ->
                LibraryMergeCard(item, session, nowMs, onToggle)
            }
        }
        if (recent.isNotEmpty()) {
            item(key = "recent-header") { SectionLabel(stringResource(R.string.library_recent)) }
            items(recent, key = { it.document.hash }) { item ->
                LibraryMergeCard(item, session, nowMs, onToggle)
            }
        }
        if (session.extras.isNotEmpty()) {
            item(key = "extras-header") { SectionLabel(stringResource(R.string.merge_extras)) }
            items(session.extras, key = { it.key }) { extra ->
                MergeLibraryCard(
                    name = extra.displayName,
                    openedAt = null,
                    pageCount = 0,
                    tags = emptyList(),
                    thumbKey = null,
                    thumbVersion = null,
                    selected = extra.key in session.selected,
                    isLocked = false,
                    nowMs = nowMs,
                    onClick = { onToggle(extra.key) },
                )
            }
        }
    }
}

@Composable
private fun LibraryMergeCard(
    item: DocumentWithTags,
    session: MergeSession,
    nowMs: Long,
    onToggle: (String) -> Unit,
) {
    val doc = item.document
    MergeLibraryCard(
        name = doc.displayName,
        openedAt = doc.lastOpenedAt,
        pageCount = doc.pageCount,
        tags = item.tags.sortedBy { it.name.lowercase() },
        thumbKey = doc.hash,
        thumbVersion = doc.thumbnailUpdatedAt,
        selected = doc.hash in session.selected,
        isLocked = doc.hash == session.anchorKey,
        nowMs = nowMs,
        onClick = { onToggle(doc.hash) },
    )
}

@Composable
private fun OrderList(
    documents: List<DocumentWithTags>,
    session: MergeSession,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val docsByHash = documents.associateBy { it.document.hash }
    val extrasByKey = session.extras.associateBy { it.key }
    val nowMs = remember { System.currentTimeMillis() }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(session.order, key = { it }) { key ->
            val index = session.order.indexOf(key)
            val doc = docsByHash[key]
            val arrows: @Composable () -> Unit = {
                IconButton(
                    onClick = { onMoveUp(key) },
                    enabled = index > 0 && !session.isSaving,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.merge_move_up),
                    )
                }
                IconButton(
                    onClick = { onMoveDown(key) },
                    enabled = index < session.order.lastIndex && !session.isSaving,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.merge_move_down),
                    )
                }
            }
            if (doc != null) {
                MergeLibraryCard(
                    name = doc.document.displayName,
                    openedAt = doc.document.lastOpenedAt,
                    pageCount = doc.document.pageCount,
                    tags = doc.tags.sortedBy { it.name.lowercase() },
                    thumbKey = doc.document.hash,
                    thumbVersion = doc.document.thumbnailUpdatedAt,
                    selected = false,
                    isLocked = true,
                    nowMs = nowMs,
                    onClick = {},
                    trailing = arrows,
                )
            } else {
                MergeLibraryCard(
                    name = extrasByKey[key]?.displayName ?: session.anchorName,
                    openedAt = null,
                    pageCount = 0,
                    tags = emptyList(),
                    thumbKey = null,
                    thumbVersion = null,
                    selected = false,
                    isLocked = true,
                    nowMs = nowMs,
                    onClick = {},
                    trailing = arrows,
                )
            }
        }
    }
}

@Composable
private fun MergeLibraryCard(
    name: String,
    openedAt: Long?,
    pageCount: Int,
    tags: List<TagEntity>,
    thumbKey: String?,
    thumbVersion: Long?,
    selected: Boolean,
    isLocked: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val thumbnails = LocalThumbnailStore.current
    val thumbFile = remember(thumbKey) {
        if (thumbKey != null) thumbnails.file(thumbKey)
        else File(context.cacheDir, "merge-no-thumb")
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }
    val fill = if (selected) {
        lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primary, 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RowShape,
        color = fill,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = !isLocked, onClick = onClick),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                DocumentThumb(
                    file = thumbFile,
                    version = thumbVersion,
                    displayName = name,
                )
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = if (selected && trailing == null) 28.dp else 0.dp),
                        )
                        if (trailing != null) trailing()
                    }
                    if (openedAt != null) {
                        Text(
                            "${relativeOpenedAt(resources, openedAt, nowMs)}  ·  ${
                                pageCountLabel(
                                    resources,
                                    pageCount
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            tags.forEach { tag -> TagChip(tag = tag) }
                        }
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(borderColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}
