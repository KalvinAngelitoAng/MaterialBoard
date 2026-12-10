import android.content.Context
import com.materialboard.mbui.*
import com.nekokeys.keyboard.*
import java.io.File
import kotlin.math.abs

/**
 * The small language model on the phone side (NekoLM.kt):
 *  - it computes the same numbers as the numpy reference that exported the file (tools/lm/nekolm_common.py);
 *  - caching does not change results, broken files are refused;
 *  - Predictor uses it to guess the next word, order completions and choose between corrections.
 * The model here is a toy trained on made-up sentences (tools/lm/make_toy_corpus.py), so only patterns it
 * has seen can be checked. Run from the project root.
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    val dir = "./tools/lm/testdata/"
    val lm = NekoLM.parse(File(dir + "toy_nekolm.bin").readBytes())
    check("model file loads", lm != null)
    if (lm == null) { println("1 FAILED"); System.exit(1); return }
    check("calibrated weights are read", lm.wCorrect > 0.0 && lm.wComplete > 0.0 && lm.lpOov < 0.0, "${lm.wCorrect} ${lm.wComplete} ${lm.lpOov} next=${lm.useNext}")

    // ---- same numbers as the numpy reference
    val lines = File(dir + "toy_fixtures.txt").readLines()
    var i = 0; var contexts = 0; var worst = 0f
    while (i + 3 < lines.size + 0 && lines[i].startsWith("CTX")) {
        val ctx = lines[i].removePrefix("CTX ").split(' ')
        val hid = lines[i + 1].removePrefix("H ").split(' ').map { it.toFloat() }
        val logits = lines[i + 2].removePrefix("L ").split(' ').map { it.split(':').let { p -> p[0].toInt() to p[1].toFloat() } }
        val top = lines[i + 3].removePrefix("TOP ").split(' ')
        val h = lm.debugHidden(ctx)
        for (k in hid.indices) worst = maxOf(worst, abs(h[k] - hid[k]))
        for ((id, v) in logits) worst = maxOf(worst, abs(lm.debugLogit(ctx, id) - v))
        val mine = lm.context(ctx).top(5).map { it.first }
        check("top 5 words after [${ctx.joinToString(" ")}] match the reference", mine == top, "$mine vs $top")
        contexts++; i += 4
    }
    check("checked $contexts contexts", contexts >= 5)
    check("hidden state and scores equal the reference (largest difference $worst)", worst < 2e-3f)

    // ---- caching must not change anything
    val a = listOf("<s>", "ayo", "kita")
    val first = lm.debugLogit(a, 7)
    lm.context(listOf("<s>", "ayo"))                       // cached prefix: one more step only
    check("incremental state equals state from scratch", abs(lm.debugLogit(a, 7) - first) < 1e-6f)
    check("same context gives the same object", lm.context(a) === lm.context(a))
    check("empty context is the sentence start", lm.context(emptyList()).top(3) == lm.context(listOf("<s>")).top(3))
    check("log probabilities add up to about 1",
        (0 until 83).sumOf { Math.exp(lm.context(a).logProb(lm.wordAt(it))) }.let { abs(it - 1.0) < 1e-3 }, "")
    check("unknown word gets the out-of-vocabulary value", lm.context(a).logProb("zzzzqq") == lm.lpOov)

    // ---- broken files
    val bytes = File(dir + "toy_nekolm.bin").readBytes()
    check("empty file refused", NekoLM.parse(ByteArray(0)) == null)
    check("wrong magic refused", NekoLM.parse(bytes.copyOf().also { it[0] = 'X'.code.toByte() }) == null)
    check("truncated file refused", NekoLM.parse(bytes.copyOf(bytes.size / 2)) == null)
    check("random bytes refused", NekoLM.parse(ByteArray(5000) { (it * 31).toByte() }) == null)

    // ---- Predictor with the model
    fun words(p: String) = File("./board/src/main/assets/$p").readLines().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    fun dictOf(ws: List<String>): Predictor.Dict { val m = LinkedHashMap<String, Int>(); var r = 0; for (w in ws) { r++; m[w] = 1_000_000 / (r + 9) }; return Predictor.Dict(m) }
    val ctor = Predictor::class.java.getDeclaredConstructor(Context::class.java).also { it.isAccessible = true }
    val pr = ctor.newInstance(null)
    Predictor::class.java.getDeclaredField("dicts").also { it.isAccessible = true }.set(pr, listOf(dictOf(words("words_en.txt")), dictOf(words("words_id.txt"))))
    val ctx = listOf("<s>", "ayo", "kita")

    val without = pr.suggest("", "kita", 2, 3, ctx)
    pr.lm = lm
    val with = pr.suggest("", "kita", 2, 3, ctx)
    check("next word after 'ayo kita': makan is suggested", "makan" in with, "with=$with without=$without")
    check("the model changes the guesses", with != without)
    check("completion 'ma' after 'ayo kita': makan first", pr.suggest("ma", "kita", 2, 3, ctx).firstOrNull() == "makan", "${pr.suggest("ma", "kita", 2, 3, ctx)}")
    check("typo 'makn' after 'ayo kita' becomes makan", pr.rank("makn", "kita", 2, ctx).firstOrNull()?.word == "makan", pr.rank("makn", "kita", 2, ctx).take(3).joinToString { it.word })
    val en = listOf("<s>", "i", "want", "to")
    check("English: after 'i want to' the model offers go or eat", pr.suggest("", "to", 2, 3, en).any { it == "go" || it == "eat" || it == "drink" || it == "see" }, "${pr.suggest("", "to", 2, 3, en)}")
    pr.lm = null
    check("without context nothing changes", run { pr.lm = lm; val x = pr.suggest("ma", "", 2, 3); pr.lm = null; x == pr.suggest("ma", "", 2, 3) })
    check("without a model results are the old ones", pr.suggest("", "kita", 2, 3, ctx) == without)

    // ---- personal words are not pushed down
    pr.lm = lm
    pr.learn("kita", "mauku"); pr.learn("kita", "mauku"); pr.accept("mauku")
    check("a word you taught the keyboard is still offered", "mauku" in pr.suggest("mau", "kita", 2, 5, ctx), "${pr.suggest("mau", "kita", 2, 5, ctx)}")

    // ---- speed (information only)
    val long = listOf("we", "should", "meet", "at", "the", "station")
    val t0 = System.nanoTime(); repeat(50) { lm.context(listOf("w$it") + long) }; val ms = (System.nanoTime() - t0) / 50e6
    println(String.format("INFO  new context of 7 words: %.2f ms on this computer (toy size: hidden 64)", ms))
    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    if (fails > 0) System.exit(1)
}
