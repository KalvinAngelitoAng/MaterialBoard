package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Japanese candidates, drawn in one View (no view per candidate).
 * [grid] = false: one scrolling line in the suggestion bar. A pill marks the current choice: tonal on the first
 * candidate while typing, primary on the highlighted one while converting; it glides from candidate to candidate
 * with a spring, and new candidates slide in from the right one after another.
 * [grid] = true: the expanded drawer that replaces the keys and wraps candidates into rows.
 */
class JaCandView(context: Context, private val grid: Boolean) : View(context) {

    var onPick: ((Int) -> Unit)? = null

    private var items: List<String> = emptyList()
    private var labels: List<String> = emptyList()      // items as drawn (made once, not every frame)
    var selected = -1
        set(v) { field = v; if (v >= 0) ensureVisible(v); retargetPill(); invalidate() }

    private var t: KbTheme = PALETTES[0].light

    private val dens = resources.displayMetrics.density
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, if (grid) 19f else 18f, resources.displayMetrics)
    }
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fm = Paint.FontMetrics()
    private val rect = RectF()
    private val clock = FrameClock()

    private var cellL = FloatArray(0)
    private var cellT = FloatArray(0)
    private var cellW = FloatArray(0)
    private val rowH get() = if (grid) dp(52f) else height.toFloat()
    private var content = 0f
    private var scroll = Spring(0f)
    private var pressed = -1
    private var shownAt = 0L
    private val pillX = Spring(0f)
    private val pillW = Spring(0f)

    private val scroller = OverScroller(context)
    private var vt: VelocityTracker? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f; private var downY = 0f; private var lastPos = 0f
    private var dragging = false

    private fun dp(v: Float) = v * dens

    fun setColors(theme: KbTheme) { t = theme; invalidate() }

    fun setItems(list: List<String>, sel: Int = -1) {
        val same = list == items
        items = list
        if (!same) labels = list.map { clean(it) }
        if (!same) {
            scroll.snap(0f)
            scroller.forceFinished(true)
            pressed = -1
            shownAt = System.nanoTime()
            relayout()
            pillW.snap(0f)
        }
        selected = sel
        invalidate()
    }

    private fun clean(s: String) = if (s.length > 40) s.take(39) + "…" else s.replace('\n', ' ')

    private fun relayout() {
        val n = items.size
        cellL = FloatArray(n); cellT = FloatArray(n); cellW = FloatArray(n)
        val w = width.toFloat()
        if (w <= 0f) return
        val pad = dp(14f)
        if (!grid) {
            var x = 0f
            val minW = dp(48f)
            for (i in 0 until n) {
                val tw = tp.measureText(labels[i]) + pad * 2
                cellL[i] = x; cellT[i] = 0f; cellW[i] = max(minW, tw)
                x += cellW[i] + dp(2f)
            }
            content = x
        } else {
            val gap = dp(4f)
            val unit = (w - 3 * gap) / 4f
            var x = 0f; var y = 0f
            var rowStart = 0
            fun finishRow(end: Int) {
                if (end <= rowStart) return
                val used = (rowStart until end).sumOf { cellW[it].toDouble() }.toFloat() + gap * (end - rowStart - 1)
                val extra = (w - used) / (end - rowStart)
                var xx = 0f
                for (k in rowStart until end) { cellW[k] += extra; cellL[k] = xx; xx += cellW[k] + gap }
            }
            for (i in 0 until n) {
                val tw = tp.measureText(labels[i]) + pad * 2
                val span = Math.ceil(((tw + gap) / (unit + gap)).toDouble()).toInt().coerceIn(1, 4)
                val cw = span * unit + (span - 1) * gap
                if (x + cw > w + 0.5f && i > rowStart) { finishRow(i); rowStart = i; x = 0f; y += rowH + gap }
                cellL[i] = x; cellT[i] = y; cellW[i] = cw
                x += cw + gap
            }
            finishRow(n)
            content = if (n == 0) 0f else y + rowH + dp(8f)
        }
        retargetPill()
    }

    private fun retargetPill() {
        if (grid || cellL.isEmpty()) return
        val i = if (selected >= 0) selected else 0
        if (i !in cellL.indices) return
        val x = cellL[i] + cellW[i] / 2f; val w = cellW[i]
        if (pillW.value < 1f) { pillX.snap(x); pillW.snap(w * 0.6f) } else pillX.to(x, "cand")
        pillW.to(w, "cand")
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { relayout() }

    private fun maxScroll() = max(0f, content - (if (grid) height else width) + if (grid) 0f else dp(24f))

    private fun ensureVisible(i: Int) {
        if (i !in cellL.indices || width == 0) return
        var target = scroll.target
        if (!grid) {
            val l = cellL[i]; val r = l + cellW[i]
            if (l < target + dp(8f)) target = l - dp(8f) else if (r > target + width - dp(24f)) target = r - width + dp(40f)
        } else {
            val tt = cellT[i]; val b = tt + rowH
            if (tt < target) target = tt else if (b > target + height) target = b - height + dp(8f)
        }
        scroll.to(target.coerceIn(0f, maxScroll()), "cand")
    }

    override fun onDraw(c: Canvas) {
        if (cellL.size != items.size) relayout()
        val dt = clock.tick()
        c.clipRect(0, 0, width, height)      // parents do not clip: keep scrolled candidates inside this box
        var moving = pillX.step(dt, dp(1f)) or pillW.step(dt, dp(1f))
        if (scroller.computeScrollOffset()) { scroll.snap((if (grid) scroller.currY else scroller.currX).toFloat()); moving = true }
        else if (scroll.step(dt, dp(1f))) moving = true
        tp.getFontMetrics(fm)
        val off = scroll.value
        val vis = if (grid) height.toFloat() else width.toFloat()
        val k = Motion.k("cand"); val d = Motion.d("cand")
        val settle = Motion.settleTime(k, d)
        val since = (System.nanoTime() - shownAt) / 1e9f
        val stagger = if (Motion.level == Motion.OFF) 0f else 0.024f
        // pill (strip only)
        if (!grid && pillW.value > 1f && items.isNotEmpty()) {
            val h = rowH; val ph = min(h, dp(40f))
            rect.set(pillX.value - pillW.value / 2 - off, (h - ph) / 2, pillX.value + pillW.value / 2 - off, (h + ph) / 2)
            bp.color = if (selected >= 0) t.primary else t.primaryContainer
            c.drawRoundRect(rect, ph / 2, ph / 2, bp)
        }
        val cur = if (selected >= 0) selected else 0
        for (i in items.indices) {
            val e = Motion.stepResponse(since - i * stagger, k, d)
            if (since - i * stagger < settle) moving = true
            val enterDx = if (grid) 0f else (1f - e) * dp(16f)
            val enterDy = if (grid) (1f - e) * dp(10f) else 0f
            val l = (if (grid) cellL[i] else cellL[i] - off) + enterDx
            val top = (if (grid) cellT[i] - off else 0f) + enterDy
            val w = cellW[i]; val h = rowH
            if (!grid && (l + w < 0 || l > vis)) continue
            if (grid && (top + h < 0 || top > vis)) continue
            val a = e.coerceIn(0f, 1f)
            if (grid) {
                bp.color = when { i == selected -> t.primary; i == pressed -> mix(t.surfaceHigh, t.onSurface, 0.12f); else -> t.surfaceHigh }
                bp.alpha = (255 * a).toInt()
                rect.set(l, top, l + w, top + h)
                val r = if (i == selected) h / 2 else dp(12f)
                c.drawRoundRect(rect, r, r, bp)
            } else if (i == pressed && i != cur) {
                bp.color = mix(t.surfaceContainer, t.onSurface, 0.1f)
                val ph = min(h, dp(40f))
                rect.set(l, (h - ph) / 2, l + w, (h + ph) / 2)
                c.drawRoundRect(rect, ph / 2, ph / 2, bp)
            }
            val onPill = if (grid) i == selected else i == cur
            tp.color = when {
                onPill && selected >= 0 -> t.onPrimary
                onPill && !grid -> t.onPrimaryContainer
                else -> t.onSurface
            }
            tp.alpha = (255 * a).toInt()
            tp.isFakeBoldText = onPill && !grid
            c.drawText(labels[i], l + w / 2f, top + h / 2f - (fm.ascent + fm.descent) / 2f, tp)
        }
        tp.isFakeBoldText = false
        if (moving) postInvalidateOnAnimation() else clock.reset()
    }

    private fun hit(x: Float, y: Float): Int {
        for (i in items.indices) {
            val l = if (grid) cellL[i] else cellL[i] - scroll.value
            val top = if (grid) cellT[i] - scroll.value else 0f
            if (x >= l && x < l + cellW[i] && y >= top && y < top + rowH) return i
        }
        return -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (vt == null) vt = VelocityTracker.obtain()
        vt?.addMovement(e)
        val pos = if (grid) e.y else e.x
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.forceFinished(true)
                scroll.snap(scroll.value)
                downX = e.x; downY = e.y; lastPos = pos
                dragging = false
                pressed = hit(e.x, e.y)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = if (grid) abs(e.y - downY) else abs(e.x - downX)
                if (!dragging && moved > slop) {
                    dragging = true; pressed = -1; lastPos = pos          // start from here: no jump by the slop distance
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    var delta = pos - lastPos
                    val next = scroll.value - delta
                    if (next < 0f || next > maxScroll()) delta *= 0.4f       // rubber band past the ends
                    scroll.snap(scroll.value - delta)
                    lastPos = pos
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    vt?.computeCurrentVelocity(1000, ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat())
                    val v = -(if (grid) vt?.yVelocity ?: 0f else vt?.xVelocity ?: 0f)
                    val cur = scroll.value.toInt(); val mx = maxScroll().toInt(); val over = dp(40f).toInt()
                    val back = if (grid) scroller.springBack(0, cur, 0, 0, 0, mx) else scroller.springBack(cur, 0, 0, mx, 0, 0)
                    if (!back) {
                        if (grid) scroller.fling(0, cur, 0, v.toInt(), 0, 0, 0, mx, 0, over)
                        else scroller.fling(cur, 0, v.toInt(), 0, 0, mx, 0, 0, over, 0)
                    }
                    postInvalidateOnAnimation()
                } else {
                    val i = hit(e.x, e.y)
                    if (i >= 0 && i == pressed) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        onPick?.invoke(i)
                    }
                }
                pressed = -1
                invalidate()
                vt?.recycle(); vt = null
            }
            MotionEvent.ACTION_CANCEL -> { pressed = -1; invalidate(); vt?.recycle(); vt = null }
        }
        return true
    }
}
