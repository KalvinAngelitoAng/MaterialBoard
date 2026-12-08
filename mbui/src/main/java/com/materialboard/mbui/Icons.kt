package com.materialboard.mbui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Crisp vector icons drawn with Canvas, so they look identical on every device and font. */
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

    fun globe(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.16f)
        c.drawCircle(cx, cy, s, p)
        rect.set(cx - s * 0.45f, cy - s, cx + s * 0.45f, cy + s)
        c.drawOval(rect, p)
        c.drawLine(cx - s, cy, cx + s, cy, p)
        c.drawLine(cx - s * 0.87f, cy - s * 0.5f, cx + s * 0.87f, cy - s * 0.5f, p)
        c.drawLine(cx - s * 0.87f, cy + s * 0.5f, cx + s * 0.87f, cy + s * 0.5f, p)
    }

    fun check(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.28f)
        path.reset()
        path.moveTo(cx - s * 0.75f, cy + s * 0.05f)
        path.lineTo(cx - s * 0.2f, cy + s * 0.6f)
        path.lineTo(cx + s * 0.8f, cy - s * 0.5f)
        c.drawPath(path, p)
    }

    fun ghost(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.moveTo(cx - s, cy)
        rect.set(cx - s, cy - s, cx + s, cy + s)
        path.arcTo(rect, 180f, 180f)
        path.lineTo(cx + s, cy + s)
        path.lineTo(cx + s * 0.66f, cy + s * 0.7f)
        path.lineTo(cx + s * 0.33f, cy + s)
        path.lineTo(cx, cy + s * 0.7f)
        path.lineTo(cx - s * 0.33f, cy + s)
        path.lineTo(cx - s * 0.66f, cy + s * 0.7f)
        path.lineTo(cx - s, cy + s)
        path.close()
        path.addCircle(cx - s * 0.36f, cy - s * 0.1f, s * 0.17f, Path.Direction.CCW)
        path.addCircle(cx + s * 0.36f, cy - s * 0.1f, s * 0.17f, Path.Direction.CCW)
        p.style = Paint.Style.FILL
        c.drawPath(path, p)
    }

    private fun head(c: Canvas, x: Float, y: Float, dir: Float, s: Float, p: Paint) {
        path.reset()
        path.moveTo(x - dir * s * 0.45f, y - s * 0.45f)
        path.lineTo(x, y)
        path.lineTo(x - dir * s * 0.45f, y + s * 0.45f)
        c.drawPath(path, p)
    }

    fun clipboard(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        rect.set(cx - s * 0.8f, cy - s * 0.65f, cx + s * 0.8f, cy + s)
        c.drawRoundRect(rect, s * 0.18f, s * 0.18f, p)
        rect.set(cx - s * 0.4f, cy - s, cx + s * 0.4f, cy - s * 0.4f)
        c.drawRoundRect(rect, s * 0.15f, s * 0.15f, p)
        c.drawLine(cx - s * 0.4f, cy + s * 0.15f, cx + s * 0.4f, cy + s * 0.15f, p)
        c.drawLine(cx - s * 0.4f, cy + s * 0.6f, cx + s * 0.15f, cy + s * 0.6f, p)
    }

    fun trash(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        c.drawLine(cx - s * 0.9f, cy - s * 0.55f, cx + s * 0.9f, cy - s * 0.55f, p)
        path.reset()
        path.moveTo(cx - s * 0.3f, cy - s * 0.55f)
        path.lineTo(cx - s * 0.3f, cy - s * 0.95f)
        path.lineTo(cx + s * 0.3f, cy - s * 0.95f)
        path.lineTo(cx + s * 0.3f, cy - s * 0.55f)
        c.drawPath(path, p)
        path.reset()
        path.moveTo(cx - s * 0.65f, cy - s * 0.35f)
        path.lineTo(cx - s * 0.55f, cy + s)
        path.lineTo(cx + s * 0.55f, cy + s)
        path.lineTo(cx + s * 0.65f, cy - s * 0.35f)
        c.drawPath(path, p)
        c.drawLine(cx, cy - s * 0.05f, cx, cy + s * 0.7f, p)
    }

    fun pin(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, filled: Boolean) {
        stroke(p, s * 0.2f)
        p.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        c.drawCircle(cx, cy - s * 0.35f, s * 0.55f, p)
        p.style = Paint.Style.STROKE
        c.drawLine(cx, cy + s * 0.2f, cx, cy + s, p)
    }

    fun back(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx + s * 0.35f, cy - s * 0.8f)
        path.lineTo(cx - s * 0.45f, cy)
        path.lineTo(cx + s * 0.35f, cy + s * 0.8f)
        c.drawPath(path, p)
    }

    fun swap(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        c.drawLine(cx - s, cy - s * 0.4f, cx + s, cy - s * 0.4f, p)
        head(c, cx + s, cy - s * 0.4f, 1f, s, p)
        c.drawLine(cx + s, cy + s * 0.4f, cx - s, cy + s * 0.4f, p)
        head(c, cx - s, cy + s * 0.4f, -1f, s, p)
    }

    fun expand(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        c.drawLine(cx - s, cy, cx + s, cy, p)
        head(c, cx + s, cy, 1f, s, p)
        head(c, cx - s, cy, -1f, s, p)
    }

    fun oneHand(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        rect.set(cx - s * 0.7f, cy - s, cx + s * 0.7f, cy + s)
        c.drawRoundRect(rect, s * 0.2f, s * 0.2f, p)
        p.style = Paint.Style.FILL
        rect.set(cx, cy + s * 0.15f, cx + s * 0.5f, cy + s * 0.7f)
        c.drawRoundRect(rect, s * 0.1f, s * 0.1f, p)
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

    fun gear(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        c.drawCircle(cx, cy, s * 0.62f, p)
        c.drawCircle(cx, cy, s * 0.24f, p)
        p.strokeWidth = s * 0.3f
        p.strokeCap = Paint.Cap.BUTT
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            val cs = Math.cos(a).toFloat()
            val sn = Math.sin(a).toFloat()
            c.drawLine(cx + cs * s * 0.78f, cy + sn * s * 0.78f, cx + cs * s, cy + sn * s, p)
        }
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

    fun plus(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.22f)
        c.drawLine(cx - s, cy, cx + s, cy, p)
        c.drawLine(cx, cy - s, cx, cy + s, p)
    }

    fun search(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.22f)
        c.drawCircle(cx - s * 0.2f, cy - s * 0.2f, s * 0.7f, p)
        c.drawLine(cx + s * 0.32f, cy + s * 0.32f, cx + s * 0.95f, cy + s * 0.95f, p)
    }

    fun close(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.22f)
        c.drawLine(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f, p)
        c.drawLine(cx + s * 0.7f, cy - s * 0.7f, cx - s * 0.7f, cy + s * 0.7f, p)
    }

    // ---- emoji category icons: 0 recent, 1 smileys, 2 people, 3 animals, 4 food, 5 travel, 6 activity, 7 objects, 8 symbols, 9 flags
    fun cat(c: Canvas, idx: Int, cx: Float, cy: Float, s: Float, p: Paint) {
        when (idx) {
            0 -> {
                stroke(p, s * 0.18f)
                c.drawCircle(cx, cy, s, p)
                c.drawLine(cx, cy, cx, cy - s * 0.55f, p)
                c.drawLine(cx, cy, cx + s * 0.4f, cy + s * 0.2f, p)
            }
            1 -> face(c, cx, cy, s, p)
            2 -> {
                stroke(p, s * 0.18f)
                c.drawCircle(cx, cy - s * 0.45f, s * 0.4f, p)
                rect.set(cx - s * 0.85f, cy + s * 0.15f, cx + s * 0.85f, cy + s * 1.7f)
                c.drawArc(rect, 200f, 140f, false, p)
            }
            3 -> {
                p.style = Paint.Style.FILL
                rect.set(cx - s * 0.5f, cy + s * 0.05f, cx + s * 0.5f, cy + s * 0.95f)
                c.drawOval(rect, p)
                c.drawCircle(cx - s * 0.78f, cy - s * 0.15f, s * 0.22f, p)
                c.drawCircle(cx - s * 0.28f, cy - s * 0.62f, s * 0.22f, p)
                c.drawCircle(cx + s * 0.28f, cy - s * 0.62f, s * 0.22f, p)
                c.drawCircle(cx + s * 0.78f, cy - s * 0.15f, s * 0.22f, p)
            }
            4 -> {
                stroke(p, s * 0.18f)
                path.reset()
                path.moveTo(cx - s * 0.75f, cy - s * 0.5f)
                path.lineTo(cx - s * 0.6f, cy + s * 0.9f)
                path.lineTo(cx + s * 0.5f, cy + s * 0.9f)
                path.lineTo(cx + s * 0.65f, cy - s * 0.5f)
                path.close()
                c.drawPath(path, p)
                rect.set(cx + s * 0.4f, cy - s * 0.2f, cx + s * 1.1f, cy + s * 0.5f)
                c.drawArc(rect, -90f, 180f, false, p)
            }
            5 -> globe(c, cx, cy, s, p)
            6 -> {
                stroke(p, s * 0.16f)
                c.drawCircle(cx, cy, s, p)
                c.drawLine(cx - s, cy, cx + s, cy, p)
                c.drawLine(cx, cy - s, cx, cy + s, p)
            }
            7 -> {
                stroke(p, s * 0.18f)
                c.drawCircle(cx, cy - s * 0.25f, s * 0.65f, p)
                c.drawLine(cx - s * 0.3f, cy + s * 0.7f, cx + s * 0.3f, cy + s * 0.7f, p)
                c.drawLine(cx - s * 0.22f, cy + s, cx + s * 0.22f, cy + s, p)
            }
            8 -> {
                stroke(p, s * 0.18f)
                path.reset()
                path.moveTo(cx, cy + s * 0.9f)
                path.cubicTo(cx - s * 1.5f, cy - s * 0.1f, cx - s * 0.7f, cy - s * 1.2f, cx, cy - s * 0.35f)
                path.cubicTo(cx + s * 0.7f, cy - s * 1.2f, cx + s * 1.5f, cy - s * 0.1f, cx, cy + s * 0.9f)
                c.drawPath(path, p)
            }
            else -> {
                stroke(p, s * 0.18f)
                c.drawLine(cx - s * 0.7f, cy - s, cx - s * 0.7f, cy + s, p)
                path.reset()
                path.moveTo(cx - s * 0.7f, cy - s)
                path.lineTo(cx + s * 0.9f, cy - s * 0.5f)
                path.lineTo(cx - s * 0.7f, cy + s * 0.1f)
                c.drawPath(path, p)
            }
        }
    }

    /** Cat head with two ears (nods to Keqing's twin buns); eyes and nose are cut out. */
    fun neko(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        path.reset()
        path.fillType = Path.FillType.WINDING
        rect.set(cx - s, cy - s * 0.55f, cx + s, cy + s * 0.95f)
        path.addOval(rect, Path.Direction.CW)
        path.moveTo(cx - s * 0.95f, cy + s * 0.05f)
        path.lineTo(cx - s * 0.78f, cy - s * 1.05f)
        path.lineTo(cx - s * 0.1f, cy - s * 0.5f)
        path.close()
        path.moveTo(cx + s * 0.95f, cy + s * 0.05f)
        path.lineTo(cx + s * 0.1f, cy - s * 0.5f)
        path.lineTo(cx + s * 0.78f, cy - s * 1.05f)
        path.close()
        path.addCircle(cx - s * 0.42f, cy + s * 0.12f, s * 0.15f, Path.Direction.CCW)
        path.addCircle(cx + s * 0.42f, cy + s * 0.12f, s * 0.15f, Path.Direction.CCW)
        path.moveTo(cx - s * 0.13f, cy + s * 0.42f)
        path.lineTo(cx, cy + s * 0.58f)
        path.lineTo(cx + s * 0.13f, cy + s * 0.42f)
        path.close()
        p.style = Paint.Style.FILL
        c.drawPath(path, p)
    }

    /** A chevron pointing down (or up): opens / closes the Japanese candidate list. */
    fun chevron(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, up: Boolean) {
        stroke(p, s * 0.22f)
        val d = if (up) -1f else 1f
        path.reset()
        path.moveTo(cx - s, cy - s * 0.45f * d)
        path.lineTo(cx, cy + s * 0.55f * d)
        path.lineTo(cx + s, cy - s * 0.45f * d)
        c.drawPath(path, p)
    }

    private fun fill(p: Paint) { p.style = Paint.Style.FILL }

    fun chevronRight(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.22f)
        path.reset()
        path.moveTo(cx - s * 0.3f, cy - s * 0.8f); path.lineTo(cx + s * 0.5f, cy); path.lineTo(cx - s * 0.3f, cy + s * 0.8f)
        c.drawPath(path, p)
    }

    fun palette(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.drawCircle(cx, cy, s * 1.0f, p)
        fill(p)
        c.drawCircle(cx - s * 0.5f, cy - s * 0.15f, s * 0.17f, p)
        c.drawCircle(cx - s * 0.15f, cy - s * 0.55f, s * 0.17f, p)
        c.drawCircle(cx + s * 0.35f, cy - s * 0.4f, s * 0.17f, p)
        c.drawCircle(cx + s * 0.3f, cy + s * 0.42f, s * 0.26f, p)
    }

    fun keyboard(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        rect.set(cx - s * 1.15f, cy - s * 0.75f, cx + s * 1.15f, cy + s * 0.75f)
        c.drawRoundRect(rect, s * 0.3f, s * 0.3f, p)
        c.drawLine(cx - s * 0.5f, cy + s * 0.32f, cx + s * 0.5f, cy + s * 0.32f, p)
        fill(p)
        for (i in 0..3) c.drawCircle(cx + (i - 1.5f) * s * 0.42f, cy - s * 0.18f, s * 0.11f, p)
    }

    fun lock(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        rect.set(cx - s * 0.8f, cy - s * 0.1f, cx + s * 0.8f, cy + s * 1.0f)
        c.drawRoundRect(rect, s * 0.25f, s * 0.25f, p)
        rect.set(cx - s * 0.45f, cy - s * 0.95f, cx + s * 0.45f, cy - s * 0.05f)
        c.drawArc(rect, 180f, 180f, false, p)
        c.drawLine(cx - s * 0.45f, cy - s * 0.5f, cx - s * 0.45f, cy - s * 0.1f, p)
        c.drawLine(cx + s * 0.45f, cy - s * 0.5f, cx + s * 0.45f, cy - s * 0.1f, p)
    }

    /** Motion: a ball with speed lines. */
    fun motion(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.drawCircle(cx + s * 0.4f, cy, s * 0.55f, p)
        c.drawLine(cx - s * 1.1f, cy - s * 0.4f, cx - s * 0.45f, cy - s * 0.4f, p)
        c.drawLine(cx - s * 1.2f, cy, cx - s * 0.35f, cy, p)
        c.drawLine(cx - s * 0.95f, cy + s * 0.4f, cx - s * 0.45f, cy + s * 0.4f, p)
    }

    fun info(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.drawCircle(cx, cy, s, p)
        c.drawLine(cx, cy - s * 0.05f, cx, cy + s * 0.5f, p)
        fill(p)
        c.drawCircle(cx, cy - s * 0.45f, s * 0.13f, p)
    }

    fun image(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.18f)
        rect.set(cx - s * 1.05f, cy - s * 0.85f, cx + s * 1.05f, cy + s * 0.85f)
        c.drawRoundRect(rect, s * 0.3f, s * 0.3f, p)
        path.reset()
        path.moveTo(cx - s * 1.0f, cy + s * 0.5f); path.lineTo(cx - s * 0.35f, cy - s * 0.1f); path.lineTo(cx + s * 0.15f, cy + s * 0.38f)
        path.lineTo(cx + s * 0.45f, cy + s * 0.12f); path.lineTo(cx + s * 1.0f, cy + s * 0.6f)
        c.drawPath(path, p)
        fill(p)
        c.drawCircle(cx + s * 0.45f, cy - s * 0.35f, s * 0.15f, p)
    }

    // ---------------- materialVault icons (same stroke language: s ≈ a fifth of the box, 0.2 s strokes) ----------------

    /** A key: round bow with a hole, a shaft and two teeth. */
    fun key(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.drawCircle(cx - s * 0.55f, cy, s * 0.5f, p)
        c.drawLine(cx - s * 0.05f, cy, cx + s * 1.1f, cy, p)
        c.drawLine(cx + s * 0.7f, cy, cx + s * 0.7f, cy + s * 0.45f, p)
        c.drawLine(cx + s * 1.05f, cy, cx + s * 1.05f, cy + s * 0.35f, p)
    }

    fun eye(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, off: Boolean) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx - s * 1.15f, cy)
        path.quadTo(cx, cy - s * 1.25f, cx + s * 1.15f, cy)
        path.quadTo(cx, cy + s * 1.25f, cx - s * 1.15f, cy)
        c.drawPath(path, p)
        c.drawCircle(cx, cy, s * 0.32f, p)
        if (off) c.drawLine(cx - s * 0.95f, cy - s * 0.95f, cx + s * 0.95f, cy + s * 0.95f, p)
    }

    fun copy(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        rect.set(cx - s * 0.45f, cy - s * 0.65f, cx + s * 0.95f, cy + s * 1.0f)
        c.drawRoundRect(rect, s * 0.22f, s * 0.22f, p)
        path.reset()
        path.moveTo(cx - s * 0.85f, cy + s * 0.55f); path.lineTo(cx - s * 0.85f, cy - s * 0.85f)
        path.quadTo(cx - s * 0.85f, cy - s * 1.05f, cx - s * 0.65f, cy - s * 1.05f); path.lineTo(cx + s * 0.55f, cy - s * 1.05f)
        c.drawPath(path, p)
    }

    /** Fingerprint: three nested arcs and a centre line. */
    fun fingerprint(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.16f)
        for ((i, r) in floatArrayOf(1.05f, 0.75f, 0.45f).withIndex()) {
            rect.set(cx - s * r, cy - s * r * 1.1f, cx + s * r, cy + s * r * 1.1f)
            c.drawArc(rect, 200f - i * 10f, 140f + i * 20f, false, p)
            c.drawArc(rect, 10f, 60f - i * 15f, false, p)
        }
        c.drawLine(cx, cy - s * 0.15f, cx, cy + s * 0.75f, p)
    }

    fun shield(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx, cy - s * 1.1f)
        path.lineTo(cx + s * 0.95f, cy - s * 0.7f)
        path.quadTo(cx + s * 0.95f, cy + s * 0.75f, cx, cy + s * 1.15f)
        path.quadTo(cx - s * 0.95f, cy + s * 0.75f, cx - s * 0.95f, cy - s * 0.7f)
        path.close()
        c.drawPath(path, p)
        path.reset()
        path.moveTo(cx - s * 0.4f, cy); path.lineTo(cx - s * 0.08f, cy + s * 0.32f); path.lineTo(cx + s * 0.45f, cy - s * 0.3f)
        c.drawPath(path, p)
    }

    /** A die showing five: "generate". */
    fun dice(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        rect.set(cx - s, cy - s, cx + s, cy + s)
        c.drawRoundRect(rect, s * 0.35f, s * 0.35f, p)
        fill(p)
        val d = s * 0.45f; val r = s * 0.14f
        c.drawCircle(cx - d, cy - d, r, p); c.drawCircle(cx + d, cy - d, r, p); c.drawCircle(cx, cy, r, p)
        c.drawCircle(cx - d, cy + d, r, p); c.drawCircle(cx + d, cy + d, r, p)
    }

    fun edit(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx - s * 0.95f, cy + s * 0.95f); path.lineTo(cx - s * 0.85f, cy + s * 0.4f); path.lineTo(cx + s * 0.55f, cy - s * 1.0f)
        path.lineTo(cx + s * 1.0f, cy - s * 0.55f); path.lineTo(cx - s * 0.4f, cy + s * 0.85f); path.close()
        c.drawPath(path, p)
        c.drawLine(cx + s * 0.25f, cy - s * 0.7f, cx + s * 0.7f, cy - s * 0.25f, p)
    }

    fun star(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, filled: Boolean) {
        stroke(p, s * 0.18f)
        path.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) s * 1.1f else s * 0.48f
            val a = Math.PI / 5 * i - Math.PI / 2
            val x = cx + r * Math.cos(a).toFloat(); val y = cy + s * 0.08f + r * Math.sin(a).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) p.style = Paint.Style.FILL_AND_STROKE
        c.drawPath(path, p)
    }

    fun warning(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx, cy - s * 1.05f); path.lineTo(cx + s * 1.15f, cy + s * 0.95f); path.lineTo(cx - s * 1.15f, cy + s * 0.95f); path.close()
        c.drawPath(path, p)
        c.drawLine(cx, cy - s * 0.35f, cx, cy + s * 0.3f, p)
        fill(p)
        c.drawCircle(cx, cy + s * 0.62f, s * 0.12f, p)
    }

    /** Arrow into (down = true) or out of a tray: import / export. */
    fun transfer(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint, down: Boolean) {
        stroke(p, s * 0.2f)
        path.reset()
        path.moveTo(cx - s * 1.0f, cy + s * 0.35f); path.lineTo(cx - s * 1.0f, cy + s * 1.0f); path.lineTo(cx + s * 1.0f, cy + s * 1.0f); path.lineTo(cx + s * 1.0f, cy + s * 0.35f)
        c.drawPath(path, p)
        c.drawLine(cx, cy - s * 1.05f, cx, cy + s * 0.45f, p)
        val tip = if (down) cy + s * 0.45f else cy - s * 1.05f
        val dir = if (down) -1f else 1f
        c.drawLine(cx, tip, cx - s * 0.45f, tip + dir * s * 0.45f, p)
        c.drawLine(cx, tip, cx + s * 0.45f, tip + dir * s * 0.45f, p)
    }

    fun link(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.save(); c.rotate(-45f, cx, cy)
        rect.set(cx - s * 1.2f, cy - s * 0.42f, cx - s * 0.05f, cy + s * 0.42f); c.drawRoundRect(rect, s * 0.42f, s * 0.42f, p)
        rect.set(cx + s * 0.05f, cy - s * 0.42f, cx + s * 1.2f, cy + s * 0.42f); c.drawRoundRect(rect, s * 0.42f, s * 0.42f, p)
        c.drawLine(cx - s * 0.45f, cy, cx + s * 0.45f, cy, p)
        c.restore()
    }

    fun clock(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
        stroke(p, s * 0.2f)
        c.drawCircle(cx, cy, s, p)
        c.drawLine(cx, cy, cx, cy - s * 0.55f, p)
        c.drawLine(cx, cy, cx + s * 0.4f, cy + s * 0.25f, p)
    }

    fun language(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) = globe(c, cx, cy, s, p)
}
