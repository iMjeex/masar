package com.imjeex.masar.reader

import androidx.compose.animation.core.spring
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import kotlin.math.exp
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * The page turning like paper. Paper does not crease: it rolls. The leaf leaves the page along a line, goes up and over half a
 * roll of radius r, and lies back on the page upside down. All the maths is in "turn space": the spine is the right edge
 * (x = width) and the leaf is lifted from the left edge, as in an Arabic book. An English book is the same thing mirrored.
 * The grabbed point [c] of the left edge has gone [d] pixels in the direction of [n], which leans by [angle].
 */
class Bend(val c: Offset, val d: Float, angle: Float, w: Float) {
    val n = Offset(cos(angle), sin(angle))
    /** Tight at first, loose in the middle of the turn, and never more paper on the roll than has been lifted. */
    val r = min(w * (0.05f + 0.06f * sin(PI.toFloat() * (d / (2f * w)).coerceIn(0f, 1f))), d / PI.toFloat())
    /** Along n, counted from c: the page lies flat beyond this. */
    val flat = (d + PI.toFloat() * r) / 2f
    /** Below this the leaf has come over the roll and lies flat on its face. */
    val over = flat - PI.toFloat() * r
    fun along(p: Offset) = (p.x - c.x) * n.x + (p.y - c.y) * n.y
    fun at(u: Float) = c + n * u
    /** Where the paper that stood at u stands now. */
    fun moved(u: Float): Float { val a = flat - u; return if (a <= 0f) u else if (a < PI.toFloat() * r) flat - r * sin(a / r) else flat + a - PI.toFloat() * r }
}

/**
 * How much the leaf may lean: paper is bound at the spine, so the roll can come up to it but not cross it. A leaf nearly turned
 * stands straight.
 */
fun leanWithin(angle: Float, c: Offset, d: Float, w: Float, h: Float): Float {
    fun fits(a: Float) = Bend(c, d, a, w).let { b -> min(b.along(Offset(w, 0f)), b.along(Offset(w, h))) >= b.flat }
    if (fits(angle)) return angle
    var ok = 0f; var no = 1f
    repeat(14) { val t = (ok + no) / 2f; if (fits(angle * t)) ok = t else no = t }
    return angle * ok
}

/** The part of [poly] where [side] is not negative. */
private fun clip(poly: List<Offset>, side: (Offset) -> Float): List<Offset> {
    val out = ArrayList<Offset>(poly.size + 2)
    for (i in poly.indices) {
        val a = poly[i]; val b = poly[(i + 1) % poly.size]; val sa = side(a); val sb = side(b)
        if (sa >= 0f) out.add(a)
        if ((sa >= 0f) != (sb >= 0f)) out.add(a + (b - a) * (sa / (sa - sb)))
    }
    return out
}

/** The part of the page that stood between [from] and [to] along the turn. */
fun Bend.band(w: Float, h: Float, from: Float, to: Float): List<Offset> =
    clip(clip(listOf(Offset(0f, 0f), Offset(w, 0f), Offset(w, h), Offset(0f, h))) { along(it) - from }) { to - along(it) }

/** One turn in progress: the leaf between pages [top] and top + 1. */
class CurlState {
    var top by mutableIntStateOf(-1)
    var c by mutableStateOf(Offset.Zero)        // the point of the free edge the finger took
    var d by mutableFloatStateOf(0f)            // how far it has gone, up to twice the page's width
    var lean by mutableFloatStateOf(0f)         // and how slanted
    var aim = 0f; var aimLean = 0f              // where the finger wants them
    var busy = false            // settling after the finger left
    var turn = 0                // which turn this is; the settling of an earlier one must not end a later one
    var to = -1                 // the page it is settling on
    var job: kotlinx.coroutines.Job? = null
    val under get() = if (top < 0) -1 else top + 1
    fun reset() { turn++; top = -1; busy = false }
}

/** Takes horizontal drags over from the page and turns them into a fold. Taps and long presses pass through. */
fun Modifier.curlGesture(
    curl: CurlState, pager: PagerState, count: Int, mirrored: Boolean, enabled: Boolean, scope: CoroutineScope,
): Modifier = pointerInput(curl, pager, count, mirrored, enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // a quick next swipe does not wait for the last page to lie down: that turn is finished on the spot
        var from = pager.currentPage
        if (curl.busy) {
            curl.job?.cancel()
            if (curl.to in 0 until count) { from = curl.to; if (from != pager.currentPage) pager.requestScrollToPage(from) }
            curl.reset()
        }
        if (curl.top >= 0) return@awaitEachGesture
        val w = size.width.toFloat(); val h = size.height.toFloat()
        fun dxOf(x: Float) = (x - down.position.x) * (if (mirrored) -1f else 1f)
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var forward = true
        var started = false
        var ignore = false
        var swallow = false        // a swipe that turns nothing must not become a long press on the text
        var released = false
        try {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPosition(ch.uptimeMillis, ch.position)
                // (a touch the phone took away for its own gesture comes as a lifted finger already used up: the page goes back)
                if (!ch.pressed) { released = !ch.isConsumed; if (started) ch.consume(); break }
                val dx = dxOf(ch.position.x); val dy = ch.position.y - down.position.y
                if (!started && !ignore) {
                    val moved = hypot(dx, dy)
                    if (ev.changes.size > 1 || (moved <= viewConfiguration.touchSlop && ch.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis)) ignore = true
                    else if (moved > viewConfiguration.touchSlop) {
                        forward = dx > 0
                        val target = if (forward) from + 1 else from - 1
                        // a corner pulled up or down turns too; only a mostly upright stroke is not a turn
                        if (abs(dx) <= abs(dy) * 0.6f || target < 0 || target >= count) { ignore = true; swallow = true }
                        else {
                            started = true
                            curl.c = Offset(0f, down.position.y.coerceIn(0f, h))
                            curl.d = if (forward) 0f else 2f * w; curl.lean = 0f
                            curl.aim = curl.d; curl.aimLean = 0f
                            curl.top = if (forward) from else from - 1
                            curl.job = null
                        }
                    }
                }
                if (swallow) ch.consume()
                if (started) {
                    // forward, the free edge goes with the finger; back, the roll itself comes under the finger
                    val at = if (mirrored) w - ch.position.x else ch.position.x
                    curl.aim = (if (forward) dx * 1.25f else 2f * at - PI.toFloat() * w * 0.1f).coerceIn(0f, 2f * w)
                    // taken near a corner, that corner comes first; the finger going up or down leans the leaf a little more
                    val corner = -(curl.c.y / h - 0.5f) * 0.36f
                    val pull = atan2(dy, abs(dx) + w * 0.45f) * 0.4f
                    curl.aimLean = (corner + pull).coerceIn(-0.34f, 0.34f)
                    // the leaf comes after the finger with a little softness, frame by frame, instead of jumping with each touch;
                    // once it is there nothing runs until the finger moves again
                    if (curl.job?.isActive != true) curl.job = scope.launch {
                        var last = 0L
                        while (abs(curl.aim - curl.d) > 0.5f || abs(curl.aimLean - curl.lean) > 0.002f) withFrameNanos { t ->
                            if (last != 0L) {
                                val dt = (t - last).toFloat()
                                curl.d += (curl.aim - curl.d) * (1f - exp(-dt / 40_000_000f))
                                // paper is slow to lean: it does not flap with every small move of the finger
                                curl.lean += (curl.aimLean - curl.lean) * (1f - exp(-dt / 110_000_000f))
                            }
                            last = t
                        }
                    }
                    if (ch.positionChange() != Offset.Zero) ch.consume()
                }
            }
        } finally {
            if (started) {
                curl.job?.cancel()
                val fast = 250.dp.toPx()
                val v = if (released) tracker.calculateVelocity().x * (if (mirrored) -1f else 1f) else 0f
                val turned = curl.d / (2f * w)
                val done = released && if (forward) v > fast || (turned > 0.18f && v > -fast) else v < -fast || (turned < 0.82f && v < fast)
                val end = if (done == forward) 2f * w else 0f
                val start = curl.d; val lean = curl.lean
                val to = if (!done) from else if (forward) from + 1 else from - 1
                curl.busy = true; curl.to = to
                val mine = curl.turn
                curl.job = scope.launch {
                    try {
                        // it goes on at the speed the finger gave it, and settles like a weight on a soft spring, without a bounce
                        val speed = (v * (if (forward) 1.25f else 2f)).coerceIn(-9f * w, 9f * w)
                        animate(start, end, speed, spring(dampingRatio = 1f, stiffness = 210f, visibilityThreshold = 2f)) { x, _ ->
                            curl.d = x.coerceIn(0f, 2f * w)
                            curl.lean = if (start == end) 0f else lean * ((end - curl.d) / (end - start)).coerceIn(0f, 1f)
                        }
                        // (the pages were cut anew meanwhile: the number no longer means the same page)
                        if (to != from && curl.turn == mine) pager.scrollToPage(to)
                    } finally { if (curl.turn == mine) curl.reset() }
                }
            }
        }
    }
}

/**
 * Keeps the two pages of a turn lying on each other, the one being turned on top, where the pager would slide them. The page
 * is painted once at the start of a turn and only moved after that.
 */
fun Modifier.curlPage(index: Int, curl: CurlState, pager: PagerState, rtl: Boolean, mirrored: Boolean, paper: Color): Modifier =
    this.layout { m, box -> val p = m.measure(box); layout(p.width, p.height) { p.place(0, 0, zIndex = if (index == curl.top) 1f else 0f) } }
        .graphicsLayer {
            if (curl.top >= 0 && (index == curl.top || index == curl.under)) {
                val off = index - pager.currentPage - pager.currentPageOffsetFraction
                translationX = off * size.width * (if (rtl) 1f else -1f)
            }
        }
        .drawWithCache {
            val print = obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
            val ghost = obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen; alpha = 0.1f }
            var painted = -1
            onDrawWithContent {
                val turning = curl.top >= 0 && (index == curl.top || index == curl.under)
                if (!turning) { painted = -1; if (curl.top < 0) drawContent(); return@onDrawWithContent }
                if (painted != curl.turn) {
                    painted = curl.turn
                    print.record { this@onDrawWithContent.drawContent() }
                    if (index == curl.top) ghost.record { drawLayer(print) }
                }
                val b = Bend(curl.c, curl.d, leanWithin(curl.lean, curl.c, curl.d, size.width, size.height), size.width)
                if (index == curl.top) drawTurned(b, mirrored, paper, print, ghost) else drawUncovered(b, mirrored, print)
            }
        }

/** The hollow of the binding and the outer edge: the page darkens a little at both sides, as in a real book. */
fun Modifier.bookEdges(): Modifier = drawBehind {
    val d = 17.dp.toPx()
    val stops = arrayOf(0f to 0.24f, 0.33f to 0.13f, 0.66f to 0.04f, 1f to 0f).map { (at, a) -> at to SHADE.copy(alpha = a) }.toTypedArray()
    drawRect(Brush.horizontalGradient(*stops, startX = 0f, endX = d), size = Size(d, size.height))
    drawRect(Brush.horizontalGradient(*stops, startX = size.width, endX = size.width - d), topLeft = Offset(size.width - d, 0f), size = Size(d, size.height))
}

/** Shadows on paper are a warm dark brown, not grey. */
private val SHADE = Color(0xFF2B1D0A)

/** A shadow that is [alpha] at its start and dies away softly, not in a straight line. */
private fun soft(alpha: Float, from: Offset, to: Offset) = Brush.linearGradient(
    0f to SHADE.copy(alpha = alpha), 0.2f to SHADE.copy(alpha = alpha * 0.62f), 0.45f to SHADE.copy(alpha = alpha * 0.28f),
    0.7f to SHADE.copy(alpha = alpha * 0.09f), 1f to Color.Transparent, start = from, end = to)

private fun pathOf(points: List<Offset>, mirrored: Boolean, w: Float) = Path().apply {
    points.forEachIndexed { i, p ->
        val x = if (mirrored) w - p.x else p.x
        if (i == 0) moveTo(x, p.y) else lineTo(x, p.y)
    }
    close()
}

/** The next page, where the leaf has left it, in the wide soft shade of the roll above it. */
private fun DrawScope.drawUncovered(b: Bend, mirrored: Boolean, print: GraphicsLayer) {
    val w = size.width; val h = size.height
    if (b.d < 1f) return
    val open = b.band(w, h, -1e6f, b.flat); if (open.size < 3) return
    fun scr(p: Offset) = if (mirrored) Offset(w - p.x, p.y) else p
    val edge = b.flat - b.r * 0.9f
    clipPath(pathOf(open, mirrored, w)) {
        drawLayer(print)
        drawRect(soft(0.3f, scr(b.at(edge)), scr(b.at(edge - min(90.dp.toPx(), b.d * 0.5f)))))
    }
}

private const val STRIPS = 6

private fun DrawScope.drawTurned(b: Bend, mirrored: Boolean, paper: Color, print: GraphicsLayer, ghost: GraphicsLayer) {
    val w = size.width; val h = size.height
    if (b.d < 1f) { drawLayer(print); return }
    fun scr(p: Offset) = if (mirrored) Offset(w - p.x, p.y) else p
    val sn = if (mirrored) Offset(-b.n.x, b.n.y) else b.n; val sc = scr(b.c)
    val near = min(1f, b.d / 60.dp.toPx())      // the shadows grow with the first bit of lifting
    val back = lerp(paper, Color.White, if (paper.luminance() < 0.4f) 0.07f else 0.15f)
    fun put(l: List<Offset>, move: (Float) -> Float) = l.map { p -> val u = b.along(p); p + b.n * (move(u) - u) }

    val kept = b.band(w, h, b.flat, 1e6f)
    val flap = put(b.band(w, h, -1e6f, b.over), b::moved)
    if (kept.size > 2) clipPath(pathOf(kept, mirrored, w)) {
        drawLayer(print)
        // the leaf's shadow on the page under it: soft on all sides, rounder than its corners
        if (flap.size > 2) {
            val path = pathOf(flap, mirrored, w); val reach = 10.dp.toPx() + b.r * 0.9f
            for (i in 1..18) { val f = i / 18f; drawPath(path, SHADE.copy(alpha = near * (0.031f * (1f - f).pow(1.2f) + 0.002f)), style = Stroke(2f * reach * f, join = StrokeJoin.Round)) }
        }
    }

    // the light comes from above: paper is darker the steeper it stands
    val steps = (0..8).map { it / 8f }
    fun shade(k: Float) = Brush.linearGradient(*steps.map { x -> x to SHADE.copy(alpha = k * near * (1f - sqrt(1f - x * x))) }.toTypedArray(), start = scr(b.at(b.flat)), end = scr(b.at(b.flat - b.r)))
    val rising = shade(0.5f); val falling = shade(0.42f)
    /** The paper that stood from [from] to [to], where it stands now, with what is printed on it pressed together as a round side is seen from above. */
    fun strip(from: Float, to: Float, turned: Boolean, under: Boolean = false) {
        val x0 = b.moved(from); val x1 = b.moved(to)
        var k = (x1 - x0) / (to - from); if (abs(k) < 0.02f) k = if (turned) -0.02f else 0.02f
        val shape = put(b.band(w, h, from, to)) { x0 + k * (it - from) }; if (shape.size < 3) return
        // plain paper first, a hair wider: between two smooth edges the page under them would show as a dotted line
        if (under) { val x = ((b.flat - (x0 + x1) / 2f) / b.r).coerceIn(0f, 1f); val path = pathOf(shape, mirrored, w); val col = lerp(back, SHADE, 0.42f * near * (1f - sqrt(1f - x * x))); drawPath(path, col); drawPath(path, col, style = Stroke(1.6f)); return }
        // p + n * (x0 + k * (u - from) - u), with u = n.p - n.c
        val e = k - 1f; val t = x0 - k * from - e * (sn.x * sc.x + sn.y * sc.y)
        val m = Matrix().apply {
            values[Matrix.ScaleX] = 1f + e * sn.x * sn.x; values[Matrix.SkewX] = e * sn.x * sn.y; values[Matrix.TranslateX] = sn.x * t
            values[Matrix.SkewY] = e * sn.x * sn.y; values[Matrix.ScaleY] = 1f + e * sn.y * sn.y; values[Matrix.TranslateY] = sn.y * t
        }
        clipPath(pathOf(shape, mirrored, w)) {
            if (turned) drawRect(back)
            withTransform({ transform(m) }) { drawLayer(if (turned) ghost else print) }
            drawRect(if (turned) falling else rising)
        }
    }
    if (b.r > 0.5f) {
        val q = b.r * PI.toFloat() / 2f
        // first the side going up, then the side coming over on top of it; each a hair wider than its place, so no line shows between two
        for (i in 0 until STRIPS) strip(b.flat - q * (i + 1) / STRIPS - 0.6f, b.flat - q * i / STRIPS, false)
        for (first in listOf(true, false)) for (i in 0 until STRIPS) strip(b.flat - q - q * (i + 1) / STRIPS, b.flat - q - q * i / STRIPS + 0.6f, true, under = first)
    }
    if (flap.size > 2) {
        // flat again, upside down: the print shows through from the other side, very faint. Nothing on paper shines
        val from = b.over - 1f; val x0 = b.moved(from); val t = x0 + from + 2f * (sn.x * sc.x + sn.y * sc.y)
        val m = Matrix().apply {
            values[Matrix.ScaleX] = 1f - 2f * sn.x * sn.x; values[Matrix.SkewX] = -2f * sn.x * sn.y; values[Matrix.TranslateX] = sn.x * t
            values[Matrix.SkewY] = -2f * sn.x * sn.y; values[Matrix.ScaleY] = 1f - 2f * sn.y * sn.y; values[Matrix.TranslateY] = sn.y * t
        }
        val over = b.band(w, h, -1e6f, b.over + 2f).map { p -> val u = b.along(p); p + b.n * (x0 + from - 2f * u) }          // laid a little over the last of the roll
        clipPath(pathOf(over, mirrored, w)) { drawRect(back); withTransform({ transform(m) }) { drawLayer(ghost) } }
    }
}
