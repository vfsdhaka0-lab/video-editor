package com.example.videoeditor.domain.editing

import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.TransitionType
import com.example.videoeditor.domain.model.VideoItem
import java.util.UUID

/** Pure functions that edit an [EditProject]. No Android, no state: easy to unit test. */
object TimelineOps {
    const val MIN_CLIP_MS = 500L
    const val MIN_SPEED = 0.5f
    const val MAX_SPEED = 2f

    fun clipsFrom(
        videos: List<VideoItem>,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): List<Clip> = videos.map { v ->
        Clip(newId(), v.uri, v.name, v.durationMs, v.width, v.height, 0L, v.durationMs)
    }

    /** Which clip is at [outputMs] on the timeline, and how far into it (in output ms). */
    fun locate(clips: List<Clip>, outputMs: Long): Pair<Int, Long>? {
        var remaining = outputMs.coerceAtLeast(0L)
        clips.forEachIndexed { i, c ->
            val d = c.outputDurationMs
            if (remaining < d) return i to remaining
            remaining -= d
        }
        return null
    }

    /** Splits the clip under the playhead in two. Returns null if too close to an edge. */
    fun splitAt(
        p: EditProject,
        outputMs: Long,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): EditProject? {
        val (i, offset) = locate(p.clips, outputMs) ?: return null
        val c = p.clips[i]
        val split = c.trimStartMs + (offset * c.speed).toLong()
        if (split - c.trimStartMs < MIN_CLIP_MS || c.trimEndMs - split < MIN_CLIP_MS) return null
        val first = c.copy(trimEndMs = split)
        val second = c.copy(id = newId(), trimStartMs = split)
        return p.copy(clips = p.clips.toMutableList().apply { set(i, first); add(i + 1, second) })
    }

    fun setTrim(p: EditProject, clipId: String, startMs: Long, endMs: Long): EditProject =
        p.mapClip(clipId) { c ->
            val minLen = minOf(MIN_CLIP_MS, c.sourceDurationMs)
            val start = startMs.coerceIn(0L, c.sourceDurationMs - minLen)
            val end = endMs.coerceIn(start + minLen, c.sourceDurationMs)
            c.copy(trimStartMs = start, trimEndMs = end)
        }

    fun setSpeed(p: EditProject, clipId: String, speed: Float): EditProject =
        p.mapClip(clipId) { it.copy(speed = speed.coerceIn(MIN_SPEED, MAX_SPEED)) }

    fun setVolume(p: EditProject, clipId: String, volume: Float): EditProject =
        p.mapClip(clipId) { it.copy(volume = volume.coerceIn(0f, 1f)) }

    fun rotate(p: EditProject, clipId: String): EditProject =
        p.mapClip(clipId) { it.copy(rotation = (it.rotation + 90) % 360) }

    fun toggleMirror(p: EditProject, clipId: String): EditProject =
        p.mapClip(clipId) { it.copy(mirror = !it.mirror) }

    fun setCrop(p: EditProject, clipId: String, zoom: Float, panX: Float, panY: Float): EditProject =
        p.mapClip(clipId) {
            it.copy(zoom = zoom.coerceIn(1f, 4f), panX = panX.coerceIn(-1f, 1f), panY = panY.coerceIn(-1f, 1f))
        }

    fun resetTransform(p: EditProject, clipId: String): EditProject =
        p.mapClip(clipId) { it.copy(rotation = 0, mirror = false, zoom = 1f, panX = 0f, panY = 0f) }

    fun setTransition(p: EditProject, clipId: String, type: TransitionType): EditProject =
        p.mapClip(clipId) { it.copy(transition = type) }

    fun setClipFades(p: EditProject, clipId: String, fadeInMs: Long, fadeOutMs: Long): EditProject =
        p.mapClip(clipId) { it.copy(fadeInMs = fadeInMs.coerceAtLeast(0L), fadeOutMs = fadeOutMs.coerceAtLeast(0L)) }

    fun setLook(p: EditProject, clipId: String, look: Look): EditProject =
        p.mapClip(clipId) { it.copy(look = look) }

    fun applyLookToAll(p: EditProject, look: Look): EditProject =
        p.copy(clips = p.clips.map { it.copy(look = look) })

    fun duplicate(
        p: EditProject,
        clipId: String,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): EditProject {
        val i = p.clips.indexOfFirst { it.id == clipId }
        if (i < 0) return p
        return p.copy(clips = p.clips.toMutableList().apply { add(i + 1, p.clips[i].copy(id = newId())) })
    }

    fun delete(p: EditProject, clipId: String): EditProject =
        p.copy(clips = p.clips.filterNot { it.id == clipId })

    fun move(p: EditProject, clipId: String, delta: Int): EditProject {
        val i = p.clips.indexOfFirst { it.id == clipId }
        val j = i + delta
        if (i < 0 || j !in p.clips.indices) return p
        val list = p.clips.toMutableList()
        list.add(j, list.removeAt(i))
        return p.copy(clips = list)
    }

    /** Keeps text items inside the (possibly shorter) timeline and drops ones that no longer fit. */
    fun normalize(p: EditProject): EditProject {
        val total = p.totalDurationMs
        val texts = p.texts.mapNotNull { t ->
            val s = t.startMs.coerceIn(0L, total)
            val e = t.endMs.coerceIn(0L, total)
            if (e - s < 200L) null else t.copy(startMs = s, endMs = e)
        }
        val stickers = p.stickers.mapNotNull { st ->
            val s = st.startMs.coerceIn(0L, total)
            val e = st.endMs.coerceIn(0L, total)
            if (e - s < 200L) null else st.copy(startMs = s, endMs = e)
        }
        return p.copy(texts = texts, stickers = stickers)
    }

    private fun EditProject.mapClip(id: String, f: (Clip) -> Clip) =
        copy(clips = clips.map { if (it.id == id) f(it) else it })
}
