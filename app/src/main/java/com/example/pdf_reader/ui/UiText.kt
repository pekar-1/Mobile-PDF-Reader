package com.example.pdf_reader.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources

// Text from a ViewModel, resolved in the UI so the ViewModel needs no Context.
sealed interface UiText {
    data class Raw(val value: String) : UiText

    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    fun resolve(resources: Resources): String = when (this) {
        is Raw -> value
        is Res -> resources.getString(id, *args.toTypedArray())
    }

    companion object {
        // Exception message if it has one, else the fallback.
        fun of(error: Throwable, @StringRes fallback: Int): UiText =
            error.message?.takeIf { it.isNotBlank() }?.let(::Raw) ?: Res(fallback)
    }
}

@Composable
@ReadOnlyComposable
fun UiText.asString(): String = resolve(LocalResources.current)
