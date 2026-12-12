@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.videoeditor.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.model.AspectOption
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.ui.common.formatSpeed
import kotlin.math.roundToInt

// ---- bottom toolbar -------------------------------------------------------------------------

@Composable
fun ToolBar(state: EditorUiState, vm: EditorViewModel) {
    val hasClip = state.selectedClipId != null
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        ToolButton(Icons.Filled.ContentCut, "Split", hasClip, vm::split)
        ToolButton(Icons.Filled.Speed, "Speed", hasClip) { vm.openPanel(EditorPanel.Speed) }
        ToolButton(Icons.Filled.VolumeUp, "Volume", hasClip) { vm.openPanel(EditorPanel.Volume) }
        ToolButton(Icons.Filled.ContentCopy, "Duplicate", hasClip, vm::duplicateSelected)
        ToolButton(Icons.Filled.Delete, "Delete", hasClip, vm::deleteSelected)
        ToolButton(Icons.Filled.ChevronLeft, "Move left", hasClip) { vm.moveSelected(-1) }
        ToolButton(Icons.Filled.ChevronRight, "Move right", hasClip) { vm.moveSelected(1) }
        Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(40.dp).align(Alignment.CenterVertically).background(Color(0xFF3A3A3F)))
        ToolButton(Icons.Filled.MusicNote, "Audio") { vm.openPanel(EditorPanel.Audio) }
        ToolButton(Icons.Filled.TextFields, "Text", onClick = vm::addText)
        ToolButton(Icons.Filled.AutoAwesome, "Filters") { vm.openPanel(EditorPanel.Filter) }
        ToolButton(Icons.Filled.Tune, "Adjust") { vm.openPanel(EditorPanel.Adjust) }
        ToolButton(Icons.Filled.AspectRatio, "Ratio") { vm.openPanel(EditorPanel.Ratio) }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier
            .width(68.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.sp, color = Color(0xFFD0D0D5), maxLines = 1)
    }
}

// ---- tool panels ----------------------------------------------------------------------------

@Composable
fun ToolPanel(state: EditorUiState, vm: EditorViewModel) {
    val clip = state.project.clips.firstOrNull { it.id == state.selectedClipId }
    val title = when (state.panel) {
        EditorPanel.Speed -> "Speed"
        EditorPanel.Volume -> "Volume"
        EditorPanel.Audio -> "Audio"
        EditorPanel.TextEdit -> "Text"
        EditorPanel.Filter -> "Filters"
        EditorPanel.Adjust -> "Adjust"
        EditorPanel.Ratio -> "Ratio"
        EditorPanel.None -> ""
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = vm::closePanel) { Icon(Icons.Filled.Check, contentDescription = "Done") }
        }
        when (state.panel) {
            EditorPanel.Speed -> if (clip != null) SpeedPanel(clip.id, clip.speed, vm)
            EditorPanel.Volume -> if (clip != null) VolumePanel(clip.id, clip.volume, vm)
            EditorPanel.Audio -> AudioPanel(state, vm)
            EditorPanel.TextEdit -> {
                val t = state.project.texts.firstOrNull { it.id == state.selectedTextId }
                if (t != null) TextEditPanel(t, state.project.totalDurationMs, vm)
            }
            EditorPanel.Filter -> FilterPanel(state.project.look.filter, vm)
            EditorPanel.Adjust -> AdjustPanel(state, vm)
            EditorPanel.Ratio -> RatioPanel(state.project.aspect, vm)
            EditorPanel.None -> Unit
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SpeedPanel(clipId: String, current: Float, vm: EditorViewModel) {
    var speed by remember(clipId, current) { mutableFloatStateOf(current) }
    Text(formatSpeed(speed), color = MaterialTheme.colorScheme.primary)
    Slider(
        value = speed,
        onValueChange = { speed = it },
        valueRange = TimelineOps.MIN_SPEED..TimelineOps.MAX_SPEED,
        steps = 5, // 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0
        onValueChangeFinished = { vm.setSpeed(clipId, speed) },
    )
}

@Composable
private fun VolumePanel(clipId: String, current: Float, vm: EditorViewModel) {
    var volume by remember(clipId, current) { mutableFloatStateOf(current) }
    Text("${(volume * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary)
    Slider(
        value = volume,
        onValueChange = { volume = it },
        valueRange = 0f..1f,
        onValueChangeFinished = { vm.setVolume(clipId, volume) },
    )
}

@Composable
private fun AudioPanel(state: EditorUiState, vm: EditorViewModel) {
    // Storage Access Framework picker: no storage permission needed for audio files.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.setMusic(it.toString()) }
    }
    val music = state.project.music
    if (music == null) {
        Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Add music") }
        Text("Music loops until the video ends.", fontSize = 12.sp, color = Color(0xFFB5B5BC), modifier = Modifier.padding(top = 6.dp))
        return
    }
    var volume by remember(music.uri, state.project.musicVolume) { mutableFloatStateOf(state.project.musicVolume) }
    Text("♪ ${music.name}", maxLines = 1)
    Text("Music volume ${(volume * 100).roundToInt()}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f, onValueChangeFinished = { vm.setMusicVolume(volume) })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Change") }
        OutlinedButton(onClick = vm::removeMusic) { Text("Remove") }
    }
    Text("Original sound: set each clip's volume in Volume.", fontSize = 12.sp, color = Color(0xFFB5B5BC), modifier = Modifier.padding(top = 6.dp))
}

private val TextPalette = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFFFEB3B, 0xFFFF5252, 0xFF25F4EE, 0xFF69F0AE, 0xFFFF80AB, 0xFF82B1FF,
).map { it.toInt() }

@Composable
private fun TextEditPanel(item: TextItem, totalMs: Long, vm: EditorViewModel) {
    val total = maxOf(totalMs, 1000L).toFloat()
    // Typing edits a local copy first so the cursor never jumps; the project follows on every key.
    var text by remember(item.id) { mutableStateOf(item.text) }

    Column(Modifier.verticalScrollIfNeeded(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                text = new
                if (new.isNotEmpty()) vm.editText(item.id) { it.copy(text = new) }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextPalette.forEach { argb ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            if (argb == item.colorArgb) 2.dp else 1.dp,
                            if (argb == item.colorArgb) MaterialTheme.colorScheme.primary else Color(0xFF55555A),
                            CircleShape,
                        )
                        .clickable { vm.editText(item.id) { it.copy(colorArgb = argb) } }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = item.bold,
                onClick = { vm.editText(item.id) { it.copy(bold = !it.bold) } },
                label = { Text("Bold") },
            )
            Spacer(Modifier.width(12.dp))
            Text("Size", fontSize = 12.sp)
            Slider(
                value = item.sizeScale,
                onValueChange = { v -> vm.editText(item.id) { it.copy(sizeScale = v) } },
                valueRange = 0.5f..2.5f,
                modifier = Modifier.weight(1f),
            )
        }
        Text("Visible time", fontSize = 12.sp, color = Color(0xFFB5B5BC))
        RangeSlider(
            value = item.startMs.toFloat()..item.endMs.toFloat(),
            onValueChange = { r ->
                val start = r.start.coerceAtMost(total - 300f)
                val end = maxOf(r.endInclusive, start + 300f)
                vm.editText(item.id) { it.copy(startMs = start.toLong(), endMs = end.toLong()) }
            },
            valueRange = 0f..total,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.deleteText(item.id) }) { Text("Delete") }
            Text("Drag the text on the preview to move it.", fontSize = 12.sp, color = Color(0xFFB5B5BC), modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

/** The text panel is tall; let it scroll on short screens. */
@Composable
private fun Modifier.verticalScrollIfNeeded(): Modifier =
    this.heightIn(max = 300.dp).then(Modifier.verticalScroll(rememberScrollState()))

private fun swatch(f: FilterPreset): List<Color> = when (f) {
    FilterPreset.None -> listOf(Color(0xFF444449), Color(0xFF6A6A70))
    FilterPreset.Bw -> listOf(Color.Black, Color.White)
    FilterPreset.Noir -> listOf(Color(0xFF050505), Color(0xFF666666))
    FilterPreset.Warm -> listOf(Color(0xFFFF8A3D), Color(0xFFFFD27A))
    FilterPreset.Cool -> listOf(Color(0xFF2F6BFF), Color(0xFF8FD3FF))
    FilterPreset.Vivid -> listOf(Color(0xFFFF2D95), Color(0xFF25F4EE))
    FilterPreset.Fade -> listOf(Color(0xFFBFB8C8), Color(0xFFEDE7F2))
}

@Composable
private fun FilterPanel(current: FilterPreset, vm: EditorViewModel) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterPreset.entries.forEach { f ->
            Column(
                Modifier.clickable { vm.setFilter(f) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(swatch(f)))
                        .then(
                            if (f == current) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                            else Modifier
                        )
                )
                Spacer(Modifier.height(4.dp))
                Text(f.label, fontSize = 11.sp, color = if (f == current) MaterialTheme.colorScheme.primary else Color(0xFFD0D0D5))
            }
        }
    }
}

@Composable
private fun AdjustPanel(state: EditorUiState, vm: EditorViewModel) {
    val look = state.project.look
    var brightness by remember(look.brightness) { mutableFloatStateOf(look.brightness) }
    var contrast by remember(look.contrast) { mutableFloatStateOf(look.contrast) }
    var saturation by remember(look.saturation) { mutableFloatStateOf(look.saturation) }
    val commit = { vm.setAdjust(brightness, contrast, saturation) }

    AdjustRow("Brightness", brightness, { brightness = it }, commit)
    AdjustRow("Contrast", contrast, { contrast = it }, commit)
    AdjustRow("Saturation", saturation, { saturation = it }, commit)
    TextButton(onClick = vm::resetLook) { Text("Reset") }
}

@Composable
private fun AdjustRow(label: String, value: Float, onChange: (Float) -> Unit, onFinished: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, modifier = Modifier.width(84.dp))
        Slider(value = value, onValueChange = onChange, valueRange = -1f..1f, onValueChangeFinished = onFinished, modifier = Modifier.weight(1f))
        Text("${(value * 100).roundToInt()}", fontSize = 12.sp, modifier = Modifier.width(36.dp))
    }
}

@Composable
private fun RatioPanel(current: AspectOption, vm: EditorViewModel) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AspectOption.entries.forEach { a ->
            FilterChip(selected = a == current, onClick = { vm.setAspect(a) }, label = { Text(a.label) })
        }
    }
}
