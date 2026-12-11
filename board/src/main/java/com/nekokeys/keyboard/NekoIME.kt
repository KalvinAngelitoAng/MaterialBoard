package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.annotation.TargetApi
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.HorizontalScrollView
import android.widget.inline.InlinePresentationSpec
import android.view.inputmethod.InputMethodManager
import android.util.Size
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class NekoIME : InputMethodService(), KeyboardView.Listener, ClipPanel.Host, EmojiPanel.Host {

    private companion object {
        /** Japanese punctuation that goes into the text being composed (so it converts together with it). */
        val JA_PUNCT = setOf("、", "。", "？", "！", "・", "〜", "「", "」", "，", "．", "…")
        /** Keys that become full-width in Japanese mode. */
        val JA_FULL = mapOf("?" to "？", "!" to "！", "~" to "〜")
        const val BAR_DP = 50
    }

    private class Correction(val original: String, val fixed: String, val sep: String)
    /** [literalIdx]: slot that shows the typed word in quotes (what space will keep), or -1. [emoji]: emoji offered in the last slot. */
    private class Sugg(val vals: Array<String?>, val toolbar: Boolean, val secure: Boolean, val literalIdx: Int, val emoji: String? = null)
    private var emojiSlot = -1
    private fun acTau() = Tune.levelTau[prefs.acLevel.coerceIn(0, Tune.levelTau.size - 1)]

    private val langNames = arrayOf("English", "Indonesia", "EN • ID", "日本語")

    private lateinit var prefs: Prefs
    private lateinit var predictor: Predictor
    private lateinit var theme: KbTheme
    private lateinit var root: LinearLayout
    private lateinit var column: LinearLayout
    private lateinit var side: LinearLayout
    private lateinit var bar: FrameLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var suggRow: LinearLayout
    private lateinit var kb: KeyboardView
    private lateinit var clipPanel: ClipPanel
    private lateinit var emojiPanel: EmojiPanel
    private lateinit var tGear: IconView
    private lateinit var tClip: IconView
    private lateinit var tOneHand: IconView
    private lateinit var tGhost: IconView
    private lateinit var ghostMini: IconView
    private lateinit var sideSwap: IconView
    private lateinit var sideExpand: IconView
    private lateinit var cm: ClipboardManager
    private lateinit var sugg: SuggStrip
    private val toolBtns = ArrayList<IconView>()

    // inline autofill chips (Android 11+): rendered by the system from the password manager's data; the keyboard only
    // hosts the views and never sees the username or password (tapping a chip fills the field directly)
    private lateinit var barContent: FrameLayout
    private lateinit var inlineScroll: HorizontalScrollView
    private lateinit var inlineRow: LinearLayout
    private var inlineCount = 0
    private var inlineHidden = false       // hidden by typing until the next response
    private var inlineSeq = 0

    // clipboard pill: the newest copied text / image / screenshot, shown in the bar until used or expired
    private class PillData(val key: String, val time: Long, val text: String?, val uri: Uri?, val mime: String?,
                           val file: File?, val label: String)
    private lateinit var pillRow: FrameLayout
    private lateinit var pill: LinearLayout
    private lateinit var pillIcon: IconView
    private lateinit var pillThumb: ImageView
    private lateinit var pillText: TextView
    private lateinit var pillClose: IconView
    private var pillData: PillData? = null
    private var copiedImage: PillData? = null      // newest image copied to the system clipboard
    private val consumed = HashSet<String>()       // pills already pasted or dismissed
    private var pillSeq = 0
    private var barToolbarMode = true              // true while the bar shows the toolbar (field empty)
    private var shotWatching = false
    private val pillRun = Runnable { refreshPill() }
    private val pillExpireRun = Runnable { setPill(null) }
    private val shotObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { ui.removeCallbacks(pillRun); ui.postDelayed(pillRun, 700) }
    }

    // emoji search: while true, typed keys go to the emoji search box instead of the text field
    private var searching = false
    private var searchPrevPage = Page.LETTERS
    private val vals = arrayOfNulls<String>(3)
    private val ui = Handler(Looper.getMainLooper())
    private var exec: ExecutorService? = null
    private var destroyed = false
    private var wp: WallpaperDrawable? = null
    private var wpStamp = 0L

    private val word = StringBuilder()
    private var prevWord = ""

    // The words before the one being typed, for the language model (see WordContext.kt).
    private val wctx = WordContext { isWordChar(it) }
    private var lmModel: NekoLM? = null
    private var lmTried = false

    /** Every place that finishes a word goes through here, so prevWord and the longer context stay in step. */
    private fun setPrev(x: String) {
        prevWord = x
        wctx.push(x)
    }

    /** What the language model reads; empty when there is no model. */
    private fun lmContext(): List<String> = if (predictor.lm == null) emptyList() else wctx.forModel()

    /** Loads the language model once (in the background) and switches it on or off with the setting. */
    private fun applyLm() {
        predictor.lm = if (prefs.smartLm) lmModel else null
    }
    private var lang = 2
    /** The language the word predictor works in (it knows English / Indonesian only). */
    private val plang get() = if (lang == 3) 2 else lang

    // ---------- Japanese (lang == 3) ----------
    private val jc = JaComposer()
    private var jaCands: List<JaCand> = emptyList()
    private var jaSel = -1                 // >= 0 while converting (after the convert key): the highlighted candidate
    private var jaSeq = 0
    private var jaPrev = ""                // last committed Japanese word, for next-word suggestions
    private var jaPanelOpen = false
    private lateinit var jaRow: LinearLayout
    private lateinit var jaStrip: JaCandView
    private lateinit var jaMore: IconView
    private lateinit var jaGrid: JaCandView
    /**
     * Japanese input is on for this field: every text field except passwords and e-mail addresses (those get plain
     * letters). Search boxes, address bars and story editors (Google, Chrome, Instagram) mark their fields
     * "no suggestions" or URL; that only turns autocorrect off, not kana. The language key still switches to letters.
     */
    private val jaActive get() = lang == 3 && !secure && !emailField && jaField
    private var jaField = true             // a text field (number / phone / date fields type digits directly)
    private var secure = false      // password-like field: no suggestions, no learning
    private var plain = false       // email / url / no-suggestion field: no autocorrect
    private var emailField = false  // email address field: always typed as plain letters
    private var noLearn = false     // app asked for no personalised learning
    private var capField = false
    private var autoShifted = false
    private var lastCorrection: Correction? = null
    private var spaceFromSuggestion = false

    // glide typing state: after a glide the bar shows alternatives that replace the inserted word
    private var glideActive = false
    private var glideText = ""

    private var selStart = 0
    private var selEnd = 0
    private var swipeAnchor = -1
    private var swipeText: CharSequence = ""
    private var swipeLen = 0
    @Volatile private var seq = 0

    private val syncRun = Runnable { syncFromEditor() }
    private val suggRun = Runnable { requestSuggestions() }
    private var lastClipChange = 0L   // fallback "when was it copied" for phones that report no clip timestamp
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        lastClipChange = System.currentTimeMillis()
        captureClip()
        refreshPill()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        predictor = Predictor.get(this)
        cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.addPrimaryClipChangedListener(clipListener)
        exec = Executors.newSingleThreadExecutor { r ->
            Thread(r, "nekokeys-predict").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }
    }

    override fun onEvaluateFullscreenMode() = false

    // ---------- view construction ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        kb = KeyboardView(this).apply { listener = this@NekoIME }
        bar = buildBar()
        clipPanel = ClipPanel(this, this)
        clipPanel.visibility = View.GONE
        emojiPanel = EmojiPanel(this, this)
        emojiPanel.visibility = View.GONE
        jaGrid = JaCandView(this, true).apply { onPick = { jaPick(it) }; visibility = View.GONE }
        column = LinearLayout(this).apply {
            clipChildren = false          // the key preview bubble of the top row rises over the suggestion bar
            clipToPadding = false
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(BAR_DP)))
            // the emoji panel is above the keyboard: during emoji search both are visible (results over keys)
            addView(emojiPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(kb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(clipPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(jaGrid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)))
        }
        side = buildSide()
        root = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false; clipToPadding = false }
        // Android 15+ (targetSdk 35+): the keyboard window reaches under the navigation bar; keep the keys above it
        EdgeToEdge.padImeBottom(root)
        applyAll()
        return root
    }

    private fun buildBar(): FrameLayout {
        toolBtns.clear()
        toolbar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        // toolbar: round tonal buttons, each centred in an equal share of the bar
        fun tb(kind: Int, action: () -> Unit): IconView {
            val cell = FrameLayout(this)
            val b = IconView(this, kind).apply { setOnClickListener { action() } }
            cell.addView(b, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
            toolbar.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            toolBtns.add(b)
            return b
        }
        tGear = tb(IconView.GEAR) { openSettings() }
        tClip = tb(IconView.CLIP) { openClip() }
        tOneHand = tb(IconView.ONEHAND) { prefs.oneHand = true; layoutOneHand(); updateBarIcons() }
        tGhost = tb(IconView.GHOST) { prefs.incognito = !prefs.incognito; refreshGhost() }

        suggRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ghostMini = IconView(this, IconView.GHOST).apply { setOnClickListener { prefs.incognito = false; refreshGhost() } }
        suggRow.addView(ghostMini, LinearLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.MATCH_PARENT))
        sugg = SuggStrip(this).apply { onPick = { pick(it) } }
        suggRow.addView(sugg, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        suggRow.addView(View(this), LinearLayout.LayoutParams(dp(36), 1))   // keeps the strip centred opposite the ghost
        suggRow.visibility = View.GONE

        pillIcon = IconView(this, IconView.CLIP).apply { isClickable = false }
        pillThumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            visibility = View.GONE
        }
        pillText = TextView(this).apply {
            textSize = 15f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
        }
        pillClose = IconView(this, IconView.CLOSE).apply { setOnClickListener { dismissPill() } }
        pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { onPillTap() }
        }
        pill.addView(pillIcon, LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT))
        pill.addView(pillThumb, LinearLayout.LayoutParams(dp(30), dp(30)).apply { leftMargin = dp(8); rightMargin = dp(8) })
        pill.addView(pillText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        pill.addView(pillClose, LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.MATCH_PARENT))
        pillRow = FrameLayout(this).apply {
            setPadding(dp(10), dp(5), dp(10), dp(5))
            visibility = View.GONE
            addView(pill, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        jaStrip = JaCandView(this, false).apply { onPick = { jaPick(it) } }
        jaMore = IconView(this, IconView.CHEV_DOWN).apply { setOnClickListener { jaTogglePanel() } }
        val moreCell = FrameLayout(this).apply { addView(jaMore, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER)) }
        jaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(jaStrip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(moreCell, LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT))
        }
        barContent = FrameLayout(this).apply {
            addView(toolbar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(suggRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(pillRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(jaRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        inlineRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        inlineScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(inlineRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        return FrameLayout(this).apply {
            addView(barContent, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(inlineScroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    // ---------- inline autofill suggestions (Android 11+) ----------

    /** Asks the autofill service for up to 8 chips (the row scrolls sideways), styled like the suggestion pill (InlineUi). */
    @TargetApi(30)
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        if (!prefs.inlineAutofill) return null
        val t = themeOf(prefs)
        val shape = resources.getIdentifier("mb_inline_chip", "drawable", packageName)
        val style = try { InlineUi.styles(this, t, shape, plain = prefs.inlinePlain) } catch (e: Exception) { InlineUi.styles(this, t, 0, plain = true) }
        val spec = InlinePresentationSpec.Builder(Size(dp(64), dp(36)), Size(dp(240), dp(36))).setStyle(style).build()
        return InlineSuggestionsRequest.Builder(listOf(spec)).setMaxSuggestionCount(8).build()
    }

    /** Shows the chips in their own row in the bar; an empty response clears it. Returns true when chips are shown. */
    @TargetApi(30)
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        if (!::inlineRow.isInitialized) return false
        val list = response.inlineSuggestions
        val mine = ++inlineSeq
        inlineRow.removeAllViews()
        inlineCount = 0
        inlineHidden = false
        if (list.isEmpty() || !prefs.inlineAutofill) { applyInline(); return false }
        val slots = arrayOfNulls<View>(list.size)
        var left = list.size
        val size = Size(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        for ((i, s) in list.withIndex()) {
            s.inflate(this, size, mainExecutor) { v ->
                if (mine != inlineSeq || destroyed) return@inflate
                slots[i] = v
                if (--left == 0) {                       // add in the service's order once every chip is ready
                    val shown = slots.filterNotNull()
                    // Keep the size Android gave the chip (InlineSuggestion sets LayoutParams(width, height) in pixels).
                    // InlineContentView cannot measure itself: WRAP_CONTENT inside this horizontal scroller makes it 0 px wide.
                    for (c in shown) {
                        val own = c.layoutParams
                        val w = own?.width?.takeIf { it > 0 } ?: ViewGroup.LayoutParams.WRAP_CONTENT
                        val h = own?.height?.takeIf { it > 0 } ?: dp(36)
                        inlineRow.addView(c, LinearLayout.LayoutParams(w, h).apply { gravity = Gravity.CENTER_VERTICAL; marginEnd = dp(4) })
                    }
                    inlineCount = shown.size
                    applyInline()
                    animateInline(shown)
                }
            }
        }
        return true
    }

    /** The chips take the bar while the login field is active; typing brings the word suggestions back. */
    private fun applyInline() {
        val show = inlineCount > 0 && !inlineHidden
        val v = if (show) View.VISIBLE else View.GONE
        if (inlineScroll.visibility != v) inlineScroll.visibility = v
        val c = if (show) View.INVISIBLE else View.VISIBLE
        if (barContent.visibility != c) barContent.visibility = c
    }

    private fun hideInlineForTyping() {
        if (inlineCount > 0 && !inlineHidden) { inlineHidden = true; applyInline() }
    }

    private fun clearInline() {
        if (!::inlineRow.isInitialized) return
        inlineSeq++
        inlineRow.removeAllViews()
        inlineCount = 0
        applyInline()
    }

    /** Same entrance as the Japanese candidates: each chip rises into place, one after another, on the "cand" spring. */
    private fun animateInline(views: List<View>) {
        if (Motion.level == Motion.OFF || views.isEmpty()) return
        val k = Motion.k("cand"); val d = Motion.d("cand")
        val settle = Motion.settleTime(k, d)
        val start = System.nanoTime()
        val rise = dp(BAR_DP) * 0.45f
        val stagger = 0.028f
        // rise only: the chip is a system surface (SurfaceView), and fading its alpha is not reliable on every phone
        for (v in views) v.translationY = rise
        val tick = object : Runnable {
            override fun run() {
                val t = (System.nanoTime() - start) / 1e9f
                for ((i, v) in views.withIndex()) {
                    val e = Motion.stepResponse(t - i * stagger, k, d)
                    v.translationY = (1f - e) * rise
                }
                if (t < settle + views.size * stagger && !destroyed) inlineRow.postOnAnimation(this)
                else for (v in views) v.translationY = 0f
            }
        }
        inlineRow.postOnAnimation(tick)
    }

    private fun buildSide(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        sideSwap = IconView(this, IconView.SWAP).apply {
            setOnClickListener { prefs.oneHandRight = !prefs.oneHandRight; layoutOneHand() }
        }
        sideExpand = IconView(this, IconView.EXPAND).apply {
            setOnClickListener { prefs.oneHand = false; layoutOneHand(); updateBarIcons() }
        }
        col.addView(sideSwap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        col.addView(sideExpand, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        return col
    }

    /** One-handed mode: the keyboard column shrinks to one side, a slim control strip fills the rest. */
    private fun layoutOneHand() {
        root.removeAllViews()
        if (!prefs.oneHand) {
            root.addView(column, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return
        }
        val screenW = resources.displayMetrics.widthPixels
        val colW = (screenW * prefs.oneHandWidth.coerceIn(60, 95) / 100f).toInt()
        val colLp = LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT)
        val sideLp = LinearLayout.LayoutParams(screenW - colW, ViewGroup.LayoutParams.MATCH_PARENT)
        if (prefs.oneHandRight) { root.addView(side, sideLp); root.addView(column, colLp) }
        else { root.addView(column, colLp); root.addView(side, sideLp) }
    }

    private fun updateBarIcons() {
        tOneHand.visibility = if (prefs.oneHand) View.GONE else View.VISIBLE
        tClip.visibility = if (prefs.clipboard) View.VISIBLE else View.GONE
    }

    private fun refreshGhost() {
        val on = prefs.incognito
        tGhost.color = if (on) theme.onTertiaryContainer else theme.onSurface
        tGhost.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (on) theme.tertiaryContainer else theme.surfaceHighest) }
        ghostMini.color = theme.accent
        ghostMini.visibility = if (on) View.VISIBLE else View.INVISIBLE
    }

    private fun applyAll() {
        val t = themeOf(prefs)
        theme = t
        kb.apply(prefs)
        kb.japanese = jaActive
        kb.langLabel = langNames[lang]
        jaUpdateLabels()
        jaStrip.setColors(t)
        jaGrid.setColors(t)
        jaMore.color = t.onSecondaryContainer
        jaMore.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.secondaryContainer) }
        sugg.setColors(t)
        for (b in toolBtns) b.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.surfaceHighest) }
        pillText.typeface = MbFont.get(this, 500)
        pill.background = GradientDrawable().apply { setColor(t.surfaceHigh); cornerRadius = dp(20).toFloat() }
        pillThumb.background = GradientDrawable().apply { setColor(t.key); cornerRadius = dp(6).toFloat() }
        pillText.setTextColor(t.text)
        pillIcon.color = t.accent
        pillClose.color = t.dim
        for (v in listOf(tGear, tClip, tOneHand, sideSwap, sideExpand)) v.color = t.onSurface
        applyBackground(t)
        layoutOneHand()
        updateBarIcons()
        refreshGhost()
    }

    /** The wallpaper bitmap is kept only while the keyboard is on screen. */
    private fun applyBackground(t: KbTheme) {
        if (prefs.wallpaper && WallpaperStore.has(this)) {
            val stamp = WallpaperStore.stamp(this)
            if (wp == null || wpStamp != stamp) {
                wp?.let { root.background = ColorDrawable(t.bg); it.release() }
                wp = WallpaperStore.load(this, prefs.wallpaperDim)
                wpStamp = stamp
            }
            wp?.dim = prefs.wallpaperDim
        } else if (wp != null) {
            root.background = ColorDrawable(t.bg)
            wp?.release()
            wp = null
        }
        root.background = wp ?: ColorDrawable(t.bg)
        kb.transparentBg = wp != null
        clipPanel.applyTheme(t, wp != null)
        emojiPanel.applyTheme(t, wp != null)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        if (::root.isInitialized) {
            root.background = ColorDrawable(theme.bg)
            wp?.release()
            wp = null
            kb.transparentBg = false
        }
        stopShotWatch()
        closePanels()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        if (::root.isInitialized) applyAll()
    }

    // ---------- input session ----------

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val ei = info ?: return
        val type = ei.inputType
        val cls = type and InputType.TYPE_MASK_CLASS
        val v = type and InputType.TYPE_MASK_VARIATION
        val isText = cls == InputType.TYPE_CLASS_TEXT
        secure = (isText && (v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        plain = isText && (v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                v == InputType.TYPE_TEXT_VARIATION_URI ||
                (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0)
        emailField = isText && (v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        noLearn = (ei.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        capField = isText && !secure && !plain
        jaField = isText
        if (!restarting) lang = prefs.language.coerceIn(0, 3)
        jaReset()
        if (lang == 3) JaEngine.load(this)
        closePanels()
        applyAll()
        kb.page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE ||
            cls == InputType.TYPE_CLASS_DATETIME) Page.NUMPAD else Page.LETTERS
        kb.shift = 0
        autoShifted = false
        lastCorrection = null
        spaceFromSuggestion = false
        glideActive = false
        syncFromEditor()
        startShotWatch()
        refreshPill()
        if (prefs.emojiSuggest && !EmojiData.wordsReady()) Thread { EmojiData.ensureWordsLoaded(this) }.start()
        if (!lmTried) {
            lmTried = true
            Thread { lmModel = NekoLM.load(this); ui.post { if (!destroyed) applyLm() } }.start()   // no file = no model
        } else applyLm()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        clearInline()
        if (!jc.isEmpty) {                       // keyboard closed while composing: keep the text as it is shown
            currentInputConnection?.finishComposingText()
            jc.clear(); jaSel = -1
            jaHideCands(); jaUpdateLabels()
        }
        stopShotWatch()
        closePanels()
    }

    override fun onFinishInput() {
        super.onFinishInput()
        if (!jc.isEmpty) { jc.clear(); jaSel = -1 }
        jaHideCands()
        Thread { JaEngine.save() }.start()
        predictor.saveAsync()
        word.setLength(0)
        setPrev("")
    }

    override fun onDestroy() {
        destroyed = true
        stopShotWatch()
        ui.removeCallbacksAndMessages(null)
        exec?.shutdownNow()
        exec = null
        cm.removePrimaryClipChangedListener(clipListener)
        wp?.release()
        wp = null
        predictor.saveBlocking()
        JaEngine.save()
        super.onDestroy()
    }

    override fun onUpdateSelection(os: Int, oe: Int, ns: Int, ne: Int, cs: Int, ce: Int) {
        super.onUpdateSelection(os, oe, ns, ne, cs, ce)
        selStart = ns
        selEnd = ne
        if (!jc.isEmpty) {
            // the cursor left the text being composed (tap elsewhere), or the app cleared the field: keep what is shown
            val outside = cs >= 0 && ce >= 0 && (ns != ne || ns < cs || ns > ce)
            val cleared = cs < 0 && ce < 0 && ns == 0 && ne == 0 && os != 0
            if (outside || cleared) {
                currentInputConnection?.finishComposingText()
                jc.clear(); jaSel = -1; jaPrev = ""
                jaClosePanel()
                jaHideCands()
                jaUpdateLabels()
            }
            return
        }
        if (swipeAnchor < 0) scheduleSync()
    }

    private fun scheduleSync() { ui.removeCallbacks(syncRun); ui.postDelayed(syncRun, 40) }

    // ---------- state helpers ----------

    private fun canLearn() = prefs.learning && !prefs.incognito && !secure && !noLearn
    private fun autoCorrectOn() = prefs.autoCorrect && !secure && !plain
    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’'

    private fun syncFromEditor() {
        val ic = currentInputConnection ?: return
        if (jaActive) { if (jc.isEmpty) jaRequest(); return }
        parse(ic.getTextBeforeCursor(64, 0) ?: "")
        if (capField && kb.shift != 2) {
            val caps = ic.getCursorCapsMode(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0
            if (caps && kb.shift == 0) { kb.shift = 1; autoShifted = true }
            else if (!caps && kb.shift == 1 && autoShifted) { kb.shift = 0; autoShifted = false }
        }
        if (!glideActive) updateSuggestions()
    }

    private fun parse(t: CharSequence) {
        var i = t.length
        while (i > 0 && isWordChar(t[i - 1])) i--
        val w = t.subSequence(i, t.length).toString().replace('’', '\'').trimStart('\'')
        word.setLength(0)
        word.append(w)
        var j = i
        var boundary = false
        var steps = 0
        while (j > 0 && !isWordChar(t[j - 1]) && steps < 6) {
            if (t[j - 1] == '.' || t[j - 1] == '!' || t[j - 1] == '?' || t[j - 1] == '\n') boundary = true
            j--
            steps++
        }
        var k = j
        while (k > 0 && isWordChar(t[k - 1])) k--
        prevWord = if (boundary || k == j) "" else t.subSequence(k, j).toString().lowercase()
        wctx.rebuild(t, i)
    }

    // ---------- KeyboardView.Listener ----------

    override fun onShiftTapped() { autoShifted = false }

    /** Swipe left on backspace: live-select N words before the cursor; released = deleted. */
    override fun onDeleteSwipe(words: Int) {
        if (searching) return
        if (!jc.isEmpty) { jc.clear(); jaSel = -1; jaAfterEdit(); return }   // first swipe step drops the composition
        val ic = currentInputConnection ?: return
        if (swipeAnchor < 0) {
            if (selStart != selEnd) return
            swipeAnchor = selStart
            swipeText = ic.getTextBeforeCursor(600, 0) ?: ""
            lastCorrection = null
            spaceFromSuggestion = false
            glideActive = false
        }
        swipeLen = wordsLength(swipeText, words)
        if (swipeLen > 0) ic.setSelection(swipeAnchor - swipeLen, swipeAnchor)
        else ic.setSelection(swipeAnchor, swipeAnchor)
    }

    override fun onDeleteSwipeEnd() {
        if (searching) return
        val ic = currentInputConnection
        if (ic != null && swipeAnchor >= 0) {
            if (swipeLen > 0) ic.commitText("", 1) else ic.setSelection(swipeAnchor, swipeAnchor)
        }
        swipeAnchor = -1
        swipeLen = 0
        word.setLength(0)
        lastCorrection = null
        scheduleSync()
    }

    private fun wordsLength(t: CharSequence, n: Int): Int {
        var i = t.length
        repeat(n) {
            while (i > 0 && !isWordChar(t[i - 1])) i--
            while (i > 0 && isWordChar(t[i - 1])) i--
        }
        return t.length - i
    }

    override fun onChar(s: String) {
        hideInlineForTyping()
        if (searching) emojiPanel.searchChar(s) else if (jaActive && jaChar(s)) return else typeText(s)
    }

    /** Types [s] into the text field (the normal path; emoji from the panel also come through here). */
    private fun typeText(s: String) {
        val ic = currentInputConnection ?: return
        if (!jc.isEmpty) jaCommitCurrent()
        if (pillData != null) dismissPill()   // typing means the copied text is not wanted
        glideActive = false
        if (s.length == 1 && isWordChar(s[0]) && !(s[0] == '\'' && word.isEmpty())) {
            ic.commitText(s, 1)
            word.append(s)
            lastCorrection = null
            spaceFromSuggestion = false
            updateSuggestions()
            return
        }
        handleSeparator(ic, s)
    }

    private fun handleSeparator(ic: InputConnection, s: String) {
        if (spaceFromSuggestion && s.length == 1 && s[0] in ".,!?;:") ic.deleteSurroundingText(1, 0)
        spaceFromSuggestion = false
        if (s == " " && word.isEmpty() && prefs.doubleSpace) {
            val before = ic.getTextBeforeCursor(2, 0)
            if (before != null && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastCorrection = null
                scheduleSync()
                return
            }
        }
        lastCorrection = null
        if (word.isNotEmpty()) finishWord(ic, s)
        ic.commitText(s, 1)
        if (".!?".contains(s)) setPrev("")
        updateSuggestions()
        scheduleSync()
    }

    private fun finishWord(ic: InputConnection, sep: String) {
        val w = word.toString()
        var final = w
        if (autoCorrectOn() && !w.endsWith("'")) {
            val fix = predictor.correct(w, prevWord, plang, acTau(), lmContext())
            if (fix != null && fix != w) {
                ic.deleteSurroundingText(w.length, 0)
                ic.commitText(fix, 1)
                final = fix
                lastCorrection = Correction(w, fix, sep)
            }
        }
        if (!secure) predictor.observe(final)
        if (canLearn()) predictor.learn(prevWord, final)
        setPrev(final.lowercase())
        word.setLength(0)
    }

    override fun onDelete() {
        hideInlineForTyping()
        if (searching) { emojiPanel.searchBackspace(); return }
        if (jaActive && jaDelete()) return
        val ic = currentInputConnection ?: return
        if (glideActive) {
            glideActive = false
            if (glideIntact(ic)) { // backspace right after a glided word removes the whole word
                ic.deleteSurroundingText(glideText.length, 0)
                word.setLength(0)
                spaceFromSuggestion = false
                scheduleSync()
                return
            }
        }
        val lc = lastCorrection
        if (lc != null) { // backspace right after an autocorrect = undo it
            lastCorrection = null
            ic.deleteSurroundingText(lc.fixed.length + lc.sep.length, 0)
            ic.commitText(lc.original, 1)
            predictor.accept(lc.original)
            word.setLength(0)
            word.append(lc.original)
            updateSuggestions()
            scheduleSync()
            return
        }
        spaceFromSuggestion = false
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        if (word.isNotEmpty()) word.setLength(word.length - 1)
        scheduleSync()
    }

    override fun onEnter() {
        if (searching) { emojiPanel.closeSearch(); return }
        if (!jc.isEmpty) { jaCommitCurrent(); return }
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        glideActive = false
        if (word.isNotEmpty()) finishWord(ic, "\n")
        lastCorrection = null
        spaceFromSuggestion = false
        val action = ei?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val noAction = ei == null || (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ||
                action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED
        if (noAction) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER) else ic.performEditorAction(action)
        setPrev("")
        scheduleSync()
    }

    override fun onCursorMove(delta: Int) {
        if (searching) return
        if (!jc.isEmpty) jaCommitCurrent()
        sendDownUpKeyEvents(if (delta < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        lastCorrection = null
        glideActive = false
        word.setLength(0)
        scheduleSync()
    }

    override fun onEmoji() {
        if (searching) { emojiPanel.closeSearch(); return }
        glideActive = false
        openEmoji()
    }

    /** Long-press on space cycles EN • ID -> English -> Indonesia (suggestions and glide follow). */
    override fun onLanguage() {
        if (!jc.isEmpty) jaCommitKana()
        val n = if (prefs.japaneseInCycle) 4 else 3
        lang = (lang.coerceAtMost(n - 1) + 1) % n
        prefs.language = lang
        if (lang == 3) JaEngine.load(this)
        jaReset()
        kb.japanese = jaActive
        jaUpdateLabels()
        if (!jaActive) kb.langLabel = langNames[lang]
        updateSuggestions()
    }

    override fun onSwitchKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    // ---------- glide typing ----------

    private fun glideIntact(ic: InputConnection): Boolean {
        if (glideText.isEmpty()) return false
        val t = ic.getTextBeforeCursor(glideText.length, 0) ?: return false
        return t.toString() == glideText
    }

    override fun onGlide(xs: FloatArray, ys: FloatArray, n: Int) {
        if (searching) return
        val gxs = xs.copyOf(n)
        val gys = ys.copyOf(n)
        val cx = FloatArray(26)
        val cy = FloatArray(26)
        kb.fillLetterCenters(cx, cy)
        val kw = kb.unitWidth()
        val prev = prevWord
        val l = plang
        val cap = kb.shift != 0
        exec?.execute {
            val res = predictor.glide(gxs, gys, n, cx, cy, kw, l, prev)
            ui.post { if (!destroyed) applyGlide(res, cap) }
        }
    }

    private fun applyGlide(res: List<String>, cap: Boolean) {
        if (res.isEmpty()) return
        val ic = currentInputConnection ?: return
        val alts = res.map { Predictor.properCase(it, "", cap) }
        val best = alts[0]
        if (word.isNotEmpty()) {
            finishWord(ic, " ")
            ic.commitText(" ", 1)
        } else {
            val b = ic.getTextBeforeCursor(1, 0)
            if (b != null && b.isNotEmpty() && (b[0].isLetterOrDigit() || b[0] in ".,!?;:")) ic.commitText(" ", 1)
        }
        ic.commitText("$best ", 1)
        if (!secure) predictor.observe(best)
        if (canLearn()) predictor.learn(prevWord, best)
        setPrev(best.lowercase())
        word.setLength(0)
        lastCorrection = null
        spaceFromSuggestion = true
        glideActive = true
        glideText = "$best "
        ui.removeCallbacks(suggRun)
        seq++
        vals[1] = alts[0]
        vals[0] = alts.getOrNull(1)
        vals[2] = alts.getOrNull(2)
        sugg.set(vals, 1, -1)
        suggRow.visibility = View.VISIBLE
        barToolbarMode = false
        applyPill()
        scheduleSync()
    }

    private fun replaceGlide(ic: InputConnection, s: String) {
        if (!glideIntact(ic)) { glideActive = false; updateSuggestions(); return }
        ic.deleteSurroundingText(glideText.length, 0)
        ic.commitText("$s ", 1)
        glideText = "$s "
        if (canLearn()) { predictor.accept(s); predictor.learn(prevWord, s) }
        setPrev(s.lowercase())
    }

    // ---------- Japanese input ----------
    //
    // Letters are typed as romaji into a composer that shows kana as composing (underlined) text. The candidate bar
    // (computed off the main thread) offers conversions while typing; the space key (変換) converts and steps through
    // candidates with the current one highlighted in the text; enter (確定) commits; backspace while converting goes
    // back to the kana. A candidate that covers only the first phrase commits that part and the rest stays composing.

    private fun jaReset() {
        // results still being computed for the old language / field must not land in the new one
        jaSeq++
        seq++
        jc.clear()
        jaSel = -1
        jaPrev = ""
        jaCands = emptyList()
        if (::jaRow.isInitialized) { jaClosePanel(); jaHideCands(); jaUpdateLabels() }
    }

    /** Space shows 日本語 / 変換 / 次候補, enter shows 確定 while something is composed. */
    private fun jaUpdateLabels() {
        if (!::kb.isInitialized) return
        if (!jaActive) { kb.enterLabel = null; return }
        kb.langLabel = when { jc.isEmpty -> "日本語"; jaSel >= 0 -> "次候補"; else -> "変換" }
        kb.enterLabel = if (jc.isEmpty) null else "確定"
    }

    /** Handles a key in Japanese mode. Returns false when the key should be typed normally. */
    private fun jaChar(s: String): Boolean {
        val ic = currentInputConnection ?: return false
        if (pillData != null) dismissPill()
        if (s == " ") {
            if (jc.isEmpty) {
                ic.commitText(if (prefs.jaFullSpace) "　" else " ", 1)
                jaPrev = ""
                jaRequest()
                return true
            }
            jaConvertNext()
            return true
        }
        val c = s[0]
        val romaji = s.length == 1 && (c in 'a'..'z' || c == '-' || (c == '\'' && jc.pendingShown == "n"))
        val mapped = when (s) { "ー" -> "-"; else -> null }
        val intoComposition = romaji || mapped != null || (s.length == 1 && (c in 'A'..'Z' || c in '0'..'9')) ||
            (!jc.isEmpty && s in JA_PUNCT)
        if (!intoComposition) {
            if (!jc.isEmpty) jaCommitCurrent()
            if (s in JA_PUNCT || s in JA_FULL) {           // 、。 etc. with nothing composed: type them directly
                ic.commitText(JA_FULL[s] ?: s, 1)
                jaPrev = ""
                jaRequest()
                return true
            }
            return false
        }
        if (jaSel >= 0) jaCommitSelected()                  // typing after converting commits the conversion
        when {
            romaji -> jc.type(c)
            mapped != null -> jc.type(mapped[0])
            else -> jc.appendLiteral(JA_FULL[s] ?: s)
        }
        jaAfterEdit()
        return true
    }

    /** Backspace: back from converting to kana, else remove the last kana / letter. False = nothing composed. */
    private fun jaDelete(): Boolean {
        if (jc.isEmpty) {
            if (jaCands.isNotEmpty()) { jaPrev = ""; jaHideCands() }
            return false
        }
        if (jaSel >= 0) {
            jaSel = -1
            jaAfterEdit()
            return true
        }
        jc.backspace()
        jaAfterEdit()
        return true
    }

    private fun jaAfterEdit() {
        val ic = currentInputConnection ?: return
        if (jc.isEmpty) {
            ic.setComposingText("", 1)
            ic.finishComposingText()
            jaSel = -1
            jaClosePanel()
            jaHideCands()
        } else {
            jaShowComposing()
            jaRequest()
        }
        jaUpdateLabels()
    }

    /** Shows the composition; while converting, the chosen candidate replaces its part of the kana, highlighted. */
    private fun jaShowComposing() {
        val ic = currentInputConnection ?: return
        val cand = jaCands.getOrNull(jaSel)
        if (jaSel >= 0 && cand != null) {
            val kana = jc.kana
            val rest = if (cand.consumed < kana.length) kana.substring(cand.consumed) else ""
            val text = cand.text + rest + jc.pendingShown
            val sp = SpannableString(text)
            sp.setSpan(BackgroundColorSpan((theme.accent and 0x00FFFFFF) or 0x66000000), 0, cand.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sp.setSpan(UnderlineSpan(), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ic.setComposingText(sp, 1)
        } else {
            ic.setComposingText(jc.display, 1)
        }
    }

    /** Convert key: the first press converts and highlights the best candidate, every next press moves along. */
    private fun jaConvertNext() {
        if (jaSel < 0) {
            jc.flush()                                       // a trailing n becomes ん before converting
            val conv = JaEngine.ready()
            if (conv == null) {
                JaEngine.load(this) { ui.post { if (!destroyed && !jc.isEmpty && jaSel < 0) jaRequest() } }
                Toast.makeText(this, "Kamus Jepang sedang disiapkan…", Toast.LENGTH_SHORT).show()
                jaShowComposing()
                return
            }
            ++jaSeq                                          // a pending typing-time request must not replace this list
            val list = try { conv.candidates(jc.kana, false, jc.raw, jc.pendingShown) } catch (e: Exception) { emptyList() }
            if (list.isEmpty()) return
            jaCands = list
            jaSel = 0
        } else {
            jaSel = (jaSel + 1) % jaCands.size.coerceAtLeast(1)
        }
        jaShowCandList()
        jaShowComposing()
        jaUpdateLabels()
    }

    /** Computes the candidate list in the background (newest request wins). */
    private fun jaRequest() {
        if (!::jaRow.isInitialized || destroyed || jaSel >= 0) return
        val reading = jc.kana
        val tail = jc.pendingShown
        val raw = jc.raw
        val prev = jaPrev
        val empty = jc.isEmpty
        val predict = prefs.jaPredict
        val next = prefs.jaNextWord && !secure
        val mine = ++jaSeq
        val conv = JaEngine.ready()
        if (conv == null) {
            if (empty) { jaHideCands(); return }
            JaEngine.load(this) { ui.post { if (!destroyed && mine == jaSeq) jaRequest() } }
            val k = reading + tail
            jaSetCands(listOf(JaCand(k, reading.length), JaCand(JaDict.toKatakana(reading) + tail, reading.length, kind = JaCand.KANA)))
            return
        }
        exec?.execute {
            if (mine != jaSeq) return@execute
            val list = try {
                when {
                    empty && next -> conv.following(prev)
                    empty -> emptyList()
                    else -> conv.candidates(reading, predict, raw, tail)
                }
            } catch (e: Exception) { emptyList() }
            ui.post { if (!destroyed && mine == jaSeq && jaSel < 0) jaSetCands(list) }
        }
    }

    private fun jaSetCands(list: List<JaCand>) {
        if (!jaActive) { jaCands = emptyList(); return }      // a late answer after leaving Japanese: drop it
        jaCands = list
        if (list.isEmpty()) { jaHideCands(); return }
        jaShowCandList()
    }

    private fun jaShowCandList() {
        val texts = jaCands.map { it.text }
        jaStrip.setItems(texts, jaSel)
        if (jaPanelOpen) jaGrid.setItems(texts, jaSel)
        jaMore.kind = if (jaPanelOpen) IconView.CHEV_UP else IconView.CHEV_DOWN
        jaRow.visibility = View.VISIBLE
        suggRow.visibility = View.GONE
        barToolbarMode = false
        applyPill()
    }

    private fun jaHideCands() {
        jaCands = emptyList()
        if (!::jaRow.isInitialized) return
        jaRow.visibility = View.GONE
        jaClosePanel()
        if (jaActive) {
            // Japanese owns the bar: give it back to the toolbar, and never leave an old word suggestion behind it
            suggRow.visibility = View.GONE
            barToolbarMode = true
            applyPill()
        } else {
            // not composing Japanese (other language, or a field where kana is off): the normal suggestions decide
            // between toolbar and suggestion row. Before, this switched the toolbar on while the row stayed visible.
            updateSuggestions()
        }
    }

    /** A candidate was tapped (in the bar or the expanded list). */
    private fun jaPick(i: Int) {
        val c = jaCands.getOrNull(i) ?: return
        jaClosePanel()
        if (c.kind == JaCand.NEXT) {
            currentInputConnection?.commitText(c.text, 1)
            if (canLearn()) JaEngine.ready()?.let { conv -> conv.learn(c, true); conv.history.learnNext(jaPrev, c.segs[0].first, c.text) }
            jaPrev = c.text
            jaRequest()
            return
        }
        if (jc.isEmpty) return
        jaCommitCand(c, true)
    }

    /** Enter / another key: commits what is shown (the highlighted conversion, or the kana as typed). */
    private fun jaCommitCurrent() {
        if (jc.isEmpty) return
        if (jaSel >= 0) jaCommitSelected() else jaCommitKana()
    }

    /** Commits everything the composition shows while converting: the highlighted candidate and any kana after it. */
    private fun jaCommitSelected() {
        val c = jaCands.getOrNull(jaSel)
        if (c == null) { jaCommitKana(); return }
        jaCommitCand(c, jaSel > 0, keepRest = false)
    }

    private fun jaCommitKana() {
        val ic = currentInputConnection ?: return
        jc.flush()
        val t = jc.display
        jc.clear()
        jaSel = -1
        ic.commitText(t, 1)
        jaPrev = ""
        jaClosePanel()
        jaUpdateLabels()
        jaRequest()
    }

    /** [keepRest]: a candidate for only the first part leaves the rest composing (a tap); false commits the rest as kana. */
    private fun jaCommitCand(c: JaCand, explicit: Boolean, keepRest: Boolean = true) {
        val ic = currentInputConnection ?: return
        val wasConverting = jaSel >= 0
        val kana = jc.kana
        val kanaLen = kana.length
        if (!keepRest && c.consumed < kanaLen) {
            ic.commitText(c.text + kana.substring(c.consumed) + jc.pendingShown, 1)
            jc.clear()
        } else ic.commitText(c.text, 1)
        val conv = JaEngine.ready()
        if (conv != null && canLearn()) {
            conv.learn(c, explicit)
            c.segs.firstOrNull()?.let { conv.history.learnNext(jaPrev, it.first, it.second) }
        }
        jaPrev = c.segs.lastOrNull()?.second ?: ""
        if (!jc.isEmpty) { if (c.consumed >= kanaLen) jc.clear() else jc.dropKana(c.consumed) }
        jaSel = -1
        if (jc.isEmpty) {
            jaUpdateLabels()
            jaRequest()                                       // next-word suggestions
            return
        }
        // part of the reading is left: keep composing it; if we were converting, convert the rest right away
        jaShowComposing()
        if (wasConverting) jaConvertNext() else jaRequest()
        jaUpdateLabels()
    }

    private fun jaTogglePanel() { if (jaPanelOpen) jaClosePanel() else jaOpenPanel() }

    private fun jaOpenPanel() {
        if (jaCands.isEmpty()) return
        jaPanelOpen = true
        jaGrid.layoutParams.height = kb.desiredHeight()
        jaGrid.setItems(jaCands.map { it.text }, jaSel)
        jaGrid.visibility = View.VISIBLE
        kb.cancelTouches(); kb.visibility = View.GONE
        jaMore.kind = IconView.CHEV_UP
        column.requestLayout()
    }

    private fun jaClosePanel() {
        if (!jaPanelOpen || !::jaGrid.isInitialized) return
        jaPanelOpen = false
        jaGrid.visibility = View.GONE
        kb.visibility = View.VISIBLE
        jaMore.kind = IconView.CHEV_DOWN
        column.requestLayout()
    }

    // ---------- clipboard ----------

    private fun captureClip() {
        if (!prefs.clipboard) return
        val clip = try { cm.primaryClip } catch (e: Exception) { null } ?: return
        if (clip.itemCount == 0) return
        val desc = clip.description
        // password managers flag their clips as sensitive: never store those
        if (desc?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true) return
        val item = clip.getItemAt(0)
        val store = ClipStore.get(this)
        val uri = item.uri
        if (uri != null && desc != null && desc.mimeTypeCount > 0 && desc.getMimeType(0).startsWith("image/")) {
            val mime = desc.getMimeType(0)
            Thread { store.addImage(uri, mime); ui.post { noteCopiedImage() } }.start()
        } else {
            val t = item.text?.toString() ?: return
            store.addText(t)
        }
        store.expire(ClipStore.TTLS[prefs.clipTtl.coerceIn(0, 3)])
    }

    // ---------- panels ----------

    private fun openClip() { showPanel(clipPanel) { clipPanel.show() } }
    private fun openEmoji() { showPanel(emojiPanel) { emojiPanel.show() } }

    private fun showPanel(p: View, show: () -> Unit) {
        if (!jc.isEmpty) jaCommitCurrent()
        jaClosePanel()
        p.layoutParams.height = dp(BAR_DP) + kb.desiredHeight()
        bar.visibility = View.GONE
        kb.cancelTouches(); kb.visibility = View.GONE
        clipPanel.visibility = View.GONE
        emojiPanel.visibility = View.GONE
        p.visibility = View.VISIBLE
        show()
        column.requestLayout()
    }

    private fun closePanels() {
        if (!::clipPanel.isInitialized) return
        kb.cancelTouches()                // a held backspace must stop repeating when the keyboard goes away
        emojiPanel.stopDelete()
        jaClosePanel()
        if (searching) { searching = false; kb.page = searchPrevPage }
        clipPanel.visibility = View.GONE
        emojiPanel.visibility = View.GONE
        bar.visibility = View.VISIBLE
        kb.visibility = View.VISIBLE
        clipPanel.release()
        emojiPanel.release()
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun afterPaste() {
        word.setLength(0)
        lastCorrection = null
        spaceFromSuggestion = false
        glideActive = false
        closePanels()
        scheduleSync()
    }

    override fun onClosePanel() = closePanels()

    override fun onPanelDelete() = onDelete()

    override fun onEmojiText(s: String) = typeText(s)

    /** Emoji search opened or closed: show the keyboard under a short results panel, or go back to the full panel. */
    override fun onEmojiSearch(active: Boolean) {
        searching = active
        if (active) {
            searchPrevPage = kb.page
            kb.page = Page.LETTERS
            emojiPanel.layoutParams.height = dp(46) + dp(46) * 2    // query box + two rows of results
            kb.visibility = View.VISIBLE
        } else {
            kb.page = searchPrevPage
            emojiPanel.layoutParams.height = dp(BAR_DP) + kb.desiredHeight()
            kb.cancelTouches(); kb.visibility = View.GONE
        }
        column.requestLayout()
    }

    override fun onPickMedia() {
        startActivity(Intent(this, PickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onPasteText(s: String) {
        if (!jc.isEmpty) jaCommitCurrent()
        currentInputConnection?.commitText(s, 1)
        afterPaste()
    }

    override fun onPasteImage(uri: Uri, mime: String): Boolean {
        val ic = currentInputConnection ?: return false
        val info = InputContentInfo(uri, ClipDescription("image", arrayOf(mime)))
        val ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
        if (ok) afterPaste()
        else Toast.makeText(this, "Aplikasi ini tidak menerima gambar", Toast.LENGTH_SHORT).show()
        return ok
    }

    // ---------- clipboard pill ----------

    private val PILL_TTL_MS = 120_000L   // a copy or screenshot stays offered for two minutes
    private val indo get() = resources.configuration.locales[0].language == "id"

    /** Newest candidates that need no I/O: text on the system clipboard, or an image copied a moment ago. */
    private fun syncPill(now: Long): PillData? {
        if (!prefs.clipboard) return null
        var best: PillData? = null
        val clip = try { cm.primaryClip } catch (e: Exception) { null }
        if (clip != null && clip.itemCount > 0) {
            val desc = clip.description
            val sensitive = desc?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
            val ts = (desc?.timestamp ?: 0L).takeIf { it > 0L } ?: lastClipChange
            val item = clip.getItemAt(0)
            val isImage = item.uri != null && desc != null && desc.mimeTypeCount > 0 && desc.getMimeType(0).startsWith("image/")
            val t = if (!sensitive && !isImage) item.text?.toString() else null
            if (t != null && t.isNotBlank() && t.length <= ClipStore.MAX_TEXT && ts > 0 && now - ts <= PILL_TTL_MS)
                best = PillData("t$ts", ts, t, null, null, null, "")
        }
        val img = copiedImage
        if (img != null && now - img.time <= PILL_TTL_MS && (best == null || img.time > best.time)) best = img
        return best
    }

    /** Looks for the newest thing worth offering and shows it. The screenshot lookup runs off the main thread. */
    private fun refreshPill() {
        if (!::bar.isInitialized || destroyed) return
        ui.removeCallbacks(pillRun)
        val sync = syncPill(System.currentTimeMillis())
        val watch = prefs.screenshots && Screenshots.granted(this)
        val mine = ++pillSeq
        if (!watch) { setPill(sync); return }
        Thread {                                    // its own thread: never queue behind (or in front of) suggestions
            val shot = Screenshots.newest(this)
            ui.post {
                if (destroyed || mine != pillSeq) return@post
                val now = System.currentTimeMillis()
                val s = if (shot != null && now - shot.addedMs <= PILL_TTL_MS)
                    PillData("s${shot.id}", shot.addedMs, null, shot.shot.uri, shot.shot.mime, null, "Screenshot")
                else null
                setPill(if (s != null && (sync == null || s.time > sync.time)) s else sync)
            }
        }.start()
    }

    private fun noteCopiedImage() {
        if (destroyed) return
        val store = ClipStore.get(this)
        val c = store.all().filter { it.type == 1 && !it.pinned }.maxByOrNull { it.time } ?: return
        if (System.currentTimeMillis() - c.time > 15_000L) return
        copiedImage = PillData("i${c.id}", c.time, null, ClipStore.uriOf(c), ClipStore.mimeOfName(c.data),
            store.fileOf(c), if (indo) "Gambar" else "Image")
        refreshPill()
    }

    private fun setPill(d0: PillData?) {
        val d = if (d0 != null && d0.key in consumed) null else d0
        if (d?.key == pillData?.key) { applyPill(); return }
        pillData = d
        ui.removeCallbacks(pillExpireRun)
        pillThumb.setImageDrawable(null)
        if (d != null) {
            if (d.text != null) {
                pillIcon.visibility = View.VISIBLE
                pillThumb.visibility = View.GONE
                pillText.text = d.text.replace('\n', ' ').trim().take(200)
            } else {
                pillIcon.visibility = View.GONE
                pillThumb.visibility = View.VISIBLE
                pillText.text = d.label
                loadPillThumb(d)
            }
            ui.postDelayed(pillExpireRun, (d.time + PILL_TTL_MS - System.currentTimeMillis()).coerceAtLeast(0L))
        }
        applyPill()
    }

    /** The pill takes the toolbar's place while the field is empty; typing or a secure field brings the bar back. */
    private fun applyPill() {
        // one thing at a time: toolbar mode never shows the word-suggestion row underneath
        if (barToolbarMode && suggRow.visibility != View.GONE) suggRow.visibility = View.GONE
        val show = pillData != null && barToolbarMode
        val pv = if (show) View.VISIBLE else View.GONE
        val tv = if (barToolbarMode && !show) View.VISIBLE else View.GONE
        if (pillRow.visibility != pv) pillRow.visibility = pv      // touching visibility forces a layout pass
        if (toolbar.visibility != tv) toolbar.visibility = tv
    }

    private fun dismissPill() {
        pillData?.let { consumed.add(it.key) }
        if (consumed.size > 40) consumed.clear()
        setPill(null)
    }

    private fun onPillTap() {
        val d = pillData ?: return
        if (d.text != null) {
            dismissPill()
            onPasteText(d.text)
        } else if (d.uri != null && onPasteImage(d.uri, d.mime ?: "image/png")) {
            dismissPill()
        }
    }

    private fun loadPillThumb(d: PillData) {
        Thread {
            val bmp: Bitmap? = try {
                if (d.file != null) {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(d.file.path, o)
                    var ss = 1
                    while (o.outWidth / ss > 256) ss *= 2
                    BitmapFactory.decodeFile(d.file.path, BitmapFactory.Options().apply { inSampleSize = ss })
                } else contentResolver.loadThumbnail(d.uri!!, Size(128, 128), null)
            } catch (e: Exception) { null }
            if (bmp != null) ui.post { if (!destroyed && pillData?.key == d.key) pillThumb.setImageBitmap(bmp) }
        }.start()
    }

    /** While the keyboard is on screen (and screenshots are enabled) a new screenshot refreshes the pill. */
    private fun startShotWatch() {
        if (shotWatching || !prefs.screenshots || !Screenshots.granted(this)) return
        try {
            contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, shotObserver)
            shotWatching = true
        } catch (e: Exception) { }
    }

    private fun stopShotWatch() {
        if (!shotWatching) return
        try { contentResolver.unregisterContentObserver(shotObserver) } catch (e: Exception) { }
        shotWatching = false
    }

    // ---------- suggestion bar (computed off the main thread, newest request wins) ----------

    private fun updateSuggestions() { ui.removeCallbacks(suggRun); ui.postDelayed(suggRun, 15) }

    private fun requestSuggestions() {
        if (!::bar.isInitialized || destroyed) return
        if (jaActive) { if (jc.isEmpty) jaRequest(); return }
        val w = word.toString()
        val prev = prevWord
        val l = plang
        val ac = autoCorrectOn()
        val cap = kb.shift != 0
        val sec = secure
        val on = prefs.suggestions
        val tau = acTau()
        val emojiOn = prefs.emojiSuggest && !glideActive
        val ctx = lmContext()
        val mine = ++seq
        exec?.execute {
            if (mine != seq) return@execute          // a newer key press already replaced this request: do not compute it
            val r = computeSugg(w, prev, l, ac, cap, sec, on, tau, emojiOn, ctx)
            ui.post { if (!destroyed && mine == seq) showSugg(r) }
        }
    }

    private fun computeSugg(w: String, prev: String, l: Int, ac: Boolean, cap: Boolean, sec: Boolean, on: Boolean,
                            tau: Double, emojiOn: Boolean, ctx: List<String>): Sugg {
        if (sec) return Sugg(arrayOfNulls(3), false, true, -1)
        if (!on || (w.isEmpty() && prev.isEmpty())) return Sugg(arrayOfNulls(3), true, false, -1)
        val unknown = w.isNotEmpty() && !predictor.isKnown(w, l)
        val list = ArrayList<String>()
        var applies = false   // will space replace the typed word by the first entry?
        if (unknown && ac) {
            val fix = predictor.correction(w, prev, l, ctx)
            if (fix != null) {
                list.add(fix.word)
                for (o in fix.others) if (o !in list) list.add(o)
                applies = fix.confidence >= tau
            }
        }
        for (s in predictor.suggest(w, prev, l, 3, ctx)) {
            val c = Predictor.properCase(s, w, cap)
            if (c !in list && c != w) list.add(c)
        }
        val arr = arrayOfNulls<String>(3)
        if (unknown) {
            // the middle slot always shows what space will do: the correction when we are sure, else the word as typed
            if (applies) { arr[0] = w; arr[1] = list.getOrNull(0); arr[2] = list.getOrNull(1); return Sugg(arr, false, false, 0) }
            arr[0] = list.getOrNull(0); arr[1] = w; arr[2] = list.getOrNull(1)
            return Sugg(arr, false, false, 1)
        }
        arr[1] = list.getOrNull(0); arr[0] = list.getOrNull(1); arr[2] = list.getOrNull(2)
        var emoji: String? = null
        if (emojiOn && w.length >= 2 && EmojiData.wordsReady()) {     // loaded in the background, see onStartInputView
            emoji = EmojiData.emojiFor(w.lowercase())
            if (emoji != null) arr[2] = emoji
        }
        return Sugg(arr, false, false, -1, emoji)
    }

    private fun showSugg(r: Sugg) {
        if (jaActive) return                          // Japanese owns the bar (a late answer from before the switch)
        for (i in 0..2) vals[i] = r.vals[i]
        emojiSlot = if (r.emoji != null) 2 else -1
        if (r.secure) sugg.set(arrayOf(null, "Kolom aman", null), -1, -1)
        else sugg.set(r.vals, 1, r.literalIdx)
        val showTool = r.toolbar
        suggRow.visibility = if (showTool) View.GONE else View.VISIBLE
        barToolbarMode = showTool
        applyPill()                                   // also decides the toolbar's visibility
    }

    /** The emoji slot was tapped: keep the typed word and add the emoji after it. */
    private fun pickEmoji(ic: InputConnection, e: String) {
        if (word.isNotEmpty()) finishWord(ic, " ")      // learns the word; it is a known word, so nothing is corrected
        ic.commitText(" $e ", 1)
        EmojiData.addRecent(this, e)
        lastCorrection = null
        spaceFromSuggestion = true
        updateSuggestions()
        scheduleSync()
    }

    private fun pick(i: Int) {
        val s = vals[i] ?: return
        val ic = currentInputConnection ?: return
        if (i == emojiSlot && !glideActive) { pickEmoji(ic, s); return }
        if (glideActive) { replaceGlide(ic, s); return }
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText("$s ", 1)
        if (!secure) predictor.observe(s)
        if (canLearn()) { predictor.accept(s); predictor.learn(prevWord, s) }
        setPrev(s.lowercase())
        word.setLength(0)
        lastCorrection = null
        spaceFromSuggestion = true
        updateSuggestions()
        scheduleSync()
    }
}
