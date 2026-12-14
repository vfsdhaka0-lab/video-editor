package com.example.videoeditor.domain

import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineOpsTest {

    private fun clip(id: String, durationMs: Long = 10_000L, speed: Float = 1f) =
        Clip(id, "content://$id", id, durationMs, 1920, 1080, 0L, durationMs, speed)

    @Test
    fun split_in_the_middle_makes_two_clips_with_same_total() {
        val p = EditProject(clips = listOf(clip("a")))
        val r = TimelineOps.splitAt(p, 4_000L) { "b" }!!
        assertEquals(2, r.clips.size)
        assertEquals(4_000L, r.clips[0].trimEndMs)
        assertEquals(4_000L, r.clips[1].trimStartMs)
        assertEquals(10_000L, r.totalDurationMs)
    }

    @Test
    fun split_too_close_to_an_edge_is_rejected() {
        val p = EditProject(clips = listOf(clip("a")))
        assertNull(TimelineOps.splitAt(p, 100L))
        assertNull(TimelineOps.splitAt(p, 9_900L))
    }

    @Test
    fun split_accounts_for_speed() {
        val p = EditProject(clips = listOf(clip("a", speed = 2f)))
        assertEquals(5_000L, p.totalDurationMs)
        val r = TimelineOps.splitAt(p, 1_000L) { "b" }!!
        assertEquals(2_000L, r.clips[0].trimEndMs)
    }

    @Test
    fun trim_keeps_minimum_length() {
        val p = EditProject(clips = listOf(clip("a")))
        val r = TimelineOps.setTrim(p, "a", 5_000L, 5_100L)
        assertEquals(TimelineOps.MIN_CLIP_MS, r.clips[0].trimEndMs - r.clips[0].trimStartMs)
    }

    @Test
    fun speed_is_clamped_to_supported_range() {
        val p = EditProject(clips = listOf(clip("a")))
        assertEquals(2f, TimelineOps.setSpeed(p, "a", 5f).clips[0].speed)
        assertEquals(0.5f, TimelineOps.setSpeed(p, "a", 0.1f).clips[0].speed)
    }

    @Test
    fun move_reorders_clips() {
        val p = EditProject(clips = listOf(clip("a"), clip("b"), clip("c")))
        assertEquals(listOf("b", "a", "c"), TimelineOps.move(p, "a", 1).clips.map { it.id })
        assertEquals(listOf("a", "b", "c"), TimelineOps.move(p, "a", -1).clips.map { it.id })
    }

    @Test
    fun duplicate_inserts_a_copy_after_the_clip() {
        val p = EditProject(clips = listOf(clip("a"), clip("b")))
        val r = TimelineOps.duplicate(p, "a") { "a2" }
        assertEquals(listOf("a", "a2", "b"), r.clips.map { it.id })
        assertEquals(20_000L + 10_000L, r.totalDurationMs)
    }

    @Test
    fun volume_is_clamped() {
        val p = EditProject(clips = listOf(clip("a")))
        assertEquals(1f, TimelineOps.setVolume(p, "a", 3f).clips[0].volume)
        assertEquals(0f, TimelineOps.setVolume(p, "a", -1f).clips[0].volume)
    }

    @Test
    fun look_applies_to_one_clip_or_to_all() {
        val p = EditProject(clips = listOf(clip("a"), clip("b")))
        val look = com.example.videoeditor.domain.model.Look(
            filter = com.example.videoeditor.domain.model.FilterPreset.Warm,
        )
        val one = TimelineOps.setLook(p, "a", look)
        assertEquals(look, one.clips[0].look)
        assertEquals(com.example.videoeditor.domain.model.Look(), one.clips[1].look)
        val all = TimelineOps.applyLookToAll(one, look)
        assertEquals(look, all.clips[1].look)
    }
}
