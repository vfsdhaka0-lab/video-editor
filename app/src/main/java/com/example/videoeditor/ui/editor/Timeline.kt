package com.example.videoeditor.ui.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.StickerKind
import com.example.videoeditor.domain.model.TransitionType
import com.example.videoeditor.domain.model.TimelineTrack
import com.example.videoeditor.domain.model.TimelineTrackClip
import com.example.videoeditor.domain.model.TimelineTrackType
import com.example.videoeditor.ui.common.formatDuration
import com.example.videoeditor.ui.common.formatSpeed
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val TileDp = 56.dp
private val VideoTrackHeight = 56.dp
private val SmallTrackHeight = 24.dp
private val ClipShape = RoundedCornerShape(6.dp)

/**
 * CapCut-style timeline: the playhead is fixed in the middle and the tracks scroll under it.
 *  - drag with one finger to scrub, pinch to zoom
 *  - the selected clip shows trim handles
 *  - thumbnails are only composed for the part of the clip that is on screen
 *
 * [position] is a State that is only read in layout and draw lambdas, so the per-frame playhead
 * movement never recomposes this tree.
 */
@Composable
fun Timeline(
    project: EditProject,
    selectedClipId: String?,
    selectedTextId: String?,
    selectedStickerId: String?,
    musicSelected: Boolean,
    position: State<Long>,
    dpPerSecond: Float,
    onZoom: (Float) -> Unit,
    onScrubStart: () -> Unit,
    onScrubBy: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onSelectSticker: (String) -> Unit,
    onOpenTransition: (String) -> Unit,
    onSelectAudio: () -> Unit,
    onTrim: (String, Long, Long) -> Unit,
    onAddClips: () -> Unit,
    onAddVideoTrack: () -> Unit,
    onAddAudioTrack: () -> Unit,
    onAddSelectedClipToTrack: (String) -> Unit,
    onMoveTimelineClip: (String, String, Long) -> Unit,
    onRemoveTimelineTrack: (String) -> Unit,
    onToggleTimelineTrackLock: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val pxPerMs = dpPerSecond * density.density / 1000f
    val pxPerMsState = rememberUpdatedState(pxPerMs)
    val zoomCb = rememberUpdatedState(onZoom)
    val startCb = rememberUpdatedState(onScrubStart)
    val byCb = rememberUpdatedState(onScrubBy)
    val endCb = rememberUpdatedState(onScrubEnd)

    val total = project.totalDurationMs
    val starts = remember(project.clips) {
        LongArray(project.clips.size).also { arr ->
            var acc = 0L
            project.clips.forEachIndexed { i, c ->
                arr[i] = acc
                acc += c.outputDurationMs
            }
        }
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    startCb.value()
                    do {
                        val event = awaitPointerEvent()
                        // A child (trim handle) consumed this movement: leave it alone.
                        val consumed = event.changes.any { it.isConsumed }
                        if (!consumed) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f) zoomCb.value(zoom)
                            if (pan.x != 0f) {
                                byCb.value(-pan.x / pxPerMsState.value)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    endCb.value()
                }
            }
    ) {
        val wPx = constraints.maxWidth.toFloat()

        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .verticalScroll(rememberScrollState())
        ) {
            TimeRuler(position, pxPerMs, total, Modifier.fillMaxWidth().height(18.dp))
            Spacer(Modifier.height(4.dp))

            // Primary sequential video lane (V1)
            Text("V1 · Main video", color = Color(0xFFBFC0C8), fontSize = 10.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
            Box(Modifier.fillMaxWidth().height(VideoTrackHeight)) {
                project.clips.forEachIndexed { i, c ->
                    key(c.id) {
                        val startMs = starts[i]
                        val widthPx = c.outputDurationMs * pxPerMs
                        ClipStrip(
                            clip = c,
                            startMs = startMs,
                            widthPx = widthPx,
                            selected = c.id == selectedClipId,
                            position = position,
                            pxPerMs = pxPerMs,
                            viewportPx = wPx,
                            modifier = Modifier.placedAt(widthPx) { wPx / 2f + (startMs - position.value) * pxPerMs },
                            onClick = { onSelectClip(c.id) },
                            onTrim = { s, e -> onTrim(c.id, s, e) },
                        )
                    }
                }
                // "+" tile after the last clip
                Box(
                    Modifier.placedAt(with(density) { TileDp.toPx() }) {
                        wPx / 2f + (total - position.value) * pxPerMs + 10.dp.toPx()
                    }
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(ClipShape)
                            .background(Color.White)
                            .clickable(onClick = onAddClips),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, contentDescription = "Add clips", tint = Color.Black) }
                }
                // Transition buttons on the cuts between clips
                for (i in 0 until project.clips.size - 1) {
                    key("cut-" + project.clips[i].id) {
                        val cutMs = starts[i + 1]
                        val type = project.clips[i].transition
                        val cutSize = with(density) { 22.dp.toPx() }
                        Box(Modifier.placedAt(cutSize) { wPx / 2f + (cutMs - position.value) * pxPerMs - cutSize / 2f }) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (type == TransitionType.None) Color.White else MaterialTheme.colorScheme.primary)
                                    .clickable { onOpenTransition(project.clips[i].id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(if (type == TransitionType.None) "+" else "⇄", color = Color.Black, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Additional independently positioned lanes. The legacy video lane above remains V1.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("＋ Video track", color = Color(0xFFB9C8FF), fontSize = 10.sp,
                    modifier = Modifier.clickable(onClick = onAddVideoTrack).padding(3.dp))
                Text("＋ Audio track", color = Color(0xFF8DD8C8), fontSize = 10.sp,
                    modifier = Modifier.clickable(onClick = onAddAudioTrack).padding(3.dp))
            }

            project.timelineTracks.sortedBy { it.order }.forEach { track ->
                key(track.id) {
                    Row(
                        Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(track.name, color = Color(0xFFBFC0C8), fontSize = 10.sp)
                        Text(
                            if (track.isLocked) "Unlock" else "Lock",
                            color = Color(0xFF9A9AA0), fontSize = 9.sp,
                            modifier = Modifier.clickable { onToggleTimelineTrackLock(track.id, !track.isLocked) },
                        )
                        Text(
                            "+ selected",
                            color = if (selectedClipId == null) Color(0xFF66666C) else Color(0xFFBFC0C8),
                            fontSize = 9.sp,
                            modifier = Modifier.clickable(enabled = selectedClipId != null && !track.isLocked) {
                                onAddSelectedClipToTrack(track.id)
                            },
                        )
                        Spacer(Modifier.weight(1f))
                        Text("×", color = Color(0xFF9A9AA0), fontSize = 13.sp,
                            modifier = Modifier.clickable { onRemoveTimelineTrack(track.id) }.padding(horizontal = 4.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(40.dp).background(Color(0xFF17171B))) {
                        track.clips.forEach { placed ->
                            key(placed.clip.id) {
                                TrackClipBlock(
                                    placed = placed,
                                    track = track,
                                    selected = placed.clip.id == selectedClipId,
                                    startMs = placed.startMs,
                                    pxPerMs = pxPerMs,
                                    modifier = Modifier.placedAt(placed.clip.outputDurationMs * pxPerMs) {
                                        wPx / 2f + (placed.startMs - position.value) * pxPerMs
                                    },
                                    onSelect = { onSelectClip(placed.clip.id) },
                                    onMove = { newStart -> onMoveTimelineClip(placed.clip.id, track.id, newStart) },
                                )
                            }
                        }
                        if (track.clips.isEmpty()) {
                            Text(
                                if (track.isLocked) "Track locked" else "Add selected clip to this lane",
                                color = Color(0xFF66666C), fontSize = 9.sp,
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Text track
            Box(Modifier.fillMaxWidth().height(SmallTrackHeight)) {
                project.texts.forEach { t ->
                    key(t.id) {
                        val sel = t.id == selectedTextId
                        Box(
                            Modifier
                                .placedAt((t.endMs - t.startMs) * pxPerMs) {
                                    wPx / 2f + (t.startMs - position.value) * pxPerMs
                                }
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 1.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF4A3FA0))
                                    .then(if (sel) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                                    .clickable { onSelectText(t.id) },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(t.text.lineSequence().firstOrNull().orEmpty(), color = Color.White, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Sticker track
            Box(Modifier.fillMaxWidth().height(SmallTrackHeight)) {
                project.stickers.forEach { st ->
                    key(st.id) {
                        val sel = st.id == selectedStickerId
                        Box(
                            Modifier.placedAt((st.endMs - st.startMs) * pxPerMs) {
                                wPx / 2f + (st.startMs - position.value) * pxPerMs
                            }
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 1.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF8A4B1F))
                                    .then(if (sel) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                                    .clickable { onSelectSticker(st.id) },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                val label = if (st.kind == StickerKind.Emoji) st.content else "Image"
                                Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Music track
            Box(Modifier.fillMaxWidth().height(SmallTrackHeight)) {
                val music = project.music
                if (music != null) {
                    Box(Modifier.placedAt(total * pxPerMs) { wPx / 2f - position.value * pxPerMs }) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(vertical = 1.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1C6B5E))
                                .then(if (musicSelected) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                                .clickable(onClick = onSelectAudio),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text("♪ ${music.name}", color = Color.White, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                } else {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF26262A))
                            .clickable(onClick = onSelectAudio)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) { Text("＋ Add audio", color = Color(0xFFB5B5BC), fontSize = 10.sp) }
                }
            }
        }

        // Fixed playhead
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
    }
}

@Composable
private fun TrackClipBlock(
    placed: TimelineTrackClip,
    track: TimelineTrack,
    selected: Boolean,
    startMs: Long,
    pxPerMs: Float,
    modifier: Modifier,
    onSelect: () -> Unit,
    onMove: (Long) -> Unit,
) {
    var dragDx by remember(placed.clip.id, startMs) { mutableFloatStateOf(0f) }
    Box(
        modifier.offset { IntOffset(dragDx.roundToInt(), 0) }
            .pointerInput(placed.clip.id, track.id, startMs, pxPerMs, track.isLocked) {
                if (!track.isLocked) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(dragDx) > 2f) {
                                onMove((startMs + dragDx / pxPerMs).toLong().coerceAtLeast(0L))
                            }
                            dragDx = 0f
                        },
                        onDragCancel = { dragDx = 0f },
                    ) { change, amount ->
                        change.consume()
                        dragDx += amount
                    }
                }
            }
            .clickable(onClick = onSelect)
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (track.type == TimelineTrackType.Video) Color(0xFF344C78) else Color(0xFF1C6B5E))
            .then(if (selected) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp)) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            placed.clip.name,
            color = Color.White,
            fontSize = 9.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * Places the item at an x position computed in the placement phase and gives it a fixed width,
 * even if that is wider than the screen (plain width() would be clamped to the screen).
 */
private fun Modifier.placedAt(widthPx: Float, x: Density.() -> Float): Modifier =
    layout { measurable, constraints ->
        val w = widthPx.roundToInt().coerceIn(1, 250_000)
        val h = constraints.maxHeight
        val placeable = measurable.measure(Constraints.fixed(w, h))
        val self: Density = this
        layout(constraints.maxWidth, h) {
            placeable.placeRelative(with(self) { x() }.roundToInt(), 0)
        }
    }

@Composable
private fun ClipStrip(
    clip: Clip,
    startMs: Long,
    widthPx: Float,
    selected: Boolean,
    position: State<Long>,
    pxPerMs: Float,
    viewportPx: Float,
    modifier: Modifier,
    onClick: () -> Unit,
    onTrim: (Long, Long) -> Unit,
) {
    val ctx = LocalContext.current
    val tilePx = with(LocalDensity.current) { TileDp.toPx() }
    val tileMs = tilePx / pxPerMs
    val tileCount = ceil(widthPx / tilePx).toInt().coerceAtLeast(1)

    // Only the tiles near the playhead exist; this changes rarely, so it rarely recomposes.
    val visible by remember(startMs, pxPerMs, viewportPx, tileCount) {
        derivedStateOf {
            val local = (position.value - startMs).toFloat()
            val half = viewportPx / 2f / pxPerMs
            val first = floor((local - half) / tileMs).toInt().coerceAtLeast(0)
            val last = ceil((local + half) / tileMs).toInt().coerceAtMost(tileCount - 1)
            first..last
        }
    }

    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(ClipShape)
                .background(Color(0xFF2A2A2E))
                .clickable(onClick = onClick)
        ) {
            for (k in visible) {
                key(k) {
                    val srcMs = (clip.trimStartMs + ((k + 0.5f) * tileMs * clip.speed).toLong())
                        .coerceIn(clip.trimStartMs, (clip.trimEndMs - 1).coerceAtLeast(clip.trimStartMs))
                    val request = remember(clip.uri, srcMs) {
                        ImageRequest.Builder(ctx).data(clip.uri).videoFrameMillis(srcMs).size(200).build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset { IntOffset((k * tilePx).roundToInt(), 0) }
                            .size(TileDp),
                    )
                }
            }
            val label = buildString {
                append(formatDuration(clip.outputDurationMs))
                if (clip.speed != 1f) append(" · ").append(formatSpeed(clip.speed))
                if (clip.volume == 0f) append(" · muted")
                if (clip.look != Look()) append(" · FX")
            }
            Text(
                label,
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        if (selected) {
            Box(Modifier.fillMaxSize().border(2.dp, Color.White, ClipShape))
            TrimHandles(clip, widthPx, pxPerMs, onTrim)
        }
    }
}

/** Drag a handle to trim; the change is applied when the finger lifts so playback is not rebuilt mid-drag. */
@Composable
private fun BoxScope.TrimHandles(
    clip: Clip,
    widthPx: Float,
    pxPerMs: Float,
    onTrim: (Long, Long) -> Unit,
) {
    val density = LocalDensity.current
    val minWidthPx = 500f * pxPerMs / clip.speed.coerceAtLeast(0.1f)
    var leftDx by remember(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerMs) { mutableFloatStateOf(0f) }
    var rightDx by remember(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerMs) { mutableFloatStateOf(0f) }
    fun sourceMs(px: Float) = (px / pxPerMs * clip.speed).toLong()

    // Region that will be cut away
    if (leftDx > 0f) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(with(density) { leftDx.toDp() })
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.6f))
        )
    }
    if (rightDx < 0f) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(with(density) { (-rightDx).toDp() })
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.6f))
        )
    }

    val handleShapeL = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)
    val handleShapeR = RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)

    Box(
        Modifier
            .align(Alignment.CenterStart)
            .offset { IntOffset(leftDx.roundToInt(), 0) }
            .width(16.dp)
            .fillMaxHeight()
            .background(Color.White, handleShapeL)
            .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerMs) {
                detectHorizontalDragGestures(
                    onDragEnd = { onTrim(clip.trimStartMs + sourceMs(leftDx), clip.trimEndMs) },
                    onDragCancel = { leftDx = 0f },
                ) { change, dx ->
                    change.consume()
                    val minDx = -(clip.trimStartMs / clip.speed * pxPerMs)
                    leftDx = (leftDx + dx).coerceIn(minDx, widthPx - minWidthPx)
                }
            }
    )
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .offset { IntOffset(rightDx.roundToInt(), 0) }
            .width(16.dp)
            .fillMaxHeight()
            .background(Color.White, handleShapeR)
            .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerMs) {
                detectHorizontalDragGestures(
                    onDragEnd = { onTrim(clip.trimStartMs, clip.trimEndMs + sourceMs(rightDx)) },
                    onDragCancel = { rightDx = 0f },
                ) { change, dx ->
                    change.consume()
                    val maxDx = (clip.sourceDurationMs - clip.trimEndMs) / clip.speed * pxPerMs
                    rightDx = (rightDx + dx).coerceIn(-(widthPx - minWidthPx), maxDx)
                }
            }
    )
}

private val RulerSteps = longArrayOf(500, 1_000, 2_000, 5_000, 10_000, 15_000, 30_000, 60_000, 120_000, 300_000)

@Composable
private fun TimeRuler(position: State<Long>, pxPerMs: Float, totalMs: Long, modifier: Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val style = remember { TextStyle(color = Color(0xFF9A9AA0), fontSize = 10.sp) }
    val minGapPx = with(LocalDensity.current) { 64.dp.toPx() }
    val stepMs = RulerSteps.firstOrNull { it * pxPerMs >= minGapPx } ?: RulerSteps.last()

    Canvas(modifier) {
        val center = size.width / 2f
        val pos = position.value
        val halfMs = (center / pxPerMs).toLong() + stepMs
        var t = (pos - halfMs).coerceAtLeast(0L) / stepMs * stepMs
        while (t <= pos + halfMs && t <= totalMs) {
            val x = center + (t - pos) * pxPerMs
            drawLine(Color(0xFF55555A), Offset(x, size.height - 6.dp.toPx()), Offset(x, size.height), 1.dp.toPx())
            // drawText throws if the label would start past the right edge, so only draw labels that fit.
            if (x >= 0f && x <= size.width - 44.dp.toPx()) {
                drawText(measurer, formatDuration(t), topLeft = Offset(x + 3.dp.toPx(), 0f), style = style)
            }
            t += stepMs
        }
    }
}
