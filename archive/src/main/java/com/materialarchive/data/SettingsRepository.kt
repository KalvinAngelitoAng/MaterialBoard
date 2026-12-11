package com.materialarchive.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.materialforu.design.tokens.Palettes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

enum class ReaderMode(val key: String, val label: String) {
    Scroll("scroll", "Gulir"),
    Slide("slide", "Geser"),
    Flip("flip", "Balik");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Scroll
    }
}

enum class ReaderFont(val key: String, val label: String) {
    Serif("serif", "Serif"),
    Sans("sans", "Flex"),
    Mono("mono", "Mono");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Serif
    }
}

enum class ReaderBg(val key: String, val label: String) {
    Theme("theme", "Tema"),
    Paper("paper", "Kertas"),
    Night("night", "Malam");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Theme
    }
}

data class AppSettings(
    /** 0 sistem, 1 terang, 2 gelap. */
    val themeMode: Int = 0,
    val palette: String = "keqing",
    val customHue: Float = 280f,
    val amoled: Boolean = false,
    /** Persen, 40–250. */
    val motionSpeed: Int = 100,
    /** Persen, 0–85. */
    val motionBounce: Int = 45,
    /** 0 penuh, 1 tenang (tanpa pantulan), 2 mati. Sama dengan materialBoard dan materialVault. */
    val motionLevel: Int = 0,
    val haptics: Boolean = true,
    val readerMode: ReaderMode = ReaderMode.Scroll,
    val fontSize: Float = 18f,
    val lineHeight: Float = 1.6f,
    val readerFont: ReaderFont = ReaderFont.Serif,
    val readerBg: ReaderBg = ReaderBg.Theme,
    val justify: Boolean = false,
    val showNotes: Boolean = true,
    val keepScreenOn: Boolean = true,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context, private val scope: CoroutineScope) {

    private val store = context.applicationContext.settingsStore

    private object Keys {
        val themeMode = intPreferencesKey("theme_mode")
        val palette = stringPreferencesKey("palette")
        val customHue = floatPreferencesKey("custom_hue")
        val amoled = booleanPreferencesKey("amoled")
        val motionSpeed = intPreferencesKey("motion_speed")
        val motionBounce = intPreferencesKey("motion_bounce")
        val motionLevel = intPreferencesKey("motion_level")
        val haptics = booleanPreferencesKey("haptics")
        val readerMode = stringPreferencesKey("reader_mode")
        val fontSize = floatPreferencesKey("font_size")
        val lineHeight = floatPreferencesKey("line_height")
        val readerFont = stringPreferencesKey("reader_font")
        val readerBg = stringPreferencesKey("reader_bg")
        val justify = booleanPreferencesKey("justify")
        val showNotes = booleanPreferencesKey("show_notes")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = (this[Keys.themeMode] ?: d.themeMode).coerceIn(0, 2),
            // id lama ("tinta", "zaitun", "bata", "grafit") menjadi id bersama dari design/tokens
            palette = Palettes.canonicalId(this[Keys.palette] ?: d.palette),
            customHue = (this[Keys.customHue] ?: d.customHue).coerceIn(0f, 360f),
            amoled = this[Keys.amoled] ?: d.amoled,
            motionSpeed = (this[Keys.motionSpeed] ?: d.motionSpeed).coerceIn(40, 250),
            motionBounce = (this[Keys.motionBounce] ?: d.motionBounce).coerceIn(0, 85),
            motionLevel = (this[Keys.motionLevel] ?: d.motionLevel).coerceIn(0, 2),
            haptics = this[Keys.haptics] ?: d.haptics,
            readerMode = ReaderMode.of(this[Keys.readerMode]),
            fontSize = (this[Keys.fontSize] ?: d.fontSize).coerceIn(14f, 28f),
            lineHeight = (this[Keys.lineHeight] ?: d.lineHeight).coerceIn(1.2f, 2.2f),
            readerFont = ReaderFont.of(this[Keys.readerFont]),
            readerBg = ReaderBg.of(this[Keys.readerBg]),
            justify = this[Keys.justify] ?: d.justify,
            showNotes = this[Keys.showNotes] ?: d.showNotes,
            keepScreenOn = this[Keys.keepScreenOn] ?: d.keepScreenOn,
        )
    }

    private val flow = store.data
        .catch { emit(emptyPreferences()) }
        .map { it.toSettings() }

    /**
     * Nilai awal dibaca sekali secara sinkron (file kecil, beberapa milidetik) supaya tema dan palet
     * sudah benar di frame pertama, tanpa kedipan dari nilai bawaan.
     */
    private val initial: AppSettings = runBlocking(Dispatchers.IO) {
        withTimeoutOrNull(1500) { flow.first() } ?: AppSettings()
    }

    val state: StateFlow<AppSettings> = flow.stateIn(scope, SharingStarted.Eagerly, initial)

    private fun <T> set(key: Preferences.Key<T>, value: T) {
        scope.launch {
            runCatching { store.edit { it[key] = value } }
        }
    }

    fun setThemeMode(v: Int) = set(Keys.themeMode, v.coerceIn(0, 2))
    fun setPalette(v: String) = set(Keys.palette, v)
    fun setCustomHue(v: Float) = set(Keys.customHue, v.coerceIn(0f, 360f))
    fun setAmoled(v: Boolean) = set(Keys.amoled, v)
    fun setMotionSpeed(v: Int) = set(Keys.motionSpeed, v.coerceIn(40, 250))
    fun setMotionBounce(v: Int) = set(Keys.motionBounce, v.coerceIn(0, 85))
    fun setMotionLevel(v: Int) = set(Keys.motionLevel, v.coerceIn(0, 2))
    fun setHaptics(v: Boolean) = set(Keys.haptics, v)
    fun setReaderMode(v: ReaderMode) = set(Keys.readerMode, v.key)
    fun setFontSize(v: Float) = set(Keys.fontSize, v.coerceIn(14f, 28f))
    fun setLineHeight(v: Float) = set(Keys.lineHeight, v.coerceIn(1.2f, 2.2f))
    fun setReaderFont(v: ReaderFont) = set(Keys.readerFont, v.key)
    fun setReaderBg(v: ReaderBg) = set(Keys.readerBg, v.key)
    fun setJustify(v: Boolean) = set(Keys.justify, v)
    fun setShowNotes(v: Boolean) = set(Keys.showNotes, v)
    fun setKeepScreenOn(v: Boolean) = set(Keys.keepScreenOn, v)
}
