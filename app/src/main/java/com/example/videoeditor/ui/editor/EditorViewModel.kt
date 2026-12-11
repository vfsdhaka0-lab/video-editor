package com.example.videoeditor.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.Player
import com.example.videoeditor.VideoEditorApp
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.repository.ExportRepository
import com.example.videoeditor.domain.repository.MediaRepository
import com.example.videoeditor.domain.session.SelectionHolder
import com.example.videoeditor.editor.ExportEvent
import com.example.videoeditor.editor.ExportManager
import com.example.videoeditor.editor.PreviewController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class EditorUiState(
    val isLoading: Boolean = false,
    val project: EditProject = EditProject(),
    val selectedClipId: String? = null,
    /** Playhead on the output timeline. */
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val showExportDialog: Boolean = false,
    val resolution: ExportResolution = ExportResolution.P720,
    val export: ExportState = ExportState.Idle,
    val message: String? = null,
)

class EditorViewModel(
    private val mediaRepository: MediaRepository,
    private val exportRepository: ExportRepository,
    private val selection: SelectionHolder,
    private val preview: PreviewController,
    private val exporter: ExportManager,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    val player: Player get() = preview.player

    private var openedVersion = -1
    private var exportJob: Job? = null

    init {
        preview.onPlayingChanged = { playing -> _state.update { it.copy(isPlaying = playing) } }
        viewModelScope.launch {
            while (isActive) {
                delay(100)
                if (preview.isPlaying) {
                    _state.update { it.copy(positionMs = preview.currentOutputPositionMs()) }
                }
            }
        }
    }

    // ---- loading ------------------------------------------------------------------------

    /** Starts a fresh project from the gallery selection (once per selection). */
    fun open() {
        if (openedVersion == selection.version) return
        openedVersion = selection.version
        val videos = selection.videos
        viewModelScope.launch {
            _state.value = EditorUiState(isLoading = true)
            val resolved = mediaRepository.resolveMetadata(videos) // runs on IO
            val clips = TimelineOps.clipsFrom(resolved)
            _state.value = EditorUiState(
                project = EditProject(clips = clips),
                selectedClipId = clips.firstOrNull()?.id,
            )
            preview.setAudio(null, true)
            preview.setClips(clips, 0L)
        }
    }

    // ---- playback -----------------------------------------------------------------------

    fun togglePlay() = preview.togglePlay()

    fun pause() = preview.pause()

    fun scrubTo(ms: Long) {
        preview.seekToOutput(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun selectClip(id: String) {
        val clips = _state.value.project.clips
        val start = clips.takeWhile { it.id != id }.sumOf { it.outputDurationMs }
        _state.update { it.copy(selectedClipId = id) }
        scrubTo(start)
    }

    // ---- timeline edits -----------------------------------------------------------------

    fun split() {
        val s = _state.value
        val result = TimelineOps.splitAt(s.project, s.positionMs)
        if (result == null) post("Move the playhead inside a clip, away from its edges.") else applyProject(result)
    }

    fun deleteSelected() {
        val s = _state.value
        val id = s.selectedClipId ?: return
        if (s.project.clips.size <= 1) {
            post("A project needs at least one clip.")
            return
        }
        applyProject(TimelineOps.delete(s.project, id))
    }

    fun moveSelected(delta: Int) {
        val s = _state.value
        val id = s.selectedClipId ?: return
        applyProject(TimelineOps.move(s.project, id, delta))
    }

    fun setTrim(clipId: String, startMs: Long, endMs: Long) =
        applyProject(TimelineOps.setTrim(_state.value.project, clipId, startMs, endMs))

    fun setSpeed(clipId: String, speed: Float) =
        applyProject(TimelineOps.setSpeed(_state.value.project, clipId, speed))

    private fun applyProject(project: EditProject) {
        val p = TimelineOps.normalize(project)
        val pos = preview.currentOutputPositionMs().coerceIn(0L, p.totalDurationMs)
        _state.update { s ->
            val sel = s.selectedClipId?.takeIf { id -> p.clips.any { it.id == id } } ?: p.clips.firstOrNull()?.id
            s.copy(project = p, selectedClipId = sel, positionMs = pos)
        }
        preview.setClips(p.clips, pos)
    }

    // ---- text and music -----------------------------------------------------------------

    fun addText(item: TextItem) =
        _state.update { it.copy(project = it.project.copy(texts = it.project.texts + item)) }

    fun removeText(id: String) =
        _state.update { it.copy(project = it.project.copy(texts = it.project.texts.filterNot { t -> t.id == id })) }

    fun setMusic(uri: String) {
        viewModelScope.launch {
            val track = MusicTrack(uri, mediaRepository.displayName(uri)) // IO
            _state.update { it.copy(project = it.project.copy(music = track)) }
            preview.setAudio(track, _state.value.project.keepOriginalAudio)
        }
    }

    fun removeMusic() {
        _state.update { it.copy(project = it.project.copy(music = null)) }
        preview.setAudio(null, _state.value.project.keepOriginalAudio)
    }

    fun setKeepOriginalAudio(keep: Boolean) {
        _state.update { it.copy(project = it.project.copy(keepOriginalAudio = keep)) }
        preview.setAudio(_state.value.project.music, keep)
    }

    // ---- export -------------------------------------------------------------------------

    fun openExportDialog() {
        preview.pause()
        _state.update { it.copy(showExportDialog = true, export = ExportState.Idle) }
    }

    fun closeExportDialog() = _state.update { it.copy(showExportDialog = false, export = ExportState.Idle) }

    fun setResolution(r: ExportResolution) = _state.update { it.copy(resolution = r) }

    fun startExport() {
        val s = _state.value
        if (s.project.clips.isEmpty()) return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _state.update { it.copy(export = ExportState.Running(0f)) }
            var output: File? = null
            var failed = false
            try {
                // Collected on the main thread (required by Transformer); encoding runs elsewhere.
                exporter.export(s.project, s.resolution).collect { event ->
                    when (event) {
                        is ExportEvent.Progress ->
                            _state.update { it.copy(export = ExportState.Running(event.fraction.coerceIn(0f, 1f))) }
                        is ExportEvent.Finished -> output = event.file
                        is ExportEvent.Error -> {
                            failed = true
                            _state.update { it.copy(export = ExportState.Failed(event.message)) }
                        }
                    }
                }
                val file = output
                if (!failed && file != null) {
                    _state.update { it.copy(export = ExportState.Saving) }
                    val saved = exportRepository.saveToGallery(file.absolutePath) // IO
                    _state.update { it.copy(export = ExportState.Done(saved.uri, saved.location)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(export = ExportState.Failed(e.message ?: "Export failed")) }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        _state.update { it.copy(export = ExportState.Idle) }
    }

    // ---- misc ---------------------------------------------------------------------------

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun post(text: String) = _state.update { it.copy(message = text) }

    override fun onCleared() {
        preview.release()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as VideoEditorApp).container
                EditorViewModel(
                    c.mediaRepository,
                    c.exportRepository,
                    c.selection,
                    c.createPreviewController(),
                    c.exportManager,
                )
            }
        }
    }
}
