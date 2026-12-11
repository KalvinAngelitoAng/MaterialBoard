package com.materialvault.ui

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowInsetsController
import android.view.WindowManager
import com.materialboard.mbui.KbTheme
import com.materialboard.mbui.Motion
import com.materialboard.mbui.themeOf
import com.materialvault.store.VaultPrefs
import com.materialvault.store.VaultSession
import java.util.concurrent.Executors

/**
 * Base of every materialVault window: FLAG_SECURE (no screenshots, screen recording or Recents preview), the shared
 * theme, and "the user did something" for the auto-lock timer. Slow work (key derivation) runs on [bg].
 */
abstract class VaultActivity : Activity() {
    lateinit var prefs: VaultPrefs
    lateinit var t: KbTheme
    lateinit var kit: Kit
    protected val ui = Handler(Looper.getMainLooper())
    private val lockListener: (Boolean) -> Unit = { open -> ui.post { if (!isFinishing && !isDestroyed) onLockChanged(open) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        actionBar?.hide()
        prefs = VaultPrefs(this)
        Motion.load(prefs)
        t = themeOf(prefs)
        kit = Kit(this, t)
        VaultSession.store.addListener(lockListener)
    }

    override fun onDestroy() {
        VaultSession.store.removeListener(lockListener)
        super.onDestroy()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        VaultSession.touch()
    }

    /** Called on the main thread when the vault opens or locks. */
    open fun onLockChanged(open: Boolean) {}

    protected fun applyWindowColors(bg: Int = t.surface) {
        // Android 15+ ignores the two bar colors and draws the window behind the bars: the decor background shows there
        window.decorView.setBackgroundColor(bg)
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION") window.statusBarColor = bg
            @Suppress("DEPRECATION") window.navigationBarColor = bg
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (t.dark) 0 else light, light)
        }
    }

    /** Runs [work] off the main thread, then [done] on it (with the result or the exception). */
    fun <T> async(work: () -> T, done: (Result<T>) -> Unit) {
        bg.execute {
            val r = runCatching(work)
            ui.post { if (!isDestroyed) done(r) }
        }
    }

    companion object {
        val bg = Executors.newSingleThreadExecutor { r -> Thread(r, "materialvault-kdf").apply { isDaemon = true } }
    }
}
