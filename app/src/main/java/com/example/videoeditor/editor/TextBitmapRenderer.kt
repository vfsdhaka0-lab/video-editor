package com.example.videoeditor.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.videoeditor.domain.model.TextAlignOption
import com.example.videoeditor.domain.model.TextItem
import kotlin.math.ceil

/**
 * The single place where text is turned into pixels. The live preview and the export both call it,
 * so line breaks, font, size, alignment and background are identical in both.
 *
 * Everything scales with the frame: the font is 6% of the frame height (times the text's size) and
 * lines wrap at 92% of the frame width, so a 720p preview and a 1080p export lay out the same way.
 * Long text wraps onto more lines instead of running off the edge.
 */
object TextBitmapRenderer {

    /** The text box only (text, padding and optional background box), not yet positioned or rotated. */
    fun renderTight(item: TextItem, frameW: Int, frameH: Int): Bitmap {
        val textSize = (frameH * 0.06f * item.sizeScale).coerceAtLeast(8f)
        val pad = textSize * 0.3f
        val maxTextWidth = (frameW * 0.92f - 2f * pad).toInt().coerceAtLeast(textSize.toInt())

        val style = when {
            item.bold && item.italic -> Typeface.BOLD_ITALIC
            item.bold -> Typeface.BOLD
            item.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.colorArgb
            this.textSize = textSize
            typeface = Typeface.create(item.font.family, style)
            isUnderlineText = item.underline
        }
        val alignment = when (item.align) {
            TextAlignOption.Left -> Layout.Alignment.ALIGN_NORMAL
            TextAlignOption.Center -> Layout.Alignment.ALIGN_CENTER
            TextAlignOption.Right -> Layout.Alignment.ALIGN_OPPOSITE
        }
        fun layoutFor(width: Int) =
            StaticLayout.Builder.obtain(item.text, 0, item.text.length, paint, width)
                .setAlignment(alignment)
                .setIncludePad(false)
                .build()

        // First wrap at the maximum width, then size the box to the widest line so that
        // centre / right alignment is measured inside the box and not inside the whole frame.
        val probe = layoutFor(maxTextWidth)
        var widest = 0f
        for (i in 0 until probe.lineCount) widest = maxOf(widest, probe.getLineWidth(i))
        val width = ceil(widest).toInt().coerceIn(1, maxTextWidth)
        val layout = layoutFor(width)

        val w = ceil(width + 2f * pad).toInt().coerceAtLeast(1)
        val h = ceil(layout.height + 2f * pad).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (item.backgroundArgb != 0) {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = item.backgroundArgb }
            canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), textSize * 0.2f, textSize * 0.2f, bg)
        }
        canvas.translate(pad, pad)
        layout.draw(canvas)
        return bitmap
    }

    /** A transparent bitmap the size of the video frame with the text placed and rotated on it. */
    fun renderFrame(item: TextItem, frameW: Int, frameH: Int): Bitmap {
        val tight = renderTight(item, frameW, frameH)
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
