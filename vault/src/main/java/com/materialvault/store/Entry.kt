package com.materialvault.store

import java.util.UUID

/** An Android app allowed to receive an entry: package name plus the SHA-256 of its signing certificate (lower-case hex). */
data class AppLink(val pkg: String, val certSha256: String) {
    fun toJson(): Map<String, Any?> = linkedMapOf("package" to pkg, "certSha256" to certSha256)
    companion object {
        fun from(m: Map<String, Any?>) = AppLink(m.str("package"), m.str("certSha256").lowercase())
    }
}

data class PastPassword(val password: String, val changedAt: Long) {
    fun toJson(): Map<String, Any?> = linkedMapOf("password" to password, "changedAt" to changedAt)
    companion object {
        fun from(m: Map<String, Any?>) = PastPassword(m.str("password"), m.long("changedAt"))
    }
}

/** One credential. Immutable: edits make a copy, so a half-applied change can never be saved. */
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val username: String = "",
    val password: String = "",
    val urls: List<String> = emptyList(),
    val apps: List<AppLink> = emptyList(),
    val notes: String = "",
    val history: List<PastPassword> = emptyList(),
    val favorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val lastUsedAt: Long = 0,
    val totp: String? = null,                // reserved for v2, always null in v1
) {
    /** The name shown in lists: title, else the first site or app, else the username. */
    val display: String get() = title.ifBlank { urls.firstOrNull() ?: apps.firstOrNull()?.pkg ?: username.ifBlank { "Tanpa judul" } }

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "id" to id, "title" to title, "username" to username, "password" to password,
        "urls" to urls, "apps" to apps.map { it.toJson() }, "notes" to notes,
        "history" to history.map { it.toJson() }, "favorite" to favorite, "tags" to tags,
        "createdAt" to createdAt, "updatedAt" to updatedAt, "lastUsedAt" to lastUsedAt, "totp" to totp)

    /** A copy with a new password; the old one goes to the front of [history] (at most [HISTORY_MAX] kept). */
    fun withPassword(newPassword: String, now: Long): Entry {
        if (newPassword == password) return this
        val h = if (password.isEmpty()) history else (listOf(PastPassword(password, now)) + history).take(HISTORY_MAX)
        return copy(password = newPassword, history = h, updatedAt = now)
    }

    companion object {
        const val HISTORY_MAX = 5

        fun from(m: Map<String, Any?>) = Entry(
            id = m.str("id").ifEmpty { UUID.randomUUID().toString() },
            title = m.str("title"), username = m.str("username"), password = m.str("password"),
            urls = m.strings("urls"),
            apps = m.list("apps").mapNotNull { @Suppress("UNCHECKED_CAST") (it as? Map<String, Any?>)?.let(AppLink::from) },
            notes = m.str("notes"),
            history = m.list("history").mapNotNull { @Suppress("UNCHECKED_CAST") (it as? Map<String, Any?>)?.let(PastPassword::from) }.take(HISTORY_MAX),
            favorite = m.bool("favorite"), tags = m.strings("tags"),
            createdAt = m.long("createdAt"), updatedAt = m.long("updatedAt"), lastUsedAt = m.long("lastUsedAt"),
            totp = m.strOrNull("totp"))
    }
}

/** Settings that live inside the encrypted body (everything that may reveal habits, plus generator defaults). */
data class VaultSettings(
    val genLength: Int = 20,
    val genLower: Boolean = true,
    val genUpper: Boolean = true,
    val genDigits: Boolean = true,
    val genSymbols: Boolean = true,
    val genWords: Int = 5,
    val genPassphrase: Boolean = false,
    val lastExportAt: Long = 0,
) {
    fun toJson(): Map<String, Any?> = linkedMapOf(
        "genLength" to genLength, "genLower" to genLower, "genUpper" to genUpper, "genDigits" to genDigits,
        "genSymbols" to genSymbols, "genWords" to genWords, "genPassphrase" to genPassphrase, "lastExportAt" to lastExportAt)

    companion object {
        fun from(m: Map<String, Any?>?) = if (m == null) VaultSettings() else VaultSettings(
            genLength = m.int("genLength", 20).coerceIn(8, 64), genLower = m.bool("genLower", true), genUpper = m.bool("genUpper", true),
            genDigits = m.bool("genDigits", true), genSymbols = m.bool("genSymbols", true), genWords = m.int("genWords", 5).coerceIn(4, 8),
            genPassphrase = m.bool("genPassphrase"), lastExportAt = m.long("lastExportAt"))
    }
}

/**
 * The decrypted vault body. Lives in memory only while the vault is open. All changes go through these methods so the
 * rules (unique ids, history, timestamps) hold everywhere.
 */
class VaultDoc(entries: List<Entry> = emptyList(), var settings: VaultSettings = VaultSettings()) {
    private val list = ArrayList(entries)
    val entries: List<Entry> get() = list

    fun get(id: String): Entry? = list.firstOrNull { it.id == id }

    /** Adds or replaces (by id). Sets createdAt on new entries and updatedAt on every change. */
    fun put(e: Entry, now: Long): Entry {
        val i = list.indexOfFirst { it.id == e.id }
        val fixed = if (i < 0) e.copy(createdAt = if (e.createdAt == 0L) now else e.createdAt, updatedAt = now)
                    else e.copy(createdAt = list[i].createdAt, updatedAt = now)
        if (i < 0) list.add(fixed) else list[i] = fixed
        return fixed
    }

    /** Permanent: there is no trash on purpose (plan: no secret left behind unnoticed). */
    fun delete(id: String): Boolean = list.removeAll { it.id == id }

    fun markUsed(id: String, now: Long) {
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) list[i] = list[i].copy(lastUsedAt = now)
    }

    /** Case-insensitive search over title, username, sites, apps, tags and notes. Empty query = everything. */
    fun search(q: String): List<Entry> {
        val t = q.trim().lowercase()
        if (t.isEmpty()) return sorted(list)
        return sorted(list.filter { e ->
            e.title.lowercase().contains(t) || e.username.lowercase().contains(t) || e.notes.lowercase().contains(t) ||
                e.urls.any { it.lowercase().contains(t) } || e.apps.any { it.pkg.lowercase().contains(t) } ||
                e.tags.any { it.lowercase().contains(t) }
        })
    }

    fun favorites() = sorted(list.filter { it.favorite })
    fun recent(n: Int = 8) = list.filter { it.lastUsedAt > 0 }.sortedByDescending { it.lastUsedAt }.take(n)
    fun tags(): List<String> = list.flatMap { it.tags }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
    fun withTag(tag: String) = sorted(list.filter { e -> e.tags.any { it.equals(tag, ignoreCase = true) } })

    /**
     * Import: entries with the same id keep whichever was updated last; new ids are added.
     * Returns (added, updated).
     */
    fun merge(other: List<Entry>): Pair<Int, Int> {
        var added = 0; var updated = 0
        for (e in other) {
            val i = list.indexOfFirst { it.id == e.id }
            if (i < 0) { list.add(e); added++ }
            else if (e.updatedAt > list[i].updatedAt) { list[i] = e; updated++ }
        }
        return added to updated
    }

    fun replaceAll(other: List<Entry>) { list.clear(); list.addAll(other) }

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to SCHEMA_VERSION, "entries" to list.map { it.toJson() }, "settings" to settings.toJson())

    companion object {
        const val SCHEMA_VERSION = 1

        fun sorted(l: List<Entry>) = l.sortedWith(compareBy<Entry>({ it.display.lowercase() }, { it.username.lowercase() }))

        fun fromJson(text: String): VaultDoc {
            @Suppress("UNCHECKED_CAST")
            val root = Json.parse(text) as? Map<String, Any?> ?: throw Json.ParseException("body is not an object")
            val v = root.int("schemaVersion", 1)
            if (v > SCHEMA_VERSION) throw Json.ParseException("vault from a newer app version (schema $v)")
            val entries = root.list("entries").mapNotNull { @Suppress("UNCHECKED_CAST") (it as? Map<String, Any?>)?.let(Entry::from) }
            // a duplicated id (damaged or hand-edited file) must not make two entries share an autofill dataset id
            val seen = HashSet<String>()
            val unique = entries.map { if (seen.add(it.id)) it else it.copy(id = UUID.randomUUID().toString()).also { c -> seen.add(c.id) } }
            return VaultDoc(unique, VaultSettings.from(root.obj("settings")))
        }
    }
}
