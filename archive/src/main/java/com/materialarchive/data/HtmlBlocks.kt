package com.materialarchive.data

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

enum class ParaStyle { Normal, Heading, Quote, Center, End }

/** Satu baris pembaca: satu paragraf, satu garis pemisah, atau satu gambar. */
sealed interface Block {
    data class Para(val text: AnnotatedString, val style: ParaStyle) : Block
    data object Rule : Block
    data class Image(val src: String, val alt: String) : Block
}

/**
 * Mengubah HTML bab AO3 menjadi daftar [Block]. Satu paragraf = satu item LazyColumn,
 * sehingga bab yang panjang tetap ringan dan posisi baca bisa disimpan sebagai "paragraf ke-N".
 */
object HtmlBlocks {

    private val BREAKING = setOf(
        "p", "div", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "dl", "dt", "dd",
        "center", "table", "tr", "pre", "section", "article", "details", "summary", "figure", "figcaption",
        "address", "header", "footer", "aside", "main", "nav", "caption", "thead", "tbody", "tfoot",
    )
    private val DROPPED = setOf(
        "script", "style", "noscript", "iframe", "audio", "video", "object", "embed", "form", "button",
        "input", "select", "textarea", "svg", "canvas", "map", "template", "head", "title", "link", "meta",
    )
    private val LINK_STYLES = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline))

    fun convert(element: Element?): List<Block> {
        if (element == null) return emptyList()
        val w = Walker()
        for (child in element.childNodes()) w.node(child)
        w.flush()
        return w.blocks
    }

    /** Beberapa wadah (mis. beberapa blockquote catatan) digabung berurutan. */
    fun convertAll(elements: List<Element>): List<Block> = elements.flatMap { convert(it) }

    private enum class Align { Center, End, Start }

    private class OpenSpan(val style: SpanStyle?, val url: String?, var start: Int)

    private class ListCtx(val ordered: Boolean, var counter: Int)

    private class Walker {
        val blocks = mutableListOf<Block>()
        private var sb = AnnotatedString.Builder()
        private var lastWasSpace = true
        private var newlines = 0
        private var paraStyle: ParaStyle? = null
        /** true selama paragraf baru berisi penanda daftar ("•  ") tanpa teks. */
        private var pendingBullet = false

        private var quoteDepth = 0
        private var headingDepth = 0
        private var preDepth = 0
        private val alignStack = ArrayList<Align?>()
        private val listStack = ArrayList<ListCtx>()
        private val open = ArrayList<OpenSpan>()

        private fun contextStyle(): ParaStyle {
            if (headingDepth > 0) return ParaStyle.Heading
            when (alignStack.lastOrNull { it != null }) {
                Align.Center -> return ParaStyle.Center
                Align.End -> return ParaStyle.End
                else -> Unit
            }
            return if (quoteDepth > 0) ParaStyle.Quote else ParaStyle.Normal
        }

        private fun markContent() {
            if (paraStyle == null) paraStyle = contextStyle()
        }

        fun flush() {
            val len = sb.length
            // Tutup rentang gaya yang masih terbuka di paragraf ini, lalu buka lagi di paragraf baru.
            for (span in open) addRange(span, span.start, len)
            val text = sb.toAnnotatedString()
            var end = text.length
            while (end > 0 && text[end - 1].isWhitespace()) end--
            var start = 0
            while (start < end && text[start] == '\n') start++
            if (end > start && !pendingBullet) {
                val trimmed = if (start == 0 && end == text.length) text else text.subSequence(start, end)
                if (trimmed.text.isNotBlank()) {
                    blocks += Block.Para(trimmed, paraStyle ?: contextStyle())
                }
            }
            sb = AnnotatedString.Builder()
            for (span in open) span.start = 0
            lastWasSpace = true
            newlines = 0
            paraStyle = null
            pendingBullet = false
        }

        private fun addRange(span: OpenSpan, start: Int, end: Int) {
            if (end <= start) return
            span.style?.let { sb.addStyle(it, start, end) }
            span.url?.let { sb.addLink(LinkAnnotation.Url(it, LINK_STYLES), start, end) }
        }

        private fun appendText(raw: String) {
            if (preDepth > 0) {
                if (raw.isEmpty()) return
                markContent()
                sb.append(raw.replace(' ', ' '))
                lastWasSpace = raw.last().isWhitespace()
                newlines = 0
                return
            }
            for (c in raw) {
                val space = c.isWhitespace() || c == ' ' || c == ' ' || c == ' '
                if (space) {
                    if (!lastWasSpace) {
                        sb.append(' ')
                        lastWasSpace = true
                    }
                } else {
                    markContent()
                    sb.append(c)
                    lastWasSpace = false
                    newlines = 0
                    pendingBullet = false
                }
            }
        }

        private fun lineBreak() {
            if (sb.length == 0 || newlines >= 2) return
            sb.append('\n')
            newlines++
            lastWasSpace = true
        }

        fun node(node: Node) {
            when (node) {
                is TextNode -> appendText(node.wholeText)
                is Element -> element(node)
                else -> Unit
            }
        }

        private fun children(el: Element) {
            for (c in el.childNodes()) node(c)
        }

        private fun element(el: Element) {
            val tag = el.normalName()
            if (tag in DROPPED) return
            if (el.hasClass("landmark")) return

            when (tag) {
                "br" -> {
                    lineBreak(); return
                }
                "hr" -> {
                    flush(); blocks += Block.Rule; return
                }
                "img" -> {
                    val src = el.absUrl("src").ifBlank { el.attr("src") }
                    if (src.isNotBlank()) {
                        flush()
                        blocks += Block.Image(src, el.attr("alt").trim())
                    }
                    return
                }
            }

            val breaking = tag in BREAKING
            val align = alignOf(el)
            // <li><p>teks</p></li>: paragraf pertama di dalam butir tetap memakai penanda butir.
            if (breaking && !(pendingBullet && tag != "li")) flush()

            alignStack += align
            if (tag == "blockquote") quoteDepth++
            if (tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6') headingDepth++
            if (tag == "pre") preDepth++
            if (tag == "ul" || tag == "ol") {
                val startAt = el.attr("start").toIntOrNull() ?: 1
                listStack += ListCtx(tag == "ol", startAt)
            }
            if (tag == "li") {
                val ctx = listStack.lastOrNull()
                val indent = "    ".repeat((listStack.size - 1).coerceAtLeast(0))
                val bullet = when {
                    ctx == null -> "•  "
                    ctx.ordered -> "${ctx.counter++}. "
                    else -> "•  "
                }
                markContent()
                sb.append(indent + bullet)
                lastWasSpace = true
                pendingBullet = true
            }

            val span = inlineSpan(el)
            if (span != null) {
                span.start = sb.length
                open += span
            }

            children(el)

            if (span != null) {
                addRange(span, span.start, sb.length)
                open.remove(span)
            }
            if (tag == "td" || tag == "th") appendText(" ")

            if (breaking && !(pendingBullet && tag != "li")) flush()

            if (tag == "ul" || tag == "ol") listStack.removeAt(listStack.lastIndex)
            if (tag == "pre") preDepth--
            if (tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6') headingDepth--
            if (tag == "blockquote") quoteDepth--
            alignStack.removeAt(alignStack.lastIndex)
        }

        private fun alignOf(el: Element): Align? {
            val raw = (el.attr("align").ifBlank { cssValue(el, "text-align") }).lowercase()
            if (el.normalName() == "center") return Align.Center
            return when (raw) {
                "center" -> Align.Center
                "right", "end" -> Align.End
                "left", "start", "justify" -> Align.Start
                else -> null
            }
        }

        private fun inlineSpan(el: Element): OpenSpan? {
            val style: SpanStyle? = when (el.normalName()) {
                "b", "strong" -> SpanStyle(fontWeight = FontWeight.Bold)
                "i", "em", "cite", "dfn", "var" -> SpanStyle(fontStyle = FontStyle.Italic)
                "u", "ins" -> SpanStyle(textDecoration = TextDecoration.Underline)
                "s", "strike", "del" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                "sup" -> SpanStyle(fontSize = 0.75.em, baselineShift = BaselineShift.Superscript)
                "sub" -> SpanStyle(fontSize = 0.75.em, baselineShift = BaselineShift.Subscript)
                "small" -> SpanStyle(fontSize = 0.85.em)
                "big" -> SpanStyle(fontSize = 1.2.em)
                "code", "tt", "kbd", "samp", "pre" -> SpanStyle(fontFamily = FontFamily.Monospace)
                "span", "font", "p", "div" -> cssSpan(el)
                else -> null
            }
            val url = if (el.normalName() == "a" && !el.attr("href").trim().startsWith("#")) {
                // Jangkar di halaman yang sama (#top, #chapter_1_endnotes) tidak dijadikan tautan.
                val href = el.absUrl("href").ifBlank { el.attr("href") }
                href.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            } else {
                null
            }
            if (style == null && url == null) return null
            return OpenSpan(style, url, 0)
        }

        private fun cssSpan(el: Element): SpanStyle? {
            val weight = cssValue(el, "font-weight").lowercase()
            val fontStyle = cssValue(el, "font-style").lowercase()
            val deco = cssValue(el, "text-decoration").lowercase() + " " + cssValue(el, "text-decoration-line").lowercase()
            val bold = weight == "bold" || weight == "bolder" || (weight.toIntOrNull() ?: 0) >= 600
            val italic = fontStyle == "italic" || fontStyle == "oblique"
            val decorations = buildList {
                if ("underline" in deco) add(TextDecoration.Underline)
                if ("line-through" in deco) add(TextDecoration.LineThrough)
            }
            if (!bold && !italic && decorations.isEmpty()) return null
            return SpanStyle(
                fontWeight = if (bold) FontWeight.Bold else null,
                fontStyle = if (italic) FontStyle.Italic else null,
                textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
            )
        }

        private fun cssValue(el: Element, property: String): String {
            val style = el.attr("style")
            if (style.isBlank()) return ""
            for (decl in style.split(';')) {
                val i = decl.indexOf(':')
                if (i <= 0) continue
                if (decl.substring(0, i).trim().equals(property, ignoreCase = true)) {
                    return decl.substring(i + 1).replace("!important", "").trim()
                }
            }
            return ""
        }
    }
}
