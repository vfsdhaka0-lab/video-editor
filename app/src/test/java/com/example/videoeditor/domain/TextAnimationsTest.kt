package com.example.videoeditor.domain

import com.example.videoeditor.domain.editing.TextAnimations
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAnimationsTest {

    private val fade = TextItem("t", "hi", 0L, 3000L, animIn = TextAnim.Fade, animOut = TextAnim.Fade)

    @Test
    fun fade_in_starts_transparent() {
        assertEquals(0f, TextAnimations.evaluate(fade, 0L).alpha, 0.001f)
    }

    @Test
    fun fully_visible_in_the_middle() {
        assertEquals(1f, TextAnimations.evaluate(fade, 1500L).alpha, 0.001f)
    }

    @Test
    fun fade_out_ends_transparent() {
        assertEquals(0f, TextAnimations.evaluate(fade, 3000L).alpha, 0.001f)
    }

    @Test
    fun no_animation_keeps_opacity() {
        val plain = fade.copy(animIn = TextAnim.None, animOut = TextAnim.None, opacity = 0.5f)
        assertEquals(0.5f, TextAnimations.evaluate(plain, 10L).alpha, 0.001f)
    }

    @Test
    fun pop_starts_smaller_and_slide_starts_lower() {
        val pop = fade.copy(animIn = TextAnim.Pop, animOut = TextAnim.None)
        assertTrue(TextAnimations.evaluate(pop, 0L).scale < 1f)
        val slide = fade.copy(animIn = TextAnim.Slide, animOut = TextAnim.None)
        assertTrue(TextAnimations.evaluate(slide, 0L).offsetY > 0f)
    }
}
