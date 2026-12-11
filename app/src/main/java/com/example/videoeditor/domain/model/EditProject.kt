package com.example.videoeditor.domain.model

/**
 * One piece of the timeline: a trimmed range of a source video, played at [speed].
 * Splitting a clip produces two Clips that share the same [uri].
 */
data class Clip(
    val id: String,
    val uri: String,
    val name: String,
    val sourceDurationMs: Long,
    val width: Int,
    val height: Int,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val speed: Float = 1f,
) {
    /** How long the clip lasts in the final video (trimmed length divided by speed). */
    val outputDurationMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong()
}

enum class TextPosition { Top, Center, Bottom }

/** Text shown from [startMs] to [endMs] on the output timeline. */
data class TextItem(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val position: TextPosition = TextPosition.Bottom,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
)

data class MusicTrack(val uri: String, val name: String)

data class EditProject(
    val clips: List<Clip> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    val music: MusicTrack? = null,
    val keepOriginalAudio: Boolean = true,
) {
    val totalDurationMs: Long get() = clips.sumOf { it.outputDurationMs }
}

enum class ExportResolution(val label: String, val shortSide: Int, val longSide: Int) {
    P720("720p", 720, 1280),
    P1080("1080p", 1080, 1920),
}

data class SavedVideo(val uri: String?, val location: String)

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val progress: Float) : ExportState
    data object Saving : ExportState
    data class Done(val savedUri: String?, val location: String) : ExportState
    data class Failed(val message: String) : ExportState
}
