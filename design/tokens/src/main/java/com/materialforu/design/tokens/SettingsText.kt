package com.materialforu.design.tokens

/**
 * The settings page of every material app has the same skeleton (see design/SETTINGS.md):
 *
 *   [the app's own sections]   Board: Mengetik · Vault: Brankas, Master password · Archive: Akun AO3, Membaca
 *   Tampilan                   Warna → Mode → Hitam pekat (then the app's own look settings)
 *   Gerak & sentuhan           Tingkat gerak → Kecepatan / Pantulan + pratinjau → Getaran
 *   Privasi                    what the app keeps, locks or forgets
 *   Lanjutan                   optional: technical or destructive
 *   Tentang                    "<app> <version>" → Lisensi
 *
 * Titles, labels and hints live here so the three apps say exactly the same thing.
 */
object SettingsText {
    const val TITLE = "Setelan"

    const val LOOK = "Tampilan"
    const val MOTION = "Gerak & sentuhan"
    const val PRIVACY = "Privasi"
    const val ADVANCED = "Lanjutan"
    const val ABOUT = "Tentang"
    /** The shared sections, in order, after the app's own. [ADVANCED] is optional. */
    val ORDER: List<String> = listOf(LOOK, MOTION, PRIVACY, ADVANCED, ABOUT)

    // ---- Tampilan ----
    const val COLOR = "Warna"
    const val MODE = "Mode"
    val MODE_OPTIONS: List<String> = listOf("Ikuti HP", "Terang", "Gelap")
    const val MODE_HINT = "Ikuti HP memakai mode terang atau gelap dari pengaturan HP"
    const val AMOLED = "Hitam pekat"
    const val AMOLED_HINT = "Latar hitam murni di mode gelap (layar AMOLED)"
    const val CUSTOM_COLOR = "Warna kustom"

    // ---- Gerak & sentuhan ----
    const val LEVEL = "Tingkat gerak"
    const val LEVEL_HINT = "Tenang: tanpa pantulan. Mati: untuk yang sensitif gerak."
    const val SPEED = "Kecepatan"
    const val BOUNCE = "Pantulan"
    const val PREVIEW_HINT = "Ketuk untuk mencoba pegas"
    const val TUNE_EACH = "Atur tiap gerak"
    const val HAPTICS = "Getaran"
    const val HAPTICS_HINT = "Getaran ringan saat menekan switch, tombol, dan slider"

    // ---- Tentang ----
    const val LICENSES = "Lisensi pihak ketiga"
}
