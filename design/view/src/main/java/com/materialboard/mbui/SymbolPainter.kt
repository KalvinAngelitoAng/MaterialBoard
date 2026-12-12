package com.materialboard.mbui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.materialforu.design.tokens.PathCmd
import com.materialforu.design.tokens.Symbol

/** Draws an icon of the shared set (:design:tokens Symbols) on a Canvas, filled with the paint's color. */
object SymbolPainter {
    private val cache = HashMap<Symbol, Path>()

    /** The icon as an android Path on the 0..960 grid (built once). */
    fun path(s: Symbol): Path = synchronized(cache) {
        cache.getOrPut(s) {
            val dy = -Symbol.MIN_Y
            Path().apply {
                for (c in s.commands) when (c) {
                    is PathCmd.MoveTo -> moveTo(c.x, c.y + dy)
                    is PathCmd.LineTo -> lineTo(c.x, c.y + dy)
                    is PathCmd.CubicTo -> cubicTo(c.x1, c.y1 + dy, c.x2, c.y2 + dy, c.x, c.y + dy)
                    is PathCmd.QuadTo -> quadTo(c.x1, c.y1 + dy, c.x, c.y + dy)
                    PathCmd.Close -> close()
                }
            }
        }
    }

    /** Draws [s] in the square of side [size] whose top-left corner is ([left], [top]). */
    fun draw(c: Canvas, s: Symbol, left: Float, top: Float, size: Float, p: Paint, rtl: Boolean = false) {
        val style = p.style
        p.style = Paint.Style.FILL
        val k = size / Symbol.GRID
        c.save()
        c.translate(left, top)
        if (rtl && s.autoMirror) { c.translate(size, 0f); c.scale(-k, k) } else c.scale(k, k)
        c.drawPath(path(s), p)
        c.restore()
        p.style = style
    }

    /** Draws [s] centred on ([cx], [cy]). */
    fun drawCentered(c: Canvas, s: Symbol, cx: Float, cy: Float, size: Float, p: Paint, rtl: Boolean = false) =
        draw(c, s, cx - size / 2, cy - size / 2, size, p, rtl)
}
