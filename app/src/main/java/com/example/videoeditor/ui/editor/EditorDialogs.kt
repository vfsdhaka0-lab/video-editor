package com.example.videoeditor.ui.editor

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDialog(
    export: ExportState,
    resolution: ExportResolution,
    onResolution: (ExportResolution) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val busy = export is ExportState.Running || export is ExportState.Saving

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Export video") },
        text = {
            when (export) {
                ExportState.Idle -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Resolution")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportResolution.entries.forEach { r ->
                            FilterChip(selected = r == resolution, onClick = { onResolution(r) }, label = { Text(r.label) })
                        }
                    }
                    Text("Saved as MP4 (H.264 + AAC).")
                }
                is ExportState.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exporting… ${(export.progress * 100).toInt()}%")
                    LinearProgressIndicator(progress = { export.progress }, modifier = Modifier.fillMaxWidth())
                    Text("You can leave the app: the export keeps going and you will get a notification when it is done.")
                }
                ExportState.Saving -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Saving…")
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is ExportState.Done -> Text("Saved to ${export.location}")
                is ExportState.Failed -> Column(
                    Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Export failed", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(export.message)
                    Text("Tap Copy and send this to get it fixed.")
                }
            }
        },
        confirmButton = {
            when (export) {
                ExportState.Idle -> Button(onClick = onStart) { Text("Start") }
                is ExportState.Done -> Row {
                    export.savedUri?.let { uri ->
                        TextButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share video"))
                        }) { Text("Share") }
                    }
                    TextButton(onClick = onClose) { Text("Done") }
                }
                is ExportState.Failed -> Row {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(export.message)) }) { Text("Copy") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
                else -> {}
            }
        },
        dismissButton = {
            when (export) {
                ExportState.Idle -> TextButton(onClick = onClose) { Text("Cancel") }
                is ExportState.Running -> Row {
                    TextButton(onClick = onHide) { Text("Hide") }
                    TextButton(onClick = onCancel) { Text("Cancel export") }
                }
                else -> {}
            }
        },
    )
}
