package com.example.videoeditor.domain.editing

import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextItem

/** How a text looks at one moment: opacity, scale, and vertical offset (fraction of frame height, down is +). */
data class TextAnimState(val alpha: Float, val scale: Float, val offsetY: Float)

/** One definition of the in/out animations, shared by the live preview and the export. */
object TextAnimations {
    const val MAX_ANIM_MS = 500L

    fun evaluate(item: TextItem, tMs: Long): TextAnimState {
        val length = (item.endMs - item.startMs).coerceAtLeast(1L)
        val animMs = minOf(MAX_ANIM_MS, length / 3).coerceAtLeast(1L).toFloat()
        var alpha = item.opacity
        var scale = 1f
        var dy = 0f

        val pIn = smooth(((tMs - item.startMs) / animMs).coerceIn(0f, 1f))
        when (item.animIn) {
            TextAnim.None -> Unit
            TextAnim.Fade -> alpha *= pIn
            TextAnim.Pop -> {
                alpha *= pIn
                scale *= 0.6f + 0.4f * pIn
            }
            TextAnim.Slide -> {
                alpha *= pIn
                dy += (1f - pIn) * 0.08f
            }
        }

        val pOut = smooth(((item.endMs - tMs) / animMs).coerceIn(0f, 1f))
        when (item.animOut) {
            TextAnim.None -> Unit
            TextAnim.Fade -> alpha *= pOut
            TextAnim.Pop -> {
                alpha *= pOut
                scale *= 0.6f + 0.4f * pOut
            }
            TextAnim.Slide -> {
                alpha *= pOut
                dy += (1f - pOut) * 0.08f
            }
        }
        return TextAnimState(alpha, scale, dy)
    }

    private fun smooth(p: Float) = p * p * (3f - 2f * p)
}
