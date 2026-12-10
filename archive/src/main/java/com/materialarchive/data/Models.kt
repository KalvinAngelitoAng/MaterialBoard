package com.materialarchive.data

/** Semua error jaringan/parsing yang ditampilkan ke pengguna. Pesan selalu berbahasa Indonesia. */
class Ao3Exception(message: String, val code: Int = 0) : Exception(message)

enum class Rating(val label: String, val short: String) {
    General("General Audiences", "G"),
    Teen("Teen And Up Audiences", "T"),
    Mature("Mature", "M"),
    Explicit("Explicit", "E"),
    NotRated("Not Rated", "?");

    companion object {
        /** Dari kelas CSS di `ul.required-tags span.rating`. */
        fun fromCss(classes: String): Rating = when {
            "rating-general-audience" in classes -> General
            "rating-teen" in classes -> Teen
            "rating-mature" in classes -> Mature
            "rating-explicit" in classes -> Explicit
            else -> NotRated
        }

        /** Dari teks tag rating ("Teen And Up Audiences", "Explicit", …) atau nama enum yang disimpan. */
        fun fromText(text: String?): Rating {
            val t = text?.trim()?.lowercase() ?: return NotRated
            return when {
                t.startsWith("general") -> General
                t.startsWith("teen") -> Teen
                t.startsWith("mature") -> Mature
                t.startsWith("explicit") -> Explicit
                else -> NotRated
            }
        }
    }
}

/** Satu tag yang bisa diketuk. [id] = parameter tag AO3 (sudah di-unescape persen), kosong jika tidak ada tautan. */
data class TagLink(val name: String, val id: String)

data class WorkBlurb(
    val id: Long,
    val title: String,
    val author: String,
    val fandoms: List<String>,
    val rating: Rating,
    val hasWarnings: Boolean,
    val complete: Boolean,
    val date: String,
    val warnings: List<String>,
    val tags: List<String>,
    val summary: String,
    val language: String,
    val words: String,
    val chapters: String,
    val kudos: String,
    val hits: String,
    val comments: String,
    val bookmarks: String,
)

data class WorkPage(
    val works: List<WorkBlurb>,
    val total: Int?,
    val hasNext: Boolean,
)

data class Fandom(val name: String, val tagId: String, val count: Int)

data class Medium(val name: String, val topFandoms: List<Fandom>)

data class FandomLetter(val letter: String, val fandoms: List<Fandom>)

data class ChapterRef(
    /** ID bab AO3; 0 berarti "pakai halaman karya" (karya satu bab). */
    val id: Long,
    val title: String,
    val date: String,
)

data class WorkDetail(
    val id: Long,
    val title: String,
    val author: String,
    val summary: List<Block>,
    val rating: Rating,
    val ratingText: String,
    val warnings: List<TagLink>,
    val categories: List<TagLink>,
    val fandoms: List<TagLink>,
    val relationships: List<TagLink>,
    val characters: List<TagLink>,
    val freeforms: List<TagLink>,
    val language: String,
    val series: List<String>,
    val published: String,
    val statusLabel: String,
    val statusDate: String,
    val words: String,
    val chapters: String,
    val kudos: String,
    val hits: String,
    val bookmarks: String,
    val comments: String,
    val complete: Boolean,
    val chapterList: List<ChapterRef>,
) {
    val hasWarnings: Boolean
        get() = warnings.any { !it.name.equals("No Archive Warnings Apply", ignoreCase = true) }
}

data class Chapter(
    val title: String,
    val summary: List<Block>,
    val notes: List<Block>,
    val endNotes: List<Block>,
    val body: List<Block>,
)

enum class SortOrder(val column: String, val label: String) {
    Relevance("_score", "Relevan"),
    Updated("revised_at", "Terbaru"),
    Kudos("kudos_count", "Kudos"),
    Hits("hits", "Hits"),
    Bookmarks("bookmarks_count", "Bookmark"),
}

enum class CompleteFilter(val value: String, val label: String) {
    All("", "Semua"),
    Complete("T", "Selesai"),
    Ongoing("F", "Berlanjut"),
}

sealed interface WorkSource {
    data class Tag(val name: String, val id: String) : WorkSource
    data class Search(val query: String) : WorkSource
}

/** Pesan yang aman ditampilkan ke pengguna (tidak pernah `e.toString()`). */
fun Throwable.userMessage(): String =
    (this as? Ao3Exception)?.message
        ?: "Terjadi kesalahan saat membaca halaman AO3. Coba lagi; bila terus terjadi, tampilan AO3 mungkin berubah."
