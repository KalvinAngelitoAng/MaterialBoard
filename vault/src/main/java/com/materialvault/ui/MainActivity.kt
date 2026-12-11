package com.materialvault.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.autofill.AutofillManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import com.materialboard.mbui.*
import com.materialvault.autofill.AppCerts
import com.materialvault.autofill.Matcher
import com.materialvault.autofill.Psl
import com.materialvault.crypto.BioKey
import com.materialvault.crypto.CryptoException
import com.materialvault.crypto.KdfParams
import com.materialvault.crypto.VaultCrypto
import com.materialvault.gen.Generator
import com.materialvault.store.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * materialVault's app: one activity, a stack of screens (switching instantly; only touches animate, as in
 * materialBoard). Locking at any moment drops every screen and shows the unlock screen.
 */
class MainActivity : VaultActivity() {

    private companion object {
        const val OB_INTRO = "ob0"; const val OB_PW = "ob1"; const val OB_CODE = "ob2"; const val OB_BIO = "ob3"; const val OB_AUTOFILL = "ob4"
        const val UNLOCK = "unlock"; const val NEWPW = "newpw"; const val LIST = "list"; const val DETAIL = "detail:"; const val EDIT = "edit:"
        const val GEN = "gen"; const val SETTINGS = "settings"; const val LOOK = "look"; const val BACKUP = "backup"; const val ABOUT = "about"
        const val REQ_EXPORT = 41; const val REQ_IMPORT_MVLT = 42; const val REQ_IMPORT_CSV = 43
        const val DAY = 24 * 3600 * 1000L
    }

    private val store get() = VaultSession.store
    private lateinit var host: FrameLayout
    private var current: View? = null
    private val stack = ArrayList<String>()
    private var unlockPanel: UnlockPanel? = null
    private var recoveryCode: String? = null      // shown once during onboarding, memory only
    private var unlockedAt = 0L
    private var query = ""
    private var filter = 0                        // 0 all, 1 favorites, 2 recent, 3+ tag
    private var tagFilter: String? = null

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = FrameLayout(this)
        setContentView(host)
        EdgeToEdge.padForSystemBars(host)            // Android 15+: pages stay clear of the status bar, nav bar and keyboard
        applyWindowColors()
        goRoot()
    }

    override fun onResume() {
        super.onResume()
        if (stack.lastOrNull() == OB_AUTOFILL || stack.lastOrNull() == SETTINGS) show()     // autofill status may have changed
    }

    /** uiMode is in configChanges, so follow the phone's light/dark switch here (when the palette follows the phone). */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val now = themeOf(prefs)
        if (now.dark != t.dark || now.primary != t.primary) retheme()
    }

    override fun onLockChanged(open: Boolean) {
        if (!open && store.exists()) { recoveryCode = null; goRoot() }
        // opened elsewhere (autofill or save sheet) while this screen showed the lock: move on
        else if (open && stack.lastOrNull() == UNLOCK) { unlockedAt = System.currentTimeMillis(); goRoot() }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val top = stack.lastOrNull()
        if (stack.size > 1 && top != OB_CODE && top != NEWPW) { stack.removeAt(stack.size - 1); show() }
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /** Where the app should be for the vault's current state. */
    private fun goRoot() {
        stack.clear()
        stack.add(when {
            !store.exists() -> OB_INTRO
            !store.isOpen -> UNLOCK
            store.needsNewPassword -> NEWPW
            recoveryCode != null -> OB_CODE
            !prefs.onboarded -> OB_BIO
            else -> LIST
        })
        show()
    }

    private fun go(screen: String) { stack.add(screen); show() }
    private fun back() { @Suppress("DEPRECATION") onBackPressed() }

    private fun show() {
        val old = current
        unlockPanel = null
        val v = try { build(stack.last()) } catch (e: IllegalStateException) { stack.clear(); stack.add(UNLOCK); build(UNLOCK) }
        current = v
        host.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        old?.let { host.removeView(it) }
        unlockPanel?.start()
    }

    private fun retheme() {
        t = themeOf(prefs); kit = Kit(this, t)
        applyWindowColors()
        show()
    }

    private fun build(s: String): View = when {
        s == OB_INTRO -> obIntro()
        s == OB_PW -> obPassword()
        s == OB_CODE -> obCode()
        s == OB_BIO -> obBio()
        s == OB_AUTOFILL -> obAutofill()
        s == UNLOCK -> unlockScreen()
        s == NEWPW -> newPasswordScreen()
        s == LIST -> listScreen()
        s.startsWith(DETAIL) -> detailScreen(s.removePrefix(DETAIL))
        s.startsWith(EDIT) -> editScreen(s.removePrefix(EDIT))
        s == GEN -> generatorScreen()
        s == SETTINGS -> settingsScreen()
        s == LOOK -> lookScreen()
        s == BACKUP -> backupScreen()
        s == ABOUT -> aboutScreen()
        else -> listScreen()
    }

    // ---------- onboarding ----------

    private fun obIntro(): View {
        val (sv, col) = kit.page(null, null)
        val badge = FrameLayout(this)
        badge.addView(ShapeBg(this, 9, 0.07f).apply { color = t.primaryContainer }, FrameLayout.LayoutParams(kit.dp(88), kit.dp(88)))
        badge.addView(IconView(this, IconView.KEY, t.onPrimaryContainer).apply { isClickable = false }, FrameLayout.LayoutParams(kit.dp(40), kit.dp(40), Gravity.CENTER))
        col.addView(badge, kit.lp(w = kit.dp(88), h = kit.dp(88), top = kit.dp(40)))
        col.addView(kit.text("materialVault", 36f, 700, t.onSurface).apply { letterSpacing = -0.02f }, kit.lp(top = kit.dp(28)))
        col.addView(kit.text("Password manager offline untuk HP ini. Mengisi login lewat Android, dan tampil sebagai saran di materialBoard.", 16f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(8)))
        val facts = listOf(
            IconView.SHIELD to "Dienkripsi AES-256-GCM. Kuncinya dari master password-mu (Argon2id).",
            IconView.LOCK to "Tanpa izin internet. Tidak ada sinkronisasi, tidak ada server.",
            IconView.KEYBOARD to "Password diisi Android langsung ke aplikasi, tidak lewat keyboard.",
            IconView.EXPORT to "Cadangan kamu yang pegang: file terenkripsi, simpan di mana saja.")
        val card = kit.card(t.surfaceLow)
        for ((icon, s) in facts) {
            val r = LinearLayout(this).apply { setPadding(0, kit.dp(6), 0, kit.dp(6)) }
            r.addView(IconView(this, icon, t.primary).apply { isClickable = false }, LinearLayout.LayoutParams(kit.dp(22), kit.dp(22)).apply { rightMargin = kit.dp(14) })
            r.addView(kit.text(s, 15f, 400, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(r)
        }
        col.addView(card, kit.lp(top = kit.dp(24)))
        col.addView(kit.button("Mulai", 0) { go(OB_PW) }, kit.lp(top = kit.dp(24)))
        return sv
    }

    private var obWithRecovery = true

    private fun obPassword(): View {
        val (sv, col) = kit.page(null, { back() })
        lateinit var panel: NewPasswordPanel
        panel = NewPasswordPanel(this, "Buat master password",
            "Satu password untuk membuka semuanya. Pilih yang panjang dan belum pernah kamu pakai: misalnya 5 kata acak.",
            "Buat brankas") { chars, reset ->
            val withRec = obWithRecovery
            async({
                val params = VaultCrypto.calibrate()
                prefs.kdfM = params.m; prefs.kdfT = params.t
                store.create(chars, params, withRec)
            }) { r ->
                r.onSuccess { code -> recoveryCode = code; unlockedAt = System.currentTimeMillis(); goRoot() }
                 .onFailure { e -> reset(); panel.error("Gagal membuat brankas: ${e.message}") }
            }
        }
        col.addView(panel.view, kit.lp(top = kit.dp(12)))
        val warn = kit.card(t.tertiaryContainer, 16)
        warn.addView(LinearLayout(this).apply {
            addView(IconView(this@MainActivity, IconView.WARNING, t.onTertiaryContainer).apply { isClickable = false }, LinearLayout.LayoutParams(kit.dp(22), kit.dp(22)).apply { rightMargin = kit.dp(12) })
            addView(kit.text("Master password tidak bisa dipulihkan. Tanpa kunci pemulihan, lupa password = semua isi brankas hilang.", 14f, 500, t.onTertiaryContainer),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })
        col.addView(warn, kit.lp(top = kit.dp(20)))
        kit.Group(col).apply {
            add(kit.switchRow("Buat kunci pemulihan", "Kode 28 karakter, ditampilkan sekali. Disarankan.", { obWithRecovery }, IconView.KEY) { obWithRecovery = it })
        }.let { col.addView(View(this), kit.lp(h = kit.dp(12))); it.done() }
        return sv
    }

    private fun obCode(): View {
        val (sv, col) = kit.page("Kunci pemulihan", null)
        val code = recoveryCode ?: return listScreen()
        col.addView(kit.text("Catat kode ini di kertas dan simpan di tempat aman. Kode ini hanya ditampilkan sekarang. Dengan kode ini kamu bisa membuka brankas kalau lupa master password.", 15f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(4)))
        val card = kit.card(t.primaryContainer)
        card.addView(kit.text(code.replace("-", " - "), 22f, 600, t.onPrimaryContainer).apply {
            typeface = android.graphics.Typeface.MONOSPACE; gravity = Gravity.CENTER; letterSpacing = 0.04f
        })
        col.addView(card, kit.lp(top = kit.dp(20)))
        var ok = false
        lateinit var next: TextView
        kit.Group(col).apply {
            add(kit.switchRow("Saya sudah mencatat kode ini", null, { ok }) { ok = it; next.alpha = if (it) 1f else 0.5f })
        }.let { col.addView(View(this), kit.lp(h = kit.dp(16))); it.done() }
        next = kit.button("Lanjut", 0) {
            if (!ok) { kit.toast("Catat dulu kodenya"); return@button }
            recoveryCode = null
            goRoot()
        }.apply { alpha = 0.5f }
        col.addView(next, kit.lp(top = kit.dp(20)))
        return sv
    }

    private fun obBio(): View {
        val (sv, col) = kit.page("Buka dengan sidik jari", null)
        val avail = BioKey.available(this)
        col.addView(kit.text(if (avail) "Buka harian cukup dengan sidik jari (biometrik kelas Strong). Kuncinya disimpan di hardware aman HP dan otomatis tidak berlaku bila sidik jari baru ditambahkan."
            else "HP ini tidak punya biometrik kelas Strong yang aktif. Kamu tetap bisa memakai master password, dan mengaktifkan ini nanti di Pengaturan.", 15f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(4)))
        if (avail) col.addView(kit.button(if (store.hasBio()) "Sudah aktif" else "Aktifkan sidik jari", 0) {
            enableBiometric { go(OB_AUTOFILL) }
        }, kit.lp(top = kit.dp(24)))
        col.addView(kit.button(if (avail) "Lewati" else "Lanjut", if (avail) 2 else 0) { go(OB_AUTOFILL) }, kit.lp(top = kit.dp(8)))
        return sv
    }

    private fun autofillEnabled(): Boolean = try { getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true } catch (e: Exception) { false }

    private fun obAutofill(): View {
        val (sv, col) = kit.page("Isi otomatis", { back() })
        autofillSteps(col)
        col.addView(kit.button("Selesai", 0) { prefs.onboarded = true; goRoot() }, kit.lp(top = kit.dp(24)))
        return sv
    }

    /** Autofill service + Chrome setting + import, shared by onboarding and settings. */
    private fun autofillSteps(col: LinearLayout) {
        val on = autofillEnabled()
        col.addView(kit.text("Android hanya mengizinkan satu layanan isi otomatis. Memilih materialVault berarti menggantikan Google Password Manager atau Samsung Pass.", 15f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(4)))
        val g = kit.Group(col)
        g.add(kit.row("Jadikan layanan isi otomatis", if (on) "Aktif" else "Pengaturan › Layanan isi otomatis", IconView.KEY,
            if (on) IconView(this, IconView.CHECK, t.primary).apply { isClickable = false; layoutParams = ViewGroup.LayoutParams(kit.dp(24), kit.dp(24)) } else kit.chevron()) {
            try { startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:$packageName"))) }
            catch (e: Exception) { kit.toast("Buka Pengaturan › Sistem › Bahasa & input › Layanan isi otomatis") }
        })
        g.add(kit.row("Chrome", "Chrome › Setelan › Isi otomatis › pilih \"Isi otomatis dengan layanan lain\", lalu mulai ulang Chrome", IconView.GLOBE))
        g.add(kit.row("Pindahkan password lama", "Ekspor CSV dari Google Password Manager, Bitwarden, atau Firefox, lalu impor di sini", IconView.IMPORT, kit.chevron()) { pickCsv() })
        col.addView(View(this), kit.lp(h = kit.dp(12)))
        g.done()
        col.addView(kit.text("Di materialBoard, login yang cocok muncul sebagai chip di bar saran (Android 11+).", 14f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(12)).apply { leftMargin = kit.dp(4) })
    }

    // ---------- unlock & new password ----------

    private fun unlockScreen(): View {
        val sv = ScrollView(this).apply { setBackgroundColor(t.surface); isFillViewport = true }
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(kit.dp(24), kit.dp(48), kit.dp(24), kit.dp(48)) }
        val p = UnlockPanel(this, null) { unlockedAt = System.currentTimeMillis(); goRoot() }
        wrap.addView(p.view, kit.lp())
        sv.addView(wrap, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        unlockPanel = p
        return sv
    }

    private fun newPasswordScreen(): View {
        val (sv, col) = kit.page(null, null)
        lateinit var panel: NewPasswordPanel
        panel = NewPasswordPanel(this, "Master password baru", "Brankas dibuka dengan kunci pemulihan. Buat master password baru sebelum lanjut.", "Simpan") { chars, reset ->
            async({ store.changePassword(chars, VaultSession.target(this)) }) { r ->
                r.onSuccess { kit.toast("Master password diganti"); goRoot() }.onFailure { reset(); panel.error("Gagal: ${it.message}") }
            }
        }
        col.addView(panel.view, kit.lp(top = kit.dp(32)))
        return sv
    }

    // ---------- list ----------

    private fun listScreen(): View {
        val doc = store.doc
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(t.surface) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(kit.dp(20), kit.dp(16), kit.dp(8), kit.dp(4)) }
        head.addView(kit.text("materialVault", 26f, 700, t.onSurface).apply { letterSpacing = -0.02f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(kit.iconButton(IconView.DICE, t.onSurface, "Pembuat password") { go(GEN) }, LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)))
        head.addView(kit.iconButton(IconView.LOCK, t.onSurface, "Kunci sekarang") { store.lock() }, LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)))
        head.addView(kit.iconButton(IconView.GEAR, t.onSurface, "Pengaturan") { go(SETTINGS) }, LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)))
        root.addView(head)

        val lv = ListView(this).apply { divider = null; dividerHeight = 0; selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false; setPadding(0, 0, 0, kit.dp(96)) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(kit.dp(16), kit.dp(4), kit.dp(16), kit.dp(8)) }
        // backup reminder (plan: when nothing was exported in the last 30 days)
        val last = doc.settings.lastExportAt
        if (doc.entries.isNotEmpty() && (last == 0L || System.currentTimeMillis() - last > 30 * DAY)) {
            val card = kit.card(t.tertiaryContainer, 16)
            card.addView(kit.text(if (last == 0L) "Belum ada cadangan" else "Cadangan terakhir ${(System.currentTimeMillis() - last) / DAY} hari lalu", 16f, 600, t.onTertiaryContainer))
            card.addView(kit.text("HP hilang atau rusak = brankas ikut hilang. Simpan file cadangan terenkripsi di tempat lain.", 14f, 400, t.onTertiaryContainer), kit.lp(top = kit.dp(4)))
            card.addView(kit.button("Ekspor sekarang", 0) { exportVault() }, kit.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, top = kit.dp(12)))
            header.addView(card, kit.lp(bottom = kit.dp(12)))
        }
        val search = kit.field("Cari judul, situs, aplikasi, username…", query)
        header.addView(search, kit.lp())
        val chips = LinearLayout(this).apply { setPadding(0, kit.dp(10), 0, kit.dp(4)) }
        val labels = listOf("Semua", "Favorit", "Terakhir dipakai") + doc.tags()
        header.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        lv.addHeaderView(header, null, false)

        var items: List<Entry> = emptyList()
        val empty = kit.text("", 15f, 400, t.onSurfaceVariant).apply { gravity = Gravity.CENTER; setPadding(kit.dp(32), kit.dp(48), kit.dp(32), kit.dp(48)) }
        lv.addFooterView(empty, null, false)
        val adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(p: Int) = items[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convert: View?, parent: ViewGroup?): View = entryRow(items[p])
        }
        fun refresh() {
            val hits = if (query.isBlank()) null else doc.search(query).mapTo(HashSet()) { it.id }
            fun ok(e: Entry) = hits == null || e.id in hits
            items = when (filter) {
                1 -> doc.favorites().filter(::ok)
                2 -> doc.recent(50).filter(::ok)
                else -> if (tagFilter != null) doc.withTag(tagFilter!!).filter(::ok) else doc.search(query)
            }
            empty.text = when {
                doc.entries.isEmpty() -> "Brankas masih kosong.\nTambah login dengan tombol +, atau impor dari Pengaturan › Cadangan."
                items.isEmpty() -> "Tidak ada yang cocok"
                else -> ""
            }
            adapter.notifyDataSetChanged()
        }
        fun drawChips() {
            chips.removeAllViews()
            for ((i, l) in labels.withIndex()) {
                val sel = (i < 3 && filter == i && tagFilter == null) || (i >= 3 && tagFilter == l)
                chips.addView(kit.text(l, 14f, 600, if (sel) t.onSecondaryContainer else t.onSurfaceVariant, 40).apply {
                    gravity = Gravity.CENTER; setPadding(kit.dp(16), 0, kit.dp(16), 0); minHeight = kit.dp(36)
                    background = kit.ripple(kit.rounded(if (sel) t.secondaryContainer else t.surfaceLow, 18f))
                    setOnClickListener {
                        if (i < 3) { filter = i; tagFilter = null } else { filter = 3; tagFilter = l }
                        drawChips(); refresh()
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, kit.dp(36)).apply { rightMargin = kit.dp(8) })
            }
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) { query = e?.toString() ?: ""; refresh() }
        })
        lv.adapter = adapter
        drawChips(); refresh()
        val frame = FrameLayout(this)
        frame.addView(lv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val fab = FrameLayout(this).apply {
            background = kit.ripple(kit.rounded(t.primaryContainer, 20f)); elevation = kit.dpf(3f); isClickable = true
            contentDescription = "Tambah login"
            addView(IconView(this@MainActivity, IconView.PLUS, t.onPrimaryContainer).apply { isClickable = false }, FrameLayout.LayoutParams(kit.dp(28), kit.dp(28), Gravity.CENTER))
            setOnClickListener { go(EDIT + "new") }
            Anim.pressable(this, 0.92f)
        }
        frame.addView(fab, FrameLayout.LayoutParams(kit.dp(64), kit.dp(64), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, kit.dp(20), kit.dp(24)) })
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun entryRow(e: Entry): View {
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(kit.dp(16), kit.dp(10), kit.dp(16), kit.dp(10))
            background = kit.ripple(null, kit.rounded(android.graphics.Color.WHITE, 20f))
            setOnClickListener { go(DETAIL + e.id) }
        }
        r.addView(kit.avatar(e.display), LinearLayout.LayoutParams(kit.dp(44), kit.dp(44)).apply { rightMargin = kit.dp(16) })
        val tc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(kit.text(e.display, 16f, 600, t.onSurface).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val sub = e.username.ifEmpty { e.urls.firstOrNull() ?: e.apps.firstOrNull()?.let { AppCerts.label(this, it.pkg) } ?: "" }
        if (sub.isNotEmpty()) tc.addView(kit.text(sub, 14f, 400, t.onSurfaceVariant).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, kit.lp(top = kit.dp(2)))
        r.addView(tc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (e.favorite) r.addView(IconView(this, IconView.STAR, t.primary).apply { filled = true; isClickable = false }, LinearLayout.LayoutParams(kit.dp(20), kit.dp(20)))
        // the password is never shown in the list
        return r
    }

    // ---------- detail ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun detailScreen(id: String): View {
        val e = store.doc.get(id) ?: return listScreen().also { stack.removeAt(stack.size - 1) }
        val star = kit.iconButton(IconView.STAR, t.onSurface, "Favorit") {
            store.edit { d, now -> d.put(d.get(id)!!.copy(favorite = !e.favorite), now) }; show()
        }.apply { filled = e.favorite; color = if (e.favorite) t.primary else t.onSurface }
        val edit = kit.iconButton(IconView.EDIT, t.onSurface, "Ubah") { go(EDIT + id) }
        val (sv, col) = kit.page(null, { back() }, listOf(star, edit))
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(kit.avatar(e.display, 56), LinearLayout.LayoutParams(kit.dp(56), kit.dp(56)).apply { rightMargin = kit.dp(16) })
        head.addView(kit.text(e.display, 26f, 650, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(head, kit.lp(top = kit.dp(12), bottom = kit.dp(16)))

        val g = kit.Group(col)
        if (e.username.isNotEmpty()) g.add(kit.row("Username", e.username, IconView.GHOST,
            kit.iconButton(IconView.COPY, t.onSurfaceVariant, "Salin username") { Clip.copy(this, e.username, false, 0); kit.toast("Username disalin") }
                .apply { layoutParams = ViewGroup.LayoutParams(kit.dp(44), kit.dp(44)) }))
        // password: masked; press and hold to see; copy clears itself
        val masked = "•".repeat(minOf(maxOf(e.password.length, 8), 16))
        val pwRow = kit.row("Password", masked, IconView.KEY,
            kit.iconButton(IconView.COPY, t.onSurfaceVariant, "Salin password") { copySecret(id, e.password) }
                .apply { layoutParams = ViewGroup.LayoutParams(kit.dp(44), kit.dp(44)) })
        val subView = ((pwRow.getChildAt(1) as LinearLayout).getChildAt(1) as TextView).apply { typeface = android.graphics.Typeface.MONOSPACE }
        pwRow.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { reveal { subView.text = e.password; subView.setTextColor(t.onSurface) }; true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { subView.text = masked; subView.setTextColor(t.onSurfaceVariant); true }
                else -> true
            }
        }
        g.add(pwRow)
        col.addView(View(this)); g.done()
        col.addView(kit.text("Tahan baris password untuk melihat. Salinan terhapus otomatis setelah ${prefs.clipClearSeconds} detik.", 13f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(8)).apply { leftMargin = kit.dp(16) })

        if (e.urls.isNotEmpty() || e.apps.isNotEmpty()) {
            kit.sectionLabel(col, "Dipakai di")
            val g2 = kit.Group(col)
            for (u in e.urls) g2.add(kit.row(Matcher.hostOf(u) ?: u, "Situs (semua subdomain ${Psl.get(this).registrable(Matcher.hostOf(u) ?: "") ?: u})", IconView.GLOBE))
            for (a in e.apps) g2.add(kit.row(AppCerts.label(this, a.pkg), if (a.certSha256.isEmpty()) "${a.pkg} · sertifikat dicatat saat pertama dipakai" else "${a.pkg} · ${a.certSha256.take(8)}…", IconView.LINK))
            g2.done()
        }
        if (e.notes.isNotEmpty()) {
            kit.sectionLabel(col, "Catatan")
            col.addView(kit.card(t.surfaceLow, 16).apply { addView(kit.text(e.notes, 15f, 400, t.onSurface).apply { setTextIsSelectable(true) }) })
        }
        if (e.tags.isNotEmpty()) col.addView(kit.text("Tag: " + e.tags.joinToString(", "), 14f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(12)).apply { leftMargin = kit.dp(16) })
        if (e.history.isNotEmpty()) {
            kit.sectionLabel(col, "Riwayat password")
            val g3 = kit.Group(col)
            for (h in e.history) {
                val m = "•".repeat(10)
                val r = kit.row(m, "Diganti ${fmt(h.changedAt)}", IconView.CLOCK,
                    kit.iconButton(IconView.COPY, t.onSurfaceVariant, "Salin password lama") { copySecret(null, h.password) }.apply { layoutParams = ViewGroup.LayoutParams(kit.dp(44), kit.dp(44)) })
                val title = (r.getChildAt(1) as LinearLayout).getChildAt(0) as TextView
                title.typeface = android.graphics.Typeface.MONOSPACE
                r.setOnTouchListener { _, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { reveal { title.text = h.password }; true }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { title.text = m; true }
                        else -> true
                    }
                }
                g3.add(r)
            }
            g3.done()
        }
        col.addView(kit.text("Dibuat ${fmt(e.createdAt)} · diubah ${fmt(e.updatedAt)}" + (if (e.lastUsedAt > 0) " · dipakai ${fmt(e.lastUsedAt)}" else ""), 13f, 400, t.onSurfaceVariant),
            kit.lp(top = kit.dp(20)).apply { leftMargin = kit.dp(16) })
        col.addView(kit.button("Hapus entri", 3) {
            kit.confirm(this, "Hapus \"${e.display}\"?", "Penghapusan permanen. Tidak ada tempat sampah, jadi entri ini tidak bisa dikembalikan (kecuali dari cadangan).", "Hapus", danger = true) {
                store.edit { d, _ -> d.delete(id) }
                kit.toast("Dihapus"); back()
            }
        }, kit.lp(w = ViewGroup.LayoutParams.WRAP_CONTENT, top = kit.dp(20)))
        return sv
    }

    private fun fmt(t: Long): String = if (t <= 0) "-" else SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("id")).format(Date(t))

    private fun copySecret(id: String?, secret: String) {
        Clip.copy(this, secret, true, prefs.clipClearSeconds)
        if (id != null) store.edit { d, now -> d.markUsed(id, now) }
        kit.toast(if (prefs.clipClearSeconds > 0) "Disalin. Dihapus dari clipboard dalam ${prefs.clipClearSeconds} detik" else "Disalin")
    }

    /** Plan option: showing a password asks for the fingerprint again when the session is older than a minute. */
    private fun reveal(show: () -> Unit) {
        if (!prefs.reauthToReveal || System.currentTimeMillis() - unlockedAt < 60_000) { show(); return }
        val blob = store.readBio()
        val c = blob?.let { BioKey.decryptCipher(it) }
        if (blob != null && c != null) {
            BioKey.prompt(this, "Lihat password", null, c, onOk = { cc ->
                val vk = try { BioKey.open(cc, blob) } catch (e: Exception) { null }
                val ok = vk != null && VaultCrypto.same(vk, store.vkCopy())
                vk?.fill(0)
                if (ok) { unlockedAt = System.currentTimeMillis(); kit.toast("Tahan lagi untuk melihat") }
            }, onFallback = { askPassword("Lihat password") { it.fill('\u0000'); unlockedAt = System.currentTimeMillis(); kit.toast("Tahan lagi untuk melihat") } }, onError = { kit.toast(it) })
        } else askPassword("Lihat password") { it.fill('\u0000'); unlockedAt = System.currentTimeMillis(); kit.toast("Tahan lagi untuk melihat") }
    }

    /** Asks for the master password and checks it (slow KDF in the background). */
    private fun askPassword(title: String, onOk: (CharArray) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(kit.dp(24), kit.dp(24), kit.dp(24), kit.dp(16)) }
        box.addView(kit.text(title, 22f, 650, t.onSurface))
        val f = kit.field("Master password", secret = true)
        val st = kit.text("", 14f, 500, t.onSurfaceVariant)
        box.addView(f, kit.lp(top = kit.dp(16))); box.addView(st, kit.lp(top = kit.dp(8)))
        lateinit var d: android.app.AlertDialog
        val row = LinearLayout(this).apply { gravity = Gravity.END }
        row.addView(kit.button("Batal", 2) { d.dismiss() })
        row.addView(kit.button("Lanjut", 0) {
            val a = kit.takeChars(f)
            val keep = a.copyOf()
            st.text = "Memeriksa…"
            async({ store.verifyPassword(a) }) { r ->
                if (r.getOrDefault(false)) { d.dismiss(); onOk(keep) } else { keep.fill('\u0000'); st.text = "Password salah" }
            }
        })
        box.addView(row, kit.lp(top = kit.dp(16)))
        d = kit.dialog(this, box)
    }

    // ---------- edit ----------

    private fun editScreen(id: String): View {
        val isNew = id == "new"
        val orig = if (isNew) Entry() else store.doc.get(id) ?: return listScreen().also { stack.removeAt(stack.size - 1) }
        val (sv, col) = kit.page(if (isNew) "Tambah login" else "Ubah login", { back() })
        val title = kit.field("Judul (mis. BCA mobile)", orig.title)
        val user = kit.field("Username atau email", orig.username, email = true)
        val pw = kit.field("Password", orig.password, secret = true)
        val meter = StrengthMeter(kit, pw)
        val urls = kit.field("Situs, satu per baris (mis. tokopedia.com)", orig.urls.joinToString("\n"), multiline = true).apply { minLines = 2 }
        val notes = kit.field("Catatan", orig.notes, multiline = true)
        val tags = kit.field("Tag, pisahkan dengan koma", orig.tags.joinToString(", "))
        var apps = orig.apps.toMutableList()
        var fav = orig.favorite

        col.addView(kit.labeled("Judul", title), kit.lp(top = kit.dp(12)))
        col.addView(kit.labeled("Username", user), kit.lp(top = kit.dp(14)))
        val pwRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        pwRow.addView(pw, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        var visible = false
        lateinit var eye: IconView
        eye = kit.iconButton(IconView.EYE, t.onSurfaceVariant, "Tampilkan") {
            visible = !visible
            pw.inputType = InputType.TYPE_CLASS_TEXT or (if (visible) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD)
            pw.setSelection(pw.text.length); eye.kind = if (visible) IconView.EYE_OFF else IconView.EYE
        }
        pwRow.addView(eye, LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)).apply { leftMargin = kit.dp(4) })
        pwRow.addView(kit.iconButton(IconView.DICE, t.onSecondaryContainer, "Buat password", t.secondaryContainer) {
            generatorDialog { pw.setText(it); pw.setSelection(it.length) }
        }, LinearLayout.LayoutParams(kit.dp(48), kit.dp(48)).apply { leftMargin = kit.dp(4) })
        col.addView(kit.labeled("Password", pwRow), kit.lp(top = kit.dp(14)))
        col.addView(meter.view)
        col.addView(kit.labeled("Situs", urls), kit.lp(top = kit.dp(14)))

        kit.sectionLabel(col, "Aplikasi")
        val appsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun drawApps() {
            appsBox.removeAllViews()
            val g = kit.Group(appsBox)
            for (a in apps) g.add(kit.row(AppCerts.label(this, a.pkg), a.pkg + if (a.certSha256.isEmpty()) " · belum ada sertifikat" else " · ${a.certSha256.take(8)}…", IconView.LINK,
                kit.iconButton(IconView.CLOSE, t.onSurfaceVariant, "Lepas") { apps = apps.filter { it.pkg != a.pkg }.toMutableList(); drawApps() }
                    .apply { layoutParams = ViewGroup.LayoutParams(kit.dp(44), kit.dp(44)) }))
            g.add(kit.row("Kaitkan aplikasi", "Sertifikat penanda tangannya dicatat otomatis", IconView.PLUS) {
                appPicker { pkg ->
                    val cert = AppCerts.current(this, pkg)
                    if (cert == null) kit.toast("Sertifikat aplikasi tidak terbaca")
                    else { apps = (apps.filter { it.pkg != pkg } + AppLink(pkg, cert)).toMutableList(); drawApps() }
                }
            })
            g.done()
        }
        drawApps()
        col.addView(appsBox)
        col.addView(kit.labeled("Catatan", notes), kit.lp(top = kit.dp(20)))
        col.addView(kit.labeled("Tag", tags), kit.lp(top = kit.dp(14)))
        kit.Group(col).apply { add(kit.switchRow("Favorit", null, { fav }, IconView.STAR) { fav = it }) }.let { col.addView(View(this), kit.lp(h = kit.dp(14))); it.done() }

        col.addView(kit.button(if (isNew) "Simpan" else "Simpan perubahan", 0) {
            val urlList = urls.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
            val bad = urlList.firstOrNull { Matcher.hostOf(it) == null }
            if (bad != null) { kit.toast("Situs tidak valid: $bad"); return@button }
            val newPw = pw.text.toString()
            if (title.text.isBlank() && urlList.isEmpty() && apps.isEmpty() && user.text.isBlank()) { kit.toast("Isi judul, username, situs, atau aplikasi"); return@button }
            val saved = store.edit { d, now ->
                val base = (if (isNew) orig else d.get(id) ?: orig).withPassword(newPw, now)
                d.put(base.copy(title = title.text.toString().trim(), username = user.text.toString().trim(), urls = urlList, apps = apps,
                    notes = notes.text.toString(), tags = tags.text.toString().split(',').map { it.trim() }.filter { it.isNotEmpty() }, favorite = fav), now)
            }
            pw.setText("")
            stack.removeAt(stack.size - 1)
            if (isNew) stack.add(DETAIL + saved.id)
            show()
        }, kit.lp(top = kit.dp(24)))
        return sv
    }

    /** Installed launcher apps to link (visible thanks to the <queries> launcher intent, no QUERY_ALL_PACKAGES). */
    private fun appPicker(onPick: (String) -> Unit) {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct().filter { it != packageName }
            .map { it to AppCerts.label(this, it) }.sortedBy { it.second.lowercase() }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(kit.dp(16), kit.dp(20), kit.dp(16), kit.dp(8)) }
        box.addView(kit.text("Pilih aplikasi", 22f, 650, t.onSurface), kit.lp(bottom = kit.dp(12)).apply { leftMargin = kit.dp(8) })
        val search = kit.field("Cari aplikasi")
        box.addView(search)
        var shown = apps
        lateinit var d: android.app.AlertDialog
        val lv = ListView(this).apply { divider = null }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(p: Int) = shown[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, c: View?, parent: ViewGroup?): View {
                val (pkg, label) = shown[p]
                return LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(kit.dp(8), kit.dp(8), kit.dp(8), kit.dp(8))
                    addView(ImageView(this@MainActivity).apply { try { setImageDrawable(pm.getApplicationIcon(pkg)) } catch (e: PackageManager.NameNotFoundException) {} },
                        LinearLayout.LayoutParams(kit.dp(36), kit.dp(36)).apply { rightMargin = kit.dp(12) })
                    val tc = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
                    tc.addView(kit.text(label, 15f, 500, t.onSurface)); tc.addView(kit.text(pkg, 12f, 400, t.onSurfaceVariant))
                    addView(tc)
                }
            }
        }
        lv.adapter = ad
        lv.setOnItemClickListener { _, _, p, _ -> d.dismiss(); onPick(shown[p].first) }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                val q = e.toString().lowercase(); shown = apps.filter { it.second.lowercase().contains(q) || it.first.contains(q) }; ad.notifyDataSetChanged()
            }
        })
        box.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, kit.dp(400)).apply { topMargin = kit.dp(8) })
        d = kit.dialog(this, box)
    }

    // ---------- generator ----------

    private fun generatorScreen(): View {
        val (sv, col) = kit.page("Pembuat password", { back() })
        col.addView(generatorView(null), kit.lp(top = kit.dp(8)))
        return sv
    }

    private fun generatorDialog(onUse: (String) -> Unit) {
        lateinit var d: android.app.AlertDialog
        val sv = ScrollView(this)
        sv.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(kit.dp(16), kit.dp(20), kit.dp(16), kit.dp(12))
            addView(kit.text("Buat password", 22f, 650, t.onSurface), kit.lp(bottom = kit.dp(8)).apply { leftMargin = kit.dp(8) })
            addView(generatorView { d.dismiss(); onUse(it) })
        })
        d = kit.dialog(this, sv)
    }

    /** Password (8–64, character sets) or passphrase (4–8 words) with its entropy in bits. Settings persist in the vault. */
    private fun generatorView(onUse: ((String) -> Unit)?): View {
        val gen = Generator()
        var s = store.doc.settings
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val out = kit.text("", 20f, 500, t.onPrimaryContainer).apply { typeface = android.graphics.Typeface.MONOSPACE; gravity = Gravity.CENTER; setTextIsSelectable(true) }
        val bits = kit.text("", 13f, 500, t.onPrimaryContainer).apply { gravity = Gravity.CENTER }
        val card = kit.card(t.primaryContainer).apply { addView(out); addView(bits, kit.lp(top = kit.dp(8))) }
        box.addView(card)
        var value = ""
        fun regen() {
            value = if (s.genPassphrase) gen.passphrase(Words.list(this), s.genWords)
                    else gen.password(s.genLength, s.genLower, s.genUpper, s.genDigits, s.genSymbols)
            out.text = value
            val b = if (s.genPassphrase) gen.passphraseBits(Words.list(this).size, s.genWords, false)
                    else gen.passwordBits(s.genLength, s.genLower, s.genUpper, s.genDigits, s.genSymbols)
            bits.text = "Entropi sekitar ${b.toInt()} bit"
        }
        // saved a moment after the last change, so dragging a slider does not rewrite the vault on every step
        val save = Runnable { val ns = s; if (store.isOpen) store.edit { d, _ -> d.settings = ns.copy(lastExportAt = d.settings.lastExportAt) } }
        fun persist() { ui.removeCallbacks(save); ui.postDelayed(save, 800) }
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER }
        actions.addView(kit.button("Buat ulang", 1) { regen() })
        actions.addView(kit.button("Salin", if (onUse == null) 0 else 1) { Clip.copy(this, value, true, prefs.clipClearSeconds); kit.toast("Disalin") }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = kit.dp(8) })
        if (onUse != null) actions.addView(kit.button("Pakai", 0) { onUse(value) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = kit.dp(8) })
        box.addView(actions, kit.lp(top = kit.dp(12)))
        val opts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun drawOpts() {
            opts.removeAllViews()
            val g = kit.Group(opts)
            g.add(kit.groupRow("Jenis", null, kit.buttonGroup(listOf("Password", "Passphrase"), if (s.genPassphrase) 1 else 0) { i ->
                s = s.copy(genPassphrase = i == 1); persist(); regen(); drawOpts()
            }))
            if (s.genPassphrase) {
                g.add(kit.sliderRow("Jumlah kata", 4, 8, "", { s.genWords }) { v -> s = s.copy(genWords = v); persist(); regen() })
            } else {
                g.add(kit.sliderRow("Panjang", Generator.MIN_LEN, Generator.MAX_LEN, "", { s.genLength }) { v -> s = s.copy(genLength = v); persist(); regen() })
                fun sw(label: String, get: () -> Boolean, set: (Boolean) -> Unit) = kit.switchRow(label, null, get) { v ->
                    set(v)
                    if (!s.genLower && !s.genUpper && !s.genDigits && !s.genSymbols) { s = s.copy(genLower = true); kit.toast("Minimal satu jenis karakter"); drawOpts() }
                    persist(); regen()
                }
                g.add(sw("Huruf kecil (a-z)", { s.genLower }) { s = s.copy(genLower = it) })
                g.add(sw("Huruf besar (A-Z)", { s.genUpper }) { s = s.copy(genUpper = it) })
                g.add(sw("Angka (0-9)", { s.genDigits }) { s = s.copy(genDigits = it) })
                g.add(sw("Simbol (!@#…)", { s.genSymbols }) { s = s.copy(genSymbols = it) })
            }
            g.done()
        }
        drawOpts()
        box.addView(opts, kit.lp(top = kit.dp(16)))
        box.addView(kit.text("Dibuat dengan SecureRandom di HP ini. Passphrase memakai 4.096 kata Indonesia (12 bit per kata).", 13f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(12)).apply { leftMargin = kit.dp(8) })
        regen()
        return box
    }

    // ---------- settings ----------

    private fun settingsScreen(): View {
        val (sv, col) = kit.page("Pengaturan", { back() })
        kit.sectionLabel(col, "Kunci")
        kit.Group(col).apply {
            val mins = listOf(0, 1, 5, 15)
            add(kit.groupRow("Kunci otomatis", "Setelah tidak dipakai", kit.buttonGroup(listOf("Segera", "1 mnt", "5 mnt", "15 mnt"), mins.indexOf(prefs.autoLockMinutes).coerceAtLeast(0)) { prefs.autoLockMinutes = mins[it] }))
            add(kit.switchRow("Kunci saat layar mati", null, { prefs.lockOnScreenOff }, IconView.LOCK) { prefs.lockOnScreenOff = it })
            if (BioKey.available(this@MainActivity)) {
                add(kit.switchRow("Buka dengan sidik jari", "Biometrik kelas Strong, kunci di Android Keystore", { store.hasBio() }, IconView.FINGERPRINT) { on ->
                    if (on) enableBiometric { show() } else { BioKey.delete(); store.deleteBio() }
                })
                add(kit.switchRow("Sidik jari untuk melihat password", "Bila brankas sudah terbuka lebih dari 1 menit", { prefs.reauthToReveal }, IconView.EYE) { prefs.reauthToReveal = it })
            }
            val secs = listOf(15, 30, 60, 0)
            add(kit.groupRow("Hapus clipboard", "Password yang disalin dihapus setelah", kit.buttonGroup(listOf("15 dtk", "30 dtk", "60 dtk", "Tidak"), secs.indexOf(prefs.clipClearSeconds).coerceAtLeast(1)) { prefs.clipClearSeconds = secs[it] }))
        }.done()

        kit.sectionLabel(col, "Master password")
        kit.Group(col).apply {
            add(kit.row("Ganti master password", "Hanya kunci pembungkus yang berubah; isi brankas tidak dienkripsi ulang", IconView.KEY, kit.chevron()) { changeMasterPassword() })
            add(kit.row(if (store.hasRecovery) "Buat kunci pemulihan baru" else "Buat kunci pemulihan", if (store.hasRecovery) "Kode lama tidak berlaku lagi" else "Untuk membuka brankas kalau lupa master password", IconView.SHIELD, kit.chevron()) {
                kit.confirm(this@MainActivity, "Kunci pemulihan baru?", "Kode baru ditampilkan sekali. Kode lama langsung tidak berlaku.", "Buat") {
                    async({ store.setRecovery(true) }) { r -> r.onSuccess { code -> showCode(code!!) }.onFailure { kit.toast("Gagal: ${it.message}") } }
                }
            })
            if (store.hasRecovery) add(kit.row("Matikan kunci pemulihan", "Lupa master password berarti brankas tidak bisa dibuka", IconView.CLOSE) {
                kit.confirm(this@MainActivity, "Matikan kunci pemulihan?", "Tanpa kunci pemulihan, lupa master password = semua isi brankas hilang.", "Matikan", danger = true) { store.setRecovery(false); show() }
            })
        }.done()

        kit.sectionLabel(col, "Data")
        kit.Group(col).apply {
            add(kit.row("Cadangan & impor", "Ekspor file terenkripsi, impor .mvlt atau CSV", IconView.EXPORT, kit.chevron()) { go(BACKUP) })
            add(kit.row("Isi otomatis", if (autofillEnabled()) "Aktif" else "Belum aktif", IconView.KEYBOARD, kit.chevron()) { go(OB_AUTOFILL) })
            add(kit.row("Tampilan", "Warna, terang/gelap, gerak, getaran", IconView.PALETTE, kit.chevron()) { go(LOOK) })
            add(kit.row("Tentang", "Keamanan, lisensi", IconView.INFO, kit.chevron()) { go(ABOUT) })
        }.done()

        kit.sectionLabel(col, "Lanjutan")
        val k = store.kdf
        kit.Group(col).apply {
            add(kit.row("Parameter kunci", if (k == null) "-" else if (k.id == KdfParams.ARGON2ID) "Argon2id · ${k.m / 1024} MiB · ${k.t} putaran · ${k.p} jalur" else "PBKDF2-HMAC-SHA256 · ${k.t} iterasi", IconView.MOTION))
            add(kit.row("Kalibrasi ulang", "Ukur ulang di HP ini (target 0,5–1 detik saat membuka)", IconView.CLOCK) { recalibrate() })
            add(kit.row("Hapus brankas dari HP ini", "Semua entri hilang kecuali ada cadangan", IconView.TRASH, titleColor = t.onTertiaryContainer) { destroyVault() })
        }.done()
        return sv
    }

    private fun showCode(code: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(kit.dp(24), kit.dp(24), kit.dp(24), kit.dp(16)) }
        box.addView(kit.text("Kunci pemulihan baru", 22f, 650, t.onSurface))
        box.addView(kit.text("Catat sekarang. Kode ini tidak akan ditampilkan lagi.", 14f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(8)))
        box.addView(kit.card(t.primaryContainer).apply { addView(kit.text(code.replace("-", " - "), 20f, 600, t.onPrimaryContainer).apply { typeface = android.graphics.Typeface.MONOSPACE; gravity = Gravity.CENTER }) }, kit.lp(top = kit.dp(16)))
        lateinit var d: android.app.AlertDialog
        box.addView(kit.button("Sudah dicatat", 0) { d.dismiss(); show() }, kit.lp(top = kit.dp(16)))
        d = kit.dialog(this, box)
        d.setCancelable(false)
    }

    private fun enableBiometric(then: () -> Unit) {
        val c = try { BioKey.encryptCipher(this) } catch (e: Exception) { kit.toast("Biometrik tidak bisa dipakai: ${e.message}"); return }
        BioKey.prompt(this, "Aktifkan sidik jari", "Untuk membuka materialVault", c, onOk = { cc ->
            try {
                val vk = store.vkCopy()
                store.writeBio(BioKey.seal(cc, vk))
                vk.fill(0)
                kit.toast("Sidik jari aktif"); then()
            } catch (e: Exception) { kit.toast("Gagal: ${e.message}"); BioKey.delete() }
        }, onFallback = { BioKey.delete(); show() }, onError = { BioKey.delete(); kit.toast(it); show() })
    }

    private fun changeMasterPassword() {
        askPassword("Master password saat ini") { old ->
            old.fill('\u0000')
            val box = ScrollView(this)
            lateinit var d: android.app.AlertDialog
            lateinit var panel: NewPasswordPanel
            panel = NewPasswordPanel(this, "Master password baru", "Kunci pemulihan dan sidik jari tetap berlaku.", "Ganti") { chars, reset ->
                async({ store.changePassword(chars, VaultSession.target(this)) }) { r ->
                    r.onSuccess { d.dismiss(); kit.toast("Master password diganti") }.onFailure { reset(); panel.error("Gagal: ${it.message}") }
                }
            }
            box.addView(panel.view.apply { setPadding(kit.dp(24), kit.dp(24), kit.dp(24), kit.dp(16)) })
            d = kit.dialog(this, box)
        }
    }

    private fun recalibrate() {
        askPassword("Kalibrasi ulang") { pw ->
            kit.toast("Mengukur…")
            async({
                val p = VaultCrypto.calibrate()
                prefs.kdfM = p.m; prefs.kdfT = p.t
                store.changePassword(pw, p)
                p
            }) { r -> r.onSuccess { kit.toast("Argon2id ${it.m / 1024} MiB, ${it.t} putaran"); show() }.onFailure { kit.toast("Gagal: ${it.message}") } }
        }
    }

    private fun destroyVault() {
        kit.confirm(this, "Hapus brankas?", "Semua entri di HP ini dihapus permanen. Pastikan kamu punya cadangan kalau masih butuh isinya.", "Lanjut", danger = true) {
            askPassword("Konfirmasi hapus") { pw ->
                pw.fill('\u0000')
                BioKey.delete(); store.destroy(); prefs.onboarded = false; prefs.recordSuccess()
                kit.toast("Brankas dihapus"); goRoot()
            }
        }
    }

    // ---------- look ----------

    private fun lookScreen(): View {
        val (sv, col) = kit.page("Tampilan", { back() })
        kit.sectionLabel(col, "Warna (sama dengan materialBoard)")
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val options = (if (android.os.Build.VERSION.SDK_INT >= 31) listOf(PALETTE_DYNAMIC to "Wallpaper") else emptyList()) + PALETTES.map { it.id to it.label }
        var row: LinearLayout? = null
        for ((i, o) in options.withIndex()) {
            if (i % 4 == 0) { row = LinearLayout(this); grid.addView(row, kit.lp(top = kit.dp(4))) }
            val dark = isDark(prefs)
            val sw = if (o.first == PALETTE_DYNAMIC) (dynamicScheme(this, dark) ?: PALETTES[0].light).let { intArrayOf(it.primary, it.secondaryContainer, it.tertiaryContainer) } else paletteById(o.first)!!.swatch
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            cell.addView(PaletteSwatch(this, sw).apply { this.t = this@MainActivity.t; setInitial(prefs.palette == o.first); setOnClickListener { prefs.palette = o.first; retheme() } })
            cell.addView(kit.text(o.second, 12f, 500, t.onSurfaceVariant).apply { gravity = Gravity.CENTER })
            row!!.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        col.addView(grid)
        kit.sectionLabel(col, "Mode")
        kit.Group(col).apply {
            add(kit.groupRow("Terang / gelap", null, kit.buttonGroup(listOf("Ikuti HP", "Terang", "Gelap"), prefs.darkMode) { prefs.darkMode = it; retheme() }))
            add(kit.switchRow("Hitam pekat (AMOLED)", "Hanya di mode gelap", { prefs.amoled }) { prefs.amoled = it; retheme() })
        }.done()
        kit.sectionLabel(col, "Gerak & sentuhan")
        kit.Group(col).apply {
            add(kit.groupRow("Tingkat gerak", "Tenang: tanpa pantulan. Mati: untuk yang sensitif gerak.",
                kit.buttonGroup(Motion.LEVEL_LABELS, prefs.motionLevel.coerceIn(0, 2)) { prefs.motionLevel = it; Motion.load(prefs) }))
            add(kit.switchRow("Getaran", "Getaran ringan saat menekan switch, tombol, dan slider", { prefs.haptics }, IconView.MOTION) { prefs.haptics = it; Haptics.enabled = it })
        }.done()
        return sv
    }

    // ---------- backup ----------

    private fun backupScreen(): View {
        val (sv, col) = kit.page("Cadangan & impor", { back() })
        val last = store.doc.settings.lastExportAt
        col.addView(kit.text(if (last == 0L) "Belum pernah diekspor." else "Ekspor terakhir: ${fmt(last)}.", 15f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(4)).apply { leftMargin = kit.dp(4) })
        kit.Group(col).apply {
            add(kit.row("Ekspor brankas", "File .mvlt terenkripsi. Dibuka dengan master password atau kunci pemulihan. Sidik jari tidak ikut.", IconView.EXPORT, kit.chevron()) { exportVault() })
            add(kit.row("Impor file .mvlt", "Gabungkan (yang terbaru menang) atau ganti semua", IconView.IMPORT, kit.chevron()) { pick(REQ_IMPORT_MVLT, arrayOf("*/*")) })
            add(kit.row("Impor CSV", "Dari Google Password Manager, Chrome, Bitwarden, Firefox", IconView.IMPORT, kit.chevron()) { pickCsv() })
        }.let { col.addView(View(this), kit.lp(h = kit.dp(16))); it.done() }
        col.addView(kit.text("Brankas tidak pernah ikut backup Google atau transfer HP. Simpan file ekspor di tempat lain (laptop, flashdisk, cloud pilihanmu): isinya tetap terenkripsi.", 13f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(16)).apply { leftMargin = kit.dp(16); rightMargin = kit.dp(16) })
        return sv
    }

    private fun exportVault() {
        val name = "materialvault-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".mvlt"
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, name), REQ_EXPORT)
        } catch (e: Exception) { kit.toast("Tidak ada aplikasi file") }
    }

    private fun pickCsv() = pick(REQ_IMPORT_CSV, arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))

    private fun pick(req: Int, mimes: Array<String>) {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, mimes), req)
        } catch (e: Exception) { kit.toast("Tidak ada aplikasi file") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK || !store.isOpen) return
        when (requestCode) {
            REQ_EXPORT -> async({
                val bytes = store.exportBytes()
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
            }) { r -> r.onSuccess { kit.toast("Cadangan tersimpan"); show() }.onFailure { kit.toast("Gagal menyimpan: ${it.message}") } }
            REQ_IMPORT_MVLT -> {
                val bytes = try { contentResolver.openInputStream(uri)!!.use { it.readBytes() } } catch (e: Exception) { null }
                if (bytes == null || bytes.size > 32 * 1024 * 1024) { kit.toast("File tidak bisa dibaca"); return }
                importMvltDialog(bytes)
            }
            REQ_IMPORT_CSV -> {
                val text = try { contentResolver.openInputStream(uri)!!.use { it.readBytes() }.toString(Charsets.UTF_8) } catch (e: Exception) { null }
                if (text == null) { kit.toast("File tidak bisa dibaca"); return }
                val res = CsvImport.parse(text, store.doc.entries)
                if (res.entries.isEmpty()) {
                    if (res.duplicates > 0) kit.confirm(this, "Semua sudah ada", "${res.duplicates} login di file ini sudah ada di brankas, jadi tidak ada yang perlu diimpor. " +
                        "File CSV itu tidak terenkripsi. Hapus sekarang?", "Hapus file") { deleteCsv(uri) }
                    else kit.toast("Tidak ada login di file ini (${res.format})")
                    return
                }
                kit.confirm(this, "Impor ${res.entries.size} login?", "Format: ${res.format}." + (if (res.duplicates > 0) " ${res.duplicates} duplikat dilewati." else "") +
                    (if (res.skipped > 0) " ${res.skipped} baris bukan login dilewati." else ""), "Impor") {
                    store.addAll(res.entries)
                    show()
                    kit.toast("${res.entries.size} login diimpor")
                    kit.confirm(this, "Hapus file CSV aslinya", "File CSV itu tidak terenkripsi: siapa pun yang membukanya bisa membaca semua password. Hapus sekarang?", "Hapus file") { deleteCsv(uri) }
                }
            }
        }
    }

    private fun deleteCsv(uri: Uri) {
        val ok = try { DocumentsContract.deleteDocument(contentResolver, uri) } catch (e: Exception) { false }
        kit.toast(if (ok) "File CSV dihapus" else "Tidak bisa menghapus otomatis. Hapus manual dari aplikasi file.")
    }

    private fun importMvltDialog(bytes: ByteArray) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(kit.dp(24), kit.dp(24), kit.dp(24), kit.dp(16)) }
        box.addView(kit.text("Impor brankas", 22f, 650, t.onSurface))
        box.addView(kit.text("Masukkan master password file itu (bukan brankas ini). Kalau lupa, isi kunci pemulihannya.", 14f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(8)))
        val f = kit.field("Master password file", secret = true)
        val rec = kit.field("…atau kunci pemulihan")
        var merge = 0
        box.addView(f, kit.lp(top = kit.dp(16))); box.addView(rec, kit.lp(top = kit.dp(8)))
        box.addView(kit.buttonGroup(listOf("Gabungkan", "Ganti semua"), 0) { merge = it }, kit.lp(top = kit.dp(16)))
        val st = kit.text("", 14f, 500, t.onSurfaceVariant)
        box.addView(st, kit.lp(top = kit.dp(8)))
        lateinit var d: android.app.AlertDialog
        val row = LinearLayout(this).apply { gravity = Gravity.END }
        row.addView(kit.button("Batal", 2) { d.dismiss() })
        row.addView(kit.button("Impor", 0) {
            val chars = kit.takeChars(f).takeIf { it.isNotEmpty() }
            val code = rec.text.toString().takeIf { it.isNotBlank() }
            if (chars == null && code == null) { st.text = "Isi password atau kunci pemulihan"; return@button }
            st.text = "Membuka file…"
            val doMerge = merge == 0
            fun run() = async({ store.importVault(bytes, chars, code, doMerge) }) { r ->
                r.onSuccess { (a, u) -> d.dismiss(); kit.toast(if (doMerge) "$a baru, $u diperbarui" else "$a entri diimpor"); show() }
                 .onFailure { e -> st.text = if (e is CryptoException) "Password salah atau file rusak" else (e.message ?: "Gagal") }
            }
            if (!doMerge) kit.confirm(this, "Ganti semua entri?", "Semua entri di brankas ini diganti isi file itu.", "Ganti", danger = true) { run() } else run()
        })
        box.addView(row, kit.lp(top = kit.dp(16)))
        d = kit.dialog(this, box)
    }

    // ---------- about ----------

    private fun aboutScreen(): View {
        val (sv, col) = kit.page("Tentang", { back() })
        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }
        col.addView(kit.text("materialVault $v", 18f, 600, t.onSurface), kit.lp(top = kit.dp(4)).apply { leftMargin = kit.dp(4) })
        val facts = listOf(
            "Tanpa izin INTERNET (dijamin manifest). Tanpa library pihak ketiga.",
            "Brankas: AES-256-GCM. Kunci dari master password dengan Argon2id (RFC 9106), parameter dikalibrasi di HP ini.",
            "Sidik jari: kunci AES-256 di Android Keystore (StrongBox bila ada), perlu biometrik setiap kali.",
            "Semua jendela memakai FLAG_SECURE: screenshot dan rekam layar kosong.",
            "Tidak ikut backup Google / transfer HP. Cadangan hanya lewat ekspor manual.",
            "Tidak melindungi dari HP yang di-root atau malware dengan akses root.")
        val card = kit.card(t.surfaceLow, 16)
        for (f in facts) card.addView(LinearLayout(this).apply {
            setPadding(0, kit.dp(4), 0, kit.dp(4))
            addView(IconView(this@MainActivity, IconView.CHECK, t.primary).apply { isClickable = false }, LinearLayout.LayoutParams(kit.dp(20), kit.dp(20)).apply { rightMargin = kit.dp(12) })
            addView(kit.text(f, 14f, 400, t.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })
        col.addView(card, kit.lp(top = kit.dp(16)))
        kit.sectionLabel(col, "Lisensi data")
        col.addView(kit.text("Public Suffix List © Mozilla, MPL 2.0. Daftar kata passphrase diturunkan dari FrequencyWords (OpenSubtitles), CC BY-SA 4.0. Google Sans Flex, SIL OFL 1.1.", 13f, 400, t.onSurfaceVariant), kit.lp().apply { leftMargin = kit.dp(16); rightMargin = kit.dp(16) })
        return sv
    }
}
