package com.example.videoeditor.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import com.example.videoeditor.domain.model.StickerItem
import com.example.videoeditor.domain.model.StickerKind

/**
 * Turns a sticker into pixels. Like [TextBitmapRenderer], the live preview and the export both use
 * it. A sticker is 25% of the frame width at scale 1, so it looks the same at any resolution.
 */
object StickerBitmapRenderer {

    /** The sticker only, not yet positioned or rotated. */
    fun renderTight(item: StickerItem, frameW: Int): Bitmap {
        val base = (frameW * 0.25f * item.scale).toInt().coerceIn(16, 4096)
        return when (item.kind) {
            StickerKind.Emoji -> {
                val bitmap = Bitmap.createBitmap(base, base, Bitmap.Config.ARGB_8888)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = base * 0.8f
                    textAlign = Paint.Align.CENTER
                }
                val metrics = paint.fontMetrics
                val baseline = base / 2f - (metrics.ascent + metrics.descent) / 2f
                Canvas(bitmap).drawText(item.content, base / 2f, baseline, paint)
                bitmap
            }
            StickerKind.Image -> {
                val source = Uri.parse(item.content).path?.let { BitmapFactory.decodeFile(it) }
                if (source == null || source.width == 0) {
                    Bitmap.createBitmap(base, base, Bitmap.Config.ARGB_8888)
                } else {
                    val h = (base.toLong() * source.height / source.width).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(source, base, h, true).also { if (it !== source) source.recycle() }
                }
            }
            // Video assets are decoded by their own preview/export video pipelines.
            StickerKind.Video -> Bitmap.createBitmap(base, base, Bitmap.Config.ARGB_8888)
        }
    }

    /** A transparent bitmap the size of the video frame with the sticker placed and rotated on it. */
    fun renderFrame(item: StickerItem, frameW: Int, frameH: Int): Bitmap {
        val tight = renderTight(item, frameW)
        val frame = Bitmap.createBitmap(frameW.coerceAtLeast(1), frameH.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        val cx = item.x * frameW
        val cy = item.y * frameH
        canvas.rotate(item.rotation, cx, cy)
        canvas.drawBitmap(tight, cx - tight.width / 2f, cy - tight.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        tight.recycle()
        return frame
    }
}
