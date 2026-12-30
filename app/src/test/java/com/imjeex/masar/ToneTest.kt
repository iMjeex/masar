package com.imjeex.masar

import com.imjeex.masar.data.Mode
import com.imjeex.masar.reader.PAPERS
import com.imjeex.masar.data.ReadPrefs
import com.imjeex.masar.reader.Photos
import com.imjeex.masar.reader.Tone
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/** What the colours of a page do to a book's drawings. */
class ToneTest {
    private fun r(v: Int) = v shr 16 and 255; private fun g(v: Int) = v shr 8 and 255; private fun b(v: Int) = v and 255
    private fun near(what: String, a: Int, x: Int) = assertTrue("$what: ${Integer.toHexString(a)} for ${Integer.toHexString(x)}", abs(r(a) - r(x)) < 3 && abs(g(a) - g(x)) < 3 && abs(b(a) - b(x)) < 3)
    private val looks = Mode.entries.map { it.page to it.ink } + PAPERS.map { it.second } + listOf(0xFF000000.toInt() to 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt() to 0xFF000000.toInt(), 0xFF1B2430.toInt() to 0xFFD8DEE6.toInt(), 0xFFFBF0D9.toInt() to 0xFF5F4B32.toInt())

    @Test fun paperAndInkAreTheChosenOnes() = looks.forEach { (page, ink) -> val t = Tone(page, ink); near("paper", t.of(0xFFFFFFFF.toInt()), page); near("ink", t.of(0xFF000000.toInt()), ink) }
    /** The moon of his book: blue on every page, never orange. */
    @Test fun aColourStaysItself() = looks.forEach { (page, ink) -> val t = Tone(page, ink)
        listOf(0xFF2F5FA8.toInt(), 0xFF7FA3D7.toInt()).forEach { val v = t.of(it); assertTrue("blue is ${Integer.toHexString(v)} on ${Integer.toHexString(page)}", b(v) > r(v)) }
        t.of(0xFFB03A2E.toInt()).let { assertTrue("red is ${Integer.toHexString(it)}", r(it) > g(it) && r(it) > b(it)) }; t.of(0xFF2E8B57.toInt()).let { assertTrue("green is ${Integer.toHexString(it)}", g(it) > r(it)) } }

    private fun page(w: Int, h: Int, f: (Int, Int) -> Int) = IntArray(w * h) { i -> val v = f(i % w, i / w).coerceIn(0, 255); 255 shl 24 or (v shl 16) or (v shl 8) or v }
    private fun text(x: Int, y: Int) = if (y % 24 < 12 && (x / 3) % 3 == 0 && x in 40..560) 20 else 255
    private fun shot(x: Int, y: Int) = (128 + 90 * kotlin.math.sin(x / 31.0) + 50 * kotlin.math.cos(y / 19.0)).toInt()
    @Test fun aPhotographIsFoundAndWordsAreNot() {
        assertTrue(Photos.find(page(600, 900, ::text), 600, 900).isEmpty())
        val one = Photos.find(page(600, 900) { x, y -> if (x in 100..500 && y in 300..600) shot(x, y) else text(x, y) }, 600, 900); assertEquals(1, one.size); one[0].let { assertTrue("${it.l},${it.t},${it.r},${it.b}", abs(it.l - 100) < 30 && abs(it.t - 300) < 30 && abs(it.r - 500) < 30 && abs(it.b - 600) < 30) }
        // a coloured box with words on it is not one
        assertTrue(Photos.find(page(600, 900) { x, y -> if (x in 100..500 && y in 300..600) (if (y % 24 < 12 && (x / 3) % 3 == 0) 20 else 200) else text(x, y) }, 600, 900).isEmpty())
        assertEquals(1, Photos.find(page(400, 300, ::shot), 400, 300).size)
    }
    @Test fun eachLookKeepsItsOwnBrightness() {
        val eye = ReadPrefs(pageColor = Mode.EYE.page, textColor = Mode.EYE.ink).lit(.8f); val night = eye.copy(pageColor = Mode.NIGHT.page, textColor = Mode.NIGHT.ink); assertNull(night.light)
        val both = night.lit(.1f); assertEquals(.1f, both.light); assertEquals(.8f, both.copy(pageColor = Mode.EYE.page, textColor = Mode.EYE.ink).light); assertEquals("colours of his own", null, both.copy(pageColor = 0xFFFFFFFF.toInt()).light)
    }
}
