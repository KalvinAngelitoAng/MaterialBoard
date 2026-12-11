package com.materialforu.design.tokens

/**
 * Every Material 3 color role, in one fixed order. The order is the order of the hex tables in [Palettes] and of
 * [Scheme.roles]; the names are the names of androidx.compose.material3.ColorScheme, so :design:compose maps them one
 * to one.
 */
enum class Role {
    Primary, OnPrimary, PrimaryContainer, OnPrimaryContainer, InversePrimary,
    Secondary, OnSecondary, SecondaryContainer, OnSecondaryContainer,
    Tertiary, OnTertiary, TertiaryContainer, OnTertiaryContainer,
    Background, OnBackground, Surface, OnSurface, SurfaceVariant, OnSurfaceVariant, SurfaceTint,
    InverseSurface, InverseOnSurface,
    Error, OnError, ErrorContainer, OnErrorContainer,
    Outline, OutlineVariant, Scrim,
    SurfaceBright, SurfaceDim,
    SurfaceContainerLowest, SurfaceContainerLow, SurfaceContainer, SurfaceContainerHigh, SurfaceContainerHighest,
}

/** A complete color scheme: one ARGB int per [Role]. */
class Scheme(val name: String, val dark: Boolean, private val roles: IntArray) {
    init { require(roles.size == Role.entries.size) { "scheme $name needs ${Role.entries.size} colors, got ${roles.size}" } }

    operator fun get(r: Role): Int = roles[r.ordinal]

    val primary get() = this[Role.Primary]
    val onPrimary get() = this[Role.OnPrimary]
    val primaryContainer get() = this[Role.PrimaryContainer]
    val onPrimaryContainer get() = this[Role.OnPrimaryContainer]
    val inversePrimary get() = this[Role.InversePrimary]
    val secondary get() = this[Role.Secondary]
    val onSecondary get() = this[Role.OnSecondary]
    val secondaryContainer get() = this[Role.SecondaryContainer]
    val onSecondaryContainer get() = this[Role.OnSecondaryContainer]
    val tertiary get() = this[Role.Tertiary]
    val onTertiary get() = this[Role.OnTertiary]
    val tertiaryContainer get() = this[Role.TertiaryContainer]
    val onTertiaryContainer get() = this[Role.OnTertiaryContainer]
    val background get() = this[Role.Background]
    val onBackground get() = this[Role.OnBackground]
    val surface get() = this[Role.Surface]
    val onSurface get() = this[Role.OnSurface]
    val surfaceVariant get() = this[Role.SurfaceVariant]
    val onSurfaceVariant get() = this[Role.OnSurfaceVariant]
    val surfaceTint get() = this[Role.SurfaceTint]
    val inverseSurface get() = this[Role.InverseSurface]
    val inverseOnSurface get() = this[Role.InverseOnSurface]
    val error get() = this[Role.Error]
    val onError get() = this[Role.OnError]
    val errorContainer get() = this[Role.ErrorContainer]
    val onErrorContainer get() = this[Role.OnErrorContainer]
    val outline get() = this[Role.Outline]
    val outlineVariant get() = this[Role.OutlineVariant]
    val scrim get() = this[Role.Scrim]
    val surfaceBright get() = this[Role.SurfaceBright]
    val surfaceDim get() = this[Role.SurfaceDim]
    val surfaceContainerLowest get() = this[Role.SurfaceContainerLowest]
    val surfaceContainerLow get() = this[Role.SurfaceContainerLow]
    val surfaceContainer get() = this[Role.SurfaceContainer]
    val surfaceContainerHigh get() = this[Role.SurfaceContainerHigh]
    val surfaceContainerHighest get() = this[Role.SurfaceContainerHighest]

    /** A copy with some roles replaced. */
    fun with(name: String = this.name, vararg changes: Pair<Role, Int>): Scheme {
        val c = roles.copyOf()
        for ((r, v) in changes) c[r.ordinal] = v
        return Scheme(name, dark, c)
    }

    /**
     * Pure-black surfaces for AMOLED screens (dark schemes only). The containers stay a little lighter than black so
     * cards and sheets keep their edges; a keyboard that wants a black background picks [Role.SurfaceContainerLowest].
     */
    fun amoled(): Scheme = if (!dark) this else with(
        name,
        Role.Background to Argb.BLACK,
        Role.Surface to Argb.BLACK,
        Role.SurfaceDim to Argb.BLACK,
        Role.SurfaceContainerLowest to Argb.BLACK,
        Role.SurfaceContainerLow to Amoled.LOW,
        Role.SurfaceContainer to Amoled.CONTAINER,
        Role.SurfaceContainerHigh to Amoled.HIGH,
        Role.SurfaceContainerHighest to Amoled.HIGHEST,
    )

    /** "3E5F90 FFFFFF …" in [Role] order (for tests and the palette generator). */
    fun toHex(): String = roles.joinToString(" ") { Argb.toHex(it) }

    override fun equals(other: Any?) = other is Scheme && other.dark == dark && other.roles.contentEquals(roles)
    override fun hashCode() = roles.contentHashCode() * 31 + dark.hashCode()
    override fun toString() = "Scheme($name, dark=$dark)"

    companion object {
        /** [Role.entries.size] hex colors separated by white space, in [Role] order. */
        fun of(name: String, dark: Boolean, hex: String): Scheme {
            val c = hex.trim().split(Regex("\\s+")).map(Argb::hex).toIntArray()
            return Scheme(name, dark, c)
        }

        fun fromRoles(name: String, dark: Boolean, color: (Role) -> Int): Scheme =
            Scheme(name, dark, IntArray(Role.entries.size) { color(Role.entries[it]) })
    }
}

/** The near-black container steps of AMOLED mode (shared by every app). */
object Amoled {
    const val LOW = 0xFF0C0C0E.toInt()
    const val CONTAINER = 0xFF111114.toInt()
    const val HIGH = 0xFF18181C.toInt()
    const val HIGHEST = 0xFF222227.toInt()
}

/** Material 3 baseline error colors, the same in every palette. */
object ErrorColors {
    val light = intArrayOf(0xFFB3261E.toInt(), 0xFFFFFFFF.toInt(), 0xFFF9DEDC.toInt(), 0xFF410E0B.toInt())
    val dark = intArrayOf(0xFFF2B8B5.toInt(), 0xFF601410.toInt(), 0xFF8C1D18.toInt(), 0xFFF9DEDC.toInt())
}
