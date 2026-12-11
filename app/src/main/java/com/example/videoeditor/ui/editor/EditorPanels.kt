@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.videoeditor.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.ui.common.formatDuration
import com.example.videoeditor.ui.common.formatSpeed

@Composable
fun ClipPanel(state: EditorUiState, vm: EditorViewModel) {
    val clip = state.project.clips.firstOrNull { it.id == state.selectedClipId }
    if (clip == null) {
        Text("Select a clip in the timeline.", Modifier.padding(16.dp))
        return
    }

    // Local slider state; committed to the project only when the user lets go,
    // so the preview player is not rebuilt on every drag frame.
    var range by remember(clip.id, clip.trimStartMs, clip.trimEndMs) {
        mutableStateOf(clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat())
    }
    var speed by remember(clip.id, clip.speed) { mutableFloatStateOf(clip.speed) }

    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::split, modifier = Modifier.weight(1f)) { Text("Split") }
            OutlinedButton(onClick = vm::deleteSelected, modifier = Modifier.weight(1f)) { Text("Delete") }
            OutlinedButton(onClick = { vm.moveSelected(-1) }, modifier = Modifier.weight(1f)) { Text("◀") }
            OutlinedButton(onClick = { vm.moveSelected(1) }, modifier = Modifier.weight(1f)) { Text("▶") }
        }

        Text("Trim: ${formatDuration(range.start.toLong())} – ${formatDuration(range.endInclusive.toLong())}")
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            valueRange = 0f..clip.sourceDurationMs.toFloat(),
            onValueChangeFinished = {
                vm.setTrim(clip.id, range.start.toLong(), range.endInclusive.toLong())
            },
        )

        Text("Speed: ${formatSpeed(speed)}")
        Slider(
            value = speed,
            onValueChange = { speed = it },
            valueRange = TimelineOps.MIN_SPEED..TimelineOps.MAX_SPEED,
            steps = 5, // 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0
            onValueChangeFinished = { vm.setSpeed(clip.id, speed) },
        )
    }
}

@Composable
fun TextPanel(state: EditorUiState, vm: EditorViewModel) {
    var showDialog by remember { mutableStateOf(false) }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { showDialog = true }) { Text("Add text at playhead") }
        if (state.project.texts.isEmpty()) {
            Text("No text yet.")
        }
        state.project.texts.forEach { t ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "“${t.text}”  ${formatDuration(t.startMs)}–${formatDuration(t.endMs)}",
                    Modifier.weight(1f),
                )
                TextButton(onClick = { vm.removeText(t.id) }) { Text("Remove") }
            }
        }
    }
    if (showDialog) {
        AddTextDialog(
            positionMs = state.positionMs,
            totalMs = state.project.totalDurationMs,
            onAdd = vm::addText,
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
fun MusicPanel(state: EditorUiState, vm: EditorViewModel) {
    // Storage Access Framework picker: no storage permission needed for audio files.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.setMusic(it.toString()) }
    }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val music = state.project.music
        if (music == null) {
            Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Choose music") }
        } else {
            Text("♪ ${music.name}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Change") }
                OutlinedButton(onClick = vm::removeMusic) { Text("Remove") }
            }
            Text("Music loops until the video ends.")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Keep original audio", Modifier.weight(1f))
            Switch(checked = state.project.keepOriginalAudio, onCheckedChange = vm::setKeepOriginalAudio)
        }
    }
}
