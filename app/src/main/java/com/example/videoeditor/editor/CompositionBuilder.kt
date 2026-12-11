@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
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
import com.example.videoeditor.domain.model.TextPosition
import com.google.common.collect.ImmutableList

/**
 * Turns an [EditProject] into a Media3 [Composition]:
 *  - every clip becomes an EditedMediaItem (trim + speed + common frame size)
 *  - clips are merged in order into one video sequence
 *  - background music is a second, looping audio-only sequence mixed in by Transformer
 *  - text items become timed overlays applied to the merged video
 */
object CompositionBuilder {

    fun build(project: EditProject, resolution: ExportResolution): Composition {
        require(project.clips.isNotEmpty()) { "Nothing to export" }
        val (outW, outH) = outputSize(project.clips.first(), resolution)

        val items = project.clips.map { clip -> editedItem(clip, outW, outH, project.keepOriginalAudio) }
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(*items.toTypedArray()).build())

        project.music?.let { music ->
            val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(music.uri))
                .setRemoveVideo(true)
                .build()
            // Looping sequences repeat until the longest non-looping sequence (the video) ends.
            sequences += EditedMediaItemSequence.Builder(musicItem).setIsLooping(true).build()
        }

        val builder = Composition.Builder(sequences)
        if (project.texts.isNotEmpty()) {
            val overlays: List<TextureOverlay> = project.texts.map { TimedTextOverlay(it, outH) }
            builder.setEffects(
                Effects(emptyList<AudioProcessor>(), listOf<Effect>(OverlayEffect(ImmutableList.copyOf(overlays))))
            )
        }
        return builder.build()
    }

    /** Output follows the orientation of the first clip; other clips are letterboxed into it. */
    private fun outputSize(first: Clip, res: ExportResolution): Pair<Int, Int> =
        if (first.height > first.width) res.shortSide to res.longSide
        else res.longSide to res.shortSide

    private fun editedItem(clip: Clip, outW: Int, outH: Int, keepAudio: Boolean): EditedMediaItem {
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
        videoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(!keepAudio)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }
}

/** Draws [item] only between its start and end time by switching the overlay's alpha. */
private class TimedTextOverlay(private val item: TextItem, frameHeight: Int) : TextOverlay() {

    // Same instance every call so Media3 does not re-render the text bitmap each frame.
    private val spannable = SpannableString(item.text).apply {
        setSpan(ForegroundColorSpan(item.colorArgb), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(AbsoluteSizeSpan((frameHeight * 0.06f).toInt()), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private val anchorY = when (item.position) {
        TextPosition.Top -> 0.8f
        TextPosition.Center -> 0f
        TextPosition.Bottom -> -0.8f
    }

    override fun getText(presentationTimeUs: Long): SpannableString = spannable

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val visible = t >= item.startMs && t < item.endMs
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor(0f, anchorY)
            .setAlphaScale(if (visible) 1f else 0f)
            .build()
    }
}
