package com.materialarchive.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialforu.design.tokens.Amoled
import com.materialforu.design.tokens.Scheme
import com.materialforu.design.tokens.Tonal
import com.materialforu.design.tokens.Palettes as Tokens

/** A palette as the settings page lists it: "dynamic", a named palette from tokens, or "custom". */
data class PaletteDef(val id: String, val name: String)

/**
 * The Compose side of the shared palettes. Every named palette and Kustom come from :design:tokens, so materialArchive
 * shows exactly the colors materialBoard and materialVault show. Only "Wallpaper" is read here, with Compose's own
 * dynamic color scheme (Android 12+); without it every app falls back to [Tokens.WALLPAPER_FALLBACK] (Biru tinta).
 */
object Palettes {

    val all: List<PaletteDef> =
        listOf(PaletteDef(Tokens.DYNAMIC, Tokens.DYNAMIC_LABEL)) +
            Tokens.named.map { PaletteDef(it.id, it.label) } +
            PaletteDef(Tokens.CUSTOM, Tokens.CUSTOM_LABEL)

    val dynamicAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private val cache = HashMap<String, ColorScheme>()

    /** The scheme for a palette id (old ids like "tinta" work too). Kustom here is a hue; see [schemeForSeed]. */
    fun scheme(context: Context, paletteId: String, customHue: Float, dark: Boolean, amoled: Boolean): ColorScheme =
        schemeForSeed(context, paletteId, Tonal.seedFromHue(customHue.toDouble()), dark, amoled)

    /** The scheme for a palette id with Kustom as a seed color (as materialBoard and materialVault store it). */
    fun schemeForSeed(context: Context, paletteId: String, customSeed: Int, dark: Boolean, amoled: Boolean): ColorScheme {
        val base = baseScheme(context, Tokens.canonicalId(paletteId), customSeed, dark)
        return if (dark && amoled) base.toAmoled() else base
    }

    private fun baseScheme(context: Context, id: String, customSeed: Int, dark: Boolean): ColorScheme {
        if (id == Tokens.DYNAMIC && dynamicAvailable) {
            return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        val key = if (id == Tokens.CUSTOM) "custom-$customSeed-$dark" else "$id-$dark"
        synchronized(cache) { cache[key] }?.let { return it }
        val built = Tokens.resolve(id, dark, customSeed).toColorScheme()
        synchronized(cache) { cache[key] = built }
        return built
    }

    /** Swatch colors: primary, secondaryContainer, tertiaryContainer (always the light scheme). */
    fun swatch(context: Context, def: PaletteDef, customHue: Float): Triple<Color, Color, Color> {
        val s = baseScheme(context, def.id, Tonal.seedFromHue(customHue.toDouble()), dark = false)
        return Triple(s.primary, s.secondaryContainer, s.tertiaryContainer)
    }

    private fun ColorScheme.toAmoled(): ColorScheme = copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(Amoled.LOW),
        surfaceContainer = Color(Amoled.CONTAINER),
        surfaceContainerHigh = Color(Amoled.HIGH),
        surfaceContainerHighest = Color(Amoled.HIGHEST),
    )
}

/** A tokens [Scheme] as a Material 3 [ColorScheme], role for role. */
fun Scheme.toColorScheme(): ColorScheme {
    fun c(v: Int) = Color(v)
    return if (!dark) lightColorScheme(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer),
        onPrimaryContainer = c(onPrimaryContainer), inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer),
        onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer),
        onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(surfaceTint),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
        outline = c(outline), outlineVariant = c(outlineVariant), scrim = c(scrim),
        surfaceBright = c(surfaceBright), surfaceDim = c(surfaceDim),
        surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
        surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
        surfaceContainerHighest = c(surfaceContainerHighest),
    ) else darkColorScheme(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer),
        onPrimaryContainer = c(onPrimaryContainer), inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer),
        onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer),
        onTertiaryContainer = c(onTertiaryContainer),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(surfaceTint),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
        outline = c(outline), outlineVariant = c(outlineVariant), scrim = c(scrim),
        surfaceBright = c(surfaceBright), surfaceDim = c(surfaceDim),
        surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
        surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
        surfaceContainerHighest = c(surfaceContainerHighest),
    )
}
