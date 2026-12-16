package com.example.videoeditor.domain.editing

import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.TransitionType

/**
 * How the whole picture looks at one moment of a transition: opacity (the video fades through
 * black), horizontal shift as a fraction of the frame width, and scale.
 */
data class TransitionState(val alpha: Float = 1f, val offsetX: Float = 0f, val scale: Float = 1f)

/**
 * One definition of the transitions, shared by the live preview and the export.
 * A transition between clips A and B plays "out" on the last moments of A, then "in" on the first
 * moments of B (a dip through black), so the clips never need to overlap.
 */
object Transitions {
    const val HALF_MS = 300L

    fun halfMs(clipDurationMs: Long): Long = minOf(HALF_MS, clipDurationMs / 2).coerceAtLeast(1L)

    /** State of the picture at [outputMs] on the final timeline. */
    fun stateAt(clips: List<Clip>, outputMs: Long): TransitionState {
        var start = 0L
        for ((i, c) in clips.withIndex()) {
            val d = c.outputDurationMs
            if (outputMs < start + d || i == clips.lastIndex) {
                val local = (outputMs - start).coerceAtLeast(0L)
                var state = TransitionState()
                val prev = clips.getOrNull(i - 1)
                if (prev != null && prev.transition != TransitionType.None) {
                    val half = halfMs(d)
                    if (local < half) state = inState(prev.transition, local / half.toFloat())
                }
                if (c.transition != TransitionType.None && i < clips.lastIndex) {
                    val half = halfMs(d)
                    if (local > d - half) state = outState(c.transition, (local - (d - half)) / half.toFloat())
                }
                return state
            }
            start += d
        }
        return TransitionState()
    }

    private fun outState(type: TransitionType, raw: Float): TransitionState {
        val p = smooth(raw.coerceIn(0f, 1f))
        return when (type) {
            TransitionType.None -> TransitionState()
            TransitionType.Fade -> TransitionState(alpha = 1f - p)
            TransitionType.Slide -> TransitionState(offsetX = -p)
            TransitionType.Zoom -> TransitionState(alpha = 1f - p, scale = 1f + 0.4f * p)
        }
    }

    private fun inState(type: TransitionType, raw: Float): TransitionState {
        val p = smooth(raw.coerceIn(0f, 1f))
        return when (type) {
            TransitionType.None -> TransitionState()
            TransitionType.Fade -> TransitionState(alpha = p)
            TransitionType.Slide -> TransitionState(offsetX = 1f - p)
            TransitionType.Zoom -> TransitionState(alpha = p, scale = 1.4f - 0.4f * p)
        }
    }

    private fun smooth(p: Float) = p * p * (3f - 2f * p)
}
