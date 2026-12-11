package com.example.videoeditor.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.ui.common.formatDuration
import com.example.videoeditor.ui.common.formatSpeed

private val DpPerSecond = 24.dp
private val MinBlock = 56.dp
private val Gap = 4.dp

/** Block width is proportional to how long the clip lasts in the output. */
private fun blockWidth(c: Clip): Dp = maxOf(MinBlock, DpPerSecond * (c.outputDurationMs / 1000f))

private fun playheadX(clips: List<Clip>, positionMs: Long): Dp {
    var x = 0.dp
    var remaining = positionMs
    for (c in clips) {
        val d = c.outputDurationMs.coerceAtLeast(1L)
        val w = blockWidth(c)
        if (remaining <= d) return x + w * (remaining.toFloat() / d)
        x += w + Gap
        remaining -= d
    }
    return x
}

@Composable
fun Timeline(
    clips: List<Clip>,
    selectedId: String?,
    positionMs: Long,
    onSelect: (String) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
            clips.forEachIndexed { i, c ->
                ClipBlock(index = i, clip = c, selected = c.id == selectedId, onClick = { onSelect(c.id) })
            }
        }
        // Playhead
        Box(
            Modifier
                .offset(x = playheadX(clips, positionMs))
                .width(2.dp)
                .height(64.dp)
                .background(Color.Red)
        )
    }
}

@Composable
private fun ClipBlock(index: Int, clip: Clip, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        Modifier
            .width(blockWidth(clip))
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Text(
            "${index + 1} · ${formatDuration(clip.outputDurationMs)}\n${formatSpeed(clip.speed)}",
            color = fg,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        )
    }
}
