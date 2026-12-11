package com.example.videoeditor.domain.repository

import com.example.videoeditor.domain.model.SavedVideo

interface ExportRepository {
    /** Moves the finished MP4 at [path] into the user's gallery and deletes the temp file. */
    suspend fun saveToGallery(path: String): SavedVideo
}
