package com.materialvault.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.SaveInfo
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.inline.InlinePresentationSpec
import com.materialboard.mbui.SymbolPainter
import com.materialboard.mbui.InlineUi
import com.materialboard.mbui.themeOf
import com.materialforu.design.tokens.Symbols
import com.materialvault.store.VaultPrefs
import com.materialvault.store.Entry
import com.materialvault.store.VaultStore
import com.materialvault.ui.AutofillActivity
import com.materialvault.ui.MainActivity
import java.util.concurrent.atomic.AtomicInteger

/**
 * Everything one fill request needs, re-derivable from the AssistStructure (the auth activities get the structure from
 * the system and rebuild it, so no secret or screen content travels in our own intents).
 */
class FillRequestInfo(
    val fields: ParsedFields,
    val target: Matcher.Target,
    val inlineSpecs: List<InlinePresentationSpec>,
    val maxInline: Int,
) {
    val usernameId: AutofillId? get() = fields.username?.id as AutofillId?
    val passwordId: AutofillId? get() = fields.password?.id as AutofillId?
    val ids: Array<AutofillId> get() = StructureReader.ids(fields)

    companion object {
        /** Parses a structure into a request, or null if it is not a login screen / it is our own app. */
        fun from(ctx: Context, s: AssistStructure, specs: List<InlinePresentationSpec>, max: Int): FillRequestInfo? {
            val pkg = s.activityComponent?.packageName ?: return null
            if (pkg == ctx.packageName) return null
            val fields = FieldParser.parse(StructureReader.read(s)) ?: return null
            if (fields.fillIds.isEmpty()) return null
            val target = Matcher.Target(pkg, AppCerts.of(ctx, pkg), fields.webDomain)
            return FillRequestInfo(fields, target, specs, max)
        }
    }
}

/*
 * The Dataset / FillResponse builders used here are the API 30 ones (minSdk 30). Android 13 deprecated them in favour of
 * Presentations/Field, but they keep working and behave the same; one code path for every supported version.
 */
@Suppress("DEPRECATION")
object FillBuilder {
    private val codes = AtomicInteger(1000)

    // ---------------- responses ----------------

    /**
     * Vault locked: one response-level authentication. Nothing about the vault's contents is shown, because the list of
     * sites and apps is encrypted too; after unlocking, AutofillActivity returns the real datasets.
     */
    fun locked(ctx: Context, r: FillRequestInfo): FillResponse {
        val title = "materialVault"
        val sub = "Buka untuk mengisi"
        val b = FillResponse.Builder()
        val sender = sender(ctx, AutofillActivity.MODE_UNLOCK, r, null)
        val inline = inline(ctx, r, 0, title, sub, lock = true)
        if (inline != null) b.setAuthentication(r.ids, sender, presentation(ctx, "$title · $sub"), inline)
        else b.setAuthentication(r.ids, sender, presentation(ctx, "$title · $sub"))
        save(r)?.let { b.setSaveInfo(it) }
        return b.build()
    }

    /** Vault open: one dataset per matching entry (most recent first), plus the special rows. */
    fun unlocked(ctx: Context, r: FillRequestInfo, store: VaultStore, psl: PublicSuffix): FillResponse {
        val res = Matcher.find(psl, store.doc.entries, r.target)
        val b = FillResponse.Builder()
        var i = 0
        for (e in res.matches.take(8)) b.addDataset(dataset(ctx, r, e, i++))
        for (e in res.unpinned.take(3)) b.addDataset(confirmDataset(ctx, r, e, i++))
        if (res.certMismatch.isNotEmpty()) b.addDataset(warningDataset(ctx, r, i++))
        if (res.matches.isEmpty() && res.unpinned.isEmpty()) b.addDataset(pickDataset(ctx, r, i))
        save(r)?.let { b.setSaveInfo(it) }
        b.setClientState(Bundle().apply { putString("pkg", r.target.pkg) })
        return b.build()
    }

    /** A dataset carrying the entry's values (used directly, and as the result of the confirm / pick flows). */
    fun dataset(ctx: Context, r: FillRequestInfo, e: Entry, index: Int): Dataset {
        val sub = Matcher.mask(e.username).ifEmpty { null }
        val pres = presentation(ctx, e.display + (if (sub != null) " · $sub" else ""))
        val b = Dataset.Builder(pres).setId(e.id)
        r.usernameId?.let { if (e.username.isNotEmpty()) b.setValue(it, AutofillValue.forText(e.username)) }
        r.passwordId?.let { b.setValue(it, AutofillValue.forText(e.password)) }
        if (r.usernameId != null && e.username.isEmpty() && r.passwordId == null) b.setValue(r.usernameId!!, AutofillValue.forText(""))
        inline(ctx, r, index, Matcher.chipTitle(Psl.get(ctx), e), sub)?.let { b.setInlinePresentation(it) }
        return b.build()
    }

    private fun authDataset(ctx: Context, r: FillRequestInfo, index: Int, label: String, sub: String?, mode: String, entryId: String?,
                            warn: Boolean = false): Dataset {
        val b = Dataset.Builder(presentation(ctx, label + (if (sub != null) " · $sub" else "")))
        for (id in r.ids) b.setValue(id, null)
        b.setAuthentication(sender(ctx, mode, r, entryId))
        inline(ctx, r, index, label, sub, warn = warn)?.let { b.setInlinePresentation(it) }
        return b.build()
    }

    /** Same package, no certificate pinned yet: the user confirms once, the current certificate is pinned, then it fills. */
    private fun confirmDataset(ctx: Context, r: FillRequestInfo, e: Entry, i: Int) =
        authDataset(ctx, r, i, e.display, "Konfirmasi aplikasi", AutofillActivity.MODE_CONFIRM, e.id)

    /** A saved app login exists but this app is signed with another key: explain, never fill. */
    private fun warningDataset(ctx: Context, r: FillRequestInfo, i: Int) =
        authDataset(ctx, r, i, "Aplikasi tidak dikenal", "Tidak diisi", AutofillActivity.MODE_WARN, null, warn = true)

    /** No match: choose an entry by hand. */
    private fun pickDataset(ctx: Context, r: FillRequestInfo, i: Int) =
        authDataset(ctx, r, i, "Buka materialVault", "Pilih manual", AutofillActivity.MODE_PICK, null)

    /** Offer to save after the login screen goes away (username optional, password required). */
    fun save(r: FillRequestInfo): SaveInfo? {
        val pw = r.passwordId ?: return null
        val b = SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD, arrayOf(pw))
        r.usernameId?.let { b.setOptionalIds(arrayOf(it)) }
        b.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        return b.build()
    }

    // ---------------- presentations ----------------

    /**
     * Drop-down row. android.R.layout.simple_list_item_1 is a single TextView, allowed in RemoteViews everywhere.
     * Its colours must be set explicitly: otherwise the text takes the phone's dark-mode colour while the drop-down
     * background stays light on some phones (Samsung), and the row looks empty. We paint it in materialVault's theme.
     */
    fun presentation(ctx: Context, text: String): RemoteViews {
        val t = themeOf(VaultPrefs(ctx))
        val pad = (16 * ctx.resources.displayMetrics.density).toInt()
        return RemoteViews(ctx.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, text)
            setTextColor(android.R.id.text1, t.onSurface)
            setInt(android.R.id.text1, "setBackgroundColor", t.surfaceContainer)
            setViewPadding(android.R.id.text1, pad, 0, pad, 0)
        }
    }

    /** A keyboard chip, if the keyboard asked for inline suggestions and speaks the v1 format. */
    private fun inline(ctx: Context, r: FillRequestInfo, index: Int, title: String, sub: String?, lock: Boolean = false, warn: Boolean = false): InlinePresentation? {
        if (r.inlineSpecs.isEmpty() || index >= r.maxInline) return null
        val spec = r.inlineSpecs[minOf(index, r.inlineSpecs.size - 1)]
        if (!InlineUi.supportsV1(spec.style)) return null
        val attribution = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val icon = icon(ctx, if (warn) 2 else if (lock) 1 else 0)
        val slice = InlineUi.content(title, sub, icon, attribution, description = "materialVault: $title")
        return InlinePresentation(slice, spec, false)
    }

    private val iconCache = HashMap<Int, Icon>()

    /** Key / lock / warning glyph from the shared icon set, drawn once into a bitmap (tinted by the keyboard's style). */
    private fun icon(ctx: Context, kind: Int): Icon = synchronized(iconCache) {
        iconCache.getOrPut(kind) {
            val px = (24 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(24)
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
            val sym = when (kind) { 1 -> Symbols.Lock; 2 -> Symbols.Warning; else -> Symbols.Key }
            SymbolPainter.draw(c, sym, 0f, 0f, px.toFloat(), p)
            Icon.createWithBitmap(bmp)
        }
    }

    // ---------------- intents ----------------

    /** The system adds EXTRA_ASSIST_STRUCTURE to this intent, so it must be mutable. Only ids and a mode travel in it. */
    private fun sender(ctx: Context, mode: String, r: FillRequestInfo, entryId: String?): IntentSender {
        val i = Intent(ctx, AutofillActivity::class.java)
            .putExtra(AutofillActivity.EXTRA_MODE, mode)
            .putExtra(AutofillActivity.EXTRA_ENTRY, entryId)
            .putExtra(AutofillActivity.EXTRA_MAX_INLINE, r.maxInline)
            .putParcelableArrayListExtra(AutofillActivity.EXTRA_SPECS, ArrayList(r.inlineSpecs))
        return PendingIntent.getActivity(ctx, codes.incrementAndGet(), i,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_CANCEL_CURRENT).intentSender
    }
}
