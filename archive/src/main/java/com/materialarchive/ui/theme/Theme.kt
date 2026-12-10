package com.materialarchive.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.materialarchive.R
import com.materialarchive.data.AppSettings

// ---------- Font ----------

private val FLEX_WEIGHTS = listOf(300, 400, 500, 600, 650, 700, 800)

private fun flexFont(weight: Int, rond: Float): Font = Font(
    resId = R.font.google_sans_flex,
    weight = FontWeight(weight),
    style = FontStyle.Normal,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("ROND", rond),
    ),
)

/** Google Sans Flex, sudut tegas (ROND 0). */
val SansFlex: FontFamily = FontFamily(FLEX_WEIGHTS.map { flexFont(it, 0f) })

/** Google Sans Flex versi bulat (ROND 100) — untuk label tombol, chip, navigasi. */
val SansFlexRounded: FontFamily = FontFamily(FLEX_WEIGHTS.map { flexFont(it, 100f) })

val SemiBold = FontWeight(600)
val Weight650 = FontWeight(650)

private fun TextStyle.flex(weight: FontWeight? = null, tracking: Float? = null): TextStyle = copy(
    fontFamily = SansFlex,
    fontWeight = weight ?: fontWeight,
    letterSpacing = tracking?.sp ?: letterSpacing,
)

private fun TextStyle.rounded(weight: FontWeight = FontWeight.Medium): TextStyle = copy(
    fontFamily = SansFlexRounded,
    fontWeight = weight,
)

val AppTypography: Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.flex(SemiBold, -1.0f),
        displayMedium = t.displayMedium.flex(SemiBold, -0.8f),
        displaySmall = t.displaySmall.flex(SemiBold, -0.5f),
        headlineLarge = t.headlineLarge.flex(SemiBold, -0.5f),
        headlineMedium = t.headlineMedium.flex(SemiBold, -0.4f),
        headlineSmall = t.headlineSmall.flex(SemiBold, -0.3f),
        titleLarge = t.titleLarge.flex(SemiBold, -0.2f),
        titleMedium = t.titleMedium.flex(SemiBold, -0.1f),
        titleSmall = t.titleSmall.flex(SemiBold, 0f),
        bodyLarge = t.bodyLarge.flex(tracking = 0.1f),
        bodyMedium = t.bodyMedium.flex(tracking = 0.1f),
        bodySmall = t.bodySmall.flex(tracking = 0.2f),
        labelLarge = t.labelLarge.rounded(FontWeight.Medium),
        labelMedium = t.labelMedium.rounded(FontWeight.Medium),
        labelSmall = t.labelSmall.rounded(FontWeight.Medium),
    )
}

// ---------- Bentuk ----------

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

// ---------- Gerak ----------

/**
 * @param speed 0,4–2,5. Kekakuan pegas dikali speed², sehingga waktu selesai sebanding 1/speed.
 * @param bounce 0–0,85. Rasio redaman = 1 − bounce.
 */
data class MotionPrefs(
    val speed: Float = 1f,
    val bounce: Float = 0.45f,
    val haptics: Boolean = true,
) {
    private val s2: Float get() = speed * speed

    fun <T> bouncySpec(): SpringSpec<T> =
        spring(dampingRatio = (1f - bounce).coerceAtLeast(0.15f), stiffness = 400f * s2)

    fun <T> snappySpec(): SpringSpec<T> =
        spring(dampingRatio = (1f - bounce / 2f).coerceAtLeast(0.3f), stiffness = 1500f * s2)

    /** Untuk transisi layar (NavHost, navigasi pil). Bukan composable — aman dipakai di lambda transisi. */
    fun <T> screenSpec(): SpringSpec<T> =
        spring(dampingRatio = (1f - 0.35f * bounce).coerceAtLeast(0.5f), stiffness = 380f * s2)

    companion object {
        fun from(settings: AppSettings) = MotionPrefs(
            speed = settings.motionSpeed / 100f,
            bounce = settings.motionBounce / 100f,
            haptics = settings.haptics,
        )
    }
}

val LocalMotionPrefs = staticCompositionLocalOf { MotionPrefs() }

/** Pegas yang memantul: tekan, pilihan, ukuran, sudut. Tulis tipenya: `bouncy<Float>()`. */
@Composable
fun <T> bouncy(): SpringSpec<T> = LocalMotionPrefs.current.bouncySpec()

/** Pegas cepat: warna, gerakan kecil. Tulis tipenya: `snappy<Color>()`. */
@Composable
fun <T> snappy(): SpringSpec<T> = LocalMotionPrefs.current.snappySpec()

/** Getaran ringan (TextHandleMove), hanya bila setelan getaran aktif. */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalMotionPrefs.current.haptics
    return remember(haptic, enabled) {
        { if (enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

// ---------- Tema ----------

@Composable
fun isDarkTheme(settings: AppSettings): Boolean = when (settings.themeMode) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun ArchiveTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val context = LocalContext.current
    val scheme = remember(settings.palette, settings.customHue, dark, settings.amoled) {
        Palettes.scheme(context, settings.palette, settings.customHue, dark, settings.amoled)
    }
    val motion = remember(settings.motionSpeed, settings.motionBounce, settings.haptics) {
        MotionPrefs.from(settings)
    }
    CompositionLocalProvider(LocalMotionPrefs provides motion) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = AppShapes,
            typography = AppTypography,
        ) {
            // Text and Icon without an explicit color take LocalContentColor. Only Surface/Scaffold set it, and most
            // screens here draw their own backgrounds, so without this default it stays Color.Black (invisible on
            // dark themes, e.g. work titles in "Lanjutkan membaca" and Pustaka).
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
        }
    }
}
