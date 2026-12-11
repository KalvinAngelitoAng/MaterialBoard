package com.materialforu.design.tokens

/**
 * Corner radii in dp (Material 3 Expressive shape scale, as materialArchive uses it), plus the few fixed sizes the
 * View kit draws by hand. A full (pill) corner is half the height and has no constant.
 */
object Shapes {
    const val EXTRA_SMALL = 8f
    const val SMALL = 12f
    const val MEDIUM = 20f
    const val LARGE = 28f
    const val EXTRA_LARGE = 36f

    /** Inner corners of a connected button group (the outer corners are full). */
    const val CONNECTED_INNER = 8f
    /** Gap between the segments of a connected button group. */
    const val CONNECTED_GAP = 2f
    /** Row group (settings, Android 16 style): outer corners of the first and last row. */
    const val ROW_GROUP_OUTER = 28f
    /** Row group: corners between rows. */
    const val ROW_GROUP_INNER = 4f
    /** Row group: gap between rows. */
    const val ROW_GROUP_GAP = 2f
    /** Minimum height of a settings row. */
    const val ROW_MIN_HEIGHT = 64f

    val scale: List<Pair<String, Float>> = listOf(
        "extraSmall" to EXTRA_SMALL, "small" to SMALL, "medium" to MEDIUM, "large" to LARGE, "extraLarge" to EXTRA_LARGE,
    )
}
