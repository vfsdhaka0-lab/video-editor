@file:OptIn(UnstableApi::class)

package com.example.videoeditor.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.videoeditor.R
import com.example.videoeditor.domain.editing.TextAnimations
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.editing.Transitions
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TimelineTrackType
import com.example.videoeditor.editor.StickerBitmapRenderer
import com.example.videoeditor.editor.TextBitmapRenderer
import com.example.videoeditor.ui.common.formatDuration
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    onAddClips: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val positionState = viewModel.position.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val view = LocalView.current
    var dpPerSecond by rememberSaveable { mutableFloatStateOf(40f) }

    val leave = {
        viewModel.saveNow()
        onBack()
    }

    // Export keeps running in the background; the notification needs permission on Android 13+.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.startExport()
    }
    val startExport = {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else viewModel.startExport()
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

    // Keep the screen awake while the export dialog is showing progress.
    val exporting = state.export is ExportState.Running || state.export is ExportState.Saving
    DisposableEffect(exporting && state.showExportDialog) {
        view.keepScreenOn = exporting && state.showExportDialog
        onDispose { view.keepScreenOn = false }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0E))
            .systemBarsPadding()
            .imePadding()
    ) {
        // Allocate the screen like a mobile editing workstation: compact stage,
        // generous timeline, and a persistent tool dock.
        val workspaceHeight = maxHeight
        val panelOpen = state.panel != EditorPanel.None
        // When a tool is open, reclaim space from the preview and timeline so the
        // controls, editing panel and persistent dock all remain visible together.
        val previewStageHeight = (
            workspaceHeight * if (panelOpen) 0.30f else 0.40f
        ).coerceIn(if (panelOpen) 132.dp else 170.dp, if (panelOpen) 260.dp else 360.dp)
        val timelineHeight = (
            workspaceHeight * if (panelOpen) 0.22f else 0.28f
        ).coerceIn(if (panelOpen) 112.dp else 184.dp, if (panelOpen) 190.dp else 248.dp)
        val toolPanelMaxHeight = (workspaceHeight * 0.22f).coerceIn(112.dp, 184.dp)

        if (state.isLoading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            Column(Modifier.fillMaxSize()) {
                val exportPercent = when (val e = state.export) {
                    is ExportState.Running -> (e.progress * 100).toInt()
                    ExportState.Saving -> 100
                    else -> null
                }
                TopBar(
                    resolutionLabel = state.resolution.label,
                    canExport = state.project.clips.isNotEmpty(),
                    exportPercent = if (state.showExportDialog) null else exportPercent,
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
                val visibleStickers by remember(state.project.stickers) {
                    derivedStateOf {
                        val p = positionState.value
                        state.project.stickers.filter { p >= it.startMs && p < it.endMs }
                    }
                }
                PreviewArea(
                    player = viewModel.player,
                    ratio = state.project.frameRatio(),
                    clips = state.project.clips,
                    position = positionState,
                    allTexts = state.project.texts,
                    visibleTexts = visibleTexts,
                    selectedTextId = state.selectedTextId,
                    allStickers = state.project.stickers,
                    visibleStickers = visibleStickers,
                    selectedStickerId = state.selectedStickerId,
                    onTextPress = viewModel::beginTextDrag,
                    onTextTransform = viewModel::transformText,
                    onStickerPress = viewModel::beginStickerDrag,
                    onStickerTransform = viewModel::transformSticker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewStageHeight),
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
                    selectedStickerId = state.selectedStickerId,
                    musicSelected = state.panel == EditorPanel.Audio,
                    position = positionState,
                    dpPerSecond = dpPerSecond,
                    onZoom = { z -> dpPerSecond = (dpPerSecond * z).coerceIn(6f, 200f) },
                    onScrubStart = viewModel::scrubStart,
                    onScrubBy = viewModel::scrubBy,
                    onScrubEnd = viewModel::scrubEnd,
                    onSelectClip = viewModel::selectClip,
                    onSelectText = viewModel::selectText,
                    onSelectSticker = viewModel::selectSticker,
                    onTrimText = viewModel::trimText,
                    onTrimSticker = viewModel::trimSticker,
                    onOpenTransition = viewModel::openTransitionFor,
                    onSelectAudio = { viewModel.openPanel(EditorPanel.Audio) },
                    onTrim = viewModel::setTrim,
                    onAddClips = onAddClips,
                    onAddVideoTrack = { viewModel.addTimelineTrack(TimelineTrackType.Video) },
                    onAddAudioTrack = { viewModel.addTimelineTrack(TimelineTrackType.Audio) },
                    onAddSelectedClipToTrack = viewModel::copySelectedClipToTrack,
                    onMoveTimelineClip = viewModel::moveTimelineClip,
                    onMovePrimaryClip = viewModel::movePrimaryClip,
                    onRemoveTimelineTrack = viewModel::removeTimelineTrack,
                    onToggleTimelineTrackLock = viewModel::setTimelineTrackLocked,
                    onToggleTimelineTrackHidden = viewModel::setTimelineTrackHidden,
                    onToggleTimelineTrackMuted = viewModel::setTimelineTrackMuted,
                    onDeleteClips = viewModel::deleteClips,
                    onDuplicateClips = viewModel::duplicateClips,
                    onCopyClips = viewModel::copyClips,
                    onPasteClips = viewModel::pasteClips,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(timelineHeight)
                        .background(Color(0xFF111115)),
                )

                if (state.panel != EditorPanel.None) {
                    ToolPanel(state, viewModel, toolPanelMaxHeight)
                }
                // Keep the category dock visible while a tool panel is open,
                // matching the persistent bottom navigation in mobile editors.
                ToolBar(state, viewModel)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
    }

    if (state.showExportDialog) {
        ExportDialog(
            export = state.export,
            resolution = state.resolution,
            onResolution = viewModel::setResolution,
            onStart = startExport,
            onCancel = viewModel::cancelExport,
            onHide = viewModel::hideExportDialog,
            onClose = viewModel::closeExportDialog,
        )
    }
}

@Composable
private fun TopBar(
    resolutionLabel: String,
    canExport: Boolean,
    exportPercent: Int?,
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
        if (exportPercent != null) {
            // An export is running in the background: tap to see it.
            FilledTonalButton(
                onClick = onExport,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) { Text("Exporting $exportPercent%", fontSize = 12.sp) }
        } else {
            TextButton(onClick = onToggleResolution) { Text(resolutionLabel, color = Color(0xFFD0D0D5)) }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onExport,
                enabled = canExport,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00D6C8),
                    contentColor = Color(0xFF061313),
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
            ) { Text("Export", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Everything that changes how a text looks, except where and when it is shown. */
private fun TextItem.renderKey() = copy(
    startMs = 0L, endMs = 0L, x = 0f, y = 0f, rotation = 0f, opacity = 1f,
    animIn = TextAnim.None, animOut = TextAnim.None,
)

private fun StickerItem.renderKey() = copy(startMs = 0L, endMs = 0L, x = 0f, y = 0f, rotation = 0f, opacity = 1f)

/** Something on the preview that can be touched: a text or a sticker. */
private data class PreviewTarget(val id: String, val sticker: Boolean)

@Composable
private fun PreviewArea(
    player: Player,
    ratio: Float,
    clips: List<Clip>,
    position: State<Long>,
    allTexts: List<TextItem>,
    visibleTexts: List<TextItem>,
    selectedTextId: String?,
    allStickers: List<StickerItem>,
    visibleStickers: List<StickerItem>,
    selectedStickerId: String?,
    onTextPress: (String) -> Unit,
    onTextTransform: (String, Float, Float, Float, Float) -> Unit,
    onStickerPress: (String) -> Unit,
    onStickerTransform: (String, Float, Float, Float, Float) -> Unit,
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
            val density = LocalDensity.current

            // The clip under the playhead decides rotation, crop and colour. It only changes when the
            // playhead crosses into another clip, so this does not recompose every frame.
            val currentClip by remember(clips) {
                derivedStateOf {
                    val i = TimelineOps.locate(clips, position.value)?.first ?: clips.lastIndex
                    clips.getOrNull(i)
                }
            }
            val clip = currentClip
            val rotation = clip?.rotation ?: 0
            val mirror = clip?.mirror ?: false
            val zoom = (clip?.zoom ?: 1f).coerceAtLeast(1f)
            val half = 1f / zoom
            val cropX = (clip?.panX ?: 0f) * (1f - half)
            val cropY = (clip?.panY ?: 0f) * (1f - half)
            val rotated = rotation % 180 != 0

            // Size the video so that, after rotating it, it fits the frame exactly like the export does.
            val shownW = if (rotated) clip?.height ?: 0 else clip?.width ?: 0
            val shownH = if (rotated) clip?.width ?: 0 else clip?.height ?: 0
            val boxW: Float
            val boxH: Float
            if (shownW > 0 && shownH > 0) {
                val fit = min(frameW.toFloat() / shownW, frameH.toFloat() / shownH)
                boxW = shownW * fit
                boxH = shownH * fit
            } else {
                boxW = frameW.toFloat()
                boxH = frameH.toFloat()
            }
            val preW = if (rotated) boxH else boxW
            val preH = if (rotated) boxW else boxH

            Box(
                Modifier
                    .align(Alignment.Center)
                    .requiredSize(with(density) { preW.coerceAtLeast(1f).toDp() }, with(density) { preH.coerceAtLeast(1f).toDp() })
                    .graphicsLayer {
                        // Read in the draw phase: transitions follow the playhead without recomposing.
                        val ts = Transitions.stateAt(clips, position.value)
                        rotationZ = rotation.toFloat()
                        scaleX = (if (mirror) -1f else 1f) * ts.scale
                        scaleY = ts.scale
                        translationX = ts.offsetX * frameW
                        alpha = ts.alpha
                    }
            ) {
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    AndroidView(
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.preview_player, null, false) as PlayerView).apply {
                                // No black flash when the playlist is rebuilt after an edit.
                                setKeepContentOnPlayerReset(true)
                                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                this.player = player
                            }
                        },
                        update = { applyLook(it, clip?.look ?: com.example.videoeditor.domain.model.Look()) },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Zoom into the chosen window (crop happens before mirror and rotation).
                                scaleX = zoom
                                scaleY = zoom
                                translationX = -cropX * (preW / 2f) * zoom
                                translationY = cropY * (preH / 2f) * zoom
                            },
                    )
                }
            }

            // Stickers and text are drawn from the very same renderers the export uses, so what you
            // see is what you get. Bitmaps are only rebuilt when the look changes, not while dragging.
            val textCache = remember { HashMap<String, Pair<Any, Bitmap>>() }
            val textBitmaps: Map<String, Bitmap> = remember(allTexts.map { it.renderKey() }, frameW, frameH) {
                val out = HashMap<String, Bitmap>()
                allTexts.filter { it.text.isNotBlank() }.forEach { t ->
                    val key: Any = Triple(t.renderKey(), frameW, frameH)
                    val cached = textCache[t.id]
                    out[t.id] = if (cached != null && cached.first == key) cached.second
                    else TextBitmapRenderer.renderTight(t, frameW, frameH).also { textCache[t.id] = key to it }
                }
                textCache.keys.retainAll(out.keys)
                out
            }
            val stickerCache = remember { HashMap<String, Pair<Any, Bitmap>>() }
            val stickerBitmaps: Map<String, Bitmap> = remember(allStickers.map { it.renderKey() }, frameW) {
                val out = HashMap<String, Bitmap>()
                allStickers.forEach { st ->
                    val key: Any = Pair(st.renderKey(), frameW)
                    val cached = stickerCache[st.id]
                    out[st.id] = if (cached != null && cached.first == key) cached.second
                    else StickerBitmapRenderer.renderTight(st, frameW).also { stickerCache[st.id] = key to it }
                }
                stickerCache.keys.retainAll(out.keys)
                out
            }

            visibleStickers.forEach { st ->
                val bmp = stickerBitmaps[st.id]
                if (bmp != null) {
                    key(st.id) {
                        StickerOverlayLayer(
                            bmp, st.x, st.y, st.rotation, st.id == selectedStickerId, frameW.toFloat(), frameH.toFloat(),
                        ) { st.opacity }
                    }
                }
            }
            visibleTexts.forEach { t ->
                val bmp = textBitmaps[t.id]
                if (bmp != null) {
                    key(t.id) {
                        OverlayLayer(
                            bmp, t.x, t.y, t.rotation, t.id == selectedTextId, frameW.toFloat(), frameH.toFloat(),
                            animated = { TextAnimations.evaluate(t, position.value) },
                        )
                    }
                }
            }

            // Touch layer: tap a text or sticker to select it; drag, pinch and twist to move, resize and rotate.
            val visibleTextsState = rememberUpdatedState(visibleTexts)
            val visibleStickersState = rememberUpdatedState(visibleStickers)
            val textBitmapsState = rememberUpdatedState(textBitmaps)
            val stickerBitmapsState = rememberUpdatedState(stickerBitmaps)
            val selectedTextState = rememberUpdatedState(selectedTextId)
            val selectedStickerState = rememberUpdatedState(selectedStickerId)
            val textPress = rememberUpdatedState(onTextPress)
            val textTransform = rememberUpdatedState(onTextTransform)
            val stickerPress = rememberUpdatedState(onStickerPress)
            val stickerTransform = rememberUpdatedState(onStickerTransform)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(frameW, frameH) {
                        val slop = 16.dp.toPx()
                        fun inside(p: Offset, x: Float, y: Float, rotationDeg: Float, bmp: Bitmap): Boolean {
                            val dx = p.x - x * frameW
                            val dy = p.y - y * frameH
                            val rad = Math.toRadians(-rotationDeg.toDouble())
                            val rx = dx * cos(rad) - dy * sin(rad)
                            val ry = dx * sin(rad) + dy * cos(rad)
                            return abs(rx) <= bmp.width / 2f + slop && abs(ry) <= bmp.height / 2f + slop
                        }
                        fun findHit(p: Offset): PreviewTarget? {
                            for (t in visibleTextsState.value.asReversed()) {
                                val b = textBitmapsState.value[t.id] ?: continue
                                if (inside(p, t.x, t.y, t.rotation, b)) return PreviewTarget(t.id, false)
                            }
                            for (st in visibleStickersState.value.asReversed()) {
                                val b = stickerBitmapsState.value[st.id] ?: continue
                                if (inside(p, st.x, st.y, st.rotation, b)) return PreviewTarget(st.id, true)
                            }
                            return null
                        }
                        fun selectedTarget(): PreviewTarget? =
                            selectedStickerState.value?.let { PreviewTarget(it, true) }
                                ?: selectedTextState.value?.let { PreviewTarget(it, false) }

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val hit = findHit(down.position)
                            if (hit != null) {
                                if (hit.sticker) stickerPress.value(hit.id) else textPress.value(hit.id)
                            }
                            do {
                                val event = awaitPointerEvent()
                                // A second finger can transform the selected item even if it started elsewhere.
                                val target = hit ?: if (event.changes.size >= 2) selectedTarget() else null
                                if (target != null) {
                                    val zoomChange = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val rotationChange = event.calculateRotation()
                                    if (zoomChange != 1f || rotationChange != 0f || pan != Offset.Zero) {
                                        val dx = pan.x / frameW
                                        val dy = pan.y / frameH
                                        if (target.sticker) stickerTransform.value(target.id, dx, dy, zoomChange, rotationChange)
                                        else textTransform.value(target.id, dx, dy, zoomChange, rotationChange)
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

/** One text or sticker bitmap placed on the preview frame. [animated] is read while drawing. */
@Composable
private fun BoxScope.OverlayLayer(
    bmp: Bitmap,
    x: Float,
    y: Float,
    rotationDeg: Float,
    selected: Boolean,
    frameW: Float,
    frameH: Float,
    animated: () -> com.example.videoeditor.domain.editing.TextAnimState,
) {
    val density = LocalDensity.current
    val image = remember(bmp) { bmp.asImageBitmap() }
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset((x * frameW - bmp.width / 2f).roundToInt(), (y * frameH - bmp.height / 2f).roundToInt()) }
            .requiredSize(with(density) { bmp.width.toDp() }, with(density) { bmp.height.toDp() })
            .graphicsLayer {
                val a = animated()
                alpha = a.alpha
                scaleX = a.scale
                scaleY = a.scale
                translationY = a.offsetY * frameH
                rotationZ = rotationDeg
            }
    ) {
        Image(bitmap = image, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        if (selected) Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.9f)))
    }
}

/** Stickers have no animation, only an opacity. */
@Composable
private fun BoxScope.StickerOverlayLayer(
    bmp: Bitmap,
    x: Float,
    y: Float,
    rotationDeg: Float,
    selected: Boolean,
    frameW: Float,
    frameH: Float,
    opacity: () -> Float,
) {
    OverlayLayer(bmp, x, y, rotationDeg, selected, frameW, frameH) {
        com.example.videoeditor.domain.editing.TextAnimState(alpha = opacity(), scale = 1f, offsetY = 0f)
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
