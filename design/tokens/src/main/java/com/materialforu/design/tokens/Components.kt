package com.materialforu.design.tokens

/**
 * Sizes of the shared components, in dp (text in sp). :design:view (SettingsKit, MbUi) and :design:compose (Kit) both
 * read these, so a settings page looks the same in materialBoard, materialVault and materialArchive.
 */
object Components {
    // ---- icons ----
    /** Icon glyph size (Material Symbols optical size 24). */
    const val ICON = 24f
    /** Touch target of an icon button. */
    const val ICON_BUTTON = 48f

    // ---- page ----
    /** Side margin of a page; row groups sit inside it. */
    const val PAGE_MARGIN = 16f
    const val PAGE_TITLE_SIZE = 30f
    const val PAGE_TITLE_WEIGHT = Font.HEAVY_TITLE
    /** Letter spacing of the page title, sp. */
    const val PAGE_TITLE_TRACKING = -0.3f
    /** Extra inset of the title from the page margin. */
    const val PAGE_TITLE_INSET = 4f

    // ---- section label (primary, above a row group) ----
    const val SECTION_SIZE = 14f
    const val SECTION_WEIGHT = Font.SEMIBOLD
    /** Inset from the group's edge: lines up with the rows' text when a row has no icon. */
    const val SECTION_INSET = 16f
    const val SECTION_TOP = 24f
    const val SECTION_BOTTOM = 10f

    // ---- rows ----
    const val ROW_PADDING_H = 16f
    const val ROW_PADDING_V = 14f
    const val ROW_MIN_HEIGHT = Shapes.ROW_MIN_HEIGHT
    const val ROW_ICON_GAP = 16f
    const val ROW_TRAILING_GAP = 12f
    const val ROW_TITLE_SIZE = 16f
    const val ROW_TITLE_WEIGHT = Font.MEDIUM
    const val ROW_SUBTITLE_SIZE = 14f
    const val ROW_SUBTITLE_GAP = 2f
    /** A row that holds a control under its title (button group, slider). */
    const val CONTROL_ROW_PADDING = 16f
    const val CONTROL_ROW_GAP = 12f

    // ---- switch (M3 Expressive) ----
    const val SWITCH_WIDTH = 52f
    const val SWITCH_HEIGHT = 32f

    // ---- connected button group ----
    const val BUTTON_GROUP_HEIGHT = 48f
    const val BUTTON_GROUP_GAP = Shapes.CONNECTED_GAP
    const val BUTTON_GROUP_INNER = Shapes.CONNECTED_INNER
    /** The selected segment grows to this many times the others' width. */
    const val BUTTON_GROUP_SELECTED_GROW = 1.18f
    const val BUTTON_GROUP_CHECK = 18f

    // ---- buttons ----
    const val BUTTON_HEIGHT = 48f
    const val BUTTON_PADDING_H = 20f

    // ---- slider (M3 Expressive) ----
    const val SLIDER_HEIGHT = 44f
    const val SLIDER_TRACK = 16f
    const val SLIDER_GAP = 6f
    const val SLIDER_HANDLE = 4f
    const val SLIDER_HANDLE_DRAGGING = 2f

    // ---- palette picker ----
    const val SWATCH = 64f
    const val SWATCH_CORNER = 32f
    const val SWATCH_CORNER_SELECTED = 20f
    const val SWATCH_RING = 2f
    const val SWATCH_CHECK = 24f
    /** Swatches per row in the palette grid. */
    const val SWATCH_COLUMNS = 4
    const val SWATCH_LABEL_SIZE = 12f

    // ---- spring preview ----
    const val PREVIEW_HEIGHT = 64f
    const val PREVIEW_BALL = 48f
    const val PREVIEW_CORNER = 24f
    const val PREVIEW_CORNER_MOVED = 14f
}
