package com.example.videoeditor.domain.editing

data class Cue(val startMs: Long, val endMs: Long, val text: String)

/** Reads SubRip (.srt) subtitle files. Lines it cannot understand are skipped. */
object SrtParser {
    private val timePattern = Regex("""(?:(\d+):)?(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")
    private val tagPattern = Regex("<[^>]*>")

    fun parse(text: String): List<Cue> {
        val normalised = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalised.isEmpty()) return emptyList()
        return normalised.split(Regex("\n\\s*\n")).mapNotNull { block ->
            val lines = block.lines()
            val timeIndex = lines.indexOfFirst { "-->" in it }
            if (timeIndex < 0) return@mapNotNull null
            val parts = lines[timeIndex].split("-->")
            val start = parseTime(parts[0]) ?: return@mapNotNull null
            val end = parseTime(parts[1].trim().substringBefore(' ')) ?: return@mapNotNull null
            val body = lines.drop(timeIndex + 1)
                .joinToString("\n") { it.trim() }
                .replace(tagPattern, "")
                .trim()
            if (body.isEmpty() || end <= start) null else Cue(start, end, body)
        }
    }

    /** "00:01:02,500" or "01:02.5" to milliseconds. */
    fun parseTime(raw: String): Long? {
        val m = timePattern.matchEntire(raw.trim()) ?: return null
        val h = m.groupValues[1].ifEmpty { "0" }.toLong()
        val min = m.groupValues[2].toLong()
        val s = m.groupValues[3].toLong()
        val ms = m.groupValues[4].padEnd(3, '0').toLong()
        return ((h * 60 + min) * 60 + s) * 1000 + ms
    }
}
