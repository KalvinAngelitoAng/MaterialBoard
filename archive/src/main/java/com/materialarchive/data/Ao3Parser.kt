package com.materialarchive.data

import android.net.Uri
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Semua selector HTML AO3 ada di sini. Diambil dari template otwcode/otwarchive:
 * works/_work_blurb, works/_work_module, works/_meta, works/_preface, works/show,
 * chapters/_chapter, works/navigate, works/_work_header_navigation, media/index,
 * fandoms/index, users/sessions/_greeting, layouts/application.
 *
 * Kalau AO3 mengubah tampilan, cukup file ini (dan tabel §7 README) yang diperbarui.
 */
object Ao3Parser {

    private val WORK_ID = Regex("""/works/(\d+)""")
    private val CHAPTER_ID = Regex("""/chapters/(\d+)""")
    private val COUNT = Regex("""\((\d[\d,]*)\)""")
    private val USER = Regex("""/users/([^/?#]+)""")

    // ---------- Utilitas tag ----------

    /** Sama dengan Tag.to_param di AO3. */
    fun escapeTag(name: String): String = name
        .replace("/", "*s*")
        .replace("&", "*a*")
        .replace(".", "*d*")
        .replace("?", "*q*")
        .replace("#", "*h*")

    /** Kebalikan [escapeTag] (Tag.from_param) — untuk menampilkan nama dari ID. */
    fun unescapeTag(param: String): String = param
        .replace("*s*", "/")
        .replace("*a*", "&")
        .replace("*d*", ".")
        .replace("*q*", "?")
        .replace("*h*", "#")

    /**
     * `/tags/Foo%20*a*%20Bar/works` → `Foo *a* Bar`.
     * Memakai [Uri.decode] (bukan URLDecoder) supaya `+` tidak berubah menjadi spasi.
     */
    fun tagIdFromHref(href: String): String {
        val i = href.indexOf("/tags/")
        if (i < 0) return ""
        val rest = href.substring(i + 6)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val segment = if (end < 0) rest else rest.substring(0, end)
        return Uri.decode(segment)
    }

    private fun tagLinks(root: Element?, selector: String): List<TagLink> =
        root?.select(selector).orEmpty().map { a ->
            TagLink(a.text().trim(), tagIdFromHref(a.attr("href")))
        }.filter { it.name.isNotEmpty() }

    private fun count(text: String): Int = COUNT.findAll(text).lastOrNull()
        ?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: 0

    // ---------- Status login ----------

    /** null = halaman tidak menunjukkan status (mis. bukan halaman penuh). "" = keluar. */
    fun loginState(doc: Document): String? {
        val body = doc.body()
        return when {
            body.hasClass("logged-in") -> {
                val href = doc.select("#greeting a[href^=/users/]").firstOrNull()?.attr("href").orEmpty()
                USER.find(href)?.groupValues?.get(1)?.let { Uri.decode(it) }
                    ?: doc.selectFirst("#greeting a")?.text()?.removePrefix("Hi, ")?.removeSuffix("!")?.trim()
                    ?: "?"
            }
            body.hasClass("logged-out") -> ""
            else -> null
        }
    }

    // ---------- Daftar karya ----------

    fun workPage(doc: Document): WorkPage {
        val works = doc.select("li.work.blurb, li.blurb[id^=work_]").mapNotNull { blurb(it) }
        val hasNext = doc.selectFirst("ol.pagination li.next a") != null
        return WorkPage(works, total(doc), hasNext)
    }

    private fun total(doc: Document): Int? {
        val patterns = listOf(
            Regex("""of\s+([\d,]+)\s+Work""", RegexOption.IGNORE_CASE),
            Regex("""^\s*([\d,]+)\s+Work""", RegexOption.IGNORE_CASE),
            Regex("""([\d,]+)\s+Found""", RegexOption.IGNORE_CASE),
        )
        for (h in doc.select("#main h2.heading, #main h3.heading")) {
            val text = h.text()
            for (p in patterns) {
                p.find(text)?.let { m -> return m.groupValues[1].replace(",", "").toIntOrNull() }
            }
        }
        return null
    }

    fun blurb(li: Element): WorkBlurb? {
        val id = li.id().removePrefix("work_").toLongOrNull() ?: return null
        val heading = li.selectFirst("div.header h4.heading") ?: li.selectFirst("h4.heading")
        val titleLink = heading?.select("a")?.firstOrNull { a ->
            a.attr("rel") != "author" && WORK_ID.containsMatchIn(a.attr("href"))
        }
        val title = titleLink?.text()?.trim().orEmpty().ifEmpty { "(Tanpa judul)" }
        val authors = heading?.select("a[rel=author]")?.map { it.text().trim() }.orEmpty()
        val anonymous = li.hasClass("anonymous") || li.selectFirst("div.header.anonymous") != null
        val author = when {
            authors.isNotEmpty() -> authors.joinToString(", ")
            anonymous -> "Anonim"
            else -> "Anonim"
        }
        val required = li.selectFirst("ul.required-tags")
        val rating = Rating.fromCss(required?.selectFirst("span.rating")?.className().orEmpty())
        val tagsUl = li.selectFirst("ul.tags")
        fun group(cls: String) = tagsUl?.select("li.$cls a.tag")?.map { it.text().trim() }.orEmpty()
        val summary = li.selectFirst("blockquote.summary")?.let { bq ->
            val ps = bq.select("p").map { it.text().trim() }.filter { it.isNotEmpty() }
            if (ps.isEmpty()) bq.text().trim() else ps.joinToString("\n\n")
        }.orEmpty()
        val stats = li.selectFirst("dl.stats")
        fun stat(cls: String) = stats?.selectFirst("dd.$cls")?.text()?.trim().orEmpty()
        return WorkBlurb(
            id = id,
            title = title,
            author = author,
            fandoms = li.select("h5.fandoms a.tag").map { it.text().trim() },
            rating = rating,
            hasWarnings = required?.selectFirst("span.warning-yes") != null,
            complete = required?.selectFirst("span.complete-yes") != null,
            date = li.selectFirst("p.datetime")?.text()?.trim().orEmpty(),
            warnings = group("warnings"),
            tags = group("relationships") + group("characters") + group("freeforms"),
            summary = summary,
            language = stat("language"),
            words = stat("words"),
            chapters = stat("chapters"),
            kudos = stat("kudos"),
            hits = stat("hits"),
            comments = stat("comments"),
            bookmarks = stat("bookmarks"),
        )
    }

    // ---------- Detail karya ----------

    private fun workPreface(doc: Document): Element? =
        doc.selectFirst("#workskin > div.preface.group:not(.chapter):not(.afterword)")
            ?: doc.selectFirst("div.preface.group:not(.chapter):not(.afterword)")

    fun work(doc: Document, id: Long): WorkDetail {
        val preface = workPreface(doc)
        val meta = doc.selectFirst("dl.work.meta")
        val title = preface?.selectFirst("h2.title")?.text()?.trim().orEmpty().ifEmpty { "(Tanpa judul)" }
        val byline = preface?.selectFirst("h3.byline")
        val authors = byline?.select("a[rel=author]")?.map { it.text().trim() }.orEmpty()
        val author = if (authors.isNotEmpty()) authors.joinToString(", ")
        else byline?.text()?.trim().orEmpty().let { if (it.isEmpty() || it.equals("Anonymous", true)) "Anonim" else it }

        val ratingTags = tagLinks(meta, "dd.rating a.tag")
        val ratingText = ratingTags.firstOrNull()?.name.orEmpty()
        val stats = meta?.selectFirst("dd.stats")
        fun stat(cls: String) = stats?.selectFirst("dd.$cls")?.text()?.trim().orEmpty()
        val chapters = stat("chapters")
        val statusLabel = stats?.selectFirst("dt.status")?.text()?.trim()?.removeSuffix(":").orEmpty()

        return WorkDetail(
            id = id,
            title = title,
            author = author,
            summary = HtmlBlocks.convert(preface?.selectFirst("div.summary blockquote.userstuff")),
            rating = Rating.fromText(ratingText),
            ratingText = ratingText,
            warnings = tagLinks(meta, "dd.warning a.tag"),
            categories = tagLinks(meta, "dd.category a.tag"),
            fandoms = tagLinks(meta, "dd.fandom a.tag"),
            relationships = tagLinks(meta, "dd.relationship a.tag"),
            characters = tagLinks(meta, "dd.character a.tag"),
            freeforms = tagLinks(meta, "dd.freeform a.tag"),
            language = meta?.selectFirst("dd.language")?.text()?.trim().orEmpty(),
            series = meta?.select("dd.series span.position")?.map { it.text().trim() }.orEmpty(),
            published = stat("published"),
            statusLabel = statusLabel,
            statusDate = stat("status"),
            words = stat("words"),
            chapters = chapters,
            kudos = stat("kudos"),
            hits = stat("hits"),
            bookmarks = stat("bookmarks"),
            comments = stat("comments"),
            complete = isComplete(chapters),
            chapterList = chapterListFromWorkPage(doc, title, stat("published")),
        )
    }

    /** "12/12" → selesai; "3/?" atau "3/5" → berlanjut. */
    fun isComplete(chapters: String): Boolean {
        val parts = chapters.replace(",", "").split("/")
        if (parts.size != 2) return false
        val done = parts[0].trim().toIntOrNull() ?: return false
        val total = parts[1].trim().toIntOrNull() ?: return false
        return done == total
    }

    /** Jumlah bab yang sudah terbit, dari teks "x/y". */
    fun postedChapters(chapters: String): Int =
        chapters.replace(",", "").substringBefore("/").trim().toIntOrNull() ?: 1

    /**
     * Daftar bab dari halaman karya, tanpa permintaan tambahan:
     * 1. dropdown `#chapter_index select` (mode bab per bab),
     * 2. judul setiap `div.chapter` (mode seluruh karya),
     * 3. karya satu bab → satu entri dengan ID 0.
     * Kosong bila tidak lengkap; pemanggil lalu memakai `/navigate`.
     */
    private fun chapterListFromWorkPage(doc: Document, workTitle: String, published: String): List<ChapterRef> {
        val posted = postedChapters(doc.selectFirst("dl.work.meta dd.stats dd.chapters")?.text().orEmpty())
        val options = doc.select("#chapter_index select option, select#selected_id option")
            .mapNotNull { o ->
                val cid = o.attr("value").toLongOrNull() ?: return@mapNotNull null
                ChapterRef(cid, o.text().trim(), "")
            }.distinctBy { it.id }
        if (options.isNotEmpty() && options.size >= posted) return options

        val inline = doc.select("#chapters > div.chapter").mapNotNull { ch ->
            val a = ch.selectFirst("div.chapter.preface h3.title a, h3.title a") ?: return@mapNotNull null
            val cid = CHAPTER_ID.find(a.attr("href"))?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            ChapterRef(cid, ch.selectFirst("h3.title")?.text()?.trim().orEmpty(), "")
        }.distinctBy { it.id }
        if (inline.isNotEmpty() && inline.size >= posted) return inline

        if (posted <= 1) {
            return listOf(ChapterRef(inline.firstOrNull()?.id ?: 0L, inline.firstOrNull()?.title ?: workTitle, published))
        }
        return emptyList()
    }

    /** `/works/{id}/navigate` → `ol.chapter.index li a` + `span.datetime`. */
    fun navigate(doc: Document): List<ChapterRef> =
        doc.select("ol.chapter.index li").mapNotNull { li ->
            val a = li.selectFirst("a") ?: return@mapNotNull null
            val cid = CHAPTER_ID.find(a.attr("href"))?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            val date = li.selectFirst("span.datetime")?.text()?.trim()?.removePrefix("(")?.removeSuffix(")").orEmpty()
            ChapterRef(cid, a.text().trim(), date)
        }

    // ---------- Isi bab ----------

    fun hasChapters(doc: Document): Boolean = doc.selectFirst("#chapters") != null

    /**
     * @param isLast catatan akhir karya (`#work_endnotes`) hanya disertakan di bab terakhir,
     * karena halaman karya multi-bab bisa memuatnya juga di bab pertama.
     */
    fun chapter(doc: Document, workTitle: String, isLast: Boolean = true): Chapter {
        val chapters = doc.selectFirst("#chapters") ?: throw Ao3Exception("Isi bab tidak ditemukan di halaman AO3.")
        // Mode bab per bab: satu div.chapter. Mode seluruh karya: ambil yang pertama. One-shot: #chapters langsung.
        val container = chapters.children().firstOrNull { it.normalName() == "div" && it.hasClass("chapter") } ?: chapters

        val title = container.selectFirst("div.chapter.preface h3.title")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() } ?: workTitle

        val text = container.children().firstOrNull { it.normalName() == "div" && it.hasClass("userstuff") }
            ?: container.selectFirst("div.userstuff")
            ?: throw Ao3Exception("Isi bab tidak ditemukan di halaman AO3.")
        val body = text.clone()
        body.select(".landmark").remove()

        val preface = workPreface(doc)
        val workNotes = preface?.select("div.notes blockquote.userstuff").orEmpty()
        val chapterNotes = container.select("div.chapter.preface #notes blockquote.userstuff")
        val chapterEnd = container.select("div.end.notes blockquote.userstuff")
        val workEnd = if (isLast) doc.select("#work_endnotes blockquote.userstuff").toList() else emptyList()

        return Chapter(
            title = title,
            summary = HtmlBlocks.convert(container.selectFirst("div.chapter.preface #summary blockquote.userstuff")),
            notes = HtmlBlocks.convertAll(workNotes + chapterNotes),
            endNotes = HtmlBlocks.convertAll(chapterEnd + workEnd),
            body = HtmlBlocks.convert(body),
        )
    }

    // ---------- Jelajah ----------

    fun media(doc: Document): List<Medium> =
        doc.select("ul.media li.medium").mapNotNull { li ->
            val name = li.selectFirst("h3.heading a")?.text()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val fandoms = li.select("ol.index li").mapNotNull { f ->
                val a = f.selectFirst("a") ?: return@mapNotNull null
                Fandom(a.text().trim(), tagIdFromHref(a.attr("href")), count(f.ownText()))
            }
            Medium(name, fandoms)
        }

    fun fandoms(doc: Document): List<FandomLetter> =
        doc.select("ol.alphabet li.letter").mapNotNull { li ->
            val letter = li.selectFirst("h3.heading")?.ownText()?.trim().orEmpty().ifEmpty { "#" }
            val fandoms = li.select("ul.tags li").mapNotNull { f ->
                val a = f.selectFirst("a") ?: return@mapNotNull null
                val id = tagIdFromHref(a.attr("href"))
                Fandom(a.text().trim(), id, count(f.ownText()))
            }
            if (fandoms.isEmpty()) null else FandomLetter(letter, fandoms)
        }

    // ---------- Form ----------

    fun csrfToken(doc: Document): String? =
        doc.selectFirst("meta[name=csrf-token]")?.attr("content")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("input[name=authenticity_token]")?.attr("value")?.takeIf { it.isNotBlank() }

    fun errorMessage(doc: Document): String? =
        doc.select("div.flash.error, div.flash.alert, p.error, div.error, #error")
            .map { it.text().trim() }
            .firstOrNull { it.isNotEmpty() }

    fun flashText(doc: Document): String =
        doc.select("div.flash").joinToString(" ") { it.text() }
}
