package com.imjeex.masar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.percent
import com.imjeex.masar.R
import com.imjeex.masar.app
import com.imjeex.masar.data.BookImporter
import com.imjeex.masar.data.Library
import java.io.File
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the back cover says. */
data class BackCover(val percent: Int, val quote: String, val lines: List<String>)

/** The pictures on the book's faces. */
class BookSkin(val front: Bitmap, val back: Bitmap, val spine: Bitmap, val edge: Bitmap)

private const val FW = 720      // width of the face pictures

private fun edgeColor(b: Bitmap, right: Boolean): Int {
    val strip = Bitmap.createBitmap(b, if (right) b.width - b.width / 12 else 0, 0, maxOf(1, b.width / 12), b.height)
    val p = Bitmap.createScaledBitmap(strip, 1, 8, true)
    val cs = (0 until 8).map { p.getPixel(0, it) }
    fun mean(shift: Int) = cs.sumOf { it shr shift and 255 } / 8
    return (0xFF shl 24) or (mean(16) shl 16) or (mean(8) shl 8) or mean(0)
}

private fun on(c: Int) = if (android.graphics.Color.luminance(c) > 0.2f) 0xFF1C1A17.toInt() else 0xFFF6F2EA.toInt()

/** The cover in a size that stays sharp when shown big; a cover the reader chose is used as it is. */
private fun bigCover(ctx: Context, lib: Library, b: Book): File? {
    val small = lib.cover(b.id)
    if (b.customCover) return small.takeIf { it.exists() }
    val big = File(lib.folder(b.id), "cover-big.png")
    if (!big.exists()) runCatching { BookImporter.drawCover(ctx, lib.file(b.id), big, 0, FW) }
    return if (big.exists()) big else small.takeIf { it.exists() }
}

private fun titleFace(ctx: Context) = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.markazi_text)

fun bookSkin(ctx: Context, b: Book, info: BackCover): BookSkin? {
    val art = bigCover(ctx, ctx.app.library, b)?.readBytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: plainCover(ctx, b)
    // a cover too wide or too narrow for a book is cut at its edges, never squeezed
    val shape = (art.width.toFloat() / art.height).coerceIn(0.55f, 0.85f)
    val cw = min(art.width, (art.height * shape).roundToInt()); val ch = min(art.height, (art.width / shape).roundToInt())
    val front = if (cw == art.width && ch == art.height) art else Bitmap.createBitmap(art, (art.width - cw) / 2, (art.height - ch) / 2, cw, ch)
    val rtl = b.language != "en"
    val cover = edgeColor(front, right = rtl)
    val ink = on(cover); val dim = (ink and 0x00FFFFFF) or (0xB0 shl 24)
    val h = (FW.toFloat() * front.height / front.width).roundToInt()
    val face = titleFace(ctx)
    fun paint(size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; this.color = color; fontVariationSettings = "'wght' 700" }
    fun lay(t: String, p: TextPaint, w: Int, lines: Int) = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setMaxLines(lines)
        .setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, 1.15f).build()

    val back = Bitmap.createBitmap(FW, h, Bitmap.Config.ARGB_8888)
    Canvas(back).apply {
        drawColor(cover)
        val pad = 80; val w = FW - 2 * pad
        val pct = paint(150f, ink).apply { textAlign = Paint.Align.CENTER }
        drawText(percent(info.percent), FW / 2f, h * 0.20f, pct)
        drawText(if (info.percent >= 100) "قريته كله" else "قريته من الكتاب", FW / 2f, h * 0.20f + 64f, paint(46f, dim).apply { textAlign = Paint.Align.CENTER })
        val foot = lay(info.lines.joinToString("\n"), paint(46f, dim), w, 3)
        val footTop = h - pad - foot.height
        val top = h * 0.20f + 110f
        if (info.quote.isNotBlank()) {
            val room = footTop - top - 60
            var size = 54f; var lines = 9; var q = lay("«${info.quote.trim()}»", paint(size, ink), w, lines)
            while (q.height > room && size > 40f) { size -= 3f; q = lay("«${info.quote.trim()}»", paint(size, ink), w, lines) }
            while (q.height > room && lines > 1) { lines--; q = lay("«${info.quote.trim()}»", paint(size, ink), w, lines) }
            save(); translate(pad.toFloat(), top + (footTop - top - q.height) / 2f); q.draw(this); restore()
        }
        drawRect(FW / 2f - 40f, footTop - 30f, FW / 2f + 40f, footTop - 27f, Paint().apply { color = dim })
        save(); translate(pad.toFloat(), footTop.toFloat()); foot.draw(this); restore()
    }
    val sw = 110
    val spine = Bitmap.createBitmap(sw, h, Bitmap.Config.ARGB_8888)
    Canvas(spine).apply {
        drawColor(cover)
        // a rounded back: darker towards both hinges
        drawRect(0f, 0f, sw.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, sw.toFloat(), 0f,
            intArrayOf(0x55000000, 0x00000000, 0x22FFFFFF, 0x00000000, 0x55000000), floatArrayOf(0f, 0.25f, 0.45f, 0.7f, 1f), Shader.TileMode.CLAMP) })
        val p = paint(56f, ink); val t = TextUtils.ellipsize(b.title, p, h * 0.8f, TextUtils.TruncateAt.END).toString()
        save(); rotate(90f, sw / 2f, h / 2f)
        p.textAlign = Paint.Align.CENTER
        drawText(t, sw / 2f, h / 2f - (p.ascent() + p.descent()) / 2f, p); restore()
    }
    val edge = Bitmap.createBitmap(96, 8, Bitmap.Config.ARGB_8888)
    val rnd = java.util.Random(7)
    for (x in 0 until 96) { val k = 214 + rnd.nextInt(30); for (y in 0 until 8) edge.setPixel(x, y, (0xFF shl 24) or (k shl 16) or ((k - 7) shl 8) or (k - 30)) }
    return BookSkin(front, back, spine, edge)
}

/** A book with no picture at all still gets a cover: its name on cloth, inside a thin foil line. */
private fun plainCover(ctx: Context, b: Book): Bitmap = Bitmap.createBitmap(FW, FW * 146 / 100, Bitmap.Config.ARGB_8888).also { bm ->
    val c = Canvas(bm); c.drawColor(0xFF4A5743.toInt())
    val foil = 0xFFEAD9B4.toInt()
    c.drawRect(52f, 52f, FW - 52f, bm.height - 52f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = foil; alpha = 140 })
    fun lay(s: String, size: Float, w: Int, lines: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = titleFace(ctx); textSize = size; color = foil; fontVariationSettings = "'wght' $w" }
        .let { StaticLayout.Builder.obtain(s, 0, s.length, it, FW - 180).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).build() }
    val name = lay(b.title, 124f, 700, 4); val by = lay(b.author, 56f, 500, 2)
    c.save(); c.translate(90f, bm.height * 0.44f - name.height / 2f); name.draw(c); c.restore()
    c.save(); c.translate(90f, bm.height - 130f - by.height); by.draw(c); c.restore()
}

private val skins = android.util.LruCache<String, BookSkin>(3)

/** Loads the faces off the main thread; null until they are ready. */
@Composable
fun rememberBookSkin(b: Book, info: BackCover): BookSkin? {
    val ctx = LocalContext.current
    val key = listOf(b.id, b.title, b.author, b.language, b.customCover, b.coverAt, info).toString()
    val skin by produceState(skins.get(key), key) {
        if (skins.get(key) == null) withContext(Dispatchers.IO) { runCatching { bookSkin(ctx, b, info) }.getOrNull() }?.let { skins.put(key, it) }
        value = skins.get(key) ?: value
    }
    return skin
}

/** How the book is turned in space: a unit quaternion. */
class Turn(val w: Float, val x: Float, val y: Float, val z: Float) {
    /** This turn, after [o]. */
    operator fun times(o: Turn) = Turn(w * o.w - x * o.x - y * o.y - z * o.z, w * o.x + x * o.w + y * o.z - z * o.y, w * o.y - x * o.z + y * o.w + z * o.x, w * o.z + x * o.y - y * o.x + z * o.w).unit()
    private fun unit(): Turn { val n = sqrt(w * w + x * x + y * y + z * z); return Turn(w / n, x / n, y / n, z / n) }
    /** Its nine numbers, row by row: where a point of the book stands before the eye. */
    fun matrix() = floatArrayOf(1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y), 2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x), 2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y))
    /** On the shortest way to [o], [u] of it done. */
    fun toward(o: Turn, u: Float): Turn {
        var dot = w * o.w + x * o.x + y * o.y + z * o.z; val s = if (dot < 0) -1f else 1f; dot *= s
        val a = acos(dot.coerceIn(-1f, 1f)); if (a < 1e-3f) return o
        val p = sin((1 - u) * a) / sin(a); val q = s * sin(u * a) / sin(a); return Turn(w * p + o.w * q, x * p + o.x * q, y * p + o.y * q, z * p + o.z * q).unit()
    }
    companion object {
        private fun rad(d: Float) = Math.toRadians(d.toDouble()).toFloat() / 2
        fun sideways(degrees: Float) = Turn(cos(rad(degrees)), 0f, sin(rad(degrees)), 0f)
        fun upright(degrees: Float) = Turn(cos(rad(degrees)), sin(rad(degrees)), 0f, 0f)
        /** What a finger that moved [dx], [dy] over the book does to it: its near side goes with the finger. */
        fun drag(dx: Float, dy: Float) = sideways(dx) * upright(-dy)
        /** How it stands on the table: turned a little so that its pages show, and seen a little from above. */
        fun rest(rtl: Boolean, back: Boolean = false) = upright(-14f) * sideways((if (rtl) 24f else -24f) + if (back) 180f else 0f)
    }
}

/** The book as a solid thing. A finger on it turns it every way there is; left alone, it stands up again on the side it shows. A tap opens it. */
@Composable
fun Book3D(b: Book, skin: BookSkin?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val rtl = b.language != "en"; val scope = rememberCoroutineScope(); val open by rememberUpdatedState(onOpen)
    var turn by remember(b.id) { mutableStateOf(Turn.rest(rtl)) }
    val moving = remember(b.id) { arrayOfNulls<Job>(1) }
    val path = remember { Path() }; val pic = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }; val flat = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    /** It goes on turning a little when it is let go, rests as it is for a moment, and then stands up. */
    fun letGo(vx: Float, vy: Float) { moving[0] = scope.launch {
        var x = vx; var y = vy; var last = withFrameNanos { it }
        while (abs(x) + abs(y) > 6f) withFrameNanos { n -> val dt = ((n - last) / 1e9f).coerceAtMost(.05f); last = n; turn = Turn.drag(x * dt, y * dt) * turn; val slow = exp(-3.2f * dt); x *= slow; y *= slow }
        delay(2200)
        val from = turn; val to = Turn.rest(rtl, back = from.matrix()[8] < 0)
        Animatable(0f).animateTo(1f, tween(900)) { turn = from.toward(to, value) }
    } }
    androidx.compose.foundation.Canvas(modifier.semantics { role = Role.Button; contentDescription = "كتاب ${b.title}. حرّك إصبعك عليه يلف معك، والمسه يفتح"; onClick("افتح الكتاب") { open(); true } }.pointerInput(b.id) { awaitEachGesture {
        val down = awaitFirstDown(); val k = 190f / (size.height * .88f)
        // beside the book the finger moves the page as everywhere else
        if (abs(down.position.x - size.width / 2f) > size.height * .42f) return@awaitEachGesture
        moving[0]?.cancel(); val speed = VelocityTracker(); speed.addPosition(down.uptimeMillis, down.position)
        val first = awaitTouchSlopOrCancellation(down.id) { ch, _ -> ch.consume() }
        if (first == null) { if (currentEvent.changes.none { it.pressed } && currentEvent.changes.none { it.isConsumed }) { currentEvent.changes.forEach { it.consume() }; open() }; letGo(0f, 0f); return@awaitEachGesture }
        drag(first.id) { ch -> val d = ch.positionChange(); ch.consume(); speed.addPosition(ch.uptimeMillis, ch.position); turn = Turn.drag(d.x * k, d.y * k) * turn }
        val v = speed.calculateVelocity(); letGo((v.x * k).coerceIn(-900f, 900f), (v.y * k).coerceIn(-900f, 900f))
    } }) {
        val s = skin ?: return@Canvas
        val ratio = s.front.width.toFloat() / s.front.height
        val hh = min(size.height * .40f, size.width * .36f / ratio); val hw = hh * ratio
        val hd = hw * (.07f + .20f * min(b.pages / 700f, 1f))          // as thick as it has pages
        val cam = hh * 7f; val cx = size.width / 2f; val cy = size.height * .47f; val r = turn.matrix()
        fun put(x: Float, y: Float, z: Float, out: FloatArray, i: Int) {
            val k = cam / (cam - (r[6] * x + r[7] * y + r[8] * z)); out[i] = cx + (r[0] * x + r[1] * y + r[2] * z) * k; out[i + 1] = cy + (r[3] * x + r[4] * y + r[5] * z) * k
        }
        /** How dark a side is that looks this way: the light comes from the front and a little from above. */
        fun shade(nx: Float, ny: Float, nz: Float): Float = .34f * (1f - (-.30f * (r[3] * nx + r[4] * ny + r[5] * nz) + .954f * (r[6] * nx + r[7] * ny + r[8] * nz)).coerceIn(0f, 1f))
        drawIntoCanvas { cc ->
            val cv = cc.nativeCanvas
            // the shadow it throws on what it stands on; it fades as the book is taken up
            val wide = (abs(hw * r[0]) + abs(hh * r[1]) + abs(hd * r[2])) * 1.25f; val stands = abs(r[4]).let { it * it }
            cv.save(); cv.translate(cx, cy + hh * 1.07f); cv.scale(1f, .10f)
            flat.shader = RadialGradient(0f, 0f, wide, intArrayOf(((0x40 + 0x40 * stands).toInt() shl 24) or 0x2B1D0A, ((0x20 + 0x20 * stands).toInt() shl 24) or 0x2B1D0A, 0x002B1D0A), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(0f, 0f, wide, flat); flat.shader = null; cv.restore()

            val q = FloatArray(8); val src = FloatArray(8); val m = Matrix()
            /** One flat face from its corners in reading order seen from outside; one that is turned away is not drawn. */
            fun side(l: List<FloatArray>, bmp: Bitmap?, color: Int, dark: Float): Boolean {
                l.forEachIndexed { i, p -> put(p[0], p[1], p[2], q, i * 2) }
                if ((q[2] - q[0]) * (q[5] - q[3]) - (q[3] - q[1]) * (q[4] - q[2]) <= .5f) return false
                path.rewind(); path.moveTo(q[0], q[1]); path.lineTo(q[2], q[3]); path.lineTo(q[4], q[5]); path.lineTo(q[6], q[7]); path.close()
                if (bmp != null) {
                    val w = bmp.width.toFloat(); val h = bmp.height.toFloat(); src[0] = 0f; src[1] = 0f; src[2] = w; src[3] = 0f; src[4] = w; src[5] = h; src[6] = 0f; src[7] = h
                    m.setPolyToPoly(src, 0, q, 0, 4); cv.drawBitmap(bmp, m, pic)
                } else { flat.color = color; cv.drawPath(path, flat) }
                flat.color = (dark.coerceIn(0f, 1f) * 255).toInt() shl 24; cv.drawPath(path, flat); return true
            }
            fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
            val cloth = s.spine.getPixel(2, 2); val board = hd * .14f; val spineAt = if (rtl) 1f else -1f
            val front = side(listOf(p(-hw, -hh, hd), p(hw, -hh, hd), p(hw, hh, hd), p(-hw, hh, hd)), s.front, 0, shade(0f, 0f, 1f))
            side(listOf(p(hw, -hh, -hd), p(-hw, -hh, -hd), p(-hw, hh, -hd), p(hw, hh, -hd)), s.back, 0, shade(0f, 0f, -1f))
            for (dir in listOf(-1f, 1f)) {
                val x = hw * dir; val dark = shade(dir, 0f, 0f)
                // corners run from the near end to the far end on the right side, the other way on the left
                fun strip(h: Float, z1: Float, z2: Float, bmp: Bitmap?, more: Float) = side(listOf(p(x, -h, z1 * dir), p(x, -h, z2 * dir), p(x, h, z2 * dir), p(x, h, z1 * dir)), bmp, cloth, dark + more)
                if (dir == spineAt) strip(hh, hd, -hd, s.spine, 0f) else { strip(hh, hd, -hd, null, .18f); strip(hh * .975f, hd - board, -hd + board, s.edge, -dark * .55f); strip(hh, hd, hd - board, null, 0f); strip(hh, -hd + board, -hd, null, 0f) }
            }
            // its head and its foot: the boards, and the pages between them up to the spine
            val a = -hw * spineAt * .97f; val z = hw * spineAt * .95f; val x1 = min(a, z); val x2 = maxOf(a, z)
            for (dir in listOf(-1f, 1f)) {
                val y = hh * dir; val dark = shade(0f, dir, 0f); val near = -hd * dir
                fun flatSide(l: Float, r: Float, n: Float, f: Float, bmp: Bitmap?, more: Float) = side(listOf(p(l, y, n), p(l, y, f), p(r, y, f), p(r, y, n)), bmp, cloth, dark + more)
                if (flatSide(-hw, hw, near, -near, null, 0f)) flatSide(x1, x2, near + board * dir, -near - board * dir, s.edge, -dark * .4f)
            }
            // the hinge beside the spine, and a soft light across the cover
            if (front) {
                put(-hw, -hh, hd, q, 0); put(hw, -hh, hd, q, 2); put(hw, hh, hd, q, 4); put(-hw, hh, hd, q, 6)
                src[0] = 0f; src[1] = 0f; src[2] = 100f; src[3] = 0f; src[4] = 100f; src[5] = 100f; src[6] = 0f; src[7] = 100f
                m.setPolyToPoly(src, 0, q, 0, 4); cv.save(); cv.concat(m); flat.color = 0xFF000000.toInt()
                val h1 = if (rtl) 100f else 0f; val h2 = if (rtl) 92f else 8f
                flat.shader = LinearGradient(h1, 0f, h2, 0f, intArrayOf(0x33000000, 0x14FFFFFF, 0x33000000, 0), floatArrayOf(0f, .45f, .62f, 1f), Shader.TileMode.CLAMP); cv.drawRect(min(h1, h2), 0f, maxOf(h1, h2), 100f, flat)
                flat.shader = LinearGradient(0f, 0f, 100f, 100f, intArrayOf(0x26FFFFFF, 0, 0x1F000000), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, 100f, 100f, flat)
                flat.shader = null; cv.restore()
            }
        }
    }
}
