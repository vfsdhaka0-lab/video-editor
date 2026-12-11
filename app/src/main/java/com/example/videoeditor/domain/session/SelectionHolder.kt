package com.example.videoeditor.domain.session

import com.example.videoeditor.domain.model.VideoItem

/** Hands the gallery selection to the editor. [version] changes on every new selection. */
class SelectionHolder {
    var videos: List<VideoItem> = emptyList()
        private set
    var version: Int = 0
        private set

    fun set(newVideos: List<VideoItem>) {
        videos = newVideos
        version++
    }
}
