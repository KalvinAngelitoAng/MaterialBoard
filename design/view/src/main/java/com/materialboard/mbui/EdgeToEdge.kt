package com.materialboard.mbui

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets

/**
 * Edge-to-edge for the View apps. From targetSdk 35, Android 15+ draws every window behind the status bar, the
 * navigation bar and the display cutout, ignores statusBarColor / navigationBarColor, and no longer resizes the
 * window for the keyboard (adjustResize). These helpers pad a view by those insets so nothing hides behind them.
 * On Android 14 and older the window still fits the system bars by itself, so they do nothing there.
 */
object EdgeToEdge {
    /** Is this window drawn edge to edge (Android 15+, the apps target 35+)? */
    val active: Boolean get() = Build.VERSION.SDK_INT >= 35

    /** Status and navigation bar colors, on Android 14 and older only (15+ ignores them; the APIs are deprecated). */
    @Suppress("DEPRECATION")
    fun barColors(window: Window, status: Int, navigation: Int) {
        if (Build.VERSION.SDK_INT >= 35) return
        window.statusBarColor = status
        window.navigationBarColor = navigation
    }

    /**
     * Pads [view] (on top of its own padding) by the system bars and the display cutout, and its bottom by the
     * on-screen keyboard when that is taller. [top] = false leaves the status bar side alone (bottom sheets).
     */
    fun padForSystemBars(view: View, top: Boolean = true, ime: Boolean = true) {
        if (Build.VERSION.SDK_INT < 35) return
        val l = view.paddingLeft; val t = view.paddingTop; val r = view.paddingRight; val b = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val kb = if (ime) insets.getInsets(WindowInsets.Type.ime()).bottom else 0
            v.setPadding(l + bars.left, t + (if (top) bars.top else 0), r + bars.right, b + maxOf(bars.bottom, kb))
            WindowInsets.CONSUMED
        }
        if (view.isAttachedToWindow) view.requestApplyInsets()
        else view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { v.removeOnAttachStateChangeListener(this); v.requestApplyInsets() }
            override fun onViewDetachedFromWindow(v: View) {}
        })
    }

    /**
     * For an input method's root view: pads only the bottom by the navigation bar and the IME's own caption bar
     * (the back / switch-keyboard row some phones draw under keyboards), so the keys stay above them while the
     * keyboard's background still reaches the bottom edge.
     */
    fun padImeBottom(view: View) {
        if (Build.VERSION.SDK_INT < 35) return
        val b = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            val nav = insets.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.captionBar())
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, b + nav.bottom)
            insets
        }
        if (view.isAttachedToWindow) view.requestApplyInsets()
    }
}
