@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

sealed interface ExportEvent {
    data class Progress(val fraction: Float) : ExportEvent
    data class Finished(val file: File) : ExportEvent
    data class Error(val message: String) : ExportEvent
}

/**
 * Runs a Media3 Transformer export and reports progress as a Flow.
 *
 * Collect it from the main thread: Transformer must be started and polled on the thread with
 * the application Looper. The encoding itself runs on Transformer's own background threads,
 * so the UI stays responsive. Cancelling the collector cancels the export.
 */
class ExportManager(context: Context) {
    private val appContext = context.applicationContext

    fun export(project: EditProject, resolution: ExportResolution): Flow<ExportEvent> = callbackFlow {
        val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "export_${System.currentTimeMillis()}.mp4")
        var finished = false

        val transformer = Transformer.Builder(appContext)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished = true
                    trySend(ExportEvent.Finished(outFile))
                    close()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    trySend(ExportEvent.Error(exportException.message ?: "Export failed"))
                    close()
                }
            })
            .build()

        try {
            transformer.start(CompositionBuilder.build(project, resolution), outFile.absolutePath)
        } catch (e: Exception) {
            trySend(ExportEvent.Error(e.message ?: "Could not start export"))
            close()
        }

        val holder = ProgressHolder()
        val poller = launch {
            while (isActive) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    trySend(ExportEvent.Progress(holder.progress / 100f))
                }
                delay(250)
            }
        }

        awaitClose {
            poller.cancel()
            if (!finished) {
                transformer.cancel()
                outFile.delete()
            }
        }
    }
}
