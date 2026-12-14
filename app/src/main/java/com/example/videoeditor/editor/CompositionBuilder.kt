@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.graphics.Bitmap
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
import androidx.media3.effect.BitmapOverlay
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

        // The colour look is applied per clip (see editedItem); only text overlays go on the merged video.
        val videoEffects = mutableListOf<Effect>()
        val texts = project.texts.filter { it.text.isNotBlank() }
        if (texts.isNotEmpty()) {
            val overlays: List<TextureOverlay> = texts.map { TimedTextOverlay(it, outW, outH) }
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
        videoEffects += LookEffects.build(clip.look)
        videoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(clip.volume <= 0f)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }
}

/**
 * Draws one text item as a full-frame bitmap, rendered by [TextBitmapRenderer], the same code the
 * live preview uses, so the exported text matches what you saw while editing. Because the bitmap is
 * exactly the size of the video frame, it covers the frame however Media3 sizes overlays.
 * Fade, pop and slide are done with the overlay's alpha, scale and anchor.
 */
private class TimedTextOverlay(
    private val item: TextItem,
    private val frameW: Int,
    private val frameH: Int,
) : BitmapOverlay() {

    // Rendered on first use, on Transformer's GL thread rather than the main thread.
    private val frameBitmap: Bitmap by lazy { TextBitmapRenderer.renderFrame(item, frameW, frameH) }

    // Text centre in overlay coordinates (-1..1, y up).
    private val centerX = item.x * 2f - 1f
    private val centerY = 1f - item.y * 2f

    override fun getBitmap(presentationTimeUs: Long): Bitmap = frameBitmap

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val visible = t >= item.startMs && t < item.endMs
        val a = TextAnimations.evaluate(item, t)
        val s = a.scale
        // Scaling a full-frame overlay moves its text towards the centre; shift it back so the
        // text grows and shrinks around its own centre. Slide moves it down (y is up here).
        return OverlaySettings.Builder()
            .setBackgroundFrameAnchor((1f - s) * centerX, (1f - s) * centerY - a.offsetY * 2f)
            .setScale(s, s)
            .setAlphaScale(if (visible) a.alpha else 0f)
            .build()
    }
}
