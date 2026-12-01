package com.example.pdf_reader.ui.reader

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.pdf_reader.R
import com.example.pdf_reader.data.ExportFormat
import com.example.pdf_reader.ui.pdf.PdfViewer
import com.example.pdf_reader.ui.pdf.ReadingMode
import com.example.pdf_reader.ui.pdf.search.PdfSearchBar
import com.example.pdf_reader.ui.pdf.selection.rememberSelectionState
import com.example.pdf_reader.data.AppSettings
import com.example.pdf_reader.ui.isDarkTheme
import com.example.pdf_reader.ui.reader.annotations.AnnotationColors
import com.example.pdf_reader.ui.reader.annotations.AnnotationsSheet
import com.example.pdf_reader.ui.reader.annotations.HighlightBar
import com.example.pdf_reader.ui.reader.annotations.NoteDialog
import com.example.pdf_reader.ui.reader.annotations.PlaceNoteBar
import com.example.pdf_reader.ui.reader.annotations.annotationOverlay
import com.example.pdf_reader.ui.reader.annotations.hitTest
import com.example.pdf_reader.ui.reader.toc.TocSheet
import com.example.pdf_reader.ui.rememberThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun ReaderScreen(
    viewModel: ReaderViewModel,
    displayName: String,
    onBack: () -> Unit,
    onEditPages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val pageIndex by viewModel.pageIndex.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.saveProgress() }
    val open = state as? ReaderState.Open
    val manager = open?.manager
    val search = open?.search
    // Here, not inside PdfViewer, so the highlight bar can read it.
    val selection = manager?.let { rememberSelectionState(it) }
    val annotations by viewModel.annotations.collectAsState()
    val editing by viewModel.editing.collectAsState()
    val annotationOverlays = remember(annotations) { listOf(annotationOverlay(annotations)) }
    var isAnnotationsOpen by rememberSaveable { mutableStateOf(false) }
    var isPlacingNote by rememberSaveable { mutableStateOf(false) }
    var isTocOpen by rememberSaveable { mutableStateOf(false) }
    var jumpTarget by remember { mutableStateOf<JumpTarget?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it.resolve(resources), Toast.LENGTH_SHORT).show() }
    }
    // One launcher per format: the "save as" screen takes its file type up front.
    val exportLaunchers = ExportFormat.entries.associateWith { format ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mimeType)) { created ->
            if (created != null) viewModel.exportAnnotations(created, format, displayName)
        }
    }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var readingMode by rememberSaveable { mutableStateOf(ReadingMode.Vertical) }
    var isChromeVisible by rememberSaveable { mutableStateOf(true) }
    val (themeMode, setThemeMode) = rememberThemeMode()
    val isNightMode = isDarkTheme(themeMode)
    val density = LocalDensity.current
    var chromeHeightPx by remember { mutableIntStateOf(0) }
    val pageCount = manager?.pageCount?.collectAsState()?.value ?: 0
    val isChromeShown = isChromeVisible || isSearchOpen
    val topInset = with(density) { chromeHeightPx.toDp() }

    fun showChrome() {
        isChromeVisible = true
    }

    fun toggleChrome() {
        if (isSearchOpen) return
        isChromeVisible = !isChromeVisible
    }

    // Placing a new note, or opening the note under the finger.
    val onPageTap: (Int, Float, Float) -> Boolean = { page, nx, ny ->
        if (isPlacingNote) {
            isPlacingNote = false
            viewModel.edit(viewModel.noteDraft(page, nx, ny, AnnotationColors.default))
            true
        } else {
            val size = manager?.pageSizes?.value?.getOrNull(page)
            val aspect = size?.let { (it.height / it.width).toFloat() } ?: 1f
            val hit = annotations.hitTest(page, nx, ny, aspect)
            hit?.let(viewModel::edit)
            hit != null
        }
    }

    fun highlightSelection(colorArgb: Int, withNote: Boolean) {
        val current = selection ?: return
        val start = current.start ?: return
        val end = current.end ?: return
        val rects = current.rectsByPage
        scope.launch {
            val text = try {
                current.text()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch // Document closed meanwhile.
            }
            val draft = viewModel.highlightDraft(start, end, rects, text, colorArgb) ?: return@launch
            if (withNote) viewModel.edit(draft) else viewModel.saveAnnotation(draft)
            current.clear()
        }
    }

    // y = 0..1 down the page.
    fun jumpTo(pageIndex: Int, y: Float) {
        isAnnotationsOpen = false
        isTocOpen = false
        if (readingMode == ReadingMode.SinglePage) viewModel.onPageChanged(pageIndex)
        else jumpTarget = JumpTarget(pageIndex, y)
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val current = state) {
            ReaderState.Loading -> CircularProgressIndicator()
            is ReaderState.Failed -> Text(
                text = stringResource(R.string.reader_cannot_open, current.error.message.orEmpty()),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp),
            )
            is ReaderState.Open -> {
                val goToPage = viewModel::onPageChanged

                if (readingMode == ReadingMode.SinglePage) {
                    PdfViewer(
                        current.manager,
                        Modifier.fillMaxSize(),
                        mode = readingMode,
                        pageIndex = pageIndex,
                        onPageIndexChange = goToPage,
                        search = search,
                        selection = selection,
                        overlays = annotationOverlays,
                        onTap = { toggleChrome() },
                        onPageTap = onPageTap,
                        topInset = topInset,
                        isNightMode = isNightMode,
                    )
                } else {
                    val start = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                    key(readingMode) {
                        val listState = rememberLazyListState(
                            initialFirstVisibleItemIndex = start,
                        )
                        LaunchedEffect(listState) {
                            snapshotFlow { listState.isScrollInProgress }
                                .distinctUntilChanged()
                                .collect { isScrolling ->
                                    if (isScrolling && !isSearchOpen) isChromeVisible = false
                                }
                        }
                        PdfViewer(
                            current.manager,
                            Modifier.fillMaxSize(),
                            mode = readingMode,
                            state = listState,
                            pageIndex = pageIndex,
                            onPageIndexChange = goToPage,
                            search = search,
                            selection = selection,
                            overlays = annotationOverlays,
                            onTap = { toggleChrome() },
                            onPageTap = onPageTap,
                            topInset = topInset,
                            isNightMode = isNightMode,
                        )
                        LaunchedEffect(listState, jumpTarget) {
                            val target = jumpTarget ?: return@LaunchedEffect
                            listState.scrollToPagePoint(target.pageIndex, target.y)
                            jumpTarget = null
                        }
                        LaunchedEffect(listState) {
                            snapshotFlow { listState.layoutInfo.viewportEndOffset > 0 }
                                .first { it }
                            if (listState.firstVisibleItemIndex != start) {
                                listState.scrollToItem(start)
                            }
                            goToPage(start)
                            snapshotFlow { listState.firstVisibleItemIndex }
                                .distinctUntilChanged()
                                .collect { goToPage(it) }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isChromeShown,
            enter = fadeIn(tween(CHROME_ENTER_MILLIS)) + slideInVertically(tween(CHROME_ENTER_MILLIS)) { -it / 3 },
            exit = fadeOut(tween(CHROME_EXIT_MILLIS)) + slideOutVertically(tween(CHROME_EXIT_MILLIS)) { -it / 3 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { chromeHeightPx = it.height },
                ) {
                    ReaderTopBar(
                        displayName = displayName,
                        pageIndex = pageIndex,
                        pageCount = pageCount,
                        mode = readingMode,
                        onModeChange = {
                            readingMode = it
                            showChrome()
                        },
                        isSearchOpen = isSearchOpen,
                        onToggleSearch = {
                            isSearchOpen = !isSearchOpen
                            if (isSearchOpen) showChrome()
                        },
                        isNightMode = isNightMode,
                        onNightModeChange = { wantDark ->
                            setThemeMode(if (wantDark) AppSettings.THEME_DARK else AppSettings.THEME_LIGHT)
                        },
                        onOpenAnnotations = { isAnnotationsOpen = true },
                        onOpenToc = { isTocOpen = true },
                        onEditPages = onEditPages,
                        onBack = onBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding(),
                    )
                }
                if (search != null && isSearchOpen) {
                    PdfSearchBar(
                        search = search,
                        onClose = {
                            search.clear()
                            isSearchOpen = false
                        },
                    )
                }
            }
        }

        if (isPlacingNote) {
            PlaceNoteBar(onCancel = { isPlacingNote = false }, modifier = Modifier.align(Alignment.BottomCenter))
        } else if (selection != null && selection.hasSelection && !selection.isDragging) {
            HighlightBar(
                onHighlight = { highlightSelection(it, withNote = false) },
                onNote = { highlightSelection(AnnotationColors.default, withNote = true) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (isAnnotationsOpen) {
        AnnotationsSheet(
            annotations = annotations,
            onJump = { jumpTo(it.pageIndex, it.y) },
            onEdit = viewModel::edit,
            onAddNote = {
                isAnnotationsOpen = false
                selection?.clear()
                isPlacingNote = true
            },
            onExport = { format ->
                val base = displayName.removeSuffix(".pdf").removeSuffix(".PDF")
                exportLaunchers.getValue(format).launch("$base - notes.${format.extension}")
            },
            onDismiss = { isAnnotationsOpen = false },
        )
    }
    if (isTocOpen && manager != null) {
        TocSheet(manager = manager, onJump = { jumpTo(it, 0f) }, onDismiss = { isTocOpen = false })
    }
    editing?.let { annotation ->
        NoteDialog(
            annotation = annotation,
            onSave = viewModel::saveAnnotation,
            onDelete = { viewModel.deleteAnnotation(annotation) },
            onDismiss = { viewModel.edit(null) },
        )
    }
}

private data class JumpTarget(val pageIndex: Int, val y: Float)

// Two steps: the page height is known only once the page is laid out.
private suspend fun LazyListState.scrollToPagePoint(pageIndex: Int, y: Float) {
    scrollToItem(pageIndex)
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == pageIndex } ?: return
    val offset = (y * item.size - layoutInfo.viewportSize.height * JUMP_FOCUS).toInt()
    if (offset > 0) scrollToItem(pageIndex, offset)
}

// Jump target lands this far down the screen, not under the top bar.
private const val JUMP_FOCUS = 0.3f

private const val CHROME_ENTER_MILLIS = 90
private const val CHROME_EXIT_MILLIS = 70
