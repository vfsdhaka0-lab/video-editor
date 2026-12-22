@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import androidx.media3.common.util.Size
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.example.videoeditor.domain.editing.TextAnimations
import com.example.videoeditor.domain.editing.Transitions
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ExportResolution
import com.example.videoeditor.domain.model.MusicTrack
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.TextItem
import com.example.videoeditor.domain.model.TransitionType
import com.google.common.collect.ImmutableList
import kotlin.math.roundToInt

/**
 * Turns an [EditProject] into a Media3 [Composition]:
 *  - every clip becomes an EditedMediaItem (trim, speed, colour look, crop, mirror, rotation, volume
 *    and fades, common frame size)
 *  - clips are merged in order into one video sequence
 *  - background music is a second, audio-only sequence mixed in by Transformer
 *  - transitions, stickers and text are effects applied to the merged video
 */
object CompositionBuilder {

    fun build(project: EditProject, resolution: ExportResolution): Composition {
        require(project.clips.isNotEmpty()) { "Nothing to export" }
        val (outW, outH) = outputSize(project, resolution)

        val items = project.clips.map { clip -> editedItem(clip, outW, outH) }
        val sequences = mutableListOf(
            EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO))
                .addItems(items)
                .build()
        )
        val videoOverlays = project.stickers.filter {
            it.kind == com.example.videoeditor.domain.model.StickerKind.Video &&
                it.startMs < project.totalDurationMs && it.endMs > it.startMs && it.content.isNotBlank()
        }
        videoOverlays.forEach { overlay ->
            sequences += videoOverlaySequence(overlay, project.totalDurationMs)
        }
        project.music?.let { sequences += musicSequence(project, it) }

        // Video sequences are decoded in parallel and composited above the main video sequence.
        val builder = Composition.Builder(sequences)
            .experimentalSetForceAudioTrack(true)
            .setVideoCompositorSettings(VideoOverlayCompositorSettings(videoOverlays, outW, outH))

        val videoEffects = mutableListOf<Effect>()

        // Transitions work on the whole merged picture, so they come first and the overlays stay put.
        if (project.clips.size > 1 && project.clips.any { it.transition != TransitionType.None }) {
            videoEffects += TransitionGeometry(project.clips)
            videoEffects += OverlayEffect(ImmutableList.of<TextureOverlay>(TransitionFadeOverlay(project.clips, outW, outH)))
        }

        val overlays = mutableListOf<TextureOverlay>()
        project.stickers.filter {
            it.kind != com.example.videoeditor.domain.model.StickerKind.Video
        }.forEach { overlays += TimedStickerOverlay(it, outW, outH) }
        project.texts.filter { it.text.isNotBlank() }.forEach { overlays += TimedTextOverlay(it, outW, outH) }
        if (overlays.isNotEmpty()) videoEffects += OverlayEffect(ImmutableList.copyOf(overlays))

        if (videoEffects.isNotEmpty()) {
            builder.setEffects(Effects(emptyList<AudioProcessor>(), videoEffects))
        }
        return builder.build()
    }

    /**
     * A video overlay is a parallel video sequence. Leading/trailing gaps align it to the
     * absolute timeline; the compositor makes gap frames transparent.
     */
    private fun videoOverlaySequence(
        item: StickerItem,
        totalDurationMs: Long,
    ): EditedMediaItemSequence {
        val startMs = item.startMs.coerceAtLeast(0L)
        val endMs = item.endMs.coerceAtMost(totalDurationMs)
        val requestedDurationMs = (endMs - startMs).coerceAtLeast(1L)
        val sourceStartMs = item.sourceStartMs.coerceAtLeast(0L)
        val availableSourceMs = if (item.sourceDurationMs > 0L) {
            (item.sourceDurationMs - sourceStartMs).coerceAtLeast(1L)
        } else requestedDurationMs
        val durationMs = minOf(requestedDurationMs, availableSourceMs).coerceAtLeast(1L)
        val mediaItem = MediaItem.Builder()
            .setUri(item.content)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(sourceStartMs)
                    .setEndPositionMs(sourceStartMs + durationMs)
                    .build()
            )
            .build()
        val processors = if (item.volume != 1f) {
            listOf(GainAudioProcessor(item.volume.coerceIn(0f, 1f), 0L, 0L, durationMs))
        } else emptyList()
        val edited = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(processors, emptyList<Effect>()))
            .build()
        return EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO))
            .addGap(startMs * 1_000L)
            .addItem(edited)
            .apply {
                val actualTimelineEndMs = (startMs + durationMs).coerceAtMost(totalDurationMs)
                val trailingMs = (totalDurationMs - actualTimelineEndMs).coerceAtLeast(0L)
                if (trailingMs > 0L) addGap(trailingMs * 1_000L)
            }
            .build()
    }

    private class VideoOverlayCompositorSettings(
        private val overlays: List<StickerItem>,
        private val outputWidth: Int,
        private val outputHeight: Int,
    ) : VideoCompositorSettings {
        override fun getOutputSize(inputSizes: MutableList<Size>): Size =
            Size(outputWidth, outputHeight)

        override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
            val item = overlays.getOrNull(inputId - 1)
                ?: return StaticOverlaySettings.Builder().build()
            val timeMs = presentationTimeUs / 1_000L
            val visible = timeMs >= item.startMs && timeMs < item.endMs
            val scale = (0.25f * item.scale.coerceAtLeast(0.05f)).coerceAtMost(1f)
            return StaticOverlaySettings.Builder()
                .setScale(scale, scale)
                .setOverlayFrameAnchor(0f, 0f)
                .setBackgroundFrameAnchor(
                    item.x.coerceIn(0f, 1f) * 2f - 1f,
                    1f - item.y.coerceIn(0f, 1f) * 2f,
                )
                .setRotationDegrees(-item.rotation)
                .setAlphaScale(if (visible) item.opacity.coerceIn(0f, 1f) else 0f)
                .build()
        }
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
        if (clip.volume != 1f || clip.fadeInMs > 0 || clip.fadeOutMs > 0) {
            audioProcessors += GainAudioProcessor(clip.volume, clip.fadeInMs, clip.fadeOutMs, clip.outputDurationMs)
        }

        videoEffects += LookEffects.build(clip.look)
        // Crop, then mirror, then rotate: the same order the live preview uses.
        if (clip.zoom > 1.001f) {
            val half = 1f / clip.zoom
            val cx = clip.panX * (1f - half)
            val cy = clip.panY * (1f - half)
            videoEffects += Crop(cx - half, cx + half, cy - half, cy + half)
        }
        if (clip.mirror) {
            videoEffects += ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build()
        }
        if (clip.rotation != 0) {
            // Media3 rotates counter-clockwise; the editor's rotation is clockwise.
            videoEffects += ScaleAndRotateTransformation.Builder().setRotationDegrees(-clip.rotation.toFloat()).build()
        }
        videoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(clip.volume <= 0f)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }

    /**
     * The music is laid out as exact copies (the last one cut to fit) so the fade in lands on the
     * first copy and the fade out on the last one. If its length is unknown it just loops.
     */
    private fun musicSequence(project: EditProject, music: MusicTrack): EditedMediaItemSequence {
        val total = project.totalDurationMs
        val dur = music.durationMs
        if (dur <= 0L || total / dur > 200L) {
            val processors = mutableListOf<AudioProcessor>()
            if (project.musicVolume != 1f) processors += GainAudioProcessor(project.musicVolume, 0L, 0L, total)
            val item = EditedMediaItem.Builder(MediaItem.fromUri(music.uri))
                .setRemoveVideo(true)
                .setEffects(Effects(processors, emptyList<Effect>()))
                .build()
            return EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                .addItem(item)
                .setIsLooping(true)
                .build()
        }

        val items = mutableListOf<EditedMediaItem>()
        var remaining = total
        var first = true
        while (remaining > 0L) {
            val length = minOf(dur, remaining)
            val last = remaining <= dur
            val mediaItem = MediaItem.Builder()
                .setUri(music.uri)
                .apply {
                    if (length < dur) {
                        setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder().setEndPositionMs(length).build()
                        )
                    }
                }
                .build()
            val fadeIn = if (first) project.musicFadeInMs else 0L
            val fadeOut = if (last) project.musicFadeOutMs else 0L
            val processors = mutableListOf<AudioProcessor>()
            if (project.musicVolume != 1f || fadeIn > 0 || fadeOut > 0) {
                processors += GainAudioProcessor(project.musicVolume, fadeIn, fadeOut, length)
            }
            items += EditedMediaItem.Builder(mediaItem)
                .setRemoveVideo(true)
                .setEffects(Effects(processors, emptyList<Effect>()))
                .build()
            remaining -= length
            first = false
        }
        return EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
            .addItems(items)
            .build()
    }
}

/** Slide and zoom transitions: moves and scales the whole merged picture using the shared [Transitions] timing. */
private class TransitionGeometry(private val clips: List<Clip>) : MatrixTransformation {
    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val s = Transitions.stateAt(clips, presentationTimeUs / 1000)
        // The matrix works in -1..1 coordinates, so a full frame width is 2.
        return Matrix().apply {
            postScale(s.scale, s.scale)
            postTranslate(s.offsetX * 2f, 0f)
        }
    }
}

/** Fade (and the fade part of zoom): a black frame whose opacity follows the shared [Transitions] timing. */
private class TransitionFadeOverlay(
    private val clips: List<Clip>,
    private val frameW: Int,
    private val frameH: Int,
) : BitmapOverlay() {

    private val black: Bitmap by lazy {
        Bitmap.createBitmap(frameW.coerceAtLeast(1), frameH.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .apply { eraseColor(Color.BLACK) }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap = black

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val alpha = 1f - Transitions.stateAt(clips, presentationTimeUs / 1000).alpha
        return StaticOverlaySettings.Builder().setAlphaScale(alpha.coerceIn(0f, 1f)).build()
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
        return StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor((1f - s) * centerX, (1f - s) * centerY - a.offsetY * 2f)
            .setScale(s, s)
            .setAlphaScale(if (visible) a.alpha else 0f)
            .build()
    }
}

/** A sticker as a full-frame bitmap, built by [StickerBitmapRenderer] (also used by the preview). */
private class TimedStickerOverlay(
    private val item: StickerItem,
    private val frameW: Int,
    private val frameH: Int,
) : BitmapOverlay() {

    private val frameBitmap: Bitmap by lazy { StickerBitmapRenderer.renderFrame(item, frameW, frameH) }

    override fun getBitmap(presentationTimeUs: Long): Bitmap = frameBitmap

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val visible = t >= item.startMs && t < item.endMs
        return StaticOverlaySettings.Builder().setAlphaScale(if (visible) item.opacity else 0f).build()
    }
}
