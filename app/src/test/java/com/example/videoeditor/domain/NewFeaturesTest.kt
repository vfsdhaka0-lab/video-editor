package com.example.videoeditor.domain

import com.example.videoeditor.domain.editing.AudioFades
import com.example.videoeditor.domain.editing.SrtParser
import com.example.videoeditor.domain.editing.TimelineOps
import com.example.videoeditor.domain.editing.Transitions
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.TransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {

    private fun clip(id: String, transition: TransitionType = TransitionType.None) =
        Clip(id, "content://$id", id, 10_000L, 1920, 1080, 0L, 10_000L, transition = transition)

    @Test
    fun srt_is_parsed_with_multiple_lines_and_tags() {
        val srt = "\uFEFF1\r\n00:00:01,000 --> 00:00:02,500\r\nHello <i>world</i>\r\nsecond line\r\n\r\n" +
            "2\r\n00:01:00,250 --> 00:01:02,000\r\nBye\r\n"
        val cues = SrtParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(2_500L, cues[0].endMs)
        assertEquals("Hello world\nsecond line", cues[0].text)
        assertEquals(60_250L, cues[1].startMs)
    }

    @Test
    fun srt_ignores_broken_blocks() {
        assertTrue(SrtParser.parse("not a subtitle file").isEmpty())
    }

    @Test
    fun fades_ramp_at_both_ends() {
        assertEquals(0f, AudioFades.factor(0L, 10_000L, 1_000L, 1_000L), 0.001f)
        assertEquals(0.5f, AudioFades.factor(500L, 10_000L, 1_000L, 1_000L), 0.001f)
        assertEquals(1f, AudioFades.factor(5_000L, 10_000L, 1_000L, 1_000L), 0.001f)
        assertEquals(0f, AudioFades.factor(10_000L, 10_000L, 1_000L, 1_000L), 0.001f)
    }

    @Test
    fun fade_transition_dips_to_black_between_clips() {
        val clips = listOf(clip("a", TransitionType.Fade), clip("b"))
        // middle of clip A: untouched
        assertEquals(1f, Transitions.stateAt(clips, 5_000L).alpha, 0.001f)
        // very end of A and very start of B are both fully dark
        assertEquals(0f, Transitions.stateAt(clips, 9_999L).alpha, 0.05f)
        assertEquals(0f, Transitions.stateAt(clips, 10_000L).alpha, 0.05f)
        // well into B: back to normal
        assertEquals(1f, Transitions.stateAt(clips, 12_000L).alpha, 0.001f)
    }

    @Test
    fun last_clip_transition_is_ignored() {
        val clips = listOf(clip("a"), clip("b", TransitionType.Fade))
        assertEquals(1f, Transitions.stateAt(clips, 19_999L).alpha, 0.001f)
    }

    @Test
    fun rotate_cycles_and_swaps_shown_size() {
        val p = EditProject(clips = listOf(clip("a")))
        val r = TimelineOps.rotate(p, "a")
        assertEquals(90, r.clips[0].rotation)
        assertEquals(1080, r.clips[0].shownWidth)
        assertEquals(1920, r.clips[0].shownHeight)
        var q = r
        repeat(3) { q = TimelineOps.rotate(q, "a") }
        assertEquals(0, q.clips[0].rotation)
    }

    @Test
    fun crop_is_clamped() {
        val p = EditProject(clips = listOf(clip("a")))
        val c = TimelineOps.setCrop(p, "a", 9f, 5f, -5f).clips[0]
        assertEquals(4f, c.zoom, 0.001f)
        assertEquals(1f, c.panX, 0.001f)
        assertEquals(-1f, c.panY, 0.001f)
    }
}
