package com.example.videoeditor.domain.model

/** Logical lane type. Video and audio lanes can contain independently positioned clips. */
enum class TimelineTrackType {
    Video,
    Audio,
}

/**
 * A clip instance placed at an absolute timeline position. The source [clip] retains all existing
 * trim, speed, volume, crop and look settings; [startMs] is its position on this track.
 */
data class TimelineTrackClip(
    val clip: Clip,
    val startMs: Long,
) {
    val endMs: Long get() = startMs + clip.outputDurationMs
}

/**
 * An independent timeline lane. A locked lane rejects edits; a hidden video lane and a muted audio
 * lane are persisted as editor state for the renderer to honor in the multi-track rendering update.
 */
data class TimelineTrack(
    val id: String,
    val name: String,
    val type: TimelineTrackType,
    val order: Int,
    val clips: List<TimelineTrackClip> = emptyList(),
    val isMuted: Boolean = false,
    val isHidden: Boolean = false,
    val isLocked: Boolean = false,
)
