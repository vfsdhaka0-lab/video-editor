@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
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
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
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

        val items = project.clips.map { clip -> editedItem(clip, outW, outH) }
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

        val videoEffects = mutableListOf<Effect>()
        videoEffects += LookEffects.build(project.look)
        if (project.texts.isNotEmpty()) {
            val overlays: List<TextureOverlay> = project.texts.map { TimedTextOverlay(it, outH) }
            videoEffects += OverlayEffect(ImmutableList.copyOf(overlays))
        }

        val builder = Composition.Builder(sequences)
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

    private fun editedItem(clip: Clip, outW: Int, outH: Int): EditedMediaItem {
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
        videoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(clip.volume <= 0f)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }
}

/** Draws [item] only between its start and end time by switching the overlay's alpha. */
private class TimedTextOverlay(private val item: TextItem, frameHeight: Int) : TextOverlay() {

    // Same instance every call so Media3 does not re-render the text bitmap each frame.
    private val spannable = SpannableString(item.text).apply {
        setSpan(ForegroundColorSpan(item.colorArgb), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(
            AbsoluteSizeSpan((frameHeight * 0.06f * item.sizeScale).toInt().coerceAtLeast(8)),
            0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        if (item.bold) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    // Overlay anchors run -1..1 (y up); the project stores 0..1 (y down).
    private val anchorX = item.x * 2f - 1f
    private val anchorY = 1f - item.y * 2f

    override fun getText(presentationTimeUs: Long): SpannableString = spannable

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val visible = t >= item.startMs && t < item.endMs
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(anchorX, anchorY)
            .setAlphaScale(if (visible) 1f else 0f)
            .build()
    }
}
