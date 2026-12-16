package com.example.videoeditor.editor

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.ExportState
import com.example.videoeditor.domain.repository.ExportRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Owns the running export. It lives as long as the app process (not the editor screen), so closing
 * the editor or switching apps does not cancel it, and a foreground service keeps the process alive.
 * Must be used from the main thread: Transformer requires it.
 */
class ExportCoordinator(
    context: Context,
    private val exporter: ExportManager,
    private val repository: ExportRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()
    private var job: Job? = null

    val isBusy: Boolean
        get() = _state.value.let { it is ExportState.Running || it is ExportState.Saving }

    fun start(project: EditProject, resolution: ExportResolution) {
        if (isBusy) return
        ExportNotifications.ensureChannel(appContext)
        val serviceIntent = Intent(appContext, ExportService::class.java)
        try {
            ContextCompat.startForegroundService(appContext, serviceIntent)
        } catch (e: Exception) {
            // If Android refuses, the export still runs while the app stays open.
        }
        _state.value = ExportState.Running(0f)

        job = scope.launch {
            var output: File? = null
            var failed = false
            var lastPercent = -1
            try {
                exporter.export(project, resolution).collect { event ->
                    when (event) {
                        is ExportEvent.Progress -> {
                            val fraction = event.fraction.coerceIn(0f, 1f)
                            _state.value = ExportState.Running(fraction)
                            val percent = (fraction * 100).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                ExportNotifications.updateProgress(appContext, percent)
                            }
                        }
                        is ExportEvent.Finished -> output = event.file
                        is ExportEvent.Error -> {
                            failed = true
                            _state.value = ExportState.Failed(event.message)
                            ExportNotifications.finished(appContext, false, "Open the app to see the details", null)
                        }
                    }
                }
                val file = output
                if (!failed && file != null) {
                    _state.value = ExportState.Saving
                    val saved = repository.saveToGallery(file.absolutePath) // IO
                    _state.value = ExportState.Done(saved.uri, saved.location)
                    ExportNotifications.finished(appContext, true, "Saved to ${saved.location}", saved.uri)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ExportState.Failed(e.message ?: "Export failed")
                ExportNotifications.finished(appContext, false, "Open the app to see the details", null)
            } finally {
                appContext.stopService(serviceIntent)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = ExportState.Idle
    }

    /** Clears a finished or failed result. Does nothing while an export is running. */
    fun reset() {
        if (!isBusy) _state.value = ExportState.Idle
    }
}
