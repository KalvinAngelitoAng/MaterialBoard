package com.materialboard.mbui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.materialforu.design.tokens.Components as C
import com.materialforu.design.tokens.Font
import com.materialforu.design.tokens.Level
import com.materialforu.design.tokens.Palettes
import com.materialforu.design.tokens.SettingsText as S
import com.materialforu.design.tokens.Shapes
import com.materialforu.design.tokens.SpringKind

/**
 * The settings building blocks of the View apps (materialBoard and materialVault), with every size from
 * :design:tokens (Components, Shapes) and every shared label from SettingsText. materialArchive's Compose Kit draws
 * the same pieces with the same numbers.
 *
 * Basic pieces: [page], [sectionLabel], [Group], [row], [switchRow], [buttonGroup], [groupRow], [sliderRow],
 * [button], [card]. Shared sections, so the three apps read alike: [paletteGrid], [modeRow], [amoledRow],
 * [levelRow], [motionSliders], [springPreviewRow], [hapticsRow], [aboutRow].
 */
open class SettingsKit(val ctx: Context, var t: KbTheme) {
    private val dm = ctx.resources.displayMetrics
    fun dp(v: Int) = (v * dm.density).toInt()
    fun dp(v: Float) = (v * dm.density).toInt()
    fun dpf(v: Float) = v * dm.density

    /** Called after any switch or slider of this kit changed (materialBoard refreshes its keyboard preview). */
    var onAnyChange: (() -> Unit)? = null

    fun text(s: CharSequence, size: Float, weight: Int, color: Int, round: Int = 0) = TextView(ctx).apply {
        text = s; textSize = size; setTextColor(color); typeface = MbFont.get(ctx, weight, round)
        includeFontPadding = false
        setLineSpacing(dpf(size * 0.28f), 1f)
    }

    fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { topMargin = top; bottomMargin = bottom }

    fun rounded(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = dpf(r) }

    fun ripple(bg: Drawable?, mask: Drawable? = null) =
        RippleDrawable(ColorStateList.valueOf((t.onSurface and 0x00FFFFFF) or 0x1F000000), bg, mask ?: bg ?: rounded(Color.WHITE, 0f))

    fun iconButton(kind: Int, color: Int, desc: String, bg: Int? = null, onClick: () -> Unit) = IconView(ctx, kind, color).apply {
        contentDescription = desc
        background = if (bg != null) ripple(GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(bg) })
                     else ripple(null, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) })
        setOnClickListener { onClick() }
    }

    // ---------------------------------------------------------------- page

    /** A screen: scrollable column with a large title (and a back button unless [onBack] is null). */
    fun page(title: String?, onBack: (() -> Unit)?, trailing: List<View> = emptyList()): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; setBackgroundColor(t.surface); clipToPadding = false }
        val m = dp(C.PAGE_MARGIN)
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(m, dp(8), m, dp(48)) }
        sv.addView(col)
        if (onBack != null || trailing.isNotEmpty()) {
            val bar = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
            val b = dp(C.ICON_BUTTON)
            if (onBack != null) bar.addView(iconButton(IconView.BACK, t.onSurface, "Kembali") { onBack() },
                LinearLayout.LayoutParams(b, b).apply { leftMargin = -dp(8) })
            bar.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            for (v in trailing) bar.addView(v, LinearLayout.LayoutParams(b, b))
            col.addView(bar, lp(top = dp(8)))
        }
        if (title != null) col.addView(pageTitle(title),
            lp(top = dp(if (onBack != null) 12 else 32), bottom = dp(8)).apply { leftMargin = dp(C.PAGE_TITLE_INSET) })
        return sv to col
    }

    fun pageTitle(title: String) = text(title, C.PAGE_TITLE_SIZE, C.PAGE_TITLE_WEIGHT, t.onSurface).apply {
        letterSpacing = C.PAGE_TITLE_TRACKING / C.PAGE_TITLE_SIZE
    }

    fun sectionLabel(col: LinearLayout, s: String) {
        col.addView(text(s, C.SECTION_SIZE, C.SECTION_WEIGHT, t.primary),
            lp(top = dp(C.SECTION_TOP), bottom = dp(C.SECTION_BOTTOM)).apply { leftMargin = dp(C.SECTION_INSET) })
    }

    /** A group of rows: 28 dp outer corners, 4 dp inner corners, 2 dp gaps (Android 16 style). */
    inner class Group(private val col: LinearLayout) {
        private val rows = ArrayList<View>()
        fun add(v: View): View { rows.add(v); return v }
        fun done() {
            rows.forEachIndexed { i, v ->
                val r = FloatArray(8) { dpf(Shapes.ROW_GROUP_INNER) }
                if (i == 0) for (k in 0..3) r[k] = dpf(Shapes.ROW_GROUP_OUTER)
                if (i == rows.size - 1) for (k in 4..7) r[k] = dpf(Shapes.ROW_GROUP_OUTER)
                val bgColor = (v.tag as? Int) ?: t.surfaceLow
                val bg = GradientDrawable().apply { setColor(bgColor); cornerRadii = r }
                v.background = if (v.isClickable) ripple(bg) else bg
                v.clipToOutline = true
                col.addView(v, lp(top = if (i == 0) 0 else dp(Shapes.ROW_GROUP_GAP)))
            }
        }
    }

    // ---------------------------------------------------------------- rows

    /**
     * One row: optional leading icon, title, optional supporting text, optional trailing view. [highlight] draws it on
     * primaryContainer (a call to action).
     */
    fun row(title: String, sub: String? = null, icon: Int = -1, trailing: View? = null, iconColor: Int = t.onSurfaceVariant,
            titleColor: Int = t.onSurface, highlight: Boolean = false, onClick: (() -> Unit)? = null): LinearLayout {
        val fg = if (highlight) t.onPrimaryContainer else titleColor
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(C.ROW_PADDING_H), dp(C.ROW_PADDING_V), dp(C.ROW_PADDING_H), dp(C.ROW_PADDING_V)); minimumHeight = dp(C.ROW_MIN_HEIGHT)
            if (highlight) tag = t.primaryContainer
        }
        if (icon >= 0) r.addView(IconView(ctx, icon, if (highlight) fg else iconColor).apply { isClickable = false; isFocusable = false },
            LinearLayout.LayoutParams(dp(C.ICON), dp(C.ICON)).apply { rightMargin = dp(C.ROW_ICON_GAP) })
        val tc = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text(title, C.ROW_TITLE_SIZE, if (highlight) Font.SEMIBOLD else C.ROW_TITLE_WEIGHT, fg))
        if (sub != null) tc.addView(text(sub, C.ROW_SUBTITLE_SIZE, Font.REGULAR, if (highlight) fg else t.onSurfaceVariant), lp(top = dp(C.ROW_SUBTITLE_GAP)))
        r.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) {
            val own = trailing.layoutParams
            r.addView(trailing, LinearLayout.LayoutParams(own?.width ?: ViewGroup.LayoutParams.WRAP_CONTENT, own?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { leftMargin = dp(C.ROW_TRAILING_GAP); gravity = Gravity.CENTER_VERTICAL })
        }
        if (onClick != null) { r.isClickable = true; r.setOnClickListener { onClick() } }
        return r
    }

    fun chevron() = IconView(ctx, IconView.CHEV_RIGHT, t.onSurfaceVariant).apply { isClickable = false; layoutParams = ViewGroup.LayoutParams(dp(C.ICON), dp(C.ICON)) }

    fun switchRow(title: String, sub: String?, get: () -> Boolean, icon: Int = -1, set: (Boolean) -> Unit): LinearLayout {
        val sw = MbSwitch(ctx).apply { this.t = this@SettingsKit.t; setInitial(get()); onChange = { v -> set(v); onAnyChange?.invoke() } }
        return row(title, sub, icon, sw) { sw.toggle() }
    }

    fun buttonGroup(labels: List<String>, sel: Int, onSel: (Int) -> Unit) =
        MbButtonGroup(ctx, labels).apply { this.t = this@SettingsKit.t; setInitial(sel); onSelect = onSel }

    /** A row with a control under its title: a button group, a slider, a preview. */
    fun groupRow(title: String?, sub: String?, control: View): LinearLayout {
        val p = dp(C.CONTROL_ROW_PADDING)
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(p, p, p, p) }
        if (title != null) r.addView(text(title, C.ROW_TITLE_SIZE, C.ROW_TITLE_WEIGHT, t.onSurface))
        if (sub != null) r.addView(text(sub, C.ROW_SUBTITLE_SIZE, Font.REGULAR, t.onSurfaceVariant), lp(top = dp(C.ROW_SUBTITLE_GAP)))
        r.addView(control, lp(top = if (title == null && sub == null) 0 else dp(C.CONTROL_ROW_GAP)))
        return r
    }

    fun sliderRow(title: String, lo: Int, hi: Int, unit: String, get: () -> Int, set: (Int) -> Unit): LinearLayout {
        val p = dp(C.CONTROL_ROW_PADDING)
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(p, p, p, dp(8)) }
        val head = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        val value = text("${get()}$unit", C.ROW_SUBTITLE_SIZE, Font.SEMIBOLD, t.onSurfaceVariant)
        head.addView(text(title, C.ROW_TITLE_SIZE, C.ROW_TITLE_WEIGHT, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(value)
        r.addView(head)
        r.addView(MbSlider(ctx, lo, hi, unit).apply {
            this.t = this@SettingsKit.t
            setValue(get())
            onChange = { v, _ -> set(v); value.text = "$v$unit"; onAnyChange?.invoke() }
        }, lp())
        return r
    }

    /** style 0 = filled, 1 = tonal, 2 = text, 3 = danger (tertiary container) */
    fun button(label: String, style: Int, onClick: () -> Unit): TextView {
        val bg = when (style) { 0 -> t.primary; 1 -> t.secondaryContainer; 3 -> t.tertiaryContainer; else -> Color.TRANSPARENT }
        val fg = when (style) { 0 -> t.onPrimary; 1 -> t.onSecondaryContainer; 3 -> t.onTertiaryContainer; else -> t.primary }
        return text(label, 14f, Font.SEMIBOLD, fg, Font.ROUND_LABEL_VIEW).apply {
            gravity = Gravity.CENTER
            setPadding(dp(C.BUTTON_PADDING_H), 0, dp(C.BUTTON_PADDING_H), 0)
            minHeight = dp(C.BUTTON_HEIGHT); minWidth = dp(64)
            background = ripple(GradientDrawable().apply { setColor(bg); cornerRadius = dpf(C.BUTTON_HEIGHT / 2) })
            setOnClickListener { onClick() }
            Anim.pressable(this)
        }
    }

    fun card(bg: Int, pad: Int = 20): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); background = rounded(bg, Shapes.LARGE)
    }

    // ---------------------------------------------------------------- shared sections

    /** One choice of the palette grid. */
    class PaletteChoice(val id: String, val label: String, val colors: IntArray)

    /**
     * The choices every app offers, in the same order: Wallpaper (Android 12+), the named palettes of tokens, and
     * Kustom when [customSeed] is given.
     */
    fun paletteChoices(customSeed: Int?): List<PaletteChoice> {
        val out = ArrayList<PaletteChoice>()
        if (Build.VERSION.SDK_INT >= 31) dynamicScheme(ctx, false)?.let {
            out += PaletteChoice(PALETTE_DYNAMIC, Palettes.DYNAMIC_LABEL, intArrayOf(it.primary, it.secondaryContainer, it.tertiaryContainer))
        }
        for (p in PALETTES) out += PaletteChoice(p.id, p.label, p.swatch)
        if (customSeed != null) {
            val cs = Tonal.scheme(customSeed, false)
            out += PaletteChoice(PALETTE_CUSTOM, Palettes.CUSTOM_LABEL, intArrayOf(cs.primary, cs.secondaryContainer, cs.tertiaryContainer))
        }
        return out
    }

    /**
     * Section "Warna": the palette grid, 4 per row, swatch + label. [onPick] gets the id and the swatch (so the caller
     * can let its morph finish before re-theming).
     */
    fun paletteGrid(col: LinearLayout, selected: String, customSeed: Int?, onPick: (String, PaletteSwatch) -> Unit) {
        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        var rowL: LinearLayout? = null
        val n = C.SWATCH_COLUMNS
        paletteChoices(customSeed).forEachIndexed { i, ch ->
            if (i % n == 0) { rowL = LinearLayout(ctx); grid.addView(rowL, lp(top = if (i == 0) 0 else dp(12))) }
            val chosen = Palettes.canonicalId(selected) == ch.id
            val cell = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val sw = PaletteSwatch(ctx, ch.colors).apply { this.t = this@SettingsKit.t; setInitial(chosen); contentDescription = ch.label }
            sw.setOnClickListener { onPick(ch.id, sw) }
            cell.addView(sw)
            cell.addView(text(ch.label, C.SWATCH_LABEL_SIZE, if (chosen) Font.SEMIBOLD else Font.MEDIUM, if (chosen) t.onSurface else t.onSurfaceVariant).apply {
                gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            }, lp(top = dp(4)))
            rowL!!.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val last = rowL
        if (last != null) while (last.childCount < n) last.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        col.addView(grid, lp(top = dp(4), bottom = dp(8)))
    }

    /** "Mode": Ikuti HP / Terang / Gelap (0, 1, 2 as every app stores it). */
    fun modeRow(selected: Int, onSelect: (Int, MbButtonGroup) -> Unit): LinearLayout {
        val g = buttonGroup(S.MODE_OPTIONS, selected.coerceIn(0, 2)) { }
        g.onSelect = { onSelect(it, g) }
        return groupRow(S.MODE, S.MODE_HINT, g)
    }

    /** "Hitam pekat". */
    fun amoledRow(get: () -> Boolean, set: (Boolean) -> Unit) = switchRow(S.AMOLED, S.AMOLED_HINT, get, IconView.CONTRAST, set)

    /** "Tingkat gerak": Penuh / Tenang / Mati. */
    fun levelRow(selected: Int, onSelect: (Int) -> Unit) =
        groupRow(S.LEVEL, S.LEVEL_HINT, buttonGroup(Level.entries.map { it.label }, selected.coerceIn(0, 2), onSelect))

    /** "Kecepatan" and "Pantulan" for apps with one speed and bounce for every animation. */
    fun motionSliders(g: Group, speed: () -> Int, setSpeed: (Int) -> Unit, bounce: () -> Int, setBounce: (Int) -> Unit) {
        g.add(sliderRow(S.SPEED, SpringKind.SPEED_MIN, SpringKind.SPEED_MAX, " %", speed, setSpeed))
        g.add(sliderRow(S.BOUNCE, SpringKind.BOUNCE_MIN, SpringKind.BOUNCE_MAX, " %", bounce, setBounce))
    }

    /** The spring preview: a ball that springs across when tapped, with the current motion settings. */
    fun springPreviewRow(): LinearLayout = groupRow(null, S.PREVIEW_HINT, SpringPreview(ctx).apply { this.t = this@SettingsKit.t })

    /** "Getaran". */
    fun hapticsRow(get: () -> Boolean, set: (Boolean) -> Unit) =
        switchRow(S.HAPTICS, S.HAPTICS_HINT, get, IconView.VIBRATE) { set(it); Haptics.enabled = it }

    /** "Tentang" on the main settings page: "<app> <version>", opens the about page. */
    fun aboutRow(app: String, onClick: () -> Unit): LinearLayout {
        val v = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { null }
        return row(S.ABOUT, listOfNotNull("$app ${v ?: ""}".trim(), "lisensi").joinToString(" · "), IconView.INFO, chevron(), onClick = onClick)
    }
}
