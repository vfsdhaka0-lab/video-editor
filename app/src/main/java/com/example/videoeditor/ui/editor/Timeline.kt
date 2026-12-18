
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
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

private val TrimTouchWidth = 48.dp
private val TrimVisualWidth = 8.dp

/**
 * Timeline editor.
 *
 * Vertical scrolling is handled by the Column's verticalScroll.
 * Horizontal scrubbing and pinch zoom are handled by the time ruler.
 *
 * The legacy V1 lane remains sequential. Additional timeline tracks
 * support independently positioned clips.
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
    onTrimText: (String, Long, Long) -> Unit,
    onTrimSticker: (String, Long, Long) -> Unit,
    onOpenTransition: (String) -> Unit,
    onSelectAudio: () -> Unit,
    onTrim: (String, Long, Long) -> Unit,
    onAddClips: () -> Unit,
    onAddVideoTrack: () -> Unit,
    onAddAudioTrack: () -> Unit,
    onAddSelectedClipToTrack: (String) -> Unit,
    onMoveTimelineClip: (String, String, Long) -> Unit,
    onMovePrimaryClip: (String, Int) -> Unit,
    onRemoveTimelineTrack: (String) -> Unit,
    onToggleTimelineTrackLock: (String, Boolean) -> Unit,
    onToggleTimelineTrackHidden: (String, Boolean) -> Unit,
    onToggleTimelineTrackMuted: (String, Boolean) -> Unit,
    onDeleteClips: (List<String>) -> Unit,
    onDuplicateClips: (List<String>) -> Unit,
    onCopyClips: (List<String>) -> Unit,
    onPasteClips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var multiSelectMode by remember { mutableStateOf(false) }
    var multiSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val density = LocalDensity.current
    val safeDpPerSecond = dpPerSecond.coerceAtLeast(0.01f)
    val pxPerMs = safeDpPerSecond * density.density / 1000f

    val total = project.totalDurationMs

    val starts = remember(project.clips) {
        LongArray(project.clips.size).also { arr ->
            var acc = 0L
            project.clips.forEachIndexed { index, clip ->
                arr[index] = acc
                acc += clip.outputDurationMs
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
    ) {
        val viewportWidthPx = constraints.maxWidth.toFloat()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        if (multiSelectMode) "Multi-select: ON" else "Multi-select",
                        color = if (multiSelectMode) Color(0xFF35D6C8) else Color(0xFFBFC0C8),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF24242A))
                            .clickable {
                                multiSelectMode = !multiSelectMode
                                multiSelectedIds = emptySet()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                    if (multiSelectedIds.isNotEmpty()) {
                        Text(
                            "${multiSelectedIds.size} selected",
                            color = Color.White,
                            fontSize = 10.sp
                        )
                        Text(
                            "Duplicate",
                            color = Color(0xFF35D6C8),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF203B3A))
                                .clickable {
                                    onDuplicateClips(multiSelectedIds.toList())
                                    multiSelectedIds = emptySet()
                                    multiSelectMode = false
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                        Text(
                            "Copy",
                            color = Color(0xFFBFC0C8),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF303037))
                                .clickable { onCopyClips(multiSelectedIds.toList()) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                        Text(
                            "Delete selected",
                            color = Color(0xFFFF8A8A),
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF3A2428))
                                .clickable {
                                    onDeleteClips(multiSelectedIds.toList())
                                    multiSelectedIds = emptySet()
                                    multiSelectMode = false
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        "Paste",
                        color = Color(0xFFBFC0C8),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF303037))
                            .clickable { onPasteClips() }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "−",
                        color = Color(0xFFBFC0C8),
                        fontSize = 17.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF29292F))
                            .clickable { onZoom(0.8f) }
                            .padding(horizontal = 9.dp, vertical = 2.dp)
                    )
                    Text(
                        "＋",
                        color = Color(0xFFBFC0C8),
                        fontSize = 15.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF29292F))
                            .clickable { onZoom(1.25f) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Text(
                        "Fit",
                        color = Color(0xFF35D6C8),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF203432))
                            .clickable {
                                val viewportDp = viewportWidthPx / density.density
                                val durationSeconds = (total.coerceAtLeast(1000L) / 1000f)
                                val fitScale = (viewportDp * 0.82f / durationSeconds)
                                    .coerceIn(6f, 200f)
                                onZoom(fitScale / safeDpPerSecond)
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            // Time ruler: horizontal scrubbing and pinch zoom.
            TimeRuler(
                position = position,
                pxPerMs = pxPerMs,
                totalMs = total,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                onZoom = onZoom,
                onScrubStart = onScrubStart,
                onScrubBy = onScrubBy,
                onScrubEnd = onScrubEnd,
            )

            Spacer(Modifier.height(4.dp))

            // ---------------------------------------------------------
            // V1 - Main sequential video track
            // ---------------------------------------------------------

            Text(
                "V1 · Main video",
                color = Color(0xFFBFC0C8),
                fontSize = 10.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(VideoTrackHeight)
            ) {
                project.clips.forEachIndexed { index, clip ->
                    key(clip.id) {
                        val startMs = starts[index]
                        val widthPx = clip.outputDurationMs * pxPerMs

                        ClipStrip(
                            clip = clip,
                            startMs = startMs,
                            widthPx = widthPx,
                            selected = clip.id == selectedClipId,
                            multiSelected = clip.id in multiSelectedIds,
                            position = position,
                            pxPerMs = pxPerMs,
                            viewportPx = viewportWidthPx,
                            clipIndex = index,
                            snapTargets = starts.mapIndexed { targetIndex, targetStart ->
                                targetStart to targetIndex
                            }.filter { it.second != index },
                            modifier = Modifier.placedAt(widthPx) {
                                viewportWidthPx / 2f +
                                    (startMs - position.value) * pxPerMs
                            },
                            onClick = {
                                if (multiSelectMode) {
                                    multiSelectedIds = if (clip.id in multiSelectedIds) {
                                        multiSelectedIds - clip.id
                                    } else multiSelectedIds + clip.id
                                } else onSelectClip(clip.id)
                            },
                            onMovePrimary = { delta -> onMovePrimaryClip(clip.id, delta) },
                            onTrim = { start, end ->
                                onTrim(clip.id, start, end)
                            }
                        )
                    }
                }

                // Add clip tile.
                Box(
                    Modifier.placedAt(with(density) { TileDp.toPx() }) {
                        viewportWidthPx / 2f +
                            (total - position.value) * pxPerMs +
                            10.dp.toPx()
                    }
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(ClipShape)
                            .background(Color.White)
                            .clickable(onClick = onAddClips),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "Add clips",
                            tint = Color.Black
                        )
                    }
                }

                // Transition controls.
                for (index in 0 until project.clips.size - 1) {
                    key("cut-${project.clips[index].id}") {
                        val cutMs = starts[index + 1]
                        val transition = project.clips[index].transition
                        val cutSize = with(density) { 22.dp.toPx() }

                        Box(
                            Modifier.placedAt(cutSize) {
                                viewportWidthPx / 2f +
                                    (cutMs - position.value) * pxPerMs -
                                    cutSize / 2f
                            }
                        ) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (transition == TransitionType.None) {
                                            Color.White
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    .clickable {
                                        onOpenTransition(project.clips[index].id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (transition == TransitionType.None) "+" else "⇄",
                                    color = Color.Black,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // ---------------------------------------------------------
            // Additional track controls
            // ---------------------------------------------------------

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackActionChip(
                    label = "+ Video track",
                    tint = Color(0xFFB9C8FF),
                    onClick = onAddVideoTrack
                )
                TrackActionChip(
                    label = "+ Audio track",
                    tint = Color(0xFF8DD8C8),
                    onClick = onAddAudioTrack
                )
            }

            // ---------------------------------------------------------
            // Additional independently positioned tracks
            // ---------------------------------------------------------

            project.timelineTracks
                .sortedBy { it.order }
                .forEach { track ->
                    key(track.id) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(Color(0xFF202025))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                track.name,
                                color = Color(0xFFBFC0C8),
                                fontSize = 10.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            )

                            TrackHeaderAction(
                                label = if (track.isLocked) "🔒 Locked" else "Lock",
                                active = track.isLocked,
                                onClick = {
                                    onToggleTimelineTrackLock(track.id, !track.isLocked)
                                }
                            )
                            TrackHeaderAction(
                                label = if (track.isHidden) "◉ Hidden" else "◉ Visible",
                                active = track.isHidden,
                                onClick = {
                                    onToggleTimelineTrackHidden(track.id, !track.isHidden)
                                }
                            )
                            TrackHeaderAction(
                                label = if (track.isMuted) "🔇 Muted" else "♪ Sound",
                                active = track.isMuted,
                                onClick = {
                                    onToggleTimelineTrackMuted(track.id, !track.isMuted)
                                }
                            )

                            Text(
                                "+ selected",
                                color = if (selectedClipId == null) {
                                    Color(0xFF66666C)
                                } else {
                                    Color(0xFFBFC0C8)
                                },
                                fontSize = 9.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(
                                    enabled = selectedClipId != null &&
                                        !track.isLocked
                                ) {
                                    onAddSelectedClipToTrack(track.id)
                                }
                            )

                            Spacer(Modifier.weight(1f))

                            Text(
                                "×",
                                color = Color(0xFF9A9AA0),
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clickable {
                                        onRemoveTimelineTrack(track.id)
                                    }
                                    .padding(horizontal = 4.dp)
                            )
                        }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .background(Color(0xFF17171B))
                                .then(if (track.isHidden) Modifier.alpha(0.28f) else Modifier)
                        ) {
                            track.clips.forEach { placed ->
                                key(placed.clip.id) {
                                    TrackClipBlock(
                                        placed = placed,
                                        track = track,
                                        selected = placed.clip.id == selectedClipId,
                                        multiSelected = placed.clip.id in multiSelectedIds,
                                        startMs = placed.startMs,
                                        pxPerMs = pxPerMs,
                                        snapPoints = project.timelineTracks
                                            .filter { it.type == track.type && !it.isLocked }
                                            .flatMap { lane -> lane.clips
                                                .filterNot { it.clip.id == placed.clip.id }
                                                .flatMap { listOf(it.startMs, it.endMs) }
                                            },
                                        compatibleTracks = project.timelineTracks
                                            .filter { it.type == track.type }
                                            .sortedBy { it.order },
                                        onMoveToTrack = { targetTrackId, newStart ->
                                            onMoveTimelineClip(placed.clip.id, targetTrackId, newStart)
                                        },
                                        modifier = Modifier.placedAt(
                                            placed.clip.outputDurationMs * pxPerMs
                                        ) {
                                            viewportWidthPx / 2f +
                                                (placed.startMs - position.value) * pxPerMs
                                        },
                                        onSelect = {
                                            if (multiSelectMode) {
                                                multiSelectedIds = if (placed.clip.id in multiSelectedIds) {
                                                    multiSelectedIds - placed.clip.id
                                                } else multiSelectedIds + placed.clip.id
                                            } else onSelectClip(placed.clip.id)
                                        },
                                    )
                                }
                            }

                            if (track.clips.isEmpty()) {
                                Text(
                                    if (track.isLocked) {
                                        "Track locked"
                                    } else {
                                        "Add selected clip to this lane"
                                    },
                                    color = Color(0xFF66666C),
                                    fontSize = 9.sp,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }

            Spacer(Modifier.height(6.dp))

            // ---------------------------------------------------------
            // Text track
            // ---------------------------------------------------------

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SmallTrackHeight)
                    .background(Color(0xFF19191E))
            ) {
                project.texts.forEach { textItem ->
                    key(textItem.id) {
                        val selected = textItem.id == selectedTextId

                        Box(
                            Modifier.placedAt(
                                (textItem.endMs - textItem.startMs) * pxPerMs
                            ) {
                                viewportWidthPx / 2f +
                                    (textItem.startMs - position.value) * pxPerMs
                            }
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 1.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF4A3FA0))
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                1.5.dp,
                                                Color.White,
                                                RoundedCornerShape(4.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        onSelectText(textItem.id)
                                    },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    textItem.text.lineSequence()
                                        .firstOrNull()
                                        .orEmpty(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp)
                                )
                                if (selected) {
                                    Box(
                                        Modifier
                                            .align(Alignment.CenterStart)
                                            .width(8.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFFB8AFFF))
                                            .pointerInput(textItem.id, pxPerMs) {
                                                detectDragGestures { change, drag ->
                                                    change.consume()
                                                    onTrimText(textItem.id, (drag.x / pxPerMs).toLong(), 0L)
                                                }
                                            }
                                    )
                                    Box(
                                        Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(8.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFFB8AFFF))
                                            .pointerInput(textItem.id, pxPerMs) {
                                                detectDragGestures { change, drag ->
                                                    change.consume()
                                                    onTrimText(textItem.id, 0L, (drag.x / pxPerMs).toLong())
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // ---------------------------------------------------------
            // Sticker track
            // ---------------------------------------------------------

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SmallTrackHeight)
                    .background(Color(0xFF19191E))
            ) {
                project.stickers.forEach { sticker ->
                    key(sticker.id) {
                        val selected = sticker.id == selectedStickerId

                        Box(
                            Modifier.placedAt(
                                (sticker.endMs - sticker.startMs) * pxPerMs
                            ) {
                                viewportWidthPx / 2f +
                                    (sticker.startMs - position.value) * pxPerMs
                            }
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 1.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF8A4B1F))
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                1.5.dp,
                                                Color.White,
                                                RoundedCornerShape(4.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        onSelectSticker(sticker.id)
                                    },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val label = if (
                                    sticker.kind == StickerKind.Emoji
                                ) {
                                    sticker.content
                                } else {
                                    "Image"
                                }

                                Text(
                                    label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp)
                                )
                                if (selected) {
                                    Box(
                                        Modifier
                                            .align(Alignment.CenterStart)
                                            .width(8.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFFFFC078))
                                            .pointerInput(sticker.id, pxPerMs) {
                                                detectDragGestures { change, drag ->
                                                    change.consume()
                                                    onTrimSticker(sticker.id, (drag.x / pxPerMs).toLong(), 0L)
                                                }
                                            }
                                    )
                                    Box(
                                        Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(8.dp)
                                            .fillMaxHeight()
                                            .background(Color(0xFFFFC078))
                                            .pointerInput(sticker.id, pxPerMs) {
                                                detectDragGestures { change, drag ->
                                                    change.consume()
                                                    onTrimSticker(sticker.id, 0L, (drag.x / pxPerMs).toLong())
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // ---------------------------------------------------------
            // Music track
            // ---------------------------------------------------------

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SmallTrackHeight)
                    .background(Color(0xFF19191E))
            ) {
                val music = project.music

                if (music != null) {
                    Box(
                        Modifier.placedAt(total * pxPerMs) {
                            viewportWidthPx / 2f -
                                position.value * pxPerMs
                        }
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(vertical = 1.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF16483F))
                                .then(
                                    if (musicSelected) {
                                        Modifier.border(
                                            1.5.dp,
                                            Color(0xFF25F4EE),
                                            RoundedCornerShape(4.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(onClick = onSelectAudio),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            // A compact waveform-style overview keeps the music lane readable
                            // at every zoom level. These bars are a visual guide, not decoded audio.
                            Row(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 3.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(48) { index ->
                                    val level = (
                                        kotlin.math.abs(
                                            kotlin.math.sin(index * 0.73) *
                                                kotlin.math.cos(index * 0.19)
                                        ) * 0.72 + 0.18
                                    ).toFloat()
                                    Box(
                                        Modifier
                                            .width(2.dp)
                                            .fillMaxHeight(level)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color(0xFF63D8B9).copy(alpha = 0.72f))
                                    )
                                }
                            }
                            Text(
                                "♪ ${music.name}",
                                color = Color.White,
                                fontSize = 10.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .background(Color(0xB016483F), RoundedCornerShape(3.dp))
                            )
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
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "＋ Add audio",
                            color = Color(0xFFB5B5BC),
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // Fixed playhead.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(2.dp)
                .fillMaxHeight()
                .zIndex(5f)
                .background(Color.White)
        )
    }
}

/**
 * Independently positioned clip block.
 *
 * Horizontal drag is recognized separately from vertical scrolling.
 * Locked tracks cannot be moved.
 */
@Composable
private fun TrackHeaderAction(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Text(
        label,
        color = if (active) Color(0xFF25F4EE) else Color(0xFF9A9AA0),
        fontSize = 9.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 4.dp)
    )
}

@Composable
private fun TrackActionChip(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Text(
        label,
        color = tint,
        fontSize = 10.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF24242A))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    )
}

@Composable
private fun TrackClipBlock(
    placed: TimelineTrackClip,
    track: TimelineTrack,
    selected: Boolean,
    multiSelected: Boolean,
    startMs: Long,
    pxPerMs: Float,
    snapPoints: List<Long>,
    compatibleTracks: List<TimelineTrack>,
    modifier: Modifier,
    onSelect: () -> Unit,
    onMoveToTrack: (String, Long) -> Unit,
) {
    var dragDx by remember(placed.clip.id, startMs) { mutableFloatStateOf(0f) }
    var dragDy by remember(placed.clip.id, startMs) { mutableFloatStateOf(0f) }
    var snapGuideDx by remember(placed.clip.id, startMs) { mutableStateOf<Float?>(null) }

    val context = LocalContext.current
    val density = LocalDensity.current

    Box(
        modifier
            .offset { IntOffset(dragDx.roundToInt(), dragDy.roundToInt()) }
            .zIndex(if (dragDx != 0f || dragDy != 0f) 3f else 1f)
            .pointerInput(placed.clip.id, track.id, startMs, pxPerMs, track.isLocked, compatibleTracks) {
                if (!track.isLocked) {
                    detectDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(dragDx) > 2f || kotlin.math.abs(dragDy) > 2f) {
                                val proposedStart = (startMs + dragDx / pxPerMs).toLong().coerceAtLeast(0L)
                                val duration = placed.clip.outputDurationMs
                                val snapCandidates = snapPoints.flatMap { boundary ->
                                    listOf(boundary, boundary - duration)
                                }.filter { it >= 0L }
                                val snappedStart = snapCandidates
                                    .minByOrNull { kotlin.math.abs(it - proposedStart) }
                                    ?.takeIf { kotlin.math.abs(it - proposedStart) <= 120L }
                                    ?: proposedStart
                                val laneStep = with(density) { 70.dp.toPx() }
                                val currentLaneIndex = compatibleTracks.indexOfFirst { it.id == track.id }
                                val targetIndex = (currentLaneIndex + (dragDy / laneStep).roundToInt())
                                    .coerceIn(0, (compatibleTracks.size - 1).coerceAtLeast(0))
                                val target = compatibleTracks.getOrNull(targetIndex)
                                if (target != null && !target.isLocked) onMoveToTrack(target.id, snappedStart)
                            }
                            dragDx = 0f
                            dragDy = 0f
                            snapGuideDx = null
                        },
                        onDragCancel = {
                            dragDx = 0f
                            dragDy = 0f
                            snapGuideDx = null
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragDx += amount.x
                            dragDy += amount.y
                            val proposed = (startMs + dragDx / pxPerMs).toLong().coerceAtLeast(0L)
                            val duration = placed.clip.outputDurationMs
                            val candidates = snapPoints.flatMap { boundary -> listOf(boundary, boundary - duration) }
                                .filter { it >= 0L }
                            val nearest = candidates.minByOrNull { kotlin.math.abs(it - proposed) }
                            snapGuideDx = nearest
                                ?.takeIf { kotlin.math.abs(it - proposed) <= 120L }
                                ?.let { ((it - proposed) * pxPerMs) }
                        }
                    )
                }
            }
            .clickable(onClick = onSelect)
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (track.type == TimelineTrackType.Video) {
                    Color(0xFF344C78)
                } else {
                    Color(0xFF1C6B5E)
                }
            )
            .then(
                if (selected || multiSelected) {
                    Modifier.border(
                        1.5.dp,
                        if (selected) Color.White else Color(0xFF35D6C8),
                        RoundedCornerShape(5.dp)
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        snapGuideDx?.let { guide ->
            Box(
                Modifier
                    .offset { IntOffset(guide.roundToInt(), 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF35D6C8))
                    .zIndex(5f)
            )
        }
        if (track.type == TimelineTrackType.Video) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val tileWidth = 56.dp
                val count = ceil(
                    with(density) { maxWidth.toPx() } /
                        with(density) { tileWidth.toPx() }
                ).toInt().coerceIn(1, 80)
                Row(Modifier.fillMaxSize()) {
                    repeat(count) { index ->
                        val frameMs = (
                            placed.clip.trimStartMs +
                                (index * 900L * placed.clip.speed).toLong()
                        ).coerceIn(
                            placed.clip.trimStartMs,
                            (placed.clip.trimEndMs - 1L).coerceAtLeast(placed.clip.trimStartMs)
                        )
                        val request = remember(placed.clip.uri, frameMs) {
                            ImageRequest.Builder(context)
                                .data(placed.clip.uri)
                                .videoFrameMillis(frameMs)
                                .size(160)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(tileWidth)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1C6B5E))
            )
        }

        Text(
            placed.clip.name,
            color = Color.White,
            fontSize = 9.sp,
            maxLines = 1,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .background(Color.Black.copy(alpha = 0.48f), RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp, vertical = 1.dp)
        )
    }
}

/**
 * Places an item at a timeline-relative X coordinate.
 * Width is allowed to exceed the viewport.
 */
private fun Modifier.placedAt(
    widthPx: Float,
    x: Density.() -> Float
): Modifier =
    layout { measurable, constraints ->
        val width = widthPx
            .roundToInt()
            .coerceIn(1, 250_000)

        val height = constraints.maxHeight

        val placeable = measurable.measure(
            Constraints.fixed(width, height)
        )

        val density = this

        layout(constraints.maxWidth, height) {
            placeable.placeRelative(
                with(density) { x() }.roundToInt(),
                0
            )
        }
    }

@Composable
private fun ClipStrip(
    clip: Clip,
    startMs: Long,
    widthPx: Float,
    selected: Boolean,
    multiSelected: Boolean,
    position: State<Long>,
    pxPerMs: Float,
    viewportPx: Float,
    clipIndex: Int,
    snapTargets: List<Pair<Long, Int>>,
    modifier: Modifier,
    onClick: () -> Unit,
    onMovePrimary: (Int) -> Unit,
    onTrim: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var dragDx by remember(clip.id, startMs) { mutableFloatStateOf(0f) }
    var snapGuideDx by remember(clip.id, startMs) { mutableStateOf<Float?>(null) }

    val tilePx = with(density) { TileDp.toPx() }
    val tileMs = tilePx / pxPerMs
    val tileCount = ceil(widthPx / tilePx)
        .toInt()
        .coerceAtLeast(1)

    val visible by remember(
        startMs,
        pxPerMs,
        viewportPx,
        tileCount
    ) {
        derivedStateOf {
            val local = (position.value - startMs).toFloat()
            val half = viewportPx / 2f / pxPerMs

            val first = floor(
                (local - half) / tileMs
            ).toInt().coerceAtLeast(0)

            val last = ceil(
                (local + half) / tileMs
            ).toInt().coerceAtMost(tileCount - 1)

            first..last
        }
    }

    Box(
        modifier
            .offset { IntOffset(dragDx.roundToInt(), 0) }
            .zIndex(if (dragDx != 0f) 4f else 1f)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(ClipShape)
                .background(Color(0xFF2A2A2E))
                .clickable(onClick = onClick)
                .pointerInput(clip.id, widthPx, startMs, pxPerMs, snapTargets) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragDx = 0f
                            snapGuideDx = null
                        },
                        onDragEnd = {
                            if (kotlin.math.abs(dragDx) > 2f) {
                                val proposedStart = (startMs + dragDx / pxPerMs).toLong().coerceAtLeast(0L)
                                val nearest = snapTargets.minByOrNull {
                                    kotlin.math.abs(it.first - proposedStart)
                                }
                                val snapped = nearest?.takeIf {
                                    kotlin.math.abs(it.first - proposedStart) <= 120L
                                }
                                val targetIndex = snapped?.second
                                    ?: (clipIndex + (dragDx / widthPx.coerceAtLeast(1f)).roundToInt())
                                val delta = targetIndex - clipIndex
                                if (delta != 0) onMovePrimary(delta)
                            }
                            dragDx = 0f
                            snapGuideDx = null
                        },
                        onDragCancel = {
                            dragDx = 0f
                            snapGuideDx = null
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        dragDx += dragAmount
                        val proposedStart = (startMs + dragDx / pxPerMs).toLong().coerceAtLeast(0L)
                        val nearest = snapTargets.minByOrNull {
                            kotlin.math.abs(it.first - proposedStart)
                        }
                        snapGuideDx = nearest?.takeIf {
                            kotlin.math.abs(it.first - proposedStart) <= 120L
                        }?.let { (it.first - startMs) * pxPerMs - dragDx }
                    }
                }
        ) {
            for (index in visible) {
                key(index) {
                    val sourceMs = (
                        clip.trimStartMs +
                            ((index + 0.5f) * tileMs * clip.speed).toLong()
                    ).coerceIn(
                        clip.trimStartMs,
                        (clip.trimEndMs - 1)
                            .coerceAtLeast(clip.trimStartMs)
                    )

                    val request = remember(clip.uri, sourceMs) {
                        ImageRequest.Builder(context)
                            .data(clip.uri)
                            .videoFrameMillis(sourceMs)
                            .size(200)
                            .build()
                    }

                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (index * tilePx).roundToInt(),
                                    0
                                )
                            }
                            .size(TileDp)
                    )
                }
            }

            val label = buildString {
                append(formatDuration(clip.outputDurationMs))

                if (clip.speed != 1f) {
                    append(" · ").append(formatSpeed(clip.speed))
                }

                if (clip.volume == 0f) {
                    append(" · muted")
                }

                if (clip.look != Look()) {
                    append(" · FX")
                }
            }

            Text(
                label,
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .background(
                        Color.Black.copy(alpha = 0.55f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        snapGuideDx?.let { guide ->
            Box(
                Modifier
                    .offset { IntOffset(guide.roundToInt(), 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .zIndex(5f)
                    .background(Color(0xFF35D6C8))
            )
        }

        if (selected || multiSelected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(
                        if (selected) 2.5.dp else 2.dp,
                        if (selected) Color(0xFF25F4EE) else Color(0xFF35D6C8),
                        ClipShape
                    )
                    .background(
                        if (selected) Color(0xFF25F4EE).copy(alpha = 0.045f)
                        else Color.Transparent,
                        ClipShape
                    )
            )
        }

        if (selected) {
            TrimHandles(
                clip = clip,
                widthPx = widthPx,
                pxPerMs = pxPerMs,
                onTrim = onTrim
            )
        }
    }
}

/**
 * Large invisible hit areas make trim handles easier to grab.
 * The visible white grip remains narrow.
 *
 * Trimming is committed when the user releases the handle.
 */
@Composable
private fun BoxScope.TrimHandles(
    clip: Clip,
    widthPx: Float,
    pxPerMs: Float,
    onTrim: (Long, Long) -> Unit,
) {
    val density = LocalDensity.current
    val handleTouchWidth = minOf(
        TrimTouchWidth,
        with(density) { (widthPx / 2f).coerceAtLeast(1f).toDp() }
    )

    val safeSpeed = clip.speed.coerceAtLeast(0.1f)
    val safePxPerMs = pxPerMs.coerceAtLeast(0.000001f)

    val minWidthPx = 500f * safePxPerMs / safeSpeed

    var leftDx by remember(
        clip.id,
        clip.trimStartMs,
        clip.trimEndMs,
        pxPerMs
    ) {
        mutableFloatStateOf(0f)
    }

    var rightDx by remember(
        clip.id,
        clip.trimStartMs,
        clip.trimEndMs,
        pxPerMs
    ) {
        mutableFloatStateOf(0f)
    }

    fun sourceMs(px: Float): Long {
        return (
            px / safePxPerMs * safeSpeed
        ).toLong()
    }

    // Snap trim endpoints to a 100 ms source-time grid when close enough.
    // The threshold is deliberately small so normal fine trimming remains possible.
    fun snappedDeltaPx(rawPx: Float, originalEndpointMs: Long): Float {
        val rawDeltaMs = sourceMs(rawPx)
        val proposedMs = (originalEndpointMs + rawDeltaMs)
            .coerceIn(0L, clip.sourceDurationMs)
        val gridMs = 100L
        val snappedMs = (
            ((proposedMs + gridMs / 2L) / gridMs) * gridMs
        ).coerceIn(0L, clip.sourceDurationMs)
        return if (kotlin.math.abs(snappedMs - proposedMs) <= 45L) {
            ((snappedMs - originalEndpointMs) / safeSpeed * safePxPerMs)
        } else {
            rawPx
        }
    }

    // Dark overlay for the trimmed left region.
    if (leftDx > 0f) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(with(density) { leftDx.toDp() })
                .fillMaxHeight()
                .zIndex(2f)
                .background(Color.Black.copy(alpha = 0.6f))
        )
    }

    // Dark overlay for the trimmed right region.
    if (rightDx < 0f) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(with(density) { (-rightDx).toDp() })
                .fillMaxHeight()
                .zIndex(2f)
                .background(Color.Black.copy(alpha = 0.6f))
        )
    }

    // Live trim readout: update while the user is dragging either edge.
    if (leftDx != 0f || rightDx != 0f) {
        val previewStart = (
            clip.trimStartMs + sourceMs(leftDx)
        ).coerceAtLeast(0L)
        val previewEnd = (
            clip.trimEndMs + sourceMs(rightDx)
        ).coerceIn(previewStart + 1L, clip.sourceDurationMs)
        val previewDuration = (
            (previewEnd - previewStart) / safeSpeed
        ).toLong()

        Text(
            "IN ${formatDuration(previewStart)}  ·  OUT ${formatDuration(previewEnd)}  ·  ${formatDuration(previewDuration)}",
            color = Color.White,
            fontSize = 9.sp,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(3f)
                .padding(top = 3.dp)
                .background(
                    Color.Black.copy(alpha = 0.78f),
                    RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }

    // Cyan alignment guides make the active trim boundary easy to see.
    if (leftDx != 0f) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(leftDx.roundToInt(), 0) }
                .width(2.dp)
                .fillMaxHeight()
                .zIndex(3f)
                .background(Color(0xFF35D6C8))
        )
    }
    if (rightDx != 0f) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset { IntOffset(rightDx.roundToInt(), 0) }
                .width(2.dp)
                .fillMaxHeight()
                .zIndex(3f)
                .background(Color(0xFF35D6C8))
        )
    }

    val leftShape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp
    )

    val rightShape = RoundedCornerShape(
        topEnd = 6.dp,
        bottomEnd = 6.dp
    )

    // LEFT trim handle: 48dp touch area, 8dp visible grip.
    Box(
        Modifier
            .align(Alignment.CenterStart)
            .offset {
                IntOffset(leftDx.roundToInt(), 0)
            }
            .width(handleTouchWidth)
            .fillMaxHeight()
            .zIndex(4f)
            .pointerInput(
                clip.id,
                clip.trimStartMs,
                clip.trimEndMs,
                pxPerMs
            ) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val newStart = (
                            clip.trimStartMs + sourceMs(leftDx)
                        ).coerceAtLeast(0L)

                        onTrim(
                            newStart,
                            clip.trimEndMs
                        )
                    },
                    onDragCancel = {
                        leftDx = 0f
                    }
                ) { change, dx ->
                    change.consume()

                    val minDx = -(
                        clip.trimStartMs / safeSpeed * safePxPerMs
                    )

                    val maxDx = (
                        widthPx - minWidthPx
                    ).coerceAtLeast(minDx)

                    val rawDx = (leftDx + dx).coerceIn(minDx, maxDx)
                    leftDx = snappedDeltaPx(rawDx, clip.trimStartMs)
                        .coerceIn(minDx, maxDx)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .width(TrimVisualWidth)
                .fillMaxHeight()
                .padding(vertical = 9.dp)
                .background(Color(0xFF25F4EE), leftShape)
        )
    }

    // RIGHT trim handle: 48dp touch area, 8dp visible grip.
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .offset {
                IntOffset(rightDx.roundToInt(), 0)
            }
            .width(handleTouchWidth)
            .fillMaxHeight()
            .zIndex(4f)
            .pointerInput(
                clip.id,
                clip.trimStartMs,
                clip.trimEndMs,
                pxPerMs
            ) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val newEnd = (
                            clip.trimEndMs + sourceMs(rightDx)
                        ).coerceAtMost(clip.sourceDurationMs)

                        onTrim(
                            clip.trimStartMs,
                            newEnd
                        )
                    },
                    onDragCancel = {
                        rightDx = 0f
                    }
                ) { change, dx ->
                    change.consume()

                    val maxDx = (
                        (clip.sourceDurationMs - clip.trimEndMs) /
                            safeSpeed * safePxPerMs
                    ).coerceAtLeast(0f)

                    val minDx = -(
                        widthPx - minWidthPx
                    ).coerceAtMost(widthPx)

                    val rawDx = (rightDx + dx).coerceIn(minDx, maxDx)
                    rightDx = snappedDeltaPx(rawDx, clip.trimEndMs)
                        .coerceIn(minDx, maxDx)
                }
            },
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            Modifier
                .width(TrimVisualWidth)
                .fillMaxHeight()
                .padding(vertical = 9.dp)
                .background(Color(0xFF25F4EE), rightShape)
        )
    }
}

private val RulerSteps = longArrayOf(
    500,
    1_000,
    2_000,
    5_000,
    10_000,
    15_000,
    30_000,
    60_000,
    120_000,
    300_000
)

/**
 * Time ruler.
 *
 * Scrubbing and pinch zoom are isolated here instead of being attached
 * to the entire timeline container. Vertical movement is not consumed,
 * allowing the parent verticalScroll to handle it.
 */
@Composable
private fun TimeRuler(
    position: State<Long>,
    pxPerMs: Float,
    totalMs: Long,
    modifier: Modifier,
    onZoom: (Float) -> Unit,
    onScrubStart: () -> Unit,
    onScrubBy: (Float) -> Unit,
    onScrubEnd: () -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)

    val style = remember {
        TextStyle(
            color = Color(0xFF9A9AA0),
            fontSize = 10.sp
        )
    }

    val density = LocalDensity.current
    val safePxPerMs = pxPerMs.coerceAtLeast(0.000001f)

    val minGapPx = with(density) { 64.dp.toPx() }

    val stepMs = RulerSteps.firstOrNull {
        it * safePxPerMs >= minGapPx
    } ?: RulerSteps.last()

    Canvas(
        modifier.pointerInput(
            safePxPerMs,
            onZoom,
            onScrubStart,
            onScrubBy,
            onScrubEnd
        ) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)

                onScrubStart()

                try {
                    // A tap seeks to the time currently underneath the finger.
                    // The playhead remains fixed at the viewport centre.
                    val seekDeltaMs = (
                        size.width / 2f - down.position.x
                    ) / safePxPerMs
                    if (seekDeltaMs.isFinite() && seekDeltaMs != 0f) {
                        onScrubBy(seekDeltaMs)
                    }
                    do {
                        val event = awaitPointerEvent()

                        val zoom = event.calculateZoom()

                        if (zoom.isFinite() && zoom != 1f) {
                            onZoom(zoom)
                        }

                        val pan = event.calculatePan()

                        if (pan.x != 0f) {
                            onScrubBy(-pan.x / safePxPerMs)
                        }

                        // Do not consume vertical movement.
                        // This allows the parent verticalScroll to work.
                    } while (event.changes.any { it.pressed })
                } finally {
                    onScrubEnd()
                }
            }
        }
    ) {
        val center = size.width / 2f
        val currentPosition = position.value

        val halfMs = (
            center / safePxPerMs
        ).toLong() + stepMs

        var time = (
            currentPosition - halfMs
        ).coerceAtLeast(0L) / stepMs * stepMs

        while (
            time <= currentPosition + halfMs &&
            time <= totalMs
        ) {
            val x = center +
                (time - currentPosition) * safePxPerMs

            drawLine(
                color = Color(0xFF55555A),
                start = Offset(
                    x,
                    size.height - 6.dp.toPx()
                ),
                end = Offset(
                    x,
                    size.height
                ),
                strokeWidth = 1.dp.toPx()
            )

            if (
                x >= 0f &&
                x <= size.width - 44.dp.toPx()
            ) {
                drawText(
                    measurer,
                    formatDuration(time),
                    topLeft = Offset(
                        x + 3.dp.toPx(),
                        0f
                    ),
                    style = style
                )
            }

            time += stepMs
        }
    }
}
