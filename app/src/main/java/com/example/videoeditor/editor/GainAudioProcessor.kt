@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.videoeditor.domain.editing.AudioFades
import java.nio.ByteBuffer

/**
 * Volume plus a fade in at the start and a fade out at the end of one audio item, for 16-bit PCM.
 * A new instance is made for every item, so the sample counter always starts at the item's start.
 * [durationMs] is the length of the item as it will sound in the final video.
 */
class GainAudioProcessor(
    private val volume: Float,
    private val fadeInMs: Long,
    private val fadeOutMs: Long,
    private val durationMs: Long,
) : BaseAudioProcessor() {

    private var sampleRate = 44_100
    private var channels = 2
    private var framesDone = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val frameBytes = 2 * channels
        while (inputBuffer.remaining() >= frameBytes) {
            val positionMs = framesDone * 1000L / sampleRate
            val gain = volume * AudioFades.factor(positionMs, durationMs, fadeInMs, fadeOutMs)
            for (c in 0 until channels) {
                val sample = inputBuffer.getShort()
                out.putShort((sample * gain).toInt().coerceIn(-32768, 32767).toShort())
            }
            framesDone++
        }
        // Any trailing partial frame is copied unchanged so no bytes are lost.
        while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        out.flip()
    }
}
