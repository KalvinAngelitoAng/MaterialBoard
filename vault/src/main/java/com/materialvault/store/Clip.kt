package com.materialvault.store

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copying a secret is the fallback when autofill is not possible. The clip is marked sensitive (Android 13+: hidden in
 * the clipboard preview and kept out of keyboard clipboard histories that honour the flag, including materialBoard)
 * and wiped after the chosen time and when the vault locks.
 */
object Clip {
    const val LABEL = "materialVault"
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    @Volatile private var ourStamp = 0L

    fun copy(ctx: Context, text: String, sensitive: Boolean, clearAfterSeconds: Int) {
        // the timer keeps the application, not the screen that copied: a closed screen can be freed at once
        val app = ctx.applicationContext ?: ctx
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(LABEL, text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                if (Build.VERSION.SDK_INT >= 33) putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                else putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        cm.setPrimaryClip(clip)
        ourStamp = clip.description.timestamp.takeIf { Build.VERSION.SDK_INT >= 26 } ?: System.currentTimeMillis()
        pending?.let { main.removeCallbacks(it) }
        if (sensitive && clearAfterSeconds > 0) {
            val r = Runnable { clearIfOurs(app) }
            pending = r
            main.postDelayed(r, clearAfterSeconds * 1000L)
        }
    }

    /**
     * Wipes the clipboard if it still holds our clip. When Android hides the clipboard from us (background apps on
     * Android 10+), we cannot tell, so we wipe anyway: losing a newer copy is better than leaving a password behind.
     */
    fun clearIfOurs(ctx: Context) {
        if (ourStamp == 0L) return
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val d = try { cm.primaryClipDescription } catch (e: Exception) { null }
        val ours = d == null || d.label == LABEL
        if (ours) {
            try { cm.clearPrimaryClip() } catch (e: Exception) { cm.setPrimaryClip(ClipData.newPlainText("", "")) }
        }
        ourStamp = 0L
        pending?.let { main.removeCallbacks(it) }
        pending = null
    }
}
