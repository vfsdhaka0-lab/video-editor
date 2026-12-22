package com.example.videoeditor

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.StickerKind
import kotlinx.coroutines.launch
import java.util.UUID
import com.example.videoeditor.ui.CrashReportScreen
import com.example.videoeditor.ui.editor.EditorWorkspaceScreen
import com.example.videoeditor.ui.gallery.GalleryScreen
import com.example.videoeditor.ui.home.HomeScreen
import com.example.videoeditor.ui.theme.VideoEditorTheme
import com.example.videoeditor.util.CrashLogger

private enum class Screen { Home, Pick, Editor, AddMore }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as VideoEditorApp).container
        setContent {
            VideoEditorTheme {
                var crash by remember { mutableStateOf(CrashLogger.read(this@MainActivity)) }
                var screen by rememberSaveable { mutableStateOf(Screen.Home) }
                var editorHasContent by rememberSaveable { mutableStateOf(false) }
                var activeProjectId by rememberSaveable { mutableStateOf<String?>(null) }
                var activeProject by remember { mutableStateOf(EditProject()) }
                val scope = rememberCoroutineScope()
                LaunchedEffect(screen, container.selection.version) {
                    if (screen == Screen.Editor) {
                        val projectId = container.selection.openProjectId
                        val pendingAppend = container.selection.takeAppend()
                        val baseProject = if (projectId != null) {
                            container.projectRepository.load(projectId)?.project ?: EditProject()
                        } else if (pendingAppend.isEmpty()) {
                            EditProject(clips = container.selection.videos.map { video ->
                                Clip(
                                    id = UUID.randomUUID().toString(),
                                    uri = video.uri,
                                    name = video.name,
                                    sourceDurationMs = video.durationMs,
                                    width = video.width,
                                    height = video.height,
                                    trimStartMs = 0L,
                                    trimEndMs = video.durationMs.coerceAtLeast(1L),
                                )
                            })
                        } else {
                            activeProject
                        }
                        val additions = pendingAppend.map { video ->
                            Clip(
                                id = UUID.randomUUID().toString(),
                                uri = video.uri,
                                name = video.name,
                                sourceDurationMs = video.durationMs,
                                width = video.width,
                                height = video.height,
                                trimStartMs = 0L,
                                trimEndMs = video.durationMs.coerceAtLeast(1L),
                            )
                        }
                        activeProjectId = projectId ?: activeProjectId ?: UUID.randomUUID().toString()
                        activeProject = baseProject.copy(clips = baseProject.clips + additions)
                        editorHasContent = activeProject.clips.isNotEmpty()
                        val id = activeProjectId
                        if (id != null && (pendingAppend.isNotEmpty() || projectId == null)) {
                            val snapshot = activeProject
                            scope.launch { container.projectRepository.save(id, "Untitled project", snapshot) }
                        }
                    }
                }
                val report = crash
                if (report != null) {
                    CrashReportScreen(report, onClose = {
                        CrashLogger.clear(this@MainActivity)
                        crash = null
                    })
                    return@VideoEditorTheme
                }
                when (screen) {
                    Screen.Home -> HomeScreen(
                        onNewProject = {
                            // Clear any previously opened project so the editor cannot reload
                            // its old ID when a fresh empty project is started.
                            container.selection.set(emptyList())
                            val id = UUID.randomUUID().toString()
                            activeProjectId = id
                            activeProject = EditProject()
                            editorHasContent = false
                            scope.launch {
                                container.projectRepository.save(id, "Untitled project", EditProject())
                            }
                            screen = Screen.Editor
                        },
                        onOpenProject = { id ->
                            container.selection.openProject(id)
                            screen = Screen.Editor
                        },
                    )
                    Screen.Pick -> {
                        BackHandler { screen = Screen.Home }
                        GalleryScreen(
                            title = "New project",
                            onContinue = { videos ->
                                container.selection.set(videos)
                                screen = Screen.Editor
                            },
                        )
                    }
                    Screen.Editor -> EditorWorkspaceScreen(
                        onBack = { screen = Screen.Home },
                        onAddClips = { screen = Screen.AddMore },
                        hasVideoClips = activeProject.clips.isNotEmpty(),
                        clips = activeProject.clips,
                        onDeleteClip = { itemId ->
                            val updated = activeProject.copy(clips = activeProject.clips.filterNot { it.id == itemId })
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onUpdateClip = { changedClip ->
                            val updated = activeProject.copy(
                                clips = activeProject.clips.map { clip ->
                                    if (clip.id == changedClip.id) changedClip else clip
                                }
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onSplitClip = { itemId ->
                            val source = activeProject.clips.firstOrNull { it.id == itemId }
                            if (source != null && source.outputDurationMs >= 2_000L) {
                                val midpoint = source.trimStartMs + (source.trimEndMs - source.trimStartMs) / 2L
                                val first = source.copy(trimEndMs = midpoint)
                                val second = source.copy(id = UUID.randomUUID().toString(), trimStartMs = midpoint)
                                val updated = activeProject.copy(
                                    clips = activeProject.clips.flatMap { if (it.id == itemId) listOf(first, second) else listOf(it) }
                                )
                                activeProject = updated
                                val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                                scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                            }
                        },
                        onTrimClip = { itemId, trimStart, trimEnd ->
                            val updated = activeProject.copy(
                                clips = activeProject.clips.map { clip ->
                                    if (clip.id == itemId) clip.copy(
                                        trimStartMs = trimStart.coerceAtLeast(0L),
                                        trimEndMs = trimEnd.coerceAtMost(clip.sourceDurationMs),
                                    ) else clip
                                }
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onReorderClips = { itemId, targetIndex ->
                            val mutable = activeProject.clips.toMutableList()
                            val fromIndex = mutable.indexOfFirst { it.id == itemId }
                            if (fromIndex >= 0 && targetIndex in mutable.indices) {
                                val moved = mutable.removeAt(fromIndex)
                                mutable.add(targetIndex.coerceIn(0, mutable.size), moved)
                                val updated = activeProject.copy(clips = mutable)
                                activeProject = updated
                                val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                                scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                            }
                        },
                        savedAudioName = activeProject.music?.name,
                        savedAudioDurationMs = activeProject.music?.durationMs ?: 0L,
                        savedTextItems = activeProject.texts,
                        savedOverlayItems = activeProject.stickers,
                        timelineDurationMs = activeProject.timelineDurationMs,
                        onAddAudio = { uri, name, durationMs ->
                            val updated = activeProject.copy(music = MusicTrack(uri, name, durationMs))
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onAddText = { value ->
                            val updated = activeProject.copy(
                                texts = activeProject.texts + TextItem(
                                    id = UUID.randomUUID().toString(),
                                    text = value,
                                    startMs = 0L,
                                    endMs = 5_000L,
                                )
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onAddOverlay = { uri, name ->
                            val isVideo = runCatching {
                                contentResolver.getType(android.net.Uri.parse(uri))?.startsWith("video/") == true
                            }.getOrDefault(false)
                            val sourceDurationMs = if (isVideo) runCatching {
                                android.media.MediaMetadataRetriever().use { retriever ->
                                    retriever.setDataSource(this@MainActivity, android.net.Uri.parse(uri))
                                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                                        ?.toLongOrNull() ?: 0L
                                }
                            }.getOrDefault(0L) else 0L
                            val overlayDurationMs = if (sourceDurationMs > 0L) {
                                minOf(sourceDurationMs, activeProject.timelineDurationMs.coerceAtLeast(5_000L))
                            } else 5_000L
                            val updated = activeProject.copy(
                                stickers = activeProject.stickers + StickerItem(
                                    id = UUID.randomUUID().toString(),
                                    kind = if (isVideo) StickerKind.Video else StickerKind.Image,
                                    content = uri,
                                    startMs = 0L,
                                    endMs = overlayDurationMs,
                                    sourceDurationMs = sourceDurationMs,
                                )
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onDeleteText = { itemId ->
                            val updated = activeProject.copy(
                                texts = activeProject.texts.filterNot { it.id == itemId }
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onDuplicateText = { itemId ->
                            val source = activeProject.texts.firstOrNull { it.id == itemId }
                            if (source != null) {
                                val copy = source.copy(id = UUID.randomUUID().toString())
                                val updated = activeProject.copy(texts = activeProject.texts + copy)
                                activeProject = updated
                                val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                                scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                            }
                        },
                        onSplitText = { itemId ->
                            val source = activeProject.texts.firstOrNull { it.id == itemId }
                            if (source != null && source.endMs - source.startMs >= 2_000L) {
                                val midpoint = source.startMs + (source.endMs - source.startMs) / 2L
                                val first = source.copy(endMs = midpoint)
                                val second = source.copy(id = UUID.randomUUID().toString(), startMs = midpoint)
                                val updated = activeProject.copy(
                                    texts = activeProject.texts.map { if (it.id == itemId) first else it } + second
                                )
                                activeProject = updated
                                val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                                scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                            }
                        },
                        onDeleteOverlay = { itemId ->
                            val updated = activeProject.copy(stickers = activeProject.stickers.filterNot { it.id == itemId })
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onDuplicateOverlay = { itemId ->
                            val source = activeProject.stickers.firstOrNull { it.id == itemId }
                            if (source != null) {
                                val copy = source.copy(id = UUID.randomUUID().toString())
                                val updated = activeProject.copy(stickers = activeProject.stickers + copy)
                                activeProject = updated
                                val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                                scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                            }
                        },
                        onUpdateOverlay = { changed ->
                            val updated = activeProject.copy(
                                stickers = activeProject.stickers.map { if (it.id == changed.id) changed else it }
                            )
                            activeProject = updated
                            val id = activeProjectId ?: UUID.randomUUID().toString().also { activeProjectId = it }
                            scope.launch { container.projectRepository.save(id, "Untitled project", updated) }
                        },
                        onSplitOverlay = { itemId, requestedPlayheadMs ->
                            val source = activeProject.stickers.firstOrNull { it.id == itemId }
                            if (source != null) {
                                // Use the timeline playhead timestamp as-is. Never split at a
                                // midpoint or at a rounded/derived clip position.
                                val splitAtMs = requestedPlayheadMs
                                val clipStartMs = source.startMs.coerceAtLeast(0L)
                                val clipEndMs = source.endMs
                                val sourceStartMs = source.sourceStartMs.coerceAtLeast(0L)
                                val firstDurationMs = splitAtMs - clipStartMs
                                val secondDurationMs = clipEndMs - splitAtMs
                                val sourceSplitMs = if (firstDurationMs >= 0L &&
                                    sourceStartMs <= Long.MAX_VALUE - firstDurationMs
                                ) sourceStartMs + firstDurationMs else Long.MAX_VALUE

                                // Both pieces must be non-empty, and the second piece's
                                // source offset must remain inside the original media.
                                val sourcePositionValid = source.sourceDurationMs <= 0L ||
                                    (sourceSplitMs < source.sourceDurationMs &&
                                        secondDurationMs <= source.sourceDurationMs - sourceSplitMs)

                                if (splitAtMs > clipStartMs &&
                                    splitAtMs < clipEndMs &&
                                    firstDurationMs > 0L &&
                                    secondDurationMs > 0L &&
                                    sourcePositionValid
                                ) {
                                    val first = source.copy(
                                        startMs = clipStartMs,
                                        endMs = splitAtMs,
                                        sourceStartMs = sourceStartMs,
                                    )
                                    val second = source.copy(
                                        id = UUID.randomUUID().toString(),
                                        startMs = splitAtMs,
                                        endMs = clipEndMs,
                                        sourceStartMs = sourceSplitMs,
                                    )
                                    val updated = activeProject.copy(
                                        stickers = activeProject.stickers.flatMap { item ->
                                            if (item.id == itemId) listOf(first, second) else listOf(item)
                                        }
                                    )
                                    activeProject = updated
                                    val id = activeProjectId ?: UUID.randomUUID().toString().also {
                                        activeProjectId = it
                                    }
                                    scope.launch {
                                        container.projectRepository.save(id, "Untitled project", updated)
                                    }
                                }
                            }
                        },
                    )
                    Screen.AddMore -> {
                        BackHandler { screen = Screen.Editor }
                        GalleryScreen(
                            title = "Add clips",
                            onContinue = { videos ->
                                container.selection.queueAppend(videos)
                                screen = Screen.Editor
                            },
                        )
                    }
                }
            }
        }
    }
}
