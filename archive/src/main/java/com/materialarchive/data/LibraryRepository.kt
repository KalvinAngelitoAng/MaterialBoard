package com.materialarchive.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedWork(
    val id: Long,
    val title: String,
    val author: String,
    val fandom: String,
    val rating: Rating,
    val chapters: String,
    val words: String,
    val savedAt: Long,
)

data class HistoryEntry(
    val workId: Long,
    val title: String,
    val author: String,
    val fandom: String,
    val rating: Rating,
    val chapterIndex: Int,
    val chapterCount: Int,
    val chapterTitle: String,
    /** Indeks paragraf isi bab (`chapter.body`), bukan indeks baris LazyColumn. */
    val itemIndex: Int,
    val itemOffset: Int,
    /** Posisi di dalam bab, 0–1. */
    val fraction: Float,
    val updatedAt: Long,
) {
    /** Progres seluruh karya, 0–1. */
    val workProgress: Float
        get() = if (chapterCount <= 0) 0f
        else ((chapterIndex + fraction.coerceIn(0f, 1f)) / chapterCount).coerceIn(0f, 1f)
}

data class LibraryState(
    val saved: List<SavedWork> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
)

/** Riwayat baca dan karya tersimpan, di `filesDir/library.json`. Semua data hanya di ponsel. */
class LibraryRepository(context: Context, private val scope: CoroutineScope) {

    private val file = File(context.filesDir, "library.json")
    private val tmp = File(context.filesDir, "library.json.tmp")
    private val writeLock = Mutex()
    private val loaded = CompletableDeferred<Unit>()

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val initial = runCatching { if (file.exists()) decode(file.readText()) else LibraryState() }
                .getOrElse { LibraryState() }
            _state.value = initial
            loaded.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    fun progressFor(workId: Long): HistoryEntry? = _state.value.history.firstOrNull { it.workId == workId }

    fun isSaved(workId: Long): Boolean = _state.value.saved.any { it.id == workId }

    fun toggleSaved(work: SavedWork) = update { s ->
        if (s.saved.any { it.id == work.id }) s.copy(saved = s.saved.filterNot { it.id == work.id })
        else s.copy(saved = listOf(work) + s.saved)
    }

    fun removeSaved(workId: Long) = update { s -> s.copy(saved = s.saved.filterNot { it.id == workId }) }

    fun saveProgress(entry: HistoryEntry) = update { s ->
        s.copy(history = (listOf(entry) + s.history.filterNot { it.workId == entry.workId }).take(MAX_HISTORY))
    }

    fun removeHistory(workId: Long) = update { s -> s.copy(history = s.history.filterNot { it.workId == workId }) }

    fun clearHistory() = update { s -> s.copy(history = emptyList()) }

    /** Perubahan diterapkan sesudah data awal dimuat, lalu ditulis secara atomik dan berurutan. */
    private fun update(transform: (LibraryState) -> LibraryState) {
        scope.launch(Dispatchers.IO) {
            loaded.await()
            writeLock.withLock {
                val next = transform(_state.value)
                _state.value = next
                runCatching {
                    tmp.writeText(encode(next))
                    if (!tmp.renameTo(file)) {
                        file.delete()
                        tmp.renameTo(file)
                    }
                }
            }
        }
    }

    private fun encode(s: LibraryState): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("saved", JSONArray().apply {
            s.saved.forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id)
                    put("title", w.title)
                    put("author", w.author)
                    put("fandom", w.fandom)
                    put("rating", w.rating.name)
                    put("chapters", w.chapters)
                    put("words", w.words)
                    put("savedAt", w.savedAt)
                })
            }
        })
        root.put("history", JSONArray().apply {
            s.history.forEach { h ->
                put(JSONObject().apply {
                    put("workId", h.workId)
                    put("title", h.title)
                    put("author", h.author)
                    put("fandom", h.fandom)
                    put("rating", h.rating.name)
                    put("chapterIndex", h.chapterIndex)
                    put("chapterCount", h.chapterCount)
                    put("chapterTitle", h.chapterTitle)
                    put("itemIndex", h.itemIndex)
                    put("itemOffset", h.itemOffset)
                    put("fraction", if (h.fraction.isFinite()) h.fraction.coerceIn(0f, 1f).toDouble() else 0.0)
                    put("updatedAt", h.updatedAt)
                })
            }
        })
        return root.toString()
    }

    private fun rating(value: String): Rating =
        Rating.entries.firstOrNull { it.name == value } ?: Rating.fromText(value)

    private fun decode(text: String): LibraryState {
        val root = JSONObject(text)
        val saved = root.optJSONArray("saved")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SavedWork(
                    id = o.optLong("id"),
                    title = o.optString("title"),
                    author = o.optString("author"),
                    fandom = o.optString("fandom"),
                    rating = rating(o.optString("rating")),
                    chapters = o.optString("chapters"),
                    words = o.optString("words"),
                    savedAt = o.optLong("savedAt"),
                ).takeIf { it.id > 0 }
            }
        }.orEmpty()
        val history = root.optJSONArray("history")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                HistoryEntry(
                    workId = o.optLong("workId"),
                    title = o.optString("title"),
                    author = o.optString("author"),
                    fandom = o.optString("fandom"),
                    rating = rating(o.optString("rating")),
                    chapterIndex = o.optInt("chapterIndex"),
                    chapterCount = o.optInt("chapterCount", 1),
                    chapterTitle = o.optString("chapterTitle"),
                    itemIndex = o.optInt("itemIndex"),
                    itemOffset = o.optInt("itemOffset"),
                    fraction = o.optDouble("fraction", 0.0).toFloat(),
                    updatedAt = o.optLong("updatedAt"),
                ).takeIf { it.workId > 0 }
            }
        }.orEmpty()
        return LibraryState(
            saved = saved.distinctBy { it.id },
            history = history.sortedByDescending { it.updatedAt }.distinctBy { it.workId }.take(MAX_HISTORY),
        )
    }

    private companion object {
        const val MAX_HISTORY = 200
    }
}
