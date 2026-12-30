package com.imjeex.masar.reader

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * White paper and black ink become the colours he reads in, and what lies between them stays between them. On dark paper light and dark change
 * places, but not one colour for another: a blue moon stays blue. (Turned channel by channel, blue came out orange.)
 */
class Tone(private val paper: Int, private val ink: Int) {
    private fun part(v: Int, at: Int) = v shr (16 - 8 * at) and 255
    private fun light(v: Int) = (0..2).sumOf { (part(v, it) * WEIGHT[it]).toDouble() }.toFloat()
    val dark = light(ink) > light(paper)
    /** Three rows of red, green, blue and what is added. */
    private val rows = Array(3) { i -> val p = part(paper, i); val k = part(ink, i)
        FloatArray(4) { j -> if (j == 3) k.toFloat() else if (!dark) (if (i == j) (p - k) / 255f else 0f) else (p - k) / 255f * WEIGHT[j] + (if (i == j) 1f else 0f) - WEIGHT[j] } }
    val filter: ColorFilter by lazy { ColorFilter.colorMatrix(ColorMatrix(FloatArray(20).also { m -> for (i in 0..2) { for (j in 0..2) m[i * 5 + j] = rows[i][j]; m[i * 5 + 4] = rows[i][3] }; m[18] = 1f })) }
    /** One colour, as [filter] makes it. */
    fun of(v: Int): Int { var out = 255 shl 24; for (i in 0..2) out = out or ((rows[i][0] * part(v, 0) + rows[i][1] * part(v, 1) + rows[i][2] * part(v, 2) + rows[i][3]).toInt().coerceIn(0, 255) shl (16 - 8 * i)); return out }
    private companion object { val WEIGHT = floatArrayOf(.299f, .587f, .114f) }
}

/** Where a page holds photographs: on dark paper they stay as they are, for a photograph with light and dark changed is no picture any more. */
object Photos {
    class Box(val l: Int, val t: Int, val r: Int, val b: Int)
    fun find(px: IntArray, w: Int, h: Int): List<Box> {
        val side = (w / 48).coerceAtLeast(4); val nx = w / side; val ny = h / side; if (nx < 6 || ny < 6) return emptyList()
        fun light(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
        // the paper is what there is most of
        val tones = IntArray(256); for (i in 0 until w * h step 7) tones[light(px[i])]++
        val paper = (0..255).maxBy { m -> (maxOf(0, m - 6)..minOf(255, m + 6)).sumOf { tones[it] } }; val all = tones.sum()
        val some = (maxOf(0, paper - 12)..minOf(255, paper + 12)).sumOf { tones[it] }
        /** Many tones, and none of them the most: a photograph, not a coloured field with words on it. */
        fun rich(l: Int, t: Int, r: Int, b: Int): Boolean { val n = IntArray(16); var sum = 0; for (y in t until b step 3) for (x in l until r step 3) { n[light(px[y * w + x]) shr 4]++; sum++ }; return sum > 0 && n.sortedDescending().take(2).sum() < sum * .6f && n.count { it > sum * .03f } >= 5 }
        if (some < all * .25f) return if (rich(0, 0, w, h)) listOf(Box(0, 0, w, h)) else emptyList()
        val full = BooleanArray(nx * ny) { i -> val x0 = i % nx * side; val y0 = i / nx * side; var p = 0; var n = 0; for (y in y0 until y0 + side step 2) for (x in x0 until x0 + side step 2) { n++; if (kotlin.math.abs(light(px[y * w + x]) - paper) < 24) p++ }; p < n * .12f }
        val seen = BooleanArray(nx * ny); val out = ArrayList<Box>()
        for (s in full.indices) if (full[s] && !seen[s]) {
            var l = nx; var r = 0; var t = ny; var b = 0; var n = 0; val wait = ArrayDeque(listOf(s)); seen[s] = true
            while (wait.isNotEmpty()) { val i = wait.removeFirst(); val x = i % nx; val y = i / nx; n++; l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y)
                for ((a, c) in listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)) if (a in 0 until nx && c in 0 until ny) { val j = c * nx + a; if (full[j] && !seen[j]) { seen[j] = true; wait.add(j) } } }
            val cells = (r - l + 1) * (b - t + 1); val box = Box(maxOf(0, l * side - side / 2), maxOf(0, t * side - side / 2), minOf(w, (r + 1) * side + side / 2), minOf(h, (b + 1) * side + side / 2))
            if (cells >= nx * ny * .03f && n >= cells * .75f && rich(box.l, box.t, box.r, box.b)) out.add(box)
        }
        return out
    }
}
