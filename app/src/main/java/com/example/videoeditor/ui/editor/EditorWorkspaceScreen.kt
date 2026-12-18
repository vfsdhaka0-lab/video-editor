package com.example.videoeditor.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EditorBlack = Color(0xFF08080A)
private val EditorPanel = Color(0xFF17171B)
private val EditorMuted = Color(0xFF92929B)
private val EditorAccent = Color(0xFF24D6C5)
private val EditorTrack = Color(0xFF29292F)

private data class EditorTool(val label: String, val glyph: String, val actions: List<String>)

private val editorTools = listOf(
    EditorTool("Edit", "✂", listOf("Split", "Speed", "Animation", "Delete")),
    EditorTool("Audio", "♫", listOf("Sounds", "Extract", "Voiceover", "Effects")),
    EditorTool("Text", "T", listOf("Add text", "Text templates", "Auto captions")),
    EditorTool("Effects", "✦", listOf("Video effects", "Body effects", "Transitions")),
    EditorTool("Overlay", "▧", listOf("Add overlay", "Stock videos")),
    EditorTool("Captions", "CC", listOf("Auto captions", "Manual captions")),
    EditorTool("Adjust", "☷", listOf("Color", "Light", "HSL", "Curves")),
)

@Composable
fun EditorWorkspaceScreen(onBack: () -> Unit, onAddClips: () -> Unit) {
    var selectedTool by remember { mutableStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(EditorBlack).statusBarsPadding()
    ) {
        // Compact CapCut-style project bar.
        Row(
            Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.Close, "Close editor", tint = Color.White)
            }
            IconButton(onClick = {}, enabled = false) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = EditorMuted)
            }
            IconButton(onClick = {}, enabled = false) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = EditorMuted)
            }
            Spacer(Modifier.weight(1f))
            Text("720P", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorAccent,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(7.dp),
                contentPadding = PaddingValues(horizontal = 17.dp, vertical = 7.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text("Export", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Preview stage: portrait canvas centered in the available dark stage.
        Box(
            Modifier.fillMaxWidth().weight(0.42f).background(EditorBlack),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                Modifier.fillMaxHeight(0.94f).aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF17171B))
                    .border(1.dp, Color(0xFF303036), RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("Preview", color = Color(0xFF777780), fontSize = 13.sp)
            }
        }

        // Playback and timecode row.
        Row(
            Modifier.fillMaxWidth().height(42.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("00:00:00", color = Color.White, fontSize = 12.sp)
            Text("  /  00:00:00", color = EditorMuted, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { isPlaying = !isPlaying }, modifier = Modifier.size(38.dp)) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text("Fit", color = EditorMuted, fontSize = 12.sp)
        }

        // Timeline surface with ruler, video lane and supporting tracks.
        Column(
            Modifier.fillMaxWidth().weight(0.43f).background(EditorPanel)
                .padding(top = 10.dp, bottom = 8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00:00", "00:02", "00:04", "00:06", "00:08").forEach {
                    Text(it, color = EditorMuted, fontSize = 10.sp)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("▣", color = EditorMuted, fontSize = 15.sp, modifier = Modifier.width(24.dp))
                        Box(
                            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(5.dp))
                                .background(EditorTrack).clickable(onClick = onAddClips),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("＋  Add video", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("T", color = EditorMuted, fontSize = 14.sp, modifier = Modifier.width(24.dp))
                        Box(
                            Modifier.weight(0.72f).height(27.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF55459A)),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text("Text", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("♫", color = EditorMuted, fontSize = 15.sp, modifier = Modifier.width(24.dp))
                        Box(
                            Modifier.weight(0.88f).height(27.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF245C78)),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text("Audio", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("▧", color = EditorMuted, fontSize = 14.sp, modifier = Modifier.width(24.dp))
                        Box(
                            Modifier.weight(0.55f).height(27.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF39704D)),
                            contentAlignment = Alignment.CenterStart,
                        ) { Text("Overlay", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp)) }
                    }
                }
                Box(
                    Modifier.align(Alignment.TopCenter).padding(top = 0.dp)
                        .fillMaxHeight().width(1.dp).background(Color.White.copy(alpha = 0.9f))
                )
            }
        }

        // Contextual tool tray appears above the persistent bottom dock.
        if (selectedTool >= 0) {
            val tool = editorTools[selectedTool]
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF202025))
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tool.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("Done", color = EditorAccent, fontSize = 12.sp,
                        modifier = Modifier.clickable { selectedTool = -1 }.padding(4.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    tool.actions.forEach { action ->
                        Column(
                            Modifier.width(70.dp).clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF303037)).padding(vertical = 10.dp, horizontal = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(action.take(1), color = Color.White, fontSize = 18.sp)
                            Spacer(Modifier.height(5.dp))
                            Text(action, color = Color.White, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Persistent CapCut-style bottom category dock.
        Row(
            Modifier.fillMaxWidth().height(70.dp).background(Color(0xFF101014))
                .horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            editorTools.forEachIndexed { index, tool ->
                val active = selectedTool == index
                Column(
                    Modifier.width(67.dp).fillMaxHeight()
                        .clickable {
                            if (index == 0 && selectedTool == 0) onAddClips()
                            else selectedTool = if (active) -1 else index
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(tool.glyph, color = if (active) EditorAccent else Color.White, fontSize = 20.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tool.label,
                        color = if (active) EditorAccent else Color.White,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
