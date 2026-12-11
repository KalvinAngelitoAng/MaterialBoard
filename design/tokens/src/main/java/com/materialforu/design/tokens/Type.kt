package com.materialforu.design.tokens

/**
 * The font: Google Sans Flex (SIL OFL 1.1) with two variable axes, weight (wght) and roundness (ROND). Headings and
 * body text use ROND 0; labels on buttons, chips and navigation use the rounded variant.
 *
 * The file itself lives where each toolkit can load it: design/view/src/main/assets/fonts/mb_sans.ttf (Views) and
 * design/compose/src/main/res/font/google_sans_flex.ttf (Compose); both are made by tools/build_font.py.
 */
object Font {
    const val FAMILY = "Google Sans Flex"
    const val AXIS_WEIGHT = "wght"
    const val AXIS_ROUND = "ROND"
    const val ROUND_NONE = 0f
    const val ROUND_FULL = 100f
    /** Roundness of labels drawn by the View kit (buttons, segmented rows). */
    const val ROUND_LABEL_VIEW = 40

    const val REGULAR = 400
    const val MEDIUM = 500
    const val SEMIBOLD = 600
    const val HEAVY_TITLE = 650
    const val BOLD = 700

    /** Weights instanced for Compose's FontFamily. */
    val WEIGHTS: List<Int> = listOf(300, 400, 500, 600, 650, 700, 800)
}

/** One step of the type scale. Sizes in sp, tracking (letter spacing) in sp. */
class TextStyleToken(
    val name: String,
    val size: Float,
    val lineHeight: Float,
    val weight: Int,
    val tracking: Float,
    /** Uses the rounded variant (labels). */
    val rounded: Boolean = false,
)

/**
 * The Material 3 type scale with the material apps' changes: SemiBold, tighter headings, slightly open body text, and
 * rounded Medium labels.
 */
object TypeScale {
    val displayLarge = TextStyleToken("displayLarge", 57f, 64f, Font.SEMIBOLD, -1.0f)
    val displayMedium = TextStyleToken("displayMedium", 45f, 52f, Font.SEMIBOLD, -0.8f)
    val displaySmall = TextStyleToken("displaySmall", 36f, 44f, Font.SEMIBOLD, -0.5f)
    val headlineLarge = TextStyleToken("headlineLarge", 32f, 40f, Font.SEMIBOLD, -0.5f)
    val headlineMedium = TextStyleToken("headlineMedium", 28f, 36f, Font.SEMIBOLD, -0.4f)
    val headlineSmall = TextStyleToken("headlineSmall", 24f, 32f, Font.SEMIBOLD, -0.3f)
    val titleLarge = TextStyleToken("titleLarge", 22f, 28f, Font.SEMIBOLD, -0.2f)
    val titleMedium = TextStyleToken("titleMedium", 16f, 24f, Font.SEMIBOLD, -0.1f)
    val titleSmall = TextStyleToken("titleSmall", 14f, 20f, Font.SEMIBOLD, 0f)
    val bodyLarge = TextStyleToken("bodyLarge", 16f, 24f, Font.REGULAR, 0.1f)
    val bodyMedium = TextStyleToken("bodyMedium", 14f, 20f, Font.REGULAR, 0.1f)
    val bodySmall = TextStyleToken("bodySmall", 12f, 16f, Font.REGULAR, 0.2f)
    val labelLarge = TextStyleToken("labelLarge", 14f, 20f, Font.MEDIUM, 0.1f, rounded = true)
    val labelMedium = TextStyleToken("labelMedium", 12f, 16f, Font.MEDIUM, 0.5f, rounded = true)
    val labelSmall = TextStyleToken("labelSmall", 11f, 16f, Font.MEDIUM, 0.5f, rounded = true)

    val all: List<TextStyleToken> = listOf(
        displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall,
        titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall,
    )
}
