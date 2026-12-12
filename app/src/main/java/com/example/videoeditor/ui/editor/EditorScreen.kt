@file:OptIn(UnstableApi::class)

package com.example.videoeditor.ui.editor

import android.graphics.Typeface
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.example.videoeditor.domain.model.TextAlignOption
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
                PreviewArea(
                    player = viewModel.player,
                    ratio = state.project.frameRatio(),
                    look = state.project.look,
                    texts = visibleTexts,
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

@Composable
private fun PreviewArea(
    player: Player,
    ratio: Float,
    look: Look,
    texts: List<TextItem>,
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
            val frameW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val frameH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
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
            // Approximate text preview; the exported video renders the real overlay.
            texts.forEach { t ->
                key(t.id) {
                    PreviewText(t, t.id == selectedTextId, frameW, frameH, position, onTextPress, onTextTransform)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.PreviewText(
    t: TextItem,
    selected: Boolean,
    frameW: Float,
    frameH: Float,
    position: State<Long>,
    onPress: (String) -> Unit,
    onTransform: (String, Float, Float, Float, Float) -> Unit,
) {
    val fontSize = with(LocalDensity.current) { (frameH * 0.06f * t.sizeScale).toSp() }
    val family = remember(t.font) { FontFamily(Typeface.create(t.font.family, Typeface.NORMAL)) }
    Text(
        text = t.text,
        color = Color(t.colorArgb),
        fontSize = fontSize,
        fontFamily = family,
        fontWeight = if (t.bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (t.italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = if (t.underline) TextDecoration.Underline else null,
        textAlign = when (t.align) {
            TextAlignOption.Left -> TextAlign.Start
            TextAlignOption.Center -> TextAlign.Center
            TextAlignOption.Right -> TextAlign.End
        },
        modifier = Modifier
            .align(BiasAlignment(t.x * 2f - 1f, t.y * 2f - 1f))
            .graphicsLayer {
                // Read in the draw phase: the animation follows the playhead without recomposing.
                val a = TextAnimations.evaluate(t, position.value)
                alpha = a.alpha
                scaleX = a.scale
                scaleY = a.scale
                translationY = a.offsetY * frameH
                rotationZ = t.rotation
            }
            .then(if (selected) Modifier.border(1.dp, Color.White.copy(alpha = 0.8f)) else Modifier)
            .pointerInput(t.id) { detectTapGestures(onPress = { onPress(t.id) }) }
            .pointerInput(t.id, frameW, frameH) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    onTransform(t.id, pan.x / frameW, pan.y / frameH, zoom, rotation)
                }
            }
            .then(if (t.backgroundArgb != 0) Modifier.background(Color(t.backgroundArgb)) else Modifier)
            .padding(4.dp),
    )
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
