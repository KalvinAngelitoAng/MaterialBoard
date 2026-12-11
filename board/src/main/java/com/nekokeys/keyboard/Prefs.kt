package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import com.materialboard.mbui.MotionPrefs
import com.materialboard.mbui.PALETTE_CUSTOM
import com.materialboard.mbui.PALETTE_DYNAMIC
import com.materialboard.mbui.ThemePrefs

/** All settings live in app-private SharedPreferences. Nothing leaves the device. */
class Prefs(context: Context) : ThemePrefs, MotionPrefs {
    override val ctx: Context = context.applicationContext ?: context
    private val sp = ctx.getSharedPreferences("nekokeys", Context.MODE_PRIVATE)

    private fun i(k: String, d: Int) = sp.getInt(k, d)
    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    private fun put(k: String, v: String) = sp.edit().putString(k, v).apply()

    // ---------- look (materialBoard) ----------
    /** "dynamic" (wallpaper colors, Android 12+), a palette id from PALETTES, or "custom" (customSeed). */
    override var palette: String
        get() = sp.getString("palette", null) ?: migratedPalette()
        set(v) = put("palette", v)
    /** 0 = follow the phone, 1 = always light, 2 = always dark. */
    override var darkMode: Int
        get() = i("darkMode", if (!sp.contains("palette") && sp.contains("theme")) migratedDark() else 0)
        set(v) = put("darkMode", v)
    override var amoled: Boolean // pure black surfaces in dark mode
        get() = b("amoled", sp.getInt("theme", -1) == 4)
        set(v) = put("amoled", v)
    override var customSeed: Int
        get() = i("customSeed", if (sp.contains("accent") && sp.getInt("accent", 0) != 0) sp.getInt("accent", 0) else 0xFF6A4CA8.toInt())
        set(v) = put("customSeed", v)
    /** 0 = Bulat (rounded keys), 1 = Kotak (squarer keys), 2 = Polos (letters without a key shape). */
    var keyShape: Int
        get() = i("keyShape", if (sp.contains("borderless") && !sp.getBoolean("borderless", true)) 0 else if (sp.contains("borderless")) 2 else 0)
        set(v) = put("keyShape", v)

    /** Users of the old theme picker keep a close match: Keqing/Lilac/Electro/Sakura -> purple, Classic -> ink, AMOLED -> graphite, Nord -> teal. */
    private fun migratedPalette(): String {
        if (!sp.contains("theme")) return if (android.os.Build.VERSION.SDK_INT >= 31) PALETTE_DYNAMIC else "ink"
        return when (sp.getInt("theme", 0)) { 0, 1, 2, 5 -> "keqing"; 3 -> "ink"; 4 -> "graphite"; 6 -> "teal"; else -> PALETTE_CUSTOM }
    }
    private fun migratedDark(): Int = when (sp.getInt("theme", 0)) { 1, 5 -> 1; else -> 2 }

    // ---------- motion ----------
    /** 0 = full, 1 = calm (no bounce), 2 = off. */
    override var motionLevel: Int
        get() = i("motionLevel", 0)
        set(v) = put("motionLevel", v)
    override fun motionSpeed(key: String) = i("mS_$key", 100)
    override fun motionBounce(key: String, def: Int) = i("mB_$key", def)
    fun setMotion(key: String, speed: Int, bounce: Int) = sp.edit().putInt("mS_$key", speed).putInt("mB_$key", bounce).apply()
    fun resetMotion(key: String) = sp.edit().remove("mS_$key").remove("mB_$key").apply()
    /** Changes whenever a motion setting changes, so caches know when to reload. */
    override var motionStamp: Int
        get() = i("motionStamp", 0)
        set(v) = put("motionStamp", v)

    var keyHeight: Int
        get() = i("keyHeight", 54)
        set(v) = put("keyHeight", v)
    var corner: Int
        get() = i("corner", 10)
        set(v) = put("corner", v)
    var language: Int // 0 = English, 1 = Indonesia, 2 = both, 3 = Japanese (romaji -> kana -> kanji)
        get() = i("language", 2)
        set(v) = put("language", v)
    var japaneseInCycle: Boolean // long-press space also switches to Japanese
        get() = b("japaneseInCycle", true)
        set(v) = put("japaneseInCycle", v)
    var jaFullSpace: Boolean // space in Japanese mode types a full-width space (　)
        get() = b("jaFullSpace", false)
        set(v) = put("jaFullSpace", v)
    var jaPredict: Boolean // completions in the Japanese candidate bar while typing
        get() = b("jaPredict", true)
        set(v) = put("jaPredict", v)
    var jaNextWord: Boolean // after a commit, suggest words that followed it before
        get() = b("jaNextWord", true)
        set(v) = put("jaNextWord", v)
    /** Haptic feedback on keys and in the app (switches, button groups, sliders). */
    override var haptics: Boolean
        get() = b("haptics", true)
        set(v) = put("haptics", v)
    var numberRow: Boolean
        get() = b("numberRow", true)
        set(v) = put("numberRow", v)
    var popups: Boolean
        get() = b("popups", true)
        set(v) = put("popups", v)
    var suggestions: Boolean
        get() = b("suggestions", true)
        set(v) = put("suggestions", v)
    var autoCorrect: Boolean
        get() = b("autoCorrect", true)
        set(v) = put("autoCorrect", v)
    var acLevel: Int // how sure autocorrect must be: 0 = careful, 1 = balanced, 2 = eager (index into Tune.levelTau)
        get() = i("acLevel", 1)
        set(v) = put("acLevel", v)
    var smartLm: Boolean // use the small language model (assets/nekolm.bin) when it is there
        get() = b("smartLm", true)
        set(v) = put("smartLm", v)
    var emojiSuggest: Boolean
        get() = b("emojiSuggest", true)
        set(v) = put("emojiSuggest", v)
    var learning: Boolean
        get() = b("learning", true)
        set(v) = put("learning", v)
    var incognito: Boolean
        get() = b("incognito", false)
        set(v) = put("incognito", v)
    var doubleSpace: Boolean
        get() = b("doubleSpace", true)
        set(v) = put("doubleSpace", v)

    var oneHand: Boolean
        get() = b("oneHand", false)
        set(v) = put("oneHand", v)
    var oneHandRight: Boolean
        get() = b("oneHandRight", true)
        set(v) = put("oneHandRight", v)
    var oneHandWidth: Int // percent of screen width
        get() = i("oneHandWidth", 82)
        set(v) = put("oneHandWidth", v)
    var clipboard: Boolean
        get() = b("clipboard", true)
        set(v) = put("clipboard", v)
    var clipTtl: Int // index into ClipStore.TTLS
        get() = i("clipTtl", 1)
        set(v) = put("clipTtl", v)
    var screenshots: Boolean
        get() = b("screenshots", false)
        set(v) = put("screenshots", v)

    var wallpaper: Boolean
        get() = b("wallpaper", false)
        set(v) = put("wallpaper", v)
    var wallpaperDim: Int
        get() = i("wallpaperDim", 45)
        set(v) = put("wallpaperDim", v)
    var glide: Boolean
        get() = b("glide", true)
        set(v) = put("glide", v)
    /** Show login chips from the autofill service (materialVault, Google Password Manager, …) in the bar (Android 11+). */
    var inlineAutofill: Boolean
        get() = b("inlineAutofill", true)
        set(v) = put("inlineAutofill", v)
    /** Draw those chips in the system's default style instead of the keyboard's (if a phone renders ours badly). */
    var inlinePlain: Boolean
        get() = b("inlinePlain", false)
        set(v) = put("inlinePlain", v)
    var skinTone: Int
        get() = i("skinTone", 0)
        set(v) = put("skinTone", v)
}
