package com.example.pdf_reader.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.theme.SCRIM_ALPHA
import com.example.pdf_reader.ui.asString

private val CellShape = RoundedCornerShape(12.dp)

@Composable
fun PdfEditorScreen(
    displayName: String,
    state: PdfEditorUi,
    onBack: () -> Unit,
    onToggle: (Int) -> Unit,
    onRotate: () -> Unit,
    onExtract: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onSave: () -> Unit,
    library: List<DocumentWithTags>,
    onAppendDocument: (DocumentWithTags) -> Unit,
    onAppendFile: () -> Unit,
    onThumb: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDiscardAsked by remember { mutableStateOf(false) }
    var isAppendOpen by remember { mutableStateOf(false) }
    val requestBack = { if (state.isDirty) isDiscardAsked = true else onBack() }
    BackHandler(enabled = !state.isBusy, onBack = requestBack)
    val failed = state.failed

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
                IconButton(onClick = requestBack, enabled = !state.isBusy) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.reader_back),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.editor_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (failed == null) {
                Text(
                    stringResource(R.string.pages_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    failed != null -> Text(
                        failed.asString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        textAlign = TextAlign.Center,
                    )

                    !state.isReady -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                    else -> PageGrid(
                        pageCount = state.pageCount,
                        selected = state.selected,
                        thumbs = state.thumbs,
                        generation = state.generation,
                        enabled = !state.isBusy,
                        onToggle = onToggle,
                        onThumb = onThumb,
                    )
                }
            }
            if (failed == null && state.isReady) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val hasSelection = !state.isBusy && state.selected.isNotEmpty()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onRotate,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f),
                            ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.RotateRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                stringResource(R.string.pages_rotate),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                            }
                            OutlinedButton(
                                onClick = onExtract,
                                enabled = hasSelection,
                                modifier = Modifier.weight(1f),
                            ) {
                            Icon(
                                Icons.Outlined.ContentCut,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                stringResource(R.string.pages_extract, state.selected.size),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onMove(-1) }, enabled = hasSelection) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.pages_move_back),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            OutlinedButton(
                                onClick = onDelete,
                                enabled = hasSelection && state.selected.size < state.pageCount,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    stringResource(R.string.pages_delete, state.selected.size),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            OutlinedButton(onClick = { onMove(1) }, enabled = hasSelection) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = stringResource(R.string.pages_move_forward),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { isAppendOpen = true },
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.pages_append), modifier = Modifier.padding(start = 8.dp))
                            }
                            Button(
                                onClick = onSave,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.pages_save_copy))
                            }
                        }
                    }
                }
            }
        }

        if (state.isBusy) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = SCRIM_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        if (isAppendOpen) {
            AppendSheet(
                library = library,
                appended = state.appended,
                onPickDocument = {
                    isAppendOpen = false
                    onAppendDocument(it)
                },
                onPickFile = {
                    isAppendOpen = false
                    onAppendFile()
                },
                onDismiss = { isAppendOpen = false },
            )
        }

        if (isDiscardAsked) {
            AlertDialog(
                onDismissRequest = { isDiscardAsked = false },
                title = { Text(stringResource(R.string.pages_discard_title)) },
                text = { Text(stringResource(R.string.pages_discard_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        isDiscardAsked = false
                        onBack()
                    }) { Text(stringResource(R.string.pages_discard)) }
                },
                dismissButton = {
                    TextButton(onClick = { isDiscardAsked = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }
    }
}

@Composable
private fun PageGrid(
    pageCount: Int,
    selected: Set<Int>,
    thumbs: Map<Int, ImageBitmap>,
    generation: Int,
    enabled: Boolean,
    onToggle: (Int) -> Unit,
    onThumb: (Int) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(count = pageCount, key = { index -> "$generation-$index" }) { index ->
            LaunchedEffect(generation, index, enabled) {
                if (enabled) onThumb(index)
            }
            PageCell(
                pageNumber = index + 1,
                image = thumbs[index],
                selected = index in selected,
                enabled = enabled,
                onClick = { onToggle(index) },
            )
        }
    }
}

@Composable
private fun PageCell(
    pageNumber: Int,
    image: ImageBitmap?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val border = if (selected) {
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
        shape = CellShape,
        color = fill,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(
            Modifier.clickable(enabled = enabled, onClick = onClick),
        ) {
            Column(
                Modifier.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    if (image != null) {
                        Image(
                            image,
                            contentDescription = stringResource(R.string.viewer_page_description, pageNumber),
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(vertical = 36.dp)
                                .size(22.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
                Text(
                    "$pageNumber",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(border),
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
