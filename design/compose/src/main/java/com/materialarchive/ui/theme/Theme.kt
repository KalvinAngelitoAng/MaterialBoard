package com.materialarchive.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialforu.design.compose.R
import com.materialforu.design.tokens.Level
import com.materialforu.design.tokens.SpringKind
import com.materialforu.design.tokens.Springs
import com.materialforu.design.tokens.TextStyleToken
import com.materialforu.design.tokens.TypeScale
import kotlin.math.roundToInt
import com.materialforu.design.tokens.Font as FontToken
import com.materialforu.design.tokens.Shapes as ShapeToken

// Everything below reads :design:tokens; no color, radius, size or spring constant is written here.

// ---------- Font ----------

private fun flexFont(weight: Int, rond: Float): Font = Font(
    resId = R.font.google_sans_flex,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting(FontToken.AXIS_ROUND, rond),
    ),
)

/** Google Sans Flex, square corners (ROND 0). */
val SansFlex: FontFamily = FontFamily(FontToken.WEIGHTS.map { flexFont(it, FontToken.ROUND_NONE) })

/** Google Sans Flex, rounded (ROND 100): labels on buttons, chips, navigation. */
val SansFlexRounded: FontFamily = FontFamily(FontToken.WEIGHTS.map { flexFont(it, FontToken.ROUND_FULL) })

val SemiBold = FontWeight(FontToken.SEMIBOLD)
val Weight650 = FontWeight(FontToken.HEAVY_TITLE)

private fun TextStyle.from(t: TextStyleToken): TextStyle = copy(
    fontFamily = if (t.rounded) SansFlexRounded else SansFlex,
    fontWeight = FontWeight(t.weight),
    fontSize = t.size.sp,
    lineHeight = t.lineHeight.sp,
    letterSpacing = t.tracking.sp,
)

val AppTypography: Typography = Typography().let { d ->
    Typography(
        displayLarge = d.displayLarge.from(TypeScale.displayLarge),
        displayMedium = d.displayMedium.from(TypeScale.displayMedium),
        displaySmall = d.displaySmall.from(TypeScale.displaySmall),
        headlineLarge = d.headlineLarge.from(TypeScale.headlineLarge),
        headlineMedium = d.headlineMedium.from(TypeScale.headlineMedium),
        headlineSmall = d.headlineSmall.from(TypeScale.headlineSmall),
        titleLarge = d.titleLarge.from(TypeScale.titleLarge),
        titleMedium = d.titleMedium.from(TypeScale.titleMedium),
        titleSmall = d.titleSmall.from(TypeScale.titleSmall),
        bodyLarge = d.bodyLarge.from(TypeScale.bodyLarge),
        bodyMedium = d.bodyMedium.from(TypeScale.bodyMedium),
        bodySmall = d.bodySmall.from(TypeScale.bodySmall),
        labelLarge = d.labelLarge.from(TypeScale.labelLarge),
        labelMedium = d.labelMedium.from(TypeScale.labelMedium),
        labelSmall = d.labelSmall.from(TypeScale.labelSmall),
    )
}

// ---------- Shapes ----------

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(ShapeToken.EXTRA_SMALL.dp),
    small = RoundedCornerShape(ShapeToken.SMALL.dp),
    medium = RoundedCornerShape(ShapeToken.MEDIUM.dp),
    large = RoundedCornerShape(ShapeToken.LARGE.dp),
    extraLarge = RoundedCornerShape(ShapeToken.EXTRA_LARGE.dp),
)

// ---------- Motion ----------

/** Stiffness that makes a spring finish within one frame (motion level "Mati"). */
private const val INSTANT_STIFFNESS = 100_000f

/**
 * The user's motion settings.
 * @param speed 0.4–2.5. Stiffness × speed², so the settle time scales with 1/speed.
 * @param bounce 0–0.85. Each spring kind lowers its damping ratio by bounce × its bounce scale (see tokens).
 * @param level full, calm (never overshoots) or off (no animation), the same three levels as every material app.
 */
data class MotionPrefs(
    val speed: Float = Springs.DEFAULT_SPEED / 100f,
    val bounce: Float = Springs.DEFAULT_BOUNCE / 100f,
    val haptics: Boolean = Springs.DEFAULT_HAPTICS,
    val level: Level = Level.Full,
) {
    private fun <T> springOf(kind: SpringKind): SpringSpec<T> {
        if (level == Level.Off) return spring(dampingRatio = 1f, stiffness = INSTANT_STIFFNESS)
        val ratio = Springs.ratioFor(level, kind.dampingRatio((bounce * 100f).roundToInt()))
        return spring(dampingRatio = ratio, stiffness = kind.stiffness((speed * 100f).roundToInt()))
    }

    /** Presses, selection, size, corners. */
    fun <T> bouncySpec(): SpringSpec<T> = springOf(Springs.bouncy)

    /** Colors and small moves. */
    fun <T> snappySpec(): SpringSpec<T> = springOf(Springs.snappy)

    /** Screen transitions (NavHost, navigation pill). Not composable, safe in transition lambdas. */
    fun <T> screenSpec(): SpringSpec<T> = springOf(Springs.screen)

    /** Material's own motion scheme for components that read MaterialTheme.motionScheme. */
    val motionScheme: MotionScheme
        get() = when (level) {
            Level.Full -> MotionScheme.expressive()
            Level.Calm -> MotionScheme.standard()
            Level.Off -> InstantMotionScheme
        }

    /** Apps add their own `MotionPrefs.from(settings)` here. */
    companion object
}

/** Motion level "Mati" for Material components: everything snaps. */
private object InstantMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

val LocalMotionPrefs = staticCompositionLocalOf { MotionPrefs() }

/** Bouncy spring: press, selection, size, corners. Write its type: `bouncy<Float>()`. */
@Composable
fun <T> bouncy(): SpringSpec<T> = LocalMotionPrefs.current.bouncySpec()

/** Quick spring: colors, small moves. Write its type: `snappy<Color>()`. */
@Composable
fun <T> snappy(): SpringSpec<T> = LocalMotionPrefs.current.snappySpec()

/** A light tick (TextHandleMove), only when haptics are on. */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalMotionPrefs.current.haptics
    return remember(haptic, enabled) {
        { if (enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

// ---------- Theme ----------

/** 0 = follow the phone, 1 = always light, 2 = always dark (the int every material app stores). */
@Composable
fun isDarkTheme(themeMode: Int): Boolean = when (themeMode) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

/** The color scheme for a palette id, remembered while the inputs stay the same. Kustom is a hue (0–360). */
@Composable
fun rememberColorScheme(palette: String, customHue: Float, dark: Boolean, amoled: Boolean): ColorScheme {
    val context = LocalContext.current
    return remember(palette, customHue, dark, amoled) { Palettes.scheme(context, palette, customHue, dark, amoled) }
}

/**
 * The material theme for a Compose app: tokens' colors, type scale, shapes and springs, plus haptics. Apps wrap it
 * with their own settings (materialArchive: ArchiveTheme).
 */
@Composable
fun MaterialForUTheme(scheme: ColorScheme, motion: MotionPrefs, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMotionPrefs provides motion) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = motion.motionScheme,
            shapes = AppShapes,
            typography = AppTypography,
        ) {
            // Text and Icon without an explicit color take LocalContentColor. Only Surface/Scaffold set it, and most
            // screens draw their own backgrounds, so without this default it stays Color.Black (invisible on dark
            // themes).
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}
