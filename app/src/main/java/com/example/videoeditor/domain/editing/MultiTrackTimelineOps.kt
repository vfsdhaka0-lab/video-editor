package com.example.videoeditor.domain.editing

import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.TimelineTrack
import com.example.videoeditor.domain.model.TimelineTrackClip
import com.example.videoeditor.domain.model.TimelineTrackType
import java.util.UUID

/** Pure operations for independently positioned timeline lanes. */
object MultiTrackTimelineOps {

    fun addTrack(
        project: EditProject,
        type: TimelineTrackType,
        name: String? = null,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): EditProject {
        val count = project.timelineTracks.count { it.type == type } + 1
        val prefix = if (type == TimelineTrackType.Video) "V" else "A"
        val track = TimelineTrack(
            id = newId(),
            name = name?.takeIf { it.isNotBlank() } ?: "$prefix$count",
            type = type,
            order = project.timelineTracks.size,
        )
        return project.copy(timelineTracks = project.timelineTracks + track)
    }

    fun removeTrack(project: EditProject, trackId: String): EditProject {
        val target = project.timelineTracks.firstOrNull { it.id == trackId } ?: return project
        if (target.isLocked) return project
        return project.copy(timelineTracks = project.timelineTracks
            .filterNot { it.id == trackId }
            .mapIndexed { index, track -> track.copy(order = index) })
    }

    fun addClip(
        project: EditProject,
        trackId: String,
        clip: Clip,
        startMs: Long,
    ): EditProject {
        val track = project.timelineTracks.firstOrNull { it.id == trackId } ?: return project
        if (track.isLocked || project.allClipIds().contains(clip.id)) return project
        return project.updateTrack(trackId) {
            it.copy(clips = (it.clips + TimelineTrackClip(clip, startMs.coerceAtLeast(0L)))
                .sortedBy(TimelineTrackClip::startMs))
        }
    }

    /** Move a clip within or between lanes. Overlap is allowed, as in a professional editor. */
    fun moveClip(
        project: EditProject,
        clipId: String,
        targetTrackId: String,
        startMs: Long,
    ): EditProject {
        val source = project.timelineTracks.firstOrNull { track -> track.clips.any { it.clip.id == clipId } }
            ?: return project
        val target = project.timelineTracks.firstOrNull { it.id == targetTrackId } ?: return project
        if (source.isLocked || target.isLocked || source.type != target.type) return project
        val moving = source.clips.first { it.clip.id == clipId }
        val without = project.updateTrack(source.id) { t -> t.copy(clips = t.clips.filterNot { it.clip.id == clipId }) }
        return without.updateTrack(targetTrackId) { t ->
            t.copy(clips = (t.clips + moving.copy(startMs = startMs.coerceAtLeast(0L)))
                .sortedBy(TimelineTrackClip::startMs))
        }
    }

    fun trimClip(project: EditProject, clipId: String, trimStartMs: Long, trimEndMs: Long): EditProject {
        val location = project.timelineTracks.firstOrNull { t -> t.clips.any { it.clip.id == clipId } }
            ?: return project
        if (location.isLocked) return project
        return project.updateTrack(location.id) { track ->
            track.copy(clips = track.clips.map { placed ->
                if (placed.clip.id != clipId) placed else {
                    val minLength = minOf(TimelineOps.MIN_CLIP_MS, placed.clip.sourceDurationMs)
                    val start = trimStartMs.coerceIn(0L, placed.clip.sourceDurationMs - minLength)
                    val end = trimEndMs.coerceIn(start + minLength, placed.clip.sourceDurationMs)
                    placed.copy(clip = placed.clip.copy(trimStartMs = start, trimEndMs = end))
                }
            })
        }
    }

    fun updateClip(project: EditProject, clipId: String, transform: (Clip) -> Clip): EditProject {
        val track = project.timelineTracks.firstOrNull { t -> t.clips.any { it.clip.id == clipId } }
            ?: return project
        if (track.isLocked) return project
        return project.updateTrack(track.id) { lane ->
            lane.copy(clips = lane.clips.map { placed ->
                if (placed.clip.id == clipId) placed.copy(clip = transform(placed.clip)) else placed
            })
        }
    }

    fun duplicateClip(
        project: EditProject,
        clipId: String,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): EditProject {
        val track = project.timelineTracks.firstOrNull { t -> t.clips.any { it.clip.id == clipId } }
            ?: return project
        if (track.isLocked) return project
        val original = track.clips.first { it.clip.id == clipId }
        val duplicate = original.copy(
            clip = original.clip.copy(id = newId()),
            startMs = original.endMs,
        )
        return project.updateTrack(track.id) { lane ->
            lane.copy(clips = (lane.clips + duplicate).sortedBy(TimelineTrackClip::startMs))
        }
    }

    fun deleteClip(project: EditProject, clipId: String): EditProject {
        val track = project.timelineTracks.firstOrNull { t -> t.clips.any { it.clip.id == clipId } }
            ?: return project
        if (track.isLocked) return project
        return project.updateTrack(track.id) { t -> t.copy(clips = t.clips.filterNot { it.clip.id == clipId }) }
    }

    fun setTrackLocked(project: EditProject, trackId: String, locked: Boolean) =
        project.updateTrack(trackId) { it.copy(isLocked = locked) }

    fun setTrackHidden(project: EditProject, trackId: String, hidden: Boolean) =
        project.updateTrack(trackId) { it.copy(isHidden = hidden) }

    fun setTrackMuted(project: EditProject, trackId: String, muted: Boolean) =
        project.updateTrack(trackId) { it.copy(isMuted = muted) }

    fun reorderTrack(project: EditProject, trackId: String, newOrder: Int): EditProject {
        val oldIndex = project.timelineTracks.indexOfFirst { it.id == trackId }
        if (oldIndex < 0 || newOrder !in project.timelineTracks.indices) return project
        val tracks = project.timelineTracks.toMutableList()
        val moved = tracks.removeAt(oldIndex)
        tracks.add(newOrder, moved)
        return project.copy(timelineTracks = tracks.mapIndexed { index, track -> track.copy(order = index) })
    }

    private fun EditProject.updateTrack(id: String, transform: (TimelineTrack) -> TimelineTrack) =
        copy(timelineTracks = timelineTracks.map { if (it.id == id) transform(it) else it })

    private fun EditProject.allClipIds(): Set<String> =
        clips.map { it.id }.toSet() + timelineTracks.flatMap { it.clips }.map { it.clip.id }
}
