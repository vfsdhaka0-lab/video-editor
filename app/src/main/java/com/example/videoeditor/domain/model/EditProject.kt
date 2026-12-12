package com.example.videoeditor.domain.model

/**
 * One piece of the timeline: a trimmed range of a source video, played at [speed] and [volume].
 * Splitting a clip produces two Clips that share the same [uri].
 */
data class Clip(
    val id: String,
    val uri: String,
    val name: String,
    val sourceDurationMs: Long,
    val width: Int,
    val height: Int,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val speed: Float = 1f,
    val volume: Float = 1f,
) {
    /** How long the clip lasts in the final video (trimmed length divided by speed). */
    val outputDurationMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong()
}

enum class TextFont(val label: String, val family: String) {
    Sans("Sans", "sans-serif"),
    Serif("Serif", "serif"),
    Mono("Mono", "monospace"),
    Cursive("Script", "cursive"),
    Condensed("Narrow", "sans-serif-condensed"),
    Casual("Casual", "casual"),
    Light("Light", "sans-serif-light"),
}

enum class TextAlignOption { Left, Center, Right }

enum class TextAnim(val label: String) { None("None"), Fade("Fade"), Pop("Pop"), Slide("Slide") }

/**
 * Text shown from [startMs] to [endMs]. [x]/[y] are the text centre as a 0..1 fraction of the frame.
 * [backgroundArgb] of 0 means no background box.
 */
data class TextItem(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.75f,
    val sizeScale: Float = 1f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val bold: Boolean = true,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val font: TextFont = TextFont.Sans,
    val align: TextAlignOption = TextAlignOption.Center,
    val backgroundArgb: Int = 0,
    val opacity: Float = 1f,
    val rotation: Float = 0f,
    val animIn: TextAnim = TextAnim.None,
    val animOut: TextAnim = TextAnim.None,
)

data class MusicTrack(val uri: String, val name: String)

enum class FilterPreset(val label: String) {
    None("None"), Bw("B&W"), Noir("Noir"), Warm("Warm"), Cool("Cool"), Vivid("Vivid"), Fade("Fade"),
}

/** Colour look applied to the whole video. Adjustments are -1..1. */
data class Look(
    val filter: FilterPreset = FilterPreset.None,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
)

enum class AspectOption(val label: String, val ratio: Float?) {
    Original("Original", null),
    R16x9("16:9", 16f / 9f),
    R9x16("9:16", 9f / 16f),
    R1x1("1:1", 1f),
    R4x5("4:5", 4f / 5f),
}

data class EditProject(
    val clips: List<Clip> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    val music: MusicTrack? = null,
    val musicVolume: Float = 1f,
    val look: Look = Look(),
    val aspect: AspectOption = AspectOption.Original,
) {
    val totalDurationMs: Long get() = clips.sumOf { it.outputDurationMs }

    /** Width / height of the output frame. "Original" follows the first clip. */
    fun frameRatio(): Float {
        aspect.ratio?.let { return it }
        val c = clips.firstOrNull()
        return if (c != null && c.width > 0 && c.height > 0) c.width.toFloat() / c.height else 16f / 9f
    }
}

enum class ExportResolution(val label: String, val shortSide: Int) {
    P720("720p", 720),
    P1080("1080p", 1080),
}

data class SavedVideo(val uri: String?, val location: String)

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val progress: Float) : ExportState
    data object Saving : ExportState
    data class Done(val savedUri: String?, val location: String) : ExportState
    data class Failed(val message: String) : ExportState
}
