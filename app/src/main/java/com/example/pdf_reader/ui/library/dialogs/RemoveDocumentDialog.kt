package com.example.pdf_reader.ui.library.dialogs

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.pdf_reader.R
import com.example.pdf_reader.ui.library.RemovalRequest

@Composable
internal fun RemoveDocumentDialog(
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
