package com.materialvault.autofill

import java.io.InputStream
import java.net.IDN

/**
 * Public Suffix List lookups (https://publicsuffix.org/list/, algorithm as specified there): normal rules, wildcard
 * rules (*.ck) and exceptions (!www.ck). The list is assets/psl.txt, built by tools/vault/build_autofill_data.py.
 */
class PublicSuffix(rules: Sequence<String>) {
    private val exact = HashSet<String>()
    private val exceptions = HashSet<String>()

    init {
        for (raw in rules) {
            val r = raw.trim()
            if (r.isEmpty() || r.startsWith("//")) continue
            if (r.startsWith("!")) exceptions.add(r.substring(1)) else exact.add(r)
        }
    }

    val size get() = exact.size + exceptions.size

    /** Number of labels of [host]'s public suffix (at least 1: the implicit "*" rule). [host] must be normalised. */
    fun suffixLabels(host: String): Int {
        val labels = host.split('.')
        val n = labels.size
        var best = 1
        for (i in 0 until n) {
            val cand = labels.subList(i, n).joinToString(".")
            if (cand in exceptions) return n - i - 1           // an exception wins over every other rule
            if (cand in exact) best = maxOf(best, n - i)
            if (i + 1 < n) {
                val wild = "*." + labels.subList(i + 1, n).joinToString(".")
                if (wild in exact) best = maxOf(best, n - i)
            }
        }
        return best
    }

    /**
     * eTLD+1 ("registrable domain"): login.bank.co.id -> bank.co.id, alice.github.io -> alice.github.io.
     * Null for IP addresses, a bare public suffix, or anything that is not a hostname.
     */
    fun registrable(hostIn: String): String? {
        val host = normalizeHost(hostIn) ?: return null
        if (isIp(host)) return null
        val labels = host.split('.')
        val ps = suffixLabels(host)
        if (labels.size <= ps) return null
        return labels.subList(labels.size - ps - 1, labels.size).joinToString(".")
    }

    companion object {
        fun load(input: InputStream): PublicSuffix = input.bufferedReader().useLines { PublicSuffix(it.toList().asSequence()) }

        /** Lower case, ASCII (punycode), no trailing dot, no port/brackets; null if it cannot be a hostname. */
        fun normalizeHost(h: String): String? {
            var s = h.trim().trimEnd('.').lowercase()
            if (s.isEmpty() || s.length > 253) return null
            if (s.startsWith("[") && s.endsWith("]")) return s.substring(1, s.length - 1)      // IPv6 literal
            s = try { IDN.toASCII(s, IDN.ALLOW_UNASSIGNED).lowercase() } catch (e: Exception) { return null }
            if (s.isEmpty() || s.split('.').any { it.isEmpty() || it.length > 63 }) return null
            if (!s.all { it.isLetterOrDigit() || it == '-' || it == '.' || it == '_' }) return null
            return s
        }

        fun isIp(h: String): Boolean {
            if (h.contains(':')) return true                                         // IPv6
            val p = h.split('.')
            return p.size == 4 && p.all { it.isNotEmpty() && it.length <= 3 && it.all(Char::isDigit) && it.toInt() <= 255 }
        }
    }
}
