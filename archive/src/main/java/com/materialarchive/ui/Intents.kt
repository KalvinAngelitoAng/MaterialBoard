package com.materialarchive.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast

/**
 * Buka [url] di browser, bukan di aplikasi ini (yang juga menangani tautan AO3).
 * Browser bawaan dicari dengan intent percobaan ke domain lain.
 */
fun openInBrowser(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/"))
        .addCategory(Intent.CATEGORY_BROWSABLE)
    @Suppress("DEPRECATION")
    val browser = context.packageManager
        .resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName
    if (browser != null && browser != "android" && browser != context.packageName) {
        intent.setPackage(browser)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        intent.setPackage(null)
        try {
            context.startActivity(Intent.createChooser(intent, "Buka dengan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Tidak ada browser yang bisa membuka tautan ini.", Toast.LENGTH_SHORT).show()
        }
    }
}

fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(send, "Bagikan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Tidak ada aplikasi untuk berbagi.", Toast.LENGTH_SHORT).show()
    }
}

/** ID karya dari tautan AO3 (`/works/123`, `/collections/x/works/123`, juga di dalam teks yang dibagikan). */
fun workIdFromText(text: String?): Long? {
    if (text.isNullOrBlank()) return null
    val m = Regex("""archiveofourown\.org/(?:collections/[^/\s]+/)?works/(\d+)""", RegexOption.IGNORE_CASE).find(text)
    return m?.groupValues?.get(1)?.toLongOrNull()
}
