package com.imjeex.masar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imjeex.masar.data.Book
import com.imjeex.masar.data.Fonts
import com.imjeex.masar.data.Highlight
import java.io.File

/** Card colours: paper, words, small print. */
private val CARDS = listOf(
    "كريمي" to Triple(0xFFF6EEE3.toInt(), 0xFF3B2A1C.toInt(), 0xFF745A43.toInt()),
    "بني" to Triple(0xFF6B4A2E.toInt(), 0xFFF6EEE3.toInt(), 0xFFDEC6AA.toInt()),
    "أبيض" to Triple(0xFFFFFFFF.toInt(), 0xFF2B2118.toInt(), 0xFF7A6A58.toInt()),
    "ليلي" to Triple(0xFF1D1712.toInt(), 0xFFF2E6D6.toInt(), 0xFFBBA791.toInt()),
)

const val QUOTE_MAX = 420

/** The quote as a picture, 1080 x 1350. The words shrink to fit; a very long quote is cut at a word with an ellipsis. */
fun quoteCard(ctx: Context, quote: String, title: String, author: String, style: Int): Bitmap {
    val (bg, fg, dim) = CARDS[style].second
    val w = 1080; val h = 1350; val pad = 110
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp); c.drawColor(bg)
    var q = quote.replace(Regex("\\s+"), " ").trim()
    if (q.length > QUOTE_MAX) q = q.take(QUOTE_MAX).substringBeforeLast(' ') + "…"
    val face = Fonts.get(ctx, "Amiri")
    fun lay(t: String, size: Float, color: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER, lines: Int = 99): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; this.color = color }
        return StaticLayout.Builder.obtain(t, 0, t.length, p, w - 2 * pad).setAlignment(align).setLineSpacing(0f, 1.25f)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).setMaxLines(lines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
    }
    val name = lay(title, 38f, dim, lines = 2); val by = if (author.isBlank()) null else lay(author, 38f, dim, lines = 1)
    val footH = name.height + (by?.height ?: 0)
    val room = h - 2 * pad - footH - 210
    var size = 76f
    var body = lay(q, size, fg)
    while (body.height > room && size > 30f) { size -= 2f; body = lay(q, size, fg) }
    // the opening mark, the quote in the middle of what is left, a short rule, and where it is from
    val mark = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 170f; color = dim; textAlign = Paint.Align.CENTER }
    c.drawText(if (q.any { it in '\u0600'..'\u06FF' }) "»" else "«", w / 2f, pad + 110f, mark)
    c.save(); c.translate(pad.toFloat(), pad + 140f + (room - body.height) / 2f); body.draw(c); c.restore()
    val footTop = (h - pad - footH).toFloat()
    c.drawRect(w / 2f - 45f, footTop - 34f, w / 2f + 45f, footTop - 31f, Paint().apply { color = dim })
    c.save(); c.translate(pad.toFloat(), footTop); name.draw(c); c.translate(0f, name.height.toFloat()); by?.draw(c); c.restore()
    return bmp
}

/** The quote as a picture to share, in one of four papers. */
@Composable
fun QuoteSheet(h: Highlight, book: Book?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var style by remember { mutableIntStateOf(0) }
    val pic = remember(style) { quoteCard(ctx, h.text, book?.title.orEmpty(), book?.author.orEmpty(), style) }
    Sheet(onDismiss, "quote_sheet", "بطاقة اقتباس") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(pic.asImageBitmap(), "بطاقة الاقتباس", Modifier.fillMaxWidth(0.8f).aspectRatio(1080f / 1350f).clip(MaterialTheme.shapes.large).border(1.dp, c.outlineVariant, MaterialTheme.shapes.large))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CARDS.forEachIndexed { i, (name, look) ->
                    Box(Modifier.size(48.dp).selectable(i == style) { style = i }.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (i == style) 40.dp else 32.dp).clip(CircleShape).background(Color(look.first)).border(if (i == style) 3.dp else 1.dp, if (i == style) c.tertiary else c.outline, CircleShape))
                    }
                }
            }
            if (h.text.length > QUOTE_MAX) Text("الاقتباس طويل، فيطلع أوله بس.", style = t.bodySmall, color = c.onSurfaceVariant)
            MainButton("شاركها أو احفظها", Modifier.fillMaxWidth().testTag("quote_share"), Icons.Share2) {
                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                dir.listFiles { f -> f.name.startsWith("masar-quote") }?.forEach { it.delete() }
                val f = File(dir, "masar-quote-${System.currentTimeMillis()}.png")
                f.outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
                shareFile(ctx, f, "image/png", "شارك الاقتباس")
            }
        }
    }
}
