package com.example.videoeditor.domain.repository

import com.example.videoeditor.domain.model.VideoItem

/** Contract the domain needs; implemented in the data layer. */
interface MediaRepository {
    /** Videos visible to the app, newest first. Safe to call from any dispatcher. */
    suspend fun getVideos(): List<VideoItem>
}
