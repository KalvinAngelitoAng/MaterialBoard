import com.materialboard.mbui.*
import com.nekokeys.keyboard.*

/** WordContext: which words the language model is shown (sentence starts, the 6-word window, typing and finishing words). */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    val isWord = { c: Char -> c.isLetterOrDigit() || c == '\'' || c == '\u2019' }
    fun ctxOf(text: String, partial: String = ""): List<String> {
        val c = WordContext(isWord); val t = text + partial; c.rebuild(t, text.length); return c.forModel()
    }
    check("empty field = sentence start", ctxOf("") == listOf("<s>"))
    check("one word, field start", ctxOf("hello ") == listOf("<s>", "hello"))
    check("two words", ctxOf("ayo kita ") == listOf("<s>", "ayo", "kita"))
    check("while typing the next word the partial word is not context", ctxOf("ayo kita ", "mak") == listOf("<s>", "ayo", "kita"))
    check("after a full stop a new sentence begins", ctxOf("I am here. ") == listOf("<s>"))
    check("question mark and new line also end a sentence", ctxOf("really? ") == listOf("<s>") && ctxOf("one\n") == listOf("<s>"))
    check("words after the full stop only", ctxOf("Hi there. See you ") == listOf("<s>", "see", "you"))
    check("comma does not end a sentence", ctxOf("yes, we ") == listOf("<s>", "yes", "we"))
    check("capitals are lowercased", ctxOf("Thank You ") == listOf("<s>", "thank", "you"))
    check("curly apostrophe is normalised", ctxOf("don\u2019t ") == listOf("<s>", "don't"))
    check("long sentence: last 6 words, no <s>", ctxOf("we should meet at the station and then go ") == listOf("meet", "at", "the", "station", "and", "then", "go").takeLast(6),
        "${ctxOf("we should meet at the station and then go ")}")
    check("exactly 6 words keeps <s>", ctxOf("a b c d e f ") == listOf("<s>", "a", "b", "c", "d", "e", "f"))
    check("7 words drops <s>", ctxOf("a b c d e f g ") == listOf("b", "c", "d", "e", "f", "g"))
    val cut = WordContext(isWord); val tt = "he said that we should meet at the station and then go home toge"; cut.rebuild(tt.takeLast(64), tt.takeLast(64).length - 4)
    check("cut-off text has no <s>", "<s>" !in cut.forModel(), "${cut.forModel()}")

    // pushing words as they are finished
    val c = WordContext(isWord)
    check("starts as a sentence start", c.forModel() == listOf("<s>"))
    c.push("ayo"); c.push("kita")
    check("push words", c.forModel() == listOf("<s>", "ayo", "kita"))
    c.push("")                                         // full stop
    check("sentence end resets", c.forModel() == listOf("<s>"))
    for (w in "a b c d e f g h i j".split(" ")) c.push(w)
    check("never more than 8 kept, no <s> afterwards", c.words.size == 8 && "<s>" !in c.forModel() && c.forModel().size == 6, "${c.words}")
    check("rebuild equals pushing", run { val r = WordContext(isWord); r.rebuild("ayo kita ", 9); val p = WordContext(isWord); p.push("ayo"); p.push("kita"); r.forModel() == p.forModel() })
    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    if (fails > 0) System.exit(1)
}
