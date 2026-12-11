package com.example.videoeditor.di

import android.content.Context
import com.example.videoeditor.data.media.MediaStoreDataSource
import com.example.videoeditor.data.repository.MediaRepositoryImpl
import com.example.videoeditor.domain.repository.MediaRepository
import com.example.videoeditor.domain.usecase.GetDeviceVideosUseCase

/** Hand-written dependency container: one place that wires the layers together. */
class AppContainer(context: Context) {
    private val mediaDataSource = MediaStoreDataSource(context.contentResolver)
    private val mediaRepository: MediaRepository = MediaRepositoryImpl(mediaDataSource)

    val getDeviceVideos = GetDeviceVideosUseCase(mediaRepository)
}
