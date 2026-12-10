package com.nekokeys.keyboard

import com.materialboard.mbui.*

/**
 * Romaji -> hiragana, the way Gboard / Google Japanese Input type it on a QWERTY keyboard:
 *  - "kyou" -> きょう, "shi"/"si" -> し, "tsu"/"tu" -> つ, "fu"/"hu" -> ふ, "ja"/"zya"/"jya" -> じゃ
 *  - a doubled consonant makes a small っ: "kitte" -> きって, "matcha" -> まっちゃ
 *  - "n" before a consonant is ん ("kanji" -> かんじ); "nn", "n'" and "xn" are ん too, and "konnichiha" as well as
 *    "konnnichiha" both give こんにちは (the n after "nn" is reused, a third n is ignored)
 *  - x/l + vowel = small kana (xa -> ぁ, ltu -> っ), "-" -> ー, "," -> 、, "." -> 。, "[" -> 「, "]" -> 」
 *  - z + key = symbols like Mozc: z/ -> ・, z. -> …, z- -> 〜, zh/zj/zk/zl -> ←↓↑→
 */
object JaRomaji {
    val TABLE: Map<String, String>
    private val PREFIXES: Set<String>
    /** kana -> one romaji spelling (for the "as typed" candidate after a backspace inside a kana unit) */
    val REVERSE: Map<String, String>

    init {
        val t = LinkedHashMap<String, String>()
        fun put(k: String, v: String) { t[k] = v }
        val vowels = "aiueo"
        fun row(c: String, kana: String) { for (i in 0..4) put(c + vowels[i], kana[i].toString()) }
        row("", "あいうえお")
        row("k", "かきくけこ"); row("g", "がぎぐげご"); row("s", "さしすせそ"); row("z", "ざじずぜぞ")
        row("t", "たちつてと"); row("d", "だぢづでど"); row("n", "なにぬねの"); row("h", "はひふへほ")
        row("b", "ばびぶべぼ"); row("p", "ぱぴぷぺぽ"); row("m", "まみむめも"); row("r", "らりるれろ")
        row("x", "ぁぃぅぇぉ"); row("l", "ぁぃぅぇぉ")
        put("ya", "や"); put("yu", "ゆ"); put("yo", "よ"); put("yi", "い"); put("ye", "いぇ")
        put("wa", "わ"); put("wo", "を"); put("wi", "うぃ"); put("we", "うぇ"); put("wu", "う")
        put("wyi", "ゐ"); put("wye", "ゑ")
        put("wha", "うぁ"); put("whi", "うぃ"); put("whu", "う"); put("whe", "うぇ"); put("who", "うぉ")
        // y-combinations: consonant + y + a/i/u/e/o
        val ySmall = arrayOf("ゃ", "ぃ", "ゅ", "ぇ", "ょ")
        val yBase = mapOf("k" to "き", "g" to "ぎ", "s" to "し", "z" to "じ", "t" to "ち", "d" to "ぢ", "n" to "に",
            "h" to "ひ", "b" to "び", "p" to "ぴ", "m" to "み", "r" to "り", "c" to "ち", "j" to "じ", "f" to "ふ", "v" to "ゔ")
        for ((c, base) in yBase) for (i in 0..4) put(c + "y" + vowels[i], base + ySmall[i])
        // sh / ch / j / ts / f / v / th / dh / q / kw / gw / tw / dw
        put("sha", "しゃ"); put("shi", "し"); put("shu", "しゅ"); put("she", "しぇ"); put("sho", "しょ")
        put("cha", "ちゃ"); put("chi", "ち"); put("chu", "ちゅ"); put("che", "ちぇ"); put("cho", "ちょ")
        put("ca", "か"); put("ci", "し"); put("cu", "く"); put("ce", "せ"); put("co", "こ")
        put("ja", "じゃ"); put("ji", "じ"); put("ju", "じゅ"); put("je", "じぇ"); put("jo", "じょ")
        put("tsa", "つぁ"); put("tsi", "つぃ"); put("tsu", "つ"); put("tse", "つぇ"); put("tso", "つぉ")
        put("fa", "ふぁ"); put("fi", "ふぃ"); put("fu", "ふ"); put("fe", "ふぇ"); put("fo", "ふぉ")
        put("va", "ゔぁ"); put("vi", "ゔぃ"); put("vu", "ゔ"); put("ve", "ゔぇ"); put("vo", "ゔぉ")
        put("tha", "てゃ"); put("thi", "てぃ"); put("thu", "てゅ"); put("the", "てぇ"); put("tho", "てょ")
        put("dha", "でゃ"); put("dhi", "でぃ"); put("dhu", "でゅ"); put("dhe", "でぇ"); put("dho", "でょ")
        put("twu", "とぅ"); put("dwu", "どぅ"); put("hwa", "ふぁ"); put("hwi", "ふぃ"); put("hwe", "ふぇ"); put("hwo", "ふぉ")
        put("qa", "くぁ"); put("qi", "くぃ"); put("qu", "く"); put("qe", "くぇ"); put("qo", "くぉ")
        put("kwa", "くぁ"); put("gwa", "ぐぁ"); put("swa", "すぁ")
        // small kana
        put("xya", "ゃ"); put("xyu", "ゅ"); put("xyo", "ょ"); put("lya", "ゃ"); put("lyu", "ゅ"); put("lyo", "ょ")
        put("xtu", "っ"); put("ltu", "っ"); put("xtsu", "っ"); put("ltsu", "っ")
        put("xwa", "ゎ"); put("lwa", "ゎ"); put("xka", "ヵ"); put("lka", "ヵ"); put("xke", "ヶ"); put("lke", "ヶ")
        // ん
        put("nn", "ん"); put("n'", "ん"); put("xn", "ん")
        // punctuation and symbols
        put("-", "ー"); put(",", "、"); put(".", "。"); put("[", "「"); put("]", "」"); put("~", "〜"); put("/", "・")
        put("z/", "・"); put("z.", "…"); put("z,", "‥"); put("z-", "〜"); put("zh", "←"); put("zj", "↓"); put("zk", "↑")
        put("zl", "→"); put("z[", "『"); put("z]", "』")
        TABLE = t
        val pre = HashSet<String>()
        for (k in t.keys) for (i in 1 until k.length) pre.add(k.substring(0, i))
        PREFIXES = pre
        val rev = HashMap<String, String>()
        for ((k, v) in t) if (v !in rev || k.length < rev[v]!!.length) rev[v] = k
        rev["ん"] = "n"
        REVERSE = rev
    }

    fun isPrefix(p: String) = p in PREFIXES

    /** Romaji spelling of some kana (approximate; used only to rebuild the "as typed" text). */
    fun romanize(kana: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < kana.length) {
            val two = if (i + 1 < kana.length) kana.substring(i, i + 2) else null
            val r2 = two?.let { REVERSE[it] }
            if (r2 != null) { sb.append(r2); i += 2; continue }
            val one = kana.substring(i, i + 1)
            sb.append(REVERSE[one] ?: one)
            i++
        }
        return sb.toString()
    }
}

/**
 * What is being typed in Japanese mode, before it goes into the text field: the kana so far plus
 * romaji letters that do not make a kana yet ("きょうはk"). Each kana piece remembers the letters
 * that made it, so the "as typed" candidate (e.g. "hello" typed in Japanese mode) can be offered.
 */
class JaComposer {
    private class Unit(var kana: String, var raw: String)

    private val units = ArrayList<Unit>()
    private val pending = StringBuilder()
    private var pendingRaw = StringBuilder()
    /** "nn" was just turned into ん and the second n was kept: a following n is ignored, a vowel uses it. */
    private var carriedN = false

    val isEmpty get() = units.isEmpty() && pending.isEmpty()

    /** Kana typed so far (no pending letters). */
    val kana: String get() { val sb = StringBuilder(); for (u in units) sb.append(u.kana); return sb.toString() }

    /** Letters waiting for more input, as shown (the reused n of "nn" is hidden). */
    val pendingShown: String get() = if (carriedN && pending.toString() == "n") "" else pending.toString()

    /** What the composing text shows: kana + pending letters. */
    val display: String get() = kana + pendingShown

    /** The letters as typed (for the "as typed" candidate). */
    val raw: String get() {
        val sb = StringBuilder(); for (u in units) sb.append(u.raw)
        return sb.append(pendingRaw).toString()
    }

    fun clear() { units.clear(); pending.setLength(0); pendingRaw.setLength(0); carriedN = false }

    private fun emit(kana: String, raw: String) { if (kana.isNotEmpty()) units.add(Unit(kana, raw)) }

    /** Appends text that is not romaji (digits, capital letters, symbols, kana) as it is. */
    fun appendLiteral(s: String) {
        flushPendingAsIs()
        for (ch in s) emit(ch.toString(), ch.toString())
    }

    /** Types one lowercase romaji character (or a mapped symbol like - , . [ ]). */
    fun type(ch: Char) {
        if (carriedN && pending.toString() == "n" && ch == 'n') { carriedN = false; pendingRaw.append(ch); return }
        pending.append(ch)
        pendingRaw.append(ch)
        resolve(false)
    }

    private fun resolve(final: Boolean) {
        while (pending.isNotEmpty()) {
            val p = pending.toString()
            val exact = JaRomaji.TABLE[p]
            val longer = JaRomaji.isPrefix(p)
            if (exact != null && !longer) {
                if (p == "nn") {
                    // ん, and keep an n so that "konnichiha" works; the raw "nn" goes with the ん
                    val raw = pendingRaw.toString()
                    emit("ん", raw.dropLast(1))
                    pending.setLength(0); pending.append('n')
                    pendingRaw.setLength(0); pendingRaw.append('n')
                    carriedN = true
                    return
                }
                emit(exact, pendingRaw.toString())
                pending.setLength(0); pendingRaw.setLength(0); carriedN = false
                return
            }
            if (longer && !final) return
            if (carriedN && p.length >= 2 && p[0] == 'n') {
                // the reused n of "nn" + a consonant: that n was only kept for a vowel, drop it
                pending.deleteCharAt(0); if (pendingRaw.isNotEmpty()) pendingRaw.deleteCharAt(0)
                carriedN = false
                continue
            }
            carriedN = false
            // longest exact prefix (e.g. a key that is also the start of a longer one)
            var cut = -1
            for (k in p.length - 1 downTo 1) if (JaRomaji.TABLE.containsKey(p.substring(0, k))) { cut = k; break }
            if (cut > 0) {
                emit(JaRomaji.TABLE[p.substring(0, cut)]!!, pendingRaw.substring(0, minOf(cut, pendingRaw.length)))
                pending.delete(0, cut); pendingRaw.delete(0, minOf(cut, pendingRaw.length))
                continue
            }
            val c0 = p[0]
            if (p.length >= 2 && c0 == 'n' && p[1] !in "aiueoy'n") {           // n + consonant = ん
                emit("ん", "n")
                pending.deleteCharAt(0); pendingRaw.deleteCharAt(0)
                continue
            }
            if (p.length >= 2 && c0 in "bcdfghjklmpqrstvwxyz" && (p[1] == c0 || (c0 == 't' && p[1] == 'c'))) {
                emit("っ", c0.toString())                                    // kk, tt, tch -> small tsu
                pending.deleteCharAt(0); pendingRaw.deleteCharAt(0)
                continue
            }
            if (final && p == "n") { emit("ん", "n"); pending.setLength(0); pendingRaw.setLength(0); return }
            // not romaji: keep the letter as it is
            emit(c0.toString(), c0.toString())
            pending.deleteCharAt(0); if (pendingRaw.isNotEmpty()) pendingRaw.deleteCharAt(0)
        }
    }

    /** Before converting or committing: a trailing n becomes ん, other letters stay letters. */
    fun flush() {
        if (carriedN && pending.toString() == "n") {
            units.lastOrNull()?.let { it.raw += pendingRaw.toString() }
            pending.setLength(0); pendingRaw.setLength(0); carriedN = false; return
        }
        resolve(true)
    }

    private fun flushPendingAsIs() {
        if (pending.isEmpty()) return
        flush()
    }

    /** Backspace: a pending letter, else the last kana character. */
    fun backspace() {
        if (pending.isNotEmpty()) {
            if (carriedN && pending.toString() == "n") {
                pending.setLength(0); pendingRaw.setLength(0); carriedN = false
                removeLastKana()
                return
            }
            pending.deleteCharAt(pending.length - 1)
            if (pendingRaw.isNotEmpty()) pendingRaw.deleteCharAt(pendingRaw.length - 1)
            return
        }
        removeLastKana()
    }

    private fun removeLastKana() {
        val u = units.lastOrNull() ?: return
        if (u.kana.length <= 1) { units.removeAt(units.size - 1); return }
        u.kana = u.kana.substring(0, u.kana.length - 1)
        u.raw = JaRomaji.romanize(u.kana)
    }

    /** Removes the first [n] kana characters (after part of the reading was committed). */
    fun dropKana(n: Int) {
        var left = n
        while (left > 0 && units.isNotEmpty()) {
            val u = units[0]
            if (u.kana.length <= left) { left -= u.kana.length; units.removeAt(0) }
            else { u.kana = u.kana.substring(left); u.raw = JaRomaji.romanize(u.kana); left = 0 }
        }
    }

    /** Replaces everything with [kana] (used when a candidate leaves part of the reading). */
    fun setKana(kana: String) { clear(); for (ch in kana) emit(ch.toString(), JaRomaji.romanize(ch.toString())) }
}
