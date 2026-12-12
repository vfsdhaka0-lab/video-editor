package com.example.videoeditor.domain.session

import com.example.videoeditor.domain.model.VideoItem

/** Hands gallery selections to the editor. [version] changes on every new project. */
class SelectionHolder {
    var videos: List<VideoItem> = emptyList()
        private set
    var version: Int = 0
        private set

    private var pendingAppend: List<VideoItem> = emptyList()

    fun set(newVideos: List<VideoItem>) {
        videos = newVideos
        pendingAppend = emptyList()
        version++
    }

    /** Videos picked via "+" in the editor, to be added to the current project. */
    fun queueAppend(extra: List<VideoItem>) {
        pendingAppend = extra
    }

    fun takeAppend(): List<VideoItem> = pendingAppend.also { pendingAppend = emptyList() }
}
