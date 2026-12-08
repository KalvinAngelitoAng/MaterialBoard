package com.materialvault

import android.app.Application
import com.materialvault.autofill.Psl
import com.materialvault.store.VaultSession

/** Sets up the process-wide vault session (auto-lock, screen-off lock) before any activity or the autofill service runs. */
class VaultApp : Application() {
    override fun onCreate() {
        super.onCreate()
        VaultSession.init(this)
        // read the Public Suffix List now, so the first fill request does not wait for it (Psl.get is synchronized:
        // a request that arrives meanwhile simply waits for this same load instead of starting a second one)
        Thread({ try { Psl.get(this) } catch (e: Exception) { } }, "materialvault-psl").apply {
            isDaemon = true; priority = Thread.MIN_PRIORITY
        }.start()
    }
}
