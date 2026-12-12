package com.materialboard.mbui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * The glyphs on materialBoard's keys (shift, backspace, enter, emoji, space), drawn with Canvas from the key's size so
 * their stroke grows with the key. Every other icon in the apps comes from the shared set in :design:tokens
 * (Symbols), drawn by [SymbolPainter] / [IconView].
 */
object Icons {
    private val path = Path()
    private val rect = RectF()

    private fun stroke(p: Paint, w: Float) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
    }

    fun shift(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, filled: Boolean, lock: Boolean) {
        val oy = if (lock) -s * 0.15f else 0f
        path.reset()
        path.moveTo(cx, cy - s + oy)
        path.lineTo(cx + s, cy + oy)
        path.lineTo(cx + s * 0.45f, cy + oy)
        path.lineTo(cx + s * 0.45f, cy + s * 0.85f + oy)
        path.lineTo(cx - s * 0.45f, cy + s * 0.85f + oy)
        path.lineTo(cx - s * 0.45f, cy + oy)
        path.lineTo(cx - s, cy + oy)
        path.close()
        stroke(p, s * 0.2f)
        if (filled) p.style = Paint.Style.FILL_AND_STROKE
        c.drawPath(path, p)
        if (lock) c.drawLine(cx - s * 0.45f, cy + s * 1.2f + oy, cx + s * 0.45f, cy + s * 1.2f + oy, p)
    }

    fun backspace(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        path.reset()
        path.moveTo(cx - s * 1.15f, cy)
        path.lineTo(cx - s * 0.5f, cy - s * 0.8f)
        path.lineTo(cx + s * 1.1f, cy - s * 0.8f)
        path.lineTo(cx + s * 1.1f, cy + s * 0.8f)
        path.lineTo(cx - s * 0.5f, cy + s * 0.8f)
        path.close()
        stroke(p, s * 0.2f)
        c.drawPath(path, p)
        c.drawLine(cx - s * 0.05f, cy - s * 0.35f, cx + s * 0.65f, cy + s * 0.35f, p)
        c.drawLine(cx - s * 0.05f, cy + s * 0.35f, cx + s * 0.65f, cy - s * 0.35f, p)
    }

    fun enter(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx + s, cy - s * 0.8f)
        path.lineTo(cx + s, cy + s * 0.1f)
        path.lineTo(cx - s * 0.85f, cy + s * 0.1f)
        c.drawPath(path, p)
        path.reset()
        path.moveTo(cx - s * 0.3f, cy - s * 0.5f)
        path.lineTo(cx - s * 0.9f, cy + s * 0.1f)
        path.lineTo(cx - s * 0.3f, cy + s * 0.7f)
        c.drawPath(path, p)
    }

    fun face(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.17f)
        c.drawCircle(cx, cy, s, p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx - s * 0.35f, cy - s * 0.25f, s * 0.11f, p)
        c.drawCircle(cx + s * 0.35f, cy - s * 0.25f, s * 0.11f, p)
        stroke(p, s * 0.17f)
        rect.set(cx - s * 0.55f, cy - s * 0.5f, cx + s * 0.55f, cy + s * 0.6f)
        c.drawArc(rect, 25f, 130f, false, p)
    }

    fun spaceSym(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx - s, cy - s * 0.35f)
        path.lineTo(cx - s, cy + s * 0.35f)
        path.lineTo(cx + s, cy + s * 0.35f)
        path.lineTo(cx + s, cy - s * 0.35f)
        c.drawPath(path, p)
    }
}
