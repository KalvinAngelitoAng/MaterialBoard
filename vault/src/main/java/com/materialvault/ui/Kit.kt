package com.materialvault.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.materialboard.mbui.*

/**
 * materialVault's small UI kit: the same hand-built Material 3 Expressive pieces as materialBoard's settings (page with
 * large title, grouped rows with 28 dp outer corners, switches, connected button groups, sliders, tonal buttons), plus
 * text fields. No XML layouts, no libraries.
 */
class Kit(val ctx: Context, var t: KbTheme) {
    private val dm = ctx.resources.displayMetrics
    fun dp(v: Int) = (v * dm.density).toInt()
    fun dpf(v: Float) = v * dm.density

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

    /** A screen: scrollable column with a large title (and a back button unless [onBack] is null). */
    fun page(title: String?, onBack: (() -> Unit)?, trailing: List<View> = emptyList()): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; setBackgroundColor(t.surface); clipToPadding = false }
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(48)) }
        sv.addView(col)
        if (onBack != null || trailing.isNotEmpty()) {
            val bar = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
            if (onBack != null) bar.addView(iconButton(IconView.BACK, t.onSurface, "Kembali") { onBack() },
                LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = -dp(8) })
            bar.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            for (v in trailing) bar.addView(v, LinearLayout.LayoutParams(dp(48), dp(48)))
            col.addView(bar, lp(top = dp(8)))
        }
        if (title != null) col.addView(text(title, 30f, 650, t.onSurface).apply { letterSpacing = -0.01f },
            lp(top = dp(if (onBack != null) 12 else 32), bottom = dp(8)).apply { leftMargin = dp(4) })
        return sv to col
    }

    fun sectionLabel(col: LinearLayout, s: String) {
        col.addView(text(s, 14f, 600, t.primary), lp(top = dp(24), bottom = dp(10)).apply { leftMargin = dp(16) })
    }

    /** A group of rows: 28 dp outer corners, 4 dp inner corners, 2 dp gaps. */
    inner class Group(private val col: LinearLayout) {
        private val rows = ArrayList<View>()
        fun add(v: View): View { rows.add(v); return v }
        fun done() {
            rows.forEachIndexed { i, v ->
                val r = FloatArray(8) { dpf(4f) }
                if (i == 0) for (k in 0..3) r[k] = dpf(28f)
                if (i == rows.size - 1) for (k in 4..7) r[k] = dpf(28f)
                val bgColor = (v.tag as? Int) ?: t.surfaceLow
                val bg = GradientDrawable().apply { setColor(bgColor); cornerRadii = r }
                v.background = if (v.isClickable) ripple(bg) else bg
                v.clipToOutline = true
                col.addView(v, lp(top = if (i == 0) 0 else dp(2)))
            }
        }
    }

    fun row(title: String, sub: String? = null, icon: Int = -1, trailing: View? = null, iconColor: Int = t.onSurfaceVariant,
            titleColor: Int = t.onSurface, onClick: (() -> Unit)? = null): LinearLayout {
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14)); minimumHeight = dp(64)
        }
        if (icon >= 0) r.addView(IconView(ctx, icon, iconColor).apply { isClickable = false; isFocusable = false },
            LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(16) })
        val tc = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text(title, 16f, 500, titleColor))
        if (sub != null) tc.addView(text(sub, 14f, 400, t.onSurfaceVariant), lp(top = dp(2)))
        r.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) {
            val own = trailing.layoutParams
            r.addView(trailing, LinearLayout.LayoutParams(own?.width ?: ViewGroup.LayoutParams.WRAP_CONTENT, own?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { leftMargin = dp(12); gravity = Gravity.CENTER_VERTICAL })
        }
        if (onClick != null) { r.isClickable = true; r.setOnClickListener { onClick() } }
        return r
    }

    fun chevron() = IconView(ctx, IconView.CHEV_RIGHT, t.onSurfaceVariant).apply { isClickable = false; layoutParams = ViewGroup.LayoutParams(dp(24), dp(24)) }

    fun switchRow(title: String, sub: String?, get: () -> Boolean, icon: Int = -1, set: (Boolean) -> Unit): LinearLayout {
        val sw = MbSwitch(ctx).apply { this.t = this@Kit.t; setInitial(get()); onChange = { v -> set(v) } }
        return row(title, sub, icon, sw) { sw.toggle() }
    }

    fun buttonGroup(labels: List<String>, sel: Int, onSel: (Int) -> Unit) =
        MbButtonGroup(ctx, labels).apply { this.t = this@Kit.t; setInitial(sel); onSelect = onSel }

    fun groupRow(title: String, sub: String?, group: View): LinearLayout {
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        r.addView(text(title, 16f, 500, t.onSurface))
        if (sub != null) r.addView(text(sub, 14f, 400, t.onSurfaceVariant), lp(top = dp(2)))
        r.addView(group, lp(top = dp(12)))
        return r
    }

    fun sliderRow(title: String, lo: Int, hi: Int, unit: String, get: () -> Int, set: (Int) -> Unit): LinearLayout {
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(8)) }
        val head = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        val value = text("${get()}$unit", 14f, 600, t.onSurfaceVariant)
        head.addView(text(title, 16f, 500, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(value)
        r.addView(head)
        r.addView(MbSlider(ctx, lo, hi, unit).apply {
            this.t = this@Kit.t
            setValue(get())
            onChange = { v, _ -> set(v); value.text = "$v$unit" }
        }, lp())
        return r
    }

    /** style 0 = filled, 1 = tonal, 2 = text, 3 = danger (error-ish: tertiary container) */
    fun button(label: String, style: Int, onClick: () -> Unit): TextView {
        val bg = when (style) { 0 -> t.primary; 1 -> t.secondaryContainer; 3 -> t.tertiaryContainer; else -> Color.TRANSPARENT }
        val fg = when (style) { 0 -> t.onPrimary; 1 -> t.onSecondaryContainer; 3 -> t.onTertiaryContainer; else -> t.primary }
        return text(label, 14f, 600, fg, 40).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), 0)
            minHeight = dp(48); minWidth = dp(64)
            background = ripple(GradientDrawable().apply { setColor(bg); cornerRadius = dpf(24f) })
            setOnClickListener { onClick() }
            Anim.pressable(this)
        }
    }

    /**
     * A text field on a tonal rounded background. [secret] = password input; every field opts out of autofill
     * (importantForAutofill = no), so no autofill service, including our own, reads what is typed into the vault.
     */
    fun field(hint: String, value: String = "", secret: Boolean = false, multiline: Boolean = false, email: Boolean = false,
              onChange: ((String) -> Unit)? = null): EditText = EditText(ctx).apply {
        setText(value)
        this.hint = hint
        textSize = 16f
        typeface = if (secret) Typeface.MONOSPACE else MbFont.get(ctx, 400)
        setTextColor(t.onSurface)
        setHintTextColor(t.onSurfaceVariant)
        background = rounded(t.surfaceHigh, 16f)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        inputType = when {
            secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            else -> InputType.TYPE_CLASS_TEXT
        }
        if (multiline) { minLines = 3; gravity = Gravity.TOP or Gravity.START } else isSingleLine = true
        if (onChange != null) addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { onChange(e?.toString() ?: "") }
        })
    }

    /** Copies a field's text into a CharArray and wipes the field (the Editable's own buffer is overwritten). */
    fun takeChars(e: EditText): CharArray {
        val ed = e.text
        val out = ed.toCharArrayNoString()
        ed.replace(0, ed.length, " ".repeat(ed.length))
        ed.clear()
        return out
    }

    fun labeled(label: String, v: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(label, 13f, 600, t.onSurfaceVariant), lp(bottom = dp(6)).apply { leftMargin = dp(4) })
        addView(v, lp())
    }

    fun card(bg: Int, pad: Int = 20): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); background = rounded(bg, 28f)
    }

    /** Letter in an Expressive cookie / clover shape; the shape and color follow the name so each entry is recognisable. */
    fun avatar(name: String, size: Int = 44): View {
        val h = name.lowercase().hashCode()
        val lobes = intArrayOf(4, 6, 7, 9, 12)[Math.floorMod(h, 5)]
        val colors = listOf(t.primaryContainer to t.onPrimaryContainer, t.secondaryContainer to t.onSecondaryContainer,
            t.tertiaryContainer to t.onTertiaryContainer, t.surfaceHighest to t.onSurface)
        val (bg, fg) = colors[Math.floorMod(h / 7, colors.size)]
        val holder = FrameLayout(ctx)
        holder.addView(ShapeBg(ctx, lobes, if (lobes == 4) 0.12f else 0.07f).apply { color = bg }, FrameLayout.LayoutParams(dp(size), dp(size)))
        val letter = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "•"
        holder.addView(text(letter, size * 0.42f, 700, fg, 50).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(dp(size), dp(size)))
        return holder
    }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    /** A themed confirm dialog (platform AlertDialog; the window gets FLAG_SECURE too). */
    fun confirm(act: Activity, title: String, msg: String, ok: String, danger: Boolean = false, onOk: () -> Unit) {
        val d = AlertDialog.Builder(act, if (t.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle(title).setMessage(msg)
            .setPositiveButton(ok) { _, _ -> onOk() }
            .setNegativeButton("Batal", null)
            .create()
        d.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        d.show()
        if (danger) d.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(t.onTertiaryContainer)
    }

    /** A dialog hosting a custom view (FLAG_SECURE). Returns it so the caller can dismiss it. */
    fun dialog(act: Activity, view: View): AlertDialog {
        val d = AlertDialog.Builder(act, if (t.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setView(view).create()
        d.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        d.window?.setBackgroundDrawable(rounded(t.surfaceContainer, 28f))
        d.show()
        return d
    }
}

/**
 * Copies the text into a new CharArray without making a String (a String would stay in memory until GC).
 * Not Editable.getChars: on compileSdk 36+ that method also exists on java.lang.CharSequence, which Kotlin maps to
 * kotlin.CharSequence, so Kotlin 2.x can no longer resolve it.
 */
internal fun CharSequence.toCharArrayNoString(): CharArray = CharArray(length) { this[it] }
