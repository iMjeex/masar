package com.imjeex.masar.audio

/**
 * Where the notes at the foot of a page begin. A note is known by its mark: "(1)", "1-" or "*" stands beside a word above, and again where the note itself begins; or by
 * a star in brackets that begins a line, which a book uses for nothing else. Small letters alone do not tell: letters, poems and sayings are set small too.
 */
object Notes {
    private const val NUM = "[\\d\\u0660-\\u0669]"
    /** Marks in brackets wherever they stand, and bare ones that begin a line. */
    private val MARKS = Regex("[(\\[]\\s?([*×†‡]{1,4}|$NUM{1,2})\\s?[)\\]]|(?<=^|\\n)[ \\t]*(?:([*†‡]{1,3})(?=[ \\t]*[\\p{L}«\"(])|($NUM{1,2})(?=[ \\t]?[-–.)][ \\t]))")
    private const val WORD = "[\\p{L}\\p{M}»«\")\\]،.؛:؟!]"

    /** The place in the page's text where its notes begin, or its length when it has none. */
    fun at(t: String): Int {
        for (m in MARKS.findAll(t)) {
            val mark = m.groupValues.drop(1).first { it.isNotEmpty() }; val i = m.range.first + m.value.indexOfFirst { it != ' ' && it != '\t' }; val above = t.substring(0, i)
            if (above.count { it.isLetter() } < 40) continue
            val star = !mark[0].isDigit(); val bracket = m.groupValues[1].isNotEmpty(); val before = above.trimEnd(' ', '\t').lastOrNull(); val begins = before == '\n'; val q = Regex.escape(mark)
            // beside a word above, as books write it: "(1)", "[1]", a star, or a small figure joined to the word
            val called = Regex("$WORD[ \\t]?[(\\[]\\s?$q\\s?[)\\]]" + if (star) "|[\\p{L}»)]$q(?![*×†‡])" else "|[\\u0621-\\u0652»]$q(?!$NUM|[.,٫]$NUM)").containsMatchIn(above)
            if (called && (star || begins || bracket && i > t.length / 2) || star && bracket && begins && i > t.length * .3) return i
            // the mark above was lost: it stands once, near the foot, and apart from the word before it
            if (star && bracket && above.last() == ' ' && i > t.length * .75 && t.indexOf(m.value.trim(), m.range.last) < 0 && t.substring(i).count { it.isLetter() } > 20) return i
        }
        return t.length
    }
    /** What is read aloud of a page. */
    fun without(t: String): String = at(t).let { if (it == t.length) t else t.substring(0, it) }
}
