package com.materialvault.autofill

import com.materialvault.store.AppLink
import com.materialvault.store.Entry

/**
 * Which entries may be offered to which target. Strict on purpose:
 *  - apps: same package AND a signing certificate recorded for the entry (an app with a borrowed package name but a
 *    different key is refused and reported, never filled),
 *  - websites: same eTLD+1, exact. Nothing "similar": bank-login.example never matches bank.example,
 *  - a webDomain is only believed when it comes from a trusted browser (any app can put any webDomain in its views).
 */
object Matcher {

    class Target(val pkg: String, val certs: Set<String>, val webDomain: String?) {
        val browser: Browser? get() = trustedBrowser(pkg, certs)
        /** The domain we act on: only from a trusted browser. */
        val trustedDomain: String? get() = if (browser != null) webDomain?.let { PublicSuffix.normalizeHost(it) } else null
        val label: String get() = trustedDomain ?: pkg
    }

    class Result(
        /** Safe to fill. */
        val matches: List<Entry>,
        /** Same package, no certificate recorded yet (e.g. imported from CSV): fill only after the user confirms and the cert is pinned. */
        val unpinned: List<Entry>,
        /** Same package, different certificate: a look-alike app. Never filled. */
        val certMismatch: List<Entry>,
        /** The page claimed a webDomain but the app is not a trusted browser, so the domain was ignored. */
        val domainIgnored: Boolean,
    )

    fun trustedBrowser(pkg: String, certs: Set<String>): Browser? =
        BrowserList.ALL.firstOrNull { it.pkg == pkg && it.certs.any { c -> c in certs } }

    /** Host part of what the user typed or a CSV holds: "https://Login.Bank.co.id:443/x" -> "login.bank.co.id". */
    fun hostOf(url: String): String? {
        var s = url.trim()
        if (s.isEmpty()) return null
        val scheme = s.indexOf("://")
        if (scheme >= 0) {
            val sch = s.substring(0, scheme).lowercase()
            if (sch != "http" && sch != "https") return null        // android://, androidapp://, ftp: not websites
            s = s.substring(scheme + 3)
        } else if (s.contains(':') && !s.substringAfter(':').substringBefore('/').let { it.isNotEmpty() && it.all(Char::isDigit) }) {
            return null                                             // "javascript:…", "mailto:…": a scheme, not host:port
        }
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        if (s.startsWith("[")) s = s.substringBefore(']') + "]"
        else if (s.count { it == ':' } == 1) s = s.substringBefore(':')
        return PublicSuffix.normalizeHost(s)
    }

    /** Two hosts are the same site when their eTLD+1 is identical (IPs and single-label hosts: identical host). */
    fun sameSite(psl: PublicSuffix, a: String, b: String): Boolean {
        val ha = PublicSuffix.normalizeHost(a) ?: return false
        val hb = PublicSuffix.normalizeHost(b) ?: return false
        if (PublicSuffix.isIp(ha) || PublicSuffix.isIp(hb)) return ha == hb
        val ra = psl.registrable(ha); val rb = psl.registrable(hb)
        if (ra == null || rb == null) return ha == hb && !ha.contains('.')     // e.g. "localhost", never a bare suffix
        return ra == rb
    }

    fun find(psl: PublicSuffix, entries: List<Entry>, t: Target): Result {
        val domain = t.trustedDomain
        if (domain != null) {
            val m = entries.filter { e -> e.urls.any { u -> hostOf(u)?.let { sameSite(psl, it, domain) } == true } }
            // the exact host first (sion.x.ac.id on sion.x.ac.id), then the rest of the same site
            fun exact(e: Entry) = e.urls.any { u -> hostOf(u)?.removePrefix("www.") == domain.removePrefix("www.") }
            val ranked = m.sortedWith(compareByDescending<Entry> { exact(it) }.thenByDescending { it.lastUsedAt }.thenBy { it.display.lowercase() })
            return Result(ranked, emptyList(), emptyList(), false)
        }
        val matches = ArrayList<Entry>(); val unpinned = ArrayList<Entry>(); val bad = ArrayList<Entry>()
        for (e in entries) {
            val links = e.apps.filter { it.pkg == t.pkg }
            if (links.isEmpty()) continue
            when {
                links.any { it.certSha256.isNotEmpty() && it.certSha256 in t.certs } -> matches.add(e)
                links.all { it.certSha256.isEmpty() } -> unpinned.add(e)
                else -> bad.add(e)
            }
        }
        return Result(order(matches), order(unpinned), bad, t.webDomain != null && t.browser == null)
    }

    /** Most recently used first, then by name. */
    private fun order(l: List<Entry>) = l.sortedWith(compareByDescending<Entry> { it.lastUsedAt }.thenBy { it.display.lowercase() })

    /** Adds (or pins) an app link on an entry. */
    fun link(e: Entry, pkg: String, cert: String): Entry {
        val others = e.apps.filter { it.pkg != pkg }
        return e.copy(apps = others + AppLink(pkg, cert.lowercase()))
    }

    /** Adds a site to an entry (as a bare host) if it is not already covered. */
    fun linkSite(psl: PublicSuffix, e: Entry, domain: String): Entry {
        if (e.urls.any { u -> hostOf(u)?.let { sameSite(psl, it, domain) } == true }) return e
        return e.copy(urls = e.urls + domain)
    }

    /**
     * A short name for a keyboard chip (they are at most ~240 dp wide): a title that is just a hostname shrinks to the
     * part before the site name ("elearning.stikom-bali.ac.id" -> "elearning", "www.tokopedia.com" -> "tokopedia").
     */
    fun chipTitle(psl: PublicSuffix, e: Entry): String {
        val d = e.display
        if (d.contains(' ') || !d.contains('.')) return d
        val host = hostOf(d) ?: return d
        val site = psl.registrable(host) ?: return d
        val sub = host.removeSuffix(site).trimEnd('.').removePrefix("www").trimStart('.')
        return if (sub.isNotEmpty()) sub else site.substringBefore('.')
    }

    /** "u***i" style for showing a username on a locked or untrusted surface. */
    fun mask(s: String): String = when {
        s.isEmpty() -> ""
        s.contains('@') -> { val (u, d) = s.split('@', limit = 2); (u.take(1) + "•••" + "@" + d) }
        s.length <= 3 -> s.take(1) + "••"
        else -> s.take(2) + "•••" + s.takeLast(1)
    }
}
