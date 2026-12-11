@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.videoeditor.ui.editor

import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import androidx.media3.ui.PlayerView
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TextPosition
import com.example.videoeditor.ui.common.formatDuration

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val view = LocalView.current

    LaunchedEffect(Unit) { viewModel.open() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.pause() }
    DisposableEffect(Unit) { onDispose { viewModel.pause() } }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Editor") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    Button(
                        onClick = viewModel::openExportDialog,
                        enabled = state.project.clips.isNotEmpty(),
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text("Export") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                PreviewPane(viewModel.player, state.project.texts, state.positionMs)
                TransportBar(
                    isPlaying = state.isPlaying,
                    positionMs = state.positionMs,
                    totalMs = state.project.totalDurationMs,
                    onToggle = viewModel::togglePlay,
                    onSeek = viewModel::scrubTo,
                )
                Timeline(
                    clips = state.project.clips,
                    selectedId = state.selectedClipId,
                    positionMs = state.positionMs,
                    onSelect = viewModel::selectClip,
                )
                ToolTabs(state, viewModel)
            }
        }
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
private fun PreviewPane(player: Player, texts: List<TextItem>, positionMs: Long) {
    Box(Modifier.fillMaxWidth().height(240.dp).background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Approximate text preview; the exported video renders the real overlay.
        texts.filter { positionMs >= it.startMs && positionMs < it.endMs }.forEach { t ->
            Text(
                text = t.text,
                color = Color(t.colorArgb),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(
                        when (t.position) {
                            TextPosition.Top -> Alignment.TopCenter
                            TextPosition.Center -> Alignment.Center
                            TextPosition.Bottom -> Alignment.BottomCenter
                        }
                    )
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun TransportBar(
    isPlaying: Boolean,
    positionMs: Long,
    totalMs: Long,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onToggle) { Text(if (isPlaying) "Pause" else "Play") }
            Spacer(Modifier.width(12.dp))
            Text("${formatDuration(positionMs)} / ${formatDuration(totalMs)}")
        }
        Slider(
            value = positionMs.coerceIn(0L, totalMs).toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..maxOf(totalMs, 1L).toFloat(),
        )
    }
}

@Composable
private fun ToolTabs(state: EditorUiState, vm: EditorViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    TabRow(selectedTabIndex = tab) {
        listOf("Clip", "Text", "Music").forEachIndexed { i, title ->
            Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
        }
    }
    when (tab) {
        0 -> ClipPanel(state, vm)
        1 -> TextPanel(state, vm)
        else -> MusicPanel(state, vm)
    }
}
