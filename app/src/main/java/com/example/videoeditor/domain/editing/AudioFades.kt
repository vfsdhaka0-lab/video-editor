package com.example.videoeditor.domain.editing

/** Volume multiplier (0..1) for a fade in at the start and a fade out at the end of a piece of audio. */
object AudioFades {
    fun factor(positionMs: Long, durationMs: Long, fadeInMs: Long, fadeOutMs: Long): Float {
        var f = 1f
        if (fadeInMs > 0 && positionMs < fadeInMs) {
            f = minOf(f, positionMs.coerceAtLeast(0L).toFloat() / fadeInMs)
        }
        val remaining = durationMs - positionMs
        if (fadeOutMs > 0 && remaining < fadeOutMs) {
            f = minOf(f, remaining.coerceAtLeast(0L).toFloat() / fadeOutMs)
        }
        return f.coerceIn(0f, 1f)
    }
}
