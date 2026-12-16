package com.example.videoeditor.di

import android.content.Context
import com.example.videoeditor.data.media.MediaStoreDataSource
import com.example.videoeditor.data.media.MetadataReader
import com.example.videoeditor.data.repository.ExportRepositoryImpl
import com.example.videoeditor.data.repository.MediaRepositoryImpl
import com.example.videoeditor.data.repository.ProjectRepositoryImpl
import com.example.videoeditor.domain.repository.ExportRepository
import com.example.videoeditor.domain.repository.MediaRepository
import com.example.videoeditor.domain.repository.ProjectRepository
import com.example.videoeditor.domain.session.SelectionHolder
import com.example.videoeditor.domain.usecase.GetDeviceVideosUseCase
import com.example.videoeditor.editor.ExportCoordinator
import com.example.videoeditor.editor.ExportManager
import com.example.videoeditor.editor.PreviewController

/** Hand-written dependency container: one place that wires the layers together. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val mediaRepository: MediaRepository = MediaRepositoryImpl(
        MediaStoreDataSource(appContext.contentResolver),
        MetadataReader(appContext),
    )
    val exportRepository: ExportRepository = ExportRepositoryImpl(appContext)
    val projectRepository: ProjectRepository = ProjectRepositoryImpl(appContext)
    val selection = SelectionHolder()
    val exportManager = ExportManager(appContext)
    val exportCoordinator = ExportCoordinator(appContext, exportManager, exportRepository)

    val getDeviceVideos = GetDeviceVideosUseCase(mediaRepository)

    fun createPreviewController() = PreviewController(appContext)
}
