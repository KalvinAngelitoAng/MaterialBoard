package com.materialarchive.data

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Satu-satunya pintu ke archiveofourown.org.
 *
 * Aturan beban (README §15, wajib dipertahankan):
 * 1. satu permintaan dalam satu waktu ([Mutex]) dengan jeda minimal [MIN_GAP_MS];
 * 2. cache LRU [CACHE_SIZE] halaman; muat ulang hanya lewat tarik-untuk-muat-ulang, login, atau kudos;
 * 3. tidak ada percobaan ulang otomatis saat 429/5xx.
 */
class Ao3Client(context: Context) {

    private val cookies = SessionCookies(context)

    private val http = OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val gate = Mutex()
    private var lastRequestAt = 0L

    private class Page(val html: String, val finalUrl: String)

    private val cache = object : LinkedHashMap<String, Page>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Page>?): Boolean = size > CACHE_SIZE
    }

    private val _user = MutableStateFlow<String?>(null)

    /** Nama pengguna AO3 yang sedang masuk, atau null. Diperbarui dari setiap halaman penuh. */
    val user: StateFlow<String?> = _user.asStateFlow()

    val hasSession: Boolean get() = cookies.hasAny()

    // ---------- Jaringan ----------

    private class Fetched(val code: Int, val body: String, val finalUrl: String)

    private suspend fun Call.await(): Fetched = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use { r ->
                        Fetched(r.code, r.body?.string().orEmpty(), r.request.url.toString())
                    }
                }
                if (!cont.isActive) return
                result.fold(
                    onSuccess = { cont.resume(it) },
                    onFailure = { cont.resumeWithException(it as? IOException ?: IOException(it)) },
                )
            }
        })
    }

    /** Antrean tunggal + jeda minimum. Semua permintaan lewat sini. */
    private suspend fun send(request: Request): Fetched = gate.withLock {
        val wait = lastRequestAt + MIN_GAP_MS - SystemClock.elapsedRealtime()
        if (wait > 0) delay(wait)
        try {
            http.newCall(request).await()
        } catch (e: IOException) {
            throw Ao3Exception("Tidak bisa terhubung ke AO3. Periksa koneksi internet lalu coba lagi.")
        } finally {
            lastRequestAt = SystemClock.elapsedRealtime()
        }
    }

    private fun get(url: String): Request = Request.Builder()
        .url(url)
        .header("Accept-Language", "en")
        .get()
        .build()

    private fun checkStatus(f: Fetched) {
        when {
            f.code == 404 -> throw Ao3Exception("Halaman tidak ditemukan. Karya ini mungkin sudah dihapus.", 404)
            f.code == 429 || isRetryLater(f) ->
                throw Ao3Exception("AO3 sedang membatasi permintaan. Tunggu sebentar lalu coba lagi.", 429)
            f.code >= 500 ->
                throw Ao3Exception("Server AO3 sedang sibuk atau dalam perawatan (${f.code}). Coba lagi nanti.", f.code)
            f.code >= 400 && f.code != 401 && f.code != 403 && f.code != 422 ->
                throw Ao3Exception("AO3 membalas dengan kode ${f.code}. Coba lagi nanti.", f.code)
        }
    }

    private fun isRetryLater(f: Fetched) = f.body.length < 4000 && f.body.contains("Retry later", ignoreCase = true)

    private suspend fun parse(f: Fetched): Document = withContext(Dispatchers.Default) {
        Jsoup.parse(f.body, f.finalUrl)
    }

    /** Penguraian HTML (bisa berat untuk bab panjang) selalu di luar thread utama. */
    private suspend fun <T> onWorker(block: () -> T): T = withContext(Dispatchers.Default) { block() }

    private fun updateUser(doc: Document) {
        when (val state = Ao3Parser.loginState(doc)) {
            null -> Unit
            "" -> _user.value = null
            else -> _user.value = state
        }
    }

    /** Ambil halaman sebagai [Document]. Memakai cache kecuali [force]. */
    suspend fun document(url: String, force: Boolean = false): Document {
        if (!force) {
            val hit = synchronized(cache) { cache[url] }
            if (hit != null) return withContext(Dispatchers.Default) { Jsoup.parse(hit.html, hit.finalUrl) }
        }
        val f = send(get(url))
        checkStatus(f)
        if (f.code >= 400) throw Ao3Exception("AO3 menolak permintaan ini (${f.code}).", f.code)
        val doc = parse(f)
        updateUser(doc)
        synchronized(cache) { cache[url] = Page(f.body, f.finalUrl) }
        return doc
    }

    private fun uncache(url: String) = synchronized(cache) { cache.remove(url) }

    fun clearCache() = synchronized(cache) { cache.clear() }

    // ---------- URL ----------

    fun workUrl(id: Long): String = "$BASE/works/$id"

    private fun workPageUrl(id: Long) = "$BASE/works/$id?view_adult=true"

    private fun chapterUrl(workId: Long, chapterId: Long) =
        "$BASE/works/$workId/chapters/$chapterId?view_adult=true"

    private fun base(): HttpUrl = BASE.toHttpUrl()

    // ---------- Jelajah ----------

    suspend fun media(force: Boolean = false): List<Medium> {
        val doc = document("$BASE/media", force)
        val list = onWorker { Ao3Parser.media(doc) }
        if (list.isEmpty()) throw Ao3Exception("Daftar kategori AO3 kosong. Tampilan AO3 mungkin berubah.")
        return list
    }

    suspend fun fandoms(medium: String, force: Boolean = false): List<FandomLetter> {
        val url = "$BASE/media/${Uri.encode(Ao3Parser.escapeTag(medium))}/fandoms"
        val doc = document(url, force)
        return onWorker { Ao3Parser.fandoms(doc) }
    }

    suspend fun works(
        source: WorkSource,
        sort: SortOrder,
        filter: CompleteFilter,
        page: Int,
        force: Boolean = false,
    ): WorkPage {
        val url = when (source) {
            is WorkSource.Tag -> base().newBuilder()
                .addPathSegment("works")
                .addQueryParameter("commit", "Sort and Filter")
                .addQueryParameter("work_search[sort_column]", if (sort == SortOrder.Relevance) SortOrder.Updated.column else sort.column)
                .addQueryParameter("work_search[complete]", filter.value)
                .addQueryParameter("tag_id", source.id)
                .addQueryParameter("page", page.toString())
                .build()

            is WorkSource.Search -> base().newBuilder()
                .addPathSegments("works/search")
                .addQueryParameter("commit", "Search")
                .addQueryParameter("work_search[query]", source.query)
                .addQueryParameter("work_search[sort_column]", sort.column)
                .addQueryParameter("work_search[sort_direction]", "desc")
                .addQueryParameter("work_search[complete]", filter.value)
                .addQueryParameter("page", page.toString())
                .build()
        }
        val doc = document(url.toString(), force)
        return onWorker { Ao3Parser.workPage(doc) }
    }

    // ---------- Karya dan bab ----------

    /**
     * Halaman karya/bab yang pasti berisi `#chapters`. Bila AO3 tetap menampilkan peringatan konten
     * (mis. setelah redirect yang membuang parameter), ikuti tautan `view_adult=true`.
     */
    private suspend fun readableDocument(url: String, force: Boolean): Document {
        val wasLoggedIn = _user.value != null || cookies.hasAny()
        var doc = document(url, force)
        if (!Ao3Parser.hasChapters(doc)) {
            val adult = doc.selectFirst("a[href*=view_adult=true]")?.absUrl("href")
            if (!adult.isNullOrBlank()) {
                uncache(url)
                doc = document(adult, force = true)
            }
        }
        if (!Ao3Parser.hasChapters(doc)) {
            uncache(url)
            val location = doc.location()
            val flash = Ao3Parser.flashText(doc)
            val needsLogin = location.contains("/users/login") ||
                flash.contains("registered users", ignoreCase = true) ||
                flash.contains("log in", ignoreCase = true)
            if (needsLogin) {
                throw if (wasLoggedIn && _user.value == null) {
                    Ao3Exception("Sesi AO3 berakhir. Masuk lagi lewat Setelan → Akun untuk membaca karya ini.", 401)
                } else {
                    Ao3Exception("Karya ini khusus pengguna AO3. Masuk lewat Setelan → Akun untuk membacanya.", 401)
                }
            }
            val message = flash.trim().ifEmpty { "Halaman karya tidak bisa dibaca. Karya ini mungkin disembunyikan." }
            throw Ao3Exception(message)
        }
        return doc
    }

    /** Detail karya + daftar bab (dari halaman karya; `/navigate` hanya bila perlu). */
    suspend fun work(id: Long, force: Boolean = false): WorkDetail {
        val doc = readableDocument(workPageUrl(id), force)
        val detail = onWorker { Ao3Parser.work(doc, id) }
        if (detail.chapterList.isNotEmpty()) return detail
        val navDoc = document("$BASE/works/$id/navigate", force)
        val nav = onWorker { Ao3Parser.navigate(navDoc) }
        if (nav.isEmpty()) throw Ao3Exception("Daftar bab tidak bisa dibaca.")
        return detail.copy(chapterList = nav)
    }

    /**
     * Isi satu bab. Bab pertama (dan karya satu bab) diambil dari halaman karya yang biasanya
     * sudah ada di cache, jadi tidak menambah permintaan.
     */
    suspend fun chapter(
        workId: Long,
        chapterId: Long,
        isFirst: Boolean,
        isLast: Boolean,
        workTitle: String,
        force: Boolean = false,
    ): Chapter {
        val url = if (chapterId == 0L || isFirst) workPageUrl(workId) else chapterUrl(workId, chapterId)
        val doc = readableDocument(url, force)
        return onWorker { Ao3Parser.chapter(doc, workTitle, isLast) }
    }

    // ---------- Akun ----------

    suspend fun login(username: String, password: String, remember: Boolean): String {
        val page = document("$BASE/users/login", force = true)
        _user.value?.let { return it }
        val token = Ao3Parser.csrfToken(page)
            ?: throw Ao3Exception("Tidak bisa memulai login (token AO3 tidak ditemukan). Coba lagi.")
        val form = FormBody.Builder()
            .add("authenticity_token", token)
            .add("user[login]", username.trim())
            .add("user[password]", password)
            .add("user[remember_me]", if (remember) "1" else "0")
            .add("commit", "Log In")
            .build()
        val request = Request.Builder()
            .url("$BASE/users/login")
            .header("Accept-Language", "en")
            .header("Referer", "$BASE/users/login")
            .post(form)
            .build()
        val f = send(request)
        if (f.code == 429 || isRetryLater(f)) checkStatus(f)
        if (f.code >= 500) checkStatus(f)
        clearCache()
        val doc = parse(f)
        updateUser(doc)
        _user.value?.let { return it }
        throw Ao3Exception(
            Ao3Parser.errorMessage(doc) ?: "Login gagal. Periksa nama pengguna/email dan kata sandi.",
            f.code,
        )
    }

    suspend fun logout() {
        try {
            val page = document("$BASE/users/logout", force = true)
            val token = Ao3Parser.csrfToken(page)
            if (token != null && _user.value != null) {
                val form = FormBody.Builder()
                    .add("_method", "delete")
                    .add("authenticity_token", token)
                    .build()
                send(
                    Request.Builder()
                        .url("$BASE/users/logout")
                        .header("Accept-Language", "en")
                        .post(form)
                        .build(),
                )
            }
        } catch (_: Ao3Exception) {
            // Dicoba sebisanya; sesi lokal tetap dihapus.
        } finally {
            cookies.clear()
            clearCache()
            _user.value = null
        }
    }

    /** Dipanggil sekali saat aplikasi dibuka bila ada cookie tersimpan. */
    suspend fun checkSession() {
        if (!cookies.hasAny()) return
        document("$BASE/", force = true)
    }

    /** Kudos untuk karya. Mengembalikan pesan sukses; melempar [Ao3Exception] berisi pesan AO3 bila ditolak. */
    suspend fun kudos(workId: Long): String {
        val page = document(workPageUrl(workId), force = true)
        val token = Ao3Parser.csrfToken(page)
            ?: throw Ao3Exception("Token AO3 tidak ditemukan. Muat ulang halaman lalu coba lagi.")
        val form = FormBody.Builder()
            .add("authenticity_token", token)
            .add("kudo[commentable_id]", workId.toString())
            .add("kudo[commentable_type]", "Work")
            .build()
        val request = Request.Builder()
            .url("$BASE/kudos")
            .header("Accept", "text/javascript, application/javascript, application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-CSRF-Token", token)
            .header("Accept-Language", "en")
            .header("Referer", workUrl(workId))
            .post(form)
            .build()
        val f = send(request)
        if (f.code in 200..299) return "Kudos terkirim. Terima kasih!"
        if (f.code == 422) {
            val message = runCatching { JSONObject(f.body).optString("error_message") }.getOrNull()
            throw Ao3Exception(message?.takeIf { it.isNotBlank() } ?: "AO3 menolak kudos ini.", 422)
        }
        checkStatus(f)
        throw Ao3Exception("Kudos gagal dikirim (kode ${f.code}).", f.code)
    }

    companion object {
        const val BASE = "https://archiveofourown.org"
        const val MIN_GAP_MS = 350L
        const val CACHE_SIZE = 40
    }
}
