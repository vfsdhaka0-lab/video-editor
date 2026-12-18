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
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val EditorBlack = Color(0xFF08080A)
private val EditorPanel = Color(0xFF151519)
private val EditorMuted = Color(0xFF9B9BA3)
private val EditorAccent = Color(0xFF00D6C8)

@Composable
fun EditorWorkspaceScreen(onBack: () -> Unit, onAddClips: () -> Unit) {
    Column(Modifier.fillMaxSize().background(EditorBlack).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            IconButton(onClick = {}, enabled = false) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = EditorMuted) }
            IconButton(onClick = {}, enabled = false) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = EditorMuted) }
            Spacer(Modifier.weight(1f))
            Text("720p", color = Color.White, fontSize = 14.sp)
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(containerColor = EditorAccent, contentColor = Color.Black),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            ) { Text("Export", fontWeight = FontWeight.SemiBold) }
        }
        Box(
            Modifier.fillMaxWidth().weight(0.43f).padding(horizontal = 18.dp, vertical = 12.dp)
                .background(Color(0xFF101013), RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center,
        ) { Text("Preview", color = EditorMuted, fontSize = 14.sp) }
        Row(
            Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("00:00 / 00:00", color = Color.White, fontSize = 13.sp)
            Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(30.dp))
            Text("Fit", color = EditorMuted, fontSize = 12.sp)
        }
        Column(Modifier.fillMaxWidth().weight(0.42f).background(EditorPanel).padding(top = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00:00", "00:02", "00:04", "00:06").forEach { Text(it, color = EditorMuted, fontSize = 11.sp) }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 76.dp, top = 18.dp)
                        .fillMaxWidth(0.72f).height(58.dp).clip(RoundedCornerShape(8.dp))
                        .border(2.dp, EditorAccent, RoundedCornerShape(8.dp))
                        .background(Color(0xFF303034)).clickable(onClick = onAddClips),
                    contentAlignment = Alignment.Center,
                ) { Text("＋  Add video", color = Color.White, fontSize = 13.sp) }
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 76.dp, top = 88.dp)
                        .fillMaxWidth(0.55f).height(30.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF6245C5)),
                    contentAlignment = Alignment.CenterStart,
                ) { Text("  Text", color = Color.White, fontSize = 12.sp) }
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 76.dp, top = 126.dp)
                        .fillMaxWidth(0.72f).height(30.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF205A91)),
                    contentAlignment = Alignment.CenterStart,
                ) { Text("  ♪ Audio", color = Color.White, fontSize = 12.sp) }
                Box(Modifier.align(Alignment.TopCenter).fillMaxHeight().width(2.dp).background(Color.White))
            }
        }
        Row(
            Modifier.fillMaxWidth().height(78.dp).background(Color(0xFF101014))
                .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            listOf("Edit", "Audio", "Text", "Effects", "Overlay", "Captions", "Adjust").forEachIndexed { index, label ->
                Column(
                    Modifier.width(76.dp).fillMaxHeight().clickable { if (index == 0) onAddClips() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(listOf("✂", "♫", "Tt", "✦", "☻", "CC", "☷")[index], color = if (index == 0) EditorAccent else Color.White, fontSize = 22.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(label, color = if (index == 0) EditorAccent else Color.White, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
