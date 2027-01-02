package com.imjeex.masar.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imjeex.masar.App
import com.imjeex.masar.app
import com.imjeex.masar.data.percent
import com.imjeex.masar.logic.Days
import com.imjeex.masar.ui.*
import kotlinx.coroutines.delay

/**
 * Counts the reading. A page left open counts for five minutes at most (the reader may have fallen asleep), and a page
 * counts as read when it was looked at for a moment, not when it was flicked past.
 */
class ReadingClock(private val app: App, private val bookId: Long, private val now: () -> Long = System::currentTimeMillis) {
    private var page = -1; private var since = 0L; private var read = 0L
    private var fresh = 0
    private fun close() {
        if (since == 0L) return
        val ms = now() - since
        read += minOf(ms, MAX_PAGE)
        if (ms >= LOOKED && page >= 0 && app.seenPages.add(Triple(bookId, Days.of(now(), app.all.value.prefs.dayStart), page))) fresh++
        since = 0L
    }
    fun onPage(p: Int) { if (p == page && since != 0L) return; val running = since != 0L; close(); page = p; if (running) since = now() }
    fun resume() { if (since == 0L) since = now() }
    fun pause() {
        close()
        val s = read / 1000; val n = fresh; read %= 1000; fresh = 0
        if (s > 0 || n > 0) app.write { library.addReading(bookId, s, n, today()) }
    }
    companion object { const val MAX_PAGE = 5 * 60_000L; const val LOOKED = 2_000L }
}

@Composable
fun rememberReadingClock(bookId: Long): ReadingClock {
    val app = LocalContext.current.app
    val owner = LocalLifecycleOwner.current
    val clock = remember(bookId) { ReadingClock(app, bookId) }
    DisposableEffect(owner, clock) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) clock.resume() else if (e == Lifecycle.Event.ON_PAUSE) clock.pause() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); clock.pause() }
    }
    return clock
}

/** The screen stays on while pages are being turned; ten minutes on one page and the phone may sleep as usual. [on]: false while a voice reads, for whoever listens in bed. */
@Composable
fun KeepScreenOn(page: Int, on: Boolean = true) {
    val window = LocalContext.current.activity()?.window ?: return
    LaunchedEffect(page, on) { if (!on) return@LaunchedEffect window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(10 * 60_000L); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    // from one reader to the other both are there for a moment: the last one to leave lets the screen go
    DisposableEffect(Unit) { readers++; onDispose { if (--readers == 0) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
}
private var readers = 0

/** The activity a screen or a sheet stands in: a sheet wraps it, so the context itself is not always one. */
fun android.content.Context.activity(): Activity? = generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** The brightness the reader chose inside the app: kept while the app is open, and only over a book. */
object Light {
    var level: Float? = null
    fun set(w: android.view.Window, v: Float) { level = v; put(w, v) }
    fun put(w: android.view.Window, v: Float?) { w.attributes = w.attributes.apply { screenBrightness = v ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
}

/** Reading, the book has the whole screen: the phone's bars are away, and come back with the reader's own tools. A finger from the edge brings them for a moment. */
@Composable
fun PhoneBars(show: Boolean) {
    val view = LocalView.current; val window = LocalContext.current.activity()?.window ?: return; val owner = LocalLifecycleOwner.current; val now by androidx.compose.runtime.rememberUpdatedState(show)
    fun put(on: Boolean) = WindowCompat.getInsetsController(window, view).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; if (on) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars()) }
    LaunchedEffect(show) { put(show) }
    // the phone brings them back when the app was left
    DisposableEffect(owner) { full++; val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) put(now) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); if (--full == 0) put(true) } }
}
private var full = 0

/** Clock and battery drawn dark on a light page, and light on a dark one. */
@Composable
fun SystemIcons(darkPage: Boolean) {
    val view = LocalView.current
    val window = LocalContext.current.activity()?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !darkPage; isAppearanceLightNavigationBars = !darkPage } }
}

/** A finger up or down the outer edge changes the brightness, over the book only. */
@Composable
fun BoxScope.BrightnessEdge(kept: Float?, onSet: (Float) -> Unit) {
    val window = LocalContext.current.activity()?.window ?: return
    var level by remember { mutableFloatStateOf(Light.level ?: 0.5f) }
    var showing by remember { mutableStateOf(false) }
    // a ready look has the brightness he gave it last
    LaunchedEffect(kept) { if (kept != null && kept != Light.level) { level = kept; Light.set(window, kept) } }
    DisposableEffect(Unit) { Light.put(window, Light.level); lit++; onDispose { if (--lit == 0) Light.put(window, null) } }
    // narrower than the text margin, so touches on the lines reach them
    Box(Modifier.align(Alignment.CenterStart).width(16.dp).fillMaxHeight().pointerInput(Unit) {
        detectVerticalDragGestures(onDragStart = { level = Light.level ?: level; showing = true }, onDragEnd = { showing = false; onSet(level) }, onDragCancel = { showing = false }) { ch, dy ->
            ch.consume(); level = (level - dy / (size.height * 0.7f)).coerceIn(0.02f, 1f); Light.set(window, level)
        }
    })
    AnimatedVisibility(showing, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
        Row(Modifier.clip(CircleShape).background(c.surfaceContainer).padding(20.dp, 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Sun, null, tint = c.secondary); Text(percent((level * 100).toInt()), style = t.titleMedium, color = c.secondary)
        }
    }
}

private var lit = 0

/** The bar on top of the page. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BoxScope.ReaderTop(show: Boolean, title: String, sub: String?, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) =
    AnimatedVisibility(show, Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it / 3 }, exit = fadeOut() + slideOutVertically { -it / 3 }) {
        Row(Modifier.fillMaxWidth().background(c.background).windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.ArrowRight, "رجوع", Modifier.testTag("back"), c.secondary, onBack)
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                OneLine(title, t.titleSmall, c.secondary)
                if (sub != null) OneLine(sub, t.labelSmall, c.onSurfaceVariant)
            }
            actions()
        }
    }

/** An icon that can be switched on, like the marker. */
@Composable
fun ToolIcon(icon: ImageVector, name: String, on: Boolean, tag: String, onColor: Color = c.tertiary, onInk: Color = c.onTertiary, onClick: () -> Unit) =
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(40.dp).clip(CircleShape).background(onColor))
        IconBtn(icon, name, Modifier.testTag(tag), tint = if (on) onInk else c.onBackground, onClick = onClick)
    }

/** The panel under the page: where the reader is, a slider through the book, and the tools. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BoxScope.ReaderBottom(show: Boolean, page: Int, pages: Int, at: Int, count: Int, rtl: Boolean, onSlide: (Int) -> Unit, onSlideEnd: () -> Unit,
                          above: @Composable () -> Unit = {}, tools: @Composable RowScope.() -> Unit) =
    AnimatedVisibility(show, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut() + slideOutVertically { it / 3 }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.background).windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(20.dp, 12.dp)) {
            above()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("صفحة ${page + 1} من $pages", Modifier.testTag("page_label"), style = t.bodySmall, color = c.onBackground)
                Text(percent((page + 1) * 100 / pages.coerceAtLeast(1)), style = t.titleSmall, color = c.secondary)
            }
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Slider(at.toFloat(), { onSlide(it.toInt()) }, Modifier.testTag("page_slider"), onValueChangeFinished = onSlideEnd, valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = c.tertiary, activeTrackColor = c.tertiary, inactiveTrackColor = c.surfaceContainer))
            }
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer).padding(4.dp), verticalAlignment = Alignment.CenterVertically, content = tools)
        }
    }

@Composable
fun RowScope.Tool(icon: ImageVector, name: String, tag: String, on: Boolean = false, onClick: () -> Unit) =
    Column(Modifier.weight(1f).heightIn(min = 56.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(4.dp, 8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (on) c.tertiary else c.onSurface)
        Text(name, style = t.labelSmall, color = if (on) c.secondary else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** What the finger does now (marking, nailing), with a way out. */
@Composable
fun BoxScope.ModeHint(text: String?, done: String, tag: String, onDone: () -> Unit) =
    AnimatedVisibility(text != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
        var last by remember { mutableStateOf("") }
        if (text != null) last = text
        Row(Modifier.navigationBarsPadding().padding(16.dp).shadow(4.dp, CircleShape).background(c.surfaceContainerHigh).padding(start = 20.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(last, Modifier.weight(1f, fill = false), style = t.bodyMedium, color = c.onSurface)
            Box(Modifier.padding(start = 12.dp).heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 16.dp).testTag(tag), contentAlignment = Alignment.Center) {
                Text(done, style = t.titleSmall, color = c.secondary)
            }
        }
    }

/** He has gone to another place while the voice reads on, or rests: the way back to it. */
@Composable
fun BackToVoice(page: Int?, modifier: Modifier = Modifier, onBack: () -> Unit) = Chip(if (page == null) "ارجع للصوت" else "ارجع للصوت، صفحة ${page + 1}", false, modifier.testTag("to_voice"), Icons.Headphones, onClick = onBack)

@Composable
fun JumpDialog(count: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) = Sheet(onDismiss, "jump_sheet", guard = false, title = "روح لصفحة") {
    var v by remember { mutableStateOf("") }; val n = v.toIntOrNull() ?: 0
    Field(v, { v = digits(it).take(5) }, "من 1 إلى $count", "jump_field", number = true)
    MainButton("روح", Modifier.fillMaxWidth().testTag("jump_go"), enabled = n in 1..count) { onGo(n - 1) }
}
