package com.imjeex.masar.audio

import java.text.Normalizer

/**
 * What the voice is given to say: a book's words without what is only there for the eye, and with its short forms in full. Each rule is for
 * something the voice was heard to say wrongly. The text on the page, and the places of his marks in it, are not touched.
 */
object Spoken {
    private const val AR = "\\u0621-\\u064A"
    private const val END = "(?![$AR\\u064B-\\u0652])"
    private const val NUM = "[\\d\\u0660-\\u0669]"

    /** [page]: all the text of its page, which tells a note's number from a quantity: the note itself begins a line with it. */
    fun of(text: String, page: String = ""): String {
        val arabic = text.any { it in '\u0621'..'\u064A' }
        // one sign for a whole phrase (ﷺ) or for two letters (ﻻ) is written out
        var s = buildString { for (c in text) if (c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFC') append(Normalizer.normalize(c.toString(), Normalizer.Form.NFKC)) else append(c) }
        s = s.replace(NOTE) { m -> if (m.groupValues[1].isEmpty() || page.lineSequence().any { it.trimStart().startsWith(m.value) }) " " else m.value }
        if (arabic) for ((from, to) in LONG) s = s.replace(from, to)
        s = s.replace(HIDDEN, "").replace(CUT, "").replace(CITED, " ").replace(RAISED, "").replace(SIGNS, " ")
        s = s.filterNot { Character.getType(it).let { t -> t == Character.PRIVATE_USE.toInt() || t == Character.OTHER_SYMBOL.toInt() && it != '°' || t == Character.CONTROL.toInt() && !it.isWhitespace() } }
        if (arabic) {
            s = s.replace(STRAY, "").replace(CENTURY, "$1ـ").replace(RANGE, "-").replace(PERCENT, "$1%").replace(DASH, "، ").replace(ALONE, "و")
            s = s.replace(LATIN) { m -> "؟؛،"["?;,".indexOf(m.value)].toString() }
        }
        s = s.replace(EMPTY, " ").replace(MANY) { m -> if (m.value.any { it in "؟?" }) "؟" else if (m.value.all { it == '.' }) (if (m.value.length > 2) "..." else ".") else m.value.last { it != ' ' }.toString() }
        return s.replace(BEFORE, "$1").replace(Regex("\\s+"), " ").trim().trimStart('،', '؛', '.', ' ')
    }

    /** What is written short, and how it is said. */
    private val LONG = listOf(
        Regex("(?<![$AR])ق ?\\. ?م$END(?:\\.(?=\\s*[^\\s]))?") to "قبل الميلاد", Regex("(?<![$AR])ص ?\\. ?ب\\.?$END") to "صندوق بريد",
        Regex("(?<=$NUM) ?هـ?$END") to " هجرية", Regex("(?<=(?<!$NUM)$NUM{4}) ?م$END") to " ميلادية",
        Regex("(?<=$NUM) ?كم$END") to " كيلومتر", Regex("(?<=$NUM) ?سم$END") to " سنتيمتر", Regex("(?<=$NUM) ?(?:كجم|كغم|كغ)$END") to " كيلوغرام",
        Regex("(?<![$AR])ص ?\\.? ?(?=$NUM)") to "صفحة ", Regex("(?<![$AR])(و?)(?:إلخ|الخ)$END") to "$1إلى آخره",
        Regex("(?<=النبي|الرسول|رسول الله|محمد) ?\\(ص\\)") to " صلى الله عليه وسلم", Regex(" ?\\(رض\\)") to " رضي الله عنه")
    /** A note's number in the middle of a sentence, or its star. */
    private val NOTE = Regex("\\((?:[*×†‡]+|($NUM{1,2}))\\)(?<!^.{0,5})")
    private val CITED = Regex("\\[$NUM{1,3}(?:[،, -]+$NUM{1,3})*]")
    private val RAISED = Regex("[\\u00B9\\u00B2\\u00B3\\u2070-\\u2079]+|(?<=[$AR]{2})(?<!(?<![$AR])[وبلف]?ال)$NUM{1,2}(?=[\\s،.؛]|$)")
    private val HIDDEN = Regex("[\\u0640\\u00AD\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF\\uFFFC-\\uFFFF]")
    /** A Latin word that is cut at the end of its line. */
    private val CUT = Regex("(?<=[a-z])-\\s+(?=[a-z])")
    private val SIGNS = Regex("[«»“”„\"\\[\\]{}﴿﴾|\\\\_~^<>#*•·§¶]|(?<!$NUM)/|/(?!$NUM)")
    /** One Latin letter stuck to an Arabic word: a code that no one could read. */
    private val STRAY = Regex("(?<=[$AR])[A-Za-z](?![A-Za-z])|(?<![A-Za-z])[A-Za-z](?=[$AR])")
    private val RANGE = Regex("(?<=$NUM{3}) ?[-–—] ?(?=$NUM{3})")
    /** «القرن الـ19»: without its stretch the number is not joined to it. */
    private val CENTURY = Regex("(?<![$AR])([وبلف]?ال) ?(?=$NUM)")
    private val PERCENT = Regex("[%٪] ?($NUM+(?:[.,٫]$NUM+)?)(?![%٪$NUM])")
    private val DASH = Regex("\\s+[-–—]+\\s+")
    /** "و" that stands apart from its word. */
    private val ALONE = Regex("(?<![$AR])و (?=[$AR]{2})")
    private val LATIN = Regex("(?<=[$AR\\u064B-\\u0652)][ ]?)[?;,](?!$NUM)")
    private val EMPTY = Regex("\\(\\s*\\)")
    private val MANY = Regex("[.،؛؟!?](?:\\s*[.،؛؟!?])+")
    private val BEFORE = Regex("\\s+([.،؛؟!:)])")
}
