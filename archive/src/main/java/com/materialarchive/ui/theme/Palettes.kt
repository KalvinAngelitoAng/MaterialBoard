package com.materialarchive.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class PaletteDef(
    val id: String,
    val name: String,
    /** null = Wallpaper (dinamis) atau Kustom. */
    val seed: Color?,
    val lowChroma: Boolean = false,
)

object Palettes {

    val all: List<PaletteDef> = listOf(
        PaletteDef("dynamic", "Wallpaper", null),
        PaletteDef("keqing", "Ungu Keqing", Color(0xFF6A4CA8)),
        PaletteDef("tinta", "Biru tinta", Color(0xFF3E5F90)),
        PaletteDef("teal", "Teal", Color(0xFF006A6A)),
        PaletteDef("zaitun", "Zaitun", Color(0xFF4C662B)),
        PaletteDef("bata", "Bata", Color(0xFF8F4C38)),
        PaletteDef("grafit", "Grafit", Color(0xFF5E5E66), lowChroma = true),
        PaletteDef("merah", "Merah arsip", Color(0xFF990000)),
        PaletteDef("custom", "Kustom", null),
    )

    val dynamicAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private val cache = HashMap<String, ColorScheme>()

    fun scheme(context: Context, paletteId: String, customHue: Float, dark: Boolean, amoled: Boolean): ColorScheme {
        val base = baseScheme(context, paletteId, customHue, dark)
        return if (dark && amoled) base.toAmoled() else base
    }

    private fun baseScheme(context: Context, paletteId: String, customHue: Float, dark: Boolean): ColorScheme {
        if (paletteId == "dynamic") {
            if (dynamicAvailable) {
                return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            return keqing(dark)
        }
        if (paletteId == "keqing") return keqing(dark)
        val key = if (paletteId == "custom") "custom-${customHue.roundToInt()}-$dark" else "$paletteId-$dark"
        synchronized(cache) { cache[key] }?.let { return it }
        val built = when (paletteId) {
            "custom" -> Tonal.fromHue(customHue.toDouble(), 48.0).scheme(dark)
            else -> {
                val def = all.firstOrNull { it.id == paletteId && it.seed != null } ?: return keqing(dark)
                Tonal.fromSeed(def.seed!!, def.lowChroma).scheme(dark)
            }
        }
        synchronized(cache) { cache[key] = built }
        return built
    }

    /** Warna pratinjau swatch: primary, secondaryContainer, tertiaryContainer (selalu versi terang). */
    fun swatch(context: Context, def: PaletteDef, customHue: Float): Triple<Color, Color, Color> {
        val s = baseScheme(context, def.id, customHue, dark = false)
        return Triple(s.primary, s.secondaryContainer, s.tertiaryContainer)
    }

    // ---------- Ungu Keqing (dikunci, sama persis dengan materialBoard/materialVault) ----------

    private val keqingLight = lightColorScheme(
        primary = Color(0xFF6A4CA8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEADDFF),
        onPrimaryContainer = Color(0xFF24005B),
        inversePrimary = Color(0xFFD1BCFF),
        secondary = Color(0xFF625B71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE9DEF8),
        onSecondaryContainer = Color(0xFF1F1A2B),
        tertiary = Color(0xFF7D5260),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFD8E4),
        onTertiaryContainer = Color(0xFF3B0A1F),
        background = Color(0xFFFEF7FF),
        onBackground = Color(0xFF1D1B20),
        surface = Color(0xFFFEF7FF),
        onSurface = Color(0xFF1D1B20),
        surfaceVariant = Color(0xFFE7E0EB),
        onSurfaceVariant = Color(0xFF49454F),
        surfaceTint = Color(0xFF6A4CA8),
        inverseSurface = Color(0xFF322F35),
        inverseOnSurface = Color(0xFFF5EFF7),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        outline = Color(0xFF7A757F),
        outlineVariant = Color(0xFFCAC4D0),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFEF7FF),
        surfaceDim = Color(0xFFDED8E1),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF8F2FA),
        surfaceContainer = Color(0xFFF2ECF6),
        surfaceContainerHigh = Color(0xFFECE6F0),
        surfaceContainerHighest = Color(0xFFE6E0EA),
    )

    private val keqingDark = darkColorScheme(
        primary = Color(0xFFD1BCFF),
        onPrimary = Color(0xFF3B1D74),
        primaryContainer = Color(0xFF52368F),
        onPrimaryContainer = Color(0xFFEADDFF),
        inversePrimary = Color(0xFF6A4CA8),
        secondary = Color(0xFFCCC2DC),
        onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458),
        onSecondaryContainer = Color(0xFFE9DEF8),
        tertiary = Color(0xFFEFB8C8),
        onTertiary = Color(0xFF492532),
        tertiaryContainer = Color(0xFF6E2F48),
        onTertiaryContainer = Color(0xFFFFD8E4),
        background = Color(0xFF141218),
        onBackground = Color(0xFFE6E0E9),
        surface = Color(0xFF141218),
        onSurface = Color(0xFFE6E0E9),
        surfaceVariant = Color(0xFF49454F),
        onSurfaceVariant = Color(0xFFCAC4CF),
        surfaceTint = Color(0xFFD1BCFF),
        inverseSurface = Color(0xFFE6E0E9),
        inverseOnSurface = Color(0xFF322F35),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC),
        outline = Color(0xFF948F99),
        outlineVariant = Color(0xFF49454F),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3B383E),
        surfaceDim = Color(0xFF141218),
        surfaceContainerLowest = Color(0xFF0F0D13),
        surfaceContainerLow = Color(0xFF1D1B20),
        surfaceContainer = Color(0xFF211F26),
        surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B),
    )

    private fun keqing(dark: Boolean) = if (dark) keqingDark else keqingLight

    private fun ColorScheme.toAmoled(): ColorScheme = copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0C0C0E),
        surfaceContainer = Color(0xFF111114),
        surfaceContainerHigh = Color(0xFF18181C),
        surfaceContainerHighest = Color(0xFF222227),
    )
}

/**
 * Generator palet tonal di ruang warna CIE LCh (D65). Tone = L* (0–100).
 * Bila suatu tone tidak muat di sRGB, kroma diturunkan dengan pencarian biner 18 langkah supaya rona tetap.
 */
class Tonal private constructor(
    private val hue: Double,
    private val primaryChroma: Double,
    private val neutralChroma: Double,
    private val neutralVariantChroma: Double,
) {
    companion object {
        fun fromSeed(seed: Color, lowChroma: Boolean): Tonal {
            val (_, c, h) = toLch(seed)
            return if (lowChroma) Tonal(h, maxOf(c, 6.0), 2.0, 4.0)
            else Tonal(h, maxOf(c, 36.0), 4.0, 8.0)
        }

        fun fromHue(hue: Double, chroma: Double): Tonal = Tonal(hue, chroma, 4.0, 8.0)

        // --- Konversi warna ---

        private const val XN = 0.95047
        private const val YN = 1.0
        private const val ZN = 1.08883
        private const val EPS = 216.0 / 24389.0
        private const val KAPPA = 24389.0 / 27.0

        private fun linear(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        private fun gamma(v: Double) = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1.0 / 2.4) - 0.055

        fun toLch(color: Color): Triple<Double, Double, Double> {
            val r = linear(color.red.toDouble())
            val g = linear(color.green.toDouble())
            val b = linear(color.blue.toDouble())
            val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
            val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / YN
            val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
            fun f(t: Double) = if (t > EPS) cbrt(t) else (KAPPA * t + 16.0) / 116.0
            val fx = f(x)
            val fy = f(y)
            val fz = f(z)
            val l = 116.0 * fy - 16.0
            val a = 500.0 * (fx - fy)
            val bb = 200.0 * (fy - fz)
            val c = sqrt(a * a + bb * bb)
            var h = Math.toDegrees(atan2(bb, a))
            if (h < 0) h += 360.0
            return Triple(l, c, h)
        }

        /** LCh → sRGB linear (boleh di luar 0–1). */
        private fun lchToLinear(l: Double, c: Double, h: Double): DoubleArray {
            val rad = Math.toRadians(h)
            val a = c * cos(rad)
            val b = c * sin(rad)
            val fy = (l + 16.0) / 116.0
            val fx = fy + a / 500.0
            val fz = fy - b / 200.0
            fun inv(t: Double): Double {
                val t3 = t * t * t
                return if (t3 > EPS) t3 else (116.0 * t - 16.0) / KAPPA
            }
            val x = XN * inv(fx)
            val y = YN * (if (l > KAPPA * EPS) fy * fy * fy else l / KAPPA)
            val z = ZN * inv(fz)
            return doubleArrayOf(
                3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
                -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
                0.0556434 * x - 0.2040259 * y + 1.0572252 * z,
            )
        }

        private fun inGamut(rgb: DoubleArray) = rgb.all { it >= -1e-4 && it <= 1.0 + 1e-4 }

        fun color(l: Double, c: Double, h: Double): Color {
            var rgb = lchToLinear(l, c, h)
            if (!inGamut(rgb)) {
                var lo = 0.0
                var hi = c
                repeat(18) {
                    val mid = (lo + hi) / 2
                    if (inGamut(lchToLinear(l, mid, h))) lo = mid else hi = mid
                }
                rgb = lchToLinear(l, lo, h)
            }
            return Color(
                red = gamma(rgb[0].coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f),
                green = gamma(rgb[1].coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f),
                blue = gamma(rgb[2].coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f),
            )
        }
    }

    private fun p(t: Int) = color(t.toDouble(), primaryChroma, hue)
    private fun s(t: Int) = color(t.toDouble(), 16.0, hue)
    private fun t(t: Int) = color(t.toDouble(), 26.0, (hue + 60.0) % 360.0)
    private fun n(t: Int) = color(t.toDouble(), neutralChroma, hue)
    private fun nv(t: Int) = color(t.toDouble(), neutralVariantChroma, hue)

    fun scheme(dark: Boolean): ColorScheme = if (!dark) {
        lightColorScheme(
            primary = p(40), onPrimary = p(100), primaryContainer = p(90), onPrimaryContainer = p(10),
            inversePrimary = p(80),
            secondary = s(40), onSecondary = s(100), secondaryContainer = s(90), onSecondaryContainer = s(10),
            tertiary = t(40), onTertiary = t(100), tertiaryContainer = t(90), onTertiaryContainer = t(10),
            background = n(98), onBackground = n(10),
            surface = n(98), onSurface = n(10),
            surfaceVariant = nv(90), onSurfaceVariant = nv(30),
            surfaceTint = p(40),
            inverseSurface = n(20), inverseOnSurface = n(95),
            error = Color(0xFFB3261E), onError = Color.White,
            errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
            outline = nv(50), outlineVariant = nv(80), scrim = Color.Black,
            surfaceBright = n(98), surfaceDim = n(87),
            surfaceContainerLowest = n(100), surfaceContainerLow = n(96), surfaceContainer = n(94),
            surfaceContainerHigh = n(92), surfaceContainerHighest = n(90),
        )
    } else {
        darkColorScheme(
            primary = p(80), onPrimary = p(20), primaryContainer = p(30), onPrimaryContainer = p(90),
            inversePrimary = p(40),
            secondary = s(80), onSecondary = s(20), secondaryContainer = s(30), onSecondaryContainer = s(90),
            tertiary = t(80), onTertiary = t(20), tertiaryContainer = t(30), onTertiaryContainer = t(90),
            background = n(6), onBackground = n(90),
            surface = n(6), onSurface = n(90),
            surfaceVariant = nv(30), onSurfaceVariant = nv(80),
            surfaceTint = p(80),
            inverseSurface = n(90), inverseOnSurface = n(20),
            error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
            errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFF9DEDC),
            outline = nv(60), outlineVariant = nv(30), scrim = Color.Black,
            surfaceBright = n(24), surfaceDim = n(6),
            surfaceContainerLowest = n(4), surfaceContainerLow = n(10), surfaceContainer = n(12),
            surfaceContainerHigh = n(17), surfaceContainerHighest = n(22),
        )
    }
}
