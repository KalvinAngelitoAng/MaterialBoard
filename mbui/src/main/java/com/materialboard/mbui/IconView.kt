package com.materialboard.mbui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.min

class IconView(context: Context, kind: Int = GHOST, color: Int = Color.WHITE) : View(context) {
    companion object {
        const val GHOST = 0; const val CHECK = 1; const val CLIP = 2; const val TRASH = 3
        const val PIN = 4; const val BACK = 5; const val ONEHAND = 6; const val SWAP = 7; const val EXPAND = 8
        const val FACE = 9; const val GEAR = 10; const val PLUS = 11; const val BACKSPACE = 12; const val NEKO = 13
        const val SEARCH = 14; const val CLOSE = 15; const val CHEV_DOWN = 16; const val CHEV_UP = 17
        const val CHEV_RIGHT = 18; const val PALETTE = 19; const val KEYBOARD = 20; const val LOCK = 21; const val MOTION = 22
        const val INFO = 23; const val IMAGE = 24; const val GLOBE = 25
        // materialVault
        const val KEY = 26; const val EYE = 27; const val EYE_OFF = 28; const val COPY = 29; const val FINGERPRINT = 30
        const val SHIELD = 31; const val DICE = 32; const val EDIT = 33; const val STAR = 34; const val WARNING = 35
        const val IMPORT = 36; const val EXPORT = 37; const val LINK = 38; const val CLOCK = 39
        const val CAT = 100 // CAT + n = emoji category n
    }

    var kind = kind
        set(v) { field = v; invalidate() }
    var color = color
        set(v) { field = v; invalidate() }
    var filled = false
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init { isClickable = true }

    /** wrap_content = 24 dp; exact / match_parent sizes are respected as before. */
    override fun onMeasure(w: Int, h: Int) {
        val d = (24 * resources.displayMetrics.density).toInt()
        setMeasuredDimension(resolveSize(d, w), resolveSize(d, h))
    }

    override fun onDraw(c: Canvas) {
        p.color = color
        val s = min(width, height) * 0.2f
        val cx = width / 2f
        val cy = height / 2f
        when (kind) {
            GHOST -> Icons.ghost(c, cx, cy, s, p)
            CHECK -> Icons.check(c, cx, cy, s * 0.8f, p)
            CLIP -> Icons.clipboard(c, cx, cy, s, p)
            TRASH -> Icons.trash(c, cx, cy, s, p)
            PIN -> Icons.pin(c, cx, cy, s, p, filled)
            BACK -> Icons.back(c, cx, cy, s, p)
            ONEHAND -> Icons.oneHand(c, cx, cy, s, p)
            SWAP -> Icons.swap(c, cx, cy, s, p)
            EXPAND -> Icons.expand(c, cx, cy, s, p)
            FACE -> Icons.face(c, cx, cy, s, p)
            GEAR -> Icons.gear(c, cx, cy, s, p)
            PLUS -> Icons.plus(c, cx, cy, s, p)
            BACKSPACE -> Icons.backspace(c, cx, cy, s, p)
            NEKO -> Icons.neko(c, cx, cy, s * 1.1f, p)
            SEARCH -> Icons.search(c, cx, cy, s, p)
            CLOSE -> Icons.close(c, cx, cy, s, p)
            CHEV_DOWN -> Icons.chevron(c, cx, cy, s, p, false)
            CHEV_UP -> Icons.chevron(c, cx, cy, s, p, true)
            CHEV_RIGHT -> Icons.chevronRight(c, cx, cy, s, p)
            PALETTE -> Icons.palette(c, cx, cy, s, p)
            KEYBOARD -> Icons.keyboard(c, cx, cy, s, p)
            LOCK -> Icons.lock(c, cx, cy, s, p)
            MOTION -> Icons.motion(c, cx, cy, s, p)
            INFO -> Icons.info(c, cx, cy, s, p)
            IMAGE -> Icons.image(c, cx, cy, s, p)
            GLOBE -> Icons.globe(c, cx, cy, s, p)
            KEY -> Icons.key(c, cx, cy, s, p)
            EYE -> Icons.eye(c, cx, cy, s, p, false)
            EYE_OFF -> Icons.eye(c, cx, cy, s, p, true)
            COPY -> Icons.copy(c, cx, cy, s, p)
            FINGERPRINT -> Icons.fingerprint(c, cx, cy, s, p)
            SHIELD -> Icons.shield(c, cx, cy, s, p)
            DICE -> Icons.dice(c, cx, cy, s, p)
            EDIT -> Icons.edit(c, cx, cy, s, p)
            STAR -> Icons.star(c, cx, cy, s, p, filled)
            WARNING -> Icons.warning(c, cx, cy, s, p)
            IMPORT -> Icons.transfer(c, cx, cy, s, p, true)
            EXPORT -> Icons.transfer(c, cx, cy, s, p, false)
            LINK -> Icons.link(c, cx, cy, s, p)
            CLOCK -> Icons.clock(c, cx, cy, s, p)
            else -> if (kind >= CAT) Icons.cat(c, kind - CAT, cx, cy, s, p)
        }
    }
}
