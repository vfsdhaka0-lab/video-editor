package com.example.videoeditor.domain

import com.example.videoeditor.domain.editing.MultiTrackTimelineOps
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.TimelineTrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTrackTimelineOpsTest {
    private fun clip(id: String, durationMs: Long = 5_000L) =
        Clip(id, "content://$id", id, durationMs, 1920, 1080, 0L, durationMs)

    @Test
    fun tracks_are_created_with_stable_type_and_order() {
        var project = EditProject()
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Video, newId = { "v1" })
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Video, newId = { "v2" })
        assertEquals(listOf("V1", "V2"), project.timelineTracks.map { it.name })
        assertEquals(listOf(0, 1), project.timelineTracks.map { it.order })
    }

    @Test
    fun clips_can_overlap_and_keep_independent_start_positions() {
        var project = MultiTrackTimelineOps.addTrack(EditProject(), TimelineTrackType.Video, newId = { "v1" })
        project = MultiTrackTimelineOps.addClip(project, "v1", clip("a"), 0L)
        project = MultiTrackTimelineOps.addClip(project, "v1", clip("b"), 2_000L)
        val lane = project.timelineTracks.single()
        assertEquals(listOf(0L, 2_000L), lane.clips.map { it.startMs })
        assertEquals(7_000L, project.timelineDurationMs)
    }

    @Test
    fun moving_clip_between_compatible_tracks_preserves_clip_and_changes_start() {
        var project = MultiTrackTimelineOps.addTrack(EditProject(), TimelineTrackType.Video, newId = { "v1" })
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Video, newId = { "v2" })
        project = MultiTrackTimelineOps.addClip(project, "v1", clip("a"), 1_000L)
        project = MultiTrackTimelineOps.moveClip(project, "a", "v2", 8_000L)
        assertTrue(project.timelineTracks[0].clips.isEmpty())
        assertEquals("a", project.timelineTracks[1].clips.single().clip.id)
        assertEquals(8_000L, project.timelineTracks[1].clips.single().startMs)
    }

    @Test
    fun locked_tracks_reject_clip_moves_and_deletes() {
        var project = MultiTrackTimelineOps.addTrack(EditProject(), TimelineTrackType.Video, newId = { "v1" })
        project = MultiTrackTimelineOps.addClip(project, "v1", clip("a"), 0L)
        project = MultiTrackTimelineOps.setTrackLocked(project, "v1", true)
        val moved = MultiTrackTimelineOps.moveClip(project, "a", "v1", 3_000L)
        val deleted = MultiTrackTimelineOps.deleteClip(project, "a")
        assertEquals(0L, moved.timelineTracks.single().clips.single().startMs)
        assertEquals(1, deleted.timelineTracks.single().clips.size)
    }

    @Test
    fun reorder_updates_order_indexes() {
        var project = EditProject()
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Audio, newId = { "a1" })
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Audio, newId = { "a2" })
        project = MultiTrackTimelineOps.addTrack(project, TimelineTrackType.Audio, newId = { "a3" })
        project = MultiTrackTimelineOps.reorderTrack(project, "a3", 0)
        assertEquals(listOf("a3", "a1", "a2"), project.timelineTracks.map { it.id })
        assertEquals(listOf(0, 1, 2), project.timelineTracks.map { it.order })
    }

    @Test
    fun locked_and_hidden_flags_are_independent() {
        var project = MultiTrackTimelineOps.addTrack(EditProject(), TimelineTrackType.Video, newId = { "v1" })
        project = MultiTrackTimelineOps.setTrackLocked(project, "v1", true)
        project = MultiTrackTimelineOps.setTrackHidden(project, "v1", true)
        val track = project.timelineTracks.single()
        assertTrue(track.isLocked)
        assertTrue(track.isHidden)
        assertFalse(track.isMuted)
    }
}
