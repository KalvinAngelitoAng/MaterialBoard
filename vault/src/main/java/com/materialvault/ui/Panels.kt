package com.materialvault.ui

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.materialboard.mbui.*
import com.materialvault.crypto.BioKey
import com.materialvault.crypto.CryptoException
import com.materialvault.gen.Strength
import com.materialvault.store.NewerVersionException
import com.materialvault.store.VaultSession

/** The Indonesian word list (passphrases) and the strength meter built on it, loaded once. */
object Words {
    @Volatile private var words: List<String>? = null
    @Volatile private var strength: Strength? = null
    fun list(ctx: Context): List<String> = words ?: synchronized(this) {
        words ?: ctx.assets.open("wordlist.txt").bufferedReader().readLines().filter { it.isNotBlank() }.also { words = it }
    }
    fun strength(ctx: Context): Strength = strength ?: synchronized(this) { strength ?: Strength(list(ctx)).also { strength = it } }
}

/** Four segments and a label under a password field ("Sangat lemah" … "Sangat kuat"). */
class StrengthMeter(private val kit: Kit, private val field: EditText) {
    private val bars = Array(4) { View(kit.ctx) }
    private val label = kit.text("", 13f, 500, kit.t.onSurfaceVariant)
    var score = 0
        private set
    val view = LinearLayout(kit.ctx).apply {
        orientation = LinearLayout.VERTICAL
        val row = LinearLayout(kit.ctx)
        for ((i, b) in bars.withIndex()) row.addView(b, LinearLayout.LayoutParams(0, kit.dp(6), 1f).apply { if (i > 0) leftMargin = kit.dp(4) })
        addView(row, kit.lp(top = kit.dp(8)))
        addView(label, kit.lp(top = kit.dp(6)).apply { leftMargin = kit.dp(4) })
    }
    var onChange: ((Int) -> Unit)? = null

    init {
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { update() }
        })
        update()
    }

    fun update() {
        val ed = field.text
        val chars = CharArray(ed.length).also { ed.getChars(0, ed.length, it, 0) }
        val r = Words.strength(kit.ctx).estimate(chars)
        chars.fill(' ')
        score = if (chars.isEmpty()) -1 else r.score
        val t = kit.t
        val col = when (r.score) { 0, 1 -> t.tertiaryContainer.let { mix(it, t.onTertiaryContainer, 0.35f) }; 2 -> t.secondary; else -> t.primary }
        val lit = if (score < 0) 0 else maxOf(1, r.score)         // score 0 still lights one segment
        for ((i, b) in bars.withIndex()) b.background = kit.rounded(if (i < lit) col else t.surfaceHighest, 3f)
        label.text = if (score < 0) "" else "${r.label} · sekitar ${r.bits.toInt()} bit"
        onChange?.invoke(score)
    }
}

/**
 * The unlock UI used by the app, the autofill sheet and the save sheet: fingerprint first (prompted automatically),
 * master password as the always-available path, growing waits after 5 wrong tries, recovery code if one exists.
 */
class UnlockPanel(private val act: VaultActivity, private val subtitle: String?, private val onUnlocked: () -> Unit) {
    private val kit = act.kit
    private val t = kit.t
    private val store = VaultSession.store
    private val status = kit.text("", 14f, 500, t.onSurfaceVariant).apply { gravity = Gravity.CENTER }
    private val pw = kit.field("Master password", secret = true)
    private val recovery = kit.field("Kunci pemulihan (XXXX-XXXX-…)").apply { visibility = View.GONE }
    private var go: TextView
    private var busy = false
    private var usingRecovery = false
    private val tick = object : Runnable { override fun run() { refreshLockout() } }

    val view: LinearLayout = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val badge = FrameLayout(act)
        badge.addView(ShapeBg(act, 9, 0.07f).apply { color = t.primaryContainer }, FrameLayout.LayoutParams(kit.dp(72), kit.dp(72)))
        badge.addView(IconView(act, IconView.LOCK, t.onPrimaryContainer).apply { isClickable = false }, FrameLayout.LayoutParams(kit.dp(32), kit.dp(32), Gravity.CENTER))
        addView(badge, LinearLayout.LayoutParams(kit.dp(72), kit.dp(72)))
        addView(kit.text("Brankas terkunci", 24f, 650, t.onSurface).apply { gravity = Gravity.CENTER }, kit.lp(top = kit.dp(16)))
        if (subtitle != null) addView(kit.text(subtitle, 15f, 400, t.onSurfaceVariant).apply { gravity = Gravity.CENTER }, kit.lp(top = kit.dp(6)))
        addView(pw, kit.lp(top = kit.dp(24)))
        addView(recovery, kit.lp(top = kit.dp(24)))
        addView(status, kit.lp(top = kit.dp(10)))
        go = kit.button("Buka", 0) { submit() }
        addView(go, kit.lp(top = kit.dp(12)))
        if (store.hasBio() && BioKey.available(act)) addView(kit.button("Pakai sidik jari", 1) { biometric() }, kit.lp(top = kit.dp(8)))
        if (store.hasRecovery) addView(kit.button("Lupa master password?", 2) { toggleRecovery() }, kit.lp(top = kit.dp(4)))
    }

    init {
        pw.imeOptions = EditorInfo.IME_ACTION_DONE
        pw.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        refreshLockout()
    }

    /** Call when the panel becomes visible: shows the fingerprint sheet right away if biometrics are set up. */
    fun start() { if (store.hasBio() && BioKey.available(act)) view.post { biometric() } }

    private fun toggleRecovery() {
        usingRecovery = !usingRecovery
        pw.visibility = if (usingRecovery) View.GONE else View.VISIBLE
        recovery.visibility = if (usingRecovery) View.VISIBLE else View.GONE
        status.text = if (usingRecovery) "Masukkan 28 karakter kunci pemulihan. Setelah itu kamu membuat master password baru." else ""
    }

    private fun refreshLockout() {
        val left = act.prefs.lockoutUntil - System.currentTimeMillis()
        if (left > 0) {
            go.isEnabled = false; go.alpha = 0.5f
            status.text = "Terlalu banyak percobaan. Coba lagi dalam ${(left + 999) / 1000} detik."
            view.removeCallbacks(tick); view.postDelayed(tick, 1000)
        } else if (!go.isEnabled) {
            go.isEnabled = true; go.alpha = 1f; status.text = ""
        }
    }

    private fun submit() {
        if (busy || act.prefs.lockoutUntil > System.currentTimeMillis()) return
        val usingRec = usingRecovery
        val chars = if (usingRec) null else kit.takeChars(pw)
        val code = if (usingRec) recovery.text.toString() else null
        if (chars != null && chars.isEmpty()) { status.text = "Masukkan master password"; return }
        busy = true
        go.text = "Membuka…"
        status.text = ""
        act.async({
            if (chars != null) store.unlockWithPassword(chars, VaultSession.target(act)) else store.unlockWithRecovery(code!!)
        }) { r ->
            busy = false
            go.text = "Buka"
            r.onSuccess {
                act.prefs.recordSuccess()
                if (usingRec) recovery.setText("")
                onUnlocked()
            }.onFailure { e ->
                when (e) {
                    is NewerVersionException -> status.text = e.message
                    is CryptoException -> {
                        act.prefs.recordFailure(System.currentTimeMillis())
                        status.text = if (usingRec) "Kunci pemulihan salah" else "Password salah atau file rusak"
                        refreshLockout()
                    }
                    else -> status.text = "Gagal membuka: ${e.message}"
                }
            }
        }
    }

    private fun biometric() {
        val blob = store.readBio() ?: return
        val c = BioKey.decryptCipher(blob)
        if (c == null) {
            store.deleteBio()
            status.text = "Sidik jari di HP ini berubah, jadi kunci biometrik dihapus. Pakai master password, lalu aktifkan lagi di Pengaturan."
            return
        }
        BioKey.prompt(act, "Buka materialVault", subtitle, c, onOk = { cc ->
            val vk = try { BioKey.open(cc, blob) } catch (e: Exception) { null }
            if (vk == null) { status.text = "Sidik jari tidak bisa membuka brankas"; return@prompt }
            act.async({ store.unlockWithVk(vk) }) { r ->
                r.onSuccess { act.prefs.recordSuccess(); onUnlocked() }
                    .onFailure { status.text = "Kunci biometrik tidak cocok lagi. Pakai master password." }
            }
        }, onFallback = { pw.requestFocus() }, onError = { msg -> status.text = msg })
    }
}

/** Choose a new master password (onboarding, after the recovery code, or "Ganti master password"). */
class NewPasswordPanel(private val act: VaultActivity, title: String, intro: String, private val button: String,
                       private val onSubmit: (CharArray, () -> Unit) -> Unit) {
    private val kit = act.kit
    private val t = kit.t
    private val p1 = kit.field("Master password baru", secret = true)
    private val p2 = kit.field("Ulangi master password", secret = true)
    private val meter = StrengthMeter(kit, p1)
    private val status = kit.text("", 14f, 500, t.onSurfaceVariant)
    private var go: TextView

    val view: LinearLayout = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        addView(kit.text(title, 24f, 650, t.onSurface))
        addView(kit.text(intro, 15f, 400, t.onSurfaceVariant), kit.lp(top = kit.dp(8)))
        addView(p1, kit.lp(top = kit.dp(20)))
        addView(meter.view)
        addView(p2, kit.lp(top = kit.dp(12)))
        addView(status, kit.lp(top = kit.dp(10)))
        go = kit.button(button, 0) { submit() }
        addView(go, kit.lp(top = kit.dp(12)))
    }

    private fun submit() {
        if (meter.score < Strength.MIN_MASTER_SCORE) {
            status.text = "Master password harus minimal \"Kuat\". Coba lebih panjang, atau 5 kata acak dari Pembuat password."
            return
        }
        val a = CharArray(p1.text.length).also { p1.text.getChars(0, p1.text.length, it, 0) }
        val b = CharArray(p2.text.length).also { p2.text.getChars(0, p2.text.length, it, 0) }
        val same = a.contentEquals(b)
        b.fill('\u0000')
        if (!same) { a.fill('\u0000'); status.text = "Kedua password tidak sama"; return }
        kit.takeChars(p1); kit.takeChars(p2)
        go.isEnabled = false; go.text = "Menyiapkan kunci…"; status.text = "Menghitung kunci (Argon2id). Tunggu sebentar."
        onSubmit(a) { go.isEnabled = true; go.text = button }
    }

    fun error(msg: String) { status.text = msg }
}
