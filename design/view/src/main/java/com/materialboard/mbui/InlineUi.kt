package com.materialboard.mbui

import android.app.PendingIntent
import android.app.slice.Slice
import android.app.slice.SliceSpec
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue

/**
 * Inline autofill suggestions (Android 11+) without AndroidX: decision B of the materialVault plan.
 *
 * The keyboard (materialBoard) sends a *style* bundle with its InlinePresentationSpec; the autofill service
 * (materialVault, or any other manager) sends a *content* Slice; the system's renderer (ExtServices, which uses
 * androidx.autofill internally) combines both into the chip. Both formats below are byte-for-byte what
 * androidx.autofill 1.1 (`UiVersions`, `InlineSuggestionUi` v1, `ViewStyle`, `TextViewStyle`, `ImageViewStyle`) builds,
 * copied from its source (Apache 2.0). Everything lives in this one class so switching to the library (decision A)
 * touches nothing else.
 *
 * If a phone renders our style badly, [styles] with plain = true returns a valid v1 style with no sub-styles, which
 * the renderer draws in its own default look.
 */
@android.annotation.TargetApi(30)
object InlineUi {
    const val VERSION_V1 = "androidx.autofill.inline.ui.version:v1"
    private const val KEY_VERSIONS = "androidx.autofill.inline.ui.version:key"
    private val SLICE_URI: Uri = Uri.parse("inline.slice")

    // content hints (InlineSuggestionUi.Content)
    private const val HINT_TITLE = "inline_title"
    private const val HINT_SUBTITLE = "inline_subtitle"
    private const val HINT_START_ICON = "inline_start_icon"
    private const val HINT_END_ICON = "inline_end_icon"
    private const val HINT_ATTRIBUTION = "inline_attribution"
    private const val HINT_DESCRIPTION = "inline_content_description"

    // style keys (InlineSuggestionUi.Style and the common view styles)
    private const val KEY_STYLE_V1 = "style_v1"
    private const val KEY_CHIP = "chip_style"
    private const val KEY_TITLE = "title_style"
    private const val KEY_SUBTITLE = "subtitle_style"
    private const val KEY_START_ICON = "start_icon_style"
    private const val KEY_END_ICON = "end_icon_style"
    private const val KEY_SINGLE_ICON_CHIP = "single_icon_chip_style"
    private const val KEY_SINGLE_ICON_CHIP_ICON = "single_icon_chip_icon_style"
    private const val KEY_VIEW = "view_style"
    private const val KEY_BACKGROUND = "background"
    private const val KEY_BACKGROUND_COLOR = "background_color"
    private const val KEY_PADDING = "padding"
    private const val KEY_MARGIN = "layout_margin"
    private const val KEY_TEXT = "text_view_style"
    private const val KEY_TEXT_SIZE = "text_size"
    private const val KEY_TEXT_SIZE_UNIT = "text_size_unit"
    private const val KEY_TEXT_COLOR = "text_color"
    private const val KEY_TEXT_FONT_FAMILY = "text_font_family"
    private const val KEY_TEXT_FONT_STYLE = "text_font_style"
    private const val KEY_IMAGE = "image_view_style"
    private const val KEY_IMAGE_MAX_W = "image_max_width"
    private const val KEY_IMAGE_MAX_H = "image_max_height"
    private const val KEY_IMAGE_TINT = "image_tint_list"

    // ---------------- keyboard side ----------------

    /**
     * The versioned styles bundle for InlinePresentationSpec.Builder.setStyle(). Chips get the theme's tonal pill:
     * secondaryContainer background (a white rounded shape from the keyboard's resources, tinted), onSecondaryContainer
     * text, primary-tinted icon. [chipShapeRes] is a drawable in [ctx]'s package (0 = flat background color).
     */
    fun styles(ctx: Context, t: KbTheme, chipShapeRes: Int, plain: Boolean = false): Bundle {
        val style = Bundle().apply { putBoolean(KEY_STYLE_V1, true) }
        if (!plain) {
            val dm = ctx.resources.displayMetrics
            fun px(dp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm).toInt()
            val chip = view(
                background = if (chipShapeRes != 0) Icon.createWithResource(ctx.packageName, chipShapeRes).setTint(t.secondaryContainer) else null,
                backgroundColor = if (chipShapeRes == 0) t.secondaryContainer else null,
                padding = intArrayOf(px(12f), 0, px(14f), 0),
                margin = intArrayOf(px(4f), 0, px(4f), 0))
            style.putBundle(KEY_CHIP, chip)
            style.putBundle(KEY_SINGLE_ICON_CHIP, chip)
            style.putBundle(KEY_TITLE, text(t.onSecondaryContainer, 14f, margin = intArrayOf(px(6f), 0, 0, 0)))
            style.putBundle(KEY_SUBTITLE, text(mix(t.onSecondaryContainer, t.secondaryContainer, 0.3f), 12f, margin = intArrayOf(px(6f), 0, 0, 0)))
            val icon = image(t.primary, px(20f))
            style.putBundle(KEY_START_ICON, icon)
            style.putBundle(KEY_END_ICON, icon)
            style.putBundle(KEY_SINGLE_ICON_CHIP_ICON, image(t.primary, px(24f)))
        }
        return Bundle().apply {
            putStringArrayList(KEY_VERSIONS, arrayListOf(VERSION_V1))
            putBundle(VERSION_V1, style)
        }
    }

    /** A ViewStyle bundle; [key] is the validity key of the concrete style (TextViewStyle / ImageViewStyle use their own). */
    private fun view(background: Icon? = null, backgroundColor: Int? = null, padding: IntArray? = null, margin: IntArray? = null,
                     key: String = KEY_VIEW) = Bundle().apply {
        putBoolean(key, true)
        if (background != null) putParcelable(KEY_BACKGROUND, background)
        if (backgroundColor != null) putInt(KEY_BACKGROUND_COLOR, backgroundColor)
        if (padding != null) putIntArray(KEY_PADDING, padding)
        if (margin != null) putIntArray(KEY_MARGIN, margin)
    }

    private fun text(color: Int, sizeSp: Float, margin: IntArray? = null) = view(margin = margin, key = KEY_TEXT).apply {
        putInt(KEY_TEXT_COLOR, color)
        putInt(KEY_TEXT_SIZE_UNIT, TypedValue.COMPLEX_UNIT_SP)
        putFloat(KEY_TEXT_SIZE, sizeSp)
        putString(KEY_TEXT_FONT_FAMILY, "sans-serif-medium")
        putInt(KEY_TEXT_FONT_STYLE, 0)
    }

    private fun image(tint: Int, maxPx: Int) = view(key = KEY_IMAGE).apply {
        putInt(KEY_IMAGE_MAX_W, maxPx)
        putInt(KEY_IMAGE_MAX_H, maxPx)
        putParcelable(KEY_IMAGE_TINT, ColorStateList.valueOf(tint))
    }

    // ---------------- autofill service side ----------------

    /** Does this InlinePresentationSpec style bundle accept v1 content? (UiVersions.getVersions) */
    fun supportsV1(styleBundle: Bundle?): Boolean =
        styleBundle?.getStringArrayList(KEY_VERSIONS)?.contains(VERSION_V1) == true

    /**
     * The content Slice of one chip (InlineSuggestionUi.Content v1). [attribution] opens on long-press (required by
     * the renderer). At least a title or an icon must be given; a subtitle needs a title.
     */
    fun content(title: CharSequence?, subtitle: CharSequence?, startIcon: Icon?, attribution: PendingIntent,
                description: CharSequence? = null, endIcon: Icon? = null): Slice {
        require(title != null || startIcon != null || endIcon != null) { "chip needs a title or an icon" }
        require(subtitle == null || title != null) { "subtitle needs a title" }
        val b = Slice.Builder(SLICE_URI, SliceSpec(VERSION_V1, 1))
        if (startIcon != null) b.addIcon(startIcon, null, listOf(HINT_START_ICON))
        if (title != null) b.addText(title, null, listOf(HINT_TITLE))
        if (subtitle != null) b.addText(subtitle, null, listOf(HINT_SUBTITLE))
        if (endIcon != null) b.addIcon(endIcon, null, listOf(HINT_END_ICON))
        b.addAction(attribution, Slice.Builder(b).addHints(listOf(HINT_ATTRIBUTION)).build(), null)
        if (description != null) b.addText(description, null, listOf(HINT_DESCRIPTION))
        return b.build()
    }
}
