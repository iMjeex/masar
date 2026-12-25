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
import kotlinx.coroutines.launch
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
    val scroll = rememberScrollState(); val scope = rememberCoroutineScope()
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
                    val d = first + i - lead; val mood = all.mood(d); val here = d == day; val later = d > m.today; val wrote = all.life.journalOn(d) != null
                    Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(enabled = !later, role = Role.Button) { day = d }.padding(vertical = 3.dp).semantics { contentDescription = "${Days.dayDate(d)}${mood?.let { "، ${moodNames[it.level - 1]}" } ?: ""}" }.testTag("day_${i - lead + 1}"), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp).then(if (here) Modifier.border(2.dp, c.secondary, CircleShape).padding(3.dp) else Modifier.padding(3.dp)).clip(CircleShape).background(mood?.let { moodColors[it.level - 1] } ?: if (later) Color.Transparent else c.surfaceContainerHigh), Alignment.Center) { Text("${i - lead + 1}", style = t.labelMedium, color = if (mood != null) (if (mood.level == 1 || mood.level == 5) Color.White else Color(0xFF3B2A1C)) else if (later) c.outline else c.onSurface) }
                        Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(if (wrote) c.tertiary else Color.Transparent))
                    }
                } }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            } }
            val moods = all.moods.filter { it.day in first until first + month.lengthOfMonth() }
            if (moods.isNotEmpty()) Text("أغلب مزاجك ${moods.groupBy { it.level }.maxBy { it.value.size }.key.let { "«${moodNames[it - 1]}»" }}، سجّلته ${days(moods.size)}", Modifier.padding(top = 10.dp).testTag("month_mood"), style = t.bodyMedium, color = c.onSurfaceVariant)
            TextButton({ scope.launch { scroll.animateScrollTo(scroll.maxValue) } }, Modifier.offset(x = (-12).dp).lowFoot().testTag("to_good")) { Text("وش يجي مع أيامك الزينة؟", style = t.titleSmall, color = c.tertiary) }
            val sum = remember(all, first, m.today) { report(all, first, m.today) }; var open by remember(first) { mutableStateOf(false) }
            if (sum != null) { QuietButton("ملخص ${Days.month(first)}", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("month_open"), Icons.ChartColumn) { open = true }; if (open) MonthSheet(sum, all) { open = false } }
        }
        key(day) { DayCard(all, day, m, app) }
        GoodDays(all, m.today)
    }
}

@Composable
private fun DayCard(all: All, day: Long, m: Moment, app: App) {
    val old = remember { all.life.journalOn(day) ?: Journal(day) }; var j by remember { mutableStateOf(old) }; val mood = all.mood(day)
    fun set(n: Journal) { j = n; app.saveJournal(n) }
    Card(Modifier.fillMaxWidth()) {
        CardTitle(dayName(day, m.today))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) { faces.forEachIndexed { i, f -> val on = mood?.level == i + 1; Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton) { if (!on) app.moodLevel(day, i + 1) }.padding(vertical = 4.dp).testTag("face_$i"), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(f), null, Modifier.size(38.dp).graphicsLayer { alpha = if (on || mood == null) 1f else .5f; val s = if (on) 1.12f else 1f; scaleX = s; scaleY = s }); Text(moodNames[i], Modifier.padding(top = 4.dp), style = t.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant)
        } } }
        if (!mood?.note.isNullOrBlank()) Text("«${mood?.note}»", Modifier.padding(top = 8.dp), style = t.bodyMedium, color = c.onSurfaceVariant)
    }
    Card(Modifier.fillMaxWidth()) {
        CardTitle("اكتب اللي تبي"); Spacer(Modifier.height(4.dp))
        Field(j.text, { set(j.copy(text = it.cutText(6000))) }, "عن يومك، لك بس", "diary_text", lines = 6)
        Text("ينحفظ لحاله، ويبقى على جوالك.", Modifier.padding(top = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant)
    }
    Card(Modifier.fillMaxWidth()) {
        CardTitle("ثلاثة أشياء حلوة"); Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(j.good1, { set(j.copy(good1 = it.cut(120))) }, "الأول", "good_1"); Field(j.good2, { set(j.copy(good2 = it.cut(120))) }, "الثاني", "good_2"); Field(j.good3, { set(j.copy(good3 = it.cut(120))) }, "الثالث", "good_3")
        }
    }
}
