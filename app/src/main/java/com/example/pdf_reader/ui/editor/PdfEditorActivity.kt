package com.example.pdf_reader.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pdf_reader.data.AppLanguage
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.ui.LocalThumbnailStore
import com.example.pdf_reader.ui.isDarkTheme
import com.example.pdf_reader.ui.rememberThemeMode
import com.example.pdf_reader.ui.theme.Pdf_ReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.withCreationCallback
import javax.inject.Inject

@AndroidEntryPoint
class PdfEditorActivity : ComponentActivity() {
    @Inject
    lateinit var thumbnails: ThumbnailStore

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty().ifBlank { "PDF" }
        if (uri == null) {
            finish()
            return
        }
        val model: PdfEditorViewModel by viewModels(
            extrasProducer = {
                defaultViewModelCreationExtras.withCreationCallback<PdfEditorViewModel.Factory> {
                    it.create(uri, displayName)
                }
            },
        )

        enableEdgeToEdge()
        setContent {
            val (themeMode, _) = rememberThemeMode()
            Pdf_ReaderTheme(darkTheme = isDarkTheme(themeMode)) {
                val state by model.state.collectAsStateWithLifecycle()
                val library by model.library.collectAsStateWithLifecycle()
                val appendFile = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { picked ->
                    if (picked == null) return@rememberLauncherForActivityResult
                    runCatching {
                        contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    model.appendFromFile(picked)
                }
                val save = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/pdf"),
                ) { created ->
                    if (created == null) return@rememberLauncherForActivityResult
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            created,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                    }
                    model.save(created)
                }

                LaunchedEffect(model) {
                    model.messages.collect { message ->
                        Toast.makeText(this@PdfEditorActivity, message.resolve(resources), Toast.LENGTH_SHORT).show()
                    }
                }
                LaunchedEffect(model) {
                    model.saved.collect { finish() }
                }

                CompositionLocalProvider(LocalThumbnailStore provides thumbnails) {
                    PdfEditorScreen(
                        displayName = displayName,
                        state = state,
                        onBack = ::finish,
                        onToggle = model::toggle,
                        onRotate = model::rotate,
                        onExtract = model::extract,
                        onDelete = model::deleteSelected,
                        onMove = model::moveSelected,
                        onSave = { save.launch(suggestedEditedFileName(displayName)) },
                        onThumb = model::ensureThumb,
                        library = library,
                        onAppendDocument = model::appendFromLibrary,
                        onAppendFile = { appendFile.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_DISPLAY_NAME = "display_name"

        fun intent(context: Context, uri: Uri, displayName: String): Intent {
            return Intent(context, PdfEditorActivity::class.java).apply {
                data = uri
                putExtra(EXTRA_DISPLAY_NAME, displayName)
            }
        }
    }
}
