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
import android.content.Intent
import android.graphics.Typeface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.example.videoeditor.domain.model.TextAlignOption
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextFont
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.model.AspectOption
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.ui.common.formatDuration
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
            EditorPanel.Filter -> if (clip != null) FilterPanel(clip.look.filter, vm)
            EditorPanel.Adjust -> if (clip != null) AdjustPanel(clip.id, clip.look, vm)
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
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            // Keep access after the app restarts so saved projects can still play the music.
            try {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // some providers do not offer persistable access; the music still works this session
            }
            vm.setMusic(it.toString())
        }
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
    0xFFFFFFFFL, 0xFF000000L, 0xFFFFEB3BL, 0xFFFF5252L, 0xFF25F4EEL, 0xFF69F0AEL, 0xFFFF80ABL, 0xFF82B1FFL,
).map { it.toInt() }

/** 0 means "no background box". */
private val BackgroundPalette = listOf(
    0L, 0xCC000000L, 0xCCFFFFFFL, 0xCCFFEB3BL, 0xCCFF5252L, 0xCC25F4EEL,
).map { it.toInt() }

private data class TextPreset(
    val name: String,
    val color: Int,
    val background: Int,
    val bold: Boolean,
    val italic: Boolean,
    val font: TextFont,
)

private val TextPresets = listOf(
    TextPreset("Classic", 0xFFFFFFFFL.toInt(), 0, true, false, TextFont.Sans),
    TextPreset("Subtitle", 0xFFFFEB3BL.toInt(), 0xCC000000L.toInt(), true, false, TextFont.Sans),
    TextPreset("Neon", 0xFF25F4EEL.toInt(), 0, true, false, TextFont.Condensed),
    TextPreset("Boxed", 0xFFFFFFFFL.toInt(), 0xCCFF5252L.toInt(), true, false, TextFont.Sans),
    TextPreset("Elegant", 0xFFFFFFFFL.toInt(), 0, false, true, TextFont.Serif),
    TextPreset("Marker", 0xFF000000L.toInt(), 0xCCFFEB3BL.toInt(), true, false, TextFont.Casual),
)

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun ColorDot(argb: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (argb == 0) Color(0xFF26262A) else Color(argb))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color(0xFF55555A),
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (argb == 0) Text("✕", fontSize = 12.sp, color = Color(0xFFB5B5BC))
    }
}

/** CapCut-style text editor: Text, Font, Style, Animate and Time tabs. */
@Composable
private fun TextEditPanel(item: TextItem, totalMs: Long, vm: EditorViewModel) {
    val total = maxOf(totalMs, 1000L).toFloat()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Text", "Font", "Style", "Animate", "Time")

    Row(Modifier.horizontalScroll(rememberScrollState())) {
        tabs.forEachIndexed { i, label ->
            Text(
                label,
                fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal,
                color = if (tab == i) MaterialTheme.colorScheme.primary else Color(0xFFB5B5BC),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { tab = i }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    Column(
        Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (tab) {
            0 -> {
                // Typing edits a local copy first so the cursor never jumps; the project follows each key.
                var text by remember(item.id) { mutableStateOf(item.text) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { new ->
                        text = new
                        vm.editText(item.id) { it.copy(text = new.ifEmpty { " " }) }
                    },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Use Enter for a new line.", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.duplicateText(item.id) }) { Text("Duplicate") }
                    OutlinedButton(onClick = { vm.deleteText(item.id) }) { Text("Delete") }
                }
            }
            1 -> ChipRow {
                TextFont.entries.forEach { f ->
                    val family = remember(f) { FontFamily(Typeface.create(f.family, Typeface.NORMAL)) }
                    FilterChip(
                        selected = item.font == f,
                        onClick = { vm.editText(item.id) { it.copy(font = f) } },
                        label = { Text(f.label, fontFamily = family, fontSize = 15.sp) },
                    )
                }
            }
            2 -> {
                Text("Styles", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                ChipRow {
                    TextPresets.forEach { pr ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                vm.editText(item.id) {
                                    it.copy(colorArgb = pr.color, backgroundArgb = pr.background, bold = pr.bold, italic = pr.italic, font = pr.font)
                                }
                            },
                            label = { Text(pr.name) },
                        )
                    }
                }
                Text("Colour", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                ChipRow {
                    TextPalette.forEach { argb ->
                        ColorDot(argb, argb == item.colorArgb) { vm.editText(item.id) { it.copy(colorArgb = argb) } }
                    }
                }
                Text("Background", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                ChipRow {
                    BackgroundPalette.forEach { argb ->
                        ColorDot(argb, argb == item.backgroundArgb) { vm.editText(item.id) { it.copy(backgroundArgb = argb) } }
                    }
                }
                ChipRow {
                    FilterChip(selected = item.bold, onClick = { vm.editText(item.id) { it.copy(bold = !it.bold) } }, label = { Text("Bold") })
                    FilterChip(selected = item.italic, onClick = { vm.editText(item.id) { it.copy(italic = !it.italic) } }, label = { Text("Italic") })
                    FilterChip(selected = item.underline, onClick = { vm.editText(item.id) { it.copy(underline = !it.underline) } }, label = { Text("Underline") })
                }
                ChipRow {
                    TextAlignOption.entries.forEach { a ->
                        FilterChip(selected = item.align == a, onClick = { vm.editText(item.id) { it.copy(align = a) } }, label = { Text(a.name) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Size", fontSize = 12.sp, modifier = Modifier.width(60.dp))
                    Slider(
                        value = item.sizeScale,
                        onValueChange = { v -> vm.editText(item.id) { it.copy(sizeScale = v) } },
                        valueRange = 0.3f..4f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Opacity", fontSize = 12.sp, modifier = Modifier.width(60.dp))
                    Slider(
                        value = item.opacity,
                        onValueChange = { v -> vm.editText(item.id) { it.copy(opacity = v) } },
                        valueRange = 0.1f..1f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Tip: pinch the text in the preview to resize it, twist to rotate, drag to move.", fontSize = 12.sp, color = Color(0xFFB5B5BC))
            }
            3 -> {
                Text("In", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                ChipRow {
                    TextAnim.entries.forEach { a ->
                        FilterChip(selected = item.animIn == a, onClick = { vm.editText(item.id) { it.copy(animIn = a) } }, label = { Text(a.label) })
                    }
                }
                Text("Out", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                ChipRow {
                    TextAnim.entries.forEach { a ->
                        FilterChip(selected = item.animOut == a, onClick = { vm.editText(item.id) { it.copy(animOut = a) } }, label = { Text(a.label) })
                    }
                }
            }
            else -> {
                Text("Visible from ${formatDuration(item.startMs)} to ${formatDuration(item.endMs)}", fontSize = 12.sp, color = Color(0xFFB5B5BC))
                RangeSlider(
                    value = item.startMs.toFloat()..item.endMs.toFloat(),
                    onValueChange = { r ->
                        val start = r.start.coerceAtMost(total - 300f)
                        val end = maxOf(r.endInclusive, start + 300f)
                        vm.editText(item.id) { it.copy(startMs = start.toLong(), endMs = end.toLong()) }
                    },
                    valueRange = 0f..total,
                )
            }
        }
    }
}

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
    Text("Applies to the selected clip", fontSize = 12.sp, color = Color(0xFFB5B5BC))
    Spacer(Modifier.height(6.dp))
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
    TextButton(onClick = vm::applyLookToAll) { Text("Apply to all clips") }
}

@Composable
private fun AdjustPanel(clipId: String, look: Look, vm: EditorViewModel) {
    var brightness by remember(clipId, look.brightness) { mutableFloatStateOf(look.brightness) }
    var contrast by remember(clipId, look.contrast) { mutableFloatStateOf(look.contrast) }
    var saturation by remember(clipId, look.saturation) { mutableFloatStateOf(look.saturation) }
    val commit = { vm.setAdjust(brightness, contrast, saturation) }

    Text("Applies to the selected clip", fontSize = 12.sp, color = Color(0xFFB5B5BC))
    AdjustRow("Brightness", brightness, { brightness = it }, commit)
    AdjustRow("Contrast", contrast, { contrast = it }, commit)
    AdjustRow("Saturation", saturation, { saturation = it }, commit)
    Row {
        TextButton(onClick = vm::resetLook) { Text("Reset") }
        TextButton(onClick = vm::applyLookToAll) { Text("Apply to all clips") }
    }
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
