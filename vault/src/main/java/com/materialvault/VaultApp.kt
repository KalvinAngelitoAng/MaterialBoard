package com.materialvault

import android.app.Application
import com.materialvault.store.VaultSession

/** Sets up the process-wide vault session (auto-lock, screen-off lock) before any activity or the autofill service runs. */
class VaultApp : Application() {
    override fun onCreate() {
        super.onCreate()
        VaultSession.init(this)
    }
}
