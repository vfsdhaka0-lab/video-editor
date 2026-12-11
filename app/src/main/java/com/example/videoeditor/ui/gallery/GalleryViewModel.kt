package com.example.videoeditor.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.videoeditor.VideoEditorApp
import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.domain.usecase.GetDeviceVideosUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GalleryUiState(
    val isLoading: Boolean = false,
    val videos: List<VideoItem> = emptyList(),
    /** Ordered: the tap order becomes the clip order in the timeline later. */
    val selectedIds: List<Long> = emptyList(),
    val error: String? = null,
)

class GalleryViewModel(
    private val getDeviceVideos: GetDeviceVideosUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(GalleryUiState())
    val state: StateFlow<GalleryUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val videos = getDeviceVideos()
                val ids = videos.mapTo(HashSet()) { it.id }
                _state.update { s ->
                    s.copy(
                        isLoading = false,
                        videos = videos,
                        selectedIds = s.selectedIds.filter { it in ids },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.message ?: "Could not load videos") }
            }
        }
    }

    fun toggleSelection(id: Long) = _state.update { s ->
        s.copy(selectedIds = if (id in s.selectedIds) s.selectedIds - id else s.selectedIds + id)
    }

    fun clearSelection() = _state.update { it.copy(selectedIds = emptyList()) }

    /** Selected videos in the order the user tapped them. */
    fun selectedVideos(): List<VideoItem> {
        val s = _state.value
        val byId = s.videos.associateBy { it.id }
        return s.selectedIds.mapNotNull { byId[it] }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as VideoEditorApp
                GalleryViewModel(app.container.getDeviceVideos)
            }
        }
    }
}
