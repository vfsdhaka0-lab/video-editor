package com.example.videoeditor.domain.usecase

import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.domain.repository.MediaRepository

class GetDeviceVideosUseCase(private val repository: MediaRepository) {
    suspend operator fun invoke(): List<VideoItem> = repository.getVideos()
}
