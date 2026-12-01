package com.example.pdf_reader.ui.library

import android.content.Context
import android.content.Intent
import com.example.pdf_reader.data.AppLanguage
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.ui.pages.PageEditorActivity
import com.example.pdf_reader.ui.reader.ReaderActivity
import com.example.pdf_reader.ui.LocalThumbnailStore
import com.example.pdf_reader.ui.library.merge.MergeScreen
import com.example.pdf_reader.ui.library.merge.MergeViewModel
import com.example.pdf_reader.ui.library.merge.suggestedMergeFileName
import com.example.pdf_reader.ui.isDarkTheme
import com.example.pdf_reader.ui.rememberThemeMode
import com.example.pdf_reader.ui.theme.Pdf_ReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LibraryActivity : ComponentActivity() {
    @Inject
    lateinit var thumbnails: ThumbnailStore

    private val viewModel: LibraryViewModel by viewModels()
    private val mergeViewModel: MergeViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val (themeMode, _) = rememberThemeMode()
            Pdf_ReaderTheme(darkTheme = isDarkTheme(themeMode)) {
                CompositionLocalProvider(LocalThumbnailStore provides thumbnails) {
                    val documents by viewModel.documents.collectAsStateWithLifecycle()
                    val query by viewModel.query.collectAsStateWithLifecycle()
                    val isOpening by viewModel.isOpening.collectAsStateWithLifecycle()
                    val removal by viewModel.removal.collectAsStateWithLifecycle()
                    val mergeSession by mergeViewModel.session.collectAsStateWithLifecycle()
                    val mergeDocuments by mergeViewModel.documents.collectAsStateWithLifecycle()

                    val picker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument(),
                    ) { picked ->
                        if (picked == null) return@rememberLauncherForActivityResult
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                picked,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        viewModel.onPicked(picked)
                    }

                    val addForMerge = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument(),
                    ) { picked ->
                        if (picked == null) return@rememberLauncherForActivityResult
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                picked,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        mergeViewModel.addFromFile(picked)
                    }

                    val saveMerge = rememberLauncherForActivityResult(
                        ActivityResultContracts.CreateDocument("application/pdf"),
                    ) { created ->
                        if (created == null) return@rememberLauncherForActivityResult
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                created,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                            )
                        }
                        mergeViewModel.save(created)
                    }

                    LaunchedEffect(viewModel) {
                        viewModel.messages.collect { message ->
                            Toast.makeText(this@LibraryActivity, message.resolve(resources), Toast.LENGTH_SHORT).show()
                        }
                    }
                    LaunchedEffect(viewModel) {
                        viewModel.openEvents.collect { target ->
                            startActivity(ReaderActivity.intent(this@LibraryActivity, target))
                        }
                    }
                    LaunchedEffect(viewModel) {
                        viewModel.editEvents.collect { target ->
                            startActivity(PageEditorActivity.intent(this@LibraryActivity, target.uri, target.displayName))
                        }
                    }
                    LaunchedEffect(mergeViewModel) {
                        mergeViewModel.messages.collect { message ->
                            Toast.makeText(this@LibraryActivity, message.resolve(resources), Toast.LENGTH_SHORT).show()
                        }
                    }

                    val merging = mergeSession
                    if (merging != null) {
                        MergeScreen(
                            documents = mergeDocuments,
                            session = merging,
                            onBack = mergeViewModel::back,
                            onToggle = mergeViewModel::toggle,
                            onAddFile = { addForMerge.launch(arrayOf("application/pdf")) },
                            onContinue = mergeViewModel::continueToOrder,
                            onMoveUp = { mergeViewModel.move(it, -1) },
                            onMoveDown = { mergeViewModel.move(it, 1) },
                            onSave = {
                                saveMerge.launch(suggestedMergeFileName(merging.anchorName))
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                    ) { innerPadding ->
                        LibraryScreen(
                            documents = documents,
                            query = query,
                            isOpening = isOpening,
                            onQueryChange = { viewModel.query.value = it },
                            onOpenPicker = { picker.launch(arrayOf("application/pdf")) },
                            onOpenDocument = viewModel::openExisting,
                            onTogglePin = viewModel::togglePinned,
                            onAddTag = viewModel::addTag,
                            onRemoveTag = viewModel::removeTag,
                            removal = removal,
                            onRequestRemove = viewModel::requestRemove,
                            onConfirmRemove = viewModel::confirmRemove,
                            onDismissRemove = viewModel::dismissRemove,
                            onEditPages = viewModel::editPages,
                            onMergeWith = mergeViewModel::start,
                            language = AppLanguage.get(this@LibraryActivity),
                            onLanguageChange = { AppLanguage.set(this@LibraryActivity, it) },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }
}
