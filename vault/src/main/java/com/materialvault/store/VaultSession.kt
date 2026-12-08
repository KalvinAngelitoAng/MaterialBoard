package com.materialvault.store

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.materialvault.crypto.KdfParams
import java.io.File

/**
 * The one vault of this process. Activities and MvAutofillService run in the same process, so one unlock serves both.
 *
 * The session locks (VK and document dropped) when:
 *  - nothing happened for the auto-lock time (default 5 min; 0 = as soon as no materialVault screen is visible),
 *  - the screen turns off (on by default),
 *  - "Kunci sekarang" (in the app or the Quick Settings tile),
 *  - the process dies (nothing but the encrypted file is ever on disk).
 */
object VaultSession {
    @Volatile private var storeRef: VaultStore? = null
    private lateinit var prefs: VaultPrefs
    private val main = Handler(Looper.getMainLooper())
    private var started = 0
    private val tick = object : Runnable {
        override fun run() {
            val s = storeRef ?: return
            if (s.isOpen) {
                val mins = prefs.autoLockMinutes
                if (mins > 0) s.lockIfIdle(mins * 60_000L)
                if (s.isOpen) main.postDelayed(this, 10_000)
            }
        }
    }

    val store: VaultStore get() = storeRef ?: throw IllegalStateException("VaultSession.init not called")

    fun init(app: Application) {
        if (storeRef != null) return
        prefs = VaultPrefs(app)
        val s = VaultStore(File(app.filesDir, "vault"))
        storeRef = s
        s.addListener { open ->
            main.removeCallbacks(tick)
            if (open) main.postDelayed(tick, 10_000)
            else { Clip.clearIfOurs(app); com.materialvault.autofill.PendingSaves.clear() }
        }
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { if (prefs.lockOnScreenOff) s.lock() }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF))
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { started++ }
            override fun onActivityStopped(a: Activity) {
                started--
                // "segera": lock when the last materialVault screen leaves (a config change restarts it at once, so wait a beat)
                if (started <= 0 && prefs.autoLockMinutes == 0) main.postDelayed({ if (started <= 0) s.lock() }, 700)
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    /** The KDF parameters to keep (rehash target), as calibrated on this phone. */
    fun target(ctx: Context): KdfParams {
        val p = VaultPrefs(ctx)
        return if (p.kdfM > 0 && p.kdfT > 0) KdfParams(KdfParams.ARGON2ID, p.kdfM, p.kdfT, 1) else KdfParams.DEFAULT
    }

    fun touch() { storeRef?.touch() }
    fun lockNow() { storeRef?.lock() }
}
