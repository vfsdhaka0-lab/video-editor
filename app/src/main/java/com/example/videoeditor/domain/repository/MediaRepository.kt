package com.example.videoeditor.domain.repository

import com.example.videoeditor.domain.model.VideoItem

/** Contract the domain needs; implemented in the data layer. */
interface MediaRepository {
    /** Videos visible to the app, newest first. Safe to call from any dispatcher. */
    suspend fun getVideos(): List<VideoItem>

    /** Re-reads exact duration and rotation-corrected size for the given videos. */
    suspend fun resolveMetadata(videos: List<VideoItem>): List<VideoItem>

    /** True if the file behind [uri] can still be opened (it may have been deleted or moved). */
    suspend fun isAvailable(uri: String): Boolean

    /** Length of an audio file in milliseconds, or 0 if it cannot be read. */
    suspend fun audioDuration(uri: String): Long

    /** Contents of a small text file (used for subtitle files). */
    suspend fun readText(uri: String): String

    /** Copies a picked image into app storage (scaled down) so it stays available. Returns its file URI. */
    suspend fun importSticker(uri: String): String?

    /** Human-readable file name for a content URI (used for the music track). */
    suspend fun displayName(uri: String): String
}
