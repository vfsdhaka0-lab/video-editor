package com.example.videoeditor.ui.editor

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.TextureView
import android.view.View
import androidx.media3.ui.PlayerView
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look

/**
 * Live preview of the colour look: the same filters the export applies, drawn as a colour matrix
 * on the video's TextureView. This is instant and works on every device.
 */
fun lookColorMatrix(look: Look): ColorMatrix? {
    val m = ColorMatrix()
    var changed = false

    fun concat(o: ColorMatrix) {
        m.postConcat(o)
        changed = true
    }
    fun scaleRgb(r: Float, g: Float, b: Float) = concat(
        ColorMatrix(floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    )
    fun saturation(s: Float) = concat(ColorMatrix().apply { setSaturation(s) })
    fun contrast(c: Float) {
        val s = 1f + c
        val t = 127.5f * (1f - s)
        concat(ColorMatrix(floatArrayOf(s, 0f, 0f, 0f, t, 0f, s, 0f, 0f, t, 0f, 0f, s, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    }
    fun brightness(b: Float) {
        val t = b * 255f
        concat(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, t, 0f, 1f, 0f, 0f, t, 0f, 0f, 1f, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    }

    when (look.filter) {
        FilterPreset.None -> Unit
        FilterPreset.Bw -> saturation(0f)
        FilterPreset.Noir -> {
            saturation(0f)
            contrast(0.3f)
        }
        FilterPreset.Warm -> scaleRgb(1.1f, 1f, 0.9f)
        FilterPreset.Cool -> scaleRgb(0.9f, 1f, 1.1f)
        FilterPreset.Vivid -> {
            saturation(1.3f)
            contrast(0.1f)
        }
        FilterPreset.Fade -> {
            contrast(-0.2f)
            brightness(0.05f)
        }
    }
    if (look.brightness != 0f) brightness(look.brightness)
    if (look.contrast != 0f) contrast(look.contrast)
    if (look.saturation != 0f) saturation(1f + look.saturation)
    return if (changed) m else null
}

fun applyLook(view: PlayerView, look: Look) {
    val texture = view.videoSurfaceView as? TextureView ?: return
    val matrix = lookColorMatrix(look)
    if (matrix == null) {
        texture.setLayerType(View.LAYER_TYPE_NONE, null)
    } else {
        texture.setLayerType(
            View.LAYER_TYPE_HARDWARE,
            Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) },
        )
    }
}
