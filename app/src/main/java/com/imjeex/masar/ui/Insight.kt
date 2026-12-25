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
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days

private fun far(minutes: Int) = if (minutes < 60) minutes(minutes) else hours(minutes)
private fun steady(s: Int) = if (s <= 30) "وقت نومك ثابت" else if (s <= 60) "وقت نومك قريب من الثابت" else if (s <= 90) "وقت نومك يتغيّر شوي" else "وقت نومك يتغيّر كثير"
private fun strays(s: Int) = if (s == 0) "ثابت على وقتك المعتاد" else "يقدّم أو يأخّر حوالي ${far(s)} عن وقتك المعتاد"

/** When he slept, night by night, against his usual hours: the more the bars stand in the band, the steadier he sleeps. */
@Composable
fun Steady(all: All) {
    val l = mainNights(all.life.sleeps).takeLast(14); val s = spread(l) ?: return; val usual = nights(l) ?: return
    val odd = oddOne(l); Text(if (odd) "وقت نومك ثابت، إلا مرة وحدة" else steady(s), Modifier.padding(top = 12.dp).testTag("sleep_steady"), style = t.titleMedium); Text(if (odd) "باقي أيامك قريبة من وقتك المعتاد" else strays(s), Modifier.testTag("sleep_strays"), style = t.bodyMedium, color = c.onSurfaceVariant)
    val from = l.map { around(usual.from, Clock.minuteOfDay(it.start)) }; val long = Math.floorMod(usual.to - usual.from, 1440); val low = minOf(from.min(), 0) - 20; val high = maxOf(l.indices.maxOf { from[it] + l[it].minutes }, long) + 20; val slots = maxOf(l.size, 7)
    val bar = moneyColor(3); val band = c.surfaceContainerHighest; val conf = androidx.compose.ui.platform.LocalConfiguration.current; val room = 64.dp * conf.fontScale.coerceIn(1f, 1.5f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp).height(150.dp).testTag("sleep_chart")) {
        fun at(minute: Int) = maxHeight * ((minute - low) / (high - low).toFloat())
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "أوقات نومك في آخر ${l.size} أيام، والشريط الفاتح هو وقتك المعتاد" }) {
            val wide = size.width - room.toPx(); val slot = wide / slots; val w = minOf(12.dp.toPx(), slot * .6f); val r = CornerRadius(4.dp.toPx())
            drawRoundRect(band, Offset(0f, at(0).toPx()), Size(wide, (at(long) - at(0)).toPx()), r)
            // the first at the right, as he reads
            l.forEachIndexed { i, x -> drawRoundRect(bar, Offset(wide - slot * (i + .5f) - w / 2, at(from[i]).toPx()), Size(w, (at(from[i] + x.minutes) - at(from[i])).toPx()), r) }
        }
        val line = with(androidx.compose.ui.platform.LocalDensity.current) { t.labelSmall.lineHeight.toDp() }
        Text(Days.clock(usual.from), Modifier.offset(y = at(0) - line / 2), style = t.labelSmall, color = c.onSurfaceVariant, maxLines = 1); Text(Days.clock(usual.to), Modifier.offset(y = at(long) - line / 2), style = t.labelSmall, color = c.onSurfaceVariant, maxLines = 1)
    }
    // on a narrow phone with large letters every other day has its letter
    val each = (conf.screenWidthDp.dp - 64.dp - room) / slots >= 15.dp * conf.fontScale
    Row(Modifier.fillMaxWidth().padding(start = room, top = 2.dp, bottom = 6.dp)) { l.forEachIndexed { i, x -> Text(if (each || (l.size - i) % 2 == 1) Days.letter(Days.of(x.stop, 0)) else "", Modifier.weight(1f), style = t.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible) }; repeat(slots - l.size) { Spacer(Modifier.weight(1f)) } }
    Text("كل عمود نومة، والخلفية وراها وقتك المعتاد. دراسة على 60 ألف شخص ربطت ثبات وقت النوم بصحة أحسن، وعدد الساعات يبقى مهم.", Modifier.padding(bottom = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant)
}

private fun habitOf(key: String, all: All) = all.everyHabit.firstOrNull { "habit:${it.id}" == key }?.name.orEmpty()
private fun named(key: String, all: All) = when (key) { "sleep" -> "نوم 7 ساعات"; "learn" -> "التعلّم"; else -> habitOf(key, all) }

/** How often his mood was good with something, and how often without it. */
@Composable
fun Compared(x: Link, all: All) = Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("link_${x.key}"), Arrangement.spacedBy(6.dp)) {
    val (with, without) = when (x.key) { "sleep" -> "لما تنام 7 ساعات وفوق" to "لما تنام أقل"; "learn" -> "أيام خلصت فيها جلسة تعلّم" to "أيام ما خلصت فيها جلسة"; else -> "أيام فيها «${habitOf(x.key, all)}»" to "أيام بدونها" }
    @Composable fun half(s: String, good: Int, of: Int, color: androidx.compose.ui.graphics.Color) { Row { Text(s, Modifier.weight(1f).alignByBaseline(), style = t.bodyLarge); Text("$good من ${days(of)}", Modifier.alignByBaseline(), style = t.titleSmall) }; Bar(good.toFloat() / of, color = color) }
    half(with, x.good1, x.of1, c.tertiary); Spacer(Modifier.height(2.dp)); half(without, x.good0, x.of0, c.outline)
    if (x.with < x.without) Text(if (x.key == "sleep") "هنا العكس، بس لا تقلل نومك عشان رقم." else "هنا العكس. يمكن تلجأ لها في أيامك الثقيلة، فلا تتركها عشان رقم.", Modifier.testTag("link_less"), style = t.bodySmall, color = c.onSurfaceVariant)
}

/** What his good days have in common, once there are enough of them to say it. */
@Composable
fun GoodDays(all: All, today: Long) = Card(Modifier.fillMaxWidth().testTag("good_days")) {
    CardTitle("وش يجي مع أيامك الزينة؟"); val n = remember(all, today) { moodDays(all, today - 1).size }; val l = remember(all, today) { links(all, today - 1) }; val clear = l.filter { it.clear }; val leans = l.filter { it.leans }
    if (n < MOODS_NEEDED) {
        Text("سجّل مزاجك ${days(MOODS_NEEDED - n)} كمان، ويطلع لك هنا وش يفرق في أيامك: نومك، وتعلّمك، وكل عادة.", Modifier.padding(top = 4.dp, bottom = 10.dp).testTag("good_says"), style = t.bodyMedium, color = c.onSurfaceVariant); Bar(n / MOODS_NEEDED.toFloat())
    } else {
        Text(if (l.isEmpty()) "المقارنة تبي 5 أيام من كل نوع، مثلاً 5 نمت فيها 7 ساعات وفوق و5 نمت فيها أقل. سجّل نومك وعاداتك، وتطلع لحالها." else if (clear.isEmpty() && leans.isEmpty()) "للحين ما فيه شي يفرق بوضوح. كمّل تسجيل، وكل ما زادت أيامك صارت المقارنة أدق." else "كم يوم كان مزاجك زين أو ممتاز:", Modifier.padding(top = 4.dp).testTag("good_says"), style = t.bodyMedium, color = c.onSurfaceVariant)
        clear.forEach { Compared(it, all) }
        if (leans.isNotEmpty()) { Text("مبدئي، ويبي له أيام أكثر عشان نتأكد:", Modifier.padding(top = 6.dp).testTag("good_leans"), style = t.titleSmall, color = c.onSurfaceVariant); leans.forEach { Compared(it, all) } }
        val rest = l.filter { !it.clear && !it.leans }; if (rest.isNotEmpty()) Text((if (clear.isEmpty() && leans.isEmpty()) "قارنت لك: " else "ما بان فرق واضح مع: ") + rest.joinToString("، ") { named(it.key, all) }, Modifier.padding(top = 6.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
        if (clear.isNotEmpty() || leans.isNotEmpty()) Text("هذا يقول وش يجي مع وش في آخر 90 يوم، مو وش السبب.", Modifier.padding(top = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant)
    }
}

/** One thing to try, from what the month itself has shown. */
private fun tip(r: Report, all: All): String {
    val b = r.best?.takeIf { it.with > it.without }
    return if (b != null) when (b.key) { "sleep" -> "زيد الأيام اللي تنام فيها 7 ساعات وفوق، لأنها جت مع أيامك الزينة."; "learn" -> "زيد الأيام اللي فيها جلسة تعلّم، لأنها جت مع أيامك الزينة."; else -> "زيد أيام «${habitOf(b.key, all)}»، لأنها جت مع أيامك الزينة." }
    else if ((r.spread ?: 0) > 60) "ثبّت وقت نومك. حاول تنام وتصحى في نفس الوقت تقريباً، حتى أيام الإجازة."
    else if (r.nights >= 5 && r.slept < ENOUGH_SLEEP) "زيد نومك شوي. متوسطك ${hours(r.slept)}، والمنصوح به 7 ساعات وفوق."
    else if (r.moods < MOODS_NEEDED) "سجّل مزاجك كل يوم، وكل ما زادت أيامك بان لك أكثر وش يجي مع أيامك الزينة."
    else if (r.nights >= 5) "نومك في ${Days.month(r.month)} كان ثابت وكافي. كمّل عليه."
    else "كمّل تسجيل مزاجك ونومك. للحين ما بان شي واضح، وكل ما زادت أيامك بان لك أكثر."
}

/** The month that is over, on one sheet. [where]: he is told where to find it again. */
@Composable
fun MonthSheet(r: Report, all: All, where: Boolean, close: () -> Unit) = Sheet(close, "month_sheet", "ملخص ${Days.month(r.month)}") {
    @Composable fun line(icon: ImageVector, big: String, small: String?) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(icon, null, Modifier.size(24.dp), tint = c.tertiary); Column { Text(big, style = t.titleMedium); if (small != null) Text(small, style = t.bodyMedium, color = c.onSurfaceVariant) } }
    if (r.moods > 0) Card(Modifier.fillMaxWidth()) {
        CardTitle("مزاجك"); Text("سجّلت مزاجك ${days(r.moods)}" + if (r.good > 0) "، منها ${days(r.good)} زين أو ممتاز" else "", Modifier.testTag("month_good"), style = t.bodyMedium, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { faces.forEachIndexed { i, f -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Image(painterResource(f), moodNames[i], Modifier.size(38.dp)); Text("${r.faces[i]}", Modifier.padding(top = 4.dp), style = t.titleSmall, color = if (r.faces[i] == 0) c.outline else c.onSurface) } } }
    }
    val lines = listOfNotNull(
        if (r.nights > 0) Triple(Icons.Moon, "نمت ${hours(r.slept)} في المتوسط", r.spread?.let { if (it == 0) "ووقت نومك ثابت" else "ووقت نومك يقدّم أو يأخّر حوالي ${far(it)}" }) else null, if (r.habits > 0) Triple(Icons.CircleCheck, "أنجزت عاداتك ${times(r.habits)}", null) else null,
        if (r.learned >= 60) Triple(Icons.Flame, "تعلمت ${time(r.learned)}", if (r.candles > 0) "وضوّيت ${candles(r.candles)}" else null) else null, if (r.pages > 0) Triple(Icons.BookOpen, "قريت ${pagesCount(r.pages)}", null) else null)
    if (lines.isNotEmpty()) Card(Modifier.fillMaxWidth()) { CardTitle("شهرك بالأرقام"); Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(14.dp)) { lines.forEach { (i, a, b) -> line(i, a, b) } } }
    r.best?.let { Card(Modifier.fillMaxWidth()) { CardTitle("وش جا مع أيامك الزينة؟"); Text("كم يوم كان مزاجك زين أو ممتاز:", style = t.bodyMedium, color = c.onSurfaceVariant); Compared(it, all); Text("محسوب من آخر 90 يوم لين نهاية ${Days.month(r.month)}. يقول وش يجي مع وش، مو وش السبب.", style = t.bodySmall, color = c.onSurfaceVariant) } }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.tertiaryContainer).padding(16.dp), Arrangement.spacedBy(4.dp)) { Text("شي واحد تجربه", style = t.titleMedium, color = c.onTertiaryContainer); Text(tip(r, all), Modifier.testTag("month_tip"), style = t.bodyLarge, color = c.onTertiaryContainer) }
    if (where) Text("تلقاه أي وقت في اليوميات، تحت تقويم ${Days.month(r.month)}.", Modifier.fillMaxWidth(), style = t.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    MainButton("تمام", Modifier.fillMaxWidth().testTag("month_ok")) { close() }
}
/** "64 مرة" */
private fun times(n: Int) = if (n == 1) "مرة وحدة" else if (n == 2) "مرتين" else if (n % 100 in 3..10) "$n مرات" else "$n مرة"
