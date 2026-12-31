package com.imjeex.masar.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.imjeex.masar.R
import com.imjeex.masar.app
import com.imjeex.masar.data.Book
import com.imjeex.masar.pdf.Chapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun IconBtn(icon: ImageVector, name: String, modifier: Modifier = Modifier, tint: Color = c.onSurface, onClick: () -> Unit) = IconButton(onClick, modifier.size(48.dp)) { Icon(icon, name, Modifier.size(24.dp), tint = tint) }

/** Is the book's own file on this phone? A backup brings a book back without it. */
@Composable
fun isHere(b: Book): Boolean { val app = LocalContext.current.app; return remember(b.id, b.hash, b.coverAt) { b.hasFile && app.library.file(b.id).exists() } }

/** One line cut between two words: cut inside an Arabic word, its last letter changes shape and pushes the dots out of sight. */
@Composable
fun OneLine(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val ruler = rememberTextMeasurer(); val room = constraints.maxWidth
    val fit = remember(text, style, room) {
        fun wide(s: String) = ruler.measure(s, style, softWrap = false, maxLines = 1).size.width > room
        generateSequence(text) { s -> s.substringBeforeLast(' ', "").trimEnd(' ', '،', ':').ifEmpty { null } }.map { if (it == text) it else "$it…" }.firstOrNull { !wide(it) } ?: text
    }
    Text(fit, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A row that goes on past the edge fades there, instead of being sliced. */
fun Modifier.fadeEnd(more: () -> Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); if (more()) { val w = 24.dp.toPx(); val rtl = layoutDirection == LayoutDirection.Rtl
        drawRect(Brush.horizontalGradient(if (rtl) listOf(Color.Transparent, Color.Black) else listOf(Color.Black, Color.Transparent), if (rtl) 0f else size.width - w, if (rtl) w else size.width), blendMode = BlendMode.DstIn) }
}

/** A paper card with a picture and two lines. */
@Composable
fun InfoCard(icon: ImageVector, title: String, sub: String, modifier: Modifier = Modifier, lines: Int = 1, end: @Composable () -> Unit = {}, onClick: () -> Unit) = Card(modifier.fillMaxWidth(), onClick, 16) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.secondaryContainer), Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = c.onSecondaryContainer) }
        Column(Modifier.weight(1f)) { Text(title, style = t.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub.isNotEmpty()) Text(sub, style = t.bodySmall, color = c.onSurfaceVariant, maxLines = lines, overflow = TextOverflow.Ellipsis) }; end()
    }
}

/** A line that does something. */
@Composable
fun ActionRow(icon: ImageVector, label: String, modifier: Modifier = Modifier, sub: String? = null, danger: Boolean = false, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (danger) c.error else c.tertiary)
        Column(Modifier.weight(1f)) { Text(label, style = t.titleMedium, color = if (danger) c.error else c.onSurface); if (sub != null) Text(sub, style = t.bodySmall, color = c.onSurfaceVariant) }
    }

@Composable
fun SwitchRow(label: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).testTag(tag), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = t.bodyLarge)
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = c.tertiary, checkedThumbColor = c.onTertiary, uncheckedTrackColor = c.surfaceContainerHigh, uncheckedThumbColor = c.outline, uncheckedBorderColor = c.outline))
    }

/** One of a few, side by side in a rounded track. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, tag: String, modifier: Modifier = Modifier, onPick: (T) -> Unit) =
    Row(modifier.clip(CircleShape).background(c.surfaceContainerHigh).padding(3.dp)) { options.forEach { (v, label) ->
        val on = v == chosen; val bg by animateColorAsState(if (on) c.primary else c.primary.copy(alpha = 0f), tween(180), label = "segment")
        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(bg).selectable(on, role = Role.Tab) { onPick(v) }.testTag("${tag}_$v").padding(horizontal = 6.dp), Alignment.Center) {
            Text(label, style = t.titleSmall, color = if (on) c.onPrimary else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    } }

/** The bar on top of a page inside a book. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Icons.ArrowRight, "رجوع", Modifier.testTag("back"), c.secondary, onBack); Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, style = t.titleLarge, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis); actions()
}

@Composable
fun Empty(icon: ImageVector, title: String, body: String, action: @Composable (() -> Unit)? = null) = Column(Modifier.fillMaxWidth().padding(EDGE, 40.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(72.dp).clip(CircleShape).background(c.secondaryContainer), Alignment.Center) { Icon(icon, null, Modifier.size(34.dp), tint = c.onSecondaryContainer) }
    Text(title, style = t.headlineSmall, color = c.secondary, textAlign = TextAlign.Center); Text(body, Modifier.widthIn(max = 320.dp), style = t.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center); action?.invoke()
}

/** Asks for one line of text. */
@Composable
fun AskLine(title: String, label: String, first: String, yes: String, close: () -> Unit, onYes: (String) -> Unit) = Sheet(close, "line_sheet", title) {
    var v by remember { mutableStateOf(first) }
    Field(v, { v = it.take(30) }, label, "line_field"); MainButton(yes, Modifier.fillMaxWidth().testTag("line_save"), enabled = v.isNotBlank()) { onYes(v.trim()); close() }
}

/** The book's length cut where its chapters begin; what is read already is filled. */
@Composable
fun ChapterBar(b: Book, chapters: List<Chapter>, modifier: Modifier = Modifier) {
    val cuts = remember(chapters, b.pages) { (listOf(0) + chapters.map { it.page }.filter { it in 1 until b.pages } + b.pages).distinct().sorted() }
    // too many chapters would leave no bar to see
    if (cuts.size < 3 || cuts.size > 25) return Bar(b.share, modifier)
    Row(modifier.fillMaxWidth().height(8.dp), Arrangement.spacedBy(3.dp)) { cuts.zipWithNext { from, to ->
        Box(Modifier.weight((to - from).toFloat()).fillMaxHeight().clip(CircleShape).background(c.surfaceContainerHighest)) { Box(Modifier.fillMaxHeight().fillMaxWidth(((b.share * b.pages - from) / (to - from)).coerceIn(0f, 1f)).background(c.tertiary)) }
    } }
}

private val covers = object : LruCache<String, Bitmap>(24 shl 20) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
/** A cover from its file, off the screen's thread and no larger than it is shown. Null while it is being read; false: there is none. */
@Composable
private fun rememberCover(file: File, version: Long, width: Int): Pair<Boolean, ImageBitmap?>? {
    val key = "${file.path}:$version:$width"
    val s by produceState<Pair<Boolean, ImageBitmap?>?>(covers.get(key)?.let { true to it.asImageBitmap() }, key) {
        if (covers.get(key) == null) value = withContext(Dispatchers.IO) { runCatching {
            if (!file.exists()) return@runCatching null
            val bytes = file.readBytes(); val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((size.outWidth / width).coerceAtLeast(1)) }) ?: return@runCatching null
            (if (b.width <= width) b else Bitmap.createScaledBitmap(b, width, (width.toLong() * b.height / b.width).toInt().coerceAtLeast(1), true)).also { covers.put(key, it) }
        }.getOrNull() }.let { (it != null) to it?.asImageBitmap() }
        else value = true to covers.get(key).asImageBitmap()
    }
    return s
}

/** A book's cover; the village's own cloth with its name when its file has none. */
@Composable
fun BookCover(b: Book, modifier: Modifier = Modifier, name: androidx.compose.ui.text.TextStyle = t.titleMedium) = BoxWithConstraints(modifier.clip(MaterialTheme.shapes.extraSmall).background(c.surfaceContainerHigh).semantics { contentDescription = "غلاف ${b.title}" }, Alignment.Center) {
    val got = rememberCover(LocalContext.current.app.library.cover(b.id), b.coverAt, constraints.maxWidth.coerceIn(60, 720)); val pic = got?.second
    if (pic != null) Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else if (got != null) {
        Image(painterResource(R.drawable.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Text(b.title, Modifier.padding(start = maxWidth * .19f, end = maxWidth * .13f), style = name.copy(fontFamily = t.titleLarge.fontFamily), color = Color(0xFF4A3524), textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** The book's chapters, or null while they are being looked for. */
@Composable
fun rememberChapters(b: Book): List<Chapter>? {
    val app = LocalContext.current.app
    val list by produceState<List<Chapter>?>(null, b.id, b.text, b.language, b.hash) { value = if (b.text == Book.TAKING) null else try { app.chapters(b) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } }
    return list
}

fun oneLine(s: String) = s.replace(Regex("\\s+"), " ").trim()

/** A few whole words on each side of [start, end), on one line. */
fun around(text: String, start: Int, end: Int, by: Int = 30): String {
    var a = (start - by).coerceAtLeast(0); while (a > 0 && a < start && !text[a - 1].isWhitespace()) a++
    var z = (end + by).coerceAtMost(text.length); while (z < text.length && z > end && !text[z].isWhitespace()) z--
    return oneLine(text.substring(a, z))
}

fun shareFile(ctx: Context, f: File, type: String, title: String, text: String? = null) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        this.type = type; putExtra(Intent.EXTRA_STREAM, uri); if (text != null) putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newRawUri("", uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, title))
}
fun shareText(ctx: Context, name: String, text: String) {
    val f = File(File(ctx.cacheDir, "share").apply { mkdirs() }, name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifBlank { "masar" } + ".txt"); f.writeText(text)
    // a very long text does not fit in the message between two apps: then only the file goes
    shareFile(ctx, f, "text/plain", name, text.takeIf { it.length < 50_000 })
}
