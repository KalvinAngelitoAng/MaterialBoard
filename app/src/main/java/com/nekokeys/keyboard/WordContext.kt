package com.nekokeys.keyboard

import com.materialboard.mbui.*

/**
 * The words before the one being typed, for the language model. Pure Kotlin (no Android) so it can be tested.
 * [words] = the last 8 finished words, oldest first (lowercase); [start] = the first of them begins a sentence.
 */
class WordContext(private val isWordChar: (Char) -> Boolean) {
    val words = ArrayList<String>()
    var start = true
        private set

    /** A word was finished ([x] = the word), or a sentence ended / a new line began ([x] empty). */
    fun push(x: String) {
        if (x.isEmpty()) { words.clear(); start = true; return }
        words.add(x)
        if (words.size > 8) { words.removeAt(0); start = false }
    }

    /**
     * Rebuilds the context from the text before the cursor. [wordStart] is where the word being typed begins;
     * [asked] is how much text the keyboard asked the editor for (shorter text means the field starts there).
     */
    fun rebuild(t: CharSequence, wordStart: Int, asked: Int = 64) {
        words.clear()
        var i = wordStart
        var begins = false
        while (words.size < 8) {
            var boundary = false
            while (i > 0 && !isWordChar(t[i - 1])) {
                val c = t[i - 1]
                if (c == '.' || c == '!' || c == '?' || c == '\n') boundary = true
                i--
            }
            if (boundary) { begins = true; break }
            if (i == 0) { begins = t.length < asked; break }
            val j = i
            while (i > 0 && isWordChar(t[i - 1])) i--
            val w = t.subSequence(i, j).toString().replace('\u2019', '\'').trim('\'').lowercase()
            if (w.isNotEmpty()) words.add(0, w)
        }
        if (words.size >= 8) begins = false
        start = begins
    }

    /** What the model reads: the last 6 words, with "<s>" in front when they start the sentence. */
    fun forModel(): List<String> {
        val w = words.takeLast(6)
        return if (start && words.size <= 6) listOf("<s>") + w else w
    }
}
