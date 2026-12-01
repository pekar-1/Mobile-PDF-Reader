package com.example.pdf_reader.ui.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.example.pdf_reader.data.AppLanguage
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.ui.isDarkTheme
import com.example.pdf_reader.ui.library.OpenDocument
import com.example.pdf_reader.ui.pages.PageEditorActivity
import com.example.pdf_reader.ui.rememberThemeMode
import com.example.pdf_reader.ui.theme.Pdf_ReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.withCreationCallback
import javax.inject.Inject

@AndroidEntryPoint
class ReaderActivity : ComponentActivity() {
    @Inject
    lateinit var repository: LibraryRepository

    private var documentHash: String? = null

    internal var viewModel: ReaderViewModel? = null
        private set

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        val hash = intent.getStringExtra(EXTRA_HASH)
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty()
        if (uri == null || hash.isNullOrBlank()) {
            finish()
            return
        }
        documentHash = hash
        val model: ReaderViewModel by viewModels(
            extrasProducer = {
                defaultViewModelCreationExtras.withCreationCallback<ReaderViewModel.Factory> {
                    it.create(uri, hash)
                }
            },
        )
        viewModel = model

        enableEdgeToEdge()
        setContent {
            val (themeMode, _) = rememberThemeMode()
            Pdf_ReaderTheme(darkTheme = isDarkTheme(themeMode)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ReaderScreen(
                        viewModel = model,
                        displayName = displayName.ifBlank { "PDF" },
                        onBack = ::finish,
                        onEditPages = {
                            startActivity(
                                PageEditorActivity.intent(
                                    this@ReaderActivity,
                                    uri,
                                    displayName.ifBlank { "PDF" },
                                ),
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding(),
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        val hash = documentHash ?: return
        val model = viewModel ?: return
        if (model.state.value is ReaderState.Open) repository.saveLastPageAsync(hash, model.pageIndex.value)
    }

    companion object {
        const val EXTRA_HASH = "document_hash"
        const val EXTRA_DISPLAY_NAME = "display_name"

        fun intent(context: Context, target: OpenDocument): Intent {
            return Intent(context, ReaderActivity::class.java).apply {
                data = target.uri
                putExtra(EXTRA_HASH, target.hash)
                putExtra(EXTRA_DISPLAY_NAME, target.displayName)
            }
        }
    }
}
