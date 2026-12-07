package com.nekokeys.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.hypot

/**
 * materialBoard's settings app, Material 3 Expressive, all hand-built views (no libraries).
 *
 * One activity, a stack of screens. Screens slide with a spring; changing the color palette or light/dark spreads
 * the new colors in a circle from the finger. Every look and motion setting has a live keyboard preview.
 */
class SettingsActivity : Activity() {

    private companion object {
        const val HOME = "home"; const val ALL = "all"; const val LOOK = "look"; const val MOTION = "motion"; const val LANG = "lang"
        const val ONEHAND = "onehand"; const val CLIP = "clip"; const val PRIVACY = "privacy"; const val ABOUT = "about"
        const val REQ_WALLPAPER = 31; const val REQ_SHOTS = 7
        val LANGS = arrayOf("English", "Indonesia", "EN • ID", "日本語")
    }

    private lateinit var prefs: Prefs
    private lateinit var t: KbTheme
    private lateinit var host: FrameLayout
    private var current: View? = null
    private val stack = arrayListOf(HOME)
    private val scrollMemo = HashMap<String, Int>()
    private var preview: KeyboardView? = null
    private var previewBar: SuggStrip? = null
    private var previewBox: FrameLayout? = null
    private var wpPrev: WallpaperDrawable? = null
    private var setupCard: LinearLayout? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Motion.load(prefs)
        t = themeOf(prefs)
        host = FrameLayout(this)
        setContentView(host)
        savedInstanceState?.getStringArrayList("stack")?.let { if (it.isNotEmpty()) { stack.clear(); stack.addAll(it) } }
        applyWindow()
        show(null)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putStringArrayList("stack", ArrayList(stack))
    }

    private var openedData = false

    override fun onResume() {
        super.onResume()
        refreshSetup()
        // the statistics can have changed while the learned-data screen was open
        if (openedData) {
            openedData = false
            if (stack.last() == PRIVACY && current != null) { rememberScroll(); host.removeView(current); current = null; show(null) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSetup()       // after the keyboard picker closes
    }

    override fun onPause() {
        Predictor.get(this).saveAsync()
        super.onPause()
    }

    override fun onDestroy() {
        releasePreview()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (stack.size > 1) { scrollMemo.remove(stack.last()); stack.removeAt(stack.size - 1); show(false) }
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun go(screen: String) { rememberScroll(); stack.add(screen); show(true) }

    private fun applyWindow() {
        window.statusBarColor = t.surface
        window.navigationBarColor = t.surface
        window.decorView.setBackgroundColor(t.surface)
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (t.dark) 0 else light, light)
        }
    }

    // ---------- navigation and transitions ----------

    private fun rememberScroll() { (current as? ScrollView)?.let { scrollMemo[stack.last()] = it.scrollY } }

    /** Builds the top screen. [forward]: true = push, false = pop, null = no transition. */
    private fun show(forward: Boolean?) {
        val old = current
        releasePreview()
        val v = build(stack.last())
        current = v
        host.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        scrollMemo[stack.last()]?.let { y -> v.post { (v as? ScrollView)?.scrollTo(0, y) } }
        if (old == null || forward == null) { old?.let { host.removeView(it) }; return }
        val w = host.width.toFloat().coerceAtLeast(1f)
        val dir = if (forward) 1f else -1f
        v.translationX = w * 0.22f * dir; v.alpha = 0f
        Anim.run(v, 380f, 2f * 1f * Math.sqrt(380.0).toFloat(), { p ->
            v.translationX = w * 0.22f * dir * (1 - p); v.alpha = p.coerceIn(0f, 1f)
            old.translationX = -w * 0.12f * dir * p; old.alpha = (1 - p * 1.6f).coerceIn(0f, 1f)
        }) { host.removeView(old) }
    }

    /** New colors spread from (x, y) in host coordinates over a snapshot of the old screen. */
    private fun retheme(from: View?) {
        val old = current ?: return
        rememberScroll()
        t = themeOf(prefs)
        if (Motion.level == Motion.OFF || host.width == 0 || from == null) { applyWindow(); host.removeView(old); current = null; show(null); return }
        val bmp = try { Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888) } catch (e: OutOfMemoryError) { null }
        if (bmp == null) { applyWindow(); host.removeView(old); current = null; show(null); return }
        host.draw(Canvas(bmp))
        val snap = ImageView(this).apply { setImageBitmap(bmp) }
        host.addView(snap, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        host.removeView(old)
        current = null
        show(null)
        applyWindow()
        val loc = IntArray(2); val hl = IntArray(2)
        from.getLocationInWindow(loc); host.getLocationInWindow(hl)
        val cx = loc[0] - hl[0] + from.width / 2; val cy = loc[1] - hl[1] + from.height / 2
        val nv = current ?: return
        nv.visibility = View.INVISIBLE
        nv.post {
            nv.visibility = View.VISIBLE
            val r = hypot(maxOf(cx, host.width - cx).toDouble(), maxOf(cy, host.height - cy).toDouble()).toFloat()
            try {
                ViewAnimationUtils.createCircularReveal(nv, cx, cy, 0f, r).apply {
                    duration = (520 * 100 / prefs.motionSpeed("ui").coerceIn(40, 250)).toLong()
                    interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(a: android.animation.Animator) { host.removeView(snap); bmp.recycle() }
                    })
                    start()
                }
            } catch (e: Exception) { host.removeView(snap); bmp.recycle() }
        }
    }

    private fun build(screen: String): View = when (screen) {
        ALL -> allSettings()
        LOOK -> lookScreen()
        MOTION -> motionScreen()
        LANG -> langScreen()
        ONEHAND -> oneHandScreen()
        CLIP -> clipScreen()
        PRIVACY -> privacyScreen()
        ABOUT -> aboutScreen()
        else -> homeScreen()
    }

    // ---------- small UI kit ----------

    private fun text(s: CharSequence, size: Float, weight: Int, color: Int, round: Int = 0) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); typeface = MbFont.get(this@SettingsActivity, weight, round)
        includeFontPadding = false
        setLineSpacing(dpf(size * 0.28f), 1f)
    }

    private fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { topMargin = top; bottomMargin = bottom }

    private fun rounded(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = dpf(r) }

    private fun ripple(bg: android.graphics.drawable.Drawable?, mask: android.graphics.drawable.Drawable? = null) =
        RippleDrawable(ColorStateList.valueOf((t.onSurface and 0x00FFFFFF) or 0x1F000000), bg, mask ?: bg ?: rounded(Color.WHITE, 0f))

    /** A screen: scrollable column with a large title (and a back button except on the home screen). */
    private fun page(title: String?, back: Boolean = true): Pair<ScrollView, LinearLayout> {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; setBackgroundColor(t.surface); clipToPadding = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(40)) }
        sv.addView(col)
        if (back) {
            val b = IconView(this, IconView.BACK, t.onSurface).apply {
                contentDescription = "Kembali"
                background = ripple(null, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) })
                setOnClickListener { @Suppress("DEPRECATION") onBackPressed() }
            }
            col.addView(b, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = -dp(8); topMargin = dp(8) })
        }
        if (title != null) col.addView(text(title, 30f, 650, t.onSurface).apply { letterSpacing = -0.01f },
            lp(top = dp(if (back) 12 else 24), bottom = dp(8)).apply { leftMargin = dp(4) })
        return sv to col
    }

    private fun sectionLabel(col: LinearLayout, s: String) {
        col.addView(text(s, 14f, 600, t.primary), lp(top = dp(24), bottom = dp(10)).apply { leftMargin = dp(16) })
    }

    /** A group of rows: 28 dp outer corners, 4 dp between rows, 2 dp gaps (Android 16 style). */
    private inner class Group(private val col: LinearLayout) {
        private val rows = ArrayList<View>()
        fun add(v: View): View { rows.add(v); return v }
        fun done() {
            rows.forEachIndexed { i, v ->
                val r = floatArrayOf(4f, 4f, 4f, 4f, 4f, 4f, 4f, 4f).map { dpf(it) }.toFloatArray()
                if (i == 0) { r[0] = dpf(28f); r[1] = dpf(28f); r[2] = dpf(28f); r[3] = dpf(28f) }
                if (i == rows.size - 1) { r[4] = dpf(28f); r[5] = dpf(28f); r[6] = dpf(28f); r[7] = dpf(28f) }
                val bgColor = (v.tag as? Int) ?: t.surfaceLow
                val bg = GradientDrawable().apply { setColor(bgColor); cornerRadii = r }
                v.background = if (v.isClickable) ripple(bg) else bg
                v.clipToOutline = true
                col.addView(v, lp(top = if (i == 0) 0 else dp(2)))
            }
        }
    }

    /** One row: optional leading icon, title, optional supporting text, optional trailing view. */
    private fun row(title: String, sub: String? = null, icon: Int = -1, trailing: View? = null, highlight: Boolean = false, onClick: (() -> Unit)? = null): LinearLayout {
        val fg = if (highlight) t.onPrimaryContainer else t.onSurface
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14)); minimumHeight = dp(64)
            if (highlight) tag = t.primaryContainer
        }
        if (icon >= 0) r.addView(IconView(this, icon, if (highlight) fg else t.onSurfaceVariant).apply { isClickable = false; isFocusable = false },
            LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(16) })
        val tc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text(title, 16f, if (highlight) 600 else 500, fg))
        if (sub != null) tc.addView(text(sub, 14f, 400, if (highlight) fg else t.onSurfaceVariant), lp(top = dp(2)))
        r.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) r.addView(trailing, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(12) })
        if (onClick != null) { r.isClickable = true; r.setOnClickListener { onClick() } }
        return r
    }

    private fun chevron() = IconView(this, IconView.CHEV_RIGHT, t.onSurfaceVariant).apply { isClickable = false; layoutParams = ViewGroup.LayoutParams(dp(24), dp(24)) }

    private fun switchRow(title: String, sub: String?, get: () -> Boolean, icon: Int = -1, set: (Boolean) -> Unit): LinearLayout {
        val sw = MbSwitch(this).apply { this.t = this@SettingsActivity.t; setInitial(get()); onChange = { v -> set(v); onLookChanged() } }
        return row(title, sub, icon, sw) { sw.toggle() }
    }

    private fun groupRow(title: String, sub: String?, group: MbButtonGroup): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        r.addView(text(title, 16f, 500, t.onSurface))
        if (sub != null) r.addView(text(sub, 14f, 400, t.onSurfaceVariant), lp(top = dp(2)))
        r.addView(group, lp(top = dp(12)))
        return r
    }

    private fun buttonGroup(labels: List<String>, sel: Int, onSel: (Int) -> Unit) =
        MbButtonGroup(this, labels).apply { this.t = this@SettingsActivity.t; setInitial(sel); onSelect = onSel }

    private fun sliderRow(title: String, lo: Int, hi: Int, unit: String, get: () -> Int, set: (Int) -> Unit): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(8)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val value = text("${get()}$unit", 14f, 600, t.onSurfaceVariant)
        head.addView(text(title, 16f, 500, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(value)
        r.addView(head)
        r.addView(MbSlider(this, lo, hi, unit).apply {
            this.t = this@SettingsActivity.t
            setValue(get())
            onChange = { v, _ -> set(v); value.text = "$v$unit"; onLookChanged() }
        }, lp())
        return r
    }

    private fun button(label: String, style: Int, onClick: () -> Unit): TextView {
        // style 0 = filled, 1 = tonal, 2 = text
        val bg = when (style) { 0 -> t.primary; 1 -> t.secondaryContainer; else -> Color.TRANSPARENT }
        val fg = when (style) { 0 -> t.onPrimary; 1 -> t.onSecondaryContainer; else -> t.primary }
        return text(label, 14f, 600, fg, 40).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), 0)
            minHeight = dp(44); minWidth = dp(64)
            background = ripple(GradientDrawable().apply { setColor(bg); cornerRadius = dpf(22f) })
            setOnClickListener { onClick() }
            Anim.pressable(this)
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    /** Something that changes the keyboard's look changed: refresh the live preview. */
    private fun onLookChanged() {
        Motion.load(prefs)
        preview?.let { kb ->
            kb.apply(prefs)
            kb.langLabel = LANGS[prefs.language.coerceIn(0, 3)]
            kb.japanese = prefs.language == 3
            applyPreviewBg()
        }
        previewBar?.setColors(themeOf(prefs))
        previewBox?.background = rounded(themeOf(prefs).surfaceContainer, 28f)
    }

    // ---------- keyboard preview ----------

    private fun previewBlock(col: LinearLayout, hint: String) {
        val box = FrameLayout(this).apply { background = rounded(themeOf(prefs).surfaceContainer, 28f); clipToOutline = true }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(4)) }
        val bar = SuggStrip(this).apply { setColors(themeOf(prefs)) }
        inner.addView(bar, lp(h = dp(48)))
        val kb = KeyboardView(this)
        inner.addView(kb, lp())
        box.addView(inner)
        col.addView(box, lp(top = dp(8)))
        col.addView(text(hint, 13f, 400, t.onSurfaceVariant).apply { gravity = Gravity.CENTER }, lp(top = dp(8)))
        preview = kb; previewBar = bar; previewBox = box
        kb.apply(prefs)
        kb.langLabel = LANGS[prefs.language.coerceIn(0, 3)]
        kb.japanese = prefs.language == 3
        bar.post { bar.set(if (prefs.language == 3) arrayOf("今日", "今日は", "京") else arrayOf("kemarin", "kemana", "kembali"), 1, -1) }
        applyPreviewBg()
    }

    private fun applyPreviewBg() {
        val kb = preview ?: return
        if (prefs.wallpaper && WallpaperStore.has(this)) {
            if (wpPrev == null) wpPrev = WallpaperStore.load(this, prefs.wallpaperDim)
            wpPrev?.dim = prefs.wallpaperDim
            kb.background = wpPrev
            kb.transparentBg = wpPrev != null
        } else {
            kb.background = null
            kb.transparentBg = false
            wpPrev?.release(); wpPrev = null
        }
    }

    private fun releasePreview() {
        preview?.background = null
        wpPrev?.release(); wpPrev = null
        preview = null; previewBar = null; previewBox = null
        setupCard = null
    }

    private fun tryField(col: LinearLayout, hint: String) {
        col.addView(EditText(this).apply {
            this.hint = hint
            textSize = 16f
            typeface = MbFont.get(this@SettingsActivity, 400)
            setTextColor(t.onSurface); setHintTextColor(t.onSurfaceVariant)
            background = rounded(t.surfaceHighest, 16f)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }, lp(top = dp(16)))
    }

    // ---------- home ----------

    private fun imeEnabled(): Boolean = try {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).enabledInputMethodList.any { it.packageName == packageName }
    } catch (e: Exception) { false }

    private fun imeDefault(): Boolean = try {
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith("$packageName/") == true
    } catch (e: Exception) { false }

    private var lastSetup = -1
    private fun refreshSetup() {
        val state = (if (imeEnabled()) 1 else 0) + (if (imeDefault()) 2 else 0)
        if (state == lastSetup) return
        val first = lastSetup == -1
        lastSetup = state
        if (!first && stack.last() == HOME && current != null) { rememberScroll(); host.removeView(current); current = null; show(null) }
    }

    private fun homeScreen(): View {
        val (sv, col) = page(null, back = false)
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon = ImageView(this).apply { try { setImageDrawable(packageManager.getApplicationIcon(packageName)) } catch (e: Exception) {} }
        head.addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
        col.addView(head, lp(top = dp(16)))
        col.addView(text("materialBoard", 36f, 700, t.onSurface).apply { letterSpacing = -0.02f }, lp(top = dp(28)))
        col.addView(text("Keyboard offline. Tanpa iklan, tanpa internet.", 16f, 400, t.onSurfaceVariant), lp(top = dp(6)))

        // setup card
        val enabled = imeEnabled(); val default = imeDefault()
        lastSetup = (if (enabled) 1 else 0) + (if (default) 2 else 0)
        val done = enabled && default
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(12))
            background = rounded(if (done) t.tertiaryContainer else t.primaryContainer, 28f)
        }
        val onCard = if (done) t.onTertiaryContainer else t.onPrimaryContainer
        val left = (if (enabled) 0 else 1) + (if (default) 0 else 1)
        card.addView(text(if (done) "SIAP DIPAKAI" else "$left LANGKAH LAGI", 12f, 600, onCard).apply { letterSpacing = 0.06f })
        card.addView(text(if (done) "Aktif" else "Belum aktif", 28f, 650, onCard), lp(top = dp(4), bottom = dp(12)))
        val steps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val g = Group(steps)
        g.add(stepRow(1, "Aktifkan materialBoard", "Pengaturan › Keyboard", enabled, "Buka", 0) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }.apply { tag = t.surfaceLowest })
        g.add(stepRow(2, "Jadikan utama", "Lewat ikon keyboard di bawah", default, "Pilih", if (enabled) 0 else 1) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }.apply { tag = t.surfaceLowest })
        g.done()
        card.addView(steps)
        col.addView(card, lp(top = dp(24)))
        setupCard = card
        tryField(col, "Coba ketik di sini…")

        col.addView(text("Atur", 16f, 600, t.onSurface), lp(top = dp(28), bottom = dp(12)).apply { leftMargin = dp(4) })
        val tiles = listOf(
            Tile(IconView.PALETTE, "Tampilan", "Warna, bentuk", t.primaryContainer, t.onPrimaryContainer, 12, 0.05f, LOOK),
            Tile(IconView.GLOBE, "Bahasa", LANGS[prefs.language.coerceIn(0, 3)], t.tertiaryContainer, t.onTertiaryContainer, 4, 0.12f, LANG),
            Tile(IconView.MOTION, "Gerak", arrayOf("Penuh", "Halus", "Mati")[prefs.motionLevel.coerceIn(0, 2)], t.secondaryContainer, t.onSecondaryContainer, -1, 0f, MOTION),
            Tile(IconView.LOCK, "Privasi", if (prefs.incognito) "Incognito" else "Belajar", t.surfaceHighest, t.onSurface, 0, 0f, PRIVACY))
        for (r in 0..1) {
            val rowL = LinearLayout(this)
            for (c in 0..1) {
                val tile = tileView(tiles[r * 2 + c])
                rowL.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (c == 0) rightMargin = dp(4) else leftMargin = dp(4) })
            }
            col.addView(rowL, lp(top = if (r == 0) 0 else dp(8)))
        }
        val all = Group(col)
        all.add(row("Semua pengaturan", "Mengetik, clipboard, tentang", IconView.GEAR, chevron()) { go(ALL) })
        col.addView(View(this), lp(h = dp(8)))
        all.done()
        val foot = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(20), 0, 0) }
        foot.addView(IconView(this, IconView.LOCK, t.onSurfaceVariant).apply { isClickable = false }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(8) })
        foot.addView(text("Tanpa izin internet. Semua data tetap di HP ini.", 13f, 400, t.onSurfaceVariant))
        col.addView(foot)
        return sv
    }

    private class Tile(val icon: Int, val title: String, val sub: String, val bg: Int, val fg: Int, val lobes: Int, val amp: Float, val target: String)

    private fun tileView(tl: Tile): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = ripple(rounded(t.surfaceLow, 28f)); clipToOutline = true
            isClickable = true
        }
        val holder = FrameLayout(this)
        val shape = if (tl.lobes == -1) ShapeBg(this, 0, 0f, 16f) else ShapeBg(this, tl.lobes, tl.amp)
        shape.color = tl.bg
        holder.addView(shape, FrameLayout.LayoutParams(dp(48), dp(48)))
        holder.addView(IconView(this, tl.icon, tl.fg).apply { isClickable = false }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        v.addView(holder, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
        val tc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text(tl.title, 16f, 600, t.onSurface))
        tc.addView(text(tl.sub, 14f, 400, t.onSurfaceVariant).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        v.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        v.setOnClickListener { shape.wiggle(); v.postDelayed({ go(tl.target) }, 90) }
        Anim.pressable(v, 0.97f)
        return v
    }

    private fun stepRow(n: Int, title: String, sub: String, done: Boolean, action: String, style: Int, onClick: () -> Unit): LinearLayout {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12)) }
        val badge = FrameLayout(this)
        val shape = if (n == 1) ShapeBg(this, 7, 0.08f) else ShapeBg(this, 4, 0.1f)
        shape.color = if (done) t.primary else if (n == 1) t.primary else t.secondaryContainer
        badge.addView(shape, FrameLayout.LayoutParams(dp(40), dp(40)))
        val onBadge = if (done || n == 1) t.onPrimary else t.onSecondaryContainer
        if (done) badge.addView(IconView(this, IconView.CHECK, onBadge).apply { isClickable = false }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        else badge.addView(text("$n", 16f, 700, onBadge).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(dp(40), dp(40)))
        r.addView(badge, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })
        val tc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(text(title, 16f, 500, t.onSurface))
        tc.addView(text(sub, 14f, 400, t.onSurfaceVariant), lp(top = dp(2)))
        r.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (done) r.addView(text("Selesai", 14f, 600, t.primary))
        else r.addView(button(action, style, onClick))
        return r
    }

    // ---------- all settings ----------

    private fun allSettings(): View {
        val (sv, col) = page("Pengaturan")
        sectionLabel(col, "Mengetik")
        Group(col).apply {
            add(row("Bahasa", LANGS[prefs.language.coerceIn(0, 3)], IconView.GLOBE, chevron()) { go(LANG) })
            add(switchRow("Koreksi otomatis", "Backspace langsung membatalkan koreksi", { prefs.autoCorrect }, IconView.CHECK) { prefs.autoCorrect = it })
            add(groupRow("Seberapa berani koreksi", "Kalau ragu, kata aslimu tetap dan pilihannya muncul di bar saran",
                buttonGroup(listOf("Hati-hati", "Seimbang", "Berani"), prefs.acLevel) { prefs.acLevel = it }))
            add(switchRow("Glide typing", "Geser jari melewati huruf", { prefs.glide }, IconView.KEYBOARD) { prefs.glide = it })
            add(switchRow("Saran kata", "Tampil di atas keyboard", { prefs.suggestions }) { prefs.suggestions = it })
            add(switchRow("Prediksi pintar", "Model bahasa kecil di HP membuat saran peka kalimat", { prefs.smartLm }) { prefs.smartLm = it })
            add(switchRow("Saran emoji", "Emoji muncul setelah kata seperti \"love\" atau \"kucing\"", { prefs.emojiSuggest }) { prefs.emojiSuggest = it })
            add(switchRow("Spasi dua kali jadi titik", null, { prefs.doubleSpace }) { prefs.doubleSpace = it })
        }.done()
        sectionLabel(col, "Tampilan")
        Group(col).apply {
            add(row("Tema & tombol", paletteName(), IconView.PALETTE, chevron()) { go(LOOK) })
            add(row("Gerak", arrayOf("Penuh", "Halus", "Mati")[prefs.motionLevel.coerceIn(0, 2)], IconView.MOTION, chevron()) { go(MOTION) })
            add(row("Mode satu tangan", if (prefs.oneHand) "Aktif" else "Mati", IconView.ONEHAND, chevron()) { go(ONEHAND) })
        }.done()
        sectionLabel(col, "Lainnya")
        Group(col).apply {
            add(row("Clipboard, emoji & GIF", if (prefs.clipboard) "Riwayat aktif" else "Riwayat mati", IconView.CLIP, chevron()) { go(CLIP) })
            add(row("Privasi", if (prefs.incognito) "Incognito aktif" else "Belajar dari ketikan", IconView.LOCK, chevron()) { go(PRIVACY) })
            add(row("Tentang", "Kamus, font dan lisensi", IconView.INFO, chevron()) { go(ABOUT) })
        }.done()
        tryField(col, "Coba ketik di sini…")
        return sv
    }

    private fun paletteName(): String = when (prefs.palette) {
        PALETTE_DYNAMIC -> "Warna wallpaper"
        PALETTE_CUSTOM -> "Kustom"
        else -> paletteById(prefs.palette)?.label ?: "Biru tinta"
    }

    // ---------- look ----------

    private fun lookScreen(): View {
        val (sv, col) = page("Tampilan")
        previewBlock(col, "Ketuk tombolnya untuk merasakan gerakannya.")

        sectionLabel(col, "Warna")
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = ArrayList<Triple<String, String, IntArray>>()
        if (Build.VERSION.SDK_INT >= 31) dynamicScheme(this, false)?.let { items.add(Triple(PALETTE_DYNAMIC, "Wallpaper", intArrayOf(it.primary, it.secondaryContainer, it.tertiaryContainer))) }
        for (p in PALETTES) items.add(Triple(p.id, p.label, p.swatch))
        val cs = Tonal.scheme(prefs.customSeed, false)
        items.add(Triple(PALETTE_CUSTOM, "Kustom", intArrayOf(cs.primary, cs.secondaryContainer, cs.tertiaryContainer)))
        var rowL: LinearLayout? = null
        items.forEachIndexed { i, (id, label, colors) ->
            if (i % 4 == 0) { rowL = LinearLayout(this); grid.addView(rowL, lp(top = if (i == 0) 0 else dp(12))) }
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val sw = PaletteSwatch(this, colors).apply { this.t = this@SettingsActivity.t; setInitial(prefs.palette == id); contentDescription = label }
            sw.setOnClickListener {
                if (id == PALETTE_CUSTOM) colorDialog("Warna kustom", prefs.customSeed) { c -> prefs.customSeed = c; prefs.palette = PALETTE_CUSTOM; retheme(sw) }
                else if (prefs.palette != id) { prefs.palette = id; retheme(sw) }
            }
            cell.addView(sw)
            cell.addView(text(label, 12f, if (prefs.palette == id) 600 else 500, if (prefs.palette == id) t.onSurface else t.onSurfaceVariant).apply {
                gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }, lp(top = dp(4)))
            rowL!!.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        val last = rowL
        if (last != null) while (last.childCount < 4) last.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        col.addView(grid, lp(top = dp(4), bottom = dp(8)))

        Group(col).apply {
            val modeGroup = buttonGroup(listOf("Otomatis", "Terang", "Gelap"), prefs.darkMode.coerceIn(0, 2)) { }
            modeGroup.onSelect = { i -> prefs.darkMode = i; modeGroup.postDelayed({ retheme(modeGroup) }, 120) }
            add(groupRow("Mode", "Otomatis mengikuti pengaturan HP", modeGroup))
            add(switchRow("Hitam pekat", "Latar hitam murni saat mode gelap (hemat baterai di layar AMOLED)", { prefs.amoled }) { v ->
                prefs.amoled = v; if (isDark(prefs)) current?.postDelayed({ retheme(current) }, 150)
            })
        }.done()

        sectionLabel(col, "Tombol")
        Group(col).apply {
            add(groupRow("Bentuk tombol", null, buttonGroup(listOf("Bulat", "Kotak", "Polos"), prefs.keyShape) { prefs.keyShape = it; onLookChanged() }))
            add(sliderRow("Tinggi tombol", 40, 70, " dp", { prefs.keyHeight }) { prefs.keyHeight = it })
            add(switchRow("Baris angka", "Angka di atas huruf", { prefs.numberRow }) { prefs.numberRow = it })
            add(switchRow("Pratinjau tombol", "Gelembung huruf saat ditekan", { prefs.popups }) { prefs.popups = it })
            add(switchRow("Getaran", "Umpan balik tiap ketukan", { prefs.haptics }) { prefs.haptics = it })
        }.done()

        sectionLabel(col, "Foto latar")
        Group(col).apply {
            add(row(if (WallpaperStore.has(this@SettingsActivity)) "Ganti foto" else "Pilih foto dari galeri", "Foto jadi latar keyboard", IconView.IMAGE, chevron()) {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_WALLPAPER)
            })
            if (WallpaperStore.has(this@SettingsActivity)) {
                add(switchRow("Pakai foto latar", null, { prefs.wallpaper }) { prefs.wallpaper = it })
                add(sliderRow("Redupkan", 0, 85, " %", { prefs.wallpaperDim }) { prefs.wallpaperDim = it })
                add(row("Hapus foto", null, IconView.TRASH) {
                    prefs.wallpaper = false; WallpaperStore.clear(this@SettingsActivity); applyPreviewBg(); rememberScroll(); host.removeView(current); current = null; show(null)
                })
            }
        }.done()

        sectionLabel(col, "Gerak")
        Group(col).apply {
            add(groupRow("Tingkat gerak", "Halus: tanpa pantulan. Mati: untuk yang sensitif gerak.",
                buttonGroup(listOf("Penuh", "Halus", "Mati"), prefs.motionLevel.coerceIn(0, 2)) { prefs.motionLevel = it; bumpMotion() }))
            add(row("Atur tiap gerak", "Kecepatan dan pantulan per animasi", IconView.MOTION, chevron()) { go(MOTION) })
        }.done()
        return sv
    }

    private fun bumpMotion() { prefs.motionStamp = prefs.motionStamp + 1; Motion.load(prefs); onLookChanged() }

    // ---------- motion ----------

    private fun motionScreen(): View {
        val (sv, col) = page("Gerak")
        col.addView(text("Setiap animasi adalah pegas: kecepatan mengatur seberapa cepat ia sampai, pantulan seberapa banyak ia memantul sebelum diam.",
            15f, 400, t.onSurfaceVariant), lp(bottom = dp(8)).apply { leftMargin = dp(4); rightMargin = dp(4) })
        previewBlock(col, "Ketuk dan geser di tombol untuk mencoba.")
        tryField(col, "Atau coba dengan keyboard asli di sini…")
        sectionLabel(col, "Tingkat gerak")
        Group(col).apply {
            add(groupRow("Semua animasi", null, buttonGroup(listOf("Penuh", "Halus", "Mati"), prefs.motionLevel.coerceIn(0, 2)) { prefs.motionLevel = it; bumpMotion() }))
        }.done()
        sectionLabel(col, "Atur tiap gerak")
        for (spec in Motion.SPECS) {
            val g = Group(col)
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(8), dp(8)) }
            val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            head.addView(text(spec.label, 16f, 600, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            box.addView(head)
            val speedRow = sliderLine("Kecepatan", 40, 250, " %", prefs.motionSpeed(spec.key)) { v -> prefs.setMotion(spec.key, v, prefs.motionBounce(spec.key, spec.defaultBounce)); bumpMotion() }
            val bounceRow = sliderLine("Pantulan", 0, 85, " %", prefs.motionBounce(spec.key, spec.defaultBounce)) { v -> prefs.setMotion(spec.key, prefs.motionSpeed(spec.key), v); bumpMotion() }
            head.addView(button("Reset", 2) {
                prefs.resetMotion(spec.key); bumpMotion()
                (speedRow.getChildAt(1) as MbSlider).setValue(100, true); (speedRow.getChildAt(2) as TextView).text = "100 %"
                (bounceRow.getChildAt(1) as MbSlider).setValue(spec.defaultBounce, true); (bounceRow.getChildAt(2) as TextView).text = "${spec.defaultBounce} %"
            })
            box.addView(speedRow); box.addView(bounceRow)
            g.add(box)
            g.done()
            col.addView(View(this), lp(h = dp(8)))
        }
        col.addView(button("Kembalikan semua ke bawaan", 1) {
            for (s in Motion.SPECS) prefs.resetMotion(s.key)
            prefs.motionLevel = 0; bumpMotion()
            rememberScroll(); host.removeView(current); current = null; show(null)
        }, lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, top = dp(16)))
        return sv
    }

    private fun sliderLine(label: String, lo: Int, hi: Int, unit: String, value: Int, set: (Int) -> Unit): LinearLayout {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val v = text("$value$unit", 13f, 600, t.onSurface).apply { gravity = Gravity.END }
        r.addView(text(label, 13f, 500, t.onSurfaceVariant), LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(MbSlider(this, lo, hi, unit).apply {
            this.t = this@SettingsActivity.t; setValue(value)
            onChange = { x, _ -> set(x); v.text = "$x$unit" }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(v, LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT))
        return r
    }

    // ---------- languages ----------

    private fun langScreen(): View {
        val (sv, col) = page("Bahasa")
        sectionLabel(col, "Bahasa utama")
        val subs = arrayOf(null, "Termasuk bahasa chat: gue, nggak, banget", "Dua bahasa sekaligus, deteksi per kata", "Romaji → かな → 漢字")
        Group(col).apply {
            for (i in 0..3) {
                val sel = prefs.language == i
                add(row(LANGS[i], subs[i], -1, if (sel) IconView(this@SettingsActivity, IconView.CHECK, t.onPrimaryContainer).apply {
                    isClickable = false; layoutParams = ViewGroup.LayoutParams(dp(24), dp(24))
                } else null, highlight = sel) {
                    if (prefs.language != i) { prefs.language = i; rememberScroll(); host.removeView(current); current = null; show(null) }
                })
            }
        }.done()
        sectionLabel(col, "日本語")
        Group(col).apply {
            add(switchRow("Ada di siklus tahan-spasi", "Tahan spasi: English → Indonesia → EN • ID → 日本語", { prefs.japaneseInCycle }) { prefs.japaneseInCycle = it })
            add(switchRow("Prediksi saat mengetik", "ありが → ありがとう", { prefs.jaPredict }) { prefs.jaPredict = it })
            add(switchRow("Saran kata berikutnya", "Kata yang biasa kamu ketik sesudahnya", { prefs.jaNextWord }) { prefs.jaNextWord = it })
            add(switchRow("Spasi lebar penuh", "Spasi mengetik 「　」", { prefs.jaFullSpace }) { prefs.jaFullSpace = it })
        }.done()
        val info = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), 0, 0) }
        info.addView(text("Kamus Mozc · 1,07 juta kata · offline", 14f, 400, t.onSurfaceVariant), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        info.addView(button("Hapus riwayat", 2) { JaEngine.clearHistory(this); toast("Riwayat konversi Jepang dihapus") })
        col.addView(info)
        return sv
    }

    // ---------- one hand ----------

    private fun oneHandScreen(): View {
        val (sv, col) = page("Mode satu tangan")
        col.addView(text("Keyboard mengecil ke satu sisi. Bisa juga dari ikon di bar atas keyboard.", 15f, 400, t.onSurfaceVariant), lp(bottom = dp(16)).apply { leftMargin = dp(4) })
        Group(col).apply {
            add(switchRow("Aktifkan", null, { prefs.oneHand }, IconView.ONEHAND) { prefs.oneHand = it })
            add(switchRow("Di sisi kanan", null, { prefs.oneHandRight }) { prefs.oneHandRight = it })
            add(sliderRow("Lebar keyboard", 70, 92, " %", { prefs.oneHandWidth }) { prefs.oneHandWidth = it })
        }.done()
        return sv
    }

    // ---------- clipboard ----------

    private fun clipScreen(): View {
        val (sv, col) = page("Clipboard & emoji")
        Group(col).apply {
            add(switchRow("Riwayat clipboard", "Simpan banyak teks dan gambar yang kamu salin", { prefs.clipboard }, IconView.CLIP) { prefs.clipboard = it })
            add(groupRow("Hapus otomatis setelah", "Item yang disematkan tidak pernah terhapus otomatis",
                buttonGroup(listOf("1 jam", "1 hari", "1 mgg", "Tidak"), prefs.clipTtl.coerceIn(0, 3)) { prefs.clipTtl = it }))
            val sw = MbSwitch(this@SettingsActivity).apply { this.t = this@SettingsActivity.t; setInitial(prefs.screenshots && Screenshots.granted(this@SettingsActivity)) }
            sw.onChange = { v ->
                if (v && !Screenshots.granted(this@SettingsActivity)) { sw.setInitial(false); requestPermissions(arrayOf(Screenshots.permission()), REQ_SHOTS) }
                else prefs.screenshots = v
            }
            add(row("Screenshot terbaru", "Butuh izin foto. Hanya membaca folder Screenshots, tanpa menyalin.", IconView.IMAGE, sw) { sw.toggle() })
        }.done()
        sectionLabel(col, "Kelola")
        Group(col).apply {
            add(row("Tambah GIF atau stiker", "Ke koleksimu sendiri, tanpa pencarian online", IconView.PLUS, chevron()) {
                startActivity(Intent(this@SettingsActivity, PickerActivity::class.java))
            })
            add(row("Hapus emoji terbaru", null, IconView.FACE) { EmojiData.clearRecents(this@SettingsActivity); toast("Emoji terbaru dihapus") })
            add(row("Hapus semua riwayat clipboard", null, IconView.TRASH) { ClipStore.get(this@SettingsActivity).clearAll(); toast("Riwayat clipboard dihapus") })
        }.done()
        return sv
    }

    // ---------- privacy ----------

    private fun privacyScreen(): View {
        val (sv, col) = page("Privasi")
        val facts = listOf(
            "Tanpa izin internet. Android memblokir semua data keluar.",
            "Tanpa library pihak ketiga, analytics, atau backup cloud.",
            "Kolom password tidak pernah dipelajari.",
            "Riwayat clipboard hanya di HP ini. Salinan bertanda sensitif dilewati.",
            "GIF hanya dari koleksimu sendiri, tidak ada pencarian online.")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(8)); background = rounded(t.surfaceLow, 28f) }
        for (f in facts) {
            val r = LinearLayout(this).apply { setPadding(0, 0, 0, dp(12)) }
            r.addView(IconView(this, IconView.CHECK, t.primary).apply { isClickable = false }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(12) })
            r.addView(text(f, 15f, 400, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            box.addView(r)
        }
        col.addView(box, lp(top = dp(8)))
        sectionLabel(col, "Belajar")
        val stats = text("", 14f, 400, t.onSurfaceVariant)
        fun showStats() {
            val st = Predictor.get(this).stats()
            val kb = st.bytes / 1024.0
            stats.text = String.format("Saat ini %d kata baru dan %d pasangan kata (%s). Batas 5.000 kata dan 40.000 pasangan; yang jarang dipakai memudar sendiri.",
                st.words, st.pairs, if (kb >= 1024) String.format("%.1f MB", kb / 1024) else String.format("%.0f KB", kb))
        }
        Group(col).apply {
            add(row("Lihat & kelola data belajar", "Hapus salah ketik yang terlanjur dipelajari, blokir, atau tambah kata", IconView.KEYBOARD, chevron()) {
                openedData = true
                startActivity(Intent(this@SettingsActivity, LearnedDataActivity::class.java))
            })
            add(switchRow("Belajar dari ketikan saya", "Kata baru dan pasangan kata, hanya di HP ini", { prefs.learning }) { prefs.learning = it })
            add(switchRow("Mode incognito", "Berhenti belajar sementara", { prefs.incognito }) { prefs.incognito = it })
        }.done()
        showStats()
        col.addView(stats, lp(top = dp(12)).apply { leftMargin = dp(16); rightMargin = dp(16) })
        col.addView(button("Hapus semua data belajar", 1) { Predictor.get(this).clearAll(); toast("Data belajar dihapus"); showStats() },
            lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, top = dp(16)).apply { leftMargin = dp(8) })
        return sv
    }

    // ---------- about ----------

    private fun aboutScreen(): View {
        val (sv, col) = page("Tentang")
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        col.addView(text("materialBoard $ver", 16f, 600, t.onSurface), lp(top = dp(4), bottom = dp(16)).apply { leftMargin = dp(4) })
        val parts = listOf(
            "Kamus Inggris dan Indonesia" to "Kamus Inggris (60 ribu kata) dan Indonesia (50 ribu kata, termasuk bahasa chat seperti gue, nggak, banget) disusun dari frekuensi kata subtitle OpenSubtitles (FrequencyWords oleh Hermit Dave, CC BY-SA 4.0), lalu disaring dengan Hunspell dan daftar KBBI.",
            "Kamus Jepang" to "Sekitar 1 juta kata dan tabel sambungan kelas kata dari kamus open-source Mozc (Google Japanese Input, BSD-3-Clause), yang memakai IPAdic (NAIST) dan kamus Okinawa. Disalin sekali ke penyimpanan aplikasi (sekitar 22 MB) saat pertama dipakai.",
            "Huruf" to "Google Sans Flex (SIL Open Font License 1.1), dipangkas ke huruf Latin. Kana dan kanji memakai huruf bawaan HP.",
            "Emoji" to "Daftar emoji dari Unicode (lewat muan/unicode-emoji-json, MIT); nama untuk pencarian dari Unicode CLDR.")
        for ((h, b) in parts) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)); background = rounded(t.surfaceLow, 24f) }
            box.addView(text(h, 16f, 600, t.onSurface))
            box.addView(text(b, 14f, 400, t.onSurfaceVariant), lp(top = dp(6)))
            col.addView(box, lp(bottom = dp(8)))
        }
        col.addView(text("Semua dibaca dari dalam aplikasi. Tidak ada yang diunduh.", 14f, 400, t.onSurfaceVariant), lp(top = dp(8)).apply { leftMargin = dp(4) })
        return sv
    }

    // ---------- results ----------

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_WALLPAPER && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            Thread {
                val ok = WallpaperStore.saveFrom(applicationContext, uri)
                runOnUiThread {
                    if (ok) {
                        prefs.wallpaper = true
                        wpPrev?.release(); wpPrev = null
                        rememberScroll(); current?.let { host.removeView(it) }; current = null; show(null)
                    } else toast("Gagal membaca gambar")
                }
            }.start()
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == REQ_SHOTS) {
            val ok = res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED
            prefs.screenshots = ok
            if (!ok) toast("Izin ditolak")
            rememberScroll(); current?.let { host.removeView(it) }; current = null; show(null)
        }
    }

    // ---------- custom color ----------

    private fun colorDialog(title: String, initial: Int, onPick: (Int) -> Unit) {
        val wheel = ColorWheelView(this).apply { setColor(initial) }
        val bright = SeekBar(this).apply { max = 100; progress = (wheel.bright * 100).toInt() }
        val hex = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(7))
            setSingleLine()
        }
        val swatch = View(this)
        var updating = false
        fun syncUi() {
            val c = wheel.getColor()
            updating = true
            hex.setText(String.format("#%06X", c and 0xFFFFFF))
            updating = false
            swatch.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
        }
        wheel.onChange = { bright.progress = (wheel.bright * 100).toInt(); syncUi() }
        bright.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) { if (fromUser) { wheel.bright = v / 100f; syncUi() } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        hex.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                if (updating) return
                val tx = e.toString().trim().removePrefix("#")
                if (tx.length == 6) try {
                    wheel.setColor(Color.parseColor("#$tx"))
                    bright.progress = (wheel.bright * 100).toInt()
                    swatch.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(wheel.getColor()) }
                } catch (ex: IllegalArgumentException) { }
            }
        })
        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(swatch, LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(12) })
        bottom.addView(hex, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(text("Semua warna keyboard dibuat dari satu warna ini.", 14f, 400, Color.GRAY))
            addView(wheel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)).apply { topMargin = dp(8) })
            addView(text("Terang", 13f, 500, Color.GRAY).apply { setPadding(0, dp(8), 0, 0) })
            addView(bright)
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        syncUi()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Pakai") { _, _ -> onPick(wheel.getColor()) }
            .setNegativeButton("Batal", null)
            .show()
    }
}
