package com.materialarchive.data

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * CookieJar persisten untuk archiveofourown.org. Disimpan di SharedPreferences privat
 * `ao3_session` (kunci `cookies`, berisi string berformat Set-Cookie). Kata sandi tidak pernah disimpan.
 */
class SessionCookies(context: Context) : CookieJar {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()
    private val store = LinkedHashMap<String, Cookie>()

    init {
        val now = System.currentTimeMillis()
        val base = BASE.toHttpUrl()
        val saved = prefs.getStringSet(KEY, emptySet()).orEmpty()
        for (line in saved) {
            val cookie = Cookie.parse(base, line) ?: continue
            if (cookie.expiresAt > now) store[key(cookie)] = cookie
        }
    }

    private fun key(c: Cookie) = "${c.name}|${c.domain}|${c.path}"

    private fun isAo3(url: HttpUrl) = url.host == HOST || url.host.endsWith(".$HOST")

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isAo3(url) || cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            for (c in cookies) {
                if (c.expiresAt <= now) store.remove(key(c)) else store[key(c)] = c
            }
            persistLocked(now)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isAo3(url)) return emptyList()
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val expired = store.values.filter { it.expiresAt <= now }
            if (expired.isNotEmpty()) {
                expired.forEach { store.remove(key(it)) }
                persistLocked(now)
            }
            return store.values.filter { it.matches(url) }
        }
    }

    fun hasAny(): Boolean = synchronized(lock) { store.isNotEmpty() }

    fun clear() = synchronized(lock) {
        store.clear()
        prefs.edit().remove(KEY).apply()
    }

    private fun persistLocked(now: Long) {
        val lines = store.values.filter { it.expiresAt > now }.map { it.toString() }.toHashSet()
        prefs.edit().putStringSet(KEY, lines).apply()
    }

    private companion object {
        const val PREFS = "ao3_session"
        const val KEY = "cookies"
        const val HOST = "archiveofourown.org"
        const val BASE = "https://archiveofourown.org/"
    }
}
