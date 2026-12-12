@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/** Multiplies 16-bit PCM audio by [gain] (0..1). Used for clip and music volume on export. */
class VolumeAudioProcessor(private val gain: Float) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        while (inputBuffer.remaining() >= 2) {
            val sample = inputBuffer.getShort()
            out.putShort((sample * gain).toInt().coerceIn(-32768, 32767).toShort())
        }
        out.flip()
    }
}
