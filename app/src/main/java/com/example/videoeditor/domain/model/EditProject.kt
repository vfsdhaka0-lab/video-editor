package com.example.videoeditor.domain.model

/** How a clip hands over to the next one. Played as a short "out" on this clip and "in" on the next. */
enum class TransitionType(val label: String) {
    None("None"), Fade("Fade"), Slide("Slide"), Zoom("Zoom"),
}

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
    val reduceNoise: Boolean = false,
    val look: Look = Look(),
    /** Clockwise, in 90-degree steps: 0, 90, 180 or 270. */
    val rotation: Int = 0,
    val mirror: Boolean = false,
    /** 1 = whole frame. Above 1 the frame is zoomed in; [panX]/[panY] (-1..1, y up) move the window. */
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    /** Transition from this clip into the next one. */
    val transition: TransitionType = TransitionType.None,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
) {
    /** How long the clip lasts in the final video (trimmed length divided by speed). */
    val outputDurationMs: Long get() = ((trimEndMs - trimStartMs) / speed).toLong()

    /** Size of the picture after the user's rotation. */
    val shownWidth: Int get() = if (rotation % 180 != 0) height else width
    val shownHeight: Int get() = if (rotation % 180 != 0) width else height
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
 * [backgroundArgb] of 0 means no background box. [isCaption] marks lines imported from a subtitle file.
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
    val isCaption: Boolean = false,
)

enum class StickerKind { Emoji, Image, Video }

/** An emoji or an image shown on top of the video. [content] is the emoji or the image file's URI. */
data class StickerItem(
    val id: String,
    val kind: StickerKind,
    val content: String,
    val startMs: Long,
    val endMs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val volume: Float = 1f,
    val reduceNoise: Boolean = false,
    val spliceMode: String = "Normal",
    val spliceIntensity: Float = 1f,
    val animationIn: String = "None",
    val animationOut: String = "None",
    val animationCombo: String = "None",
    /** Source-video trim offset used by video overlays; zero for images and emoji. */
    val sourceStartMs: Long = 0L,
    /** Original video duration, used to keep timeline trims within the source. */
    val sourceDurationMs: Long = 0L,
)

data class MusicTrack(val uri: String, val name: String, val durationMs: Long = 0L)

/** Colour look of one clip. Adjustments are -1..1. */
data class Look(
    val filter: FilterPreset = FilterPreset.None,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
)

enum class FilterPreset(val label: String) {
    None("None"), Bw("B&W"), Noir("Noir"), Warm("Warm"), Cool("Cool"), Vivid("Vivid"), Fade("Fade"),
}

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
    val stickers: List<StickerItem> = emptyList(),
    val music: MusicTrack? = null,
    val musicVolume: Float = 1f,
    val musicFadeInMs: Long = 0L,
    val musicFadeOutMs: Long = 0L,
    val aspect: AspectOption = AspectOption.Original,
    /** Additional independently positioned lanes. The legacy [clips] list remains the primary V1 lane. */
    val timelineTracks: List<TimelineTrack> = emptyList(),
) {
    val totalDurationMs: Long get() = clips.sumOf { it.outputDurationMs }

    /** Full editor canvas duration, including clips placed on additional lanes. */
    val timelineDurationMs: Long get() = maxOf(
        totalDurationMs,
        timelineTracks.maxOfOrNull { track -> track.clips.maxOfOrNull { it.endMs } ?: 0L } ?: 0L,
    )

    /** Width / height of the output frame. "Original" follows the first clip (after its rotation). */
    fun frameRatio(): Float {
        aspect.ratio?.let { return it }
        val c = clips.firstOrNull()
        return if (c != null && c.shownWidth > 0 && c.shownHeight > 0) c.shownWidth.toFloat() / c.shownHeight else 16f / 9f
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
