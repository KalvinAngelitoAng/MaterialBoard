package com.materialvault.store

import java.util.Base64

/**
 * Imports the plaintext CSV exports of other password managers. Columns are found by name, so these all work:
 *   Google Password Manager / Chrome:  name,url,username,password,note
 *   Bitwarden:   folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
 *   Firefox:     url,username,password,httpRealm,formActionOrigin,guid,timeCreated,timeLastUsed,timePasswordChanged
 *   generic:     title/name, url/website, username/login/email, password, notes
 * Android app logins: Chrome's "android://<base64 cert SHA-256>@package/" keeps its certificate (pinned at once);
 * Bitwarden's "androidapp://package" has none, so the app is confirmed and pinned on first fill.
 */
object CsvImport {
    class Result(val entries: List<Entry>, val skipped: Int, val duplicates: Int, val format: String)

    /** RFC 4180: quoted fields, "" escapes, CRLF or LF, newlines inside quotes; a UTF-8 BOM is ignored. */
    fun rows(text: String): List<List<String>> {
        val s = text.removePrefix("﻿")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val f = StringBuilder()
        var i = 0
        var quoted = false
        var any = false
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { f.append('"'); i++ } else quoted = false
                } else f.append(c)
            } else when (c) {
                '"' -> { quoted = true; any = true }
                ',' -> { row.add(f.toString()); f.setLength(0); any = true }
                '\r' -> {}
                '\n' -> { row.add(f.toString()); f.setLength(0); if (row.size > 1 || row[0].isNotEmpty()) rows.add(row); row = ArrayList(); any = false }
                else -> { f.append(c); any = true }
            }
            i++
        }
        if (any || f.isNotEmpty()) { row.add(f.toString()); rows.add(row) }
        return rows
    }

    fun parse(text: String, existing: List<Entry> = emptyList(), now: Long = System.currentTimeMillis()): Result {
        val rows = rows(text)
        if (rows.isEmpty()) return Result(emptyList(), 0, 0, "kosong")
        val head = rows[0].map { it.trim().lowercase() }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> head.indexOf(n).takeIf { it >= 0 } } ?: -1
        val cTitle = col("name", "title")
        val cUrl = col("login_uri", "url", "uri", "website", "origin")
        val cUser = col("login_username", "username", "login", "email", "user")
        val cPass = col("login_password", "password")
        val cNote = col("notes", "note", "extra", "comments")
        val cType = col("type")
        val cFolder = col("folder", "grouping")
        val cFav = col("favorite")
        if (cPass < 0) return Result(emptyList(), rows.size - 1, 0, "tidak dikenali")
        val format = when {
            "login_password" in head -> "Bitwarden"
            "httprealm" in head -> "Firefox"
            head.take(4) == listOf("name", "url", "username", "password") -> "Google / Chrome"
            else -> "CSV"
        }
        val seen = existing.map { key(it.username, it.password, it.urls.firstOrNull(), it.apps.firstOrNull()?.pkg) }.toHashSet()
        val out = ArrayList<Entry>()
        var skipped = 0; var dup = 0
        for (r in rows.drop(1)) {
            fun get(c: Int) = if (c >= 0 && c < r.size) r[c].trim() else ""
            if (cType >= 0 && get(cType).isNotEmpty() && get(cType).lowercase() != "login") { skipped++; continue }
            val password = if (cPass < r.size) r[cPass] else ""
            val username = get(cUser)
            if (password.isEmpty() && username.isEmpty()) { skipped++; continue }
            val urls = ArrayList<String>(); val apps = ArrayList<AppLink>()
            for (u in get(cUrl).split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }) {
                val app = appFrom(u)
                when {
                    app != null -> apps.add(app)
                    u.startsWith("http://", true) || u.startsWith("https://", true) || !u.contains("://") -> urls.add(u)
                }
            }
            val title = get(cTitle).ifEmpty { urls.firstOrNull()?.let { hostOnly(it) } ?: apps.firstOrNull()?.pkg ?: username }
            val k = key(username, password, urls.firstOrNull(), apps.firstOrNull()?.pkg)
            if (!seen.add(k)) { dup++; continue }
            out.add(Entry(title = title, username = username, password = password, urls = urls, apps = apps, notes = get(cNote),
                favorite = get(cFav) == "1" || get(cFav).equals("true", true),
                tags = listOfNotNull(get(cFolder).takeIf { it.isNotEmpty() }), createdAt = now, updatedAt = now))
        }
        return Result(out, skipped, dup, format)
    }

    /** android://<base64 SHA-256 of the signing cert>@com.pkg/  or  androidapp://com.pkg */
    fun appFrom(u: String): AppLink? {
        val low = u.lowercase()
        if (low.startsWith("androidapp://")) {
            val pkg = u.substring("androidapp://".length).trim('/').trim()
            return if (validPkg(pkg)) AppLink(pkg, "") else null
        }
        if (low.startsWith("android://")) {
            val rest = u.substring("android://".length).trimEnd('/')
            val at = rest.lastIndexOf('@')
            val pkg = if (at >= 0) rest.substring(at + 1) else rest
            if (!validPkg(pkg)) return null
            var cert = ""
            if (at > 0) {
                val h = rest.substring(0, at)
                val raw = try { Base64.getUrlDecoder().decode(h.replace('+', '-').replace('/', '_')) } catch (e: IllegalArgumentException) { null }
                if (raw != null && raw.size == 32) cert = raw.joinToString("") { "%02x".format(it) }
            }
            return AppLink(pkg, cert)
        }
        return null
    }

    private fun validPkg(p: String) = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$").matches(p)

    private fun hostOnly(u: String) = u.substringAfter("://").substringBefore('/').substringBefore(':').removePrefix("www.")

    private fun key(u: String, p: String, url: String?, pkg: String?) = "$u\u0000$p\u0000${url?.let(::hostOnly) ?: ""}\u0000${pkg ?: ""}"
}
