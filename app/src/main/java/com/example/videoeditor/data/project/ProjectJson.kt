package com.example.videoeditor.data.project

import com.example.videoeditor.domain.model.AspectOption
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.SavedProject
import com.example.videoeditor.domain.model.TextAlignOption
import com.example.videoeditor.domain.model.TextAnim
import com.example.videoeditor.domain.model.TextFont
import com.example.videoeditor.domain.model.TextItem
import org.json.JSONArray
import org.json.JSONObject

/** Project file format. Every field has a default on read, so older files keep loading. */
internal object ProjectJson {

    fun encode(saved: SavedProject): String {
        val p = saved.project
        return JSONObject().apply {
            put("version", 1)
            put("id", saved.id)
            put("name", saved.name)
            put("updatedAt", saved.updatedAt)
            put("aspect", p.aspect.name)
            put("musicVolume", p.musicVolume.toDouble())
            p.music?.let { put("music", JSONObject().put("uri", it.uri).put("name", it.name)) }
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
                    )
                }
            })
        }.toString()
    }

    fun decode(text: String): SavedProject {
        val o = JSONObject(text)
        // Older files stored one look for the whole project; clips without their own look inherit it.
        val legacyLook = lookFrom(o.optJSONObject("look"), Look())
        val music = o.optJSONObject("music")
        val clips = o.optJSONArray("clips") ?: JSONArray()
        val texts = o.optJSONArray("texts") ?: JSONArray()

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
                )
            },
            music = music?.let { MusicTrack(it.getString("uri"), it.optString("name", "Audio track")) },
            musicVolume = o.optDouble("musicVolume", 1.0).toFloat(),
            aspect = enumOf(o.optString("aspect"), AspectOption.Original),
        )
        return SavedProject(
            id = o.getString("id"),
            name = o.optString("name", "Project"),
            updatedAt = o.optLong("updatedAt"),
            project = project,
        )
    }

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
