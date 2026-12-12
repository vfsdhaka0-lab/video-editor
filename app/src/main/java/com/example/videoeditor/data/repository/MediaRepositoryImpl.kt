package com.example.videoeditor.data.repository

import com.example.videoeditor.data.media.MediaStoreDataSource
import com.example.videoeditor.data.media.MetadataReader
import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.domain.repository.MediaRepository

class MediaRepositoryImpl(
    private val dataSource: MediaStoreDataSource,
    private val metadataReader: MetadataReader,
) : MediaRepository {
    override suspend fun getVideos(): List<VideoItem> = dataSource.queryVideos()

    override suspend fun resolveMetadata(videos: List<VideoItem>): List<VideoItem> =
        videos.map { metadataReader.resolve(it) }

    override suspend fun isAvailable(uri: String): Boolean = metadataReader.isAvailable(uri)

    override suspend fun displayName(uri: String): String = metadataReader.displayName(uri)
}
