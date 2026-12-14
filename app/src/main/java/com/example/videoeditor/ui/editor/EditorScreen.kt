@file:OptIn(UnstableApi::class)

package com.example.videoeditor.ui.editor

import android.graphics.Bitmap
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.videoeditor.R
import com.example.videoeditor.domain.editing.TextAnimations
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.editor.TextBitmapRenderer
import com.example.videoeditor.domain.editing.TimelineOps
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.ui.common.formatDuration

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    onAddClips: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val positionState = viewModel.position.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val view = LocalView.current
    var dpPerSecond by rememberSaveable { mutableFloatStateOf(40f) }

    val leave = {
        viewModel.saveNow()
        onBack()
    }

    LaunchedEffect(Unit) { viewModel.open() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.pause()
        viewModel.saveNow()
    }
    DisposableEffect(Unit) { onDispose { viewModel.pause() } }
    BackHandler { if (state.panel != EditorPanel.None) viewModel.closePanel() else leave() }

    // One position update per display frame while playing keeps the playhead perfectly smooth.
    LaunchedEffect(state.isPlaying) {
        if (state.isPlaying) {
            while (true) {
                withFrameNanos { }
                viewModel.refreshPosition()
            }
        } else {
            viewModel.refreshPosition()
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    // Keep the screen awake while exporting so the process is not suspended mid-export.
    val exporting = state.export is ExportState.Running || state.export is ExportState.Saving
    DisposableEffect(exporting) {
        view.keepScreenOn = exporting
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
    ) {
        if (state.isLoading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    resolutionLabel = state.resolution.label,
                    canExport = state.project.clips.isNotEmpty(),
                    onClose = leave,
                    onSave = { viewModel.saveNow(manual = true) },
                    onToggleResolution = {
                        val all = ExportResolution.entries
                        viewModel.setResolution(all[(all.indexOf(state.resolution) + 1) % all.size])
                    },
                    onExport = viewModel::openExportDialog,
                )

                val visibleTexts by remember(state.project.texts) {
                    derivedStateOf {
                        val p = positionState.value
                        state.project.texts.filter { p >= it.startMs && p < it.endMs }
                    }
                }
                // The preview shows the colour look of the clip under the playhead.
                val currentLook by remember(state.project.clips) {
                    derivedStateOf {
                        val clips = state.project.clips
                        val i = TimelineOps.locate(clips, positionState.value)?.first ?: clips.lastIndex
                        clips.getOrNull(i)?.look ?: Look()
                    }
                }
                PreviewArea(
                    player = viewModel.player,
                    ratio = state.project.frameRatio(),
                    look = currentLook,
                    allTexts = state.project.texts,
                    visibleTexts = visibleTexts,
                    selectedTextId = state.selectedTextId,
                    position = positionState,
                    onTextPress = viewModel::beginTextDrag,
                    onTextTransform = viewModel::transformText,
                    modifier = Modifier.weight(1f),
                )

                TransportRow(
                    position = positionState,
                    totalMs = state.project.totalDurationMs,
                    isPlaying = state.isPlaying,
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    onPlay = viewModel::togglePlay,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                )

                Timeline(
                    project = state.project,
                    selectedClipId = state.selectedClipId,
                    selectedTextId = state.selectedTextId,
                    musicSelected = state.panel == EditorPanel.Audio,
                    position = positionState,
                    dpPerSecond = dpPerSecond,
                    onZoom = { z -> dpPerSecond = (dpPerSecond * z).coerceIn(6f, 200f) },
                    onScrubStart = viewModel::scrubStart,
                    onScrubBy = viewModel::scrubBy,
                    onScrubEnd = viewModel::scrubEnd,
                    onSelectClip = viewModel::selectClip,
                    onSelectText = viewModel::selectText,
                    onSelectAudio = { viewModel.openPanel(EditorPanel.Audio) },
                    onTrim = viewModel::setTrim,
                    onAddClips = onAddClips,
                    modifier = Modifier.height(150.dp),
                )

                if (state.panel == EditorPanel.None) {
                    ToolBar(state, viewModel)
                } else {
                    ToolPanel(state, viewModel)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (state.showExportDialog) {
        ExportDialog(
            export = state.export,
            resolution = state.resolution,
            onResolution = viewModel::setResolution,
            onStart = viewModel::startExport,
            onCancel = viewModel::cancelExport,
            onClose = viewModel::closeExportDialog,
        )
    }
}

@Composable
private fun TopBar(
    resolutionLabel: String,
    canExport: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onToggleResolution: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
        IconButton(onClick = onSave, enabled = canExport) { Icon(Icons.Filled.Save, contentDescription = "Save project") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onToggleResolution) { Text(resolutionLabel, color = Color(0xFFD0D0D5)) }
        Spacer(Modifier.width(4.dp))
        Button(
            onClick = onExport,
            enabled = canExport,
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        ) { Text("Export", fontWeight = FontWeight.SemiBold) }
    }
}

/** Everything that changes how a text looks, except where and when it is shown. */
private fun TextItem.renderKey() = copy(
    startMs = 0L, endMs = 0L, x = 0f, y = 0f, rotation = 0f, opacity = 1f,
    animIn = TextAnim.None, animOut = TextAnim.None,
)

@Composable
private fun PreviewArea(
    player: Player,
    ratio: Float,
    look: Look,
    allTexts: List<TextItem>,
    visibleTexts: List<TextItem>,
    selectedTextId: String?,
    position: State<Long>,
    onTextPress: (String) -> Unit,
    onTextTransform: (String, Float, Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // The frame takes the shape of the chosen aspect ratio; the video is letterboxed inside it.
        BoxWithConstraints(
            Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .aspectRatio(ratio.coerceIn(0.25f, 4f))
                .background(Color.Black)
        ) {
            val frameW = constraints.maxWidth.coerceAtLeast(1)
            val frameH = constraints.maxHeight.coerceAtLeast(1)
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.preview_player, null, false) as PlayerView).apply {
                        // No black flash when the playlist is rebuilt after an edit.
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        this.player = player
                    }
                },
                update = { applyLook(it, look) },
                modifier = Modifier.fillMaxSize(),
            )

            // Text is drawn from the very same renderer the export uses, so what you see is what you get.
            // Bitmaps are only rebuilt when a text's look changes, never while it is dragged or animated.
            val cache = remember { HashMap<String, Pair<Any, Bitmap>>() }
            val bitmaps: Map<String, Bitmap> = remember(allTexts.map { it.renderKey() }, frameW, frameH) {
                val out = HashMap<String, Bitmap>()
                allTexts.filter { it.text.isNotBlank() }.forEach { t ->
                    val key: Any = Triple(t.renderKey(), frameW, frameH)
                    val cached = cache[t.id]
                    val bmp = if (cached != null && cached.first == key) cached.second
                    else TextBitmapRenderer.renderTight(t, frameW, frameH).also { cache[t.id] = key to it }
                    out[t.id] = bmp
                }
                cache.keys.retainAll(out.keys)
                out
            }

            visibleTexts.forEach { t ->
                val bmp = bitmaps[t.id]
                if (bmp != null) {
                    key(t.id) {
                        PreviewTextLayer(t, bmp, t.id == selectedTextId, frameW.toFloat(), frameH.toFloat(), position)
                    }
                }
            }

            // Touch layer: tap a text to select it; drag, pinch and twist to move, resize and rotate it.
            val visibleState = rememberUpdatedState(visibleTexts)
            val bitmapsState = rememberUpdatedState(bitmaps)
            val selectedState = rememberUpdatedState(selectedTextId)
            val pressState = rememberUpdatedState(onTextPress)
            val transformState = rememberUpdatedState(onTextTransform)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(frameW, frameH) {
                        val slop = 16.dp.toPx()
                        fun findHit(p: Offset): String? {
                            for (t in visibleState.value.asReversed()) {
                                val b = bitmapsState.value[t.id] ?: continue
                                val dx = p.x - t.x * frameW
                                val dy = p.y - t.y * frameH
                                val rad = Math.toRadians(-t.rotation.toDouble())
                                val rx = dx * cos(rad) - dy * sin(rad)
                                val ry = dx * sin(rad) + dy * cos(rad)
                                if (abs(rx) <= b.width / 2f + slop && abs(ry) <= b.height / 2f + slop) return t.id
                            }
                            return null
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val hit = findHit(down.position)
                            if (hit != null) pressState.value(hit)
                            do {
                                val event = awaitPointerEvent()
                                // A second finger can transform the selected text even if it started elsewhere.
                                val target = hit ?: if (event.changes.size >= 2) selectedState.value else null
                                if (target != null) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val rotation = event.calculateRotation()
                                    if (zoom != 1f || rotation != 0f || pan != Offset.Zero) {
                                        transformState.value(target, pan.x / frameW, pan.y / frameH, zoom, rotation)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            )
        }
    }
}

@Composable
private fun BoxScope.PreviewTextLayer(
    t: TextItem,
    bmp: Bitmap,
    selected: Boolean,
    frameW: Float,
    frameH: Float,
    position: State<Long>,
) {
    val density = LocalDensity.current
    val image = remember(bmp) { bmp.asImageBitmap() }
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset((t.x * frameW - bmp.width / 2f).roundToInt(), (t.y * frameH - bmp.height / 2f).roundToInt()) }
            .requiredSize(with(density) { bmp.width.toDp() }, with(density) { bmp.height.toDp() })
            .graphicsLayer {
                // Read in the draw phase: the animation follows the playhead without recomposing.
                val a = TextAnimations.evaluate(t, position.value)
                alpha = a.alpha
                scaleX = a.scale
                scaleY = a.scale
                translationY = a.offsetY * frameH
                rotationZ = t.rotation
            }
    ) {
        Image(bitmap = image, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        if (selected) Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.9f)))
    }
}

@Composable
private fun TransportRow(
    position: State<Long>,
    totalMs: Long,
    isPlaying: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onPlay: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimeLabel(position, totalMs, Modifier.weight(1f))
        FilledIconButton(
            onClick = onPlay,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
        ) {
            Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play")
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (canUndo) Color.White else Color(0xFF5A5A60))
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (canRedo) Color.White else Color(0xFF5A5A60))
            }
        }
    }
}

/** Separate composable so the per-frame time change only recomposes this label. */
@Composable
private fun TimeLabel(position: State<Long>, totalMs: Long, modifier: Modifier = Modifier) {
    Text(
        text = "${formatDuration(position.value)} / ${formatDuration(totalMs)}",
        color = Color(0xFFD0D0D5),
        fontSize = 13.sp,
        modifier = modifier,
    )
}
