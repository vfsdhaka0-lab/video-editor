package com.example.videoeditor.editor

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.videoeditor.domain.model.Clip
import com.example.videoeditor.domain.model.MusicTrack

/**
 * Live preview of the timeline with ExoPlayer.
 *
 * The clips are a playlist of trimmed MediaItems. ExoPlayer has one global speed, so the speed
 * is switched each time playback moves to another clip. A second player loops the background
 * music. All positions exposed here are "output time": the time on the final edited timeline.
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

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = applySpeed()
        })
    }

    fun setClips(newClips: List<Clip>, positionMs: Long) {
        clips = newClips
        if (newClips.isEmpty()) {
            player.clearMediaItems()
            return
        }
        player.setMediaItems(newClips.map(::toMediaItem))
        player.prepare()
        seekToOutput(positionMs)
        applySpeed()
    }

    fun setAudio(music: MusicTrack?, keepOriginal: Boolean) {
        player.volume = if (keepOriginal) 1f else 0f
        val uri = music?.uri
        if (uri == musicUri) return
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

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) seekToOutput(0L)
            player.play()
        }
    }

    fun pause() = player.pause()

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

    private fun applySpeed() {
        clips.getOrNull(player.currentMediaItemIndex)?.let { player.setPlaybackSpeed(it.speed) }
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
