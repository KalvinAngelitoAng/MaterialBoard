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
 * materialVault's UI kit: the shared settings pieces of :design:view ([SettingsKit]: page, grouped rows, switches,
 * connected button groups, sliders, buttons, palette grid, motion rows), plus what only the vault needs: text fields
 * that opt out of autofill, avatars and FLAG_SECURE dialogs. No XML layouts, no libraries.
 */
class Kit(ctx: Context, t: KbTheme) : SettingsKit(ctx, t) {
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
