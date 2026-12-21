@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.example.videoeditor.domain.editing.AudioFades
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.MusicTrack

/**
 * Live preview of the timeline with ExoPlayer.
 *
 * The clips are a playlist of trimmed MediaItems. ExoPlayer has one global speed and volume, so
 * both are switched each time playback moves to another clip. A second player loops the music.
 * Positions exposed here are "output time": the time on the final edited timeline.
 *
 * Smoothness: edits that do not change which part of which file plays (speed, volume) never
 * rebuild the playlist; rebuilds start at the playhead in one call so there is no jump to 0.
 */
class PreviewController(context: Context) {
    private val appContext = context.applicationContext

    val player: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private var musicPlayer: ExoPlayer? = null
    private var musicUri: String? = null
    private var desiredMusic: MusicTrack? = null
    private var musicVolume = 1f
    private var musicFadeIn = 0L
    private var musicFadeOut = 0L
    private var suspended = false
    private var clips: List<Clip> = emptyList()

    var onPlayingChanged: ((Boolean) -> Unit)? = null
    val isPlaying: Boolean get() = player.isPlaying

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                musicPlayer?.let { m ->
                    if (isPlaying) {
                        syncMusic(m)
                        m.play()
                    } else {
                        m.pause()
                    }
                }
                onPlayingChanged?.invoke(isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = applyClipProps()
        })
    }

    /** Rebuilds the playlist (clips added, removed, reordered, trimmed or split). */
    fun setClips(newClips: List<Clip>, positionMs: Long) {
        clips = newClips
        if (suspended) return // an export is running; the preview is rebuilt when it ends
        if (newClips.isEmpty()) {
            player.clearMediaItems()
            return
        }
        var remaining = positionMs.coerceAtLeast(0L)
        var index = newClips.lastIndex
        var sourcePos = newClips.last().trimEndMs - newClips.last().trimStartMs
        for ((i, c) in newClips.withIndex()) {
            val d = c.outputDurationMs
            if (remaining < d) {
                index = i
                sourcePos = (remaining * c.speed).toLong()
                break
            }
            remaining -= d
        }
        player.setMediaItems(newClips.map(::toMediaItem), index, sourcePos)
        player.prepare()
        applyClipProps()
    }

    /** Speed or volume changed but the same media plays: no rebuild, no stutter. */
    fun updateClips(newClips: List<Clip>) {
        clips = newClips
        applyClipProps()
    }

    fun setMusic(music: MusicTrack?, volume: Float, fadeInMs: Long = 0L, fadeOutMs: Long = 0L) {
        desiredMusic = music
        musicVolume = volume
        musicFadeIn = fadeInMs
        musicFadeOut = fadeOutMs
        if (!suspended) applyMusic()
    }

    private fun applyMusic() {
        val uri = desiredMusic?.uri
        if (uri != musicUri) {
            musicUri = uri
            musicPlayer?.release()
            musicPlayer = null
            if (uri != null) {
                musicPlayer = ExoPlayer.Builder(appContext).build().apply {
                    repeatMode = Player.REPEAT_MODE_ALL
                    setMediaItem(MediaItem.fromUri(uri))
                    prepare()
                    playWhenReady = player.isPlaying
                }
            }
        }
        musicPlayer?.volume = musicVolume
    }

    /** Volume follows the clip's volume and the fade in / fade out at the playhead (clip and music). */
    fun updateFades(outputMs: Long) {
        if (suspended || clips.isEmpty()) return
        var start = 0L
        for ((i, c) in clips.withIndex()) {
            val d = c.outputDurationMs
            if (outputMs < start + d || i == clips.lastIndex) {
                val local = (outputMs - start).coerceAtLeast(0L)
                player.volume = (c.volume * AudioFades.factor(local, d, c.fadeInMs, c.fadeOutMs)).coerceIn(0f, 1f)
                break
            }
            start += d
        }
        val total = clips.sumOf { it.outputDurationMs }
        musicPlayer?.volume =
            (musicVolume * AudioFades.factor(outputMs, total, musicFadeIn, musicFadeOut)).coerceIn(0f, 1f)
    }

    fun togglePlay() {
        togglePlayFromOutput(currentOutputPositionMs())
    }

    /**
     * Starts playback from the timeline's current playhead, not from a stale decoder position.
     * The seek is issued before play so a scroll-to-play handoff resumes at the visible position.
     */
    fun togglePlayFromOutput(outputMs: Long) {
        if (player.isPlaying) {
            player.pause()
            return
        }
        if (clips.isEmpty()) return
        val total = clips.sumOf { it.outputDurationMs }
        val target = outputMs.coerceIn(0L, (total - 1L).coerceAtLeast(0L))
        player.setSeekParameters(SeekParameters.EXACT)
        seekToOutput(target)
        player.play()
    }

    fun pause() = player.pause()

    /** Fast, keyframe-snapped seeks while the user drags; frame-accurate once they let go. */
    fun setSeekExact(exact: Boolean) {
        player.setSeekParameters(if (exact) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
    }

    fun seekToOutput(outputMs: Long) {
        var remaining = outputMs.coerceAtLeast(0L)
        clips.forEachIndexed { i, c ->
            val d = c.outputDurationMs
            if (remaining < d || i == clips.lastIndex) {
                player.seekTo(i, (remaining.coerceAtMost(d) * c.speed).toLong())
                return
            }
            remaining -= d
        }
    }

    fun currentOutputPositionMs(): Long {
        val i = player.currentMediaItemIndex
        if (i !in clips.indices) return 0L
        val before = clips.take(i).sumOf { it.outputDurationMs }
        val within = (player.currentPosition.coerceAtLeast(0L) / clips[i].speed).toLong()
        return before + within
    }

    private var released = false

    /**
     * Phones only have a few hardware video decoders. The preview player keeps one even while
     * paused, which can leave too few for the export ("Decoder init failed"), so free them first.
     */
    fun releaseForExport() {
        if (released) return
        suspended = true
        player.pause()
        player.stop()
        player.clearMediaItems()
        musicPlayer?.stop()
    }

    /** Rebuilds the preview after an export finished, failed or was cancelled. */
    fun restoreAfterExport(positionMs: Long) {
        if (released) return
        suspended = false
        setClips(clips, positionMs)
        applyMusic()
        musicPlayer?.prepare()
    }

    fun release() {
        released = true
        musicPlayer?.release()
        player.release()
    }

    private fun applyClipProps() {
        clips.getOrNull(player.currentMediaItemIndex)?.let {
            player.setPlaybackSpeed(it.speed)
            player.volume = it.volume
        }
    }

    private fun syncMusic(m: ExoPlayer) {
        val d = m.duration
        m.seekTo(if (d > 0) currentOutputPositionMs() % d else 0L)
    }

    private fun toMediaItem(c: Clip): MediaItem = MediaItem.Builder()
        .setUri(c.uri)
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(c.trimStartMs)
                .setEndPositionMs(c.trimEndMs)
                .build()
        )
        .build()
}
