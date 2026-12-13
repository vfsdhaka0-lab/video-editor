@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.Layout
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.example.videoeditor.domain.editing.TextAnimations
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.Look
import com.example.videoeditor.domain.model.TextAlignOption
import com.example.videoeditor.domain.model.TextItem
import com.google.common.collect.ImmutableList
import kotlin.math.roundToInt

/**
 * Turns an [EditProject] into a Media3 [Composition]:
 *  - every clip becomes an EditedMediaItem (trim, speed, volume, common frame size)
 *  - clips are merged in order into one video sequence
 *  - background music is a second, looping audio-only sequence mixed in by Transformer
 *  - the colour look and the text items are effects applied to the merged video
 */
object CompositionBuilder {

    fun build(project: EditProject, resolution: ExportResolution): Composition {
        require(project.clips.isNotEmpty()) { "Nothing to export" }
        val (outW, outH) = outputSize(project, resolution)

        val items = project.clips.map { clip -> editedItem(clip, outW, outH, project.look) }
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(*items.toTypedArray()).build())

        project.music?.let { music ->
            val processors = mutableListOf<AudioProcessor>()
            if (project.musicVolume != 1f) processors += VolumeAudioProcessor(project.musicVolume)
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(music.uri))
                .setRemoveVideo(true)
                .setEffects(Effects(processors, emptyList<Effect>()))
                .build()
            // Looping sequences repeat until the longest non-looping sequence (the video) ends.
            sequences += EditedMediaItemSequence.Builder(musicItem).setIsLooping(true).build()
        }

        // The colour look is applied per clip (see editedItem); only text overlays go on the merged video.
        val videoEffects = mutableListOf<Effect>()
        val texts = project.texts.filter { it.text.isNotBlank() }
        if (texts.isNotEmpty()) {
            val overlays: List<TextureOverlay> = texts.map { TimedTextOverlay(it, outH) }
            videoEffects += OverlayEffect(ImmutableList.copyOf(overlays))
        }

        // Some clips have no audio track (or are muted). Forcing an audio track makes Transformer fill
        // those parts with silence instead of failing with "preceding MediaItem does not contain any track".
        val builder = Composition.Builder(sequences).experimentalSetForceAudioTrack(true)
        if (videoEffects.isNotEmpty()) {
            builder.setEffects(Effects(emptyList<AudioProcessor>(), videoEffects))
        }
        return builder.build()
    }

    /** Short side = chosen resolution; the other side follows the chosen aspect ratio. */
    private fun outputSize(project: EditProject, res: ExportResolution): Pair<Int, Int> {
        val r = project.frameRatio()
        val short = res.shortSide
        val (w, h) = if (r >= 1f) (short * r).roundToInt() to short else short to (short / r).roundToInt()
        return (w - w % 2) to (h - h % 2)
    }

    private fun editedItem(clip: Clip, outW: Int, outH: Int, look: Look): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(clip.uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs)
                    .setEndPositionMs(clip.trimEndMs)
                    .build()
            )
            .build()

        val audioProcessors = mutableListOf<AudioProcessor>()
        val videoEffects = mutableListOf<Effect>()
        if (clip.speed != 1f) {
            audioProcessors += SonicAudioProcessor().apply { setSpeed(clip.speed) }
            videoEffects += SpeedChangeEffect(clip.speed)
        }
        if (clip.volume != 1f && clip.volume > 0f) audioProcessors += VolumeAudioProcessor(clip.volume)
        videoEffects += LookEffects.build(look)
        videoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(clip.volume <= 0f)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }
}

/** Draws [item] between its start and end time, with its font, style, position and animations. */
private class TimedTextOverlay(private val item: TextItem, frameHeight: Int) : TextOverlay() {

    // Same instance every call so Media3 does not re-render the text bitmap each frame.
    private val spannable = SpannableString(item.text).apply {
        val n = length
        fun span(what: Any) = setSpan(what, 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span(ForegroundColorSpan(item.colorArgb))
        span(AbsoluteSizeSpan((frameHeight * 0.06f * item.sizeScale).toInt().coerceAtLeast(8)))
        span(TypefaceSpan(item.font.family))
        val style = when {
            item.bold && item.italic -> Typeface.BOLD_ITALIC
            item.bold -> Typeface.BOLD
            item.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        if (style != Typeface.NORMAL) span(StyleSpan(style))
        if (item.underline) span(UnderlineSpan())
        if (item.backgroundArgb != 0) span(BackgroundColorSpan(item.backgroundArgb))
        span(
            AlignmentSpan.Standard(
                when (item.align) {
                    TextAlignOption.Left -> Layout.Alignment.ALIGN_NORMAL
                    TextAlignOption.Center -> Layout.Alignment.ALIGN_CENTER
                    TextAlignOption.Right -> Layout.Alignment.ALIGN_OPPOSITE
                }
            )
        )
    }

    // Overlay anchors run -1..1 (y up); the project stores 0..1 (y down).
    private val anchorX = item.x * 2f - 1f

    override fun getText(presentationTimeUs: Long): SpannableString = spannable

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val visible = t >= item.startMs && t < item.endMs
        val a = TextAnimations.evaluate(item, t)
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(anchorX, 1f - (item.y + a.offsetY) * 2f)
            .setScale(a.scale, a.scale)
            .setRotationDegrees(-item.rotation)
            .setAlphaScale(if (visible) a.alpha else 0f)
            .build()
    }
}
