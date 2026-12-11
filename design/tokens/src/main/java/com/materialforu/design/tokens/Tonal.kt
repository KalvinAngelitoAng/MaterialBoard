package com.materialforu.design.tokens

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tonal palettes from one seed color, for "Kustom" in every app. A light-weight stand-in for Material's HCT: hue and
 * chroma in CIE LCh(ab) (D65), tone = L*. When a tone does not fit in sRGB, chroma is lowered (18-step binary search)
 * so every tone keeps the seed's hue.
 *
 * Before tokens, materialBoard built Kustom from a seed color and materialArchive from a hue with slightly different
 * chromas and rounded matrices; both now call [scheme]. Archive's hue slider becomes a seed through [seedFromHue].
 */
object Tonal {
    // ---- tone map of a generated scheme (Board's, the foundation) ----
    const val PRIMARY_MIN_CHROMA = 40.0
    const val SECONDARY_CHROMA = 16.0
    const val TERTIARY_CHROMA = 28.0
    const val TERTIARY_HUE_SHIFT = 60.0
    const val NEUTRAL_CHROMA = 4.0
    const val NEUTRAL_VARIANT_CHROMA = 9.0
    /** Chroma of the seed a hue slider makes (Archive's Kustom). */
    const val HUE_SEED_CHROMA = 48.0

    private const val XN = 0.95047
    private const val ZN = 1.08883
    private const val EPS = 216.0 / 24389.0
    private const val KAPPA = 24389.0 / 27.0

    private fun lin(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun gam(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
    private fun f(t: Double) = if (t > EPS) cbrt(t) else (KAPPA * t + 16) / 116
    private fun fi(t: Double) = if (t * t * t > EPS) t * t * t else (116 * t - 16) / KAPPA

    /** [L, C, h] of an sRGB color. */
    fun lch(color: Int): DoubleArray {
        val r = lin(Argb.red(color) / 255.0); val g = lin(Argb.green(color) / 255.0); val b = lin(Argb.blue(color) / 255.0)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        val l = 116 * f(y) - 16; val a = 500 * (f(x) - f(y)); val bb = 200 * (f(y) - f(z))
        var h = Math.toDegrees(atan2(bb, a)); if (h < 0) h += 360.0
        return doubleArrayOf(l, sqrt(a * a + bb * bb), h)
    }

    private fun linearOf(l: Double, c: Double, h: Double): DoubleArray {
        val a = c * cos(Math.toRadians(h)); val b = c * sin(Math.toRadians(h))
        val fy = (l + 16) / 116; val fx = fy + a / 500; val fz = fy - b / 200
        val x = fi(fx) * XN; val y = if (l > KAPPA * EPS) fy * fy * fy else l / KAPPA; val z = fi(fz) * ZN
        return doubleArrayOf(
            3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
            -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
            0.0556434 * x - 0.2040259 * y + 1.0572252 * z,
        )
    }

    private fun inGamut(v: DoubleArray) = v.all { it >= -1e-4 && it <= 1 + 1e-4 }

    private fun toArgb(v: DoubleArray): Int {
        fun ch(x: Double) = (gam(x.coerceIn(0.0, 1.0)) * 255 + 0.5).toInt().coerceIn(0, 255)
        return Argb.rgb(ch(v[0]), ch(v[1]), ch(v[2]))
    }

    /** The color with tone [tone] (0..100), hue [h] and as much of chroma [c] as sRGB allows. */
    fun tone(h: Double, c: Double, tone: Double): Int {
        if (tone <= 0.5) return Argb.BLACK
        if (tone >= 99.5) return Argb.WHITE
        val full = linearOf(tone, c, h)
        if (inGamut(full)) return toArgb(full)
        var lo = 0.0; var hi = c
        repeat(18) { val mid = (lo + hi) / 2; if (inGamut(linearOf(tone, mid, h))) lo = mid else hi = mid }
        return toArgb(linearOf(tone, lo, h))
    }

    /** A seed color for a hue (Archive's hue slider): tone 40 at [HUE_SEED_CHROMA]. */
    fun seedFromHue(hue: Double): Int = tone(((hue % 360) + 360) % 360, HUE_SEED_CHROMA, 40.0)

    /** The complete scheme for a seed color. */
    fun scheme(seed: Int, dark: Boolean, name: String = "Kustom"): Scheme {
        val lch = lch(seed)
        val c0 = lch[1]; val h = lch[2]
        val pc = maxOf(c0, PRIMARY_MIN_CHROMA)
        val p = { t: Double -> tone(h, pc, t) }
        val s = { t: Double -> tone(h, SECONDARY_CHROMA, t) }
        val t3 = { t: Double -> tone((h + TERTIARY_HUE_SHIFT) % 360, TERTIARY_CHROMA, t) }
        val n = { t: Double -> tone(h, NEUTRAL_CHROMA, t) }
        val nv = { t: Double -> tone(h, NEUTRAL_VARIANT_CHROMA, t) }
        val err = if (dark) ErrorColors.dark else ErrorColors.light
        return Scheme.fromRoles(name, dark) { r ->
            if (!dark) when (r) {
                Role.Primary, Role.SurfaceTint -> p(40.0)
                Role.OnPrimary -> p(100.0)
                Role.PrimaryContainer -> p(90.0)
                Role.OnPrimaryContainer -> p(10.0)
                Role.InversePrimary -> p(80.0)
                Role.Secondary -> s(40.0)
                Role.OnSecondary -> s(100.0)
                Role.SecondaryContainer -> s(90.0)
                Role.OnSecondaryContainer -> s(10.0)
                Role.Tertiary -> t3(40.0)
                Role.OnTertiary -> t3(100.0)
                Role.TertiaryContainer -> t3(90.0)
                Role.OnTertiaryContainer -> t3(10.0)
                Role.Background, Role.Surface, Role.SurfaceBright -> n(98.0)
                Role.OnBackground, Role.OnSurface -> n(10.0)
                Role.SurfaceVariant -> nv(90.0)
                Role.OnSurfaceVariant -> nv(30.0)
                Role.InverseSurface -> n(20.0)
                Role.InverseOnSurface -> n(95.0)
                Role.Error -> err[0]
                Role.OnError -> err[1]
                Role.ErrorContainer -> err[2]
                Role.OnErrorContainer -> err[3]
                Role.Outline -> nv(50.0)
                Role.OutlineVariant -> nv(80.0)
                Role.Scrim -> Argb.BLACK
                Role.SurfaceDim -> n(87.0)
                Role.SurfaceContainerLowest -> n(100.0)
                Role.SurfaceContainerLow -> n(96.0)
                Role.SurfaceContainer -> n(94.0)
                Role.SurfaceContainerHigh -> n(92.0)
                Role.SurfaceContainerHighest -> n(90.0)
            } else when (r) {
                Role.Primary, Role.SurfaceTint -> p(80.0)
                Role.OnPrimary -> p(20.0)
                Role.PrimaryContainer -> p(30.0)
                Role.OnPrimaryContainer -> p(90.0)
                Role.InversePrimary -> p(40.0)
                Role.Secondary -> s(80.0)
                Role.OnSecondary -> s(20.0)
                Role.SecondaryContainer -> s(30.0)
                Role.OnSecondaryContainer -> s(90.0)
                Role.Tertiary -> t3(80.0)
                Role.OnTertiary -> t3(20.0)
                Role.TertiaryContainer -> t3(30.0)
                Role.OnTertiaryContainer -> t3(90.0)
                Role.Background, Role.Surface, Role.SurfaceDim -> n(6.0)
                Role.OnBackground, Role.OnSurface -> n(90.0)
                Role.SurfaceVariant -> nv(30.0)
                Role.OnSurfaceVariant -> nv(80.0)
                Role.InverseSurface -> n(90.0)
                Role.InverseOnSurface -> n(20.0)
                Role.Error -> err[0]
                Role.OnError -> err[1]
                Role.ErrorContainer -> err[2]
                Role.OnErrorContainer -> err[3]
                Role.Outline -> nv(60.0)
                Role.OutlineVariant -> nv(30.0)
                Role.Scrim -> Argb.BLACK
                Role.SurfaceBright -> n(24.0)
                Role.SurfaceContainerLowest -> n(4.0)
                Role.SurfaceContainerLow -> n(10.0)
                Role.SurfaceContainer -> n(12.0)
                Role.SurfaceContainerHigh -> n(17.0)
                Role.SurfaceContainerHighest -> n(22.0)
            }
        }
    }

    /** WCAG contrast ratio between two colors. */
    fun contrast(a: Int, b: Int): Double {
        fun lum(c: Int) = 0.2126 * lin(Argb.red(c) / 255.0) + 0.7152 * lin(Argb.green(c) / 255.0) + 0.0722 * lin(Argb.blue(c) / 255.0)
        val x = lum(a); val y = lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    fun hueDistance(a: Double, b: Double): Double { val d = abs(a - b) % 360; return if (d > 180) 360 - d else d }
}
