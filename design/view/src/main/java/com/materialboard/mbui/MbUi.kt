package com.materialboard.mbui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.materialforu.design.tokens.Springs
import com.materialforu.design.tokens.Components

/*
 * materialBoard's Material 3 Expressive widgets, drawn by hand (no libraries). Every state change is a spring from
 * [Motion] ("ui"), so switches, segments and sliders squash and settle the same way the keys do.
 */

/** Shapes from the Expressive shape set: cookie (n soft lobes) and clover, as polar curves. */
object MbShapes {
    fun polar(path: Path, cx: Float, cy: Float, r: Float, lobes: Int, amp: Float) {
        path.reset()
        val n = 120
        for (i in 0..n) {
            val a = i.toDouble() / n * 2 * PI
            val rr = r * (1 - amp) + r * amp * cos(lobes * a).toFloat()
            val x = cx + rr * cos(a - PI / 2).toFloat()
            val y = cy + rr * sin(a - PI / 2).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
}

/** Runs a 0→1 spring on a view's animation clock (page transitions, reveals). */
object Anim {
    fun run(v: View, k: Float, d: Float, onFrame: (Float) -> Unit, onEnd: () -> Unit = {}) {
        if (Motion.level == Motion.OFF) { onFrame(1f); onEnd(); return }
        val s = Spring(0f); s.to(1f, k, d)
        val clock = FrameClock()
        val tick = object : Runnable {
            override fun run() {
                val moving = s.step(clock.tick())
                onFrame(s.value)
                if (moving) v.postOnAnimation(this) else onEnd()
            }
        }
        v.postOnAnimation(tick)
    }

    /** A gentle press: the view sinks to [to] while pressed and springs back with a little overshoot. */
    fun pressable(v: View, to: Float = 0.96f) {
        val sc = Spring(1f)
        val clock = FrameClock()
        val tick = object : Runnable {
            override fun run() {
                val moving = sc.step(clock.tick())
                v.scaleX = sc.value; v.scaleY = sc.value
                if (moving) v.postOnAnimation(this) else clock.reset()
            }
        }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sc.to(to, "keyDown"); v.removeCallbacks(tick); v.postOnAnimation(tick) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { sc.to(1f, "keyUp"); v.removeCallbacks(tick); v.postOnAnimation(tick) }
            }
            false
        }
    }
}

abstract class MbView(context: Context) : View(context) {
    protected val dens = resources.displayMetrics.density
    protected fun dp(v: Float) = v * dens
    protected fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    protected val rect = RectF()
    protected val fm = Paint.FontMetrics()
    private val clock = FrameClock()
    var t: KbTheme = PALETTES[0].light
        set(v) { field = v; invalidate() }

    /** Steps the view's springs; returns true while any still moves. */
    protected abstract fun step(dt: Float): Boolean
    protected abstract fun paint(c: Canvas)

    final override fun onDraw(c: Canvas) {
        val moving = step(clock.tick())
        paint(c)
        if (moving) postInvalidateOnAnimation() else clock.reset()
    }

    protected fun drawText(c: Canvas, s: String, cx: Float, cy: Float) {
        tp.getFontMetrics(fm)
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, tp)
    }

    protected fun haptic() { if (Haptics.enabled) performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
}

/**
 * The kit's haptic ticks (switch, button group, slider) follow the app's "Getaran" setting, like materialArchive.
 * [Motion.load] sets it from [MotionPrefs.haptics].
 */
object Haptics {
    @Volatile var enabled = Springs.DEFAULT_HAPTICS
}

/** M3 Expressive switch: 52×32 dp track, the handle grows from 16 to 24 dp when on (28 while pressed) and shows a check. */
class MbSwitch(context: Context) : MbView(context) {
    var onChange: ((Boolean) -> Unit)? = null
    private val pos = Spring(0f)
    private val press = Spring(0f)
    private val path = Path()
    var checked = false
        set(v) { if (field != v) { field = v; pos.to(if (v) 1f else 0f, "ui"); invalidate() } }

    fun setInitial(v: Boolean) { checked = v; pos.snap(if (v) 1f else 0f) }

    init { isClickable = true; contentDescription = "Switch" }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(Components.SWITCH_WIDTH).toInt(), dp(Components.SWITCH_HEIGHT).toInt())

    override fun step(dt: Float) = pos.step(dt) or press.step(dt)

    override fun paint(c: Canvas) {
        val p = pos.value.coerceIn(0f, 1f)
        val w = width.toFloat(); val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        paint.style = Paint.Style.FILL
        paint.color = mix(t.surfaceHighest, t.primary, p)
        c.drawRoundRect(rect, h / 2, h / 2, paint)
        if (p < 1f) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2f)
            paint.color = mix(t.outline, t.primary, p)
            rect.inset(dp(1f), dp(1f)); c.drawRoundRect(rect, h / 2, h / 2, paint)
            paint.style = Paint.Style.FILL
        }
        val d = dp(16f) + dp(8f) * pos.value + dp(4f) * press.value
        val cx = dp(16f) + (w - dp(32f)) * pos.value
        paint.color = mix(t.outline, t.onPrimary, p)
        c.drawCircle(cx, h / 2, d / 2, paint)
        if (p > 0.05f) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2f); paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
            paint.color = (t.onPrimaryContainer and 0x00FFFFFF) or ((255 * p).toInt() shl 24)
            val s = dp(5f) * p
            path.reset(); path.moveTo(cx - s, h / 2); path.lineTo(cx - s * 0.25f, h / 2 + s * 0.75f); path.lineTo(cx + s, h / 2 - s * 0.7f)
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { press.to(1f, "keyDown"); invalidate() }
            MotionEvent.ACTION_UP -> { press.to(0f, "keyUp"); toggle(); invalidate() }
            MotionEvent.ACTION_CANCEL -> { press.to(0f, "keyUp"); invalidate() }
        }
        return true
    }

    fun toggle() { checked = !checked; haptic(); onChange?.invoke(checked) }
}

/**
 * Connected button group (replaces segmented buttons in M3 Expressive). The selected segment morphs into a full pill
 * and turns primary; the others keep 8 dp inner corners. A check grows in front of the selected label.
 */
class MbButtonGroup(context: Context, private val labels: List<String>) : MbView(context) {
    var onSelect: ((Int) -> Unit)? = null
    private val sel = Array(labels.size) { Spring(0f) }
    private val press = Array(labels.size) { Spring(0f) }
    private var downIdx = -1
    private val path = Path()
    private val radii = FloatArray(8)
    var selected = -1
        set(v) { field = v; for (i in sel.indices) sel[i].to(if (i == v) 1f else 0f, "ui"); invalidate() }

    fun setInitial(v: Int) { selected = v; for (i in sel.indices) sel[i].snap(if (i == v) 1f else 0f) }

    init { tp.typeface = MbFont.get(context, 600, 40); tp.textSize = sp(14f); isClickable = true }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(Components.BUTTON_GROUP_HEIGHT).toInt())

    override fun step(dt: Float): Boolean { var m = false; for (s in sel) if (s.step(dt)) m = true; for (s in press) if (s.step(dt)) m = true; return m }

    private val gapPx get() = dp(Components.BUTTON_GROUP_GAP)
    /** Left edges and widths: the selected segment grows to ×1.18 the others (spring-driven, like Compose's Kit). */
    private val lefts = FloatArray(labels.size)
    private val widths = FloatArray(labels.size)
    private fun layoutSegments() {
        val grow = Components.BUTTON_GROUP_SELECTED_GROW - 1f
        var total = 0f
        for (i in labels.indices) { widths[i] = 1f + grow * sel[i].value.coerceIn(0f, 1.2f); total += widths[i] }
        val free = width - gapPx * (labels.size - 1)
        var x = 0f
        for (i in labels.indices) { widths[i] = free * widths[i] / total; lefts[i] = x; x += widths[i] + gapPx }
    }

    override fun paint(c: Canvas) {
        val h = height.toFloat()
        layoutSegments()
        val innerBase = dp(Components.BUTTON_GROUP_INNER)
        for (i in labels.indices) {
            val s = sel[i].value.coerceIn(0f, 1.1f); val sp = s.coerceIn(0f, 1f)
            val pr = press[i].value
            val l = lefts[i]; val r = l + widths[i]
            val inner = innerBase + (h / 2 - innerBase) * sp - dp(4f) * pr
            val outer = h / 2
            val left = if (i == 0) outer else inner
            val right = if (i == labels.size - 1) outer else inner
            radii[0] = left; radii[1] = left; radii[2] = right; radii[3] = right; radii[4] = right; radii[5] = right; radii[6] = left; radii[7] = left
            rect.set(l, 0f, r, h)
            path.reset(); path.addRoundRect(rect, radii, Path.Direction.CW)
            paint.color = mix(mix(t.secondaryContainer, t.primary, sp), t.onSurface, 0.08f * pr)
            c.drawPath(path, paint)
            val fg = mix(t.onSecondaryContainer, t.onPrimary, sp)
            tp.color = fg
            val label = labels[i]
            val tw = tp.measureText(label)
            val check = dp(Components.BUTTON_GROUP_CHECK) * sp
            val cx = (l + r) / 2 + check / 2
            drawText(c, label, cx, h / 2)
            if (check > dp(1f)) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2f); paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                paint.color = fg
                val ix = cx - tw / 2 - dp(4f) - check / 2; val k = check * 0.33f
                path.reset(); path.moveTo(ix - k, h / 2); path.lineTo(ix - k * 0.2f, h / 2 + k * 0.75f); path.lineTo(ix + k, h / 2 - k * 0.7f)
                c.drawPath(path, paint)
                paint.style = Paint.Style.FILL
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        layoutSegments()
        var i = labels.size - 1
        for (k in labels.indices) if (e.x < lefts[k] + widths[k] + gapPx / 2) { i = k; break }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downIdx = i; press[i].to(1f, "keyDown"); invalidate() }
            MotionEvent.ACTION_UP -> {
                if (downIdx >= 0) press[downIdx].to(0f, "keyUp")
                if (downIdx == i && i != selected) { selected = i; haptic(); onSelect?.invoke(i) }
                downIdx = -1; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { if (downIdx >= 0) press[downIdx].to(0f, "keyUp"); downIdx = -1; invalidate() }
        }
        return true
    }
}

/**
 * Expressive slider: a 16 dp track split by a tall, thin handle with gaps around it. The handle narrows while dragged
 * and a value label rises above it.
 */
class MbSlider(context: Context, private val lo: Int, private val hi: Int, private val unit: String) : MbView(context) {
    var onChange: ((Int, Boolean) -> Unit)? = null   // value, final (finger lifted)
    var value = lo
        private set
    private val pos = Spring(0f)
    private val drag = Spring(0f)
    private var dragging = false

    init { tp.typeface = MbFont.get(context, 600, 40); tp.textSize = sp(13f); isClickable = true }

    fun setValue(v: Int, animate: Boolean = false) {
        value = v.coerceIn(lo, hi)
        val f = (value - lo).toFloat() / (hi - lo)
        if (animate) pos.to(f, "ui") else pos.snap(f)
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(56f).toInt())

    override fun step(dt: Float) = pos.step(dt) or drag.step(dt)

    private val trackL get() = dp(10f)
    private val trackR get() = width - dp(10f)

    override fun paint(c: Canvas) {
        val cy = height / 2f + dp(6f)
        val f = pos.value.coerceIn(0f, 1f)
        val hx = trackL + (trackR - trackL) * f
        val gap = dp(Components.SLIDER_GAP)
        val th = dp(Components.SLIDER_TRACK)
        val hw = dp(Components.SLIDER_HANDLE) - dp(Components.SLIDER_HANDLE - Components.SLIDER_HANDLE_DRAGGING) * drag.value
        paint.color = t.primary
        if (hx - gap - trackL > 0) {
            rect.set(trackL, cy - th / 2, hx - gap, cy + th / 2)
            c.drawRoundRect(rect, min(th / 2, rect.width() / 2), th / 2, paint)
        }
        paint.color = t.secondaryContainer
        if (trackR - (hx + gap) > 0) {
            rect.set(hx + gap, cy - th / 2, trackR, cy + th / 2)
            c.drawRoundRect(rect, min(th / 2, rect.width() / 2), th / 2, paint)
            paint.color = t.primary
            c.drawCircle(trackR - dp(8f), cy, dp(2f), paint)
        }
        paint.color = t.primary
        rect.set(hx - hw / 2, cy - dp(22f), hx + hw / 2, cy + dp(22f))
        c.drawRoundRect(rect, hw / 2, hw / 2, paint)
        val a = drag.value.coerceIn(0f, 1f)
        if (a > 0.02f) {
            val label = "$value$unit"
            val lw = tp.measureText(label) + dp(24f)
            val top = cy - dp(22f) - dp(8f) - dp(32f) * a
            rect.set(hx - lw / 2, top - dp(14f), hx + lw / 2, top + dp(14f))
            rect.offset((rect.left.coerceAtLeast(0f) - rect.left) + (min(rect.right, width.toFloat()) - rect.right), 0f)
            paint.color = (t.onSurface and 0x00FFFFFF) or ((255 * a).toInt() shl 24)
            c.drawRoundRect(rect, dp(14f), dp(14f), paint)
            tp.color = (t.surface and 0x00FFFFFF) or ((255 * a).toInt() shl 24)
            drawText(c, label, rect.centerX(), rect.centerY())
        }
    }

    private fun fromX(x: Float): Int {
        val f = ((x - trackL) / (trackR - trackL)).coerceIn(0f, 1f)
        return (lo + f * (hi - lo)).roundToInt()
    }

    private var downX = 0f
    private var downY = 0f
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop

    // A drag starts only once the finger clearly moves sideways, so vertical scrolling over the slider still scrolls.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY)) {
                    dragging = true; parent?.requestDisallowInterceptTouchEvent(true); drag.to(1f, "ui")
                }
                if (dragging) update(e.x, false)
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) { drag.to(1f, "ui"); update(e.x, false); drag.to(0f, "ui"); onChange?.invoke(value, true) }   // tap = jump
                else { dragging = false; drag.to(0f, "ui"); onChange?.invoke(value, true) }
            }
            MotionEvent.ACTION_CANCEL -> if (dragging) { dragging = false; drag.to(0f, "ui"); onChange?.invoke(value, true) }
        }
        invalidate()
        return true
    }

    private fun update(x: Float, final: Boolean) {
        val v = fromX(x)
        val f = (v - lo).toFloat() / (hi - lo)
        pos.to(f, "keyDown")
        if (v != value) {
            value = v
            if (Haptics.enabled && (v - lo) % max(1, (hi - lo) / 20) == 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onChange?.invoke(v, final)
        }
    }
}

/** A palette choice: three tones in a circle that morphs into a rounded square, with a check that pops in. */
class PaletteSwatch(context: Context, var colors: IntArray) : MbView(context) {
    private val selS = Spring(0f)
    private val press = Spring(0f)
    private val path = Path()
    var chosen = false
        set(v) { field = v; selS.to(if (v) 1f else 0f, "ui"); invalidate() }

    fun setInitial(v: Boolean) { chosen = v; selS.snap(if (v) 1f else 0f) }

    init { isClickable = true }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(Components.SWATCH).toInt(), dp(Components.SWATCH).toInt())

    override fun step(dt: Float) = selS.step(dt) or press.step(dt)

    override fun paint(c: Canvas) {
        val s = selS.value
        val size = width.toFloat()
        val inset = dp(6f) + dp(2f) * press.value
        rect.set(inset, inset, size - inset, size - inset)
        val r = rect.width() / 2 - (rect.width() / 2 - rect.width() * 0.3f) * s.coerceIn(0f, 1.2f)
        path.reset(); path.addRoundRect(rect, r, r, Path.Direction.CW)
        c.save(); c.clipPath(path)
        paint.color = colors[0]; c.drawRect(rect.left, rect.top, rect.right, rect.centerY(), paint)
        paint.color = colors[1]; c.drawRect(rect.left, rect.centerY(), rect.centerX(), rect.bottom, paint)
        paint.color = colors[2]; c.drawRect(rect.centerX(), rect.centerY(), rect.right, rect.bottom, paint)
        c.restore()
        if (s > 0.02f) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(Components.SWATCH_RING)
            paint.color = (t.primary and 0x00FFFFFF) or ((255 * s.coerceIn(0f, 1f)).toInt() shl 24)
            rect.inset(-dp(4f), -dp(4f)); c.drawRoundRect(rect, r + dp(4f), r + dp(4f), paint)
            paint.style = Paint.Style.FILL
            // check badge
            val br = dp(10f) * s
            val bx = size - dp(12f); val by = dp(12f)
            paint.color = t.primary; c.drawCircle(bx, by, br, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2f); paint.strokeCap = Paint.Cap.ROUND; paint.color = t.onPrimary
            val k = br * 0.45f
            path.reset(); path.moveTo(bx - k, by); path.lineTo(bx - k * 0.2f, by + k * 0.75f); path.lineTo(bx + k, by - k * 0.7f)
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> press.to(1f, "keyDown")
            MotionEvent.ACTION_UP -> { press.to(0f, "keyUp"); if (e.x in 0f..width.toFloat() && e.y in 0f..height.toFloat()) performClick() }
            MotionEvent.ACTION_CANCEL -> press.to(0f, "keyUp")
        }
        invalidate()
        return true
    }
}

/** An Expressive shape (cookie / clover / circle / rounded square) filled with one color; used behind icons and numbers. */
class ShapeBg(context: Context, private val lobes: Int, private val amp: Float, private val corner: Float = -1f) : MbView(context) {
    var color = 0
        set(v) { field = v; invalidate() }
    private val path = Path()
    private val spin = Spring(0f)

    /** A small turn and back, for a playful touch when the shape's state changes. */
    fun wiggle() { spin.snap(-0.12f); spin.to(0f, "ui"); invalidate() }

    override fun step(dt: Float) = spin.step(dt)

    override fun paint(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = color
        c.save()
        c.rotate(spin.value * 180f / PI.toFloat(), w / 2, h / 2)
        when {
            corner >= 0f -> { rect.set(0f, 0f, w, h); c.drawRoundRect(rect, dp(corner), dp(corner), paint) }
            lobes <= 0 -> c.drawCircle(w / 2, h / 2, min(w, h) / 2, paint)
            else -> { MbShapes.polar(path, w / 2, h / 2, min(w, h) / 2, lobes, amp); c.drawPath(path, paint) }
        }
        c.restore()
    }
}


/**
 * Spring preview (the same as materialArchive's): a 48 dp primary ball on a 64 dp pill; a tap sends it to the other
 * end with the "ui" spring, its corners tightening on the way. Follows the motion level (Mati = it jumps).
 */
class SpringPreview(context: Context) : MbView(context) {
    private val pos = Spring(0f)
    private var at = 0f

    init { isClickable = true; contentDescription = "Coba pegas" }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(Components.PREVIEW_HEIGHT).toInt())

    override fun step(dt: Float) = pos.step(dt)

    override fun paint(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = t.surfaceHigh
        rect.set(0f, 0f, w, h); c.drawRoundRect(rect, h / 2, h / 2, paint)
        val pad = (h - dp(Components.PREVIEW_BALL)) / 2
        val ball = dp(Components.PREVIEW_BALL)
        val p = pos.value
        val x = pad + (w - 2 * pad - ball) * p
        val corner = dp(Components.PREVIEW_CORNER) + (dp(Components.PREVIEW_CORNER_MOVED) - dp(Components.PREVIEW_CORNER)) * p.coerceIn(0f, 1f)
        paint.color = t.primary
        rect.set(x, pad, x + ball, pad + ball); c.drawRoundRect(rect, corner, corner, paint)
    }

    override fun performClick(): Boolean {
        super.performClick()
        at = 1f - at
        if (Motion.level == Motion.OFF) pos.snap(at) else pos.to(at, "ui")
        haptic(); invalidate()
        return true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
        return true
    }
}
