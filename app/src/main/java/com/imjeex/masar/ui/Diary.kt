package com.imjeex.masar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import java.time.YearMonth

/** The colours of the five faces. */
val moodColors = listOf(Color(0xFFC4553B), Color(0xFFE28C4B), Color(0xFFF2BE4A), Color(0xFF9DA65F), Color(0xFF74803F))

/** Like [cut], but lines stay lines. */
private fun String.cutText(n: Int) = if (length > n && this[n - 1].isHighSurrogate()) take(n - 1) else take(n)

/** A month of moods, and under it the day he touches. */
@Composable
fun DiaryPage(all: All, m: Moment, app: App, back: () -> Unit) {
    var day by rememberSaveable { mutableLongStateOf(m.today) }; var ym by rememberSaveable { mutableIntStateOf(LocalDate.ofEpochDay(m.today).let { it.year * 12 + it.monthValue - 1 }) }
    val month = YearMonth.of(ym / 12, ym % 12 + 1); val first = month.atDay(1).toEpochDay(); val now = LocalDate.ofEpochDay(m.today).let { it.year * 12 + it.monthValue - 1 }
    // another month shows a day of its own
    fun turn(by: Int) { ym += by; val f = YearMonth.of(ym / 12, ym % 12 + 1); day = minOf(f.atEndOfMonth().toEpochDay(), m.today) }
    val scroll = rememberScrollState(); val did = remember(all, first, m.today) { (first..minOf(month.atEndOfMonth().toEpochDay(), m.today)).filter { all.life.journalOn(it)?.empty == false || dayLog(all, it).isNotEmpty() }.toSet() }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("diary"), Arrangement.spacedBy(GAP)) {
        PageTitle("اليوميات", null, back)
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("${Days.month(first)} ${month.year}", Modifier.weight(1f))
                IconButton({ turn(-1) }, Modifier.testTag("month_before")) { Icon(Icons.ChevronLeft, "الشهر اللي قبل", Modifier.size(20.dp).rotate(180f), tint = c.secondary) }
                IconButton({ turn(1) }, Modifier.testTag("month_after"), enabled = ym < now) { Icon(Icons.ChevronLeft, "الشهر اللي بعد", Modifier.size(20.dp), tint = if (ym < now) c.secondary else c.outlineVariant) }
            }
            Row { listOf("ح", "ن", "ث", "ر", "خ", "ج", "س").forEach { Text(it, Modifier.weight(1f), style = t.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center) } }
            val lead = Math.floorMod(first - 3, 7L).toInt()
            (0 until lead + month.lengthOfMonth()).chunked(7).forEach { row -> Row(Modifier.padding(top = 4.dp)) {
                row.forEach { i -> if (i < lead) Spacer(Modifier.weight(1f)) else {
                    val d = first + i - lead; val mood = all.mood(d); val here = d == day; val later = d > m.today; val wrote = d in did
                    Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(enabled = !later, role = Role.Button) { day = d }.padding(vertical = 3.dp).semantics { contentDescription = "${Days.dayDate(d)}${mood?.let { "، ${moodNames[it.level - 1]}" } ?: ""}" }.testTag("day_${i - lead + 1}"), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp).then(if (here) Modifier.border(2.dp, c.secondary, CircleShape).padding(3.dp) else Modifier.padding(3.dp)).clip(CircleShape).background(mood?.let { moodColors[it.level - 1] } ?: if (later) Color.Transparent else c.surfaceContainerHigh), Alignment.Center) { Text("${i - lead + 1}", style = t.labelMedium, color = if (mood != null) (if (mood.level == 1 || mood.level == 5) Color.White else Color(0xFF3B2A1C)) else if (later) c.outline else c.onSurface) }
                        Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(if (wrote) c.tertiary else Color.Transparent))
                    }
                } }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            } }
            val moods = all.moods.filter { it.day in first until first + month.lengthOfMonth() }
            if (moods.isNotEmpty()) Text("سجّلت مزاجك ${days(moods.size)}، وأكثر شي تكرر «${moodNames[moods.groupBy { it.level }.maxBy { it.value.size }.key - 1]}»", Modifier.padding(top = 10.dp).testTag("month_mood"), style = t.bodyMedium, color = c.onSurfaceVariant)
            Text("النقطة الخضرا: يوم سويت فيه شي. اضغطه وتشوفه كامل.", Modifier.padding(top = 10.dp), style = t.bodySmall, color = c.onSurfaceVariant)
            val sum = remember(all, first, m.today) { report(all, first, m.today) }; var open by remember(first) { mutableStateOf(false) }
            if (sum != null) { QuietButton("ملخص ${Days.month(first)}", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("month_open"), Icons.ChartColumn) { open = true }; if (open) MonthSheet(sum, all, false) { open = false } }
        }
        key(day) { DayCard(all, day, m, app) }
    }
}

/** What he writes on a day, as it stands on the screen, and whether all of it is kept already. */
class Written(val now: Journal, val kept: Boolean, val set: (Journal) -> Unit)
@Composable
fun rememberWritten(all: All, day: Long, app: App): Written {
    val stored = all.life.journalOn(day) ?: Journal(day); var typed by remember(day) { mutableStateOf<Journal?>(null) }
    LaunchedEffect(stored, typed) { if (typed == stored) typed = null }
    val now = typed ?: stored; return Written(now, now == stored || now.empty && stored.empty) { typed = it; app.saveJournal(it) }
}
/** Says that what he put in is kept, so he need not look for a button. */
@Composable
fun KeptLine(kept: Boolean, text: String, tag: String) = Row(Modifier.padding(top = 8.dp).testTag(tag), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    if (kept) Icon(Icons.CircleCheck, null, Modifier.size(18.dp), tint = c.tertiary); Text(if (kept) text else "يحفظ…", style = t.labelMedium, color = if (kept) c.tertiary else c.onSurfaceVariant)
}

/** Three things of the day to give thanks for. */
@Composable
fun Blessings(w: Written) {
    Text("نِعَم يومك", style = t.titleMedium, color = c.secondary); Text("3 أشياء تحمد الله عليها اليوم، حتى لو كانت صغيرة.", Modifier.padding(bottom = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant); val j = w.now
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(j.good1, { w.set(j.copy(good1 = it.cut(120))) }, "الأولى", "good_1"); Field(j.good2, { w.set(j.copy(good2 = it.cut(120))) }, "الثانية", "good_2"); Field(j.good3, { w.set(j.copy(good3 = it.cut(120))) }, "الثالثة", "good_3")
    }
    if (j.goods.isNotEmpty()) KeptLine(w.kept, "انحفظت", "good_kept")
}

@Composable
private fun DayCard(all: All, day: Long, m: Moment, app: App) = if (day == m.today) TodayCard(all, day, m, app) else PastCard(all, day, m)

@Composable
private fun TodayCard(all: All, day: Long, m: Moment, app: App) {
    val w = rememberWritten(all, day, app); val mood = all.mood(day)
    Card(Modifier.fillMaxWidth()) {
        CardTitle(dayName(day, m.today))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) { faces.forEachIndexed { i, f -> val on = mood?.level == i + 1; Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton) { if (!on) app.moodLevel(day, i + 1) }.padding(vertical = 4.dp).testTag("face_$i"), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(f), null, Modifier.size(38.dp).graphicsLayer { alpha = if (on || mood == null) 1f else .5f; val s = if (on) 1.12f else 1f; scaleX = s; scaleY = s }); Text(moodNames[i], Modifier.padding(top = 4.dp), style = t.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant)
        } } }
        if (!mood?.note.isNullOrBlank()) Text("«${mood?.note}»", Modifier.padding(top = 8.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    }
    Card(Modifier.fillMaxWidth()) { Blessings(w) }
    Card(Modifier.fillMaxWidth()) {
        CardTitle("اكتب اللي تبي"); Spacer(Modifier.height(4.dp)); Field(w.now.text, { w.set(w.now.copy(text = it.cutText(6000))) }, "عن يومك، لك بس", "diary_text", lines = 6)
        if (w.now.text.isBlank()) Text("ينحفظ لحاله وأنت تكتب، ويبقى على جوالك.", Modifier.padding(top = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant) else KeptLine(w.kept, "انحفظ", "text_kept")
    }
    Record(all, day, "وش سويت اليوم", "أول ما تنجز شي يطلع لك هنا.")
}

/** A day that has passed is there to be read: what was good in it first. */
@Composable
private fun PastCard(all: All, day: Long, m: Moment) {
    val j = all.life.journalOn(day); val mood = all.mood(day)
    Card(Modifier.fillMaxWidth().testTag("past_day")) {
        Row(verticalAlignment = Alignment.CenterVertically) { CardTitle(dayName(day, m.today), Modifier.weight(1f)); if (mood != null) { Text(moodNames[mood.level - 1], style = t.titleSmall, color = c.onSurfaceVariant); Spacer(Modifier.width(8.dp)); Image(painterResource(faces[mood.level - 1]), null, Modifier.size(38.dp).testTag("past_mood")) } }
        if (j != null && j.goods.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.medium).background(c.tertiaryContainer).padding(14.dp).testTag("past_goods"), Arrangement.spacedBy(8.dp)) {
            Text("نِعَم هاليوم", style = t.titleMedium, color = c.onTertiaryContainer)
            j.goods.forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Sparkles, null, Modifier.padding(top = 3.dp).size(18.dp), tint = c.onTertiaryContainer); Text(it, Modifier.weight(1f), style = t.bodyLarge, color = c.onTertiaryContainer) } }
        }
        if (j != null && j.text.isNotBlank()) Text(j.text, Modifier.padding(top = 12.dp).testTag("past_text"), style = t.bodyLarge)
        if (!mood?.note.isNullOrBlank()) Text("«${mood?.note}»", Modifier.padding(top = 10.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
        if (j == null && mood == null) Text("ما كتبت شي في هاليوم.", Modifier.padding(top = 6.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    }
    Record(all, day, "وش سويت فيه", if (j == null || j.empty) "ما فيه شي مسجّل." else "كتبت يومياتك بس، وما علّمت على شي ثاني.")
}

private val lineIcons = mapOf(DayLine.Kind.REACHED to Icons.Trophy, DayLine.Kind.FOCUS to Icons.Target, DayLine.Kind.EVENT to Icons.CalendarDays, DayLine.Kind.HABIT to Icons.CircleCheck, DayLine.Kind.LEARN to Icons.Flame, DayLine.Kind.READ to Icons.BookOpen, DayLine.Kind.SPENT to Icons.Wallet, DayLine.Kind.PAID to Icons.Banknote)
@Composable
private fun Record(all: All, day: Long, title: String, none: String) = Card(Modifier.fillMaxWidth().testTag("day_record")) {
    val l = remember(all, day) { dayLog(all, day) }; CardTitle(title)
    if (l.isEmpty()) Text(none, Modifier.padding(top = 4.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    else Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(14.dp)) { l.forEach { x -> Row(Modifier.fillMaxWidth().testTag("did_${x.kind}"), Arrangement.spacedBy(14.dp)) {
        Icon(lineIcons.getValue(x.kind), null, Modifier.padding(top = 2.dp).size(22.dp), tint = c.tertiary); Column(Modifier.weight(1f)) { Text(x.title, style = t.titleMedium); if (x.names.isNotEmpty()) Text(x.names, style = t.bodyMedium, color = c.onSurfaceVariant) }
    } } }
}
