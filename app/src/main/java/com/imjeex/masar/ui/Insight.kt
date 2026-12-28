package com.imjeex.masar.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days

/** One thing to try, from what the month itself has shown. */
private fun tip(r: Report): String =
    if (r.moods < MOODS_NEEDED) "سجّل مزاجك كل يوم، ويطلع لك ملخص الشهر الجاي أوضح."
    else if (r.candles == 0) "جرّب جلسة تعلّم قصيرة كم يوم بالأسبوع، وشف أثرها على شهرك الجاي."
    else if (r.pages == 0) "اقرأ كم صفحة قبل ما تنهي يومك، ولو خمس."
    else "تعلمت وقريت في ${Days.month(r.month)}. كمّل على نفس الشي."

/** The month that is over, on one sheet. [where]: he is told where to find it again. */
@Composable
fun MonthSheet(r: Report, all: All, where: Boolean, close: () -> Unit) = Sheet(close, "month_sheet", "ملخص ${Days.month(r.month)}") {
    @Composable fun line(icon: ImageVector, big: String, small: String?) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(icon, null, Modifier.size(24.dp), tint = c.tertiary); Column { Text(big, style = t.titleMedium); if (small != null) Text(small, style = t.bodyMedium, color = c.onSurfaceVariant) } }
    if (r.moods > 0) Card(Modifier.fillMaxWidth()) {
        CardTitle("مزاجك"); Text("سجّلت مزاجك ${days(r.moods)}" + if (r.good > 0) "، منها ${days(r.good)} زين أو ممتاز" else "", Modifier.testTag("month_good"), style = t.bodyMedium, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { faces.forEachIndexed { i, f -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Image(painterResource(f), moodNames[i], Modifier.size(38.dp)); Text("${r.faces[i]}", Modifier.padding(top = 4.dp), style = t.titleSmall, color = if (r.faces[i] == 0) c.outline else c.onSurface) } } }
    }
    val lines = listOfNotNull(
        if (r.habits > 0) Triple(Icons.CircleCheck, "أنجزت عاداتك ${times(r.habits)}", null) else null,
        if (r.learned >= 60) Triple(Icons.Flame, "تعلمت ${time(r.learned)}", if (r.candles > 0) "وضوّيت ${candles(r.candles)}" else null) else null, if (r.pages > 0) Triple(Icons.BookOpen, "قريت ${pagesCount(r.pages)}", null) else null)
    if (lines.isNotEmpty()) Card(Modifier.fillMaxWidth()) { CardTitle("شهرك بالأرقام"); Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(14.dp)) { lines.forEach { (i, a, b) -> line(i, a, b) } } }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.tertiaryContainer).padding(16.dp), Arrangement.spacedBy(4.dp)) { Text("شي واحد تجربه", style = t.titleMedium, color = c.onTertiaryContainer); Text(tip(r), Modifier.testTag("month_tip"), style = t.bodyLarge, color = c.onTertiaryContainer) }
    if (where) Text("تلقاه أي وقت في اليوميات، تحت تقويم ${Days.month(r.month)}.", Modifier.fillMaxWidth(), style = t.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    MainButton("تمام", Modifier.fillMaxWidth().testTag("month_ok")) { close() }
}
/** "64 مرة" */
private fun times(n: Int) = if (n == 1) "مرة وحدة" else if (n == 2) "مرتين" else if (n % 100 in 3..10) "$n مرات" else "$n مرة"
