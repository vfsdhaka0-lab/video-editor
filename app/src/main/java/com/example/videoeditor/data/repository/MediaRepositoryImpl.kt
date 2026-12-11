package com.example.videoeditor.data.repository

import com.example.videoeditor.data.media.MediaStoreDataSource
import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.domain.repository.MediaRepository

class MediaRepositoryImpl(
    private val dataSource: MediaStoreDataSource,
) : MediaRepository {
    override suspend fun getVideos(): List<VideoItem> = dataSource.queryVideos()
}
