@file:OptIn(UnstableApi::class)

package com.example.videoeditor.editor

import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import com.example.videoeditor.domain.model.FilterPreset
import com.example.videoeditor.domain.model.Look

/** Builds the Media3 video effects for a [Look]. Used by both the live preview and the export. */
object LookEffects {
    fun build(look: Look): List<Effect> {
        val fx = mutableListOf<Effect>()
        when (look.filter) {
            FilterPreset.None -> Unit
            FilterPreset.Bw -> fx += RgbFilter.createGrayscaleFilter()
            FilterPreset.Noir -> {
                fx += RgbFilter.createGrayscaleFilter()
                fx += Contrast(0.3f)
            }
            FilterPreset.Warm -> fx += RgbAdjustment.Builder().setRedScale(1.1f).setBlueScale(0.9f).build()
            FilterPreset.Cool -> fx += RgbAdjustment.Builder().setRedScale(0.9f).setBlueScale(1.1f).build()
            FilterPreset.Vivid -> {
                fx += HslAdjustment.Builder().adjustSaturation(30f).build()
                fx += Contrast(0.1f)
            }
            FilterPreset.Fade -> {
                fx += Contrast(-0.2f)
                fx += Brightness(0.05f)
            }
        }
        if (look.brightness != 0f) fx += Brightness(look.brightness.coerceIn(-1f, 1f))
        if (look.contrast != 0f) fx += Contrast(look.contrast.coerceIn(-1f, 1f))
        if (look.saturation != 0f) {
            fx += HslAdjustment.Builder().adjustSaturation(look.saturation.coerceIn(-1f, 1f) * 100f).build()
        }
        return fx
    }
}
