package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.text.TextPaint
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * The three word suggestions above the keys. The emphasized slot (what space will do) sits on a tonal pill that
 * glides and stretches to the next emphasized word with a spring; words that change rise into place one after the
 * other. Tapping a slot squeezes it a little before the word goes in.
 */
class SuggStrip(context: Context) : View(context) {

    var onPick: ((Int) -> Unit)? = null

    private val dens = resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16.5f, resources.displayMetrics)
    }
    private val baseSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16.5f, resources.displayMetrics)
    private val fReg = MbFont.get(context, 400)
    private val fEmph = MbFont.get(context, 600, 30)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val fm = Paint.FontMetrics()
    private val clock = FrameClock()

    private val texts = arrayOfNulls<String>(3)
    private val shown = arrayOf("", "", "")
    private val enterAt = LongArray(3)
    private var emph = 1
    private var literal = -1
    private val pillX = Spring(0f)
    private val pillW = Spring(0f)
    private val tapScale = arrayOf(Spring(1f), Spring(1f), Spring(1f))
    private var pressed = -1

    private var colText = Color.BLACK
    private var colEmph = Color.BLACK
    private var colPill = Color.LTGRAY

    fun setColors(t: KbTheme) { colText = t.onSurface; colEmph = t.onPrimaryContainer; colPill = t.primaryContainer; invalidate() }

    /** [vals]: the three slots. [emphIdx]: slot on the pill (-1 none). [literalIdx]: slot shown in quotes (-1 none). */
    fun set(vals: Array<String?>, emphIdx: Int, literalIdx: Int) {
        val now = System.nanoTime()
        var order = 0
        for (i in 0..2) {
            val v = vals[i] ?: ""
            val label = if (i == literalIdx && v.isNotEmpty()) "“$v”" else v
            texts[i] = vals[i]
            if (label != shown[i]) { shown[i] = label; enterAt[i] = now + order * 28_000_000L; order++ }
        }
        emph = if (emphIdx in 0..2 && shown[emphIdx].isNotEmpty()) emphIdx else -1
        literal = literalIdx
        retargetPill(width == 0)
        invalidate()
    }

    fun clear() = set(arrayOfNulls(3), -1, -1)

    val values: Array<String?> get() = texts.copyOf()

    private fun slotW() = width / 3f

    private fun retargetPill(snap: Boolean) {
        if (width == 0) return
        if (emph < 0) { pillW.to(0f, "pill"); return }
        tp.typeface = fEmph
        tp.textSize = baseSize
        val w = minOf(slotW() - dp(8f), tp.measureText(shown[emph]) + dp(32f)).coerceAtLeast(dp(56f))
        val x = slotW() * emph + slotW() / 2f
        if (snap) { pillX.snap(x); pillW.snap(w); return }
        if (pillW.value < 1f) pillX.snap(x) else pillX.to(x, "pill")   // from nothing: grow in place
        pillW.to(w, "pill")
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { retargetPill(true) }

    override fun onDraw(c: Canvas) {
        val dt = clock.tick()
        c.clipRect(0, 0, width, height)
        var moving = pillX.step(dt, dp(1f)) or pillW.step(dt, dp(1f))
        for (s in tapScale) if (s.step(dt)) moving = true
        val h = height.toFloat()
        val pw = pillW.value
        if (pw > 1f) {
            val ph = dp(40f).coerceAtMost(h)
            rect.set(pillX.value - pw / 2, (h - ph) / 2, pillX.value + pw / 2, (h + ph) / 2)
            paint.color = colPill
            c.drawRoundRect(rect, ph / 2, ph / 2, paint)
        }
        val now = System.nanoTime()
        val k = Motion.k("pill"); val d = Motion.d("pill")
        val settle = Motion.settleTime(k, d)
        for (i in 0..2) {
            val s = shown[i]
            if (s.isEmpty()) continue
            val t = (now - enterAt[i]) / 1e9f
            val e = if (enterAt[i] == 0L) 1f else Motion.stepResponse(t, k, d)
            if (t < settle) moving = true
            val isEmph = i == emph
            tp.typeface = if (isEmph) fEmph else fReg
            val col = if (isEmph) colEmph else colText
            val a = e.coerceIn(0f, 1f)
            tp.color = (col and 0x00FFFFFF) or ((255 * a).toInt() shl 24)
            val label = fit(s, if (isEmph) slotW() - dp(28f) else slotW() - dp(14f))
            tp.getFontMetrics(fm)
            val cx = slotW() * i + slotW() / 2f
            val cy = h / 2f + (1f - e) * h * 0.45f
            val sc = tapScale[i].value
            c.save()
            if (sc != 1f) c.scale(sc, sc, cx, h / 2f)
            c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, tp)
            c.restore()
        }
        if (moving) postInvalidateOnAnimation() else clock.reset()
    }

    /**
     * Makes [s] fit [maxW] with the current typeface: first the text gets smaller (down to 70 %), so long words such as
     * "Aggressively" are shown whole; only a word that still does not fit is shortened, in the middle, so its ending,
     * where similar suggestions differ, stays visible ("Aggre…ssively"). Leaves tp.textSize set for drawing.
     */
    private fun fit(s: String, maxW: Float): String {
        tp.textSize = baseSize
        val w = tp.measureText(s)
        if (w <= maxW) return s
        tp.textSize = (baseSize * maxW / w).coerceAtLeast(baseSize * 0.7f)
        if (tp.measureText(s) <= maxW) return s
        return TextUtils.ellipsize(s, tp, maxW, TextUtils.TruncateAt.MIDDLE).toString()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = (e.x / slotW()).toInt().coerceIn(0, 2)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (shown[i].isEmpty()) return false
                pressed = i; tapScale[i].to(0.9f, "keyDown"); invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val p = pressed; pressed = -1
                if (p >= 0) {
                    tapScale[p].to(1f, "keyUp")
                    if (p == i) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (p != emph && shown[p].isNotEmpty()) { emph = p; retargetPill(false) }
                        onPick?.invoke(p)
                    }
                    invalidate()
                }
            }
            MotionEvent.ACTION_CANCEL -> { if (pressed >= 0) tapScale[pressed].to(1f, "keyUp"); pressed = -1; invalidate() }
        }
        return true
    }
}
