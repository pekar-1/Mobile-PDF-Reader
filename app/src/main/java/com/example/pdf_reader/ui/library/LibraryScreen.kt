package com.example.pdf_reader.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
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
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.library.card.DocumentCardMenu
import com.example.pdf_reader.ui.library.dialogs.RemoveDocumentDialog
import com.example.pdf_reader.ui.library.list.DocumentActions
import com.example.pdf_reader.ui.library.list.EmptyLibrary
import com.example.pdf_reader.ui.library.list.LibraryDocumentList
import com.example.pdf_reader.ui.library.list.LibraryHeader
import com.example.pdf_reader.ui.library.list.NoResults
import com.example.pdf_reader.ui.library.list.OpenPdfButton
import com.example.pdf_reader.ui.library.sidebar.LibrarySidebar
import com.example.pdf_reader.ui.library.tags.AddTagDialog
import com.example.pdf_reader.ui.rememberThemeMode
import com.example.pdf_reader.ui.theme.SCRIM_ALPHA
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RELATIVE_TIME_REFRESH_MS = 15_000L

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
    val actions = DocumentActions(
        onOpen = onOpenDocument,
        onLongPress = { cardMenu = it },
        onTogglePin = onTogglePin,
        onAddTag = { tagTarget = it },
        onRemoveTag = onRemoveTag,
    )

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
                    documents.isEmpty() && query.isBlank() -> EmptyLibrary(Modifier.fillMaxSize())
                    documents.isEmpty() -> NoResults(Modifier.fillMaxSize())
                    else -> LibraryDocumentList(
                        pinned = documents.filter { it.document.isPinned },
                        recent = documents.filter { !it.document.isPinned },
                        nowMs = nowMs,
                        isPinnedExpanded = isPinnedExpanded,
                        onTogglePinnedExpanded = { isPinnedExpanded = !isPinnedExpanded },
                        actions = actions,
                        modifier = Modifier.fillMaxSize(),
                    )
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
