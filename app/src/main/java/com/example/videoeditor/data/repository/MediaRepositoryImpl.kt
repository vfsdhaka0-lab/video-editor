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

    override suspend fun audioDuration(uri: String): Long = metadataReader.audioDuration(uri)

    override suspend fun readText(uri: String): String = metadataReader.readText(uri)

    override suspend fun importSticker(uri: String): String? = metadataReader.importSticker(uri)

    override suspend fun displayName(uri: String): String = metadataReader.displayName(uri)
}
