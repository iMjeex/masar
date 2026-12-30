package com.imjeex.masar.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.imjeex.masar.data.Fonts
import com.imjeex.masar.data.ReadPrefs
import com.imjeex.masar.pdf.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** A page of the book laid out anew on lines as wide as the screen: its own words larger or further apart, or written in another letter. */
class LaidSheet(val width: Int, val height: Int, val map: PageMap, val written: Boolean, private val pieces: List<Piece>, private val texts: List<Written>) {
    class Piece(val from: ImageBitmap, val src: IntOffset, val size: IntSize, val at: IntOffset, val to: IntSize, val photo: Boolean = false)
    class Written(val text: String, val x: Float, val base: Float, val size: Float, val color: Int)

    fun draw(s: DrawScope, tone: Tone, face: android.graphics.Typeface?) = with(s) {
        for (p in pieces) drawImage(p.from, p.src, p.size, p.at, p.to, colorFilter = if (p.photo && tone.dark) null else tone.filter, filterQuality = FilterQuality.Medium)
        if (texts.isNotEmpty()) drawIntoCanvas { cv -> val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face }
            for (w in texts) { pen.textSize = w.size; pen.color = tone.of(w.color); cv.nativeCanvas.drawText(w.text, w.x, w.base, pen) } }
    }

    companion object {
        /** Null when the page is to be shown as it is: he changed nothing, or it has no words to lay. */
        suspend fun make(ctx: Context, pdf: BookPages, index: Int, seen: PageSeen, text: String, p: ReadPrefs, screen: Int, tallScreen: Int, width: Int): LaidSheet? {
            if (!p.relaid || seen.words.isEmpty()) return null
            // as large as the page itself is shown when it fits the screen, and then as he chose
            val shown = pdf.render(index, screen, p.crop); val ratio = shown.bitmap.width.toFloat() / shown.bitmap.height; val across = minOf(screen.toFloat(), tallScreen * ratio) / (shown.right - shown.left)
            val want = across * p.size; val drawn = want.roundToInt().coerceIn(500, 2400); val full = pdf.render(index, drawn, false).bitmap; val k = want / drawn
            return withContext(Dispatchers.Default) {
                val w = full.width; val h = full.height; val px = IntArray(w * h); full.getPixels(px, 0, w, 0, 0, w, h)
                val words = seen.words; val cut = Relay.cut(px, w, h, words); if (cut.ink.all { it == null }) return@withContext null
                val face = if (p.letter.isNotEmpty() && seen.sound) Fonts.get(ctx, p.letter) else null
                val pr = cut.paper shr 16 and 255; val pg = cut.paper shr 8 and 255; val pb = cut.paper and 255
                /** The colour without the paper under it: a soft edge is thin ink, not grey ink. */
                fun lift(c: Int): Int { val r = ((c shr 16 and 255) + 255 - pr).coerceIn(0, 255); val g = ((c shr 8 and 255) + 255 - pg).coerceIn(0, 255); val b = ((c and 255) + 255 - pb).coerceIn(0, 255)
                    val a = 255 - minOf(r, g, b); if (a == 0) return 0
                    fun u(v: Int) = ((v - (255 - a)) * 255 / a).coerceIn(0, 255)
                    return a shl 24 or (u(r) shl 16) or (u(g) shl 8) or u(b) }
                var wide: ((Int) -> Float)? = null; var least = 0f; val sizes = FloatArray(words.size); val said = Array(words.size) { "" }
                if (face != null) {
                    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 200f }; val b = Rect(); pen.getTextBounds("الك", 0, 3, b)
                    // a line's letters are as high as the line stands over its base; a heading's are higher than the body's
                    val rise = words.map { (it.base - it.spot.top) * h }; val body = rise.sorted()[rise.size / 2]
                    for (i in words.indices) { val f = rise[i] / body; val one = if (f in .72f..1.3f) body else rise[i]; sizes[i] = one * k * 200f / -b.top.toFloat().coerceAtMost(-1f); said[i] = (if (words[i].rtl) "\u200F" else "") + words[i].text }
                    pen.textSize = sizes.sorted()[sizes.size / 2]; least = pen.fontSpacing * .82f
                    wide = { i -> pen.textSize = sizes[i]; pen.measureText(said[i]) }
                }
                val laid = Relay.lay(cut, words, width.toFloat(), k, p.spacing, p.justify, wide, least)
                val pieces = ArrayList<Piece>(); val texts = ArrayList<Written>()
                if (face != null) for (q in laid.words) { val b = cut.ink[q.word]!!; var dark = 0; var c = 0
                    for (y in b.t until b.b step 2) for (x in b.l until b.r step 2) { val i = y * w + x; if (cut.owner[i] == q.word + 1) { val v = lift(px[i]); if (v ushr 24 > dark) { dark = v ushr 24; c = v } } }
                    texts.add(Written(said[q.word], q.x, q.base, sizes[q.word] * q.scale / k, c or (255 shl 24))) }
                else {
                    // the words side by side on a few sheets: one picture each would be too many for the phone to hold
                    var sheet: Bitmap? = null; var img: ImageBitmap? = null; var x0 = 0; var y0 = 0; var high = 0; val side = maxOf(1024, laid.words.maxOfOrNull { cut.ink[it.word]!!.w + 2 } ?: 0)
                    for (q in laid.words) { val b = cut.ink[q.word]!!
                        if (x0 + b.w + 1 > side) { x0 = 0; y0 += high + 1; high = 0 }
                        if (sheet == null || y0 + b.h + 1 > sheet.height) { sheet = Bitmap.createBitmap(side, maxOf(1024, b.h + 2), Bitmap.Config.ARGB_8888); img = sheet.asImageBitmap(); x0 = 0; y0 = 0; high = 0 }
                        val row = IntArray(b.w * b.h) { j -> val i = (b.t + j / b.w) * w + b.l + j % b.w; if (cut.owner[i] == q.word + 1) lift(px[i]) else 0 }
                        sheet.setPixels(row, 0, b.w, x0, y0, b.w, b.h)
                        pieces.add(Piece(img!!, IntOffset(x0, y0), IntSize(b.w, b.h), IntOffset(q.x.roundToInt(), q.y.roundToInt()), IntSize((b.w * q.scale).roundToInt().coerceAtLeast(1), (b.h * q.scale).roundToInt().coerceAtLeast(1))))
                        x0 += b.w + 1; high = maxOf(high, b.h) }
                }
                for (q in laid.pictures) { val b = cut.pictures[q.picture]; val one = IntArray(b.w * b.h) { j -> val i = (b.t + j / b.w) * w + b.l + j % b.w; if (cut.owner[i] > 0) 0 else px[i] or (255 shl 24) }
                    pieces.add(Piece(Bitmap.createBitmap(one, b.w, b.h, Bitmap.Config.ARGB_8888).asImageBitmap(), IntOffset.Zero, IntSize(b.w, b.h), IntOffset(q.x.roundToInt(), q.y.roundToInt()), IntSize((b.w * q.scale).roundToInt().coerceAtLeast(1), (b.h * q.scale).roundToInt().coerceAtLeast(1)), Photos.find(one, b.w, b.h).any { it.l == 0 && it.t == 0 && it.r == b.w && it.b == b.h })) }
                LaidSheet(width, laid.height.roundToInt(), PageMap(text, laid.spots.filter { it.second >= 0 }), face != null, pieces, texts)
            }
        }
    }
}

/** A place in the page to be shown: a page, a letter of its text, and [serial] to tell two askings apart. [flash]: how many letters to light for a moment. */
class Focus(val page: Int, val offset: Int, val flash: Int = 0, val serial: Long = System.nanoTime())

/** What lies over the words of a page. */
class Marks(val voice: List<Spot> = emptyList(), val pens: List<Spot> = emptyList(), val picked: List<Spot> = emptyList(), val nail: Float? = null)

/** Paints [marks] with places that [x] and [y] put on this drawing. On light paper a pen darkens what it covers and the letters stay; on dark paper it is a thin light over them. */
fun DrawScope.paintMarks(marks: Marks, night: Boolean, x: (Float) -> Float, y: (Float) -> Float) {
    fun pen(l: List<Spot>, color: Color, strong: Float) = l.forEach { s ->
        val a = Offset(x(s.left), y(s.top)); val b = Offset(x(s.right), y(s.bottom)); val pad = 2.dp.toPx()
        drawRoundRect(color.copy(alpha = if (night) strong * .45f else strong), Offset(a.x - pad, a.y - pad / 2), Size(b.x - a.x + 2 * pad, b.y - a.y + pad), CornerRadius((b.y - a.y) * .18f), blendMode = if (night) BlendMode.SrcOver else BlendMode.Multiply)
    }
    pen(marks.voice, Color(0xFFCFA277), .5f); pen(marks.pens, Color(com.imjeex.masar.data.MARKER), .8f); pen(marks.picked, Color(0xFF8FB4C9), if (night) 1f else .7f)
    if (marks.nail != null) { val at = y(marks.nail); val red = Color(NAIL); drawRect(red.copy(alpha = 0.8f), Offset(0f, at), Size(size.width, 2.dp.toPx())); drawCircle(red, 6.dp.toPx(), Offset(size.width - 10.dp.toPx(), at)) }
}
const val NAIL = 0xFFC4482C.toInt()

/** What a finger does on a page. The places are parts of the page's width and height. */
class Touches(val tap: (Float, Float) -> Unit, val hold: (Float, Float) -> Unit, val drag: (Float, Float, Float, Float) -> Unit, val mark: (IntRange) -> Unit)

/** A page that is laid anew: longer than the screen, it moves up and down under the finger. The phone's bars come and go over it, and it stands still. [follow]: it goes along with the voice. [onHand]: he moved it himself; is what the voice says still in sight? */
@OptIn(kotlinx.coroutines.FlowPreview::class, ExperimentalLayoutApi::class)
@Composable
fun LaidPageView(sheet: LaidSheet, index: Int, tone: Tone, paper: Color, face: android.graphics.Typeface?, night: Boolean, marks: Marks, marker: Boolean, focus: Focus?, current: Boolean, follow: Boolean, touches: Touches, onHand: (Boolean) -> Unit, onSeen: (Int) -> Unit) {
    val density = LocalDensity.current; val scroll = remember { ScrollState(0) }; val now by rememberUpdatedState(touches); val map by rememberUpdatedState(sheet.map)
    val top = WindowInsets.statusBarsIgnoringVisibility.getTop(density) + with(density) { 28.dp.roundToPx() }; val bottom = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density) + with(density) { 48.dp.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("laid_page_$index")) {
        val high = with(density) { maxHeight.roundToPx() }; val side = (with(density) { maxWidth.roundToPx() } - sheet.width) / 2f
        val room = maxOf(high, sheet.height + top + bottom)
        fun x(v: Float) = ((v - side) / sheet.width).coerceIn(0f, 1f)
        fun y(v: Float) = (v - top) / sheet.height
        // the same words stay in sight when their size changes, and the place asked for comes into sight
        var seen by remember { mutableIntStateOf(focus?.offset ?: 0) }
        suspend fun show(offset: Int, quick: Boolean) { val s = map.spots(offset, offset + 1).firstOrNull() ?: return; val to = if (offset <= map.from(0f)) 0 else (s.top * sheet.height).toInt(); if (quick) scroll.scrollTo(to) else scroll.animateScrollTo(to) }
        LaunchedEffect(sheet, room) { withFrameNanos { }; show(seen, true) }
        LaunchedEffect(focus?.serial) { focus?.let { seen = it.offset; withFrameNanos { }; show(it.offset, true) } }
        val said by rememberUpdatedState(marks.voice); val hand by rememberUpdatedState(onHand); var held by remember { mutableStateOf(false) }
        fun inSight() = said.any { s -> top + s.bottom * sheet.height - scroll.value > 0 && top + s.top * sheet.height - scroll.value < high }
        LaunchedEffect(scroll) { scroll.interactionSource.interactions.collect { if (it is DragInteraction.Start) held = true } }
        LaunchedEffect(sheet) { snapshotFlow { scroll.isScrollInProgress }.collect { going -> if (!going && held) { held = false; if (said.isNotEmpty()) hand(inSight()) } } }
        LaunchedEffect(marks.voice.firstOrNull(), follow) { if (follow && !held) marks.voice.firstOrNull()?.let { s -> val at = top + s.top * sheet.height - scroll.value; if (at < top || at > high * .68f) scroll.animateScrollTo((s.top * sheet.height).toInt().coerceAtLeast(0)) } }
        // what the voice says has come into sight again by itself: they go on together
        LaunchedEffect(marks.voice.firstOrNull(), follow, current) { if (current && !follow && !held && marks.voice.isNotEmpty()) { withFrameNanos { }; if (inSight()) hand(true) } }
        LaunchedEffect(sheet, current) { if (current) snapshotFlow { scroll.value }.debounce(250).collect { v -> if (scroll.isScrollInProgress) return@collect; val f = if (v == 0) 0 else map.from(v / sheet.height.toFloat()); seen = f; onSeen(f) } }
        Box(Modifier.fillMaxSize().verticalScroll(scroll, enabled = !marker)) {
            var from by remember { mutableStateOf(Offset.Zero) }; var stroke by remember { mutableStateOf<IntRange?>(null) }
            Canvas(Modifier.fillMaxWidth().height(with(density) { room.toDp() })
                .pointerInput(sheet, marker) { if (marker) detectDragGestures(onDragStart = { from = it; stroke = null }, onDragEnd = { stroke?.let { now.mark(it) }; stroke = null }, onDragCancel = { stroke = null }) { ch, _ -> ch.consume(); stroke = map.stroke(x(from.x), y(from.y), x(ch.position.x), y(ch.position.y)) } }
                .pointerInput(sheet, marker) { detectTapGestures(onTap = { now.tap(x(it.x), y(it.y)) }, onLongPress = { if (!marker) now.hold(x(it.x), y(it.y)) }) }
                .pointerInput(sheet, marker) { if (!marker) detectDragGesturesAfterLongPress(onDragStart = { from = it }) { ch, _ -> ch.consume(); now.drag(x(from.x), y(from.y), x(ch.position.x), y(ch.position.y)) } }
                .semantics { contentDescription = "صفحة ${index + 1}" }) {
                drawContext.transform.translate(side, top.toFloat())
                sheet.draw(this, tone, face)
                paintMarks(marks, night, { it * sheet.width }, { it * sheet.height })
                stroke?.let { s -> paintMarks(Marks(pens = map.spots(s.first, s.last + 1)), night, { it * sheet.width }, { it * sheet.height }) }
            }
        }
        // no line passes behind the camera
        with(density) { WindowInsets.displayCutout.getTop(density).toDp() }.let { if (it > 0.dp) Box(Modifier.fillMaxWidth().height(it).background(paper)) }
    }
}
