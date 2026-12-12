package com.materialboard.mbui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.materialforu.design.tokens.Components
import com.materialforu.design.tokens.Symbol
import com.materialforu.design.tokens.Symbols
import kotlin.math.min

/**
 * An icon of the shared set (:design:tokens Symbols, Material Symbols Rounded) for the View apps. The int kinds stay so
 * existing code keeps working; [symbolOf] maps each to its symbol. The glyph is [Components.ICON] dp (24) and centred,
 * or the view's size when the view is smaller, so a 48 dp touch target shows a 24 dp icon, as in Material 3.
 */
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
        // shared settings (same icons as materialArchive)
        const val VIBRATE = 40; const val CONTRAST = 41; const val GAVEL = 42; const val HISTORY = 43
        const val CAT = 100 // CAT + n = emoji category n

        private val EMOJI_CATEGORIES = listOf(Symbols.History, Symbols.Mood, Symbols.EmojiPeople, Symbols.EmojiNature,
            Symbols.EmojiFood, Symbols.EmojiTravel, Symbols.EmojiActivity, Symbols.EmojiObjects, Symbols.EmojiSymbols, Symbols.Flag)

        /** The shared symbol of a kind; [filled] picks the filled variant where there is one (pin, star). */
        fun symbolOf(kind: Int, filled: Boolean = false): Symbol = when (kind) {
            GHOST -> Symbols.Ghost
            CHECK -> Symbols.Check
            CLIP -> Symbols.Clipboard
            TRASH -> Symbols.Delete
            PIN -> if (filled) Symbols.PinFilled else Symbols.Pin
            BACK -> Symbols.ArrowBack
            ONEHAND -> Symbols.OneHand
            SWAP -> Symbols.Swap
            EXPAND -> Symbols.OpenInFull
            FACE -> Symbols.Mood
            GEAR -> Symbols.Settings
            PLUS -> Symbols.Add
            BACKSPACE -> Symbols.Backspace
            NEKO -> Symbols.Pets
            SEARCH -> Symbols.Search
            CLOSE -> Symbols.Close
            CHEV_DOWN -> Symbols.ChevronDown
            CHEV_UP -> Symbols.ChevronUp
            CHEV_RIGHT -> Symbols.ChevronRight
            PALETTE -> Symbols.Palette
            KEYBOARD -> Symbols.Keyboard
            LOCK -> Symbols.Lock
            MOTION -> Symbols.Animation
            INFO -> Symbols.Info
            IMAGE -> Symbols.Image
            GLOBE -> Symbols.Language
            KEY -> Symbols.Key
            EYE -> Symbols.Visibility
            EYE_OFF -> Symbols.VisibilityOff
            COPY -> Symbols.Copy
            FINGERPRINT -> Symbols.Fingerprint
            SHIELD -> Symbols.Shield
            DICE -> Symbols.Casino
            EDIT -> Symbols.Edit
            STAR -> if (filled) Symbols.StarFilled else Symbols.Star
            WARNING -> Symbols.Warning
            IMPORT -> Symbols.Download
            EXPORT -> Symbols.Upload
            LINK -> Symbols.Link
            CLOCK -> Symbols.Schedule
            VIBRATE -> Symbols.Vibration
            CONTRAST -> Symbols.Contrast
            GAVEL -> Symbols.Gavel
            HISTORY -> Symbols.History
            else -> if (kind >= CAT) EMOJI_CATEGORIES.getOrElse(kind - CAT) { Symbols.Mood } else Symbols.Info
        }
    }

    var kind = kind
        set(v) { field = v; invalidate() }
    var color = color
        set(v) { field = v; invalidate() }
    var filled = false
        set(v) { field = v; invalidate() }
    /** Glyph size in dp; 0 = [Components.ICON] (or the view's size when smaller). */
    var iconSizeDp = 0f
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init { isClickable = true }

    /** wrap_content = 24 dp; exact / match_parent sizes are respected. */
    override fun onMeasure(w: Int, h: Int) {
        val d = (Components.ICON * resources.displayMetrics.density).toInt()
        setMeasuredDimension(resolveSize(d, w), resolveSize(d, h))
    }

    override fun onDraw(c: Canvas) {
        p.color = color
        val box = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        val want = (if (iconSizeDp > 0f) iconSizeDp else Components.ICON) * resources.displayMetrics.density
        val size = min(box, want)
        val cx = paddingLeft + (width - paddingLeft - paddingRight) / 2f
        val cy = paddingTop + (height - paddingTop - paddingBottom) / 2f
        SymbolPainter.drawCentered(c, symbolOf(kind, filled), cx, cy, size, p, layoutDirection == LAYOUT_DIRECTION_RTL)
    }
}
