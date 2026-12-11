@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.videoeditor.ui.editor

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TextPosition
import com.example.videoeditor.ui.common.formatDuration
import java.util.UUID

private val TextColors = listOf(
    "White" to 0xFFFFFFFF.toInt(),
    "Yellow" to 0xFFFFEB3B.toInt(),
    "Red" to 0xFFFF5252.toInt(),
)

@Composable
fun AddTextDialog(
    positionMs: Long,
    totalMs: Long,
    onAdd: (TextItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val total = maxOf(totalMs, 1000L).toFloat()
    val end0 = minOf(positionMs.toFloat() + 3000f, total)
    val start0 = minOf(positionMs.toFloat(), maxOf(0f, end0 - 1000f))

    var text by remember { mutableStateOf("") }
    var position by remember { mutableStateOf(TextPosition.Bottom) }
    var colorIndex by remember { mutableIntStateOf(0) }
    var range by remember { mutableStateOf(start0..end0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Text") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Position")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextPosition.entries.forEach { p ->
                        FilterChip(selected = p == position, onClick = { position = p }, label = { Text(p.name) })
                    }
                }
                Text("Colour")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextColors.forEachIndexed { i, (label, _) ->
                        FilterChip(selected = i == colorIndex, onClick = { colorIndex = i }, label = { Text(label) })
                    }
                }
                Text("Visible: ${formatDuration(range.start.toLong())} – ${formatDuration(range.endInclusive.toLong())}")
                RangeSlider(value = range, onValueChange = { range = it }, valueRange = 0f..total)
            }
        },
        confirmButton = {
            Button(
                enabled = text.isNotBlank(),
                onClick = {
                    onAdd(
                        TextItem(
                            id = UUID.randomUUID().toString(),
                            text = text.trim(),
                            startMs = range.start.toLong(),
                            endMs = range.endInclusive.toLong(),
                            position = position,
                            colorArgb = TextColors[colorIndex].second,
                        )
                    )
                    onDismiss()
                },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ExportDialog(
    export: ExportState,
    resolution: ExportResolution,
    onResolution: (ExportResolution) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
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
                    Text("Keep the app open until this finishes.")
                }
                ExportState.Saving -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Saving…")
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is ExportState.Done -> Text("Saved to ${export.location}")
                is ExportState.Failed -> Text("Export failed: ${export.message}")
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
                is ExportState.Failed -> TextButton(onClick = onClose) { Text("Close") }
                else -> {}
            }
        },
        dismissButton = {
            when (export) {
                ExportState.Idle -> TextButton(onClick = onClose) { Text("Cancel") }
                is ExportState.Running -> TextButton(onClick = onCancel) { Text("Cancel export") }
                else -> {}
            }
        },
    )
}
