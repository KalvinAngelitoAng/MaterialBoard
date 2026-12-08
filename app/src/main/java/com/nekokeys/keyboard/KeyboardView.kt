package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SparseArray
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One custom View draws every key. No view per key and no allocation in onDraw or the touch paths.
 *
 * materialBoard look (Material 3 Expressive): letter keys on surface-container-highest, function keys on
 * secondary-container with larger corners, enter on primary, a pill-shaped space bar, shift on tertiary when on.
 *
 * Motion: each key has two springs (scale and "pressed" 0..1, which also morphs its corners toward a pill and its color
 * toward primary). One shared preview bubble rises out of the pressed key and glides to the next key when the finger
 * slides. The space label rolls like an odometer when the language changes, and shift pops when toggled.
 * Spring settings come from [Motion] (user-tunable); the view redraws only while something is still moving.
 */
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onChar(s: String)
        fun onDelete()
        fun onEnter()
        fun onCursorMove(delta: Int)
        fun onEmoji()
        fun onLanguage()
        fun onSwitchKeyboard()
        fun onShiftTapped()
        fun onDeleteSwipe(words: Int)
        fun onDeleteSwipeEnd()
        fun onGlide(xs: FloatArray, ys: FloatArray, n: Int)
    }

    private class Cell(val key: Key, val hit: RectF, val draw: RectF, val fn: Boolean) {
        val scale = Spring(1f)
        val press = Spring(0f)
    }
    private class Ptr(val id: Int, val startCell: Cell, val x0: Float, val y0: Float) {
        var cell = startCell
        var lastX = x0
        var lx = x0          // position of the previous MOVE, to spot jumps
        var ly = y0
        var spaceAcc = 0f
        var consumed = false
        var swiping = false
        var words = 0
        var gliding = false
        var lp: Runnable? = null
        var rep: Runnable? = null
    }

    var listener: Listener? = null
    var shift = 0 // 0 off, 1 once, 2 caps lock
        set(v) {
            if (field != v) { shiftPop.snap(0.86f); shiftPop.to(1f, "caps"); capsBar.to(if (v == 2) 1f else 0f, "caps") }
            field = v; invalidate()
        }
    var page = Page.LETTERS
        set(v) { field = v; rebuild() }
    var langLabel = "EN • ID"
        set(v) {
            if (v != field && width > 0 && Motion.level != Motion.OFF) { oldLang = field; roll.snap(0f); roll.to(1f, "lang") }
            field = v; invalidate()
        }
    var transparentBg = false
        set(v) { field = v; invalidate() }
    /** Japanese QWERTY: ー and 、。 keys, あいう on the symbol pages, no glide typing. */
    var japanese = false
        set(v) { if (field != v) { field = v; rebuild() } }
    /** Text on the enter key instead of the arrow (確定 while composing Japanese), null = arrow. */
    var enterLabel: String? = null
        set(v) { if (field != v) { field = v; invalidate() } }

    private var theme: KbTheme = PALETTES[0].light
    private var keyDp = 54
    private var shape = 0
    private var haptics = true
    private var popups = true
    private var numberRow = false
    private var glideOn = true
    private var rows: List<List<Key>> = Layouts.letters(false)

    private val dens = resources.displayMetrics.density
    private val cells = ArrayList<Cell>()
    private val ptrs = SparseArray<Ptr>()
    private val ui = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val ip = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fm = Paint.FontMetrics()
    private val rect = RectF()
    private var lastShiftTap = 0L
    private val clock = FrameClock()

    private var fLetter = MbFont.get(context, 500, 40)
    private var fFn = MbFont.get(context, 600, 60)
    private var fBubble = MbFont.get(context, 600, 60)

    // shared animated state
    private val shiftPop = Spring(1f)
    private val capsBar = Spring(0f)
    private val roll = Spring(1f)
    private var oldLang = ""
    private val bubX = Spring(0f)
    private val bubY = Spring(0f)
    private val bubA = Spring(0f)
    private var bubLabel = ""
    private var bubCell: Cell? = null
    private val altA = Spring(0f)

    private var popupItems: List<String>? = null
    private var popupPtr = -1
    private var popupSel = 0
    private var popupLeft = 0f
    private var popupItemW = 0f
    private var popupCell: Cell? = null

    // glide typing
    private val maxG = 400
    private val gx = FloatArray(maxG)
    private val gy = FloatArray(maxG)
    private var gn = 0
    private var trailEnd = 0L
    private val trailPath = Path()
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init { isHapticFeedbackEnabled = true }

    private fun dp(v: Float) = v * dens
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
    // same geometry as NekoKeys: keys reach the sides (2.5 dp inset), 6 dp above and below the rows
    private val padX get() = 0f
    private val padTop get() = dp(6f)
    private val padBottom get() = dp(6f)

    fun apply(p: Prefs) {
        Motion.load(p)
        theme = themeOf(p)
        keyDp = p.keyHeight
        shape = p.keyShape.coerceIn(0, 2)
        haptics = p.haptics
        popups = p.popups
        numberRow = p.numberRow
        glideOn = p.glide
        rebuild()
    }

    /** Use a scheme directly (settings preview). */
    fun applyTheme(t: KbTheme) { theme = t; invalidate() }

    private fun rebuild() {
        rows = when (page) {
            Page.SYM1 -> Layouts.symbols1(japanese)
            Page.SYM2 -> Layouts.symbols2(japanese)
            Page.NUMPAD -> Layouts.numpad(japanese)
            else -> if (japanese) Layouts.lettersJa(numberRow) else Layouts.letters(numberRow)
        }
        popupItems = null; popupPtr = -1; ptrs.clear(); bubA.snap(0f); bubCell = null
        layoutKeys()
        requestLayout()
        invalidate()
    }

    fun desiredHeight(): Int {
        val maxRows = if (numberRow) 5 else 4
        return (maxRows * dp(keyDp.toFloat()) + padTop + padBottom).toInt()
    }

    fun unitWidth() = (width - 2 * padX) / 10f

    /** Pixel centre of every letter key a..z (NaN when the current page has no such key). */
    fun fillLetterCenters(xs: FloatArray, ys: FloatArray) {
        java.util.Arrays.fill(xs, Float.NaN)
        java.util.Arrays.fill(ys, Float.NaN)
        for (cell in cells) if (cell.key.letter) {
            val i = cell.key.label[0] - 'a'
            xs[i] = cell.hit.centerX()
            ys[i] = cell.hit.centerY()
        }
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), desiredHeight())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { layoutKeys() }

    private fun isFnChar(k: Key, rowIdx: Int, rowCount: Int): Boolean =
        k.kind == Kind.CHAR && rowIdx == rowCount - 1 && page != Page.NUMPAD && k.label in FN_CHARS

    private fun layoutKeys() {
        cells.clear()
        if (width <= 0) return
        val unit = (width - 2 * padX) / 10f
        val maxRows = if (numberRow) 5 else 4
        val cellH = maxRows * dp(keyDp.toFloat()) / rows.size
        rows.forEachIndexed { r, row ->
            var x = padX
            val top = padTop + r * cellH
            for (k in row) {
                val w = unit * k.weight
                val hit = RectF(x, top, x + w, top + cellH)
                val d = RectF(hit)
                d.inset(dp(2.5f), dp(3f))
                val fn = k.kind != Kind.CHAR && k.kind != Kind.SPACE && k.kind != Kind.SPACER || isFnChar(k, r, rows.size)
                cells.add(Cell(k, hit, d, fn))
                x += w
            }
        }
        // the first and last key of each row reach the edge for touch
        for (c in cells) {
            if (c.hit.left <= padX + 0.5f) c.hit.left = 0f
            if (c.hit.right >= width - padX - 0.5f) c.hit.right = width.toFloat()
        }
    }

    // ---------- drawing ----------

    private fun text(c: Canvas, s: String, cx: Float, cy: Float, size: Float, color: Int, alpha: Float = 1f) {
        tp.textSize = sp(size)
        tp.color = if (alpha >= 1f) color else (color and 0x00FFFFFF) or ((Color.alpha(color) * alpha).toInt().coerceIn(0, 255) shl 24)
        tp.getFontMetrics(fm)
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, tp)
    }

    private fun display(k: Key): String =
        if (page == Page.LETTERS && shift != 0 && k.letter) k.upper else k.label

    private fun baseRadius(cell: Cell): Float = when {
        cell.key.kind == Kind.SPACE -> cell.draw.height() / 2f
        cell.fn || cell.key.kind == Kind.ENTER -> dp(if (shape == 1) 8f else 16f)
        else -> dp(if (shape == 1) 6f else 12f)
    }

    private fun withAlpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((Color.alpha(c) * a).toInt().coerceIn(0, 255) shl 24)

    private fun stepAll(dt: Float): Boolean {
        var moving = false
        val px = dp(1f)
        for (cell in cells) {
            if (cell.scale.step(dt)) moving = true
            if (cell.press.step(dt)) moving = true
        }
        if (shiftPop.step(dt)) moving = true
        if (capsBar.step(dt)) moving = true
        if (roll.step(dt)) moving = true
        if (bubX.step(dt, px)) moving = true
        if (bubY.step(dt, px)) moving = true
        if (bubA.step(dt)) moving = true
        if (altA.step(dt)) moving = true
        return moving
    }

    override fun onDraw(c: Canvas) {
        val moving = stepAll(clock.tick())
        // drawRect, not drawColor: the parents do not clip (so the key bubble can rise over the suggestion bar),
        // and drawColor would paint the whole unclipped area, covering the bar
        if (!transparentBg) { paint.color = theme.surfaceContainer; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint) }
        val t = theme
        for (cell in cells) {
            val k = cell.key
            if (k.kind == Kind.SPACER) continue
            val p = cell.press.value.coerceIn(0f, 1.2f)
            val shiftOn = k.kind == Kind.SHIFT && shift != 0
            var bg: Int; var fg: Int
            when {
                k.kind == Kind.ENTER -> { bg = t.primary; fg = t.onPrimary }
                shiftOn -> { bg = t.tertiaryContainer; fg = t.onTertiaryContainer }
                cell.fn -> { bg = t.secondaryContainer; fg = t.onSecondaryContainer }
                k.kind == Kind.SPACE -> { bg = t.surfaceHighest; fg = t.onSurfaceVariant }
                shape == 2 -> { bg = 0; fg = t.onSurface }
                else -> { bg = t.surfaceHighest; fg = t.onSurface }
            }
            val pc = p.coerceIn(0f, 1f)
            // pressed: letters turn primary, other keys darken a little toward their text color
            if (k.kind == Kind.CHAR && !cell.fn) {
                val from = if (bg == 0) withAlpha(t.primary, 0f) else bg
                bg = mix(from, t.primary, pc); fg = mix(fg, t.onPrimary, pc)
            } else if (bg != 0) bg = mix(bg, fg, 0.14f * pc)
            if (transparentBg && bg != 0 && k.kind != Kind.ENTER) bg = withAlpha(bg, 0.84f)

            val s = cell.scale.value * (if (k.kind == Kind.SHIFT) shiftPop.value else 1f)
            val cx = cell.draw.centerX(); val cy = cell.draw.centerY()
            c.save()
            if (abs(s - 1f) > 0.001f) c.scale(s, s, cx, cy)
            if (Color.alpha(bg) > 0) {
                val r0 = baseRadius(cell)
                val r = r0 + (cell.draw.height() / 2f - r0) * pc
                paint.color = bg
                c.drawRoundRect(cell.draw, r, r, paint)
            }
            val isz = dp(9f)
            when (k.kind) {
                Kind.CHAR -> {
                    val digit = k.label[0].isDigit()
                    val size = when {
                        page == Page.NUMPAD && digit -> 28f
                        page == Page.NUMPAD -> 20f
                        page == Page.LETTERS && digit -> 18f
                        k.label.length > 1 -> 16f
                        cell.fn -> 20f
                        else -> 22f
                    }
                    tp.typeface = if (cell.fn) fFn else fLetter
                    text(c, display(k), cx, cy, size, if (page == Page.LETTERS && digit && pc < 0.5f) t.onSurfaceVariant else fg)
                    val h = k.hint
                    if (h != null && page == Page.LETTERS) {
                        tp.typeface = fFn
                        text(c, h, cell.draw.right - dp(7f), cell.draw.top + dp(10f), 10f, mix(t.onSurfaceVariant, fg, pc))
                    }
                }
                Kind.SHIFT -> {
                    ip.color = fg
                    Icons.shift(c, cx, cy - dp(1f) * capsBar.value, isz, ip, shiftOn, false)
                    val bw = dp(14f) * capsBar.value.coerceIn(0f, 1.3f)
                    if (bw > 0.5f) { paint.color = fg; rect.set(cx - bw / 2, cy + isz * 1.25f, cx + bw / 2, cy + isz * 1.25f + dp(2f)); c.drawRoundRect(rect, dp(1f), dp(1f), paint) }
                }
                Kind.DELETE -> { ip.color = fg; Icons.backspace(c, cx, cy, isz, ip) }
                Kind.EMOJI -> { ip.color = fg; Icons.face(c, cx, cy, isz * 1.05f, ip) }
                Kind.ENTER -> {
                    val el = enterLabel
                    if (el != null) { tp.typeface = fFn; text(c, el, cx, cy, 15f, fg) }
                    else { ip.color = fg; Icons.enter(c, cx - dp(2f) * pc, cy, isz, ip) }
                }
                Kind.MODE -> {
                    tp.typeface = fFn
                    if (k.label == "1234") {
                        text(c, "12", cx, cy - dp(7f), 13f, fg)
                        text(c, "34", cx, cy + dp(7f), 13f, fg)
                    } else text(c, k.label, cx, cy, 14f, fg)
                }
                Kind.SPACE -> {
                    if (k.weight < 2f) { ip.color = fg; Icons.spaceSym(c, cx, cy, dp(7f), ip) }
                    else drawSpaceLabel(c, cell, fg)
                }
                else -> {}
            }
            c.restore()
        }
        val items = popupItems
        if (items != null) drawAltPopup(c, items)
        else drawBubble(c)
        drawTrail(c)
        if (moving) postInvalidateOnAnimation() else clock.reset()
        // the bubble / long-press popup can be drawn above this view: let the parent repaint that area too
        val outside = bubA.value > 0.01f || altA.value > 0.01f || popupItems != null
        if (outside || drewOutside) (parent as? View)?.invalidate()
        drewOutside = outside
    }

    private var drewOutside = false

    /** The language name on the space bar; when it changes the old name rolls up and the new one rolls in. */
    private fun drawSpaceLabel(c: Canvas, cell: Cell, fg: Int) {
        tp.typeface = fFn
        val cx = cell.draw.centerX(); val cy = cell.draw.centerY()
        val r = roll.value
        if (r >= 0.999f || oldLang.isEmpty()) { text(c, langLabel, cx, cy, 14f, fg); return }
        c.save()
        c.clipRect(cell.draw)
        val dy = cell.draw.height() * 0.62f
        text(c, oldLang, cx, cy - dy * r, 14f, fg, (1f - r).coerceIn(0f, 1f))
        text(c, langLabel, cx, cy + dy * (1f - r), 14f, fg, r.coerceIn(0f, 1f))
        c.restore()
    }

    private fun drawBubble(c: Canvas) {
        val a = bubA.value
        if (a <= 0.01f || bubLabel.isEmpty()) return
        val cell = bubCell ?: return
        val kw = cell.draw.width(); val kh = cell.draw.height()
        val bw = max(dp(52f), kw * 1.45f); val bh = kh * 1.36f
        val cx = bubX.value.coerceIn(bw / 2, width - bw / 2)
        val bottom = bubY.value + dp(8f)
        val lift = (1f - a.coerceIn(0f, 1f)) * dp(14f)
        val sc = 0.55f + 0.45f * a
        c.save()
        c.translate(0f, lift)
        c.scale(sc, sc, cx, bottom)
        rect.set(cx - bw / 2, bottom - bh, cx + bw / 2, bottom)
        paint.color = withAlpha(0x33000000, a.coerceIn(0f, 1f))
        rect.offset(0f, dp(2f)); c.drawRoundRect(rect, dp(20f), dp(20f), paint); rect.offset(0f, -dp(2f))
        paint.color = withAlpha(theme.primary, a.coerceIn(0f, 1f))
        c.drawRoundRect(rect, dp(20f), dp(20f), paint)
        tp.typeface = fBubble
        text(c, bubLabel, cx, rect.centerY() - dp(3f), 28f, theme.onPrimary, a.coerceIn(0f, 1f))
        c.restore()
    }

    private fun drawTrail(c: Canvas) {
        if (gn < 2) return
        val active = isGliding()
        val alpha = if (active) 210 else {
            val el = SystemClock.uptimeMillis() - trailEnd
            if (el >= 220) { gn = 0; 0 } else (210 * (1f - el / 220f)).toInt()
        }
        if (alpha <= 0) return
        trailPath.reset()
        trailPath.moveTo(gx[0], gy[0])
        for (i in 1 until gn) trailPath.lineTo(gx[i], gy[i])
        trailPaint.strokeWidth = dp(6f)
        trailPaint.color = (theme.primary and 0x00FFFFFF) or (alpha shl 24)
        c.drawPath(trailPath, trailPaint)
        if (!active) postInvalidateOnAnimation()
    }

    private fun drawAltPopup(c: Canvas, items: List<String>) {
        val cell = popupCell ?: return
        val a = altA.value
        val h = cell.draw.height() * 1.05f
        val top = max(dp(4f), cell.draw.top - h - dp(10f))
        val sc = 0.85f + 0.15f * a
        c.save()
        c.scale(sc, sc, cell.draw.centerX(), cell.draw.top)
        rect.set(popupLeft - dp(6f), top - dp(6f), popupLeft + items.size * popupItemW + dp(6f), top + h + dp(6f))
        paint.color = withAlpha(0x33000000, a.coerceIn(0f, 1f)); rect.offset(0f, dp(2f)); c.drawRoundRect(rect, dp(22f), dp(22f), paint); rect.offset(0f, -dp(2f))
        paint.color = withAlpha(theme.surfaceHighest, a.coerceIn(0f, 1f))
        c.drawRoundRect(rect, dp(22f), dp(22f), paint)
        tp.typeface = fLetter
        items.forEachIndexed { i, s ->
            rect.set(popupLeft + i * popupItemW + dp(2f), top, popupLeft + (i + 1) * popupItemW - dp(2f), top + h)
            if (i == popupSel) {
                paint.color = withAlpha(theme.primary, a.coerceIn(0f, 1f))
                c.drawRoundRect(rect, h / 2f, h / 2f, paint)
            }
            text(c, s, rect.centerX(), rect.centerY(), 22f, if (i == popupSel) theme.onPrimary else theme.onSurface, a.coerceIn(0f, 1f))
        }
        c.restore()
    }

    private fun isGliding(): Boolean {
        for (i in 0 until ptrs.size()) if (ptrs.valueAt(i).gliding) return true
        return false
    }

    // ---------- press visuals ----------

    private fun pressOn(cell: Cell) {
        cell.scale.to(0.92f, "keyDown")
        cell.press.to(1f, "keyDown")
        if (popups && cell.key.kind == Kind.CHAR && !cell.fn && page != Page.NUMPAD) showBubble(cell)
        invalidate()
    }

    private fun pressOff(cell: Cell) {
        cell.scale.to(1f, "keyUp")
        cell.press.to(0f, "keyUp")
        if (bubCell === cell) hideBubble()
        invalidate()
    }

    private fun showBubble(cell: Cell) {
        bubLabel = display(cell.key)
        val x = cell.draw.centerX(); val y = cell.draw.top
        if (bubA.value < 0.05f || bubCell == null) { bubX.snap(x); bubY.snap(y); bubA.snap(0f) }
        else { bubX.to(x, "bubble"); bubY.to(y, "bubble") }
        bubCell = cell
        bubA.to(1f, "bubble")
    }

    private fun hideBubble() {
        bubA.to(0f, 900f, 60f)
        bubCell?.let { if (Motion.level == Motion.OFF) bubCell = null }
    }

    // ---------- touch ----------

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // a first finger while pointers are still recorded means an UP never arrived: drop them (and their repeats)
                if (e.actionMasked == MotionEvent.ACTION_DOWN && ptrs.size() > 0) cancelAll()
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun cellAt(x: Float, y: Float): Cell? {
        if (cells.isEmpty()) return null
        val yy = y.coerceIn(cells.first().hit.top, cells.last().hit.bottom - 1f)
        val xx = x.coerceIn(0f, width - 1f)
        for (cell in cells) if (cell.key.kind != Kind.SPACER && cell.hit.contains(xx, yy)) return cell
        // gaps (half-key spacers at row ends) go to the nearest key in that row
        var best: Cell? = null; var bd = Float.MAX_VALUE
        for (cell in cells) if (cell.key.kind != Kind.SPACER && yy >= cell.hit.top && yy < cell.hit.bottom) {
            val d = abs(cell.hit.centerX() - xx); if (d < bd) { bd = d; best = cell }
        }
        return best
    }

    private fun haptic() { if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    private fun down(id: Int, x: Float, y: Float) {
        val cell = cellAt(x, y) ?: return
        ptrs.get(id)?.let { cancelCallbacks(it); pressOff(it.cell) }
        val p = Ptr(id, cell, x, y)
        ptrs.put(id, p)
        haptic()
        pressOn(cell)
        if (cell.key.kind == Kind.DELETE) {
            listener?.onDelete()
            var interval = 90L
            val r = object : Runnable {
                override fun run() {
                    // only while this finger is really still down on a visible keyboard
                    if (ptrs.get(p.id) !== p || p.rep !== this || !isShown || !isAttachedToWindow) { if (p.rep === this) p.rep = null; return }
                    listener?.onDelete()
                    if (haptics && interval > 50) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    interval = max(35L, interval - 6)
                    ui.postDelayed(this, interval)
                }
            }
            p.rep = r
            ui.postDelayed(r, 400L)
        } else {
            scheduleLong(p)
        }
    }

    private fun scheduleLong(p: Ptr) {
        val k = p.cell.key
        if (k.kind == Kind.SPACE || k.kind == Kind.EMOJI || (k.kind == Kind.CHAR && k.alts.isNotEmpty())) {
            val r = Runnable { p.lp = null; onLong(p) }
            p.lp = r
            ui.postDelayed(r, 380L)
        }
    }

    private fun onLong(p: Ptr) {
        val k = p.cell.key
        when (k.kind) {
            Kind.SPACE -> { p.consumed = true; haptic(); listener?.onLanguage(); return }
            Kind.EMOJI -> { p.consumed = true; haptic(); listener?.onSwitchKeyboard(); return }
            else -> {}
        }
        p.consumed = true
        val upper = shift != 0 && page == Page.LETTERS
        val items = k.alts.map { if (upper) it.uppercase() else it }
        popupItems = items
        popupPtr = p.id
        popupCell = p.cell
        popupSel = 0
        popupItemW = max(p.cell.draw.width(), dp(40f))
        popupLeft = (p.cell.draw.centerX() - items.size * popupItemW / 2)
            .coerceIn(dp(6f), max(dp(6f), width - items.size * popupItemW - dp(6f)))
        bubA.snap(0f)
        altA.snap(0f); altA.to(1f, "bubble")
        haptic()
        invalidate()
    }

    private fun addGlidePoint(x: Float, y: Float) {
        if (gn >= maxG) return
        if (gn > 0) {
            val dx = x - gx[gn - 1]
            val dy = y - gy[gn - 1]
            if (dx * dx + dy * dy < dp(3f) * dp(3f)) return
        }
        gx[gn] = x
        gy[gn] = y
        gn++
    }

    private fun startGlide(p: Ptr, x: Float, y: Float) {
        cancelCallbacks(p)
        pressOff(p.cell)
        hideBubble()
        p.gliding = true
        p.consumed = true
        gn = 0
        addGlidePoint(p.x0, p.y0)
        addGlidePoint(x, y)
        invalidate()
    }

    private fun finishGlide() {
        trailEnd = SystemClock.uptimeMillis()
        val n = gn
        if (n >= 4) listener?.onGlide(gx, gy, n)
        if (shift == 1) shift = 0
        postInvalidateOnAnimation()
    }

    private fun move(id: Int, x: Float, y: Float) {
        val p = ptrs.get(id) ?: return
        val items = popupItems
        if (popupPtr == id && items != null) {
            val s = ((x - popupLeft) / popupItemW).toInt().coerceIn(0, items.size - 1)
            if (s != popupSel) { popupSel = s; haptic(); invalidate() }
            return
        }
        if (p.gliding) { addGlidePoint(x, y); invalidate(); return }
        // A finger cannot travel this far between two touch events. When two quick taps on different keys
        // (Q then backspace) come so close that the screen reports them as one finger "jumping", treat it as
        // what it was: the first tap ends where it was and a new tap starts at the new place.
        val jx = x - p.lx
        val jy = y - p.ly
        val jump = if (p.cell.key.kind == Kind.DELETE) dp(36f) else dp(64f)   // backspace: even a jump to the next key
        if (jx * jx + jy * jy > jump * jump) {
            if (p.swiping) { p.words = 0; listener?.onDeleteSwipe(0) }   // never delete words because of a jump
            up(id, p.lx, p.ly)
            down(id, x, y)
            return
        }
        p.lx = x
        p.ly = y
        val k = p.cell.key
        when (k.kind) {
            Kind.SPACE -> { // swipe on spacebar = move cursor
                p.spaceAcc += x - p.lastX
                p.lastX = x
                val step = dp(14f)
                while (abs(p.spaceAcc) >= step) {
                    p.lp?.let { ui.removeCallbacks(it) }
                    p.lp = null
                    val d = if (p.spaceAcc > 0) 1 else -1
                    p.spaceAcc -= d * step
                    p.consumed = true
                    if (haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    listener?.onCursorMove(d)
                }
            }
            Kind.DELETE -> { // swipe left on backspace = delete word by word
                val dx = p.x0 - x
                // only a sideways drag along the bottom rows counts; a finger that wanders up into the letters does not
                val offRow = abs(y - p.y0) > p.startCell.hit.height() * 1.2f
                val w = if (offRow || dx < dp(18f)) 0 else ((dx - dp(18f)) / dp(40f)).toInt() + 1
                if (w > 0 && !p.swiping) {
                    p.swiping = true
                    p.rep?.let { ui.removeCallbacks(it) }
                    p.rep = null
                }
                if (p.swiping && w != p.words) {
                    p.words = w
                    haptic()
                    listener?.onDeleteSwipe(w)
                }
            }
            Kind.CHAR -> {
                if (glideOn && !japanese && page == Page.LETTERS && p.startCell.key.letter) {
                    val dx = x - p.x0
                    val dy = y - p.y0
                    val th = dp(24f)
                    if (dx * dx + dy * dy > th * th) { startGlide(p, x, y); return }
                }
                val c = cellAt(x, y)
                if (c != null && c !== p.cell && c.key.kind == Kind.CHAR) {
                    cancelCallbacks(p)
                    pressOff(p.cell)
                    p.cell = c
                    p.consumed = false
                    pressOn(c)          // the bubble glides from the old key to this one
                    scheduleLong(p)
                }
            }
            else -> {}
        }
    }

    private fun emit(s: String) {
        if (shift == 1) shift = 0
        listener?.onChar(s)
    }

    private fun up(id: Int, x: Float, y: Float) {
        val p = ptrs.get(id) ?: return
        ptrs.remove(id)
        cancelCallbacks(p)
        pressOff(p.cell)
        if (p.gliding) {
            addGlidePoint(x, y)
            finishGlide()
            invalidate()
            return
        }
        val items = popupItems
        if (popupPtr == id && items != null) {
            val s = items[popupSel]
            popupItems = null
            popupPtr = -1
            popupCell = null
            emit(s)
            invalidate()
            return
        }
        if (p.swiping) {
            listener?.onDeleteSwipeEnd()
            return
        }
        if (!p.consumed) {
            val k = p.cell.key
            when (k.kind) {
                Kind.CHAR -> emit(display(k))
                Kind.SPACE -> emit(" ")
                Kind.ENTER -> listener?.onEnter()
                Kind.EMOJI -> listener?.onEmoji()
                Kind.SHIFT -> {
                    listener?.onShiftTapped()
                    val now = SystemClock.uptimeMillis()
                    shift = when {
                        shift == 2 -> 0
                        shift == 1 && now - lastShiftTap < 320 -> 2
                        shift == 1 -> 0
                        else -> 1
                    }
                    lastShiftTap = now
                }
                Kind.MODE -> { shift = 0; page = k.target }
                else -> {}
            }
        }
    }

    private fun cancelCallbacks(p: Ptr) {
        p.lp?.let { ui.removeCallbacks(it) }
        p.rep?.let { ui.removeCallbacks(it) }
        p.lp = null
        p.rep = null
    }

    /** Forgets every finger and stops key repeat (keyboard hidden, panel opened, field changed). */
    fun cancelTouches() = cancelAll()

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) cancelAll()
    }

    private fun cancelAll() {
        for (i in 0 until ptrs.size()) { val p = ptrs.valueAt(i); cancelCallbacks(p); pressOff(p.cell) }
        ptrs.clear()
        popupItems = null
        popupPtr = -1
        popupCell = null
        bubA.snap(0f)
        gn = 0
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    private companion object {
        val FN_CHARS = setOf(",", ".", "、", "。", "<", ">")
    }
}
