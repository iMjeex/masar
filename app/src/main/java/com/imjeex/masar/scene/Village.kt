package com.imjeex.masar.scene

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import com.imjeex.masar.logic.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** One wind for everything: gusts cross the picture from left to right, so what stands on the left bends first. */
fun wind(x: Float, t: Float): Float {
    val g = .5f + .5f * sin(t * .55f - x * .0016f) * sin(t * .23f + 1.3f - x * .0007f)
    return .30f + 2.3f * g * g + .5f * sin(t * 2.1f - x * .011f) * (.4f + g) + .28f * sin(t * 3.7f - x * .023f + 1f)
}

/** Where a plant stands: [x], [y] is its foot. */
class Seat(val p: Plant, val x: Float, val y: Float, val size: Float)

/** Draws painted plants that bend: the tip the most, the foot not at all. [dark]: what the night leaves of its colours. */
class PlantBrush(private val art: Art, private val dark: FloatArray) {
    private val rows = 8
    private val mesh = FloatArray((rows + 1) * 2 * 2)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(0xFF14220C.toInt(), PorterDuff.Mode.SRC_IN) }
    private val r = RectF()

    private var lit: Light? = null
    fun light(l: Light) {
        if (l === lit) return; lit = l
        val k = l.night
        fun c(day: Float, night: Float) = ((day.coerceAtMost(1f) * (1 - k) + night * k) * 255).toInt().coerceIn(0, 255)
        paint.colorFilter = LightingColorFilter((c(l.land[0], dark[0]) shl 16) or (c(l.land[1], dark[1]) shl 8) or c(l.land[2], dark[2]), 0)
    }

    /** [x], [y]: its foot. [size]: 1 = as painted. [bend]: the wind on it. */
    fun draw(c: Canvas, p: Plant, x: Float, y: Float, size: Float, bend: Float, t: Float, shadow: Boolean = true) {
        val b = art.plants.getValue(p); val w = b.width * size; val h = b.height * size
        if (h < 1f) return
        if (shadow) { shade.alpha = 120; r.set(x - w * .46f, y - h * .055f, x + w * .46f, y + h * .055f); c.drawBitmap(art.spot, null, r, shade) }
        val push = bend * p.give; var i = 0
        for (row in 0..rows) {
            val u = 1f - row / rows.toFloat()
            val dx = push * u.pow(1.6f) * h * .11f + sin(t * 2.9f + x * .7f + u * 3f) * u * u * h * .010f
            val yy = y - h * u + abs(push) * u * u * h * .010f
            mesh[i++] = x - w / 2 + dx; mesh[i++] = yy; mesh[i++] = x + w / 2 + dx; mesh[i++] = yy
        }
        c.drawBitmapMesh(b, 1, rows, mesh, 0, null, 0, paint)
    }
}

/** What comes up on the village's terraces, in this order, as the day's habits are done. */
val growing = listOf(
    Seat(Plant.PEACH, 800f, 862f, .58f), Seat(Plant.DAISY, 575f, 868f, .54f), Seat(Plant.LAVENDER, 985f, 842f, .54f), Seat(Plant.PINK, 1080f, 908f, .64f), Seat(Plant.DAISY, 890f, 790f, .40f), Seat(Plant.LAVENDER, 335f, 898f, .52f),
    Seat(Plant.GRASS, 690f, 880f, .48f), Seat(Plant.PINK, 725f, 784f, .38f), Seat(Plant.WHEAT, 1045f, 790f, .40f), Seat(Plant.PEACH, 640f, 936f, .64f), Seat(Plant.PINK, 955f, 728f, .32f), Seat(Plant.DAISY, 915f, 922f, .62f),
    Seat(Plant.LAVENDER, 765f, 944f, .62f), Seat(Plant.PINK, 470f, 928f, .58f), Seat(Plant.PEACH, 830f, 716f, .30f), Seat(Plant.GRASS, 1000f, 944f, .56f), Seat(Plant.WHEAT, 600f, 806f, .36f), Seat(Plant.DAISY, 905f, 676f, .24f),
)

/** The living village. The picture is 1280 by 960 of its own units, stands on the lower edge, and the sky goes on above it. */
class Village(private val art: Art) {
    /** [turn]: when it comes up as the day's habits are done; -1 = always there. */
    private class Spot(val p: Plant, val x: Float, val y: Float, val size: Float, val turn: Int)
    private val garden = (listOf(
        Seat(Plant.SLIM, 1118f, 742f, .62f), Seat(Plant.SMALL, 1010f, 728f, .5f), Seat(Plant.SIDR, 1190f, 850f, 1f), Seat(Plant.SMALL, 86f, 858f, .72f),
        Seat(Plant.ROUND, 190f, 930f, .72f), Seat(Plant.FERN, 1262f, 960f, .7f), Seat(Plant.SHORT, 30f, 958f, .7f), Seat(Plant.SHORT, 300f, 945f, .55f),
    ).map { Spot(it.p, it.x, it.y, it.size, -1) } + growing.mapIndexed { i, q -> Spot(q.p, q.x, q.y, q.size, i) }).sortedBy { it.y }

    /** A flight: from [t0] for [len] seconds of a 40 second round, along a curve. */
    private class Flight(val t0: Float, val len: Float, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val size: Float, val ph: Float)
    private val flights = listOf(
        Flight(.6f, 7f, -60f, 330f, 520f, 40f, 1340f, 190f, .24f, 0f), Flight(1f, 7.2f, -90f, 370f, 500f, 90f, 1340f, 150f, .21f, .5f), Flight(1.5f, 7.4f, -60f, 410f, 560f, 130f, 1340f, 240f, .23f, .9f),
        Flight(15f, 6.5f, 1340f, 520f, 800f, 260f, -60f, 300f, .32f, .3f), Flight(15.7f, 6.6f, 1350f, 470f, 820f, 230f, -60f, 260f, .28f, .8f),
        // the two that live here: from roof to roof, away, and home again
        Flight(6f, 2.1f, 352f, 484f, 470f, 340f, 700f, 456f, .15f, .2f), Flight(24f, 2.4f, 700f, 456f, 520f, 330f, 352f, 486f, .15f, .6f),
        Flight(29f, 3f, 462f, 280f, 700f, 40f, 1340f, 120f, .13f, .1f), Flight(35f, 3f, 1340f, 330f, 800f, 60f, 462f, 281f, .13f, .7f),
    )
    private val beat = intArrayOf(0, 1, 2, 3, 3, 2, 1)
    private val rest = intArrayOf(5, 5, 7, 5, 6, 5, 6, 6, 5, 7, 5)

    private val sprite = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val sky = Paint(); private val dot = Paint(Paint.ANTI_ALIAS_FLAG); private val halo = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val m = Matrix(); private val r = RectF(); private val brush = PlantBrush(art, floatArrayOf(.36f, .50f, .58f)); private val flowers = PlantBrush(art, floatArrayOf(.55f, .64f, .78f))     // flowers are seen at night too
    private val land: Any? = if (Build.VERSION.SDK_INT >= 33) Land(art, art.landDay) else null
    private val wet: Any? by lazy { if (Build.VERSION.SDK_INT >= 33) Land(art, art.landRain) else null }
    private val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val drops = java.util.Random(11).let { q -> List(150) { floatArrayOf(q.nextFloat(), q.nextFloat(), .55f + .45f * q.nextFloat()) } }
    private val stars = java.util.Random(7).let { q -> List(120) { floatArrayOf(q.nextFloat() * 1280, q.nextFloat().pow(1.3f), q.nextFloat() * 6.28f, .5f + q.nextFloat()) } }
    private var lit: Light? = null; private var skyH = -1f

    /** [w], [h]: the size on the screen. [t]: seconds. [grown]: how many of the [growing] are up. [foot]: how much of the lower edge is covered. [near]: 0 = the whole village, 1 = closer, towards its terraces. */
    fun draw(c: Canvas, w: Float, h: Float, t: Float, l: Light, grown: Float = growing.size.toFloat(), foot: Float = 0f, near: Float = 0f) {
        val z = 1 + .25f * near; val s = w / 1280f * z; val H = h / s; val top = H - 960f - foot / s     // everything below is in picture units, 0 at the picture's own top
        c.save(); c.translate(-w * (z - 1) * .85f, 0f); c.scale(s, s); c.translate(0f, top)
        if (l !== lit || H != skyH) {
            lit = l; skyH = H; brush.light(l); flowers.light(l)
            sky.shader = LinearGradient(0f, -top, 260f, 400f, l.skyTop, l.skyBottom, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, -top, 1280f, 480f, sky)
        val k = l.night; val day = 1 - k

        if (k > .05f) for (p in stars) {
            val b = k * (.45f + .55f * sin(t * 1.7f * p[3] + p[2])); if (b <= 0) continue
            dot.color = 0xFFF5F2EA.toInt(); dot.alpha = (b * 235).toInt(); c.drawCircle(p[0], -top + p[1] * (top + 330f), .9f + p[3] * .9f, dot)
        }
        if (l.sunY < 420f) {
            spot(c, l.sunX, l.sunY, 330f, 0xFFFFE9B0.toInt(), .55f * day); put(c, art.sun, l.sunX, l.sunY, .56f, 1f)
        }
        if (k > 0f) { val y = 150f - 60f * k; spot(c, 455f, y, 210f, 0xFFE9E2CF.toInt(), .34f * k); put(c, art.moon, 455f, y, .56f, k) }
        val dim = 1 - .62f * k
        grey = l.rain > 0; cloud(c, 1, 560f, -14f, .72f, 9f, t, dim); cloud(c, 0, 60f, -46f, .55f, 14f, t, dim); cloud(c, 2, 1130f, 62f, .55f, 11f, t, dim)

        if (Build.VERSION.SDK_INT >= 33 && land != null) (if (l.rain > 0) wet as Land else land as Land).draw(c, t, l) else stillLand(c, l)

        // mist between the ridges, gone where the village stands
        val a = l.mist * (1 - .35f * k)
        val n = c.saveLayer(700f, 330f, 1280f, 640f, null)
        mist(c, 0, 560f, 372f, 1.25f, 16f, t, (.62f * a).coerceAtMost(1f)); mist(c, 1, 900f, 470f, 1.3f, -11f, t, (.55f * a).coerceAtMost(1f))
        fade.shader = mistEdge; c.drawRect(700f, 330f, 1280f, 640f, fade); c.restoreToCount(n)

        val u = t % 40f
        val fair = k < .55f && l.rain == 0f
        if (fair) homeBirds(c, u, t, l)
        for (p in garden) if (p.turn < 0) brush.draw(c, p.p, p.x, p.y, p.size, wind(p.x, t), t) else { val g = (grown - p.turn).coerceIn(0f, 1f); if (g > 0) flowers.draw(c, p.p, p.x, p.y, p.size * (.25f + .75f * g), wind(p.x, t), t) }
        if (l.rain == 0f) cats(c, t, l)
        if (fair) { doves(c, t, u, l); for (f in flights) fly(c, f, u, l) }
        if (k > .5f) fireflies(c, t, (k - .5f) * 2)
        if (l.rain > 0) rain(c, t, top)
        c.restore()
    }
    private val mistEdge = LinearGradient(700f, 0f, 920f, 0f, 0x00FFFFFF, 0xFFFFFFFF.toInt(), Shader.TileMode.CLAMP)

    /** A light mountain rain in three depths, leaning with the wind. */
    private fun rain(c: Canvas, t: Float, top: Float) {
        val high = top + 960f; val lean = 26f + 10f * sin(t * .4f)
        for (p in drops) {
            val near = p[2]; val len = 26f * near * near + 8f; val y = ((p[1] + t * (.55f + .55f * near)) % 1f) * (high + 80f) - top - 40f; val x = ((p[0] * 1400f - (y + top) * lean / 420f) % 1400f + 1400f) % 1400f - 60f
            streak.color = 0xFFEAF2FA.toInt(); streak.alpha = (70 + 110 * near * near).toInt(); streak.strokeWidth = .9f + 1.5f * near * near; c.drawLine(x, y, x - lean / 420f * len, y + len, streak)
        }
    }
    private var grey = false
    private fun stillLand(c: Canvas, l: Light) {
        r.set(0f, 0f, 1280f, 960f)
        for (below in 0..1) {     // under its lower edge the picture goes on, turned over
            c.save(); if (below == 1) { c.clipRect(0f, 959f, 1280f, 1100f); c.scale(1f, -1f, 0f, 959.5f) }
            c.drawBitmap(if (l.rain > 0) art.landRain else art.landDay, null, r, sprite); if (l.night > 0) { sprite.alpha = (l.night * 255).toInt(); c.drawBitmap(art.landNight, null, r, sprite); sprite.alpha = 255 }
            c.restore()
        }
    }
    private val tints = HashMap<Int, PorterDuffColorFilter>(); private val nightCloud = LightingColorFilter(0xFF8FA3C4.toInt(), 0); private val rainCloud = LightingColorFilter(0xFF9FAABB.toInt(), 0)
    private fun spot(c: Canvas, x: Float, y: Float, radius: Float, color: Int, a: Float) {
        if (a <= .01f) return
        halo.colorFilter = tints.getOrPut(color) { PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }; halo.alpha = (a * 255).toInt().coerceIn(0, 255)
        r.set(x - radius, y - radius, x + radius, y + radius); c.drawBitmap(art.spot, null, r, halo)
    }
    private fun put(c: Canvas, b: Bitmap, x: Float, y: Float, size: Float, a: Float, turn: Float = 0f) {
        m.setTranslate(-b.width / 2f, -b.height / 2f); m.postScale(size, size); if (turn != 0f) m.postRotate(turn); m.postTranslate(x, y)
        sprite.alpha = (a * 255).toInt().coerceIn(0, 255); c.drawBitmap(b, m, sprite); sprite.alpha = 255
    }
    private fun cloud(c: Canvas, i: Int, x0: Float, y: Float, size: Float, v: Float, t: Float, a: Float) {
        val w = art.clouds[i].width * size; val x = ((x0 + v * t + w) % (1280 + w) + (1280 + w)) % (1280 + w) - w
        sprite.colorFilter = if (grey) rainCloud else if (a < .95f) nightCloud else null
        put(c, art.clouds[i], x + w / 2, y + 40 + 2 * sin(t * .5f + i), size, .94f * a); sprite.colorFilter = null
    }
    private fun mist(c: Canvas, i: Int, x0: Float, y: Float, size: Float, v: Float, t: Float, a: Float) {
        val b = art.mists[i]; val w = b.width * size; val x = ((x0 + v * t + w) % (1280 + w) + (1280 + w)) % (1280 + w) - w
        put(c, b, x + w / 2, y + b.height * size / 2 + 4 * sin(t * .4f + i), size, a)
    }
    private fun birdLight(l: Light) { sprite.colorFilter = if (l.night > .02f) LightingColorFilter(((1 - .5f * l.night) * 255).toInt().let { (it shl 16) or (it shl 8) or it }, 0) else null }

    private fun fly(c: Canvas, f: Flight, now: Float, l: Light) {
        val u = (now - f.t0) / f.len; if (u < 0 || u > 1) return
        fun at(u: Float, a: Float, b: Float, d: Float) = (1 - u) * (1 - u) * a + 2 * u * (1 - u) * b + u * u * d
        val u1 = max(0f, u - .01f); val u2 = minOf(1f, u + .01f)
        val vx = at(u2, f.x0, f.x1, f.x2) - at(u1, f.x0, f.x1, f.x2); val vy = at(u2, f.y0, f.y1, f.y2) - at(u1, f.y0, f.y1, f.y2)
        // small birds beat their wings, then drop a little with them still
        val p = (now + f.ph) % 1.6f; val beats = p < 1.15f
        val lift = 18 * f.size * if (beats) p / 1.15f else 1 - (p - 1.15f) / .45f
        val pose = if (beats) beat[((now * 13 + f.ph * 5) % 7).toInt()] else 2
        birdLight(l); val turn = atan2(vy, abs(vx) + 1e-3f) * 180f / PI.toFloat() * .7f
        put(c, (if (vx < 0) art.birdsLeft else art.birds)[pose], at(u, f.x0, f.x1, f.x2), at(u, f.y0, f.y1, f.y2) - lift, f.size * 2, 1f, if (vx < 0) -turn else turn)
        sprite.colorFilter = null
    }
    private fun homeBirds(c: Canvas, u: Float, t: Float, l: Light) {
        birdLight(l)
        fun sit(x: Float, y: Float, size: Float, left: Boolean, ph: Int) {
            val b = (if (left) art.birdsLeft else art.birds)[rest[((t * 1.5f).toInt() + ph) % rest.size]]; put(c, b, x, y - b.height * size, size * 2, 1f)
        }
        if (u < 6f || u > 26.4f) sit(352f, 496f, .15f, false, 0)
        if (u in 8.1f..24f) sit(700f, 466f, .15f, true, 3)
        if (u < 29f || u > 38f) sit(462f, 291f, .13f, true, 6)
        sprite.colorFilter = null
    }
    /** One who goes there and back along a terrace, and rests at each end. [at]: where he is between 0 and 1; [dir]: which way he faces. */
    private class Way(val at: Float, val walking: Boolean, val dir: Int)
    private fun way(t: Float, go: Float, rest: Float): Way {
        val u = ((t % (2 * (go + rest))) + 2 * (go + rest)) % (2 * (go + rest))
        return when { u < go -> Way(u / go, true, 1); u < go + rest -> Way(1f, false, 1); u < 2 * go + rest -> Way(1 - (u - go - rest) / go, true, -1); else -> Way(0f, false, -1) }
    }
    /** [x], [y]: where the feet are. */
    private fun stand(c: Canvas, b: Bitmap, x: Float, y: Float, l: Light, turn: Float = 0f, tall: Float = 1f) {
        halo.colorFilter = tints.getOrPut(0xFF14220C.toInt()) { PorterDuffColorFilter(0xFF14220C.toInt(), PorterDuff.Mode.SRC_IN) }; halo.alpha = 80; r.set(x - b.width * .25f, y - 6f, x + b.width * .25f, y + 6f); c.drawBitmap(art.spot, null, r, halo)
        birdLight(l); m.setTranslate(-b.width / 2f, -b.height.toFloat()); m.postScale(.62f, .62f * tall); if (turn != 0f) m.postRotate(turn); m.postTranslate(x, y); c.drawBitmap(b, m, sprite); sprite.colorFilter = null
    }
    private fun cats(c: Canvas, t: Float, l: Light) {
        fun cat(i: Int, x: Float, y: Float, dir: Int, turn: Float = 0f, tall: Float = 1f) = stand(c, (if (dir < 0) art.catsLeft else art.cats)[i], x, y, l, turn, tall)
        cat(9, 92f, 712f, 1, tall = 1f + .03f * sin(t * 1.4f))                  // asleep on the wall
        cat(8, 868f, 628f, -1, tall = 1f + .012f * sin(t * 2.2f))               // sitting on the far wall
        // the mother walks, and her two come after her
        fun follow(first: Int, lag: Float, x0: Float, y: Float, pace: Float) {
            val w = way(t - lag, 20f, 7f); val x = x0 + 300f * w.at
            val step = if (w.walking) ((t * pace + lag).toInt() and 1) else 0
            val hop = if (w.walking) abs(sin((t * pace + lag) * PI.toFloat())) * 1.5f else if (first > 0) abs(sin(t * 5f + lag)) * 5f * smooth(.6f, 1f, sin(t * .9f + lag)) else 0f
            cat(first + step, x, y - hop + 5f * sin(x * .021f), w.dir)
        }
        follow(4, 4.6f, 545f, 842f, 4.6f); follow(0, 0f, 585f, 866f, 3.2f); follow(2, 2.6f, 560f, 894f, 4.2f)
        // two at play: one on its back, one that leaps at it and draws back
        val p = (t % 5.5f) / 5.5f; val leap = if (p < .12f) p / .12f else if (p < .45f) 1f else if (p < .7f) 1 - (p - .45f) / .25f else 0f
        cat(6, 318f, 900f, 1, turn = 9f * sin(t * 4f) * (.3f + leap))
        cat(7, 424f - 52f * leap, 897f - 26f * sin(PI.toFloat() * if (p < .12f) p / .12f else 0f), -1)
    }
    private fun doves(c: Canvas, t: Float, u: Float, l: Light) {
        fun walker(x0: Float, y: Float, ph: Float) {
            val w = way(t + ph, 6f, 5f); val x = x0 + 44f * w.at
            val pose = if (w.walking) (if ((t * 4f + ph).toInt() % 2 == 0) 0 else 2) else if (sin(t * 3.3f + ph) > .15f) 1 else 0
            stand(c, (if (w.dir < 0) art.dovesLeft else art.doves)[pose], x, y, l)
        }
        walker(1028f, 770f, 0f); walker(1096f, 796f, 4.3f); walker(232f, 838f, 8.1f)
        // a fourth comes down among them, stays, and goes
        fun fly(x: Float, y: Float, left: Boolean) { val pose = intArrayOf(3, 4, 5, 4)[(t * 11f).toInt() % 4]; birdLight(l); put(c, (if (left) art.dovesLeft else art.doves)[pose], x, y, .62f, 1f); sprite.colorFilter = null }
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        when {
            u in 9f..12.5f -> { val k = (u - 9f) / 3.5f; val e = 1 - (1 - k) * (1 - k); fly(mix(1340f, 985f, e), mix(420f, 736f, e) - 90f * sin(PI.toFloat() * e), true) }
            u in 12.5f..31f -> stand(c, art.dovesLeft[if (sin(t * 2.7f) > .3f) 1 else 0], 985f, 752f, l)
            u in 31f..34.5f -> { val k = (u - 31f) / 3.5f; fly(mix(985f, -80f, k * k), mix(736f, 380f, k), true) }
        }
    }
    private fun fireflies(c: Canvas, t: Float, a: Float) {
        for (i in 0 until 11) {
            val x = 120f + i * 104f + 46 * sin(t * .31f + i * 2.1f) + 20 * sin(t * .83f + i); val y = 800f + (i * 37 % 110) + 26 * sin(t * .47f + i * 1.7f)
            val b = smooth(.1f, .9f, .5f + .5f * sin(t * 1.3f + i * 2.4f)); spot(c, x, y, 17f, 0xFFFFD97A.toInt(), .85f * a * b)
        }
    }
}

/** The painted land on the graphics chip: its trees bend, its windows breathe, shadows of clouds pass over it. */
@RequiresApi(33)
private class Land(art: Art, day: Bitmap) {
    private val shader = RuntimeShader(CODE).apply {
        fun pic(name: String, b: Bitmap) = setInputShader(name, BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.MIRROR).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        pic("day", day); pic("night", art.landNight); pic("mask", art.mask)
        setFloatUniform("px", art.landDay.width / 1280f)
        setFloatUniform("mpx", art.mask.width / 1280f)
    }
    private val paint = Paint().apply { this.shader = this@Land.shader }; private val dry = floatArrayOf(1f, 1f, 1f)     // the rain is in the picture already

    fun draw(c: Canvas, t: Float, l: Light) {
        shader.setFloatUniform("t", t); shader.setFloatUniform("k", l.night); shader.setFloatUniform("warm", l.glow); shader.setFloatUniform("tint", if (l.rain > 0) dry else l.land)
        paint.shader = shader      // a changed shader has to be handed over again
        c.drawRect(0f, 0f, 1280f, 1100f, paint)     // under its lower edge the picture goes on, turned over
    }

    companion object {
        private const val CODE = """
uniform shader day; uniform shader night; uniform shader mask;
uniform float px; uniform float mpx; uniform float t; uniform float k; uniform float warm; uniform float3 tint;

float wind(float x) {
    float g = .5 + .5 * sin(t * .55 - x * .0016) * sin(t * .23 + 1.3 - x * .0007);
    return .30 + 2.3 * g * g + .5 * sin(t * 2.1 - x * .011) * (.4 + g) + .28 * sin(t * 3.7 - x * .023 + 1.0);
}
float4 land(float2 p) { return mix(float4(day.eval(p * px)), float4(night.eval(p * px)), k); }

half4 main(float2 p) {
    float4 m = float4(mask.eval(p * mpx));
    float bend = m.r * 24.9 * wind(p.x);
    float2 q = float2(p.x - bend, p.y);
    float leaf = float4(mask.eval(q * mpx)).b;
    float4 c = mix(land(p), land(q), leaf);
    c.rgb *= mix(tint, float3(1.0), k) * (1.0 + .45 * k * smoothstep(640.0, 780.0, p.y));     // the terraces stay clear at night
    float s = (sin(p.x * .0052 - t * .30) + sin(p.y * .009 + p.x * .0031 - t * .21 + 1.7) + sin(p.x * .0019 + p.y * .004 - t * .12)) / 3.0;
    c.rgb *= 1.0 - clamp(s, 0.0, 1.0) * .20 * (1.0 - .6 * k);
    float ph = p.x * .031 + p.y * .047;
    float breath = (1.0 + .5 * sin(t * 3.1 + ph) * sin(t * 1.7 + ph * 2.0)) * m.g * (.10 + .28 * k + .16 * warm);
    c.rgb += breath * float3(.84, .51, .16) * c.a;
    return half4(min(c.rgb, float3(c.a)), c.a);
}
"""
    }
}
