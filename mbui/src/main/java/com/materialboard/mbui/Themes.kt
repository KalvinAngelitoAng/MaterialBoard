package com.materialboard.mbui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

fun mix(a: Int, b: Int, t: Float): Int = Color.argb(
    (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
)

/**
 * A Material 3 color scheme (the roles materialBoard uses). The older short names (bg, text, accent, key, …) are kept
 * as aliases so the clipboard and emoji panels keep working unchanged.
 */
class KbTheme(
    val name: String,
    val dark: Boolean,
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
    val secondary: Int, val secondaryContainer: Int, val onSecondaryContainer: Int,
    val tertiaryContainer: Int, val onTertiaryContainer: Int,
    val surface: Int, val surfaceLowest: Int, val surfaceLow: Int, val surfaceContainer: Int, val surfaceHigh: Int, val surfaceHighest: Int,
    val onSurface: Int, val onSurfaceVariant: Int, val outline: Int, val outlineVariant: Int
) {
    // legacy aliases (panels)
    val bg get() = surfaceContainer
    val text get() = onSurface
    val accent get() = primary
    val key get() = surfaceHighest
    val keyAlt get() = surfaceHigh
    val pressed get() = mix(surfaceHighest, onSurface, 0.12f)
    val pill get() = surfaceHigh
    val dim get() = onSurfaceVariant

    /** Same scheme with pure-black surfaces (AMOLED). Only meaningful for dark schemes. */
    fun amoled(): KbTheme = if (!dark) this else KbTheme(name, true, primary, onPrimary, primaryContainer, onPrimaryContainer,
        secondary, secondaryContainer, onSecondaryContainer, tertiaryContainer, onTertiaryContainer,
        Color.BLACK, Color.BLACK, 0xFF0A0A0C.toInt(), Color.BLACK, 0xFF16161A.toInt(), 0xFF222227.toInt(),
        onSurface, onSurfaceVariant, outline, outlineVariant)

    companion object {
        /** 19 hex roles in the constructor's order (after name/dark). */
        fun of(name: String, dark: Boolean, hex: String): KbTheme {
            val c = hex.trim().split(Regex("\\s+")).map { (0xFF000000 or it.toLong(16)).toInt() }
            require(c.size == 19) { "scheme $name needs 19 colors" }
            return KbTheme(name, dark, c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9], c[10], c[11], c[12], c[13], c[14],
                c[15], c[16], c[17], c[18])
        }
    }
}

/** A named palette: one light and one dark scheme, plus the three colors shown on its swatch. */
class Palette(val id: String, val label: String, val light: KbTheme, val dark: KbTheme) {
    val swatch get() = intArrayOf(light.primary, light.secondaryContainer, light.tertiaryContainer)
}

/*
 * Role order: primary onPrimary primaryContainer onPrimaryContainer secondary secondaryContainer onSecondaryContainer
 * tertiaryContainer onTertiaryContainer surface surfaceLowest surfaceLow surfaceContainer surfaceHigh surfaceHighest
 * onSurface onSurfaceVariant outline outlineVariant
 */
val PALETTES = listOf(
    Palette("ink", "Biru tinta",
        KbTheme.of("Biru tinta", false, "3E5F90 FFFFFF D5E3FF 001B3C 545F71 D8E3F8 111C2B FFDBCF 380D00 F9F9FF FFFFFF F3F3FA EDEDF4 E7E8EE E2E2E9 191C20 43474E 74777F C4C6CF"),
        KbTheme.of("Biru tinta", true, "A7C8FF 003060 244776 D5E3FF BCC7DC 3D4758 D8E3F8 7B2E0E FFDBCF 111318 0C0E13 191C20 1D2024 282A2F 33353A E2E2E9 C4C6CF 8E9099 43474E")),
    Palette("keqing", "Ungu Keqing",
        KbTheme.of("Ungu Keqing", false, "6A4CA8 FFFFFF EADDFF 24005B 625B71 E9DEF8 1F1A2B FFD8E4 3B0A1F FEF7FF FFFFFF F8F2FA F2ECF6 ECE6F0 E6E0EA 1D1B20 49454F 7A757F CAC4D0"),
        KbTheme.of("Ungu Keqing", true, "D1BCFF 3B1D74 52368F EADDFF CCC2DC 4A4458 E9DEF8 6E2F48 FFD8E4 141218 0F0D13 1D1B20 211F26 2B2930 36343B E6E0E9 CAC4CF 948F99 49454F")),
    Palette("teal", "Teal",
        KbTheme.of("Teal", false, "006A6A FFFFFF 9CF1F0 002020 4A6363 CCE8E7 051F1F D3E4FF 041C35 F4FBFA FFFFFF EFF5F4 E9EFEE E3E9E8 DDE4E3 161D1D 3F4948 6F7979 BEC9C8"),
        KbTheme.of("Teal", true, "80D5D4 003737 004F4F 9CF1F0 B0CCCB 324B4B CCE8E7 334863 D3E4FF 0E1514 090F0F 161D1D 1A2121 252B2B 2F3636 DDE4E3 BEC9C8 889392 3F4948")),
    Palette("olive", "Zaitun",
        KbTheme.of("Zaitun", false, "4C662B FFFFFF CDEDA3 102000 586249 DCE7C8 151E0B BCECE7 00201E F9FAEF FFFFFF F3F4E9 EEEFE3 E8E9DE E2E3D8 1A1C16 44483D 75796C C5C8BA"),
        KbTheme.of("Zaitun", true, "B1D18A 1F3701 354E16 CDEDA3 BFCBAD 404A33 DCE7C8 1F4E4B BCECE7 12140E 0C0F09 1A1C16 1E201A 282B24 33362E E2E3D8 C5C8BA 8F9285 44483D")),
    Palette("brick", "Bata",
        KbTheme.of("Bata", false, "8F4C38 FFFFFF FFDBD1 3A0B01 77574E FFDBD1 2C150F F5E1A7 231B00 FFF8F6 FFFFFF FFF1ED FCEAE5 F7E4E0 F1DFDA 231917 53433F 85736E D8C2BC"),
        KbTheme.of("Bata", true, "FFB5A0 561F0F 723523 FFDBD1 E7BDB2 5D3F36 FFDBD1 544600 F5E1A7 1A110F 140C0A 231917 271D1B 322825 3D3230 F1DFDA D8C2BC A08C87 53433F")),
    Palette("graphite", "Grafit",
        KbTheme.of("Grafit", false, "46464F FFFFFF E3E1EC 1A1B23 5E5E66 E3E1EC 1A1B23 FFDAD6 410002 FBF8FF FFFFFF F5F2FA EFEDF4 E9E7EE E4E1E9 1B1B21 46464F 777680 C7C5D0"),
        KbTheme.of("Grafit", true, "C6C5D0 2F3038 46464F E3E1EC C7C5D0 46464F E3E1EC 93000A FFDAD6 131318 0E0E13 1B1B21 1F1F25 2A292F 35343A E4E1E9 C7C5D0 918F9A 46464F"))
)

const val PALETTE_DYNAMIC = "dynamic"
const val PALETTE_CUSTOM = "custom"

/**
 * Tonal palettes from one seed color, for "Kustom". A light-weight stand-in for Material's HCT: hue and chroma in
 * CIE LCh(ab), tone = L*. Chroma is lowered until the color fits in sRGB, so every tone keeps the seed's hue.
 */
object Tonal {
    private fun lin(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun gam(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
    private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    private fun fi(t: Double) = if (t * t * t > 216.0 / 24389) t * t * t else (116 * t - 16) / (24389.0 / 27)
    private const val XN = 0.95047; private const val ZN = 1.08883

    /** [L, C, h] of an sRGB color. */
    fun lch(color: Int): DoubleArray {
        val r = lin(Color.red(color) / 255.0); val g = lin(Color.green(color) / 255.0); val b = lin(Color.blue(color) / 255.0)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / XN
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / ZN
        val l = 116 * f(y) - 16; val a = 500 * (f(x) - f(y)); val bb = 200 * (f(y) - f(z))
        var h = Math.toDegrees(atan2(bb, a)); if (h < 0) h += 360.0
        return doubleArrayOf(l, sqrt(a * a + bb * bb), h)
    }

    private fun rgbOrNull(l: Double, c: Double, h: Double): Int? {
        val a = c * cos(Math.toRadians(h)); val b = c * sin(Math.toRadians(h))
        val fy = (l + 16) / 116; val fx = fy + a / 500; val fz = fy - b / 200
        val x = fi(fx) * XN; val y = if (l > 8) fy * fy * fy else l / (24389.0 / 27); val z = fi(fz) * ZN
        val r = gam(3.2406 * x - 1.5372 * y - 0.4986 * z)
        val g = gam(-0.9689 * x + 1.8758 * y + 0.0415 * z)
        val bl = gam(0.0557 * x - 0.2040 * y + 1.0570 * z)
        val e = 0.0005
        if (r < -e || r > 1 + e || g < -e || g > 1 + e || bl < -e || bl > 1 + e) return null
        return Color.rgb((r.coerceIn(0.0, 1.0) * 255 + 0.5).toInt(), (g.coerceIn(0.0, 1.0) * 255 + 0.5).toInt(), (bl.coerceIn(0.0, 1.0) * 255 + 0.5).toInt())
    }

    /** The color with tone [tone] (0..100), hue [h] and as much of chroma [c] as sRGB allows. */
    fun tone(h: Double, c: Double, tone: Double): Int {
        if (tone <= 0.5) return Color.BLACK
        if (tone >= 99.5) return Color.WHITE
        var lo = 0.0; var hi = c
        rgbOrNull(tone, c, h)?.let { return it }
        repeat(18) { val mid = (lo + hi) / 2; if (rgbOrNull(tone, mid, h) != null) lo = mid else hi = mid }
        return rgbOrNull(tone, lo, h) ?: rgbOrNull(tone, 0.0, h) ?: Color.GRAY
    }

    fun scheme(seed: Int, dark: Boolean, name: String = "Kustom"): KbTheme {
        val (_, c0, h) = lch(seed).let { Triple(it[0], it[1], it[2]) }
        val pc = maxOf(c0, 40.0)
        val p = { t: Double -> tone(h, pc, t) }
        val s = { t: Double -> tone(h, 16.0, t) }
        val t3 = { t: Double -> tone((h + 60) % 360, 28.0, t) }
        val n = { t: Double -> tone(h, 4.0, t) }
        val nv = { t: Double -> tone(h, 9.0, t) }
        return if (!dark) KbTheme(name, false, p(40.0), p(100.0), p(90.0), p(10.0), s(40.0), s(90.0), s(10.0), t3(90.0), t3(10.0),
            n(98.0), n(100.0), n(96.0), n(94.0), n(92.0), n(90.0), n(10.0), nv(30.0), nv(50.0), nv(80.0))
        else KbTheme(name, true, p(80.0), p(20.0), p(30.0), p(90.0), s(80.0), s(30.0), s(90.0), t3(30.0), t3(90.0),
            n(6.0), n(4.0), n(10.0), n(12.0), n(17.0), n(22.0), n(90.0), nv(80.0), nv(60.0), nv(30.0))
    }

    /** WCAG contrast ratio between two colors. */
    fun contrast(a: Int, b: Int): Double {
        fun lum(c: Int): Double = 0.2126 * lin(Color.red(c) / 255.0) + 0.7152 * lin(Color.green(c) / 255.0) + 0.0722 * lin(Color.blue(c) / 255.0)
        val x = lum(a); val y = lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    fun hueDistance(a: Double, b: Double): Double { val d = abs(a - b) % 360; return if (d > 180) 360 - d else d }
}

/** Material You colors from the wallpaper (Android 12+). Null on older Android. */
fun dynamicScheme(ctx: Context, dark: Boolean): KbTheme? {
    if (Build.VERSION.SDK_INT < 31) return null
    return try {
        val r = ctx.resources
        fun c(id: Int) = r.getColor(id, null)
        val a1 = intArrayOf(android.R.color.system_accent1_0, android.R.color.system_accent1_10, android.R.color.system_accent1_100,
            android.R.color.system_accent1_200, android.R.color.system_accent1_300, android.R.color.system_accent1_600,
            android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900).map(::c)
        // a1: [T100, T99, T90, T80, T70, T40, T30, T20, T10]
        val a2 = intArrayOf(android.R.color.system_accent2_100, android.R.color.system_accent2_200, android.R.color.system_accent2_600,
            android.R.color.system_accent2_700, android.R.color.system_accent2_900).map(::c)            // T90 T80 T40 T30 T10
        val a3 = intArrayOf(android.R.color.system_accent3_100, android.R.color.system_accent3_700, android.R.color.system_accent3_900).map(::c) // T90 T30 T10
        val n1 = intArrayOf(android.R.color.system_neutral1_0, android.R.color.system_neutral1_10, android.R.color.system_neutral1_50,
            android.R.color.system_neutral1_100, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900,
            android.R.color.system_neutral1_1000).map(::c)                                              // T100 T99 T95 T90 T20 T10 T0
        val n2 = intArrayOf(android.R.color.system_neutral2_200, android.R.color.system_neutral2_300, android.R.color.system_neutral2_400,
            android.R.color.system_neutral2_500, android.R.color.system_neutral2_700).map(::c)             // T80 T70 T60 T50 T30
        // in-between neutral tones by mixing the nearest system tones
        val t98 = mix(n1[1], n1[2], 0.25f); val t96 = mix(n1[1], n1[2], 0.75f); val t94 = mix(n1[2], n1[3], 0.2f)
        val t92 = mix(n1[2], n1[3], 0.6f)
        val t4 = mix(n1[6], n1[5], 0.4f); val t6 = mix(n1[6], n1[5], 0.6f); val t12 = mix(n1[5], n1[4], 0.2f)
        val t17 = mix(n1[5], n1[4], 0.7f); val t22 = mix(n1[4], n2[4], 0.2f)
        if (!dark) KbTheme("Wallpaper", false, a1[5], a1[0], a1[2], a1[8], a2[2], a2[0], a2[4], a3[0], a3[2],
            t98, n1[0], t96, t94, t92, n1[3], n1[5], n2[4], n2[3], n2[0])
        else KbTheme("Wallpaper", true, a1[3], a1[7], a1[6], a1[2], a2[1], a2[3], a2[0], a3[1], a3[0],
            t6, t4, n1[5], t12, t17, t22, n1[3], n2[0], n2[2], n2[4])
    } catch (e: Exception) { null }
}

/**
 * The look settings a theme is built from. materialBoard's Prefs and materialVault's look settings both implement it,
 * so this module does not depend on either app.
 */
interface ThemePrefs {
    val ctx: Context
    /** "dynamic" (wallpaper colors, Android 12+), a palette id from PALETTES, or "custom" (customSeed). */
    val palette: String
    /** 0 = follow the phone, 1 = always light, 2 = always dark. */
    val darkMode: Int
    /** Pure black surfaces in dark mode. */
    val amoled: Boolean
    val customSeed: Int
}

/** Is the keyboard / app dark right now? prefs.darkMode: 0 = follow the phone, 1 = light, 2 = dark. */
fun isDark(p: ThemePrefs): Boolean = when (p.darkMode) {
    1 -> false
    2 -> true
    else -> (p.ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

fun paletteById(id: String): Palette? = PALETTES.firstOrNull { it.id == id }

/** The active scheme from the settings. */
fun themeOf(p: ThemePrefs): KbTheme {
    val dark = isDark(p)
    val t = when (val id = p.palette) {
        PALETTE_DYNAMIC -> dynamicScheme(p.ctx, dark) ?: PALETTES[0].let { if (dark) it.dark else it.light }
        PALETTE_CUSTOM -> Tonal.scheme(p.customSeed, dark)
        else -> (paletteById(id) ?: PALETTES[0]).let { if (dark) it.dark else it.light }
    }
    return if (dark && p.amoled) t.amoled() else t
}
