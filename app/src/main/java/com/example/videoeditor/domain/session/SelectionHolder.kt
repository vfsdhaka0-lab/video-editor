package com.example.videoeditor.domain.session

import com.example.videoeditor.domain.model.VideoItem

/**
 * Tells the editor what to open. [version] changes whenever a new project is started or a saved
 * one is opened; [openProjectId] is set when a saved project should be loaded.
 */
class SelectionHolder {
    var videos: List<VideoItem> = emptyList()
        private set
    var openProjectId: String? = null
        private set
    var version: Int = 0
        private set

    private var pendingAppend: List<VideoItem> = emptyList()

    /** Start a new project from gallery videos. */
    fun set(newVideos: List<VideoItem>) {
        videos = newVideos
        openProjectId = null
        pendingAppend = emptyList()
        version++
    }

    /** Open a saved project. */
    fun openProject(id: String) {
        videos = emptyList()
        openProjectId = id
        pendingAppend = emptyList()
        version++
    }

    /** Videos picked via "+" in the editor, to be added to the current project. */
    fun queueAppend(extra: List<VideoItem>) {
        pendingAppend = extra
    }

    fun takeAppend(): List<VideoItem> = pendingAppend.also { pendingAppend = emptyList() }
}
