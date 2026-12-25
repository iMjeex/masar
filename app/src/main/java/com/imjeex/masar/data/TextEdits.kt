package com.imjeex.masar.data

/** Arabic vowel signs and the stretch sign are part of the word they stand in. */
fun String.partOfWord(i: Int) =
    i in indices && (this[i].isLetterOrDigit() || this[i].category == CharCategory.NON_SPACING_MARK || this[i] == '\u0640')

/** Replace [start, end) of a page's text with [with]. */
data class Edit(val start: Int, val end: Int, val with: String)

/**
 * Changes to one page's text, and where every mark on that page ends up afterwards. Highlights, the nail, the resume
 * point and doubtful words all go through here, so none of them can drift apart from the text.
 */
class TextEdits(edits: List<Edit>) {
    private val edits = edits.sortedBy { it.start }

    init { this.edits.zipWithNext { a, b -> require(a.end <= b.start) { "edits overlap" } } }

    fun apply(text: String): String = buildString {
        var at = 0
        for (e in edits) { append(text, at, e.start).append(e.with); at = e.end }
        append(text, at, text.length)
    }

    /** New place of a mark's first character. Inside a replaced word it moves to that word's start. */
    fun start(offset: Int): Int {
        var shift = 0
        for (e in edits) when {
            offset >= e.end -> shift += e.with.length - (e.end - e.start)
            offset > e.start -> return e.start + shift
            else -> break
        }
        return offset + shift
    }

    /** New place of a mark's end. Inside a replaced word it moves to that word's end. */
    fun end(offset: Int): Int {
        var shift = 0
        for (e in edits) when {
            offset >= e.end && offset > e.start -> shift += e.with.length - (e.end - e.start)
            offset > e.start -> return e.start + shift + e.with.length
            else -> break
        }
        return offset + shift
    }

    companion object {
        /** Every place [word] stands as a whole word, replaced by [with]. */
        fun ofWord(text: String, word: String, with: String): TextEdits {
            val found = ArrayList<Edit>()
            var i = if (word.isEmpty()) -1 else text.indexOf(word)
            while (i >= 0) {
                val end = i + word.length
                if (!text.partOfWord(i - 1) && !text.partOfWord(end)) found += Edit(i, end, with)
                i = text.indexOf(word, end)
            }
            return TextEdits(found)
        }

    }

    val count get() = edits.size
    fun touches(start: Int, end: Int) = edits.any { it.start < end && it.end > start }
}
