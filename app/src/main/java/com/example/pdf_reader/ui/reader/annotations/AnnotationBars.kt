package com.example.pdf_reader.ui.reader.annotations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R

// Shown while text is selected. The system Copy menu cannot take extra items.
@Composable
internal fun HighlightBar(
    onHighlight: (colorArgb: Int) -> Unit,
    onNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingBar(modifier) {
        ColorRow(selected = null, onSelect = onHighlight)
        TextButton(onClick = onNote) {
            Icon(Icons.Outlined.EditNote, contentDescription = null)
            Text(stringResource(R.string.annotation_note), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
internal fun PlaceNoteBar(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    FloatingBar(modifier) {
        Text(stringResource(R.string.annotations_place_hint), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
    }
}

@Composable
private fun FloatingBar(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.navigationBarsPadding().padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}
