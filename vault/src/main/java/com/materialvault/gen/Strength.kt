package com.materialvault.gen

import kotlin.math.ln

/**
 * A small, honest strength estimate for the master password (no zxcvbn: no dependencies). It walks the password and
 * charges each piece what an attacker would pay to guess it:
 *   - a dictionary word (common passwords, the Indonesian word list, l33t spelling undone): ~12 bits plus a little
 *     for capitals / substitutions,
 *   - a run of 3+ repeated, sequential (abc, 123, 987) or keyboard-row (qwerty, asdf) characters: almost nothing,
 *   - a year 1950-2039 or a date-like digit block: ~7 bits,
 *   - anything else: log2 of the character pool.
 * Score 0..4. The plan's minimum for a master password is "kuat" (score 3, about 60 bits or more).
 */
class Strength(dictionary: Collection<String>) {
    private val dict: Set<String> = (dictionary.map { it.lowercase() } + COMMON).filter { it.length >= 3 }.toHashSet()
    private val maxWord = dict.maxOfOrNull { it.length } ?: 0

    class Result(val bits: Double, val score: Int) {
        val label get() = LABELS[score]
        val acceptableMaster get() = score >= MIN_MASTER_SCORE
    }

    companion object {
        const val MIN_MASTER_SCORE = 3
        val LABELS = arrayOf("Sangat lemah", "Lemah", "Cukup", "Kuat", "Sangat kuat")
        private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "1234567890", "abcdefghijklmnopqrstuvwxyz")
        private val LEET = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i')
        /** Passwords that appear in every breach list, plus Indonesian favourites. */
        val COMMON = listOf(
            "password", "passw0rd", "123456", "12345678", "123456789", "qwerty", "qwertyuiop", "iloveyou", "admin", "welcome",
            "letmein", "monkey", "dragon", "football", "baseball", "master", "shadow", "superman", "batman", "princess",
            "sunshine", "abc123", "trustno1", "starwars", "whatever", "freedom", "hello", "secret", "login", "access",
            "sayang", "sayangku", "cinta", "cintaku", "bismillah", "indonesia", "rahasia", "sandi", "katasandi", "doraemon",
            "jakarta", "bandung", "surabaya", "persija", "persib", "arema", "garuda", "merdeka", "alhamdulillah", "kucing",
            "anjing", "bunga", "mawar", "melati", "matahari", "bintang", "rembulan", "pelangi", "samsung", "xiaomi",
            "android", "google", "facebook", "instagram", "whatsapp", "shopee", "tokopedia", "gojek", "grab", "bca", "mandiri")
        fun log2(x: Double) = ln(x) / ln(2.0)
    }

    fun estimate(pw: CharArray): Result {
        val n = pw.size
        if (n == 0) return Result(0.0, 0)
        var lower = false; var upper = false; var digit = false; var sym = false; var other = false
        for (c in pw) when {
            c in 'a'..'z' -> lower = true
            c in 'A'..'Z' -> upper = true
            c in '0'..'9' -> digit = true
            c.code < 128 -> sym = true
            else -> other = true
        }
        val pool = (if (lower) 26 else 0) + (if (upper) 26 else 0) + (if (digit) 10 else 0) + (if (sym) 33 else 0) + (if (other) 100 else 0)
        val perChar = log2(pool.coerceAtLeast(2).toDouble())
        val norm = CharArray(n) { i -> val c = pw[i].lowercaseChar(); LEET[c] ?: c }
        val dictBits = log2(dict.size.coerceAtLeast(2).toDouble())
        var bits = 0.0
        var i = 0
        var pieces = 0
        while (i < n) {
            // longest dictionary word starting here (on the l33t-normalised text)
            var w = 0
            var L = minOf(maxWord, n - i)
            while (L >= 3) {
                if (String(norm, i, L) in dict) { w = L; break }
                L--
            }
            if (w >= 4 || (w == 3 && String(norm, i, 3) in COMMON)) {
                var extra = 0.0
                if ((i until i + w).any { pw[it].isUpperCase() }) extra += 1.0
                if ((i until i + w).any { pw[it].lowercaseChar() != norm[it] }) extra += 1.0
                bits += dictBits + extra; i += w; pieces++; continue
            }
            val run = patternRun(pw, i)
            if (run >= 3) { bits += perChar + (run - 1) * 0.5; i += run; pieces++; continue }
            if (i + 4 <= n && (0 until 4).all { pw[i + it].isDigit() }) {
                val y = String(pw, i, 4).toInt()
                if (y in 1950..2039) { bits += 7.0; i += 4; pieces++; continue }
            }
            bits += perChar; i++; pieces++
        }
        // a password made of one known thing is worth little however it is decorated
        if (pieces <= 2 && n < 12) bits = minOf(bits, 20.0)
        val score = when { bits < 28 -> 0; bits < 36 -> 1; bits < 60 -> 2; bits < 80 -> 3; else -> 4 }
        norm.fill(' ')
        return Result(bits, score)
    }

    /** Length of a run of repeated, sequential or keyboard-adjacent characters starting at [i] (1 if none). */
    private fun patternRun(pw: CharArray, i: Int): Int {
        if (i + 2 >= pw.size) return 1
        val a = pw[i].lowercaseChar(); val b = pw[i + 1].lowercaseChar()
        var len = 1
        if (a == b) { while (i + len < pw.size && pw[i + len].lowercaseChar() == a) len++; return len }
        val d = b - a
        if (d == 1 || d == -1) {
            while (i + len < pw.size && pw[i + len].lowercaseChar() - pw[i + len - 1].lowercaseChar() == d) len++
            if (len >= 3) return len
        }
        for (row in ROWS) {
            for (r in listOf(row, row.reversed())) {
                val k = r.indexOf(a)
                if (k < 0 || k + 1 >= r.length || r[k + 1] != b) continue
                var l = 2
                while (i + l < pw.size && k + l < r.length && pw[i + l].lowercaseChar() == r[k + l]) l++
                if (l >= 3) return l
            }
        }
        return 1
    }
}
