package com.imjeex.masar.pdf

/**
 * The words of Arabic and how common each is, to tell a true reading of a page from a false one: of all the ways a file's
 * letters can be put together, the right one is the one that makes words. Packed by tools/words/make.py.
 */
object Lexicon {
    private const val SIZE = 1 shl 20
    private val table: ByteArray by lazy { Lexicon::class.java.getResourceAsStream("/words_ar.bin")?.use { it.readBytes() }?.takeIf { it.size == SIZE * 2 } ?: ByteArray(SIZE * 2) }

    /** 1 for the commonest words, 15 for the rarest, 0 for what is no word. */
    fun rank(w: String): Int {
        var x = -3750763034362895579L; for (c in w) x = (x xor c.code.toLong()) * 1099511628211L
        x = x xor (x ushr 29); var s = (x and (SIZE - 1L)).toInt(); val p = ((x ushr 40) and 0xfff).toInt()
        while (true) { val v = (table[s * 2].toInt() and 255 shl 8) or (table[s * 2 + 1].toInt() and 255); if (v == 0) return 0; if (v ushr 4 == p) return v and 15; s = (s + 1) and (SIZE - 1) }
    }
    fun bare(w: String) = w.filter { it !in '\u064B'..'\u0652' && it != '\u0670' && it != '\u0640' }

    /** Is it a word, by itself or with what Arabic puts before and after one: وبالكتاب, كتابها. */
    fun known(word: String): Boolean = cost(word) < NO_WORD
    /** How unlikely a word is: from about 1 for في to 9 for a rare one, and [NO_WORD] and more for what is no word at all. A text's true reading has the least of it. */
    fun cost(word: String): Float {
        val w = bare(word); if (w.isEmpty()) return 0f; if (w == "و") return 7f; if (w.length == 1) return NO_WORD + 6f; if (w == "ال") return NO_WORD + 2f
        rank(w).let { if (it > 0) return 1f + it * .5f }
        // what is written with or without its hamza is the same word
        val plain = w.map { if (it in "أإآ") 'ا' else it }.joinToString("").let { if (it.endsWith('ى')) it.dropLast(1) + 'ي' else it }
        if (plain != w && !(w.length > 2 && w[0] == 'ا' && w[1] in "أإآ")) rank(plain).let { if (it in 1..12) return 2f + it * .5f }
        for (p in BEFORE) if (w.length - p.length >= 3 && w.startsWith(p)) { val r = w.substring(p.length); rank(r).let { if (it in 1..12 && !(p.endsWith('ل') && r.startsWith("ا") && r.getOrNull(1) in ALEFS)) return (if (p == "أ") 6f else 3f) + it * .5f } }
        fun ended(x: String) = AFTER.any { a -> if (x.length - a.length < 3 || !x.endsWith(a)) false else { val r = x.dropLast(a.length); rank(r) in 1..12 || r.endsWith('ت') && rank(r.dropLast(1) + "ة") in 1..12 } }
        if (ended(w)) return 8f
        if (BEFORE.any { p -> w.length - p.length >= 5 && w.startsWith(p) && ended(w.substring(p.length)) }) return 9f
        return NO_WORD + 2f - (if (START.any { w.startsWith(it) }) 1.5f else 0f) - (if (END.any { w.endsWith(it) }) 1f else 0f) + minOf(w.length, 8) * .5f + maxOf(0, w.length - 8) * 2.5f
    }
    const val NO_WORD = 10f
    private val ALEFS = setOf('ا', 'أ', 'إ', 'آ')
    private val BEFORE = listOf("وال", "فال", "بال", "كال", "وبال", "ولل", "لل", "ال", "و", "ف", "ب", "ل", "ك", "س", "أ")
    private val AFTER = listOf("هما", "ها", "هم", "هن", "نا", "كم", "وا", "ات", "ان", "ين", "ون", "ه", "ك", "ي", "ا")

    // a rare word is known by its ends still
    private val START = listOf("ال", "وال", "بال", "فال", "كال", "لل", "ولل")
    private val END = listOf("ين", "ون", "ات", "ان", "ها", "ية")

    private val WORD = Regex("[\\u0621-\\u0652\\u0670]+")
    /** The cost of a text and how many letters it is for. */
    fun weigh(texts: Iterable<String>): Pair<Float, Int> { var c = 0f; var n = 0; for (t in texts) for (m in WORD.findAll(t)) { c += cost(m.value); n += bare(m.value).length }; return c to n }
    /** Is [a] a truer reading than [b]? Each letter's share of the cost tells; a reading that lost most of the letters is none. */
    fun better(a: List<String>, b: List<String>): Boolean { val x = weigh(a); val y = weigh(b); return x.second > y.second * .7f && x.first / maxOf(x.second, 1) < y.first / maxOf(y.second, 1) }
    /** The share of a text's words that are none, from 0 to 1. */
    fun strange(texts: Iterable<String>): Double { var bad = 0; var all = 0; for (t in texts) for (m in WORD.findAll(t)) { all++; if (!known(m.value)) bad++ }; return if (all == 0) 0.0 else bad.toDouble() / all }
}
