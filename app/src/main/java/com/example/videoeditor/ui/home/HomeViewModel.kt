package com.example.videoeditor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.videoeditor.VideoEditorApp
import com.example.videoeditor.domain.model.ProjectSummary
import com.example.videoeditor.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HomeViewModel(private val repository: ProjectRepository) : ViewModel() {
    private val _projects = MutableStateFlow<List<ProjectSummary>>(emptyList())
    val projects: StateFlow<List<ProjectSummary>> = _projects.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _projects.value = repository.list() } // IO inside
    }

    fun delete(id: String) {
        viewModelScope.launch {
            repository.delete(id)
            _projects.value = repository.list()
        }
    }

    fun rename(id: String, name: String) {
        viewModelScope.launch {
            repository.rename(id, name.trim().ifEmpty { "Untitled" })
            _projects.value = repository.list()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                HomeViewModel((this[APPLICATION_KEY] as VideoEditorApp).container.projectRepository)
            }
        }
    }
}
