package com.materialboard.mbui

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.R.color as C
import com.materialforu.design.tokens.Argb
import com.materialforu.design.tokens.ErrorColors
import com.materialforu.design.tokens.Palettes
import com.materialforu.design.tokens.Role
import com.materialforu.design.tokens.Scheme
import com.materialforu.design.tokens.Tonal as TonalTokens

fun mix(a: Int, b: Int, t: Float): Int = Argb.mix(a, b, t)

/**
 * A Material 3 color scheme for the View kit. Every color comes from :design:tokens ([Scheme]); this class only keeps
 * the names materialBoard and materialVault already use (surfaceLow, surfaceHighest, …) and the older short names
 * (bg, text, accent, key, …) so the clipboard and emoji panels keep working unchanged.
 */
class KbTheme(val scheme: Scheme) {
    val name get() = scheme.name
    val dark get() = scheme.dark

    val primary get() = scheme.primary
    val onPrimary get() = scheme.onPrimary
    val primaryContainer get() = scheme.primaryContainer
    val onPrimaryContainer get() = scheme.onPrimaryContainer
    val inversePrimary get() = scheme.inversePrimary
    val secondary get() = scheme.secondary
    val onSecondary get() = scheme.onSecondary
    val secondaryContainer get() = scheme.secondaryContainer
    val onSecondaryContainer get() = scheme.onSecondaryContainer
    val tertiary get() = scheme.tertiary
    val onTertiary get() = scheme.onTertiary
    val tertiaryContainer get() = scheme.tertiaryContainer
    val onTertiaryContainer get() = scheme.onTertiaryContainer
    val surface get() = scheme.surface
    val surfaceLowest get() = scheme.surfaceContainerLowest
    val surfaceLow get() = scheme.surfaceContainerLow
    val surfaceContainer get() = scheme.surfaceContainer
    val surfaceHigh get() = scheme.surfaceContainerHigh
    val surfaceHighest get() = scheme.surfaceContainerHighest
    val surfaceVariant get() = scheme.surfaceVariant
    val surfaceDim get() = scheme.surfaceDim
    val surfaceBright get() = scheme.surfaceBright
    val onSurface get() = scheme.onSurface
    val onSurfaceVariant get() = scheme.onSurfaceVariant
    val inverseSurface get() = scheme.inverseSurface
    val inverseOnSurface get() = scheme.inverseOnSurface
    val outline get() = scheme.outline
    val outlineVariant get() = scheme.outlineVariant
    val error get() = scheme.error
    val onError get() = scheme.onError
    val errorContainer get() = scheme.errorContainer
    val onErrorContainer get() = scheme.onErrorContainer
    val scrim get() = scheme.scrim

    // legacy aliases (panels)
    val bg get() = surfaceContainer
    val text get() = onSurface
    val accent get() = primary
    val key get() = surfaceHighest
    val keyAlt get() = surfaceHigh
    val pressed get() = mix(surfaceHighest, onSurface, 0.12f)
    val pill get() = surfaceHigh
    val dim get() = onSurfaceVariant

    /**
     * Same scheme with pure-black surfaces (AMOLED), from tokens. Only meaningful for dark schemes. The View kit keeps
     * surfaceContainer pure black too, because it is the keyboard's background.
     */
    fun amoled(): KbTheme = if (!dark) this else KbTheme(scheme.amoled().with(scheme.name, Role.SurfaceContainer to Argb.BLACK))

    override fun equals(other: Any?) = other is KbTheme && other.scheme == scheme
    override fun hashCode() = scheme.hashCode()
}

/** A named palette: one light and one dark scheme, plus the three colors shown on its swatch. */
class Palette(val id: String, val label: String, val light: KbTheme, val dark: KbTheme) {
    val swatch get() = intArrayOf(light.primary, light.secondaryContainer, light.tertiaryContainer)
}

/** The shared palettes of :design:tokens, in the same order in every app. PALETTES[0] is the wallpaper fallback. */
val PALETTES: List<Palette> = Palettes.named.map { Palette(it.id, it.label, KbTheme(it.light), KbTheme(it.dark)) }
    .sortedBy { if (it.id == Palettes.WALLPAPER_FALLBACK) 0 else 1 }

const val PALETTE_DYNAMIC = Palettes.DYNAMIC
const val PALETTE_CUSTOM = Palettes.CUSTOM

/** Kustom: one seed color → a full scheme. The algorithm lives in :design:tokens ([TonalTokens]). */
object Tonal {
    /** [L, C, h] of an sRGB color. */
    fun lch(color: Int): DoubleArray = TonalTokens.lch(color)
    /** The color with tone [tone] (0..100), hue [h] and as much of chroma [c] as sRGB allows. */
    fun tone(h: Double, c: Double, tone: Double): Int = TonalTokens.tone(h, c, tone)
    fun scheme(seed: Int, dark: Boolean, name: String = Palettes.CUSTOM_LABEL): KbTheme = KbTheme(TonalTokens.scheme(seed, dark, name))
    /** WCAG contrast ratio between two colors. */
    fun contrast(a: Int, b: Int): Double = TonalTokens.contrast(a, b)
    fun hueDistance(a: Double, b: Double): Double = TonalTokens.hueDistance(a, b)
}

/** Material You colors from the wallpaper (Android 12+). Null on older Android. */
fun dynamicScheme(ctx: Context, dark: Boolean): KbTheme? {
    if (Build.VERSION.SDK_INT < 31) return null
    return try {
        val r = ctx.resources
        fun c(id: Int) = r.getColor(id, null)
        // system tonal palettes, steps 0, 10, 50, 100, 200, …, 900, 1000 = tones 100, 99, 95, 90, 80, …, 10, 0
        fun pal(ids: IntArray): IntArray = ids.map(::c).toIntArray()
        val a1 = pal(intArrayOf(C.system_accent1_0, C.system_accent1_10, C.system_accent1_50, C.system_accent1_100, C.system_accent1_200, C.system_accent1_300, C.system_accent1_400, C.system_accent1_500, C.system_accent1_600, C.system_accent1_700, C.system_accent1_800, C.system_accent1_900, C.system_accent1_1000))
        val a2 = pal(intArrayOf(C.system_accent2_0, C.system_accent2_10, C.system_accent2_50, C.system_accent2_100, C.system_accent2_200, C.system_accent2_300, C.system_accent2_400, C.system_accent2_500, C.system_accent2_600, C.system_accent2_700, C.system_accent2_800, C.system_accent2_900, C.system_accent2_1000))
        val a3 = pal(intArrayOf(C.system_accent3_0, C.system_accent3_10, C.system_accent3_50, C.system_accent3_100, C.system_accent3_200, C.system_accent3_300, C.system_accent3_400, C.system_accent3_500, C.system_accent3_600, C.system_accent3_700, C.system_accent3_800, C.system_accent3_900, C.system_accent3_1000))
        val n1 = pal(intArrayOf(C.system_neutral1_0, C.system_neutral1_10, C.system_neutral1_50, C.system_neutral1_100, C.system_neutral1_200, C.system_neutral1_300, C.system_neutral1_400, C.system_neutral1_500, C.system_neutral1_600, C.system_neutral1_700, C.system_neutral1_800, C.system_neutral1_900, C.system_neutral1_1000))
        val n2 = pal(intArrayOf(C.system_neutral2_0, C.system_neutral2_10, C.system_neutral2_50, C.system_neutral2_100, C.system_neutral2_200, C.system_neutral2_300, C.system_neutral2_400, C.system_neutral2_500, C.system_neutral2_600, C.system_neutral2_700, C.system_neutral2_800, C.system_neutral2_900, C.system_neutral2_1000))
        // tone → index: 100→0, 99→1, 95→2, 90→3, 80→4, 70→5, 60→6, 50→7, 40→8, 30→9, 20→10, 10→11, 0→12
        fun IntArray.t(tone: Int): Int = this[when (tone) { 100 -> 0; 99 -> 1; 95 -> 2; 90 -> 3; 0 -> 12; else -> 11 - (tone / 10 - 1) }]
        // in-between neutral tones by mixing the nearest system tones
        val t98 = mix(n1.t(99), n1.t(95), 0.25f); val t96 = mix(n1.t(99), n1.t(95), 0.75f); val t94 = mix(n1.t(95), n1.t(90), 0.2f)
        val t92 = mix(n1.t(95), n1.t(90), 0.6f); val t87 = mix(n1.t(90), n1.t(80), 0.3f)
        val t4 = mix(n1.t(0), n1.t(10), 0.4f); val t6 = mix(n1.t(0), n1.t(10), 0.6f); val t12 = mix(n1.t(10), n1.t(20), 0.2f)
        val t17 = mix(n1.t(10), n1.t(20), 0.7f); val t22 = mix(n1.t(20), n2.t(30), 0.2f); val t24 = mix(n1.t(20), n1.t(30), 0.4f)
        val err = if (dark) ErrorColors.dark else ErrorColors.light
        KbTheme(Scheme.fromRoles(Palettes.DYNAMIC_LABEL, dark) { role ->
            if (!dark) when (role) {
                Role.Primary, Role.SurfaceTint -> a1.t(40); Role.OnPrimary -> a1.t(100); Role.PrimaryContainer -> a1.t(90)
                Role.OnPrimaryContainer -> a1.t(10); Role.InversePrimary -> a1.t(80)
                Role.Secondary -> a2.t(40); Role.OnSecondary -> a2.t(100); Role.SecondaryContainer -> a2.t(90); Role.OnSecondaryContainer -> a2.t(10)
                Role.Tertiary -> a3.t(40); Role.OnTertiary -> a3.t(100); Role.TertiaryContainer -> a3.t(90); Role.OnTertiaryContainer -> a3.t(10)
                Role.Background, Role.Surface, Role.SurfaceBright -> t98; Role.OnBackground, Role.OnSurface -> n1.t(10)
                Role.SurfaceVariant -> n2.t(90); Role.OnSurfaceVariant -> n2.t(30)
                Role.InverseSurface -> n1.t(20); Role.InverseOnSurface -> n1.t(95)
                Role.Error -> err[0]; Role.OnError -> err[1]; Role.ErrorContainer -> err[2]; Role.OnErrorContainer -> err[3]
                Role.Outline -> n2.t(50); Role.OutlineVariant -> n2.t(80); Role.Scrim -> Argb.BLACK; Role.SurfaceDim -> t87
                Role.SurfaceContainerLowest -> n1.t(100); Role.SurfaceContainerLow -> t96; Role.SurfaceContainer -> t94
                Role.SurfaceContainerHigh -> t92; Role.SurfaceContainerHighest -> n1.t(90)
            } else when (role) {
                Role.Primary, Role.SurfaceTint -> a1.t(80); Role.OnPrimary -> a1.t(20); Role.PrimaryContainer -> a1.t(30)
                Role.OnPrimaryContainer -> a1.t(90); Role.InversePrimary -> a1.t(40)
                Role.Secondary -> a2.t(80); Role.OnSecondary -> a2.t(20); Role.SecondaryContainer -> a2.t(30); Role.OnSecondaryContainer -> a2.t(90)
                Role.Tertiary -> a3.t(80); Role.OnTertiary -> a3.t(20); Role.TertiaryContainer -> a3.t(30); Role.OnTertiaryContainer -> a3.t(90)
                Role.Background, Role.Surface, Role.SurfaceDim -> t6; Role.OnBackground, Role.OnSurface -> n1.t(90)
                Role.SurfaceVariant -> n2.t(30); Role.OnSurfaceVariant -> n2.t(80)
                Role.InverseSurface -> n1.t(90); Role.InverseOnSurface -> n1.t(20)
                Role.Error -> err[0]; Role.OnError -> err[1]; Role.ErrorContainer -> err[2]; Role.OnErrorContainer -> err[3]
                Role.Outline -> n2.t(60); Role.OutlineVariant -> n2.t(30); Role.Scrim -> Argb.BLACK; Role.SurfaceBright -> t24
                Role.SurfaceContainerLowest -> t4; Role.SurfaceContainerLow -> n1.t(10); Role.SurfaceContainer -> t12
                Role.SurfaceContainerHigh -> t17; Role.SurfaceContainerHighest -> t22
            }
        })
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

/** A palette by id, or by an older id of the same palette (Archive's "tinta", "zaitun", …). */
fun paletteById(id: String): Palette? = Palettes.byId(id)?.let { p -> PALETTES.firstOrNull { it.id == p.id } }

/** The active scheme from the settings. */
fun themeOf(p: ThemePrefs): KbTheme {
    val dark = isDark(p)
    val t = when (val id = p.palette) {
        PALETTE_DYNAMIC -> dynamicScheme(p.ctx, dark) ?: PALETTES[0].let { if (dark) it.dark else it.light }   // ink, as in every app
        PALETTE_CUSTOM -> Tonal.scheme(p.customSeed, dark)
        else -> (paletteById(id) ?: PALETTES[0]).let { if (dark) it.dark else it.light }
    }
    return if (dark && p.amoled) t.amoled() else t
}
