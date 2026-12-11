package com.materialforu.design.tokens

/**
 * A named palette: a fixed light and dark [Scheme]. [aliases] are older ids that settings saved before the palettes
 * were shared (materialArchive stored "tinta", "zaitun", "bata", "grafit"), so nobody loses their choice.
 */
class NamedPalette(val id: String, val label: String, val aliases: List<String> = emptyList(), light: String, dark: String) {
    val light: Scheme = Scheme.of(label, false, light)
    val dark: Scheme = Scheme.of(label, true, dark)
    fun scheme(dark: Boolean) = if (dark) this.dark else light
    /** The three colors shown on its swatch: primary, secondaryContainer, tertiaryContainer (light). */
    val swatch: IntArray get() = intArrayOf(light.primary, light.secondaryContainer, light.tertiaryContainer)
}

/**
 * The one list of palettes for materialBoard, materialVault and materialArchive.
 *
 * Every named palette is a fixed table, so all apps show exactly the same colors. The 19 roles materialBoard already
 * had are kept as they were (users see no change); the other roles (tertiary, inverse, error, surfaceVariant,
 * surfaceDim/Bright, …) were filled in with Material Color Utilities (HCT) from the palette's own hues, Keqing's from
 * the Material 3 baseline that materialArchive used. "Merah arsip" (only in Archive before) is built from its seed
 * 990000 with the same tone map. Regenerate with tools/design/palettes.mjs.
 *
 * Role order: see [Role].
 */
object Palettes {
    /** Wallpaper colors (Android 12+). */
    const val DYNAMIC = "dynamic"
    /** One seed color, see [Tonal.scheme]. */
    const val CUSTOM = "custom"
    /** Used when "dynamic" is chosen but the phone has no wallpaper colors (Android 10 and 11), in every app. */
    const val WALLPAPER_FALLBACK = "ink"
    /** Default seed of Kustom (Keqing purple). */
    const val DEFAULT_CUSTOM_SEED = 0xFF6A4CA8.toInt()

    const val DYNAMIC_LABEL = "Wallpaper"
    const val CUSTOM_LABEL = "Kustom"

    val named: List<NamedPalette> = listOf(
    NamedPalette("ink", "Biru tinta", aliases = listOf("tinta"),
        light = """3E5F90 FFFFFF D5E3FF 001B3C A7C8FF 545F71 FFFFFF D8E3F8 111C2B
            815342 FFFFFF FFDBCF 380D00 F9F9FF 191C20 F9F9FF 191C20 E0E2EB
            43474E 3E5F90 2E3135 EFF0F6 B3261E FFFFFF F9DEDC 410E0B 74777F
            C4C6CF 000000 F9F9FF D8DADF FFFFFF F3F3FA EDEDF4 E7E8EE E2E2E9""",
        dark = """A7C8FF 003060 244776 D5E3FF 3E5F90 BCC7DC 263141 3D4758 D8E3F8
            F5B9A4 4C2618 7B2E0E FFDBCF 111318 E2E2E9 111318 E2E2E9 43474E
            C4C6CF A7C8FF E2E2E9 2E3135 F2B8B5 601410 8C1D18 F9DEDC 8E9099
            43474E 000000 36393E 111318 0C0E13 191C20 1D2024 282A2F 33353A"""),
    NamedPalette("keqing", "Ungu Keqing", aliases = listOf(),
        light = """6A4CA8 FFFFFF EADDFF 24005B D1BCFF 625B71 FFFFFF E9DEF8 1F1A2B
            7D5260 FFFFFF FFD8E4 3B0A1F FEF7FF 1D1B20 FEF7FF 1D1B20 E7E0EB
            49454F 6A4CA8 322F35 F5EFF7 B3261E FFFFFF F9DEDC 410E0B 7A757F
            CAC4D0 000000 FEF7FF DED8E1 FFFFFF F8F2FA F2ECF6 ECE6F0 E6E0EA""",
        dark = """D1BCFF 3B1D74 52368F EADDFF 6A4CA8 CCC2DC 332D41 4A4458 E9DEF8
            EFB8C8 492532 6E2F48 FFD8E4 141218 E6E0E9 141218 E6E0E9 49454F
            CAC4CF D1BCFF E6E0E9 322F35 F2B8B5 601410 8C1D18 F9DEDC 948F99
            49454F 000000 3B383E 141218 0F0D13 1D1B20 211F26 2B2930 36343B"""),
    NamedPalette("teal", "Teal", aliases = listOf(),
        light = """006A6A FFFFFF 9CF1F0 002020 80D5D4 4A6363 FFFFFF CCE8E7 051F1F
            4B607C FFFFFF D3E4FF 041C35 F4FBFA 161D1D F4FBFA 161D1D DAE4E4
            3F4948 006A6A 2B3232 EBF2F2 B3261E FFFFFF F9DEDC 410E0B 6F7979
            BEC9C8 000000 F4FBFA D4DBDB FFFFFF EFF5F4 E9EFEE E3E9E8 DDE4E3""",
        dark = """80D5D4 003737 004F4F 9CF1F0 006A6A B0CCCB 1C3435 324B4B CCE8E7
            B2C8E8 1C314B 334863 D3E4FF 0E1514 DDE4E3 0E1514 DDE4E3 3F4948
            BEC9C8 80D5D4 DDE4E3 2B3232 F2B8B5 601410 8C1D18 F9DEDC 889392
            3F4948 000000 333B3A 0E1514 090F0F 161D1D 1A2121 252B2B 2F3636"""),
    NamedPalette("olive", "Zaitun", aliases = listOf("zaitun"),
        light = """4C662B FFFFFF CDEDA3 102000 B1D18A 586249 FFFFFF DCE7C8 151E0B
            386662 FFFFFF BCECE7 00201E F9FAEF 1A1C16 F9FAEF 1A1C16 E1E4D5
            44483D 4C662B 2F312A F1F1E7 B3261E FFFFFF F9DEDC 410E0B 75796C
            C5C8BA 000000 F9FAEF DADBD1 FFFFFF F3F4E9 EEEFE3 E8E9DE E2E3D8""",
        dark = """B1D18A 1F3701 354E16 CDEDA3 4C662B BFCBAD 2A331E 404A33 DCE7C8
            A0D0CB 003734 1F4E4B BCECE7 12140E E2E3D8 12140E E2E3D8 44483D
            C5C8BA B1D18A E2E3D8 2F312A F2B8B5 601410 8C1D18 F9DEDC 8F9285
            44483D 000000 383A33 12140E 0C0F09 1A1C16 1E201A 282B24 33362E"""),
    NamedPalette("brick", "Bata", aliases = listOf("bata"),
        light = """8F4C38 FFFFFF FFDBD1 3A0B01 FFB5A0 77574E FFFFFF FFDBD1 2C150F
            6C5D2F FFFFFF F5E1A7 231B00 FFF8F6 231917 FFF8F6 231917 F5DED7
            53433F 8F4C38 392E2B FFEDE9 B3261E FFFFFF F9DEDC 410E0B 85736E
            D8C2BC 000000 FFF8F6 E9D6D2 FFFFFF FFF1ED FCEAE5 F7E4E0 F1DFDA""",
        dark = """FFB5A0 561F0F 723523 FFDBD1 8F4C38 E7BDB2 442A22 5D3F36 FFDBD1
            D8C58D 3B2F05 544600 F5E1A7 1A110F F1DFDA 1A110F F1DFDA 53433F
            D8C2BC FFB5A0 F1DFDA 392E2B F2B8B5 601410 8C1D18 F9DEDC A08C87
            53433F 000000 423634 1A110F 140C0A 231917 271D1B 322825 3D3230"""),
    NamedPalette("graphite", "Grafit", aliases = listOf("grafit"),
        light = """46464F FFFFFF E3E1EC 1A1B23 C6C5D0 5E5E66 FFFFFF E3E1EC 1A1B23
            82524D FFFFFF FFDAD6 410002 FBF8FF 1B1B21 FBF8FF 1B1B21 E3E1EC
            46464F 46464F 303036 F2EFF8 B3261E FFFFFF F9DEDC 410E0B 777680
            C7C5D0 000000 FBF8FF DBD9E1 FFFFFF F5F2FA EFEDF4 E9E7EE E4E1E9""",
        dark = """C6C5D0 2F3038 46464F E3E1EC 46464F C7C5D0 2F3037 46464F E3E1EC
            F5B7B1 4C2522 93000A FFDAD6 131318 E4E1E9 131318 E4E1E9 46464F
            C7C5D0 C6C5D0 E4E1E9 303036 F2B8B5 601410 8C1D18 F9DEDC 918F9A
            46464F 000000 39383F 131318 0E0E13 1B1B21 1F1F25 2A292F 35343A"""),
    NamedPalette("merah", "Merah arsip", aliases = listOf(),
        light = """B82014 FFFFFF FFDAD4 410000 FFB4A8 775651 FFFFFF FFDAD4 2C1512
            705C2E FFFFFF FBDFA6 251A00 FFF8F6 201A19 FFF8F6 201A19 F5DDDA
            534341 B82014 362F2E FBEEEC B3261E FFFFFF F9DEDC 410E0B 857370
            D8C2BE 000000 FFF8F6 E4D7D5 FFFFFF FEF1EE F8EBE9 F3E5E3 EDE0DD""",
        dark = """FFB4A8 690000 930000 FFDAD4 B82014 E7BDB6 442925 5D3F3B FFDAD4
            DEC48C 3E2E04 564419 FBDFA6 181211 EDE0DD 181211 EDE0DD 534341
            D8C2BE FFB4A8 EDE0DD 362F2E F2B8B5 601410 8C1D18 F9DEDC A08C89
            534341 000000 3F3736 181211 120D0C 201A19 251E1D 2F2827 3B3332"""),

    )

    /** A palette by id or by an old alias; null for "dynamic", "custom" and unknown ids. */
    fun byId(id: String): NamedPalette? = named.firstOrNull { it.id == id } ?: named.firstOrNull { id in it.aliases }

    /** The id as it is stored from now on ("tinta" → "ink"); "dynamic", "custom" and unknown ids are returned as is. */
    fun canonicalId(id: String): String = byId(id)?.id ?: id

    /**
     * The scheme for a palette id. [dynamic] is the wallpaper scheme the platform layer read (null when there is none);
     * [customSeed] is used for "custom". Unknown ids fall back to [WALLPAPER_FALLBACK].
     */
    fun resolve(id: String, dark: Boolean, customSeed: Int = DEFAULT_CUSTOM_SEED, dynamic: Scheme? = null, amoled: Boolean = false): Scheme {
        val s = when (id) {
            DYNAMIC -> dynamic ?: fallback.scheme(dark)
            CUSTOM -> Tonal.scheme(customSeed, dark, CUSTOM_LABEL)
            else -> (byId(id) ?: fallback).scheme(dark)
        }
        return if (dark && amoled) s.amoled() else s
    }

    val fallback: NamedPalette get() = byId(WALLPAPER_FALLBACK)!!
}
