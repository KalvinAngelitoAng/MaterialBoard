package com.materialvault.ui

import android.app.assist.AssistStructure
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.autofill.AutofillManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.inline.InlinePresentationSpec
import com.materialboard.mbui.*
import com.materialvault.autofill.*
import com.materialvault.store.*

/**
 * A bottom sheet over the app being filled (or saved from). Tapping outside cancels. It names the app or site that
 * will receive the login, so the user can see where it is going.
 */
abstract class SheetActivity : VaultActivity() {
    protected lateinit var sheet: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT < 35) {     // Android 15+: edge to edge, the sheet pads itself below
            @Suppress("DEPRECATION") window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION") window.navigationBarColor = t.surfaceContainer
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(0x66000000)
            setOnClickListener { cancel() }
        }
        scroll = ScrollView(this).apply { isFillViewport = false; isVerticalScrollBarEnabled = false }
        sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(kit.dp(24), kit.dp(12), kit.dp(24), kit.dp(28))
            background = GradientDrawable().apply { setColor(t.surfaceContainer); cornerRadii = floatArrayOf(kit.dpf(28f), kit.dpf(28f), kit.dpf(28f), kit.dpf(28f), 0f, 0f, 0f, 0f) }
            isClickable = true      // taps on the sheet do not reach the scrim
        }
        scroll.addView(sheet)
        EdgeToEdge.padForSystemBars(sheet, top = false)   // Android 15+: the sheet's surface reaches under the nav bar
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
    }

    /** Replaces the sheet's content (with a drag handle on top). */
    protected fun content(vararg views: View) {
        sheet.removeAllViews()
        sheet.addView(View(this).apply { background = kit.rounded(t.outlineVariant, 2f) },
            LinearLayout.LayoutParams(kit.dp(32), kit.dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = kit.dp(16) })
        for (v in views) {
            (v.parent as? ViewGroup)?.removeView(v)
            val lp = (v.layoutParams as? LinearLayout.LayoutParams) ?: kit.lp()
            lp.bottomMargin = kit.dp(10)
            sheet.addView(v, lp)
        }
    }

    protected fun target(label: String, sub: String?): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(kit.avatar(label, 40), LinearLayout.LayoutParams(kit.dp(40), kit.dp(40)).apply { rightMargin = kit.dp(12) })
        val tc = LinearLayout(this@SheetActivity).apply { orientation = LinearLayout.VERTICAL }
        tc.addView(kit.text(label, 16f, 600, t.onSurface).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        if (sub != null) tc.addView(kit.text(sub, 13f, 400, t.onSurfaceVariant).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE })
        addView(tc)
    }

    protected open fun cancel() { setResult(RESULT_CANCELED); finish() }

    /** Unlock first if needed (and set a new master password after a recovery-code unlock), then run [then]. */
    protected fun whenOpen(subtitle: String, then: () -> Unit) {
        val s = VaultSession.store
        when {
            s.isOpen && s.needsNewPassword -> {
                lateinit var panel: NewPasswordPanel
                panel = NewPasswordPanel(this, "Master password baru", "Brankas dibuka dengan kunci pemulihan. Buat master password baru dulu.", "Simpan") { chars, reset ->
                    async({ s.changePassword(chars, VaultSession.target(this)) }) { r -> r.onSuccess { then() }.onFailure { reset(); panel.error(it.message ?: "Gagal") } }
                }
                content(panel.view)
            }
            s.isOpen -> then()
            else -> {
                val p = UnlockPanel(this, subtitle) { whenOpen(subtitle, then) }
                content(p.view)
                p.start()
            }
        }
    }

    override fun onLockChanged(open: Boolean) { if (!open) cancel() }
}

/** Authentication target of every autofill dataset that needs the user: unlock, confirm an app, warning, manual pick. */
class AutofillActivity : SheetActivity() {
    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_ENTRY = "entry"
        const val EXTRA_SPECS = "specs"
        const val EXTRA_MAX_INLINE = "maxInline"
        const val MODE_UNLOCK = "unlock"
        const val MODE_CONFIRM = "confirm"
        const val MODE_WARN = "warn"
        const val MODE_PICK = "pick"
    }

    private lateinit var req: FillRequestInfo
    private val store get() = VaultSession.store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val structure: AssistStructure? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(AutofillManager.EXTRA_ASSIST_STRUCTURE, AssistStructure::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(AutofillManager.EXTRA_ASSIST_STRUCTURE)
        val specs: List<InlinePresentationSpec> = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(EXTRA_SPECS, InlinePresentationSpec::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<InlinePresentationSpec>(EXTRA_SPECS)) ?: emptyList()
        val r = structure?.let { FillRequestInfo.from(this, it, specs, intent.getIntExtra(EXTRA_MAX_INLINE, 0)) }
        if (r == null) { cancel(); return }
        req = r
        val (label, sub) = labelFor(r.target)
        when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_WARN -> warn(label)
            MODE_CONFIRM -> whenOpen("Mengisi untuk $label") { confirm(label, sub) }
            MODE_PICK -> whenOpen("Mengisi untuk $label") { pick(label, sub) }
            else -> whenOpen("Mengisi untuk $label") { reply(FillBuilder.unlocked(this, req, store, Psl.get(this))) }
        }
    }

    private fun labelFor(tg: Matcher.Target): Pair<String, String?> {
        val app = AppCerts.label(this, tg.pkg)
        val d = tg.trustedDomain
        return if (d != null) d to app else app to tg.pkg
    }

    private fun reply(result: Parcelable) {
        setResult(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, result))
        finish()
    }

    /** An app with a known package name but a different signing key: say so, fill nothing. */
    private fun warn(label: String) {
        val card = kit.card(t.tertiaryContainer, 16).apply {
            addView(LinearLayout(this@AutofillActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(IconView(this@AutofillActivity, IconView.WARNING, t.onTertiaryContainer).apply { isClickable = false }, LinearLayout.LayoutParams(kit.dp(24), kit.dp(24)).apply { rightMargin = kit.dp(12) })
                addView(kit.text("Aplikasi tidak dikenal", 18f, 650, t.onTertiaryContainer))
            })
            addView(kit.text("\"$label\" (${req.target.pkg}) punya nama paket yang sama dengan aplikasi di brankasmu, tetapi ditandatangani kunci lain. Ini ciri aplikasi palsu. materialVault tidak mengisinya.", 14f, 400, t.onTertiaryContainer), kit.lp(top = kit.dp(8)))
            addView(kit.text("Kalau aplikasinya memang diperbarui pembuatnya dengan kunci baru, kaitkan ulang dari detail entri di materialVault.", 13f, 400, t.onTertiaryContainer), kit.lp(top = kit.dp(8)))
        }
        content(card, kit.button("Tutup", 0) { cancel() })
    }

    /** Imported app login without a certificate: pin the app's current certificate after the user says yes. */
    private fun confirm(label: String, sub: String?) {
        val e = store.doc.get(intent.getStringExtra(EXTRA_ENTRY) ?: "") ?: return cancel()
        val cert = AppCerts.current(this, req.target.pkg) ?: return cancel()
        content(
            kit.text("Kaitkan aplikasi ini?", 22f, 650, t.onSurface),
            target(label, sub),
            kit.text("Entri \"${e.display}\" diimpor tanpa sertifikat aplikasi. Kalau ini aplikasi asli (dari Play Store), kaitkan sekarang. Sertifikatnya dicatat dan aplikasi lain dengan nama sama tapi kunci berbeda akan ditolak.", 14f, 400, t.onSurfaceVariant),
            kit.text("Sertifikat: ${cert.chunked(4).take(8).joinToString(" ")}…", 12f, 500, t.onSurfaceVariant).apply { typeface = android.graphics.Typeface.MONOSPACE },
            kit.button("Kaitkan & isi", 0) {
                val upd = store.edit { d, now -> d.put(Matcher.link(d.get(e.id)!!, req.target.pkg, cert).copy(lastUsedAt = now), now) }
                reply(FillBuilder.dataset(this, req, upd, 0))
            },
            kit.button("Batal", 2) { cancel() })
    }

    /** No match: choose by hand. Filling an unlinked site gets a phishing warning; linking is opt-in for websites. */
    private fun pick(label: String, sub: String?) {
        val all = store.doc.search("")
        var shown = all
        val search = kit.field("Cari login")
        val lv = ListView(this).apply {
            divider = null
            // the sheet scrolls too: let the list keep vertical drags that start on it
            setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
        }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(p: Int) = shown[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, c: View?, parent: ViewGroup?): View {
                val e = shown[p]
                return LinearLayout(this@AutofillActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(kit.dp(4), kit.dp(8), kit.dp(4), kit.dp(8))
                    addView(kit.avatar(e.display, 36), LinearLayout.LayoutParams(kit.dp(36), kit.dp(36)).apply { rightMargin = kit.dp(12) })
                    val tc = LinearLayout(this@AutofillActivity).apply { orientation = LinearLayout.VERTICAL }
                    tc.addView(kit.text(e.display, 15f, 600, t.onSurface)); if (e.username.isNotEmpty()) tc.addView(kit.text(e.username, 13f, 400, t.onSurfaceVariant))
                    addView(tc)
                }
            }
        }
        lv.adapter = ad
        lv.setOnItemClickListener { _, _, p, _ -> confirmPick(shown[p], label, sub) }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(ed: android.text.Editable?) { shown = store.doc.search(ed.toString()); ad.notifyDataSetChanged() }
        })
        lv.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, kit.dp(320))
        content(kit.text("Pilih login", 22f, 650, t.onSurface), target(label, sub), search, lv)
        if (all.isEmpty()) content(kit.text("Brankas masih kosong", 18f, 600, t.onSurface), kit.button("Tutup", 0) { cancel() })
    }

    private fun confirmPick(e: Entry, label: String, sub: String?) {
        val domain = req.target.trustedDomain
        var link = domain == null           // apps: linking pins the certificate, safe by default; sites: opt-in
        val g = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val warnCard = kit.card(t.tertiaryContainer, 16).apply {
            addView(kit.text(if (domain != null) "Periksa alamatnya" else "Entri ini belum terkait aplikasi ini", 16f, 650, t.onTertiaryContainer))
            addView(kit.text(if (domain != null) "\"${e.display}\" belum pernah dipakai di $domain. Situs palsu sering meniru nama dan tampilan yang asli. Isi hanya kalau kamu yakin ini situs yang benar."
                else "\"${e.display}\" akan diisi ke $label (${req.target.pkg}).", 14f, 400, t.onTertiaryContainer), kit.lp(top = kit.dp(6)))
        }
        kit.Group(g).apply {
            add(kit.switchRow(if (domain != null) "Kaitkan $domain ke entri ini" else "Kaitkan $label ke entri ini", "Lain kali langsung disarankan", { link }) { link = it })
        }.done()
        content(kit.text("Isi \"${e.display}\"?", 22f, 650, t.onSurface), target(label, sub), warnCard, g,
            kit.button("Isi", 0) {
                val upd = store.edit { d, now ->
                    var x = d.get(e.id)!!.copy(lastUsedAt = now)
                    if (link) {
                        if (domain != null) x = Matcher.linkSite(Psl.get(this), x, domain)
                        else AppCerts.current(this, req.target.pkg)?.let { c -> x = Matcher.link(x, req.target.pkg, c) }
                    }
                    d.put(x, now)
                }
                reply(FillBuilder.dataset(this, req, upd, 0))
            },
            kit.button("Kembali", 2) { pick(label, sub) })
    }
}

/** Shown by onSaveRequest: save a new login or update the password of an existing one. */
class SaveActivity : SheetActivity() {
    companion object { const val EXTRA_TOKEN = "token" }

    private val store get() = VaultSession.store
    private var token: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra(EXTRA_TOKEN)
        val p = PendingSaves.peek(token) ?: return finish()
        val label = p.domain ?: p.appLabel
        whenOpen("Simpan login untuk $label") { form(p, label) }
    }

    override fun cancel() { PendingSaves.take(token); finish() }

    private fun form(p: PendingSave, label: String) {
        val target = Matcher.Target(p.pkg, AppCerts.of(this, p.pkg), p.domain)
        val res = Matcher.find(Psl.get(this), store.doc.entries, target)
        val same = (res.matches + res.unpinned).filter { it.username.equals(p.username, ignoreCase = true) || p.username.isEmpty() }
        val existing = same.firstOrNull()
        if (existing != null && existing.password == p.password) { cancel(); return }      // nothing new
        var update = existing != null
        val title = kit.field("Judul", existing?.title ?: label)
        val user = kit.field("Username", p.username, email = true)
        val masked = kit.text("•".repeat(minOf(maxOf(p.password.length, 8), 16)), 16f, 500, t.onSurfaceVariant).apply { typeface = android.graphics.Typeface.MONOSPACE }
        val views = arrayListOf<View>(
            kit.text(if (existing != null) "Perbarui password?" else "Simpan login?", 22f, 650, t.onSurface),
            target(label, if (p.domain != null) p.appLabel else p.pkg))
        if (existing != null) views.add(kit.buttonGroup(listOf("Perbarui \"${existing.display}\"", "Simpan baru"), 0) { update = it == 0 })
        views.add(kit.labeled("Judul", title)); views.add(kit.labeled("Username", user)); views.add(kit.labeled("Password", masked))
        if (p.domain == null && p.cert == null) views.add(kit.text("Sertifikat aplikasi tidak terbaca; entri dikaitkan setelah konfirmasi saat pertama dipakai.", 12f, 400, t.onSurfaceVariant))
        views.add(kit.button("Simpan", 0) {
            store.edit { d, now ->
                if (update && existing != null) {
                    var x = d.get(existing.id)!!.withPassword(p.password, now).copy(username = user.text.toString().trim(), title = title.text.toString().trim().ifEmpty { existing.title })
                    if (p.domain != null) x = Matcher.linkSite(Psl.get(this), x, p.domain)
                    else if (p.cert != null) x = Matcher.link(x, p.pkg, p.cert)
                    d.put(x, now)
                } else {
                    d.put(Entry(title = title.text.toString().trim().ifEmpty { label }, username = user.text.toString().trim(), password = p.password,
                        urls = listOfNotNull(p.domain), apps = if (p.domain == null) listOf(AppLink(p.pkg, p.cert ?: "")) else emptyList(), lastUsedAt = now), now)
                }
            }
            PendingSaves.take(token)
            kit.toast("Tersimpan di materialVault")
            finish()
        })
        views.add(kit.button("Jangan simpan", 2) { cancel() })
        content(*views.toTypedArray())
    }
}

/** Quick Settings tile: "Kunci brankas" (plan: lock now from anywhere). */
class LockTileService : TileService() {
    private val listener: (Boolean) -> Unit = { refresh() }

    override fun onStartListening() {
        super.onStartListening()
        VaultSession.store.addListener(listener)
        refresh()
    }

    override fun onStopListening() {
        VaultSession.store.removeListener(listener)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        VaultSession.lockNow()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val open = VaultSession.store.isOpen
        tile.state = if (open) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Kunci brankas"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (open) "Terbuka" else "Terkunci"
        tile.updateTile()
    }
}
