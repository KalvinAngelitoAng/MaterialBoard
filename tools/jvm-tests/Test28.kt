import com.materialforu.design.tokens.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * design/tokens: one source for palettes, Kustom, springs, shapes and type (pure Kotlin, no android.jar needed).
 *
 *     kotlinc -no-stdlib -cp kotlin-stdlib.jar -d tokensout $(find design/tokens/src/main/java -name '*.kt')
 *     kotlinc -no-stdlib -cp tokensout:kotlin-stdlib.jar -d testout28 tools/jvm-tests/Test28.kt
 *     java -cp testout28:tokensout:kotlin-stdlib.jar Test28Kt
 */

// materialBoard's 19-role tables before tokens (role order of the old KbTheme), frozen here: users must see no change.
val OLD_BOARD = listOf(
    Triple("ink", "3E5F90 FFFFFF D5E3FF 001B3C 545F71 D8E3F8 111C2B FFDBCF 380D00 F9F9FF FFFFFF F3F3FA EDEDF4 E7E8EE E2E2E9 191C20 43474E 74777F C4C6CF", "A7C8FF 003060 244776 D5E3FF BCC7DC 3D4758 D8E3F8 7B2E0E FFDBCF 111318 0C0E13 191C20 1D2024 282A2F 33353A E2E2E9 C4C6CF 8E9099 43474E"),
    Triple("keqing", "6A4CA8 FFFFFF EADDFF 24005B 625B71 E9DEF8 1F1A2B FFD8E4 3B0A1F FEF7FF FFFFFF F8F2FA F2ECF6 ECE6F0 E6E0EA 1D1B20 49454F 7A757F CAC4D0", "D1BCFF 3B1D74 52368F EADDFF CCC2DC 4A4458 E9DEF8 6E2F48 FFD8E4 141218 0F0D13 1D1B20 211F26 2B2930 36343B E6E0E9 CAC4CF 948F99 49454F"),
    Triple("teal", "006A6A FFFFFF 9CF1F0 002020 4A6363 CCE8E7 051F1F D3E4FF 041C35 F4FBFA FFFFFF EFF5F4 E9EFEE E3E9E8 DDE4E3 161D1D 3F4948 6F7979 BEC9C8", "80D5D4 003737 004F4F 9CF1F0 B0CCCB 324B4B CCE8E7 334863 D3E4FF 0E1514 090F0F 161D1D 1A2121 252B2B 2F3636 DDE4E3 BEC9C8 889392 3F4948"),
    Triple("olive", "4C662B FFFFFF CDEDA3 102000 586249 DCE7C8 151E0B BCECE7 00201E F9FAEF FFFFFF F3F4E9 EEEFE3 E8E9DE E2E3D8 1A1C16 44483D 75796C C5C8BA", "B1D18A 1F3701 354E16 CDEDA3 BFCBAD 404A33 DCE7C8 1F4E4B BCECE7 12140E 0C0F09 1A1C16 1E201A 282B24 33362E E2E3D8 C5C8BA 8F9285 44483D"),
    Triple("brick", "8F4C38 FFFFFF FFDBD1 3A0B01 77574E FFDBD1 2C150F F5E1A7 231B00 FFF8F6 FFFFFF FFF1ED FCEAE5 F7E4E0 F1DFDA 231917 53433F 85736E D8C2BC", "FFB5A0 561F0F 723523 FFDBD1 E7BDB2 5D3F36 FFDBD1 544600 F5E1A7 1A110F 140C0A 231917 271D1B 322825 3D3230 F1DFDA D8C2BC A08C87 53433F"),
    Triple("graphite", "46464F FFFFFF E3E1EC 1A1B23 5E5E66 E3E1EC 1A1B23 FFDAD6 410002 FBF8FF FFFFFF F5F2FA EFEDF4 E9E7EE E4E1E9 1B1B21 46464F 777680 C7C5D0", "C6C5D0 2F3038 46464F E3E1EC C7C5D0 46464F E3E1EC 93000A FFDAD6 131318 0E0E13 1B1B21 1F1F25 2A292F 35343A E4E1E9 C7C5D0 918F9A 46464F"),
)
val OLD_ROLES = listOf(Role.Primary, Role.OnPrimary, Role.PrimaryContainer, Role.OnPrimaryContainer, Role.Secondary,
    Role.SecondaryContainer, Role.OnSecondaryContainer, Role.TertiaryContainer, Role.OnTertiaryContainer, Role.Surface,
    Role.SurfaceContainerLowest, Role.SurfaceContainerLow, Role.SurfaceContainer, Role.SurfaceContainerHigh,
    Role.SurfaceContainerHighest, Role.OnSurface, Role.OnSurfaceVariant, Role.Outline, Role.OutlineVariant)

// materialArchive's Keqing before tokens (Material 3 baseline), in Role order.
const val OLD_ARCHIVE_KEQING_LIGHT = "6A4CA8 FFFFFF EADDFF 24005B D1BCFF 625B71 FFFFFF E9DEF8 1F1A2B 7D5260 FFFFFF FFD8E4 3B0A1F FEF7FF 1D1B20 FEF7FF 1D1B20 E7E0EB 49454F 6A4CA8 322F35 F5EFF7 B3261E FFFFFF F9DEDC 410E0B 7A757F CAC4D0 000000 FEF7FF DED8E1 FFFFFF F8F2FA F2ECF6 ECE6F0 E6E0EA"
const val OLD_ARCHIVE_KEQING_DARK = "D1BCFF 3B1D74 52368F EADDFF 6A4CA8 CCC2DC 332D41 4A4458 E9DEF8 EFB8C8 492532 6E2F48 FFD8E4 141218 E6E0E9 141218 E6E0E9 49454F CAC4CF D1BCFF E6E0E9 322F35 F2B8B5 601410 8C1D18 F9DEDC 948F99 49454F 000000 3B383E 141218 0F0D13 1D1B20 211F26 2B2930 36343B"

/** materialBoard's Kustom before tokens (rounded sRGB matrices, gamut test after gamma), for the drift check. */
object OldBoardTonal {
    private fun lin(c: Double) = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun gam(c: Double) = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055
    private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    private fun fi(t: Double) = if (t * t * t > 216.0 / 24389) t * t * t else (116 * t - 16) / (24389.0 / 27)
    private const val XN = 0.95047; private const val ZN = 1.08883
    fun lch(color: Int): DoubleArray {
        val r = lin(Argb.red(color) / 255.0); val g = lin(Argb.green(color) / 255.0); val b = lin(Argb.blue(color) / 255.0)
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
        return Argb.rgb((r.coerceIn(0.0, 1.0) * 255 + 0.5).toInt(), (g.coerceIn(0.0, 1.0) * 255 + 0.5).toInt(), (bl.coerceIn(0.0, 1.0) * 255 + 0.5).toInt())
    }
    fun tone(h: Double, c: Double, tone: Double): Int {
        if (tone <= 0.5) return Argb.BLACK
        if (tone >= 99.5) return Argb.WHITE
        var lo = 0.0; var hi = c
        rgbOrNull(tone, c, h)?.let { return it }
        repeat(18) { val mid = (lo + hi) / 2; if (rgbOrNull(tone, mid, h) != null) lo = mid else hi = mid }
        return rgbOrNull(tone, lo, h) ?: rgbOrNull(tone, 0.0, h) ?: Argb.GRAY
    }
    /** primary, primaryContainer, secondaryContainer, tertiaryContainer, surface, onSurfaceVariant (light). */
    fun keyRoles(seed: Int): IntArray {
        val l = lch(seed); val h = l[2]; val pc = maxOf(l[1], 40.0)
        return intArrayOf(tone(h, pc, 40.0), tone(h, pc, 90.0), tone(h, 16.0, 90.0), tone((h + 60) % 360, 28.0, 90.0), tone(h, 4.0, 98.0), tone(h, 9.0, 30.0))
    }
}

fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    fun maxChannelDiff(a: Int, b: Int) = maxOf(abs(Argb.red(a) - Argb.red(b)), abs(Argb.green(a) - Argb.green(b)), abs(Argb.blue(a) - Argb.blue(b)))

    // ---- named palettes ----
    check("7 named palettes, ink first-class fallback", Palettes.named.size == 7 && Palettes.fallback.id == "ink")
    check("ids are unique", Palettes.named.map { it.id }.toSet().size == Palettes.named.size)
    for ((id, l, d) in OLD_BOARD) {
        val p = Palettes.byId(id)!!
        val ol = l.split(" "); val od = d.split(" ")
        val okL = OLD_ROLES.withIndex().all { (i, r) -> Argb.toHex(p.light[r]) == ol[i] }
        val okD = OLD_ROLES.withIndex().all { (i, r) -> Argb.toHex(p.dark[r]) == od[i] }
        check("$id: Board's 19 roles unchanged (light, dark)", okL && okD)
    }
    val keq = Palettes.byId("keqing")!!
    check("keqing = Archive's Keqing, all 36 roles", keq.light.toHex() == OLD_ARCHIVE_KEQING_LIGHT && keq.dark.toHex() == OLD_ARCHIVE_KEQING_DARK)
    for ((old, new) in listOf("tinta" to "ink", "zaitun" to "olive", "bata" to "brick", "grafit" to "graphite", "keqing" to "keqing", "merah" to "merah"))
        check("Archive id '$old' finds '$new'", Palettes.byId(old)?.id == new && Palettes.canonicalId(old) == new)
    check("dynamic and custom are not named palettes", Palettes.byId("dynamic") == null && Palettes.byId("custom") == null)

    // every on-color is readable on its color, in every named palette and mode
    val pairs = listOf(Role.Primary to Role.OnPrimary, Role.PrimaryContainer to Role.OnPrimaryContainer,
        Role.SecondaryContainer to Role.OnSecondaryContainer, Role.TertiaryContainer to Role.OnTertiaryContainer,
        Role.Tertiary to Role.OnTertiary, Role.Secondary to Role.OnSecondary, Role.Surface to Role.OnSurface,
        Role.SurfaceContainerHighest to Role.OnSurfaceVariant, Role.Error to Role.OnError,
        Role.ErrorContainer to Role.OnErrorContainer, Role.InverseSurface to Role.InverseOnSurface)
    for (p in Palettes.named) for (s in listOf(p.light, p.dark)) {
        val worst = pairs.minOf { (bg, fg) -> Tonal.contrast(s[bg], s[fg]) }
        check("${p.id} ${if (s.dark) "dark" else "light"}: on-colors >= 4.5:1", worst >= 4.5, "worst=%.2f".format(worst))
    }
    check("background = surface, surfaceTint = primary", Palettes.named.all { p -> listOf(p.light, p.dark).all { it.background == it.surface && it.surfaceTint == it.primary } })

    // ---- resolve: wallpaper fallback, custom, amoled ----
    check("dynamic without wallpaper colors = ink (Board, Vault and Archive alike)", Palettes.resolve("dynamic", false) == Palettes.byId("ink")!!.light)
    check("unknown id = ink", Palettes.resolve("nope", true) == Palettes.byId("ink")!!.dark)
    val am = Palettes.resolve("teal", true, amoled = true)
    check("amoled: black surfaces, containers keep steps", am.surface == Argb.BLACK && am.background == Argb.BLACK && am.surfaceContainerLow == Amoled.LOW && am.surfaceContainerHighest == Amoled.HIGHEST)
    check("amoled does nothing in light mode", Palettes.resolve("teal", false, amoled = true) == Palettes.byId("teal")!!.light)

    // ---- Kustom ----
    var worstCustom = 99.0; var worstDrift = 0; var hueMiss = 0.0
    for (h in 0 until 360 step 15) for (dark in listOf(false, true)) {
        val seed = Tonal.seedFromHue(h.toDouble())
        val s = Tonal.scheme(seed, dark)
        worstCustom = minOf(worstCustom, pairs.minOf { (bg, fg) -> Tonal.contrast(s[bg], s[fg]) })
        if (!dark) {
            hueMiss = maxOf(hueMiss, Tonal.hueDistance(Tonal.lch(s.primary)[2], h.toDouble()))
            val old = OldBoardTonal.keyRoles(seed)
            val now = intArrayOf(s.primary, s.primaryContainer, s.secondaryContainer, s.tertiaryContainer, s.surface, s.onSurfaceVariant)
            worstDrift = maxOf(worstDrift, old.indices.maxOf { maxChannelDiff(old[it], now[it]) })
        }
    }
    check("Kustom: on-colors >= 4.5:1 at every hue", worstCustom >= 4.5, "worst=%.2f".format(worstCustom))
    check("Kustom primary keeps the slider's hue", hueMiss < 6.0, "max miss=%.1f deg".format(hueMiss))
    check("Kustom drifts at most 3/255 from Board's old algorithm", worstDrift <= 3, "max=$worstDrift")
    check("seedFromHue is tone 40", abs(Tonal.lch(Tonal.seedFromHue(200.0))[0] - 40.0) < 0.6)
    check("Kustom default seed is Keqing purple", Palettes.DEFAULT_CUSTOM_SEED == 0xFF6A4CA8.toInt())

    // ---- springs ----
    val oldBoard = mapOf("keyDown" to (700f to 0.53f), "keyUp" to (380f to 0.41f), "bubble" to (600f to 0.53f), "pill" to (520f to 0.66f),
        "cand" to (520f to 0.66f), "lang" to (420f to 0.59f), "caps" to (500f to 0.49f), "ui" to (450f to 0.62f))
    check("Board kinds unchanged (key, k, z, default bounce)", Springs.keyboard.map { it.key } == oldBoard.keys.toList() &&
        Springs.keyboard.all { val (k, z) = oldBoard.getValue(it.key); it.k == k && it.z == z && it.defaultBounce == Math.round((1f - z) * 100f) })
    // Archive before tokens: bouncy  z = max(.15, 1 − b), k 400·s²;  snappy z = max(.3, 1 − b/2), k 1500·s²;  screen z = max(.5, 1 − .35 b), k 380·s²
    var archiveSame = true
    for (b in 0..85 step 5) for (sp in listOf(40, 100, 250)) {
        val s = sp / 100f; val bb = b / 100f
        archiveSame = archiveSame &&
            abs(Springs.bouncy.dampingRatio(b) - maxOf(0.15f, 1f - bb)) < 1e-5f && abs(Springs.bouncy.stiffness(sp) - 400f * s * s) < 1e-2f &&
            abs(Springs.snappy.dampingRatio(b) - maxOf(0.3f, 1f - bb / 2f)) < 1e-5f && abs(Springs.snappy.stiffness(sp) - 1500f * s * s) < 1e-2f &&
            abs(Springs.screen.dampingRatio(b) - maxOf(0.5f, 1f - 0.35f * bb)) < 1e-5f && abs(Springs.screen.stiffness(sp) - 380f * s * s) < 1e-2f
    }
    check("Compose kinds = Archive's springs at every speed and bounce", archiveSame)
    check("Compose kinds default to bounce 45", listOf(Springs.bouncy, Springs.snappy, Springs.screen).all { it.defaultBounce == Springs.DEFAULT_BOUNCE })
    val (k, d) = Springs.params(500f, 100, 80)
    var mx = 0f; var t = 0f; while (t < 2f) { mx = maxOf(mx, Springs.stepResponse(t, k, d, Level.Full)); t += 0.002f }
    var mxCalm = 0f; t = 0f; val dc = Springs.dampingFor(Level.Calm, k, d); while (t < 2f) { mxCalm = maxOf(mxCalm, Springs.stepResponse(t, k, dc, Level.Calm)); t += 0.002f }
    check("full level overshoots at bounce 80", mx > 1.2f, "max=$mx")
    check("calm level never overshoots", mxCalm <= 1.0001f, "max=$mxCalm")
    check("calm ratio is at least critical", Springs.ratioFor(Level.Calm, 0.3f) >= 1f && Springs.ratioFor(Level.Full, 0.3f) == 0.3f)
    check("off level jumps to the end", Springs.stepResponse(0.001f, k, d, Level.Off) == 1f && Springs.settleTime(k, d, Level.Off) == 0f)
    check("level labels Penuh / Tenang / Mati", Level.entries.map { it.label } == listOf("Penuh", "Tenang", "Mati") && Level.of(7) == Level.Full)

    // ---- shapes and type ----
    check("shape scale increases", Shapes.scale.zipWithNext().all { (a, b) -> a.second < b.second })
    check("row group 28 / 4 / 2 dp", Shapes.ROW_GROUP_OUTER == 28f && Shapes.ROW_GROUP_INNER == 4f && Shapes.ROW_GROUP_GAP == 2f)
    check("15 type styles, sizes shrink within each group", TypeScale.all.size == 15 &&
        TypeScale.all.chunked(3).all { g -> g[0].size > g[1].size && g[1].size > g[2].size })
    check("only labels are rounded", TypeScale.all.all { it.rounded == it.name.startsWith("label") })

    // ---- icon set ----
    check("icon set has unique names", Symbols.all.map { it.name }.toSet().size == Symbols.all.size)
    var worstOut = 0f; var parsed = 0
    for (sym in Symbols.all) {
        val cmds = sym.commands
        if (cmds.isNotEmpty() && cmds.first() is PathCmd.MoveTo) parsed++
        val b = PathData.bounds(cmds)
        worstOut = maxOf(worstOut, -b[0], b[2] - Symbol.GRID, Symbol.MIN_Y - b[1], b[3])
    }
    check("every icon parses and starts with a move", parsed == Symbols.all.size, "$parsed/${Symbols.all.size}")
    check("every icon stays on the 960 grid", worstOut <= 1f, "max outside=$worstOut")
    val p1 = PathData.parse("M10 20h5v5H0l1.5.5q2 2 4 0t4 0c1 1 2 2 3 3s4 4 5 5z")
    check("path parser: h/v/H, implicit numbers, relative, smooth curves", p1.size == 10 &&
        p1[1] == PathCmd.LineTo(15f, 20f) && p1[3] == PathCmd.LineTo(0f, 25f) && p1[4] == PathCmd.LineTo(1.5f, 25.5f) &&
        p1[5] == PathCmd.QuadTo(3.5f, 27.5f, 5.5f, 25.5f) && p1[6] == PathCmd.QuadTo(7.5f, 23.5f, 9.5f, 25.5f) &&
        p1[8] == PathCmd.CubicTo(13.5f, 29.5f, 16.5f, 32.5f, 17.5f, 33.5f) && p1[9] == PathCmd.Close, p1.toString())
    check("path parser rejects arcs", runCatching { PathData.parse("M0 0a1 1 0 0 1 2 2") }.isFailure)
    check("filled variants exist for selected states", listOf(Symbols.SettingsFilled, Symbols.ExploreFilled, Symbols.LibraryFilled,
        Symbols.FavoriteFilled, Symbols.BookmarkFilled, Symbols.StarFilled, Symbols.PinFilled).all { it.commands.isNotEmpty() })
    check("arrows mirror in right-to-left, others do not", Symbols.ArrowBack.autoMirror && Symbols.ChevronRight.autoMirror && !Symbols.Search.autoMirror)

    // ---- settings skeleton and components ----
    check("shared settings order: Tampilan, Gerak & sentuhan, Privasi, Lanjutan, Tentang",
        SettingsText.ORDER == listOf("Tampilan", "Gerak & sentuhan", "Privasi", "Lanjutan", "Tentang"))
    check("one title for every app's settings", SettingsText.TITLE == "Setelan")
    check("mode options follow the stored 0/1/2", SettingsText.MODE_OPTIONS == listOf("Ikuti HP", "Terang", "Gelap"))
    check("row group sizes come from Shapes", Components.ROW_MIN_HEIGHT == Shapes.ROW_MIN_HEIGHT && Components.BUTTON_GROUP_GAP == Shapes.ROW_GROUP_GAP)
    check("touch targets are at least 48 dp", Components.ICON_BUTTON >= 48f && Components.BUTTON_HEIGHT >= 48f && Components.BUTTON_GROUP_HEIGHT >= 48f)

    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    if (fails != 0) kotlin.system.exitProcess(1)
}
