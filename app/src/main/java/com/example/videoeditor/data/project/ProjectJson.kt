package com.example.videoeditor.data.project

import com.example.videoeditor.domain.model.AspectOption
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.SavedProject
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.StickerKind
import com.example.videoeditor.domain.model.TextAlignOption
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextFont
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TransitionType
import com.example.videoeditor.domain.model.TimelineTrack
import com.example.videoeditor.domain.model.TimelineTrackClip
import com.example.videoeditor.domain.model.TimelineTrackType
import org.json.JSONArray
import org.json.JSONObject

/** Project file format. Every field has a default on read, so older files keep loading. */
internal object ProjectJson {

    fun encode(saved: SavedProject): String {
        val p = saved.project
        return JSONObject().apply {
            put("version", 5)
            put("id", saved.id)
            put("name", saved.name)
            put("updatedAt", saved.updatedAt)
            put("aspect", p.aspect.name)
            put("musicVolume", p.musicVolume.toDouble())
            put("musicFadeInMs", p.musicFadeInMs)
            put("musicFadeOutMs", p.musicFadeOutMs)
            p.music?.let {
                put("music", JSONObject().put("uri", it.uri).put("name", it.name).put("durationMs", it.durationMs))
            }
            put("clips", JSONArray().also { arr ->
                p.clips.forEach { c ->
                    arr.put(
                        JSONObject()
                            .put("id", c.id).put("uri", c.uri).put("name", c.name)
                            .put("sourceDurationMs", c.sourceDurationMs)
                            .put("width", c.width).put("height", c.height)
                            .put("trimStartMs", c.trimStartMs).put("trimEndMs", c.trimEndMs)
                            .put("speed", c.speed.toDouble()).put("volume", c.volume.toDouble())
                            .put("look", lookJson(c.look))
                            .put("rotation", c.rotation).put("mirror", c.mirror)
                            .put("zoom", c.zoom.toDouble())
                            .put("panX", c.panX.toDouble()).put("panY", c.panY.toDouble())
                            .put("transition", c.transition.name)
                            .put("fadeInMs", c.fadeInMs).put("fadeOutMs", c.fadeOutMs)
                    )
                }
            })
            put("timelineTracks", JSONArray().also { tracks ->
                p.timelineTracks.forEach { track ->
                    tracks.put(JSONObject()
                        .put("id", track.id)
                        .put("name", track.name)
                        .put("type", track.type.name)
                        .put("order", track.order)
                        .put("isMuted", track.isMuted)
                        .put("isHidden", track.isHidden)
                        .put("isLocked", track.isLocked)
                        .put("clips", JSONArray().also { placedClips ->
                            track.clips.forEach { placed ->
                                val c = placed.clip
                                placedClips.put(clipJson(c).put("startMs", placed.startMs))
                            }
                        })
                    )
                }
            })
            put("texts", JSONArray().also { arr ->
                p.texts.forEach { t ->
                    arr.put(
                        JSONObject()
                            .put("id", t.id).put("text", t.text)
                            .put("startMs", t.startMs).put("endMs", t.endMs)
                            .put("x", t.x.toDouble()).put("y", t.y.toDouble())
                            .put("sizeScale", t.sizeScale.toDouble())
                            .put("colorArgb", t.colorArgb)
                            .put("bold", t.bold).put("italic", t.italic).put("underline", t.underline)
                            .put("font", t.font.name).put("align", t.align.name)
                            .put("backgroundArgb", t.backgroundArgb)
                            .put("opacity", t.opacity.toDouble())
                            .put("rotation", t.rotation.toDouble())
                            .put("animIn", t.animIn.name).put("animOut", t.animOut.name)
                            .put("isCaption", t.isCaption)
                    )
                }
            })
            put("stickers", JSONArray().also { arr ->
                p.stickers.forEach { s ->
                    arr.put(
                        JSONObject()
                            .put("id", s.id).put("kind", s.kind.name).put("content", s.content)
                            .put("startMs", s.startMs).put("endMs", s.endMs)
                            .put("x", s.x.toDouble()).put("y", s.y.toDouble())
                            .put("scale", s.scale.toDouble())
                            .put("rotation", s.rotation.toDouble())
                            .put("opacity", s.opacity.toDouble())
                            .put("sourceStartMs", s.sourceStartMs)
                            .put("sourceDurationMs", s.sourceDurationMs)
                    )
                }
            })
        }.toString()
    }

    fun decode(text: String): SavedProject {
        val o = JSONObject(text)
        // Version 1 files stored one look for the whole project; clips without their own look inherit it.
        val legacyLook = lookFrom(o.optJSONObject("look"), Look())
        val music = o.optJSONObject("music")
        val clips = o.optJSONArray("clips") ?: JSONArray()
        val texts = o.optJSONArray("texts") ?: JSONArray()
        val stickers = o.optJSONArray("stickers") ?: JSONArray()
        val tracks = o.optJSONArray("timelineTracks") ?: JSONArray()

        val project = EditProject(
            clips = (0 until clips.length()).map { i ->
                val c = clips.getJSONObject(i)
                Clip(
                    id = c.getString("id"),
                    uri = c.getString("uri"),
                    name = c.optString("name", "Video"),
                    sourceDurationMs = c.optLong("sourceDurationMs"),
                    width = c.optInt("width"),
                    height = c.optInt("height"),
                    trimStartMs = c.optLong("trimStartMs"),
                    trimEndMs = c.optLong("trimEndMs"),
                    speed = c.optDouble("speed", 1.0).toFloat(),
                    volume = c.optDouble("volume", 1.0).toFloat(),
                    look = lookFrom(c.optJSONObject("look"), legacyLook),
                    rotation = c.optInt("rotation", 0),
                    mirror = c.optBoolean("mirror", false),
                    zoom = c.optDouble("zoom", 1.0).toFloat(),
                    panX = c.optDouble("panX", 0.0).toFloat(),
                    panY = c.optDouble("panY", 0.0).toFloat(),
                    transition = enumOf(c.optString("transition"), TransitionType.None),
                    fadeInMs = c.optLong("fadeInMs", 0L),
                    fadeOutMs = c.optLong("fadeOutMs", 0L),
                )
            },
            texts = (0 until texts.length()).map { i ->
                val t = texts.getJSONObject(i)
                TextItem(
                    id = t.getString("id"),
                    text = t.optString("text", " "),
                    startMs = t.optLong("startMs"),
                    endMs = t.optLong("endMs"),
                    x = t.optDouble("x", 0.5).toFloat(),
                    y = t.optDouble("y", 0.75).toFloat(),
                    sizeScale = t.optDouble("sizeScale", 1.0).toFloat(),
                    colorArgb = t.optInt("colorArgb", 0xFFFFFFFF.toInt()),
                    bold = t.optBoolean("bold", true),
                    italic = t.optBoolean("italic", false),
                    underline = t.optBoolean("underline", false),
                    font = enumOf(t.optString("font"), TextFont.Sans),
                    align = enumOf(t.optString("align"), TextAlignOption.Center),
                    backgroundArgb = t.optInt("backgroundArgb", 0),
                    opacity = t.optDouble("opacity", 1.0).toFloat(),
                    rotation = t.optDouble("rotation", 0.0).toFloat(),
                    animIn = enumOf(t.optString("animIn"), TextAnim.None),
                    animOut = enumOf(t.optString("animOut"), TextAnim.None),
                    isCaption = t.optBoolean("isCaption", false),
                )
            },
            stickers = (0 until stickers.length()).map { i ->
                val s = stickers.getJSONObject(i)
                StickerItem(
                    id = s.getString("id"),
                    kind = enumOf(s.optString("kind"), StickerKind.Emoji),
                    content = s.optString("content"),
                    startMs = s.optLong("startMs"),
                    endMs = s.optLong("endMs"),
                    x = s.optDouble("x", 0.5).toFloat(),
                    y = s.optDouble("y", 0.5).toFloat(),
                    scale = s.optDouble("scale", 1.0).toFloat(),
                    rotation = s.optDouble("rotation", 0.0).toFloat(),
                    opacity = s.optDouble("opacity", 1.0).toFloat(),
                    sourceStartMs = s.optLong("sourceStartMs", 0L),
                    sourceDurationMs = s.optLong("sourceDurationMs", 0L),
                )
            },
            music = music?.let {
                MusicTrack(it.getString("uri"), it.optString("name", "Audio track"), it.optLong("durationMs", 0L))
            },
            musicVolume = o.optDouble("musicVolume", 1.0).toFloat(),
            musicFadeInMs = o.optLong("musicFadeInMs", 0L),
            musicFadeOutMs = o.optLong("musicFadeOutMs", 0L),
            aspect = enumOf(o.optString("aspect"), AspectOption.Original),
            timelineTracks = (0 until tracks.length()).map { i ->
                val track = tracks.getJSONObject(i)
                val placed = track.optJSONArray("clips") ?: JSONArray()
                TimelineTrack(
                    id = track.getString("id"),
                    name = track.optString("name", "Track ${i + 1}"),
                    type = enumOf(track.optString("type"), TimelineTrackType.Video),
                    order = track.optInt("order", i),
                    isMuted = track.optBoolean("isMuted", false),
                    isHidden = track.optBoolean("isHidden", false),
                    isLocked = track.optBoolean("isLocked", false),
                    clips = (0 until placed.length()).map { j ->
                        val c = placed.getJSONObject(j)
                        TimelineTrackClip(
                            clip = clipFromJson(c, legacyLook),
                            startMs = c.optLong("startMs", 0L).coerceAtLeast(0L),
                        )
                    },
                )
            }.sortedBy(TimelineTrack::order),
        )
        return SavedProject(
            id = o.getString("id"),
            name = o.optString("name", "Project"),
            updatedAt = o.optLong("updatedAt"),
            project = project,
        )
    }

    private fun clipJson(c: Clip): JSONObject = JSONObject()
        .put("id", c.id).put("uri", c.uri).put("name", c.name)
        .put("sourceDurationMs", c.sourceDurationMs)
        .put("width", c.width).put("height", c.height)
        .put("trimStartMs", c.trimStartMs).put("trimEndMs", c.trimEndMs)
        .put("speed", c.speed.toDouble()).put("volume", c.volume.toDouble())
        .put("look", lookJson(c.look))
        .put("rotation", c.rotation).put("mirror", c.mirror)
        .put("zoom", c.zoom.toDouble())
        .put("panX", c.panX.toDouble()).put("panY", c.panY.toDouble())
        .put("transition", c.transition.name)
        .put("fadeInMs", c.fadeInMs).put("fadeOutMs", c.fadeOutMs)

    private fun clipFromJson(c: JSONObject, legacyLook: Look): Clip = Clip(
        id = c.getString("id"),
        uri = c.getString("uri"),
        name = c.optString("name", "Video"),
        sourceDurationMs = c.optLong("sourceDurationMs"),
        width = c.optInt("width"),
        height = c.optInt("height"),
        trimStartMs = c.optLong("trimStartMs"),
        trimEndMs = c.optLong("trimEndMs"),
        speed = c.optDouble("speed", 1.0).toFloat(),
        volume = c.optDouble("volume", 1.0).toFloat(),
        look = lookFrom(c.optJSONObject("look"), legacyLook),
        rotation = c.optInt("rotation", 0),
        mirror = c.optBoolean("mirror", false),
        zoom = c.optDouble("zoom", 1.0).toFloat(),
        panX = c.optDouble("panX", 0.0).toFloat(),
        panY = c.optDouble("panY", 0.0).toFloat(),
        transition = enumOf(c.optString("transition"), TransitionType.None),
        fadeInMs = c.optLong("fadeInMs", 0L),
        fadeOutMs = c.optLong("fadeOutMs", 0L),
    )

    private fun lookJson(l: Look): JSONObject = JSONObject()
        .put("filter", l.filter.name)
        .put("brightness", l.brightness.toDouble())
        .put("contrast", l.contrast.toDouble())
        .put("saturation", l.saturation.toDouble())

    private fun lookFrom(o: JSONObject?, default: Look): Look =
        if (o == null) default else Look(
            filter = enumOf(o.optString("filter"), FilterPreset.None),
            brightness = o.optDouble("brightness", 0.0).toFloat(),
            contrast = o.optDouble("contrast", 0.0).toFloat(),
            saturation = o.optDouble("saturation", 0.0).toFloat(),
        )

    private inline fun <reified T : Enum<T>> enumOf(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
