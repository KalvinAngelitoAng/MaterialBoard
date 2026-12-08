import com.materialvault.gen.*
import java.io.File
import java.security.SecureRandom

/**
 * materialVault M6: password generator (uniform characters by chi-square, length and sets as asked, passphrases) and
 * the master-password strength meter.
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    val g = Generator(SecureRandom())
    fun chi2(counts: IntArray): Double { val total = counts.sum().toDouble(); val e = total / counts.size; return counts.sumOf { (it - e) * (it - e) / e } }
    /** Chi-square critical value at p = 0.001 (Wilson-Hilferty); a correct generator fails about 1 run in 1000. */
    fun crit(df: Int): Double { val k = 2.0 / (9.0 * df); val z = 3.0902; return df * Math.pow(1 - k + z * Math.sqrt(k), 3.0) }

    // ---- raw sampler: every character of the pool equally likely
    val pool = g.pool(true, true, true, true)
    val counts = IntArray(pool.length)
    repeat(20_000) { g.password(20, requireEach = false).forEach { counts[pool.indexOf(it)]++ } }
    val df = pool.length - 1
    val x = chi2(counts)
    check("uniform over all ${pool.length} characters (chi-square, 400k chars)", x < crit(df), "chi2=%.1f df=$df crit=%.1f".format(x, crit(df)))
    check("every character appears", counts.all { it > 0 })

    // ---- with requireEach the rejection step keeps characters uniform inside each set
    val c2 = IntArray(pool.length)
    repeat(20_000) { g.password(12).forEach { c2[pool.indexOf(it)]++ } }
    for ((name, set) in listOf("lower" to Generator.LOWER, "upper" to Generator.UPPER, "digits" to Generator.DIGITS, "symbols" to Generator.SYMBOLS)) {
        val sub = IntArray(set.length) { c2[pool.indexOf(set[it])] }
        val d = set.length - 1
        val v = chi2(sub)
        check("requireEach: uniform within $name", v < crit(d), "chi2=%.1f df=$d crit=%.1f".format(v, crit(d)))
    }

    // ---- length and sets
    var allOk = true
    for (len in listOf(8, 9, 16, 33, 64)) for (mask in 1..15) {
        val lo = mask and 1 != 0; val up = mask and 2 != 0; val di = mask and 4 != 0; val sy = mask and 8 != 0
        repeat(30) {
            val p = g.password(len, lo, up, di, sy)
            if (p.length != len) allOk = false
            if (!p.all { c -> (lo && c in Generator.LOWER) || (up && c in Generator.UPPER) || (di && c in Generator.DIGITS) || (sy && c in Generator.SYMBOLS) }) allOk = false
            if ((lo && p.none { it in Generator.LOWER }) || (up && p.none { it in Generator.UPPER }) || (di && p.none { it in Generator.DIGITS }) || (sy && p.none { it in Generator.SYMBOLS })) allOk = false
        }
    }
    check("length and character sets always as requested (5 lengths x 15 set combos x 30)", allOk)
    check("length outside 8..64 refused", runCatching { g.password(7) }.isFailure && runCatching { g.password(65) }.isFailure)
    check("no character set refused", runCatching { g.password(12, false, false, false, false) }.isFailure)
    check("100k passwords of 16 chars never repeat", HashSet<String>().let { s -> (1..100_000).all { s.add(g.password(16)) } })
    check("bits: 20 chars from 87 = ~128.8", Math.abs(g.passwordBits(20, true, true, true, true) - 128.85) < 0.1, "%.2f".format(g.passwordBits(20, true, true, true, true)))

    // ---- passphrases
    val words = File("vault/src/main/assets/wordlist.txt").readLines().filter { it.isNotBlank() }
    check("word list has 4096 unique words of 4-8 letters", words.size == 4096 && words.toSet().size == 4096 && words.all { Regex("[a-z]{4,8}").matches(it) })
    val pp = g.passphrase(words, 5)
    check("passphrase has 5 words from the list", pp.split('-').let { it.size == 5 && it.all { w -> w in words } }, pp)
    val cap = g.passphrase(words, 6, sep = " ", capitalize = true, digit = true)
    check("capitalize + digit options", cap.split(' ').size == 6 && cap.split(' ').all { it[0].isUpperCase() } && cap.count { it.isDigit() } == 1, cap)
    val wc = IntArray(words.size); val idx = words.withIndex().associate { it.value to it.index }
    repeat(100_000) { g.passphrase(words, 4).split('-').forEach { wc[idx[it]!!]++ } }
    val xw = chi2(wc); val dfw = words.size - 1
    check("words uniform (chi-square over 400k picks)", xw < crit(dfw), "chi2=%.0f df=$dfw crit=%.0f".format(xw, crit(dfw)))
    check("bits: 5 words = 60", Math.abs(g.passphraseBits(4096, 5, false, false) - 60.0) < 1e-9)

    // ---- strength meter
    val st = Strength(words)
    fun s(p: String) = st.estimate(p.toCharArray())
    val weak = listOf("password", "Password1!", "P@ssw0rd2024", "123456789", "qwertyuiop", "sayangku", "bismillah123", "aaaaaaaaaaaa", "abcdefgh12345", "Indonesia2025!")
    for (w in weak) check("weak: '$w'", !s(w).acceptableMaster, "%.0f bits, %s".format(s(w).bits, s(w).label))
    val strong = listOf(g.password(16), g.password(20), "kucing-oren-makan-tahu-lagi", g.passphrase(words, 5), "Gn7#qPz!w2Lr9vXe")
    for (w in strong) check("strong: '$w'", s(w).acceptableMaster, "%.0f bits, %s".format(s(w).bits, s(w).label))
    check("empty is score 0", s("").score == 0)
    check("longer random is never weaker", s(g.password(32)).bits >= s(g.password(16)).bits - 1)

    println(if (fails == 0) "ALL GENERATOR TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
