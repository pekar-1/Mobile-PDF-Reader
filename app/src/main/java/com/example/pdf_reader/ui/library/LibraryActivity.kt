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
import com.example.pdf_reader.ui.editor.PdfEditorActivity
import com.example.pdf_reader.ui.reader.ReaderActivity
import com.example.pdf_reader.ui.LocalThumbnailStore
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
                            startActivity(PdfEditorActivity.intent(this@LibraryActivity, target.uri, target.displayName))
                        }
                    }

                    Scaffold(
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
