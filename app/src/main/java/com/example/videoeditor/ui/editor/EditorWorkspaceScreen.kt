package com.example.videoeditor.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.StickerKind
import coil.compose.AsyncImage
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.example.videoeditor.editor.PreviewController
import com.example.videoeditor.domain.model.Clip
import android.content.Intent
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.view.TextureView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs

private val EditorBlack = Color(0xFF08080A)
private val EditorPanel = Color(0xFF19191D)
private val EditorMuted = Color(0xFF92929B)
private val EditorAccent = Color(0xFF08C9D5)
private val EditorTrack = Color(0xFF29292F)

private data class EditorTool(val label: String, val glyph: String, val actions: List<String>)

private val editorTools = listOf(
    EditorTool("Edit", "✂", listOf("Split", "Speed", "Animation", "Delete")),
    EditorTool("Audio", "♫", listOf("Sounds", "Extract", "Voiceover", "Effects")),
    EditorTool("Text", "T", listOf("Add text", "Text templates", "Auto captions")),
    EditorTool("Effects", "✧", listOf("Video effects", "Body effects", "Transitions")),
    EditorTool("Overlay", "▧", listOf("Add overlay", "Stock videos")),
    EditorTool("Captions", "▤", listOf("Auto captions", "Manual captions")),
    EditorTool("Filters", "◐", listOf("Filters", "Adjust")),
)

@Composable
fun EditorWorkspaceScreen(
    onBack: () -> Unit,
    onAddClips: () -> Unit,
    hasVideoClips: Boolean = true,
    clips: List<Clip> = emptyList(),
    onDeleteClip: (String) -> Unit = {},
    onUpdateClip: (Clip) -> Unit = {},
    onSplitClip: (String) -> Unit = {},
    onTrimClip: (String, Long, Long) -> Unit = { _, _, _ -> },
    onReorderClips: (String, Int) -> Unit = { _, _ -> },
    savedAudioName: String? = null,
    savedAudioDurationMs: Long = 0L,
    savedTextItems: List<TextItem> = emptyList(),
    savedOverlayItems: List<StickerItem> = emptyList(),
    timelineDurationMs: Long = 0L,
    onAddAudio: (String, String, Long) -> Unit = { _, _, _ -> },
    onAddText: (String) -> Unit = {},
    onAddOverlay: (String, String) -> Unit = { _, _ -> },
    onDeleteText: (String) -> Unit = {},
    onDuplicateText: (String) -> Unit = {},
    onSplitText: (String) -> Unit = {},
    onDeleteOverlay: (String) -> Unit = {},
    onDuplicateOverlay: (String) -> Unit = {},
    onSplitOverlay: (String, Long) -> Unit = { _, _ -> },
    onUpdateOverlay: (StickerItem) -> Unit = {},
) {
    var selectedTool by remember { mutableStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    val timelineScrollState = rememberScrollState()
    val timelinePixelsPerSecond = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
    var previewFullscreen by rememberSaveable { mutableStateOf(false) }
    var showTransform by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val previewController = remember(context) { PreviewController(context) }
    var expandedLane by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTimelineItem by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddText by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var overlayControl by rememberSaveable { mutableStateOf<String?>(null) }
    var animationTab by rememberSaveable { mutableStateOf("In") }
    val audioExpanded = expandedLane == "Audio"
    val textExpanded = expandedLane == "Text"
    val overlayExpanded = expandedLane == "Overlay"
    val selectedOverlayItem = savedOverlayItems.firstOrNull { it.id == selectedTimelineItem }
    val selectedTextItem = savedTextItems.firstOrNull { it.id == selectedTimelineItem }
    val activeOverlay = savedOverlayItems.firstOrNull { it.id == selectedTimelineItem }
    val selectedMainClip = clips.firstOrNull { it.id == selectedTimelineItem }
    DisposableEffect(previewController) {
        previewController.onPlayingChanged = { isPlaying = it }
        onDispose {
            previewController.onPlayingChanged = null
            previewController.release()
        }
    }
    LaunchedEffect(clips) { previewController.setClips(clips, playheadMs) }
    LaunchedEffect(isPlaying, previewController) {
        while (isPlaying) {
            playheadMs = previewController.currentOutputPositionMs()
            timelineScrollState.scrollTo((playheadMs.coerceAtLeast(0L) / 1_000f * timelinePixelsPerSecond).toInt())
            delay(16)
        }
    }
    LaunchedEffect(playheadMs) {
        if (!isPlaying) timelineScrollState.scrollTo((playheadMs.coerceAtLeast(0L) / 1_000f * timelinePixelsPerSecond).toInt())
    }
    // Keep the latest playback state without restarting the scroll observer.
    val currentIsPlaying by rememberUpdatedState(isPlaying)

    // A real finger scroll pauses playback immediately and scrubs the preview
    // beneath the fixed playhead. Programmatic playback scrolling is not treated
    // as a user gesture because it does not set isScrollInProgress.
    LaunchedEffect(timelineScrollState, previewController, clips) {
        val duration = clips.sumOf { it.outputDurationMs }
        if (duration > 0L) {
            var lastPreviewSeekMs = 0L
            var wasUserScrolling = false
            snapshotFlow { timelineScrollState.isScrollInProgress to timelineScrollState.value }
                .collect { (scrolling, scrollPx) ->
                    if (scrolling) {
                        wasUserScrolling = true
                        // Clear playWhenReady even if the player has reached ENDED;
                        // seeking an ended player can otherwise resume playback.
                        previewController.pause()
                        val target = (scrollPx / timelinePixelsPerSecond * 1_000f)
                            .toLong().coerceIn(0L, (duration - 1L).coerceAtLeast(0L))
                        // Update the clock immediately while throttling decoder seeks.
                        playheadMs = target
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastPreviewSeekMs >= 90L) {
                            lastPreviewSeekMs = now
                            previewController.setSeekExact(false)
                            previewController.seekToOutput(target)
                        }
                    } else if (!scrolling && wasUserScrolling) {
                        // Finish the user's scrub with one exact seek.
                        wasUserScrolling = false
                        val target = (scrollPx / timelinePixelsPerSecond * 1_000f)
                            .toLong().coerceIn(0L, (duration - 1L).coerceAtLeast(0L))
                        playheadMs = target
                        previewController.setSeekExact(true)
                        previewController.seekToOutput(target)
                    }
                }
        }
    }
    val overlayPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                ?.takeIf { it.isNotBlank() } ?: "Overlay"
            onAddOverlay(uri.toString(), name)
        }
    }
    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                ?.takeIf { it.isNotBlank() } ?: "Audio"
            val duration = runCatching {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                }
            }.getOrDefault(0L)
            onAddAudio(uri.toString(), name, duration)
        }
    }

    Box(Modifier.fillMaxSize().background(EditorBlack).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
        // CapCut reference top bar.
        Row(
            Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Close, "Close editor", tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(38.dp).clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF24242A)).clickable { }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Export settings", color = Color.White, fontSize = 12.sp) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(containerColor = EditorAccent, contentColor = Color.Black),
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp),
            ) { Text("Export", fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }

        // Preview occupies the same dominant upper region as the supplied CapCut screenshot.
        Column(Modifier.fillMaxWidth().weight(0.60f).background(EditorBlack)) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxHeight(0.96f).aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (hasVideoClips) Color(0xFF17171B) else Color.Black)
                        .border(1.dp, Color(0xFF29292F)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasVideoClips && clips.isNotEmpty()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { viewContext -> PlayerView(viewContext).apply {
                                player = previewController.player
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            } },
                            update = { view ->
                                view.player = previewController.player
                                val clip = selectedMainClip
                                view.rotation = (clip?.rotation ?: 0).toFloat()
                                view.scaleX = (clip?.zoom ?: 1f) * if (clip?.mirror == true) -1f else 1f
                                view.scaleY = clip?.zoom ?: 1f
                                view.translationX = (clip?.panX ?: 0f) * view.width * 0.5f
                                view.translationY = -(clip?.panY ?: 0f) * view.height * 0.5f
                            },
                        )
                    } else if (hasVideoClips) {
                        Text("Loading video…", color = Color(0xFF777780), fontSize = 13.sp)
                    }
                    PreviewStickerLayer(savedOverlayItems, playheadMs, isPlaying)
                }
            }
            // The play control is anchored to the exact horizontal center, independent of side controls.
            Box(Modifier.fillMaxWidth().height(46.dp)) {
                Row(
                    Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("⛶", color = Color.White, fontSize = 21.sp,
                        modifier = Modifier.clickable { previewFullscreen = true }.padding(8.dp))
                }
                IconButton(
                    onClick = { if (clips.isNotEmpty()) previewController.togglePlayFromOutput(playheadMs) },
                    modifier = Modifier.align(Alignment.Center).size(42.dp),
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = if (hasVideoClips) Color.White else EditorMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(31.dp),
                    )
                }
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(17.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = Color.White, modifier = Modifier.size(19.dp))
                    Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = EditorMuted, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Timeline: fixed left control rail, then video, overlay, audio, and Text last.
        Column(
            Modifier.fillMaxWidth().weight(0.34f).background(EditorPanel)
                .padding(top = 7.dp, bottom = 5.dp)
        ) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(25.dp).padding(end = 12.dp)
                    .pointerInput(clips) {
                        detectTapGestures { point ->
                            val duration = clips.sumOf { it.outputDurationMs }
                            if (duration > 0L) {
                                val timelineX = (timelineScrollState.value + point.x - size.width / 2f)
                                    .coerceAtLeast(0f)
                                val target = (timelineX / timelinePixelsPerSecond * 1_000f)
                                    .toLong().coerceIn(0L, (duration - 1L).coerceAtLeast(0L))
                                previewController.pause()
                                previewController.setSeekExact(true)
                                playheadMs = target
                                previewController.seekToOutput(target)
                            }
                        }
                    }
                    .pointerInput(clips) {
                        detectDragGestures(
                            onDragStart = { previewController.pause(); previewController.setSeekExact(false) },
                            onDragEnd = { previewController.setSeekExact(true) },
                        ) { change, _ ->
                            val duration = clips.sumOf { it.outputDurationMs }
                            if (duration > 0L) {
                                val timelineX = (timelineScrollState.value + change.position.x - size.width / 2f)
                                    .coerceAtLeast(0f)
                                val target = (timelineX / timelinePixelsPerSecond * 1_000f)
                                    .toLong().coerceIn(0L, (duration - 1L).coerceAtLeast(0L))
                                playheadMs = target
                                previewController.seekToOutput(target)
                            }
                            change.consume()
                        }
                    },
            ) {
                // Place the ':' in the 00:00 label directly on the fixed playhead.
                val rulerOrigin = maxWidth / 2 - 13.dp
                Row(
                    Modifier.offset {
                        androidx.compose.ui.unit.IntOffset(
                            rulerOrigin.roundToPx() - timelineScrollState.value, 0
                        )
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "00:00       00:01       00:02       00:03       00:04",
                        color = EditorMuted, fontSize = 10.sp, maxLines = 1
                    )
                }
                Text(
                    formatTimelineTime(playheadMs) + " / " + formatTimelineTime(clips.sumOf { it.outputDurationMs }),
                    color = Color.White, fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.CenterStart).width(88.dp)
                        .background(EditorPanel).padding(vertical = 2.dp)
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val playheadX = maxWidth / 2
                    val timelineViewportWidth = maxWidth - playheadX - 5.dp
                    val timelineContentWidth = timelineViewportWidth +
                        (timelineDurationMs.coerceAtLeast(5_000L) / 1_000f * 48f).dp
                    Row(
                        Modifier.width(playheadX + timelineContentWidth + 39.dp).fillMaxHeight()
                            .horizontalScroll(timelineScrollState)
                    ) {
                    Column(
                        Modifier.width(playheadX).fillMaxHeight().padding(end = 14.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            Modifier.height(52.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Column(
                                Modifier.width(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Default.VolumeOff, contentDescription = "Mute clip",
                                    tint = EditorMuted, modifier = Modifier.size(22.dp))
                                Text("Mute\nclip", color = EditorMuted, fontSize = 8.sp,
                                    lineHeight = 8.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                            Box(
                                Modifier.size(width = 48.dp, height = 50.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFF34343A)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Image, contentDescription = "Cover",
                                    tint = Color(0xFFB9B9C1), modifier = Modifier.size(23.dp))
                                Icon(Icons.Default.Edit, contentDescription = "Edit cover",
                                    tint = Color.White, modifier = Modifier.size(14.dp)
                                        .align(Alignment.BottomEnd).padding(2.dp))
                                Text("Cover", color = Color.White, fontSize = 8.sp,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp))
                            }
                        }
                        if (expandedLane == null) {
                            if (savedOverlayItems.isNotEmpty()) {
                                RailIconRow(Modifier.height(40.dp), Icons.Default.Image, "Overlay") {
                                    expandedLane = "Overlay"
                                }
                            }
                            RailIconRow(Modifier.height(40.dp), Icons.Default.MusicNote, "Audio") {
                                expandedLane = "Audio"
                            }
                            RailIconRow(Modifier.height(40.dp), Icons.Default.TextFields, "Text") {
                                expandedLane = "Text"
                            }
                        }
                    }
                    Column(
                        Modifier.width(timelineContentWidth).fillMaxHeight().padding(end = 5.dp)
                    ) {
                    Column(
                        Modifier.width(timelineContentWidth).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (expandedLane != null) {
                            Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                    .clickable { expandedLane = null },
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                MainVideoTimelineLane(
                                    clips = clips,
                                    totalDurationMs = timelineDurationMs,
                                    selectedClipId = selectedTimelineItem,
                                    onSelectClip = { id -> selectedTimelineItem = if (selectedTimelineItem == id) null else id },
                                    onAddClips = onAddClips,
                                    onTrimClip = onTrimClip,
                                    onReorderClips = onReorderClips,
                                )
                                when (expandedLane) {
                                    "Audio" -> {
                                        if (savedAudioName != null) {
                                            TimelineItemBar(
                                                Modifier.height(40.dp), Color(0xFF087D91),
                                                savedAudioName, 0L, savedAudioDurationMs,
                                                timelineDurationMs, "audio", selectedTimelineItem == "audio"
                                            ) { selectedTimelineItem = if (selectedTimelineItem == "audio") null else "audio" }
                                        } else {
                                            EmptyAddLane(Modifier.height(40.dp), "♫  Add audio",
                                                onClick = { audioPicker.launch(arrayOf("audio/*")) })
                                        }
                                    }
                                    "Text" -> {
                                        if (savedTextItems.isEmpty()) {
                                            EmptyAddLane(Modifier.height(40.dp), "T  Add text",
                                                onClick = { draftText = ""; showAddText = true })
                                        } else {
                                            savedTextItems.forEach { item ->
                                                TimelineItemBar(
                                                    Modifier.height(40.dp), Color(0xFFB66A08),
                                                    item.text, item.startMs, item.endMs - item.startMs,
                                                    timelineDurationMs, item.id,
                                                    selectedTimelineItem == item.id
                                                ) { selectedTimelineItem = if (selectedTimelineItem == item.id) null else item.id }
                                            }
                                        }
                                    }
                                    "Overlay" -> {
                                        if (savedOverlayItems.isNotEmpty()) {
                                            Box(Modifier.fillMaxWidth().height(40.dp)) {
                                                savedOverlayItems.forEach { item ->
                                                    OverlayTimelineItemBar(
                                                        item = item,
                                                        totalDurationMs = timelineDurationMs,
                                                        selected = selectedTimelineItem == item.id,
                                                        onSelect = {
                                                            selectedTimelineItem =
                                                                if (selectedTimelineItem == item.id) null else item.id
                                                        },
                                                        onUpdate = onUpdateOverlay,
                                                    )
                                                }
                                            }
                                            EmptyAddLane(
                                                Modifier.height(40.dp), "+  Add overlay",
                                                onClick = { overlayPicker.launch(arrayOf("image/*", "video/*")) }
                                            )
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        } else {
                            if (hasVideoClips) {
                                MainVideoTimelineLane(
                                    clips = clips,
                                    totalDurationMs = timelineDurationMs,
                                    selectedClipId = selectedTimelineItem,
                                    onSelectClip = { id -> selectedTimelineItem = if (selectedTimelineItem == id) null else id },
                                    onAddClips = onAddClips,
                                    onTrimClip = onTrimClip,
                                    onReorderClips = onReorderClips,
                                )
                            } else {
                                EmptyMainVideoLane(Modifier.height(52.dp), onAddClips)
                            }
                            if (savedOverlayItems.isNotEmpty()) {
                                TimelineLaneFromPlayhead(
                                    Modifier.height(40.dp), Color(0xFF34343A),
                                    "▧  Overlay clips", { expandedLane = "Overlay" }
                                )
                            }
                            if (savedAudioName != null) {
                                TimelineItemBar(
                                    Modifier.height(40.dp), Color(0xFF087D91),
                                    savedAudioName, 0L, savedAudioDurationMs,
                                    timelineDurationMs, "audio", selectedTimelineItem == "audio",
                                    onClick = {
                                        expandedLane = "Audio"
                                        selectedTimelineItem = if (selectedTimelineItem == "audio") null else "audio"
                                    }
                                )
                            } else {
                                EmptyAddLane(
                                    Modifier.height(40.dp), "♫  Add audio",
                                    onClick = { expandedLane = "Audio" }
                                )
                            }
                            if (savedTextItems.isNotEmpty()) {
                                TimelineItemBar(
                                    Modifier.height(40.dp), Color(0xFFB66A08),
                                    savedTextItems.first().text, savedTextItems.first().startMs,
                                    savedTextItems.first().endMs - savedTextItems.first().startMs,
                                    timelineDurationMs, savedTextItems.first().id,
                                    selectedTimelineItem == savedTextItems.first().id,
                                    onClick = {
                                        expandedLane = "Text"
                                        selectedTimelineItem = if (selectedTimelineItem == savedTextItems.first().id) null else savedTextItems.first().id
                                    }
                                )
                            } else {
                                EmptyAddLane(
                                    Modifier.height(40.dp), "T  Add text",
                                    onClick = { expandedLane = "Text" }
                                )
                            }
                        }
                    }
                    }
                    }
                    // Draw the fixed add button after the scrolling timeline so it stays above the clip.
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 7.dp)
                            .size(32.dp).clip(RoundedCornerShape(5.dp))
                            .background(Color.White).clickable(onClick = onAddClips),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", color = Color(0xFF17171B), fontSize = 25.sp, fontWeight = FontWeight.Light)
                    }
                }
                // Fixed centered playhead, as in the supplied reference.
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxHeight().width(1.5.dp)
                        .background(Color.White)
                )
            }
        }

        if (showAddText) {
            AlertDialog(
                onDismissRequest = { showAddText = false },
                title = { Text("Add text") },
                text = {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Enter text") },
                        singleLine = false,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val value = draftText.trim()
                            if (value.isNotEmpty()) onAddText(value)
                            showAddText = false
                        }
                    ) { Text("Add") }
                },
                dismissButton = {
                    TextButton(onClick = { showAddText = false }) { Text("Cancel") }
                },
            )
        }

        if (selectedTool >= 0) {
            val tool = editorTools[selectedTool]
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF202025))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tool.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("Done", color = EditorAccent, fontSize = 12.sp,
                        modifier = Modifier.clickable { selectedTool = -1 }.padding(4.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    tool.actions.forEach { action ->
                        Column(
                            Modifier.width(70.dp).clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF303037)).padding(vertical = 9.dp, horizontal = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(action.take(1), color = Color.White, fontSize = 18.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(action, color = Color.White, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        val audioClipSelected = audioExpanded && savedAudioName != null &&
            selectedTimelineItem == "audio"
        val mainVideoSelected = expandedLane == null &&
            clips.any { it.id == selectedTimelineItem }
        val bottomItems = when {
            mainVideoSelected -> listOf(
                EditorTool("Split", "Ⅱ", emptyList()),
                EditorTool("Volume", "◖", emptyList()),
                EditorTool("Animations", "◉", emptyList()),
                EditorTool("Effects", "✧", emptyList()),
                EditorTool("Delete", "▤", emptyList()),
                EditorTool("Speed", "◷", emptyList()),
                EditorTool("Transform", "⤢", emptyList()),
            )
            overlayExpanded && selectedOverlayItem != null -> listOf(
                EditorTool("Add overlay", "⊞", emptyList()),
                EditorTool("Split", "Ⅱ", emptyList()),
                EditorTool("Volume", "◖", emptyList()),
                EditorTool("Transform", "⤢", emptyList()),
                EditorTool("Splice", "▢", emptyList()),
                EditorTool("Delete", "▤", emptyList()),
                EditorTool("Animation", "◉", listOf("In", "Out", "Combo")),
                EditorTool("Duplicate", "▢", emptyList()),
            )
            overlayExpanded -> listOf(
                EditorTool("Add overlay", "⊞", emptyList()),
            )
            textExpanded && selectedTextItem != null -> listOf(
                EditorTool("Add text", "A+", emptyList()),
                EditorTool("Split", "][", emptyList()),
                EditorTool("Style", "Aa", listOf("Font", "Color", "Background", "Alignment")),
                EditorTool("Animations", "◉", listOf("None", "Fade", "Pop", "Slide")),
                EditorTool("Delete", "▤", emptyList()),
                EditorTool("Duplicate", "▢", emptyList()),
            )
            textExpanded -> listOf(
                EditorTool("AI text FX", "✧", listOf("AI text effects")),
                EditorTool("Add text", "A+", emptyList()),
                EditorTool("Auto Captions", "▣", listOf("Generate captions")),
                EditorTool("Stickers", "♧", emptyList()),
                EditorTool("Draw", "✎", emptyList()),
                EditorTool("Text templates", "T", listOf("Text templates")),
            )
            audioExpanded && audioClipSelected -> listOf(
                EditorTool("Sounds", "♫", emptyList()),
                EditorTool("Split", "Ⅱ", emptyList()),
                EditorTool("Volume", "◖", emptyList()),
                EditorTool("Fade", "▥", emptyList()),
                EditorTool("Delete", "▤", emptyList()),
                EditorTool("Audio generator", "♬", emptyList()),
                EditorTool("Text to speech", "T", emptyList()),
            )
            audioExpanded -> listOf(
                EditorTool("Extract", "▣", emptyList()),
                EditorTool("Sounds", "♫", emptyList()),
                EditorTool("Sound FX", "✧", emptyList()),
                EditorTool("Record", "♩", emptyList()),
                EditorTool("Audio generator", "♬", emptyList()),
                EditorTool("Text to speech", "T", emptyList()),
            )
            else -> editorTools
        }
        Row(
            Modifier.fillMaxWidth().height(69.dp).background(Color(0xFF252529)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.padding(start = 9.dp).size(width = 48.dp, height = 56.dp)
                    .clip(RoundedCornerShape(5.dp)).background(Color(0xFF39393F))
                    .clickable {
                        if (mainVideoSelected) {
                            selectedTimelineItem = null
                            selectedTool = -1
                        } else if ((audioExpanded && audioClipSelected) || (textExpanded && selectedTextItem != null) ||
                            (overlayExpanded && selectedOverlayItem != null)) {
                            selectedTimelineItem = null
                            overlayControl = null
                        } else if (audioExpanded || textExpanded || overlayExpanded) {
                            expandedLane = null
                        } else {
                            selectedTool = -1
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if ((mainVideoSelected) || (audioExpanded && audioClipSelected) ||
                        (textExpanded && selectedTextItem != null) || (overlayExpanded && selectedOverlayItem != null)) "‹" else "‹",
                    color = Color(0xFFBFC0C7), fontSize = 29.sp
                )
            }
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                bottomItems.forEachIndexed { index, tool ->
                    val active = selectedTool == index && !audioExpanded && !overlayExpanded && !mainVideoSelected
                    Column(
                        Modifier.width(67.dp).fillMaxHeight().clickable {
                            if (overlayExpanded) {
                                when (tool.label) {
                                    "Add overlay" -> overlayPicker.launch(arrayOf("image/*", "video/*"))
                                    "Delete" -> selectedOverlayItem?.let { onDeleteOverlay(it.id); selectedTimelineItem = null; overlayControl = null }
                                    "Duplicate" -> selectedOverlayItem?.let { onDuplicateOverlay(it.id) }
                                    "Split" -> selectedOverlayItem?.let { onSplitOverlay(it.id, playheadMs) }
                                    "Volume", "Transform", "Splice", "Animation" -> { overlayControl = tool.label; selectedTool = -1 }
                                    else -> if (tool.actions.isNotEmpty()) selectedTool = index
                                }
                            } else if (textExpanded) {
                                when (tool.label) {
                                    "Add text" -> { draftText = ""; showAddText = true }
                                    "Delete" -> selectedTextItem?.let { onDeleteText(it.id); selectedTimelineItem = null }
                                    "Duplicate" -> selectedTextItem?.let { onDuplicateText(it.id) }
                                    "Split" -> selectedTextItem?.let { onSplitText(it.id) }
                                    "Stickers" -> overlayPicker.launch(arrayOf("image/*"))
                                    else -> if (tool.actions.isNotEmpty()) selectedTool = index
                                }
                            } else if (audioExpanded) {
                                when (tool.label) {
                                    "Extract", "Sounds" -> {
                                        if (audioClipSelected && tool.label == "Sounds") {
                                            selectedTool = -1
                                        } else if (savedAudioName == null || tool.label == "Extract") {
                                            audioPicker.launch(arrayOf("audio/*"))
                                        }
                                    }
                                    "Delete" -> selectedTimelineItem = null
                                    else -> selectedTool = -1
                                }
                            } else if (mainVideoSelected) {
                                val clipId = selectedTimelineItem
                                when (tool.label) {
                                    "Split" -> clipId?.let { onSplitClip(it); selectedTimelineItem = null }
                                    "Delete" -> clipId?.let { onDeleteClip(it); selectedTimelineItem = null }
                                    "Transform" -> showTransform = true
                                    "Volume", "Animations", "Effects", "Speed" -> selectedTool = -1
                                }
                            } else {
                                when (index) {
                                    4 -> { expandedLane = "Overlay"; selectedTool = -1 }
                                    else -> selectedTool = if (active) -1 else index
                                }
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(tool.glyph, color = if (active) EditorAccent else Color.White, fontSize = 21.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(tool.label, color = if (active) EditorAccent else Color.White,
                            fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        }
        if (showTransform && selectedMainClip != null) {
            val clip = selectedMainClip
            AlertDialog(
                onDismissRequest = { showTransform = false },
                containerColor = Color(0xFF24242A),
                title = { Text("Video transform", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Scale: " + (clip.zoom * 100).toInt() + "%", color = Color.White)
                        Slider(value = clip.zoom.coerceIn(0.5f, 3f), onValueChange = { onUpdateClip(clip.copy(zoom = it)) }, valueRange = 0.5f..3f)
                        Text("Horizontal: " + (clip.panX * 100).toInt() + "%", color = Color.White)
                        Slider(value = clip.panX.coerceIn(-1f, 1f), onValueChange = { onUpdateClip(clip.copy(panX = it)) }, valueRange = -1f..1f)
                        Text("Vertical: " + (clip.panY * 100).toInt() + "%", color = Color.White)
                        Slider(value = clip.panY.coerceIn(-1f, 1f), onValueChange = { onUpdateClip(clip.copy(panY = it)) }, valueRange = -1f..1f)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onUpdateClip(clip.copy(rotation = (clip.rotation + 270) % 360)) }) { Text("Rotate left") }
                            OutlinedButton(onClick = { onUpdateClip(clip.copy(rotation = (clip.rotation + 90) % 360)) }) { Text("Rotate right") }
                        }
                        OutlinedButton(onClick = { onUpdateClip(clip.copy(mirror = !clip.mirror)) }) { Text(if (clip.mirror) "Unmirror" else "Mirror") }
                        TextButton(onClick = { onUpdateClip(clip.copy(zoom = 1f, panX = 0f, panY = 0f, rotation = 0, mirror = false)) }) { Text("Reset", color = EditorAccent) }
                    }
                },
                confirmButton = { TextButton(onClick = { showTransform = false }) { Text("Done", color = EditorAccent) } },
            )
        }
        if (previewFullscreen) {
            Box(
                Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().aspectRatio(9f / 16f)
                ) {
                    if (clips.isNotEmpty()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { viewContext -> PlayerView(viewContext).apply {
                                player = previewController.player
                                useController = false
                                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            } },
                            update = { it.player = previewController.player },
                        )
                        PreviewStickerLayer(savedOverlayItems, playheadMs, isPlaying)
                    } else {
                        Text("No video", color = Color.White, fontSize = 14.sp)
                    }
                }
                IconButton(
                    onClick = { previewFullscreen = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Exit fullscreen preview", tint = Color.White)
                }
                IconButton(
                    onClick = { if (clips.isNotEmpty()) previewController.togglePlayFromOutput(playheadMs) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).size(52.dp),
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = overlayExpanded && activeOverlay != null && overlayControl != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            activeOverlay?.let { item ->
                OverlayControlPanel(
                    item = item,
                    panel = overlayControl ?: "Volume",
                    animationTab = animationTab,
                    onAnimationTabChange = { animationTab = it },
                    onUpdate = onUpdateOverlay,
                    onClose = { overlayControl = null },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}


/**
 * Draws overlays only while the output playhead is inside their timeline interval.
 * This layer sits above PlayerView and follows the same playback/scrub clock.
 */
@Composable
private fun PreviewStickerLayer(
    items: List<StickerItem>,
    playheadMs: Long,
    isPlaying: Boolean,
) {
    val visibleItems = items.filter { playheadMs >= it.startMs && playheadMs < it.endMs }
    if (visibleItems.isEmpty()) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val frameWidth = maxWidth
        val frameHeight = maxHeight
        visibleItems.forEach { item ->
            val stickerSize = frameWidth * (0.25f * item.scale.coerceAtLeast(0.05f))
            if (item.kind == StickerKind.Video) {
                // Video overlays use their source aspect ratio instead of the square sticker box.
                VideoOverlayPreview(
                    item = item,
                    playheadMs = playheadMs,
                    isPlaying = isPlaying,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = item.rotation
                        alpha = item.opacity.coerceIn(0f, 1f)
                    },
                )
            } else {
                Box(
                    Modifier
                        .offset(
                            x = frameWidth * item.x.coerceIn(0f, 1f) - stickerSize / 2f,
                            y = frameHeight * item.y.coerceIn(0f, 1f) - stickerSize / 2f,
                        )
                        .size(stickerSize)
                        .graphicsLayer {
                            rotationZ = item.rotation
                            alpha = item.opacity.coerceIn(0f, 1f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    when (item.kind) {
                        StickerKind.Image -> AsyncImage(
                            model = item.content,
                            contentDescription = "Overlay image",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                        StickerKind.Emoji -> Text(
                            text = item.content,
                            fontSize = (stickerSize.value * 0.8f).sp,
                            maxLines = 1,
                        )
                        StickerKind.Video -> Unit
                    }
                }
            }
        }
    }
}


/**
 * A separate decoder for each video overlay. It follows the timeline clock while scrubbing and
 * corrects small playback drift without seeking on every Compose frame.
 */
@Composable
private fun VideoOverlayPreview(
    item: StickerItem,
    playheadMs: Long,
    isPlaying: Boolean,
    frameWidth: androidx.compose.ui.unit.Dp,
    frameHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(item.id) { ExoPlayer.Builder(context).build() }
    val latestPlayhead by rememberUpdatedState(playheadMs)
    var sourceAspectRatio by remember(item.content) { mutableFloatStateOf(16f / 9f) }

    LaunchedEffect(item.content) {
        val ratio = withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(context, Uri.parse(item.content))
                    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 0f
                    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 0f
                    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (width <= 0f || height <= 0f) 16f / 9f
                    else if (rotation % 180 != 0) height / width else width / height
                }
            }.getOrDefault(16f / 9f)
        }
        if (ratio.isFinite() && ratio > 0f) sourceAspectRatio = ratio
    }

    val overlayWidth = frameWidth * (0.25f * item.scale.coerceAtLeast(0.05f))
    val overlayHeight = overlayWidth / sourceAspectRatio
    Box(
        modifier
            .offset(
                x = frameWidth * item.x.coerceIn(0f, 1f) - overlayWidth / 2f,
                y = frameHeight * item.y.coerceIn(0f, 1f) - overlayHeight / 2f,
            )
            .width(overlayWidth)
            .aspectRatio(sourceAspectRatio),
    ) {
        DisposableEffect(player) {
            onDispose { player.release() }
        }
        LaunchedEffect(player, item.content, item.volume) {
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.volume = item.volume.coerceIn(0f, 1f)
            player.setMediaItem(MediaItem.fromUri(item.content))
            player.prepare()
        }
        LaunchedEffect(player, isPlaying, item.startMs, item.endMs) {
            if (isPlaying) {
                while (true) {
                    val timelinePosition = latestPlayhead
                    if (timelinePosition >= item.startMs && timelinePosition < item.endMs) {
                        val expectedPosition = (item.sourceStartMs + timelinePosition - item.startMs).coerceAtLeast(0L)
                        if (abs(player.currentPosition - expectedPosition) > 80L) {
                            player.seekTo(expectedPosition)
                        }
                        if (!player.isPlaying) player.play()
                    } else {
                        player.pause()
                    }
                    delay(80L)
                }
            } else {
                player.pause()
            }
        }
        LaunchedEffect(player, playheadMs, isPlaying) {
            if (!isPlaying) {
                if (playheadMs >= item.startMs && playheadMs < item.endMs) {
                    player.seekTo((item.sourceStartMs + playheadMs - item.startMs).coerceAtLeast(0L))
                }
                player.pause()
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext -> TextureView(viewContext).also(player::setVideoTextureView) },
            update = { textureView -> player.setVideoTextureView(textureView) },
        )
    }
}

@Composable
private fun OverlayTimelineItemBar(
    item: StickerItem,
    totalDurationMs: Long,
    selected: Boolean,
    onSelect: () -> Unit,
    onUpdate: (StickerItem) -> Unit,
) {
    val safeTotal = totalDurationMs.coerceAtLeast(5_000L)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val latestItem by rememberUpdatedState(item)
    val latestUpdate by rememberUpdatedState(onUpdate)
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp)) {
        val contentWidth = maxOf(maxWidth, (safeTotal / 1_000f * 48f).dp)
        val durationMs = (item.endMs - item.startMs).coerceAtLeast(500L)
        val startFraction = (item.startMs.toFloat() / safeTotal).coerceIn(0f, 0.99f)
        val durationFraction = (durationMs.toFloat() / safeTotal).coerceIn(0.01f, 1f - startFraction)
        val barWidth = contentWidth * durationFraction
        Box(Modifier.width(contentWidth).fillMaxHeight()) {
            Box(
                Modifier.offset(x = contentWidth * startFraction)
                    .width(barWidth).fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF7650A8))
                    .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(5.dp)) else Modifier)
                    .clickable(onClick = onSelect)
                    .pointerInput(item.id) {
                        detectDragGestures(onDragStart = { onSelect() }) { change, amount ->
                            val current = latestItem
                            val currentDuration = (current.endMs - current.startMs).coerceAtLeast(500L)
                            val deltaMs = (amount.x / density / 48f * 1_000f).toLong()
                            val maxStart = (safeTotal - currentDuration).coerceAtLeast(0L)
                            val nextStart = (current.startMs + deltaMs).coerceIn(0L, maxStart)
                            latestUpdate(current.copy(startMs = nextStart, endMs = nextStart + currentDuration))
                            change.consume()
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(item.content.substringAfterLast('/').take(24).ifBlank { "Overlay" },
                    color = Color.White, fontSize = 10.sp, maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp))
                if (selected) {
                    Box(
                        Modifier.align(Alignment.CenterStart).width(9.dp).fillMaxHeight()
                            .background(Color.White)
                            .pointerInput(item.id) {
                                detectDragGestures { change, amount ->
                                    val current = latestItem
                                    val duration = (current.endMs - current.startMs).coerceAtLeast(500L)
                                    val requested = (amount.x / density / 48f * 1_000f).toLong()
                                    val minDelta = -current.startMs
                                    val maxDelta = if (current.sourceDurationMs > 0L)
                                        (current.sourceDurationMs - current.sourceStartMs - duration).coerceAtLeast(0L)
                                    else Long.MAX_VALUE
                                    val newStart = (current.startMs + requested.coerceIn(minDelta, maxDelta))
                                        .coerceAtMost(current.endMs - 500L)
                                    val applied = newStart - current.startMs
                                    latestUpdate(current.copy(
                                        startMs = newStart,
                                        sourceStartMs = if (current.sourceDurationMs > 0L)
                                            (current.sourceStartMs + applied).coerceAtLeast(0L) else current.sourceStartMs,
                                    ))
                                    change.consume()
                                }
                            }
                    )
                    Box(
                        Modifier.align(Alignment.CenterEnd).width(9.dp).fillMaxHeight()
                            .background(Color.White)
                            .pointerInput(item.id) {
                                detectDragGestures { change, amount ->
                                    val current = latestItem
                                    val requested = (amount.x / density / 48f * 1_000f).toLong()
                                    val safeStart = current.startMs.coerceAtLeast(0L)
                                    val safeSourceStart = current.sourceStartMs.coerceAtLeast(0L)
                                    val maxDuration = if (current.sourceDurationMs > 0L) {
                                        (current.sourceDurationMs - safeSourceStart).coerceAtLeast(500L)
                                    } else {
                                        Long.MAX_VALUE
                                    }
                                    val minEnd = if (safeStart > Long.MAX_VALUE - 500L) {
                                        Long.MAX_VALUE
                                    } else {
                                        safeStart + 500L
                                    }
                                    val maxEnd = if (maxDuration == Long.MAX_VALUE ||
                                        safeStart > Long.MAX_VALUE - maxDuration
                                    ) {
                                        Long.MAX_VALUE
                                    } else {
                                        maxOf(minEnd, safeStart + maxDuration)
                                    }
                                    val requestedEnd = when {
                                        requested > 0L && current.endMs > Long.MAX_VALUE - requested -> Long.MAX_VALUE
                                        requested < 0L && current.endMs < Long.MIN_VALUE - requested -> Long.MIN_VALUE
                                        else -> current.endMs + requested
                                    }
                                    val newEnd = requestedEnd.coerceIn(minEnd, maxEnd)
                                    latestUpdate(current.copy(startMs = safeStart, endMs = newEnd,
                                        sourceStartMs = safeSourceStart))
                                    change.consume()
                                }
                            }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineItemBar(
    modifier: Modifier,
    color: Color,
    label: String,
    startMs: Long,
    durationMs: Long,
    totalDurationMs: Long,
    itemId: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val safeTotal = totalDurationMs.coerceAtLeast(5_000L)
    val startFraction = (startMs.toFloat() / safeTotal).coerceIn(0f, 1f)
    val durationFraction = (durationMs.coerceAtLeast(1L).toFloat() / safeTotal)
        .coerceIn(0.04f, 1f - startFraction)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val contentWidth = maxOf(maxWidth, (safeTotal / 1_000f * 48f).dp)
        Box(Modifier.width(contentWidth).fillMaxHeight()) {
            Box(
                Modifier.offset(x = contentWidth * startFraction)
                    .width(contentWidth * durationFraction).fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(color)
                    .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(5.dp)) else Modifier)
                    .combinedClickable(onClick = onClick, onLongClick = onClick),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
    }
}

@Composable
private fun MainVideoTimelineLane(
    clips: List<Clip>,
    totalDurationMs: Long,
    selectedClipId: String?,
    onSelectClip: (String) -> Unit,
    onAddClips: () -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onReorderClips: (String, Int) -> Unit,
) {
    if (clips.isEmpty()) {
        EmptyMainVideoLane(Modifier.height(52.dp), onAddClips)
    } else {
        Row(
            Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            clips.forEachIndexed { index, clip ->
                val clipWidth = (clip.outputDurationMs.coerceAtLeast(500L) / 1_000f * 48f).dp
                var dragDistance by remember(clip.id) { mutableFloatStateOf(0f) }
                Box(
                    Modifier.width(clipWidth.coerceAtLeast(52.dp)).fillMaxHeight()
                        .padding(end = 2.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF35353A))
                        .then(if (selectedClipId == clip.id) Modifier.border(2.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                        .pointerInput(clip.id, index) {
                            detectDragGesturesAfterLongPress(
                                onDragEnd = {
                                    val shift = (dragDistance / size.width.coerceAtLeast(1)).toInt()
                                    if (shift != 0) onReorderClips(clip.id, (index + shift).coerceIn(0, clips.lastIndex))
                                    dragDistance = 0f
                                },
                                onDragCancel = { dragDistance = 0f },
                            ) { change, amount -> dragDistance += amount.x; change.consume() }
                        }
                        .clickable { onSelectClip(clip.id) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(clip.name, color = Color.White, fontSize = 10.sp, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp))
                    Box(
                        Modifier.align(Alignment.CenterStart).width(9.dp).fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.7f))
                            .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs) {
                                detectDragGestures { change, amount ->
                                    val delta = (amount.x / 48f * 1_000f).toLong()
                                    onTrimClip(clip.id, (clip.trimStartMs + delta).coerceIn(0L, clip.trimEndMs - 500L), clip.trimEndMs)
                                    change.consume()
                                }
                            }
                    )
                    Box(
                        Modifier.align(Alignment.CenterEnd).width(9.dp).fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.7f))
                            .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs) {
                                detectDragGestures { change, amount ->
                                    val delta = (amount.x / 48f * 1_000f).toLong()
                                    onTrimClip(clip.id, clip.trimStartMs, (clip.trimEndMs + delta).coerceIn(clip.trimStartMs + 500L, clip.sourceDurationMs))
                                    change.consume()
                                }
                            }
                    )
                }
            }
        }
    }
}
@Composable
private fun EmptyMainVideoLane(modifier: Modifier, onAddClips: () -> Unit) {
    Box(modifier.fillMaxWidth()) { }
}

@Composable
private fun EmptyAddLane(
    modifier: Modifier,
    label: String,
    onClick: () -> Unit,
    hasContent: Boolean = false,
) {
    Box(modifier.fillMaxWidth().clickable(onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(
            label,
            color = if (hasContent) Color.White else EditorMuted,
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun RailIconRow(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF25252A))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = EditorMuted, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun TimelineLaneFromPlayhead(
    modifier: Modifier,
    color: Color,
    title: String,
    onClick: () -> Unit,
    showAdd: Boolean = false,
    selected: Boolean = false,
    onAddClick: () -> Unit = onClick,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                .background(color)
                .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(title, color = Color.White, fontSize = 10.sp, maxLines = 1,
                modifier = Modifier.padding(horizontal = 7.dp))
        }
        if (showAdd) {
            Spacer(Modifier.width(5.dp))
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(5.dp))
                    .background(Color.White).clickable(onClick = onAddClick),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = Color(0xFF17171B), fontSize = 25.sp, fontWeight = FontWeight.Light)
            }
        }
    }
}

@Composable
private fun OverlayControlPanel(
    item: StickerItem,
    modifier: Modifier = Modifier,
    panel: String,
    animationTab: String,
    onAnimationTabChange: (String) -> Unit,
    onUpdate: (StickerItem) -> Unit,
    onClose: () -> Unit,
) {
    val blendModes = listOf("Normal", "Darken", "Multiply", "Color Burn", "Lighten", "Screen", "Color Dodge", "Overlay", "Soft Light", "Hard Light", "Difference")
    val animationCategories = listOf("None", "Trending", "Basic", "Light", "Glitch", "Mask", "3D", "Vibration")
    Column(modifier.background(Color(0xFF202025)).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(panel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("Done", color = EditorAccent, modifier = Modifier.clickable(onClick = onClose).padding(5.dp))
        }
        when (panel) {
            "Volume" -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Volume", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${(item.volume * 100).toInt()}%", color = EditorMuted, fontSize = 12.sp)
                }
                Slider(value = item.volume.coerceIn(0f, 10f), onValueChange = { onUpdate(item.copy(volume = it)) }, valueRange = 0f..10f)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduce noise", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = item.reduceNoise, onCheckedChange = { onUpdate(item.copy(reduceNoise = it)) })
                }
            }
            "Splice" -> {
                Text("Blend mode", color = EditorMuted, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    blendModes.forEach { mode ->
                        Column(
                            Modifier.width(67.dp).clip(RoundedCornerShape(7.dp))
                                .background(if (item.spliceMode == mode) Color(0xFF36545A) else Color(0xFF303037))
                                .clickable { onUpdate(item.copy(spliceMode = mode)) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF575761)), contentAlignment = Alignment.Center) {
                                Text("◐", color = Color.White, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(mode, color = Color.White, fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Intensity", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${(item.spliceIntensity * 100).toInt()}%", color = EditorMuted, fontSize = 12.sp)
                }
                Slider(value = item.spliceIntensity.coerceIn(0f, 1f), onValueChange = { onUpdate(item.copy(spliceIntensity = it)) })
            }
            "Transform" -> {
                Text("Horizontal position", color = EditorMuted, fontSize = 11.sp)
                Slider(value = item.x.coerceIn(0f, 1f), onValueChange = { onUpdate(item.copy(x = it)) })
                Text("Vertical position", color = EditorMuted, fontSize = 11.sp)
                Slider(value = item.y.coerceIn(0f, 1f), onValueChange = { onUpdate(item.copy(y = it)) })
                Text("Scale  ${(item.scale * 100).toInt()}%", color = EditorMuted, fontSize = 11.sp)
                Slider(value = item.scale.coerceIn(0.1f, 4f), onValueChange = { onUpdate(item.copy(scale = it)) }, valueRange = 0.1f..4f)
                Text("Rotation  ${item.rotation.toInt()}°", color = EditorMuted, fontSize = 11.sp)
                Slider(value = item.rotation.coerceIn(-180f, 180f), onValueChange = { onUpdate(item.copy(rotation = it)) }, valueRange = -180f..180f)
                Text("Opacity  ${(item.opacity * 100).toInt()}%", color = EditorMuted, fontSize = 11.sp)
                Slider(value = item.opacity.coerceIn(0f, 1f), onValueChange = { onUpdate(item.copy(opacity = it)) })
            }
            "Animation" -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("In", "Out", "Combo").forEach { tab ->
                        Text(tab, color = if (animationTab == tab) EditorAccent else Color.White,
                            modifier = Modifier.clickable { onAnimationTabChange(tab) }.padding(8.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    animationCategories.forEach { category ->
                        val chosen = when (animationTab) {
                            "In" -> item.animationIn
                            "Out" -> item.animationOut
                            else -> item.animationCombo
                        }
                        Column(
                            Modifier.width(66.dp).clip(RoundedCornerShape(7.dp))
                                .background(if (chosen == category) Color(0xFF36545A) else Color(0xFF303037))
                                .clickable {
                                    onUpdate(when (animationTab) {
                                        "In" -> item.copy(animationIn = category)
                                        "Out" -> item.copy(animationOut = category)
                                        else -> item.copy(animationCombo = category)
                                    })
                                }.padding(vertical = 9.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF575761)), contentAlignment = Alignment.Center) {
                                Text(if (category == "None") "○" else "✧", color = Color.White, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(category, color = Color.White, fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimelineTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1_000L
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}
