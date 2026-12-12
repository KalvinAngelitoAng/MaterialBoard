package com.materialvault.store

import com.materialforu.design.tokens.Springs
import android.content.Context
import com.materialboard.mbui.MotionPrefs
import com.materialboard.mbui.PALETTE_DYNAMIC
import com.materialboard.mbui.ThemePrefs

/**
 * Settings that must be readable while the vault is locked: look, lock behaviour, attempt counter. None of them is
 * secret (they are the same for every user of the phone). Everything that reveals what is stored lives in the
 * encrypted body instead (VaultSettings).
 *
 * Someone who can write this file can only make the app less strict for themselves (e.g. a longer auto-lock); that
 * needs root, which the threat model leaves out.
 */
class VaultPrefs(context: Context) : ThemePrefs, MotionPrefs {
    override val ctx: Context = context.applicationContext ?: context
    private val sp = ctx.getSharedPreferences("materialvault", Context.MODE_PRIVATE)

    // ---- look (same palettes as materialBoard)
    override var palette: String
        get() = sp.getString("palette", null) ?: if (android.os.Build.VERSION.SDK_INT >= 31) PALETTE_DYNAMIC else "keqing"
        set(v) = sp.edit().putString("palette", v).apply()
    override var darkMode: Int
        get() = sp.getInt("darkMode", 0)
        set(v) = sp.edit().putInt("darkMode", v).apply()
    override var amoled: Boolean
        get() = sp.getBoolean("amoled", false)
        set(v) = sp.edit().putBoolean("amoled", v).apply()
    override var customSeed: Int
        get() = sp.getInt("customSeed", 0xFF6A4CA8.toInt())
        set(v) = sp.edit().putInt("customSeed", v).apply()

    // ---- motion: the vault uses the default springs; pages switch instantly, only touches animate.
    // The level (Penuh / Tenang / Mati) and haptics are the same settings as in materialBoard and materialArchive.
    override var motionLevel: Int
        get() = sp.getInt("motionLevel", 0)
        set(v) = sp.edit().putInt("motionLevel", v.coerceIn(0, 2)).putInt("motionStamp", motionStamp + 1).apply()
    override val motionStamp: Int get() = sp.getInt("motionStamp", 0)
    override var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) = sp.edit().putBoolean("haptics", v).apply()
    /** One speed for every animation, % (40–250). */
    var speed: Int
        get() = sp.getInt("motionSpeed", Springs.DEFAULT_SPEED)
        set(v) = sp.edit().putInt("motionSpeed", v).putInt("motionStamp", motionStamp + 1).apply()
    /** One bounce for every animation, % (0–85); until the user moves the slider each animation keeps its own. */
    var bounce: Int
        get() = sp.getInt("motionBounce", Springs.DEFAULT_BOUNCE)
        set(v) = sp.edit().putInt("motionBounce", v).putInt("motionStamp", motionStamp + 1).apply()
    override fun motionSpeed(key: String) = speed
    override fun motionBounce(key: String, def: Int) = if (sp.contains("motionBounce")) bounce else def

    // ---- lock
    /** Minutes of inactivity before locking; 0 = lock as soon as the app leaves the screen. Choices: 0, 1, 5, 15. */
    var autoLockMinutes: Int
        get() = sp.getInt("autoLock", 5)
        set(v) = sp.edit().putInt("autoLock", v).apply()
    var lockOnScreenOff: Boolean
        get() = sp.getBoolean("lockScreenOff", true)
        set(v) = sp.edit().putBoolean("lockScreenOff", v).apply()
    /** Ask for the fingerprint again before showing a password when the session is older than a minute. */
    var reauthToReveal: Boolean
        get() = sp.getBoolean("reauthReveal", false)
        set(v) = sp.edit().putBoolean("reauthReveal", v).apply()
    /** Seconds before a copied secret is wiped from the clipboard (0 = never). */
    var clipClearSeconds: Int
        get() = sp.getInt("clipClear", 30)
        set(v) = sp.edit().putInt("clipClear", v).apply()

    /** KDF target for transparent rehash: the parameters calibrated on this phone when the vault was made. */
    var kdfM: Int
        get() = sp.getInt("kdfM", 0)
        set(v) = sp.edit().putInt("kdfM", v).apply()
    var kdfT: Int
        get() = sp.getInt("kdfT", 0)
        set(v) = sp.edit().putInt("kdfT", v).apply()

    // ---- wrong-attempt backoff (see Lockout)
    var failedAttempts: Int
        get() = sp.getInt("failed", 0)
        set(v) = sp.edit().putInt("failed", v).apply()
    var lockoutUntil: Long
        get() = sp.getLong("lockoutUntil", 0)
        set(v) = sp.edit().putLong("lockoutUntil", v).apply()

    fun recordFailure(now: Long) {
        val f = failedAttempts + 1
        failedAttempts = f
        val d = Lockout.delayAfter(f)
        if (d > 0) lockoutUntil = now + d
    }

    fun recordSuccess() { sp.edit().putInt("failed", 0).putLong("lockoutUntil", 0).apply() }

    /** Onboarding finished (vault made, steps shown). */
    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()
}
