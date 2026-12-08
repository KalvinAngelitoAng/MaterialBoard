package com.materialvault.autofill

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import com.materialvault.store.VaultSession
import com.materialvault.ui.SaveActivity

/**
 * The only way a secret leaves the vault for another app. While the vault is locked, no FillResponse ever contains a
 * secret (or even an entry name): only an authentication that opens AutofillActivity.
 */
class MvAutofillService : AutofillService() {

    override fun onFillRequest(request: FillRequest, cancel: CancellationSignal, callback: FillCallback) {
        try {
            val ctx = applicationContext
            val s = request.fillContexts.lastOrNull()?.structure ?: return callback.onSuccess(null)
            val inline = request.inlineSuggestionsRequest
            val r = FillRequestInfo.from(ctx, s, inline?.inlinePresentationSpecs ?: emptyList(), inline?.maxSuggestionCount ?: 0)
                ?: return callback.onSuccess(null)
            if (cancel.isCanceled) return
            val store = VaultSession.store
            val resp = if (store.isOpen) FillBuilder.unlocked(ctx, r, store, Psl.get(ctx)).also { store.touch() } else FillBuilder.locked(ctx, r)
            callback.onSuccess(resp)
        } catch (e: Exception) {
            // never crash the app being filled; an empty answer just shows nothing
            callback.onSuccess(null)
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        try {
            val ctx = applicationContext
            val s = request.fillContexts.lastOrNull()?.structure ?: return callback.onSuccess()
            val pkg = s.activityComponent?.packageName ?: return callback.onSuccess()
            if (pkg == ctx.packageName) return callback.onSuccess()
            val fields = FieldParser.parse(StructureReader.read(s, readValues = true)) ?: return callback.onSuccess()
            val password = fields.password?.value?.takeIf { it.isNotEmpty() } ?: return callback.onSuccess()
            val target = Matcher.Target(pkg, AppCerts.of(ctx, pkg), fields.webDomain)
            val token = PendingSaves.put(PendingSave(
                username = fields.username?.value ?: "",
                password = password,
                pkg = pkg,
                cert = if (target.browser == null) AppCerts.current(ctx, pkg) else null,
                domain = target.trustedDomain,
                appLabel = AppCerts.label(ctx, pkg),
                isNewPassword = fields.newPassword))
            val i = Intent(ctx, SaveActivity::class.java).putExtra(SaveActivity.EXTRA_TOKEN, token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(ctx, token.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT)
            callback.onSuccess(pi.intentSender)
        } catch (e: Exception) {
            callback.onFailure("materialVault tidak bisa menyimpan")
        }
    }
}

/**
 * A login waiting for the user's "Simpan" in SaveActivity. Kept only in this process's memory (never in an intent),
 * for at most 5 minutes.
 */
class PendingSave(val username: String, val password: String, val pkg: String, val cert: String?, val domain: String?,
                  val appLabel: String, val isNewPassword: Boolean, val at: Long = System.currentTimeMillis())

object PendingSaves {
    private val map = HashMap<String, PendingSave>()

    @Synchronized fun put(p: PendingSave): String {
        val now = System.currentTimeMillis()
        map.entries.removeAll { now - it.value.at > 5 * 60_000 }
        val token = java.util.UUID.randomUUID().toString()
        map[token] = p
        return token
    }

    @Synchronized fun take(token: String?): PendingSave? = token?.let { map.remove(it) }?.takeIf { System.currentTimeMillis() - it.at <= 5 * 60_000 }

    /** Drops every waiting login (called when the vault locks: nothing secret stays in memory after a lock). */
    @Synchronized fun clear() = map.clear()

    /** Read without removing (the save sheet may be recreated on rotation); [take] when it closes. */
    @Synchronized fun peek(token: String?): PendingSave? = token?.let { map[it] }?.takeIf { System.currentTimeMillis() - it.at <= 5 * 60_000 }
}

/** The Public Suffix List, loaded once per process from assets. */
object Psl {
    @Volatile private var psl: PublicSuffix? = null
    fun get(ctx: Context): PublicSuffix = psl ?: synchronized(this) {
        psl ?: ctx.assets.open("psl.txt").use { PublicSuffix.load(it) }.also { psl = it }
    }
}
