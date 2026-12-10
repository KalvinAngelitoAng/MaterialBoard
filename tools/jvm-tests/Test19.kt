import android.content.Context
import android.content.ContextWrapper
import com.materialboard.mbui.*
import com.nekokeys.keyboard.*
import java.io.File

class FakeCtx19(private val dir: File) : ContextWrapper(null) {
    override fun getFilesDir(): File = dir
    override fun getApplicationContext(): Context = this
}

/** android.jar only has stubs whose constructors throw, so the object is made without running a constructor. */
fun fake19(dir: File): Context {
    val f = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").also { it.isAccessible = true }
    val u = f.get(null) as sun.misc.Unsafe
    val c = u.allocateInstance(FakeCtx19::class.java) as FakeCtx19
    FakeCtx19::class.java.getDeclaredField("dir").also { it.isAccessible = true }.set(c, dir)
    return c
}

/** Viewing and editing the learned data: list, delete (words / pairs), block, unblock, add by hand, persistence. */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    fun dictOf(path: String): Predictor.Dict {
        val m = LinkedHashMap<String, Int>(); var rank = 0
        for (l in File(path).readLines()) { val w = l.trim().lowercase(); if (w.isEmpty()) continue; rank++; m[w] = 1_000_000 / (rank + 9) }
        return Predictor.Dict(m)
    }
    val assets = "./board/src/main/assets/"
    val en = dictOf(assets + "words_en.txt"); val id = dictOf(assets + "words_id.txt")
    val pc = Predictor::class.java.getDeclaredConstructor(Context::class.java).also { it.isAccessible = true }
    val dfield = Predictor::class.java.getDeclaredField("dicts").also { it.isAccessible = true }
    val loadUser = Predictor::class.java.getDeclaredMethod("loadUser").also { it.isAccessible = true }
    fun newP(dir: File): Predictor {
        val p = pc.newInstance(fake19(dir)); dfield.set(p, listOf(en, id)); return p
    }
    fun reload(dir: File): Predictor { val p = newP(dir); synchronized(p) { loadUser.invoke(p) }; return p }
    fun tmp() = File(System.getProperty("java.io.tmpdir"), "nk19-" + System.nanoTime()).also { it.mkdirs() }

    // sample data: two typos (zzqx, qwzk), one real new word (nekoo), pairs among dictionary words and typos
    fun filled(d: File): Predictor {
        val p = newP(d)
        repeat(5) { p.learn("hello", "zzqx"); p.learn("zzqx", "world"); p.learn("saya", "makan") }
        repeat(2) { p.learn("saya", "qwzk") }
        repeat(8) { p.learn("selamat", "nekoo") }
        p.learn("ini", "nekoo")
        return p
    }

    // 1) listing
    run {
        val p = filled(tmp())
        val w = p.learnedWords().toMap()
        check("learnedWords lists words the dictionary does not know", w.keys == setOf("zzqx", "qwzk", "nekoo"), "$w")
        check("learnedWords carries the counts", w["zzqx"] == 5 && w["qwzk"] == 2 && w["nekoo"] == 9, "$w")
        val pr = p.learnedPairs()
        check("learnedPairs matches stats().pairs", pr.size == p.stats().pairs, "${pr.size} vs ${p.stats().pairs}")
        check("learnedPairs has dictionary-word pairs", pr.any { it.prev == "saya" && it.next == "makan" && it.count == 5 })
        check("nothing blocked at the start", p.blockedWords().isEmpty())
    }

    // 2) delete a word: gone from list AND from every pair that mentions it (as first or second word)
    run {
        val p = filled(tmp())
        val before = p.learnedPairs().size
        val n = p.deleteWords(listOf("zzqx"), block = false)
        check("deleteWords returns how many words were removed", n == 1)
        check("word removed", "zzqx" !in p.learnedWords().map { it.first })
        check("pairs with the word as follower removed", p.learnedPairs().none { it.next == "zzqx" })
        check("pairs with the word as first word removed", p.learnedPairs().none { it.prev == "zzqx" })
        check("other data untouched", p.learnedPairs().any { it.prev == "saya" && it.next == "makan" } && p.learnedWords().size == 2)
        check("pair counter stays consistent", p.stats().pairs == p.learnedPairs().size && p.stats().pairs == before - 2, "${p.stats().pairs}")
        check("without block the word can be learned again", run { p.learn("hello", "zzqx"); "zzqx" in p.learnedWords().map { it.first } })
    }

    // 3) delete + block: never learned again, in any way
    run {
        val p = filled(tmp())
        p.deleteWords(listOf("qwzk"), block = true)
        check("blocked word listed", p.blockedWords() == listOf("qwzk"))
        p.learn("saya", "qwzk"); p.accept("qwzk"); p.learn("qwzk", "makan")
        check("learn() ignores a blocked word", "qwzk" !in p.learnedWords().map { it.first })
        check("no pair with a blocked word is created", p.learnedPairs().none { it.prev == "qwzk" || it.next == "qwzk" })
        check("blocked word is not 'known' (so autocorrect still treats it as a typo)", !p.isKnown("qwzk"))
        p.learn("qwzk", "nekoo")
        check("a blocked word as previous word does not create pairs", p.learnedPairs().none { it.prev == "qwzk" })
        check("unrelated words keep learning", run { p.learn("good", "morning"); p.learnedPairs().any { it.prev == "good" } })
    }

    // 4) persistence: deletions and the block list survive save -> reload
    run {
        val d = tmp(); val p = filled(d)
        p.deleteWords(listOf("zzqx", "qwzk"), block = true)
        p.deletePairs(listOf("saya" to "makan"))
        p.saveBlocking()
        val r = reload(d)
        check("reload: deleted words stay deleted", r.learnedWords().map { it.first } == listOf("nekoo"), "${r.learnedWords()}")
        check("reload: block list kept", r.blockedWords() == listOf("qwzk", "zzqx"), "${r.blockedWords()}")
        check("reload: deleted pair stays deleted", r.learnedPairs().none { it.prev == "saya" })
        check("reload: blocked word still not learned", run { r.learn("saya", "qwzk"); "qwzk" !in r.learnedWords().map { it.first } })
        check("saved file has no tmp leftover", !File(d, "userdata.v2.tmp").exists())
        val txt = File(d, "userdata.v2").readText()
        check("file keeps the v2 header and an X line per blocked word", txt.startsWith("H\t2\t") && txt.lines().count { it.startsWith("X\t") } == 2)
    }

    // 5) deleting everything leaves a valid, empty file
    run {
        val d = tmp(); val p = filled(d)
        p.deleteWords(p.learnedWords().map { it.first }, block = false)
        p.deletePairs(p.learnedPairs().map { it.prev to it.next })
        p.saveBlocking()
        val r = reload(d)
        check("everything deleted -> empty after reload", r.learnedWords().isEmpty() && r.learnedPairs().isEmpty() && r.stats().pairs == 0)
    }

    // 6) single pair deletion
    run {
        val p = filled(tmp())
        val n = p.deletePairs(listOf("saya" to "makan", "nope" to "nada"))
        check("deletePairs counts only real pairs", n == 1)
        check("the other pair of the same first word stays", p.learnedPairs().any { it.prev == "saya" && it.next == "qwzk" })
        p.deletePairs(listOf("selamat" to "nekoo"))
        check("an emptied first word disappears", p.learnedPairs().none { it.prev == "selamat" })
        check("the word itself is not touched by deleting its pair", "nekoo" in p.learnedWords().map { it.first })
        check("pair counter consistent", p.stats().pairs == p.learnedPairs().size)
    }

    // 7) unblock and add by hand
    run {
        val p = filled(tmp())
        p.deleteWords(listOf("qwzk"), block = true)
        check("unblock returns count", p.unblock(listOf("qwzk", "never-blocked")) == 1)
        check("block list empty after unblock", p.blockedWords().isEmpty())
        p.learn("saya", "qwzk")
        check("learned again after unblock", "qwzk" in p.learnedWords().map { it.first })
        check("addWord adds a usable word", p.addWord("  Wkwkland ") == 0 && p.learnedWords().toMap()["wkwkland"] == 3)
        check("an added word counts as known (>= 2)", p.isKnown("wkwkland"))
        check("addWord refuses dictionary words", p.addWord("hello") == 2)
        check("addWord refuses digits / spaces / too short", p.addWord("abc1") == 1 && p.addWord("two words") == 1 && p.addWord("a") == 1 && p.addWord("") == 1)
        p.deleteWords(listOf("wkwkland"), block = true)
        check("addWord lifts a block", p.addWord("wkwkland") == 0 && p.blockedWords().isEmpty())
    }

    // 8) clearAll also forgets the block list; old files and unknown lines still load
    run {
        val d = tmp(); val p = filled(d)
        p.deleteWords(listOf("qwzk"), block = true); p.saveBlocking()
        p.clearAll()
        check("clearAll empties words, pairs and the block list", p.learnedWords().isEmpty() && p.learnedPairs().isEmpty() && p.blockedWords().isEmpty())
        File(d, "userdata.v2").writeText("H\t2\t10\nW\tabcd\t4\nB\tsaya\tmakan\t3\nX\tbad\nZ\tfuture\tline\nX\n")
        val r = reload(d)
        check("a file with X and unknown lines loads", r.learnedWords().toMap() == mapOf("abcd" to 4) && r.learnedPairs().size == 1 && r.blockedWords() == listOf("bad"))
    }

    // 9) block list is bounded
    run {
        val p = newP(tmp())
        val many = (0 until 2600).map { "zq" + ('a' + it % 26) + ('a' + (it / 26) % 26) + ('a' + (it / 676) % 26) }
        for (w in many) { p.learn("", w) }
        p.deleteWords(many, block = true)
        check("block list never exceeds its cap", p.blockedWords().size == 2000, "${p.blockedWords().size}")
    }

    // 10) thread safety: the keyboard keeps learning while the screen edits
    run {
        val p = newP(tmp()); val stop = java.util.concurrent.atomic.AtomicBoolean(false); var err: Throwable? = null
        val t = Thread { try { var i = 0; while (!stop.get()) { p.learn("hello", "zq" + ('a' + i % 26) + ('a' + (i / 26) % 26)); i++ } } catch (e: Throwable) { err = e } }
        t.start()
        for (k in 0 until 300) {
            val ws = p.learnedWords().map { it.first }.take(5); p.deleteWords(ws, block = k % 2 == 0)
            p.deletePairs(p.learnedPairs().take(3).map { it.prev to it.next })
        }
        stop.set(true); t.join()
        check("no exception while learning and deleting concurrently", err == null, "$err")
        check("counters still consistent afterwards", p.stats().pairs == p.learnedPairs().size && p.stats().words == p.learnedWords().size)
    }

    // 11) awaitReady (the data screen waits for the background load)
    run {
        val d = tmp()
        val p = Predictor.get(fake19(d))
        check("awaitReady returns once loading is done", p.awaitReady(5000))
    }

    println(if (fails == 0) "ALL PASS" else "$fails FAILED")
    System.exit(if (fails == 0) 0 else 1)
}
