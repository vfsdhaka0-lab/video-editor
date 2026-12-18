package com.example.videoeditor.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.Player
import com.example.videoeditor.VideoEditorApp
import com.example.videoeditor.domain.editing.SrtParser
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.editing.MultiTrackTimelineOps
import com.example.videoeditor.domain.editing.Transitions
import com.example.videoeditor.domain.model.AspectOption
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.StickerKind
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TransitionType
import com.example.videoeditor.domain.model.TimelineTrackType
import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.domain.repository.MediaRepository
import com.example.videoeditor.domain.repository.ProjectRepository
import com.example.videoeditor.domain.session.SelectionHolder
import com.example.videoeditor.editor.ExportCoordinator
import com.example.videoeditor.editor.PreviewController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class EditorPanel { None, Speed, Volume, Audio, TextEdit, Filter, Adjust, Ratio, Transform, Transition, Stickers, Captions }

data class EditorUiState(
    val isLoading: Boolean = false,
    val project: EditProject = EditProject(),
    val selectedClipId: String? = null,
    val selectedTextId: String? = null,
    val selectedStickerId: String? = null,
    val panel: EditorPanel = EditorPanel.None,
    val isPlaying: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showExportDialog: Boolean = false,
    val resolution: ExportResolution = ExportResolution.P720,
    val export: ExportState = ExportState.Idle,
    val message: String? = null,
)

class EditorViewModel(
    private val mediaRepository: MediaRepository,
    private val projects: ProjectRepository,
    private val selection: SelectionHolder,
    private val preview: PreviewController,
    private val exportCoordinator: ExportCoordinator,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    /**
     * The playhead, kept apart from [state] on purpose: it changes every frame while playing, and
     * only the few composables that draw it should react, not the whole screen.
     */
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    val player: Player get() = preview.player

    private val undoStack = ArrayDeque<EditProject>()
    private val redoStack = ArrayDeque<EditProject>()
    private var textEditDirty = false
    private var openedVersion = -1
    private var exporting = false
    private var resumeAt = 0L
    private var saveJob: Job? = null
    private var projectId: String = UUID.randomUUID().toString()
    private var projectName: String = defaultName()
    private data class ClipboardClip(
        val clip: Clip,
        val trackId: String?,
        val startMs: Long,
    )
    private var clipClipboard: List<ClipboardClip> = emptyList()

    init {
        preview.onPlayingChanged = { playing -> _state.update { it.copy(isPlaying = playing) } }
        // The export belongs to the app, not this screen: just mirror its state, and give the
        // preview its decoders back once it is over.
        if (exportCoordinator.isBusy) preview.releaseForExport()
        viewModelScope.launch {
            exportCoordinator.state.collect { st ->
                _state.update { it.copy(export = st) }
                val busy = st is ExportState.Running || st is ExportState.Saving
                if (busy) {
                    exporting = true
                } else if (exporting) {
                    exporting = false
                    preview.restoreAfterExport(resumeAt)
                }
            }
        }
    }

    // ---- loading ------------------------------------------------------------------------

    /** New project for a new gallery selection, or append clips picked with "+". */
    fun open() {
        if (openedVersion != selection.version) {
            openedVersion = selection.version
            val savedId = selection.openProjectId
            if (savedId != null) loadProject(savedId) else startProject(selection.videos)
        } else {
            val extra = selection.takeAppend()
            if (extra.isNotEmpty()) appendVideos(extra)
        }
    }

    private fun startProject(videos: List<VideoItem>) {
        viewModelScope.launch {
            undoStack.clear()
            redoStack.clear()
            textEditDirty = false
            projectId = UUID.randomUUID().toString()
            projectName = defaultName()
            _state.value = EditorUiState(isLoading = true)
            val clips = TimelineOps.clipsFrom(mediaRepository.resolveMetadata(videos)) // IO
            val project = EditProject(clips = clips)
            _state.value = EditorUiState(project = project, selectedClipId = clips.firstOrNull()?.id)
            _position.value = 0L
            preview.setMusic(null, 1f)
            preview.setClips(clips, 0L)
            saveNow()
        }
    }

    private fun loadProject(id: String) {
        viewModelScope.launch {
            undoStack.clear()
            redoStack.clear()
            textEditDirty = false
            _state.value = EditorUiState(isLoading = true)
            val saved = projects.load(id)
            if (saved == null) {
                _state.value = EditorUiState(message = "Could not open this project")
                return@launch
            }
            // Source videos may have been deleted since the project was saved.
            val available = saved.project.clips.filter { mediaRepository.isAvailable(it.uri) }
            val availableTracks = saved.project.timelineTracks.map { track ->
                track.copy(clips = track.clips.filter { mediaRepository.isAvailable(it.clip.uri) })
            }
            val removed = (saved.project.clips.size - available.size) +
                (saved.project.timelineTracks.sumOf { it.clips.size } - availableTracks.sumOf { it.clips.size })
            if (available.isEmpty() && availableTracks.all { it.clips.isEmpty() }) {
                _state.value = EditorUiState(message = "The videos in this project are no longer on the device")
                return@launch
            }
            val music = saved.project.music?.takeIf { mediaRepository.isAvailable(it.uri) }
            val project = TimelineOps.normalize(saved.project.copy(
                clips = available,
                timelineTracks = availableTracks,
                music = music,
            ))
            projectId = saved.id
            projectName = saved.name
            _state.value = EditorUiState(
                project = project,
                selectedClipId = available.firstOrNull()?.id,
                message = if (removed > 0) "$removed clip(s) removed: the video file is missing" else null,
            )
            _position.value = 0L
            preview.setMusic(project.music, project.musicVolume, project.musicFadeInMs, project.musicFadeOutMs)
            preview.setClips(project.clips, 0L)
        }
    }

    // ---- saving -------------------------------------------------------------------------

    /** Saves right away. Also called when leaving the editor or the app goes to the background. */
    fun saveNow(manual: Boolean = false) {
        val project = _state.value.project
        if (project.clips.isEmpty() && project.timelineTracks.none { it.clips.isNotEmpty() }) return
        saveJob?.cancel()
        viewModelScope.launch {
            projects.save(projectId, projectName, project) // IO
            if (manual) post("Project saved")
        }
    }

    /** Every change is saved about a second later, so work is never lost. */
    private fun scheduleAutosave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(1000)
            val project = _state.value.project
            if (project.clips.isNotEmpty() || project.timelineTracks.any { it.clips.isNotEmpty() }) {
                projects.save(projectId, projectName, project)
            }
        }
    }

    private fun defaultName(): String =
        "Project " + SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())

    private fun appendVideos(videos: List<VideoItem>) {
        viewModelScope.launch {
            val clips = TimelineOps.clipsFrom(mediaRepository.resolveMetadata(videos)) // IO
            val p = _state.value.project
            commit(p.copy(clips = p.clips + clips))
        }
    }

    // ---- playback -----------------------------------------------------------------------

    fun togglePlay() = preview.togglePlay()

    fun pause() = preview.pause()

    /** Called once per frame by the UI while playing, so the playhead moves smoothly. */
    fun refreshPosition() {
        val p = preview.currentOutputPositionMs()
        if (p != _position.value) _position.value = p
        preview.updateFades(p)
    }

    fun scrubStart() {
        preview.pause()
        preview.setSeekExact(false)
    }

    fun scrubBy(deltaMs: Float) {
        val total = _state.value.project.totalDurationMs
        val next = (_position.value + deltaMs).toLong().coerceIn(0L, total)
        _position.value = next
        preview.seekToOutput(next)
    }

    fun scrubEnd() {
        preview.setSeekExact(true)
        preview.seekToOutput(_position.value)
    }

    // ---- selection and panels -----------------------------------------------------------

    /** Panels that edit how the clip looks: the preview should be showing that clip. */
    private fun showsSelectedClip(panel: EditorPanel) =
        panel == EditorPanel.Filter || panel == EditorPanel.Adjust || panel == EditorPanel.Transform

    fun selectClip(id: String) {
        _state.update { it.copy(selectedClipId = id) }
        if (showsSelectedClip(_state.value.panel)) moveToSelectedClip()
    }

    fun selectText(id: String) {
        textEditDirty = false
        _state.update { it.copy(selectedTextId = id, selectedStickerId = null, panel = EditorPanel.TextEdit) }
    }

    fun openPanel(panel: EditorPanel) {
        textEditDirty = false
        _state.update { it.copy(panel = panel) }
        if (showsSelectedClip(panel)) moveToSelectedClip()
    }

    /** Opens the transition panel for the cut after [clipId], parked just before it so Play shows it. */
    fun openTransitionFor(clipId: String) {
        val clips = _state.value.project.clips
        val index = clips.indexOfFirst { it.id == clipId }
        // A transition belongs to the cut after a clip; the final clip has no following cut.
        if (index < 0 || index >= clips.lastIndex) return
        _state.update { it.copy(selectedClipId = clipId, panel = EditorPanel.Transition) }
        showTransitionSpot()
    }

    private fun showTransitionSpot() {
        val s = _state.value
        val id = s.selectedClipId ?: return
        val clips = s.project.clips
        val i = clips.indexOfFirst { it.id == id }
        if (i < 0) return
        val end = clips.take(i + 1).sumOf { it.outputDurationMs }
        val at = (end - Transitions.HALF_MS - 400L).coerceAtLeast(0L)
        preview.seekToOutput(at)
        _position.value = at
    }

    fun closePanel() = openPanel(EditorPanel.None)

    // ---- clip edits ---------------------------------------------------------------------

    fun split() {
        val s = _state.value
        val result = TimelineOps.splitAt(s.project, _position.value)
        if (result == null) post("Move the playhead inside a clip, away from its edges.") else commit(result)
    }

    fun deleteSelected() {
        val s = _state.value
        val id = s.selectedClipId ?: return
        if (s.project.clips.any { it.id == id }) {
            if (s.project.clips.size <= 1) {
                post("A project needs at least one primary video clip.")
                return
            }
            commit(TimelineOps.delete(s.project, id))
        } else {
            commit(MultiTrackTimelineOps.deleteClip(s.project, id))
        }
    }

    /** Deletes a multi-selection in one undoable project update. */
    fun deleteClips(clipIds: List<String>) {
        val ids = clipIds.toSet()
        if (ids.isEmpty()) return
        val s = _state.value
        val primaryIds = s.project.clips.map { it.id }.filter { it in ids }.toSet()
        if (primaryIds.size >= s.project.clips.size) {
            post("A project needs at least one primary video clip.")
            return
        }
        var updated = s.project
        primaryIds.forEach { id ->
            updated = TimelineOps.delete(updated, id)
        }
        val secondaryIds = ids - primaryIds
        secondaryIds.forEach { id ->
            updated = MultiTrackTimelineOps.deleteClip(updated, id)
        }
        if (updated != s.project) commit(updated)
    }

    fun duplicateSelected() {
        val s = _state.value
        val id = s.selectedClipId ?: return
        val updated = if (s.project.clips.any { it.id == id }) TimelineOps.duplicate(s.project, id)
        else MultiTrackTimelineOps.duplicateClip(s.project, id)
        commit(updated)
    }

    /** Duplicate a mixed selection in one undoable project update. */
    fun duplicateClips(clipIds: List<String>) {
        copyClips(clipIds)
        pasteClips()
    }

    /** Keep a snapshot of selected clips and their source lane positions in an editor clipboard. */
    fun copyClips(clipIds: List<String>) {
        val ids = clipIds.toSet()
        if (ids.isEmpty()) return
        val project = _state.value.project
        val copied = buildList {
            project.clips.forEachIndexed { index, clip ->
                if (clip.id in ids) {
                    val start = project.clips.take(index).sumOf { it.outputDurationMs }
                    add(ClipboardClip(clip, null, start))
                }
            }
            project.timelineTracks.forEach { track ->
                track.clips.forEach { placed ->
                    if (placed.clip.id in ids) add(ClipboardClip(placed.clip, track.id, placed.startMs))
                }
            }
        }
        if (copied.isNotEmpty()) {
            clipClipboard = copied
            post("Copied ${copied.size} clip(s)")
        }
    }

    /** Paste primary clips at the end of V1 and secondary clips relative to the playhead. */
    fun pasteClips() {
        if (clipClipboard.isEmpty()) {
            post("Clipboard is empty. Select clips and tap Copy first.")
            return
        }
        val project = _state.value.project
        val minStart = clipClipboard.minOf { it.startMs }
        var updated = project
        var primary = updated.clips
        val newIds = mutableListOf<String>()
        clipClipboard.forEach { item ->
            val copy = item.clip.copy(id = UUID.randomUUID().toString())
            if (item.trackId == null) {
                primary = primary + copy
                newIds += copy.id
            } else {
                val target = updated.timelineTracks.firstOrNull { it.id == item.trackId }
                if (target != null && !target.isLocked) {
                    val relativeStart = (item.startMs - minStart).coerceAtLeast(0L)
                    val before = updated
                    updated = MultiTrackTimelineOps.addClip(
                        updated, item.trackId, copy, _position.value + relativeStart
                    )
                    if (updated != before) newIds += copy.id
                }
            }
        }
        updated = updated.copy(clips = primary)
        if (updated != project) {
            commit(updated)
            newIds.firstOrNull()?.let { id ->
                _state.update { it.copy(selectedClipId = id) }
            }
            post("Pasted clips")
        } else {
            post("No clips could be pasted to the available tracks.")
        }
    }

    fun moveSelected(delta: Int) {
        val s = _state.value
        val id = s.selectedClipId ?: return
        commit(TimelineOps.move(s.project, id, delta))
    }

    /** Reorders a clip in the primary sequential video lane after a timeline drag. */
    fun movePrimaryClip(clipId: String, delta: Int) {
        if (delta == 0) return
        val project = _state.value.project
        if (project.clips.none { it.id == clipId }) return
        commit(TimelineOps.move(project, clipId, delta))
    }

    fun setTrim(clipId: String, startMs: Long, endMs: Long) {
        val project = _state.value.project
        val inPrimary = project.clips.any { it.id == clipId }
        val updated = if (inPrimary) TimelineOps.setTrim(project, clipId, startMs, endMs)
        else MultiTrackTimelineOps.trimClip(project, clipId, startMs, endMs)
        commit(updated)
    }

    // ---- independent timeline lanes -----------------------------------------------------

    fun addTimelineTrack(type: TimelineTrackType, name: String? = null) {
        commit(MultiTrackTimelineOps.addTrack(_state.value.project, type, name))
    }

    fun removeTimelineTrack(trackId: String) {
        commit(MultiTrackTimelineOps.removeTrack(_state.value.project, trackId))
    }

    fun addClipToTrack(trackId: String, clip: Clip, startMs: Long) {
        commit(MultiTrackTimelineOps.addClip(_state.value.project, trackId, clip, startMs))
    }

    /** Copies the selected primary-lane clip into another lane at its current timeline position. */
    fun copySelectedClipToTrack(trackId: String) {
        val project = _state.value.project
        val id = _state.value.selectedClipId ?: return
        val index = project.clips.indexOfFirst { it.id == id }
        if (index < 0) return
        val startMs = project.clips.take(index).sumOf { it.outputDurationMs }
        val copy = project.clips[index].copy(id = UUID.randomUUID().toString())
        commit(MultiTrackTimelineOps.addClip(project, trackId, copy, startMs))
    }

    fun moveTimelineClip(clipId: String, targetTrackId: String, startMs: Long) {
        commit(MultiTrackTimelineOps.moveClip(_state.value.project, clipId, targetTrackId, startMs))
    }

    fun deleteTimelineClip(clipId: String) {
        commit(MultiTrackTimelineOps.deleteClip(_state.value.project, clipId))
    }

    fun setTimelineTrackLocked(trackId: String, locked: Boolean) {
        commit(MultiTrackTimelineOps.setTrackLocked(_state.value.project, trackId, locked))
    }

    fun setTimelineTrackHidden(trackId: String, hidden: Boolean) {
        commit(MultiTrackTimelineOps.setTrackHidden(_state.value.project, trackId, hidden))
    }

    fun setTimelineTrackMuted(trackId: String, muted: Boolean) {
        commit(MultiTrackTimelineOps.setTrackMuted(_state.value.project, trackId, muted))
    }

    fun reorderTimelineTrack(trackId: String, newOrder: Int) {
        commit(MultiTrackTimelineOps.reorderTrack(_state.value.project, trackId, newOrder))
    }

    fun setSpeed(clipId: String, speed: Float) {
        val project = _state.value.project
        val updated = if (project.clips.any { it.id == clipId }) TimelineOps.setSpeed(project, clipId, speed)
        else MultiTrackTimelineOps.updateClip(project, clipId) {
            it.copy(speed = speed.coerceIn(TimelineOps.MIN_SPEED, TimelineOps.MAX_SPEED))
        }
        commit(updated)
    }

    fun setVolume(clipId: String, volume: Float) {
        val project = _state.value.project
        val updated = if (project.clips.any { it.id == clipId }) TimelineOps.setVolume(project, clipId, volume)
        else MultiTrackTimelineOps.updateClip(project, clipId) { it.copy(volume = volume.coerceIn(0f, 1f)) }
        commit(updated)
    }

    // ---- text ---------------------------------------------------------------------------

    fun addText() {
        val p = _state.value.project
        val total = p.totalDurationMs
        if (total <= 0L) return
        val end = minOf(_position.value + 3000L, total)
        val start = maxOf(0L, minOf(_position.value, end - 1000L))
        val item = TextItem(UUID.randomUUID().toString(), "Tap to edit", start, end)
        commit(p.copy(texts = p.texts + item))
        textEditDirty = true // the add is already one undo step; typing merges into it
        _state.update { it.copy(selectedTextId = item.id, panel = EditorPanel.TextEdit) }
    }

    /** Live edits (typing, sliders, dragging). The first one in a session is one undo step. */
    fun editText(id: String, transform: (TextItem) -> TextItem) {
        val p = _state.value.project
        val next = p.copy(texts = p.texts.map { if (it.id == id) transform(it) else it })
        commit(next, history = !textEditDirty)
        textEditDirty = true
    }

    fun trimText(id: String, startDeltaMs: Long, endDeltaMs: Long) {
        editText(id) { item ->
            val minimum = 100L
            val start = (item.startMs + startDeltaMs).coerceAtLeast(0L)
            val end = (item.endMs + endDeltaMs).coerceAtMost(_state.value.project.totalDurationMs)
            if (end - start < minimum) item else item.copy(startMs = start, endMs = end)
        }
    }

    fun deleteText(id: String) {
        val p = _state.value.project
        commit(p.copy(texts = p.texts.filterNot { it.id == id }))
        textEditDirty = false
    }

    fun beginTextDrag(id: String) = selectText(id)

    /** Pinch to resize, twist to rotate, drag to move (all from the preview). */
    fun transformText(id: String, dxFraction: Float, dyFraction: Float, zoom: Float, rotationDeg: Float) =
        editText(id) {
            it.copy(
                x = (it.x + dxFraction).coerceIn(0.05f, 0.95f),
                y = (it.y + dyFraction).coerceIn(0.05f, 0.95f),
                sizeScale = (it.sizeScale * zoom).coerceIn(0.3f, 4f),
                rotation = (it.rotation + rotationDeg) % 360f,
            )
        }

    fun duplicateText(id: String) {
        val p = _state.value.project
        val src = p.texts.firstOrNull { it.id == id } ?: return
        val copy = src.copy(id = UUID.randomUUID().toString(), x = (src.x + 0.05f).coerceAtMost(0.95f), y = (src.y + 0.05f).coerceAtMost(0.95f))
        commit(p.copy(texts = p.texts + copy))
        textEditDirty = true
        _state.update { it.copy(selectedTextId = copy.id, panel = EditorPanel.TextEdit) }
    }

    // ---- transform, transition, audio fades ------------------------------------------------

    private fun withSelectedClip(block: (EditProject, String) -> EditProject) {
        val s = _state.value
        val id = s.selectedClipId ?: return
        commit(block(s.project, id))
    }

    private fun updateClipAcrossTracks(
        project: EditProject,
        clipId: String,
        transform: (Clip) -> Clip,
    ): EditProject = if (project.clips.any { it.id == clipId }) {
        project.copy(clips = project.clips.map { if (it.id == clipId) transform(it) else it })
    } else {
        MultiTrackTimelineOps.updateClip(project, clipId, transform)
    }

    fun rotateSelected() = withSelectedClip { p, id -> updateClipAcrossTracks(p, id) { it.copy(rotation = (it.rotation + 90) % 360) } }

    fun toggleMirrorSelected() = withSelectedClip { p, id -> updateClipAcrossTracks(p, id) { it.copy(mirror = !it.mirror) } }

    fun setCrop(zoom: Float, panX: Float, panY: Float) =
        withSelectedClip { p, id -> updateClipAcrossTracks(p, id) { it.copy(zoom = zoom.coerceIn(1f, 4f), panX = panX.coerceIn(-1f, 1f), panY = panY.coerceIn(-1f, 1f)) } }

    fun resetTransform() = withSelectedClip { p, id -> updateClipAcrossTracks(p, id) { it.copy(rotation = 0, mirror = false, zoom = 1f, panX = 0f, panY = 0f) } }

    fun setTransition(type: TransitionType) {
        withSelectedClip { p, id -> updateClipAcrossTracks(p, id) { it.copy(transition = type) } }
        showTransitionSpot()
    }

    /** Volume and fades are one edit so a single undo reverts them together. */
    fun setClipAudio(clipId: String, volume: Float, fadeInMs: Long, fadeOutMs: Long) {
        val p = _state.value.project
        val updated = updateClipAcrossTracks(p, clipId) {
            it.copy(volume = volume.coerceIn(0f, 1f), fadeInMs = fadeInMs.coerceAtLeast(0L), fadeOutMs = fadeOutMs.coerceAtLeast(0L))
        }
        commit(updated)
    }

    // ---- stickers -----------------------------------------------------------------------

    fun addEmoji(emoji: String) = addSticker(StickerKind.Emoji, emoji)

    fun addImageSticker(uri: String) {
        viewModelScope.launch {
            val file = mediaRepository.importSticker(uri) // IO
            if (file == null) post("Could not load that image") else addSticker(StickerKind.Image, file)
        }
    }

    private fun addSticker(kind: StickerKind, content: String) {
        val p = _state.value.project
        val total = p.totalDurationMs
        if (total <= 0L) return
        val end = minOf(_position.value + 3000L, total)
        val start = maxOf(0L, minOf(_position.value, end - 1000L))
        val item = StickerItem(UUID.randomUUID().toString(), kind, content, start, end)
        commit(p.copy(stickers = p.stickers + item))
        textEditDirty = true
        _state.update { it.copy(selectedStickerId = item.id, selectedTextId = null, panel = EditorPanel.Stickers) }
    }

    fun selectSticker(id: String) {
        textEditDirty = false
        _state.update { it.copy(selectedStickerId = id, selectedTextId = null, panel = EditorPanel.Stickers) }
    }

    fun beginStickerDrag(id: String) = selectSticker(id)

    fun editSticker(id: String, transform: (StickerItem) -> StickerItem) {
        val p = _state.value.project
        commit(p.copy(stickers = p.stickers.map { if (it.id == id) transform(it) else it }), history = !textEditDirty)
        textEditDirty = true
    }

    fun trimSticker(id: String, startDeltaMs: Long, endDeltaMs: Long) {
        editSticker(id) { item ->
            val minimum = 100L
            val start = (item.startMs + startDeltaMs).coerceAtLeast(0L)
            val end = (item.endMs + endDeltaMs).coerceAtMost(_state.value.project.totalDurationMs)
            if (end - start < minimum) item else item.copy(startMs = start, endMs = end)
        }
    }

    fun deleteSticker(id: String) {
        val p = _state.value.project
        commit(p.copy(stickers = p.stickers.filterNot { it.id == id }))
        textEditDirty = false
    }

    fun transformSticker(id: String, dxFraction: Float, dyFraction: Float, zoom: Float, rotationDeg: Float) =
        editSticker(id) {
            it.copy(
                x = (it.x + dxFraction).coerceIn(0.02f, 0.98f),
                y = (it.y + dyFraction).coerceIn(0.02f, 0.98f),
                scale = (it.scale * zoom).coerceIn(0.2f, 5f),
                rotation = (it.rotation + rotationDeg) % 360f,
            )
        }

    // ---- captions (imported subtitle files) -----------------------------------------------

    fun importCaptions(uri: String) {
        viewModelScope.launch {
            val text = mediaRepository.readText(uri) // IO
            val cues = SrtParser.parse(text)
            if (cues.isEmpty()) {
                post("No subtitles found in that file")
                return@launch
            }
            val p = _state.value.project
            val total = p.totalDurationMs
            val items = cues.filter { it.startMs < total }.map { cue ->
                TextItem(
                    id = UUID.randomUUID().toString(),
                    text = cue.text,
                    startMs = cue.startMs,
                    endMs = cue.endMs.coerceAtMost(total),
                    y = 0.86f,
                    sizeScale = 0.8f,
                    backgroundArgb = 0xCC000000.toInt(),
                    isCaption = true,
                )
            }
            if (items.isEmpty()) {
                post("The subtitles start after the end of the video")
                return@launch
            }
            // A new import replaces the previous captions.
            commit(p.copy(texts = p.texts.filterNot { it.isCaption } + items))
            post("Added ${items.size} captions")
        }
    }

    fun removeCaptions() {
        val p = _state.value.project
        commit(p.copy(texts = p.texts.filterNot { it.isCaption }))
    }

    // ---- music --------------------------------------------------------------------------

    fun setMusic(uri: String) {
        viewModelScope.launch {
            val name = mediaRepository.displayName(uri) // IO
            val duration = mediaRepository.audioDuration(uri) // IO
            commit(_state.value.project.copy(music = MusicTrack(uri, name, duration)))
        }
    }

    fun removeMusic() = commit(_state.value.project.copy(music = null))

    fun setMusicVolume(volume: Float) = commit(_state.value.project.copy(musicVolume = volume.coerceIn(0f, 1f)))

    fun setMusicFades(fadeInMs: Long, fadeOutMs: Long) =
        commit(_state.value.project.copy(musicFadeInMs = fadeInMs.coerceAtLeast(0L), musicFadeOutMs = fadeOutMs.coerceAtLeast(0L)))

    // ---- look and canvas ----------------------------------------------------------------

    /** Filters and adjustments apply to the selected clip only. */
    fun setFilter(filter: FilterPreset) = updateSelectedLook { it.copy(filter = filter) }

    fun setAdjust(brightness: Float, contrast: Float, saturation: Float) =
        updateSelectedLook { it.copy(brightness = brightness, contrast = contrast, saturation = saturation) }

    fun resetLook() = updateSelectedLook { Look() }

    fun applyLookToAll() {
        val s = _state.value
        val selectedId = s.selectedClipId ?: return
        val selected = s.project.clips.firstOrNull { it.id == selectedId }
            ?: s.project.timelineTracks.asSequence().flatMap { it.clips.asSequence() }
                .firstOrNull { it.clip.id == selectedId }?.clip
            ?: return
        val look = selected.look
        var updated = s.project.copy(clips = s.project.clips.map { it.copy(look = look) })
        updated.timelineTracks.forEach { track ->
            track.clips.forEach { placed ->
                updated = MultiTrackTimelineOps.updateClip(updated, placed.clip.id) { it.copy(look = look) }
            }
        }
        commit(updated)
    }

    private fun updateSelectedLook(transform: (Look) -> Look) {
        val s = _state.value
        val id = s.selectedClipId ?: return
        val updated = updateClipAcrossTracks(s.project, id) { it.copy(look = transform(it.look)) }
        commit(updated)
    }

    /** The preview shows the clip under the playhead, so bring the playhead to the clip being edited. */
    private fun moveToSelectedClip() {
        val s = _state.value
        val id = s.selectedClipId ?: return
        val clips = s.project.clips
        val i = clips.indexOfFirst { it.id == id }
        if (i < 0) return
        val start = clips.take(i).sumOf { it.outputDurationMs }
        val end = start + clips[i].outputDurationMs
        val pos = _position.value
        if (pos < start || pos >= end) {
            preview.seekToOutput(start)
            _position.value = start
        }
    }

    fun setAspect(aspect: AspectOption) = commit(_state.value.project.copy(aspect = aspect))

    // ---- undo / redo --------------------------------------------------------------------

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.project)
        commit(previous, history = false)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_state.value.project)
        commit(next, history = false)
    }

    /** Single entry point for every project change: history, selection, then preview sync. */
    private fun commit(newProject: EditProject, history: Boolean = true) {
        val old = _state.value.project
        val p = TimelineOps.normalize(newProject)
        if (p == old) {
            refreshHistoryFlags()
            return
        }
        if (history) {
            undoStack.addLast(old)
            if (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
            redoStack.clear()
        }
        val pos = _position.value.coerceIn(0L, p.totalDurationMs)

        _state.update { s ->
            val clipId = s.selectedClipId?.takeIf { id ->
                p.clips.any { it.id == id } || p.timelineTracks.any { track -> track.clips.any { it.clip.id == id } }
            } ?: p.clips.firstOrNull()?.id
            val textId = s.selectedTextId?.takeIf { id -> p.texts.any { it.id == id } }
            val stickerId = s.selectedStickerId?.takeIf { id -> p.stickers.any { it.id == id } }
            s.copy(
                project = p,
                selectedClipId = clipId,
                selectedTextId = textId,
                selectedStickerId = stickerId,
                panel = if (s.panel == EditorPanel.TextEdit && textId == null) EditorPanel.None else s.panel,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }

        if (old.clips.map { it.structure() } != p.clips.map { it.structure() }) {
            preview.setClips(p.clips, pos)
            _position.value = pos
        } else if (old.clips != p.clips) {
            preview.updateClips(p.clips)
            _position.value = preview.currentOutputPositionMs().coerceIn(0L, p.totalDurationMs)
        }
        if (old.music != p.music || old.musicVolume != p.musicVolume ||
            old.musicFadeInMs != p.musicFadeInMs || old.musicFadeOutMs != p.musicFadeOutMs
        ) {
            preview.setMusic(p.music, p.musicVolume, p.musicFadeInMs, p.musicFadeOutMs)
        }
        preview.updateFades(_position.value)
        scheduleAutosave()
    }

    private fun refreshHistoryFlags() =
        _state.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }

    /** Identity of "what media plays": if unchanged, the player playlist is left alone. */
    private fun Clip.structure() = "$id|$uri|$trimStartMs|$trimEndMs"

    // ---- export -------------------------------------------------------------------------

    fun openExportDialog() {
        preview.pause()
        if (!exportCoordinator.isBusy) exportCoordinator.reset()
        _state.update { it.copy(showExportDialog = true) }
    }

    /** Hides the dialog; a running export keeps going in the background. */
    fun hideExportDialog() = _state.update { it.copy(showExportDialog = false) }

    fun closeExportDialog() {
        exportCoordinator.reset()
        _state.update { it.copy(showExportDialog = false) }
    }

    fun setResolution(r: ExportResolution) = _state.update { it.copy(resolution = r) }

    fun startExport() {
        val s = _state.value
        if (s.project.clips.isEmpty() || exportCoordinator.isBusy) return
        resumeAt = _position.value
        preview.releaseForExport()
        exportCoordinator.start(s.project, s.resolution)
    }

    fun cancelExport() = exportCoordinator.cancel()

    // ---- misc ---------------------------------------------------------------------------

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun post(text: String) = _state.update { it.copy(message = text) }

    override fun onCleared() {
        preview.release()
    }

    companion object {
        private const val MAX_HISTORY = 50

        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as VideoEditorApp).container
                EditorViewModel(
                    c.mediaRepository,
                    c.projectRepository,
                    c.selection,
                    c.createPreviewController(),
                    c.exportCoordinator,
                )
            }
        }
    }
}
