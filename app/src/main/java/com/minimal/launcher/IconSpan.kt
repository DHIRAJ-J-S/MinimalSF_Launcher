package com.minimal.launcher

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.style.ReplacementSpan

/**
 * A line icon in a line of text, sized and coloured like it. Centred on the middle of lowercase letters:
 * ImageSpan centres on the whole line, ascent to descent, which leaves the icon sitting above text like "set".
 */
class IconSpan(private val icon: Drawable) : ReplacementSpan() {
    private fun size(paint: Paint) = (paint.textSize * 1.3f).toInt()

    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?) = size(paint)

    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float,
                      top: Int, y: Int, bottom: Int, paint: Paint) {
        val size = size(paint)
        val xHeight = Rect().also { paint.getTextBounds("x", 0, 1, it) }.height()
        icon.setBounds(0, 0, size, size)
        icon.setTint(paint.color)
        canvas.save()
        canvas.translate(x, y - xHeight / 2f - size / 2f)
        icon.draw(canvas)
        canvas.restore()
    }
}
