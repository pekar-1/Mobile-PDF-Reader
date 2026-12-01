package com.example.pdf_reader.ui.reader.annotations

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pdf_reader.R
import com.example.pdf_reader.data.db.AnnotationEntity

// New annotation (id = 0) or edit of a saved one. Text survives rotation.
@Composable
internal fun NoteDialog(
    annotation: AnnotationEntity,
    onSave: (AnnotationEntity) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var note by rememberSaveable(annotation.id, annotation.createdAt) { mutableStateOf(annotation.note) }
    var color by rememberSaveable(annotation.id, annotation.createdAt) { mutableIntStateOf(annotation.colorArgb) }
    val isNew = annotation.id == 0L
    // A pin without text would be an empty dot.
    val canSave = annotation.isHighlight || note.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (annotation.isHighlight) R.string.annotation_highlight else R.string.annotation_note)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (annotation.text.isNotBlank()) {
                    Text(
                        annotation.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    minLines = 3,
                    placeholder = { Text(stringResource(R.string.annotation_note_hint)) },
                )
                ColorRow(selected = color, onSelect = { color = it })
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(annotation.copy(note = note.trim(), colorArgb = color)) },
                enabled = canSave,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
internal fun ColorRow(selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AnnotationColors.palette.forEachIndexed { i, argb ->
            val description = stringResource(R.string.annotation_color, i + 1)
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (argb == selected) 3.dp else 1.dp,
                        color = if (argb == selected) MaterialTheme.colorScheme.onSurface else Color.Black.copy(alpha = 0.2f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(argb) }
                    .semantics {
                        contentDescription = description
                        this.selected = argb == selected
                    },
            )
        }
    }
}
