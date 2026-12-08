package com.materialvault.gen

import java.security.SecureRandom
import kotlin.math.ln

/**
 * Password and passphrase generator. Every choice is SecureRandom.nextInt(bound), which is unbiased (rejection
 * sampling inside the JDK), so each character / word is uniform over its set.
 */
class Generator(private val rng: SecureRandom = SecureRandom()) {

    companion object {
        const val LOWER = "abcdefghijklmnopqrstuvwxyz"
        const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        const val DIGITS = "0123456789"
        /** Symbols that every keyboard (and every website) accepts; no quotes, backslash or space. */
        const val SYMBOLS = "!@#\$%^&*()-_=+[]{};:,.?/~"
        const val MIN_LEN = 8
        const val MAX_LEN = 64

        fun bits(poolSize: Int, count: Int): Double = if (poolSize <= 1) 0.0 else count * ln(poolSize.toDouble()) / ln(2.0)
    }

    fun pool(lower: Boolean, upper: Boolean, digits: Boolean, symbols: Boolean): String =
        (if (lower) LOWER else "") + (if (upper) UPPER else "") + (if (digits) DIGITS else "") + (if (symbols) SYMBOLS else "")

    /**
     * Random password of [length] (8..64). With [requireEach], a password missing one of the chosen sets is thrown away
     * and drawn again (rejection keeps every character uniform within its set, unlike "insert one digit somewhere").
     */
    fun password(length: Int, lower: Boolean = true, upper: Boolean = true, digits: Boolean = true, symbols: Boolean = true,
                 requireEach: Boolean = true): String {
        require(length in MIN_LEN..MAX_LEN) { "length must be $MIN_LEN..$MAX_LEN" }
        val sets = listOfNotNull(LOWER.takeIf { lower }, UPPER.takeIf { upper }, DIGITS.takeIf { digits }, SYMBOLS.takeIf { symbols })
        require(sets.isNotEmpty()) { "choose at least one character set" }
        val all = sets.joinToString("")
        val buf = CharArray(length)
        while (true) {
            for (i in 0 until length) buf[i] = all[rng.nextInt(all.length)]
            if (!requireEach || sets.all { s -> buf.any { it in s } }) return String(buf).also { buf.fill(' ') }
        }
    }

    /** [count] words (4..8) from [words], joined by [sep]; optional capital first letters and one digit in a random word. */
    fun passphrase(words: List<String>, count: Int, sep: String = "-", capitalize: Boolean = false, digit: Boolean = false): String {
        require(count in 4..8) { "4..8 words" }
        require(words.size >= 1024) { "word list too small" }
        val picked = MutableList(count) { words[rng.nextInt(words.size)] }
        if (capitalize) for (i in picked.indices) picked[i] = picked[i].replaceFirstChar { it.uppercaseChar() }
        if (digit) { val i = rng.nextInt(count); picked[i] = picked[i] + rng.nextInt(10) }
        return picked.joinToString(sep)
    }

    /** Entropy of what [password] produces with these settings (not counting the rejection step, which removes < 1 bit). */
    fun passwordBits(length: Int, lower: Boolean, upper: Boolean, digits: Boolean, symbols: Boolean) =
        bits(pool(lower, upper, digits, symbols).length, length)

    /** Capitalising every word adds nothing (it is not random); one random digit in a random word adds log2(count * 10). */
    fun passphraseBits(listSize: Int, count: Int, digit: Boolean) =
        bits(listSize, count) + (if (digit) bits(count, 1) + bits(10, 1) else 0.0)
}
