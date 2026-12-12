@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.Look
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

    private var effectsApplied = false

    fun setLook(look: Look) {
        val effects = LookEffects.build(look)
        if (effects.isEmpty() && !effectsApplied) return
        try {
            player.setVideoEffects(effects)
            effectsApplied = effects.isNotEmpty()
        } catch (e: Exception) {
            // The preview just shows the unfiltered video; the export still applies the look.
        }
    }

    fun setMusic(music: MusicTrack?, volume: Float) {
        val uri = music?.uri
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
        musicPlayer?.volume = volume
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) seekToOutput(0L)
            player.play()
        }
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

    fun release() {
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
