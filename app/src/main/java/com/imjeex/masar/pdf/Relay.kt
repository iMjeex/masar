package com.imjeex.masar.pdf

import kotlin.math.abs

/** A word where it stands on its page: its line, its place (as high as the line), and the places of its letters. */
class WordAt(val text: String, val line: Int, val spot: Spot, val letters: List<Spot>, val rtl: Boolean, /** where the line's letters stand */ val base: Float = spot.bottom)

/** The words of a page as its text has them: a word that stands in pieces on the paper, by its marks or a wide drawn letter, is one again. */
fun whole(words: List<WordAt>, text: String): List<WordAt> {
    fun bare(s: String) = s.filter { it.isLetterOrDigit() }
    val keys = words.map { bare(it.text) }; val many = IntArray(words.size) { 1 }; var j = 0
    for (m in Regex("\\S+").findAll(text)) {
        val k = bare(m.value); if (k.isEmpty()) continue; val near = j until minOf(words.size, j + 14)
        val at = near.firstOrNull { keys[it] == k }; if (at != null) { j = at + 1; continue }
        for (i in near) { val z = (2..5).firstOrNull { z -> i + z <= words.size && words[i + z - 1].line == words[i].line && (i until i + z).joinToString("") { keys[it] } == k } ?: continue; many[i] = z; j = i + z; break }
    }
    val out = ArrayList<WordAt>(); var i = 0
    while (i < words.size) { val l = words.subList(i, i + many[i]); out.add(if (l.size == 1) l[0] else WordAt(l.joinToString("") { it.text }, l[0].line, l.map { it.spot }.reduce { a, b -> a.with(b) }, l.flatMap { it.letters }, l[0].rtl, l[0].base)); i += l.size }
    return out
}

class Box(val l: Int, val t: Int, val r: Int, val b: Int) { val w get() = r - l; val h get() = b - t
    fun with(o: Box) = Box(minOf(l, o.l), minOf(t, o.t), maxOf(r, o.r), maxOf(b, o.b)) }

/**
 * A page's own words, laid out anew: larger, or further apart, on lines as wide as the screen. The words are the ones on the
 * page, cut out as they are drawn; so nothing of the book is changed, whatever its text says. (The idea of k2pdfopt.)
 */
object Relay {
    /** [owner] for every point of the page: 0 for paper, n for the word n-1, and below 0 for the picture -n-1. [ink]: where each word's ink is, null for one that has none. */
    class Pieces(val w: Int, val h: Int, val owner: IntArray, val ink: List<Box?>, val pictures: List<Box>, val paper: Int, /** How tall a letter is. */ val letter: Float)

    /** Takes a drawn page apart. Every speck of ink goes with the letter that holds it; what no letter holds is a picture. */
    fun cut(px: IntArray, w: Int, h: Int, words: List<WordAt>): Pieces {
        // the paper's own colour is the commonest one
        val seen = HashMap<Int, Int>(); for (i in px.indices step 37) { val c = px[i] and 0xF0F0F0; seen[c] = (seen[c] ?: 0) + 1 }
        val near = seen.maxByOrNull { it.value }?.key ?: 0xF0F0F0; val paper = px.indices.step(37).firstOrNull { px[it] and 0xF0F0F0 == near }?.let { px[it] } ?: -1
        val pr = paper shr 16 and 255; val pg = paper shr 8 and 255; val pb = paper and 255
        fun far(c: Int) = maxOf(abs((c shr 16 and 255) - pr), abs((c shr 8 and 255) - pg), abs((c and 255) - pb)) > 28

        // specks: points of ink that touch, joined row by row
        val label = IntArray(w * h); var up = IntArray(4096); var n = 0
        fun top(a: Int): Int { var x = a; while (up[x] != x) { up[x] = up[up[x]]; x = up[x] }; return x }
        for (y in 0 until h) { val o = y * w; for (x in 0 until w) { val i = o + x; if (!far(px[i])) continue
            var me = 0
            fun join(j: Int) { val l = label[j]; if (l == 0) return; val a = top(l); if (me == 0) me = a else if (a != me) { val lo = minOf(a, me); up[maxOf(a, me)] = lo; me = lo } }
            if (x > 0) join(i - 1); if (y > 0) { join(i - w); if (x > 0) join(i - w - 1); if (x < w - 1) join(i - w + 1) }
            if (me == 0) { n++; if (n >= up.size) up = up.copyOf(up.size * 2); up[n] = n; me = n }
            label[i] = me } }
        val l = IntArray(n + 1) { w }; val t = IntArray(n + 1) { h }; val r = IntArray(n + 1); val b = IntArray(n + 1)
        for (y in 0 until h) for (x in 0 until w) { val q = label[y * w + x]; if (q != 0) { val a = top(q); label[y * w + x] = a; if (x < l[a]) l[a] = x; if (x >= r[a]) r[a] = x + 1; if (y < t[a]) t[a] = y; if (y >= b[a]) b[a] = y + 1 } }

        class L(val word: Int, val l: Float, val t: Float, val r: Float, val b: Float)
        val letters = words.flatMapIndexed { i, x -> x.letters.map { s -> L(i, s.left * w, s.top * h, s.right * w, s.bottom * h) } }
        val tall = letters.map { it.b - it.t }.sorted().let { if (it.isEmpty()) h / 40f else it[it.size / 2] }.coerceAtLeast(2f)
        val lineTall = words.map { (it.spot.bottom - it.spot.top) * h }.sorted().let { if (it.isEmpty()) tall * 2 else it[it.size / 2] }
        // letters by their height on the page, so that each speck asks only those around it
        val step = (lineTall * 2).coerceAtLeast(4f); val shelf = HashMap<Int, ArrayList<L>>(); for (x in letters) for (k in (x.t / step).toInt()..(x.b / step).toInt()) shelf.getOrPut(k) { ArrayList() }.add(x)
        fun close(x: Float, y: Float): Pair<L, Float>? { var best: L? = null; var d = Float.MAX_VALUE; val k = (y / step).toInt()
            for (q in k - 1..k + 1) for (a in shelf[q] ?: continue) { val dx = maxOf(0f, a.l - x, x - a.r); val dy = maxOf(0f, a.t - y, y - a.b); val e = dx + dy; if (e < d) { d = e; best = a } }
            return best?.let { it to d } }

        val PIC = -1; val MANY = -2; val to = IntArray(n + 1); val pics = ArrayList<Box>()
        for (a in 1..n) { if (up[a] != a || r[a] == 0) continue
            val bw = r[a] - l[a]; val bh = b[a] - t[a]
            val hit = letters.let { var one = -1; var many = false; for (k in (t[a] / step).toInt()..(b[a] / step).toInt()) for (x in shelf[k] ?: continue) if (minOf(x.r, r[a].toFloat()) - maxOf(x.l, l[a].toFloat()) > (x.r - x.l) * .5f && minOf(x.b, b[a].toFloat()) - maxOf(x.t, t[a].toFloat()) > (x.b - x.t) * .4f) { if (one >= 0 && one != x.word) many = true; one = x.word }; if (many) MANY else one }
            // larger than any word of the page: a picture, or the frame of a table
            if (bh > lineTall * 2.2f || (bw > lineTall * 6 && bh < tall * .3f) || (bw > w * .5f && hit != MANY)) { to[a] = PIC; pics.add(Box(l[a], t[a], r[a], b[a])); continue }
            if (hit == MANY) { to[a] = MANY; continue }
            val c = close((l[a] + r[a]) / 2f, (t[a] + b[a]) / 2f)
            val small = bw < tall && bh < tall      // a dot or a sign whose letter is a little way off is still its letter's
            val band = c?.let { words[it.first.word].spot }; val inLine = band != null && bh <= lineTall * 1.3f && (t[a] + b[a]) / 2f > band.top * h && (t[a] + b[a]) / 2f < band.bottom * h
            if (c != null && c.second <= tall * (if (small || inLine) 2.5f else 1.1f)) to[a] = c.first.word + 1 else { to[a] = PIC; pics.add(Box(l[a], t[a], r[a], b[a])) }
        }
        // parts of one picture are one picture
        val whole = ArrayList<Box>(); for (p in pics.sortedByDescending { it.w.toLong() * it.h }) { var me = p; var more = true
            while (more) { more = false; val i = whole.indexOfFirst { it.l <= me.r + lineTall && me.l <= it.r + lineTall && it.t <= me.b + lineTall * .5f && me.t <= it.b + lineTall * .5f }; if (i >= 0) { me = me.with(whole.removeAt(i)); more = true } }
            whole.add(me) }
        // what is written on a picture stays on it
        val on = IntArray(words.size) { i -> val s = words[i].spot; val x = (s.left + s.right) / 2 * w; val y = (s.top + s.bottom) / 2 * h; whole.indexOfFirst { x > it.l && x < it.r && y > it.t && y < it.b } }
        val owner = IntArray(w * h); val at = arrayOfNulls<IntArray>(words.size)
        val inside = IntArray(n + 1) { a -> if (a > 0 && up[a] == a && r[a] > 0) whole.indexOfFirst { l[a] >= it.l && r[a] <= it.r && t[a] >= it.t && b[a] <= it.b } else -1 }
        for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; val a = label[i]; if (a == 0) continue
            var o = if (inside[a] >= 0) 0 else when (to[a]) { PIC -> 0; MANY -> (close(x + .5f, y + .5f)?.first?.word ?: -1) + 1; else -> to[a] }
            if (o > 0 && on[o - 1] >= 0) o = 0
            if (o == 0) { owner[i] = -1 - maxOf(inside[a], 0); continue }
            owner[i] = o; val e = at[o - 1] ?: intArrayOf(w, h, 0, 0).also { at[o - 1] = it }
            if (x < e[0]) e[0] = x; if (y < e[1]) e[1] = y; if (x >= e[2]) e[2] = x + 1; if (y >= e[3]) e[3] = y + 1 }
        return Pieces(w, h, owner, at.map { e -> e?.let { Box(it[0], it[1], it[2], it[3]) } }, whole, paper, tall)
    }

    /** A word on the new page: which one, where its ink's corner is, and how much larger it is. */
    class Put(val word: Int, val x: Float, val y: Float, val scale: Float, /** the line it stands on */ val base: Float)
    class Pic(val picture: Int, val x: Float, val y: Float, val scale: Float)
    class Laid(val width: Float, val height: Float, val words: List<Put>, val pictures: List<Pic>, /** The words again with their new places, as parts of the new page. */ val spots: List<Triple<String, Int, Spot>>)

    /**
     * Lays the words on lines of [width]. [k]: how much larger than on [p]; [spacing]: how far apart the lines, 1 is as in the book.
     * [wide]: how wide a word is when it is written in another letter, by its number; null keeps the word as it is drawn. [least]: how high that letter's lines are at the least.
     */
    fun lay(p: Pieces, words: List<WordAt>, width: Float, k: Float, spacing: Float, justify: Boolean, wide: ((Int) -> Float)? = null, least: Float = 0f): Laid {
        class Line(val at: List<Int>, val l: Float, val r: Float, val t: Float, val b: Float, val rtl: Boolean, val base: Float)
        val lines = words.indices.filter { p.ink[it] != null }.groupBy { words[it].line }.values.map { a -> val s = a.map { words[it].spot }; Line(a, s.minOf { it.left } * p.w, s.maxOf { it.right } * p.w, s.minOf { it.top } * p.h, s.maxOf { it.bottom } * p.h, words[a[0]].rtl, words[a[0]].base * p.h) }.sortedBy { (it.t + it.b) / 2 }
        val out = ArrayList<Put>(); val pics = ArrayList<Pic>(); val spots = arrayOfNulls<Triple<String, Int, Spot>>(words.size); val places = arrayOfNulls<FloatArray>(words.size); val rows = IntArray(words.size)
        val left = lines.minOfOrNull { it.l } ?: 0f; val right = lines.maxOfOrNull { it.r } ?: p.w.toFloat(); val across = (right - left).coerceAtLeast(1f)
        val tall = lines.map { it.b - it.t }.sorted().let { if (it.isEmpty()) p.letter * 2 else it[it.size / 2] }
        val pitch = lines.zipWithNext { a, b -> (b.t + b.b - a.t - a.b) / 2 }.filter { it in tall * .8f..tall * 2.4f }.sorted().let { if (it.isEmpty()) tall * 1.35f else it[it.size / 2] }
        val space = p.letter * .62f * k; var y = 0f; var row = 0
        fun word(i: Int) = (wide?.invoke(i) ?: (p.ink[i]!!.w * k))
        fun flush(para: List<Line>, indent: Boolean, centre: Boolean) {
            val rtl = para[0].rtl; val over = para.maxOf { it.base - it.t }; val high = over + para.maxOf { it.b - it.base }; val step = maxOf(pitch * (if (high > tall * 1.3f) high / tall else 1f), high * .95f).let { maxOf(it * k, least) } * spacing
            var line = ArrayList<Pair<Int, Line>>(); var full = 0f; var first = true
            fun put(last: Boolean) { if (line.isEmpty()) return
                val inset = if (first && indent && !centre) p.letter * 1.6f * k else 0f; val room = width - inset; val used = full + space * (line.size - 1)
                val gap = if (justify && !last && !centre && line.size > 1 && used > room * .7f) space + (room - used) / (line.size - 1) else space
                val pad = high * k * (spacing - 1) / 2; var x = inset + if (centre) (room - used).coerceAtLeast(0f) / 2 else 0f
                for ((i, l) in line) { val one = p.ink[i]!!; val ww = word(i); val s = if (ww > width) width / ww else 1f; val w2 = ww * s; val from = if (rtl) width - x - w2 else x
                    out.add(Put(i, from, y + pad + over * k + (one.t - l.base) * k * s, k * s, y + pad + over * k)); places[i] = floatArrayOf(from, y + pad, from + w2, y + pad + high * k); rows[i] = row; x += w2 + gap }
                y += step; row++; line = ArrayList(); full = 0f; first = false }
            for (l in para) for (i in l.at) { val ww = minOf(word(i), width); val room = width - if (first && indent && !centre) p.letter * 1.6f * k else 0f
                if (line.isNotEmpty() && full + ww + space * line.size > room) put(false); line.add(i to l); full += ww }
            put(true)
        }
        // pictures and lines together, from the top down
        val things: List<Any> = (lines + p.pictures.indices.toList()).sortedBy { if (it is Line) it.t else p.pictures[it as Int].t.toFloat() }
        var para = ArrayList<Line>(); var indent = false; var centre = false; var end = 0f
        fun close() { if (para.isNotEmpty()) flush(para, indent, centre); para = ArrayList() }
        /** Of another size: but the few words that end a paragraph may only be short of high letters. */
        fun other(x: Line, was: Line) = ((x.b - x.t) / (was.b - was.t)).let { it > 1.45f || it < .55f && x.at.size > 4 }
        for (x in things) {
            if (x is Int) { close(); val b = p.pictures[x]; if (y > 0) y += tall * k * .3f; val s = minOf(maxOf(k, 1f) * 1f, width / b.w); pics.add(Pic(x, (width - b.w * s) / 2, y, s)); y += b.h * s + tall * k * .5f; end = b.b.toFloat(); continue }
            x as Line; val was = para.lastOrNull(); val near = if (x.rtl) right - x.r else x.l - left; val far = if (x.rtl) x.l - left else right - x.r; val middle = near > across * .08f && abs(near - far) < across * .06f + tall * .5f
            val fresh = was == null || middle != centre || x.rtl != was.rtl || (if (was.rtl) was.l - left else right - was.r) > across * .12f || near > tall * .55f && !middle || (x.t + x.b - was.t - was.b) / 2 > pitch * 1.45f || other(x, was)
            if (fresh && !(middle && was != null && centre && (x.t + x.b - was.t - was.b) / 2 < pitch * 1.45f && !other(x, was))) { close()
                // the white between two parts stays, as much as a line of it
                if (y > 0 && x.t - end > pitch * .75f) y += minOf((x.t - end) - (pitch - tall), pitch * 1.2f).coerceAtLeast(0f) * k * .6f
                indent = near > tall * .55f && !middle; centre = middle }
            para.add(x); end = x.b
        }
        close(); val height = y.coerceAtLeast(1f)
        for (i in words.indices) places[i]?.let { q -> spots[i] = Triple(words[i].text, rows[i], Spot(q[0] / width, q[1] / height, q[2] / width, q[3] / height)) }
        return Laid(width, height, out, pics, words.indices.map { i -> spots[i] ?: Triple("", -1, Spot(0f, 0f, 0f, 0f)) })
    }
}
