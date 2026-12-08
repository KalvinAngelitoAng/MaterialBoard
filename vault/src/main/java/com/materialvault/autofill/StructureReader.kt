package com.materialvault.autofill

import android.app.assist.AssistStructure
import android.content.Context
import android.content.pm.PackageManager
import android.view.View
import android.view.autofill.AutofillId
import java.security.MessageDigest

/** Converts the screen Android hands us into FNode trees for FieldParser. */
object StructureReader {
    /**
     * [readValues] copies the typed text (only for onSaveRequest; fill requests never read what is on the screen).
     */
    fun read(s: AssistStructure, readValues: Boolean = false): List<FNode> =
        (0 until s.windowNodeCount).map { node(s.getWindowNodeAt(it).rootViewNode, readValues) }

    private fun node(v: AssistStructure.ViewNode, readValues: Boolean): FNode {
        val html = v.htmlInfo
        val attrs = HashMap<String, String>()
        html?.attributes?.forEach { a -> if (a.first != null && a.second != null) attrs[a.first.lowercase()] = a.second }
        val value = if (readValues) v.autofillValue?.takeIf { it.isText }?.textValue?.toString() else null
        return FNode(
            id = v.autofillId,
            className = v.className,
            idEntry = v.idEntry,
            hint = v.hint ?: v.contentDescription?.toString(),
            autofillHints = v.autofillHints?.toList() ?: emptyList(),
            inputType = v.inputType,
            autofillType = v.autofillType,
            htmlTag = html?.tag,
            htmlAttrs = attrs,
            webDomain = v.webDomain,
            webScheme = if (android.os.Build.VERSION.SDK_INT >= 28) v.webScheme else null,
            visible = v.visibility == View.VISIBLE,
            important = v.importantForAutofill,
            focused = v.isFocused,
            value = value,
            children = (0 until v.childCount).map { node(v.getChildAt(it), readValues) })
    }

    fun ids(f: ParsedFields): Array<AutofillId> = f.fillIds.map { it as AutofillId }.toTypedArray()
}

/** SHA-256 (lower-case hex) of an app's signing certificates, including earlier keys in its rotation history. */
object AppCerts {
    fun of(ctx: Context, pkg: String): Set<String> = try {
        val pi = ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        val si = pi.signingInfo
        val sigs = when {
            si == null -> emptyArray()
            si.hasMultipleSigners() -> si.apkContentsSigners
            else -> si.signingCertificateHistory ?: si.apkContentsSigners
        }
        sigs.map { sha256(it.toByteArray()) }.toSet()
    } catch (e: PackageManager.NameNotFoundException) {
        emptySet()
    }

    /** The current signing certificate (what gets pinned when an entry is linked). */
    fun current(ctx: Context, pkg: String): String? = try {
        val si = ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
        si?.apkContentsSigners?.firstOrNull()?.let { sha256(it.toByteArray()) }
    } catch (e: PackageManager.NameNotFoundException) { null }

    fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    fun label(ctx: Context, pkg: String): String = try {
        val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
        ctx.packageManager.getApplicationLabel(ai).toString()
    } catch (e: Exception) { pkg }
}
