package com.imjeex.masar.ui

import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.scene.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.sin

/** Movement that needs no touch. A test stops it; a phone set to "remove animations" does too. */
object Live {
    @Volatile var moving = true
    @Volatile var at = 3f
}

/** One clock for everything that lives on the screen. It runs only while something of it is in sight. */
class LiveClock { val seconds = mutableFloatStateOf(Live.at); var watchers by mutableIntStateOf(0) }
val LocalLive = staticCompositionLocalOf { LiveClock() }

@Composable
fun rememberLiveClock(): LiveClock {
    val clock = remember { LiveClock() }; val owner = LocalLifecycleOwner.current; val ctx = LocalContext.current; val run by remember { derivedStateOf { clock.watchers > 0 } }
    LaunchedEffect(run) {
        if (run && Live.moving) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@repeatOnLifecycle
            var last = 0L
            while (true) withFrameNanos { n ->
                if (last == 0L) last = n
                else if (n - last > 15_000_000L) { clock.seconds.floatValue += min((n - last) / 1e9f, .1f); last = n }   // a 120 Hz screen gets 60
            }
        }
    }
    return clock
}

/** The place of a living picture: knows whether it is in sight, and takes the seconds only then. */
private class Life(val modifier: Modifier, val now: () -> Float)
@Composable
private fun life(on: Boolean = true): Life {
    val clock = LocalLive.current; var seen by remember { mutableStateOf(false) }; val active = on && seen
    DisposableEffect(active) { if (active) clock.watchers++; onDispose { if (active) clock.watchers-- } }
    // a layer of its own, so its movement does not draw the card around it again
    return Life(Modifier.onVisibilityChanged(minFractionVisible = .01f) { seen = it }.graphicsLayer {}) { if (active) clock.seconds.floatValue else Snapshot.withoutReadObservation { clock.seconds.floatValue } }
}

/** The clock of the screens: every 15 seconds, and at once on coming back. */
@Composable
fun nowMs(): State<Long> {
    val s = remember { mutableLongStateOf(Clock.now()) }; val owner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { s.longValue = Clock.now(); if (!Live.moving) return@repeatOnLifecycle; delay(15_000) } } }
    return s
}

@Composable
fun rememberArt(): Art? {
    val ctx = LocalContext.current
    return produceState(Art.ready) { if (value == null) value = withContext(Dispatchers.Default) { Art.get(ctx) } }.value
}

/** [share] 0..1 of the day's habits: that much of its terraces flowers. [near]: how close it is seen. The cards cover 21 dp of its lower edge. */
@Composable
fun VillageScene(light: Light, modifier: Modifier = Modifier, share: Float = 1f, alive: Boolean = true, near: () -> Float = { 0f }) {
    val grown by animateFloatAsState(share * growing.size, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessVeryLow), label = "village")
    val art = rememberArt(); val village = remember(art) { art?.let { Village(it) } }; val life = life(alive)
    Canvas(modifier.then(life.modifier)) {
        val v = village
        if (v == null) drawRect(androidx.compose.ui.graphics.Color(light.skyBottom)) else { val now = life.now(); drawIntoCanvas { v.draw(it.nativeCanvas, size.width, size.height, now, light, grown, 21.dp.toPx(), near()) } }
    }
}

/** The candle of a learning session. When it is lit the flame leans and trembles by itself. */
@Composable
fun Candle(lit: Boolean, modifier: Modifier = Modifier, seed: Float = 0f, flame: Boolean = true) {
    val art = rememberArt(); val life = life(lit); val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val glow = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(0xFFFFB93D.toInt(), PorterDuff.Mode.SRC_IN) } }
    val off = remember { android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(.12f) }) }
    val fire by animateFloatAsState(if (lit) 1f else 0f, spring(.45f, Spring.StiffnessLow), label = "flame")
    Canvas(modifier.then(life.modifier)) {
        val a = art ?: return@Canvas
        // the holder is as wide as its place, the flame has the space above; the wick is left of the middle, for the handle
        val w = min(size.width, if (flame) size.height / .93f else size.height * a.candle.width / a.candle.height); val small = w < 300; val body = if (small) a.candleSmall else a.candle; val fireArt = if (small) a.flameSmall else a.flame; val s = w / a.candle.width; val left = (size.width - w) / 2; val top = size.height - a.candle.height * s; val now = life.now() + seed
        drawIntoCanvas { cc ->
            val c = cc.nativeCanvas; val cx = left + w * .4145f; val wick = top + 22 * s
            val shake = 1 + .05f * sin(now * 7.3f) * sin(now * 3.1f) + .03f * sin(now * 13f)
            val h = w * .26f * fire * shake; val r = RectF()
            if (fire > .01f) { val q = w * .38f * (1 + .05f * sin(now * 5.1f)); glow.alpha = (150 * fire.coerceIn(0f, 1f)).toInt(); r.set(cx - q, wick - h * .45f - q, cx + q, wick - h * .45f + q); c.drawBitmap(a.spot, null, r, glow) }
            paint.colorFilter = if (fire < .3f) off else null; r.set(left, top, left + w, size.height); c.drawBitmap(body, null, r, paint); paint.colorFilter = null
            if (fire > .01f) {
                val fw = h * a.flame.width / a.flame.height; val lean = (.05f * sin(now * 1.9f) + .035f * sin(now * 4.7f + 1)) * h
                val mesh = FloatArray(5 * 2 * 2); var i = 0
                for (row in 0..4) { val u = 1 - row / 4f; mesh[i++] = cx - fw / 2 + lean * u * u * 2; mesh[i++] = wick - h * u; mesh[i++] = cx + fw / 2 + lean * u * u * 2; mesh[i++] = wick - h * u }
                c.drawBitmapMesh(fireArt, 1, 4, mesh, 0, null, 0, paint)
            }
        }
    }
}
