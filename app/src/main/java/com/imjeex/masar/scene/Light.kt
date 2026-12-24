package com.imjeex.masar.scene

import com.imjeex.masar.logic.Sun
import com.imjeex.masar.logic.smooth
import kotlin.math.abs

/** The light of a moment, worked out from where the real sun stands. */
class Light(
    /** 0 = day, 1 = night. */
    val night: Float,
    /** Warmth of sunset or pink of dawn, 0..1. */
    val glow: Float,
    val skyTop: Int, val skyBottom: Int,
    /** How the painted land is coloured (red, green, blue). */
    val land: FloatArray,
    /** Sun in the 1280 wide picture; below about 330 it is behind the ridges. */
    val sunX: Float, val sunY: Float,
    val mist: Float,
    /** It rains, 0 or 1. */
    val rain: Float = 0f,
) {
    /** Dark sky: light letters on it. */
    val darkSky: Boolean = (0.30f * (skyTop shr 16 and 255) + 0.59f * (skyTop shr 8 and 255) + 0.11f * (skyTop and 255)) < 128

    companion object {
        private class Stop(val alt: Float, val top: Long, val bottom: Long, val r: Float, val g: Float, val b: Float)
        private val rise = listOf(
            Stop(-14f, 0xFF07122F, 0xFF1D3A69, 1f, 1f, 1f), Stop(-7f, 0xFF26396D, 0xFF8E7A9E, .97f, .96f, 1.08f),
            Stop(0f, 0xFF8397BF, 0xFFF7C3A0, 1f, .95f, 1.02f), Stop(12f, 0xFF9FC7D8, 0xFFFCE6C2, 1.02f, 1.01f, 1.02f), Stop(32f, 0xFF8CC3DB, 0xFFF3EDD3, 1.02f, 1.05f, 1.08f),
        )
        private val set = listOf(
            Stop(-14f, 0xFF07122F, 0xFF1D3A69, 1f, 1f, 1f), Stop(-7f, 0xFF2D356F, 0xFFB76C74, 1.02f, .93f, .98f),
            Stop(0f, 0xFFDD7A62, 0xFFFFBC68, 1.07f, .94f, .90f), Stop(14f, 0xFFF6A67A, 0xFFFFD48C, 1.02f, .99f, .94f), Stop(34f, 0xFF8CC3DB, 0xFFF3EDD3, 1.02f, 1.05f, 1.08f),
        )
        private fun mix(a: Long, b: Long, u: Float): Int {
            fun c(s: Int) = ((a shr s and 255) + ((b shr s and 255) - (a shr s and 255)) * u).toInt()
            return (0xFF shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
        }

        /** The real sky; now and then, by day, a light rain passes. */
        fun at(ms: Long): Light = of(Sun.altitude(ms).toFloat(), Sun.hourAngle(ms).toFloat()).let { if (passing(ms) && it.night < .02f) rainy() else it }
        /** One day in six, for about two hours: always the same day and hour for the same date. */
        fun passing(ms: Long): Boolean { val hour = ms / 3_600_000 + 3; val r = java.util.Random(hour / 24 * 31 + 7); return r.nextInt(6) == 0 && hour % 24 - (13 + r.nextInt(3)) in 0..1 }
        fun rainy() = Light(0f, 0f, 0xFF4F6A86.toInt(), 0xFFB4BCC8.toInt(), floatArrayOf(.80f, .92f, .88f), 0f, 999f, 1.15f, 1f)
        /** The view of a foggy dawn has more of it than the real one. */
        private fun Light.misty() = Light(night, glow, skyTop, skyBottom, land, sunX, sunY, 1.7f)
        /** The five views he can choose; 0 is the real sky. */
        fun view(i: Int, ms: Long): Light = when (i) { 1 -> of(-1.5f, -88f).misty(); 2 -> of(26f, -48f); 3 -> of(5f, 76f); 4 -> of(-25f, 160f); 5 -> rainy(); else -> at(ms) }

        fun of(alt: Float, hour: Float): Light {
            val stops = if (hour < 0) rise else set
            val a = alt.coerceIn(stops.first().alt, stops.last().alt); val i = stops.indexOfLast { it.alt <= a }.coerceAtMost(stops.size - 2)
            val p = stops[i]; val q = stops[i + 1]; val u = (a - p.alt) / (q.alt - p.alt); fun l(x: Float, y: Float) = x + (y - x) * u
            return Light(
                night = smooth(1f, -11f, alt), glow = 1 - smooth(0f, 13f, abs(alt + 1f)),
                skyTop = mix(p.top, q.top, u), skyBottom = mix(p.bottom, q.bottom, u), land = floatArrayOf(l(p.r, q.r), l(p.g, q.g), l(p.b, q.b)),
                // it comes up behind the village, passes left of the greeting, and goes down behind the far ridge
                sunX = 490f + hour / 90f * 470f, sunY = 318f - alt.coerceAtMost(48f) * 4.4f,
                mist = if (hour < 0) 1f - .45f * smooth(8f, 40f, alt) else .55f + .2f * smooth(10f, -5f, alt),
            )
        }
    }
}
