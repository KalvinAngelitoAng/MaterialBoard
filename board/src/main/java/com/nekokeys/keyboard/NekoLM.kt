package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.tanh

/**
 * A small word-level language model (one GRU layer, about 2M numbers stored as int8) that runs on the phone.
 * Given the words before the cursor it says how likely each vocabulary word is to come next. The keyboard uses that
 * to re-rank suggestions and corrections; every other part keeps working without it (no file = no model).
 *
 * The file is made by tools/lm/export_lm.py. Weights are int8 with one scale per row; the maths is the PyTorch GRU:
 *   r = sigmoid(x Wr + bxr + h Ur + bhr)   z = sigmoid(x Wz + bxz + h Uz + bhz)
 *   n = tanh(x Wn + bxn + r * (h Un + bhn))   h' = (1 - z) * n + z * h
 * Logit of word v = emb[v] . (proj h + pb) + ob[v]   (the embedding table is shared with the input).
 *
 * Thread-safe: every public call is synchronized (Predictor already serialises its calls).
 */
class NekoLM private constructor(
    private val vocab: Array<String>,
    private val V: Int, private val E: Int, private val H: Int,
    private val embQ: ByteArray, private val embS: FloatArray,
    private val wxQ: ByteArray, private val wxS: FloatArray,      // (3H x E)
    private val whQ: ByteArray, private val whS: FloatArray,      // (3H x H)
    private val prQ: ByteArray, private val prS: FloatArray,      // (E x H)
    private val bx: FloatArray, private val bh: FloatArray, private val pb: FloatArray, private val ob: FloatArray,
    /** How strongly the model re-orders corrections / completions (chosen by calibration, 0 = ignore the model). */
    val wCorrect: Double, val wComplete: Double,
    /** Log probability given to a word the model does not know. */
    val lpOov: Double,
    /** False when calibration found the model no better than the most common words at guessing the next word. */
    val useNext: Boolean
) {
    private val index = HashMap<String, Int>(V * 2).also { m -> vocab.forEachIndexed { i, w -> m[w] = i } }

    private val states = object : LinkedHashMap<String, FloatArray>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, FloatArray>?) = size > 64
    }
    private val contexts = object : LinkedHashMap<String, Ctx>(24, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Ctx>?) = size > 24
    }

    /** What the model thinks after reading some words. The 16K scores are computed once, when first needed. */
    inner class Ctx internal constructor(internal val state: FloatArray) {
        private var logits: FloatArray? = null
        private var logZ = 0f

        private fun ensure(): FloatArray {
            logits?.let { return it }
            val l = computeLogits(state)
            var m = l[0]
            for (x in l) if (x > m) m = x
            var s = 0.0
            for (x in l) s += exp((x - m).toDouble())
            logZ = m + ln(s).toFloat()
            logits = l
            return l
        }

        /** log P(word | context); [lpOov] for words outside the model's vocabulary. */
        fun logProb(word: String): Double {
            val id = index[word] ?: return lpOov
            val l = ensure()
            return (l[id] - logZ).toDouble()
        }

        /** The [n] most likely real words (never <pad>, <unk>, <s>), best first, with their log probability. */
        fun top(n: Int): List<Pair<String, Double>> {
            val l = ensure()
            val ids = IntArray(n) { -1 }
            val sc = FloatArray(n) { Float.NEGATIVE_INFINITY }
            for (v in 3 until V) {
                val x = l[v]
                if (x <= sc[n - 1]) continue
                var k = n - 1
                while (k > 0 && sc[k - 1] < x) { sc[k] = sc[k - 1]; ids[k] = ids[k - 1]; k-- }
                sc[k] = x; ids[k] = v
            }
            return (0 until n).filter { ids[it] >= 0 }.map { vocab[ids[it]] to (sc[it] - logZ).toDouble() }
        }
    }

    fun knows(word: String) = index.containsKey(word)

    /**
     * The model's view after the words in [words] (oldest first; "<s>" marks a sentence start).
     * States of every prefix are cached, so adding one more word costs a single GRU step.
     */
    @Synchronized fun context(words: List<String>): Ctx {
        val toks = if (words.isEmpty()) listOf("<s>") else words
        val key = toks.joinToString(" ")
        contexts[key]?.let { return it }
        var h = FloatArray(H)
        var start = 0
        for (k in toks.size downTo 1) {
            val s = states[toks.subList(0, k).joinToString(" ")]
            if (s != null) { h = s; start = k; break }
        }
        for (i in start until toks.size) {
            h = step(h, index[toks[i]] ?: UNK_ID)
            states[toks.subList(0, i + 1).joinToString(" ")] = h
        }
        return Ctx(h).also { contexts[key] = it }
    }

    // ---------------------------------------------------------------- maths

    private fun dot(q: ByteArray, off: Int, x: FloatArray, n: Int): Float {
        var s = 0f
        for (j in 0 until n) s += q[off + j] * x[j]
        return s
    }

    private fun sigmoid(x: Float) = 1f / (1f + exp(-x))

    private fun step(h: FloatArray, tok: Int): FloatArray {
        val x = FloatArray(E) { embQ[tok * E + it] * embS[tok] }
        val g = FloatArray(3 * H)
        val gh = FloatArray(3 * H)
        for (r in 0 until 3 * H) {
            g[r] = wxS[r] * dot(wxQ, r * E, x, E) + bx[r]
            gh[r] = whS[r] * dot(whQ, r * H, h, H) + bh[r]
        }
        val out = FloatArray(H)
        for (k in 0 until H) {
            val r = sigmoid(g[k] + gh[k])
            val z = sigmoid(g[H + k] + gh[H + k])
            val n = tanh(g[2 * H + k] + r * gh[2 * H + k])
            out[k] = (1f - z) * n + z * h[k]
        }
        return out
    }

    private fun computeLogits(h: FloatArray): FloatArray {
        val e = FloatArray(E) { prS[it] * dot(prQ, it * H, h, H) + pb[it] }
        return FloatArray(V) { embS[it] * dot(embQ, it * E, e, E) + ob[it] }
    }

    /** For tests: the hidden state's first values and the logit of word [id] after [words]. */
    @Synchronized fun debugHidden(words: List<String>): FloatArray = context(words).state
    @Synchronized fun debugLogit(words: List<String>, id: Int): Float = computeLogits(context(words).state)[id]
    fun wordAt(id: Int) = vocab[id]

    companion object {
        private const val UNK_ID = 1

        /** Loads assets/nekolm.bin; null when the file is missing or unreadable (the keyboard then works as before). */
        fun load(ctx: Context): NekoLM? = try {
            ctx.applicationContext.assets.open("nekolm.bin").use { parse(it.readBytes()) }
        } catch (e: Exception) { null }

        private fun number(meta: String, key: String, default: Double): Double =
            Regex("\"" + key + "\"\\s*:\\s*(-?[0-9.eE+-]+)").find(meta)?.groupValues?.get(1)?.toDoubleOrNull() ?: default

        fun parse(bytes: ByteArray): NekoLM? = try {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4).also { b.get(it) }
            if (String(magic, Charsets.US_ASCII) != "NKLM" || b.int != 1) null
            else {
                val v = b.int; val e = b.int; val h = b.int; b.int
                val meta = ByteArray(b.int).also { b.get(it) }.toString(Charsets.UTF_8)
                val words = ByteArray(b.int).also { b.get(it) }.toString(Charsets.UTF_8).split('\n').toTypedArray()
                if (words.size != v) null
                else {
                    fun q(rows: Int, cols: Int): Pair<FloatArray, ByteArray> {
                        val s = FloatArray(rows).also { b.asFloatBuffer().get(it); b.position(b.position() + 4 * rows) }
                        val d = ByteArray(rows * cols).also { b.get(it) }
                        return s to d
                    }
                    fun vec(n: Int) = FloatArray(n).also { b.asFloatBuffer().get(it); b.position(b.position() + 4 * n) }
                    val emb = q(v, e); val wx = q(3 * h, e); val wh = q(3 * h, h); val pr = q(e, h)
                    val bx = vec(3 * h); val bh = vec(3 * h); val pb = vec(e); val ob = vec(v)
                    NekoLM(words, v, e, h, emb.second, emb.first, wx.second, wx.first, wh.second, wh.first,
                        pr.second, pr.first, bx, bh, pb, ob,
                        max(0.0, number(meta, "lmWCorrect", 0.0)), max(0.0, number(meta, "lmWComplete", 0.0)),
                        number(meta, "lpOov", -14.0), number(meta, "lmNext", 1.0) > 0.5)
                }
            }
        } catch (e: Exception) { null }
    }
}
