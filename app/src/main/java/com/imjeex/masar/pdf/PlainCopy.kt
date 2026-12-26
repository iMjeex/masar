package com.imjeex.masar.pdf

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Some programs (Calibre and other makers of e-books) write beside every letter what it "says", and slip by one place
 * where the font changes: a page is right to the eye, and every reader takes wrong words from it. The letters themselves
 * are named rightly by their font. This makes a copy of the file without those labels, so that both can be compared.
 */
object PlainCopy {
    /** Writes the copy to [to]; false, and nothing is kept, when the file has no such labels. */
    fun make(from: File, to: File): Boolean {
        val b = from.readBytes(); var changed = false; var i = 0
        while (true) {
            val s = find(b, STREAM, i); if (s < 0) break
            i = s + STREAM.size
            if (s >= 3 && b[s - 1] == 'd'.code.toByte() && b[s - 2] == 'n'.code.toByte()) continue         // "endstream"
            var at = i; if (at < b.size && b[at] == 13.toByte()) at++; if (at < b.size && b[at] == 10.toByte()) at++
            // a page's drawing commands are packed with Flate; pictures and fonts are left alone
            if (at + 2 > b.size || b[at].toInt() and 0x0F != 8 || ((b[at].toInt() and 255) * 256 + (b[at + 1].toInt() and 255)) % 31 != 0) continue
            val head = String(b, maxOf(0, s - 400), s - maxOf(0, s - 400), Charsets.ISO_8859_1).substringAfterLast(" obj"); if ("/Subtype" in head && "/Form" !in head || "/Length1" in head) continue
            val inf = Inflater(); inf.setInput(b, at, b.size - at); val out = ByteArrayOutputStream(); val buf = ByteArray(1 shl 16)
            val fine = runCatching { while (!inf.finished()) { val n = inf.inflate(buf); if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break; out.write(buf, 0, n); if (out.size() > MOST) break }; inf.finished() }.getOrDefault(false)
            val used = inf.bytesRead.toInt(); inf.end(); if (!fine) continue
            val plain = strip(out.toByteArray())
            if (plain != null) {
                val z = Deflater(9); z.setInput(plain); z.finish(); val packed = ByteArrayOutputStream(); while (!z.finished()) packed.write(buf, 0, z.deflate(buf)); z.end()
                // it is written in the old one's place, which is never smaller: nothing else in the file has to move
                if (packed.size() <= used) { val p = packed.toByteArray(); p.copyInto(b, at); b.fill(0, at + p.size, at + used); changed = true }
            }
            i = at + used
        }
        if (changed) to.writeBytes(b)
        return changed
    }

    /** The same commands with "/Span<</ActualText ...>> BDC" made "/Span BMC"; null when there is none. */
    fun strip(c: ByteArray): ByteArray? {
        if (find(c, LABEL, 0) < 0) return null
        val s = String(c, Charsets.ISO_8859_1); return LABELLED.replace(s, "/Span BMC").toByteArray(Charsets.ISO_8859_1)
    }

    private fun find(b: ByteArray, w: ByteArray, from: Int): Int { var i = from; outer@ while (i <= b.size - w.size) { for (k in w.indices) if (b[i + k] != w[k]) { i++; continue@outer }; return i }; return -1 }
    private val STREAM = "stream".toByteArray(); private val LABEL = "/ActualText".toByteArray()
    private val LABELLED = Regex("""/Span\s*<<\s*/ActualText\s*(?:<[0-9A-Fa-f\s]*>|\((?:[^()\\]|\\.)*\))\s*>>\s*BDC""", RegexOption.DOT_MATCHES_ALL)
    private const val MOST = 60_000_000
}
