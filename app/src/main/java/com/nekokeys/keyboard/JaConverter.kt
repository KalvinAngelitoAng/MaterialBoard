package com.nekokeys.keyboard

import com.materialboard.mbui.*

import java.io.File

/**
 * One choice in the Japanese candidate bar.
 * [consumed]: how many characters of the reading it replaces (less than the whole reading = only the first phrase is
 * committed and the rest stays to be converted, like Gboard). [segs]: (reading, word) pairs that are learned when it is picked.
 */
class JaCand(val text: String, val consumed: Int, val segs: List<Pair<String, String>> = emptyList(), val kind: Int = SENTENCE) {
    companion object { const val SENTENCE = 0; const val PREDICT = 1; const val WORD = 2; const val KANA = 3; const val RAW = 4; const val KANJI = 5; const val NEXT = 6 }
}

/**
 * What the user picked before. Picked words come first in the candidate list and get cheaper in sentence conversion,
 * so 雨が降る stays 降る after it was chosen once. Also remembers which word followed which (next-word suggestions).
 * Bounded (LRU), private, saved as a small TSV in the app's own storage.
 */
class JaHistory(private val file: File?) {
    private val MAX = 4000
    private val MAX_NEXT = 3000
    private val counts = object : LinkedHashMap<String, Int>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Int>?) = size > MAX
    }
    private val next = object : LinkedHashMap<String, Int>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Int>?) = size > MAX_NEXT
    }
    @Volatile var dirty = false
        private set

    init { load() }

    @Synchronized fun count(reading: String, surface: String): Int = counts["$reading\t$surface"] ?: 0

    /** Learned words for exactly this reading, most picked first. */
    @Synchronized fun surfaces(reading: String): List<Pair<String, Int>> {
        val res = ArrayList<Pair<String, Int>>()
        val pre = "$reading\t"
        for ((k, v) in counts) if (k.startsWith(pre)) res.add(k.substring(pre.length) to v)
        res.sortByDescending { it.second }
        return res
    }

    /** Learned (reading, word) whose reading starts with [prefix] and is longer. */
    @Synchronized fun predict(prefix: String, limit: Int): List<Pair<String, String>> {
        val res = ArrayList<Triple<String, String, Int>>()
        for ((k, v) in counts) {
            val t = k.indexOf('\t')
            if (t > prefix.length && k.startsWith(prefix)) res.add(Triple(k.substring(0, t), k.substring(t + 1), v))
        }
        res.sortByDescending { it.third }
        return res.take(limit).map { it.first to it.second }
    }

    /** Words that were typed right after [prev], most frequent first. */
    @Synchronized fun following(prev: String, limit: Int): List<Pair<String, String>> {
        if (prev.isEmpty()) return emptyList()
        val res = ArrayList<Triple<String, String, Int>>()
        val pre = "$prev\t"
        for ((k, v) in next) if (k.startsWith(pre)) {
            val rest = k.substring(pre.length); val t = rest.indexOf('\t')
            if (t > 0) res.add(Triple(rest.substring(0, t), rest.substring(t + 1), v))
        }
        res.sortByDescending { it.third }
        return res.take(limit).map { it.first to it.second }
    }

    @Synchronized fun learn(reading: String, surface: String, weight: Int = 1) {
        if (reading.isEmpty() || surface.isEmpty() || reading.length > 32 || surface.length > 32 || '\t' in surface || '\n' in surface) return
        val k = "$reading\t$surface"
        counts[k] = minOf(60, (counts[k] ?: 0) + weight)
        dirty = true
    }

    @Synchronized fun learnNext(prev: String, reading: String, surface: String) {
        if (prev.isEmpty() || reading.isEmpty() || prev.length > 32 || surface.length > 32 || '\t' in prev || '\n' in prev || '\t' in surface) return
        val k = "$prev\t$reading\t$surface"
        next[k] = minOf(60, (next[k] ?: 0) + 1)
        dirty = true
    }

    @Synchronized fun clear() { counts.clear(); next.clear(); dirty = true; save() }

    @Synchronized fun size() = counts.size

    @Synchronized fun save() {
        val f = file ?: return
        if (!dirty) return
        try {
            val tmp = File(f.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                for ((k, v) in counts) { w.write("w\t"); w.write(k); w.write("\t"); w.write(v.toString()); w.write("\n") }
                for ((k, v) in next) { w.write("n\t"); w.write(k); w.write("\t"); w.write(v.toString()); w.write("\n") }
            }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            dirty = false
        } catch (e: Exception) { }
    }

    private fun load() {
        val f = file ?: return
        if (!f.isFile) return
        try {
            f.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 4 && p[0] == "w") p[3].toIntOrNull()?.let { counts["${p[1]}\t${p[2]}"] = it.coerceIn(1, 60) }
                else if (p.size == 5 && p[0] == "n") p[4].toIntOrNull()?.let { next["${p[1]}\t${p[2]}\t${p[3]}"] = it.coerceIn(1, 60) }
            }
        } catch (e: Exception) { counts.clear(); next.clear() }
    }
}

/**
 * Kana -> kanji conversion: builds a lattice of every dictionary word that fits the reading, then finds the cheapest
 * path with the Mozc word and connection costs (Viterbi, forward and backward so that the best sentence for every
 * possible first word is known too). From that it offers, Gboard-style:
 *   whole-sentence conversions, completions of what is being typed, conversions of just the first phrase,
 *   single words, hiragana / katakana / half-width forms, the letters as typed, number forms, and single kanji.
 */
class JaConverter(val dict: JaDict, val history: JaHistory) {

    private class Node(val begin: Int, val end: Int, val lid: Int, val rid: Int, val cost: Int, val surface: String,
                       val reading: String, val unknown: Boolean) {
        var f = 0; var g = 0
        var prev: Node? = null; var next: Node? = null
    }

    private val INF = Int.MAX_VALUE / 4
    private val MAX_WORD = 24

    private fun isHira(c: Char) = c in 'ぁ'..'ゖ' || c == 'ー'

    private fun buildLattice(s: String): Array<ArrayList<Node>> {
        val n = s.length
        val begins = Array(n + 1) { ArrayList<Node>() }
        val tmp = ArrayList<JaEntry>()
        for (i in 0 until n) {
            val list = begins[i]
            val seen = HashSet<String>()
            tmp.clear()
            dict.commonPrefix(s, i, MAX_WORD, tmp)
            for (e in tmp) {
                val len = e.reading.length
                val cnt = history.count(e.reading, e.surface)
                // learned words get cheaper (not for 1-kana readings, those are mostly particles)
                val bonus = if (cnt > 0 && len >= 2 && dict.flags(e.lid) and JaDict.F_FUNC == 0) 1200 + 500 * minOf(cnt, 6) else 0
                list.add(Node(i, i + len, e.lid, e.rid, maxOf(0, e.cost - bonus), e.surface, e.reading, false))
                seen.add("$len\t${e.surface}")
            }
            // learned words the dictionary does not have (katakana words, names, whole phrases)
            for (len in 2..minOf(MAX_WORD, n - i)) {
                val r = s.substring(i, i + len)
                for ((w, cnt) in history.surfaces(r)) {
                    if ("$len\t$w" in seen) continue
                    list.add(Node(i, i + len, JaDict.POS_NOUN, JaDict.POS_NOUN, maxOf(500, 4200 - 400 * minOf(cnt, 6)), w, r, false))
                }
            }
            val c = s[i]
            if (c.isDigit()) {
                var j = i; while (j < n && s[j].isDigit()) j++
                list.add(Node(i, j, JaDict.POS_NUMBER, JaDict.POS_NUMBER, 1000, s.substring(i, j), s.substring(i, j), false))
            } else if (c in 'A'..'Z' || c in 'a'..'z') {
                var j = i; while (j < n && (s[j] in 'A'..'Z' || s[j] in 'a'..'z')) j++
                list.add(Node(i, j, JaDict.POS_PROPER, JaDict.POS_PROPER, 2500, s.substring(i, j), s.substring(i, j), false))
            }
            // always reachable: the character itself
            val sym = !isHira(c) && !c.isLetterOrDigit()
            val pos = if (sym) JaDict.POS_SYMBOL else JaDict.POS_NOUN
            list.add(Node(i, i + 1, pos, pos, if (sym) 3000 else 10000, c.toString(), c.toString(), true))
        }
        return begins
    }

    /** Runs Viterbi both ways. Returns the nodes by start position; node.f / node.g are filled in. */
    private fun solve(s: String): Array<ArrayList<Node>> {
        val n = s.length
        val begins = buildLattice(s)
        val ends = Array(n + 1) { ArrayList<Node>() }
        for (l in begins) for (x in l) ends[x.end].add(x)
        // forward
        for (i in 0 until n) {
            for (x in begins[i]) {
                if (i == 0) { x.f = dict.conn(0, x.lid) + x.cost; x.prev = null; continue }
                var best = INF; var bp: Node? = null
                for (p in ends[i]) {
                    if (p.f >= INF) continue
                    val t = p.f + dict.conn(p.rid, x.lid)
                    if (t < best) { best = t; bp = p }
                }
                x.f = if (bp == null) INF else best + x.cost
                x.prev = bp
            }
        }
        // backward
        for (i in n downTo 1) {
            for (x in ends[i]) {
                if (i == n) { x.g = dict.conn(x.rid, 0); x.next = null; continue }
                var best = INF; var bn: Node? = null
                for (q in begins[i]) {
                    if (q.g >= INF) continue
                    val t = dict.conn(x.rid, q.lid) + q.cost + q.g
                    if (t < best) { best = t; bn = q }
                }
                x.g = best
                x.next = bn
            }
        }
        // nodes that cannot reach the end
        for (l in begins) for (x in l) if (x.end < n && x.next == null) x.g = INF
        return begins
    }

    private fun pathFrom(first: Node): List<Node> {
        val res = ArrayList<Node>()
        var x: Node? = first
        while (x != null) { res.add(x); x = x.next }
        return res
    }

    private fun segsOf(path: List<Node>) = path.filter { !it.unknown }.map { it.reading to it.surface }

    /** The best conversion of the whole reading (used by tests and for the default candidate). */
    fun convert(s: String): String {
        if (s.isEmpty()) return ""
        val b = solve(s)
        val first = b[0].filter { it.g < INF }.minByOrNull { dict.conn(0, it.lid) + it.cost + it.g } ?: return s
        return pathFrom(first).joinToString("") { it.surface }
    }

    /**
     * All candidates for [reading]. [predict]: also offer completions (while typing; not after the convert key).
     * [raw]: the letters as typed. [tail]: letters that are not kana yet (shown after each conversion, not converted).
     */
    fun candidates(reading: String, predict: Boolean, raw: String = "", tail: String = "", max: Int = 60): List<JaCand> {
        val out = ArrayList<JaCand>()
        val seen = HashSet<String>()
        fun add(c: JaCand) { if (c.text.isNotEmpty() && seen.add(c.text + "\u0000" + c.consumed)) out.add(c) }
        val n = reading.length
        if (n == 0) {
            if (tail.isNotEmpty()) add(JaCand(tail, 0, kind = JaCand.RAW))
            return out
        }

        // numbers typed in Japanese mode
        if (reading.all { it in '0'..'9' }) {
            for (t in JaText.numberForms(reading)) add(JaCand(t + tail, n, kind = JaCand.WORD))
            return out
        }

        val b = solve(reading)
        val starts = b[0].filter { it.g < INF }
        val scored = starts.map { it to (dict.conn(0, it.lid) + it.cost + it.g) }.sortedBy { it.second }
        if (scored.isEmpty()) { add(JaCand(reading + tail, n, kind = JaCand.KANA)); return out }

        val bestPath = pathFrom(scored[0].first)
        val bestWeak = bestPath.any { it.unknown && isHira(it.surface[0]) }

        // what the user picked for this exact reading before comes first
        val learned = history.surfaces(reading)
        for ((w, _) in learned.take(3)) add(JaCand(w + tail, n, listOf(reading to w), JaCand.SENTENCE))

        // completions of what is being typed (Gboard shows them while typing, not after the convert key)
        val preds = ArrayList<JaCand>()
        if (predict && n <= 12) {
            for ((r, w) in history.predict(reading, 3)) preds.add(JaCand(w, n, listOf(r to w), JaCand.PREDICT))
            if (tail.isEmpty()) {
                for (e in dict.predict(reading, 10)) preds.add(JaCand(e.surface, n, listOf(e.reading to e.surface), JaCand.PREDICT))
            } else {
                // "きょうk": complete with every kana the pending consonant could start
                val merged = ArrayList<JaEntry>()
                for (v in "aiueo") {
                    val comp = JaComposer(); for (ch in tail.lowercase() + v) comp.type(ch)
                    val k = comp.kana
                    if (k.isNotEmpty() && k.all { isHira(it) }) merged.addAll(dict.predict(reading + k, 4))
                }
                merged.sortBy { it.cost }
                for (e in merged.take(8)) preds.add(JaCand(e.surface, n, listOf(e.reading to e.surface), JaCand.PREDICT))
            }
        }

        // whole-sentence conversions: one per different first word, plus the best sentence with one word swapped
        // for another word of the same reading (雨がフル -> 雨が降る, 窓を占めて -> 窓を閉めて), ordered by total cost
        val bestScore = scored[0].second
        val pool = ArrayList<Pair<Int, List<Node>>>()
        for ((first, sc) in scored) {
            if (sc > bestScore + 3000) break
            pool.add(sc to pathFrom(first))
            if (pool.size >= 8) break
        }
        if (bestPath.size > 1) {
            val swaps = ArrayList<Pair<Int, List<Node>>>()
            for (k in bestPath.indices) {
                val x = bestPath[k]
                if (k == 0) continue                                   // first-word changes are covered above
                val prevR = bestPath[k - 1].rid
                val nextL = if (k + 1 < bestPath.size) bestPath[k + 1].lid else 0
                val base = dict.conn(prevR, x.lid) + x.cost + dict.conn(x.rid, nextL)
                for (y in b[x.begin]) {
                    if (y.end != x.end || y.unknown || y.surface == x.surface) continue
                    val delta = dict.conn(prevR, y.lid) + y.cost + dict.conn(y.rid, nextL) - base
                    if (delta > 3000) continue
                    swaps.add((bestScore + delta) to bestPath.toMutableList().also { it[k] = y })
                }
            }
            swaps.sortBy { it.first }
            pool.addAll(swaps.take(8))
        }
        pool.sortBy { it.first }
        val sentences = ArrayList<JaCand>()
        val sseen = HashSet<String>()
        for ((_, path) in pool) {
            val text = path.joinToString("") { it.surface }
            if (!sseen.add(text)) continue
            if (path.count { it.unknown && isHira(it.surface[0]) } > 0 && sentences.isNotEmpty()) continue
            sentences.add(JaCand(text + tail, n, segsOf(path), JaCand.SENTENCE))
            if (sentences.size >= 8) break
        }

        // order: a weak conversion (it had to leave kana unconverted) goes after the completions
        if (!bestWeak || preds.isEmpty()) {
            add(sentences[0])
            preds.take(2).forEach { add(it) }
            sentences.drop(1).take(2).forEach { add(it) }
            preds.drop(2).take(4).forEach { add(it) }
        } else {
            preds.take(4).forEach { add(it) }
            add(sentences[0])
            preds.drop(4).take(2).forEach { add(it) }
            sentences.drop(1).take(2).forEach { add(it) }
        }
        sentences.drop(3).forEach { add(it) }

        // the first phrase (bunsetsu) of the best path: content word [+ prefix] + particles/endings
        var k = 0
        var contentEnd = bestPath[0].end
        if (dict.flags(bestPath[0].lid) and JaDict.F_PREFIX != 0 && bestPath.size > 1) { k = 1; contentEnd = bestPath[1].end }
        var phraseEnd = contentEnd
        var j = k + 1
        while (j < bestPath.size && dict.flags(bestPath[j].lid) and JaDict.F_FUNC != 0) { phraseEnd = bestPath[j].end; j++ }
        if (phraseEnd < n) {
            val tailText = bestPath.subList(k + 1, j).joinToString("") { it.surface }
            val tailSegs = segsOf(bestPath.subList(k + 1, j))
            val lead = if (k == 1) bestPath[0] else null
            val leadText = lead?.surface ?: ""
            val alts = b[if (lead != null) lead.end else 0].filter { it.end == contentEnd }
                .sortedBy { it.cost + 400 * learnedRank(it) }
            val pseen = HashSet<String>()
            for (x in alts) {
                if (x.unknown) continue
                val t = leadText + x.surface + tailText
                if (!pseen.add(t)) continue
                add(JaCand(t, phraseEnd, (lead?.let { listOf(it.reading to it.surface) } ?: emptyList()) + listOf(x.reading to x.surface) + tailSegs, JaCand.WORD))
                if (pseen.size >= 8) break
            }
            add(JaCand(reading.substring(0, phraseEnd), phraseEnd, kind = JaCand.KANA))
        }

        // single words that start the reading, longest first (the rest of the reading stays)
        val words = b[0].filter { !it.unknown && it.end < n && it.g < INF }
            .sortedWith(compareBy<Node>({ -it.end }, { it.cost - 600 * minOf(history.count(it.reading, it.surface), 5) }))
        var wc = 0
        for (x in words) {
            if (out.size >= max - 8) break
            val before = out.size
            add(JaCand(x.surface, x.end, listOf(x.reading to x.surface), JaCand.WORD))
            if (out.size > before && ++wc >= 24) break
        }
        // exact dictionary words for the whole reading that the sentence list did not show
        val exact = b[0].filter { it.end == n && !it.unknown }.sortedBy { it.cost }
        for (x in exact.take(16)) add(JaCand(x.surface + tail, n, listOf(x.reading to x.surface), JaCand.WORD))
        // symbols that are read like this (まる -> ○, やじるし -> →); they are expensive, so they come late
        for (x in exact) if (dict.flags(x.lid) and JaDict.F_SYMBOL != 0) add(JaCand(x.surface + tail, n, listOf(x.reading to x.surface), JaCand.WORD))

        // kana forms and as typed
        add(JaCand(reading + tail, n, listOf(reading to reading), JaCand.KANA))
        val kata = JaDict.toKatakana(reading)
        add(JaCand(kata + tail, n, listOf(reading to kata), JaCand.KANA))
        add(JaCand(JaText.halfKatakana(reading) + tail, n, kind = JaCand.KANA))
        val rawText = raw.ifEmpty { "" }
        if (rawText.isNotEmpty() && rawText.any { it in 'a'..'z' || it in 'A'..'Z' }) {
            add(JaCand(rawText, n, kind = JaCand.RAW))
            add(JaCand(JaText.fullWidth(rawText), n, kind = JaCand.RAW))
            if (rawText[0] in 'a'..'z') add(JaCand(rawText[0].uppercaseChar() + rawText.substring(1), n, kind = JaCand.RAW))
        }

        // single kanji for the reading (or for its first word)
        val sk = dict.singleKanji(reading).ifEmpty { if (contentEnd in 1 until n) dict.singleKanji(reading.substring(0, contentEnd)) else "" }
        val skLen = if (dict.singleKanji(reading).isNotEmpty()) n else contentEnd
        var cp = 0
        while (cp < sk.length) {
            val len = Character.charCount(sk.codePointAt(cp))
            val ch = sk.substring(cp, cp + len)
            add(JaCand(if (skLen == n) ch + tail else ch, skLen, listOf(reading.substring(0, skLen) to ch), JaCand.KANJI))
            cp += len
        }
        return out
    }

    private fun learnedRank(x: Node): Int = if (history.count(x.reading, x.surface) > 0) -10 else 0

    /** Next-word suggestions after a commit (only what the user typed before; nothing is guessed). */
    fun following(prev: String): List<JaCand> =
        history.following(prev, 8).map { (r, w) -> JaCand(w, 0, listOf(r to w), JaCand.NEXT) }

    /** Learns a picked candidate. [explicit]: chosen from the list (stronger) rather than the default. */
    fun learn(c: JaCand, explicit: Boolean) {
        if (c.kind == JaCand.RAW || c.kind == JaCand.KANA && !explicit) return
        val w = if (explicit) 2 else 1
        for ((r, s) in c.segs) if (r != s || explicit) history.learn(r, s, w)
    }
}

/** Kana / width / number helpers. */
object JaText {
    private const val HALF = "ｧｱｨｲｩｳｪｴｫｵｶｶﾞｷｷﾞｸｸﾞｹｹﾞｺｺﾞｻｻﾞｼｼﾞｽｽﾞｾｾﾞｿｿﾞﾀﾀﾞﾁﾁﾞｯﾂﾂﾞﾃﾃﾞﾄﾄﾞﾅﾆﾇﾈﾉﾊﾊﾞﾊﾟﾋﾋﾞﾋﾟﾌﾌﾞﾌﾟﾍﾍﾞﾍﾟﾎﾎﾞﾎﾟﾏﾐﾑﾒﾓｬﾔｭﾕｮﾖﾗﾘﾙﾚﾛﾜﾜｲｴｦﾝｳﾞｶｹ"
    private val halfMap: Map<Char, String> by lazy {
        // ァ (U+30A1) .. ヶ (U+30F6), in order; voiced kana take two half-width chars
        val m = HashMap<Char, String>()
        val kata = (0x30A1..0x30F6).map { it.toChar() }
        var p = 0
        for (k in kata) {
            val two = p + 1 < HALF.length && (HALF[p + 1] == 'ﾞ' || HALF[p + 1] == 'ﾟ')
            m[k] = if (two) HALF.substring(p, p + 2) else HALF.substring(p, p + 1)
            p += if (two) 2 else 1
        }
        m['ー'] = "ｰ"; m['、'] = "､"; m['。'] = "｡"; m['「'] = "｢"; m['」'] = "｣"; m['・'] = "･"
        m
    }

    fun halfKatakana(hira: String): String {
        val sb = StringBuilder()
        for (c in JaDict.toKatakana(hira)) sb.append(halfMap[c] ?: c.toString())
        return sb.toString()
    }

    fun fullWidth(s: String): String {
        val sb = StringBuilder()
        for (c in s) sb.append(if (c in '!'..'~') (c.code + 0xFEE0).toChar() else if (c == ' ') '　' else c)
        return sb.toString()
    }

    private const val DIG = "〇一二三四五六七八九"

    fun numberForms(d: String): List<String> {
        val res = ArrayList<String>()
        res.add(d)
        res.add(fullWidth(d))
        if (d.length <= 16) {
            kanjiNumber(d)?.let { res.add(it) }
            res.add(d.map { DIG[it - '0'] }.joinToString(""))
            if (d.length > 3) res.add(d.toBigInteger().toString().reversed().chunked(3).joinToString(",").reversed())
        }
        return res.distinct()
    }

    /** 1234 -> 千二百三十四, 20000 -> 二万 (up to 10^16). */
    fun kanjiNumber(d: String): String? {
        val v = d.trimStart('0')
        if (v.isEmpty()) return "〇"
        if (v.length > 16) return null
        val big = arrayOf("", "万", "億", "兆")
        val small = arrayOf("", "十", "百", "千")
        val sb = StringBuilder()
        val groups = v.reversed().chunked(4).map { it.reversed() }
        for (gi in groups.indices.reversed()) {
            val g = groups[gi].padStart(4, '0')
            if (g == "0000") continue
            for (i in 0..3) {
                val digit = g[i] - '0'
                if (digit == 0) continue
                val unit = small[3 - i]
                if (!(digit == 1 && unit.isNotEmpty())) sb.append(DIG[digit])
                sb.append(unit)
            }
            sb.append(big[gi])
        }
        return sb.toString()
    }
}
