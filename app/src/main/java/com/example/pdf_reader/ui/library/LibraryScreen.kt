package com.example.pdf_reader.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.ui.theme.SCRIM_ALPHA
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.rememberThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RELATIVE_TIME_REFRESH_MS = 15_000L
private const val COLLAPSE_MILLIS = 120
private val CollapseSpec = tween<Float>(durationMillis = COLLAPSE_MILLIS)
private val CollapseSizeSpec = tween<IntSize>(durationMillis = COLLAPSE_MILLIS)

@Composable
fun LibraryScreen(
    documents: List<DocumentWithTags>,
    query: String,
    isOpening: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenPicker: () -> Unit,
    onOpenDocument: (DocumentWithTags) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onAddTag: (String, String, Int) -> Unit,
    onRemoveTag: (String, String) -> Unit,
    removal: RemovalRequest?,
    onRequestRemove: (DocumentWithTags) -> Unit,
    onConfirmRemove: () -> Unit,
    onDismissRemove: () -> Unit,
    onEditPages: (DocumentWithTags) -> Unit,
    onMergeWith: (DocumentWithTags) -> Unit,
    language: String,
    onLanguageChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isPinnedExpanded by rememberSaveable { mutableStateOf(true) }
    var tagTarget by remember { mutableStateOf<String?>(null) }
    var cardMenu by remember { mutableStateOf<DocumentWithTags?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val (themeMode, setThemeMode) = rememberThemeMode()

    LaunchedEffect(Unit) {
        while (true) {
            delay(RELATIVE_TIME_REFRESH_MS)
            nowMs = System.currentTimeMillis()
        }
    }

    val isSearching = isSearchOpen || query.isNotEmpty()
    val pinned = documents.filter { it.document.isPinned }
    val recent = documents.filter { !it.document.isPinned }
    val emptyLibrary = documents.isEmpty() && query.isBlank()
    val noHits = documents.isEmpty() && query.isNotBlank()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            LibrarySidebar(
                language = language,
                onLanguageChange = onLanguageChange,
                themeMode = themeMode,
                onThemeModeChange = setThemeMode,
            )
        },
        modifier = modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                LibraryHeader(
                    query = query,
                    isSearchOpen = isSearching,
                    onQueryChange = onQueryChange,
                    onOpenSearch = { isSearchOpen = true },
                    onCloseSearch = {
                        isSearchOpen = false
                        onQueryChange("")
                    },
                    onOpenSidebar = { scope.launch { drawerState.open() } },
                )

                when {
                    emptyLibrary -> EmptyLibrary(Modifier.fillMaxSize())
                    noHits -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.library_no_results),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (pinned.isNotEmpty()) {
                            item(key = "pinned-block") {
                                Column {
                                    SectionHeader(
                                        title = stringResource(R.string.library_pinned),
                                        isExpanded = isPinnedExpanded,
                                        onToggle = { isPinnedExpanded = !isPinnedExpanded },
                                    )
                                    AnimatedVisibility(
                                        visible = isPinnedExpanded,
                                        enter = expandVertically(CollapseSizeSpec) + fadeIn(
                                            CollapseSpec
                                        ),
                                        exit = shrinkVertically(CollapseSizeSpec) + fadeOut(
                                            CollapseSpec
                                        ),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            pinned.forEach { item ->
                                                DocumentCard(
                                                    item = item,
                                                    nowMs = nowMs,
                                                    onOpen = { onOpenDocument(item) },
                                                    onLongPress = { cardMenu = item },
                                                    onTogglePin = {
                                                        onTogglePin(
                                                            item.document.hash,
                                                            !item.document.isPinned
                                                        )
                                                    },
                                                    onAddTag = { tagTarget = item.document.hash },
                                                    onRemoveTag = {
                                                        onRemoveTag(item.document.hash, it)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (recent.isNotEmpty()) {
                            item(key = "recent-header") {
                                if (pinned.isNotEmpty()) Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.library_recent),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        start = 4.dp, bottom = 2.dp, top = 4.dp
                                    ),
                                )
                            }
                            items(recent, key = { it.document.hash }) { item ->
                                DocumentCard(
                                    item = item,
                                    nowMs = nowMs,
                                    onOpen = { onOpenDocument(item) },
                                    onLongPress = { cardMenu = item },
                                    onTogglePin = {
                                        onTogglePin(item.document.hash, !item.document.isPinned)
                                    },
                                    onAddTag = { tagTarget = item.document.hash },
                                    onRemoveTag = { onRemoveTag(item.document.hash, it) },
                                )
                            }
                        }
                    }
                }
            }

            OpenPdfButton(
                onClick = onOpenPicker,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 16.dp),
            )

            if (isOpening) {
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

    val hashForTag = tagTarget
    if (hashForTag != null) {
        AddTagDialog(
            onDismiss = { tagTarget = null },
            onConfirm = { value, color ->
                onAddTag(hashForTag, value, color)
                tagTarget = null
            },
        )
    }

    val menuItem = cardMenu
    if (menuItem != null) {
        DocumentCardMenu(
            item = menuItem,
            onDismiss = { cardMenu = null },
            onRemove = {
                cardMenu = null
                onRequestRemove(menuItem)
            },
            onEditPages = {
                cardMenu = null
                onEditPages(menuItem)
            },
            onMergeWith = {
                cardMenu = null
                onMergeWith(menuItem)
            },
        )
    }

    if (removal != null) {
        RemoveDocumentDialog(
            request = removal,
            onConfirm = onConfirmRemove,
            onDismiss = onDismissRemove,
        )
    }
}

@Composable
private fun RemoveDocumentDialog(
    request: RemovalRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_remove_title)) },
        text = {
            Text(
                stringResource(
                    if (!request.isAvailable) R.string.library_file_unavailable else R.string.library_remove_body,
                    request.displayName,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_remove)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun LibraryHeader(
    query: String,
    isSearchOpen: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSidebar: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
    ) {
        if (isSearchOpen) {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
                placeholder = { Text(stringResource(R.string.library_search_placeholder)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                shape = RoundedCornerShape(12.dp),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSidebar) {
                    Icon(
                        Icons.Outlined.Menu, contentDescription = stringResource(R.string.menu_open)
                    )
                }
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Outlined.Search, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun OpenPdfButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(R.string.library_open_pdf),
        )
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.library_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
