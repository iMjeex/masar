package com.imjeex.masar.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** The name of a day as he says it: today, tomorrow, or its weekday and date. */
fun dayName(day: Long, today: Long) = when (day) { today -> "اليوم"; today + 1 -> "بكرة"; today - 1 -> "أمس"; else -> Days.dayDate(day) }

/** A piece of the week, being carried: what, from which day, and where the finger is. */
private class Carried(val e: Event, val day: Long, val from: Offset, val size: androidx.compose.ui.unit.IntSize) { var move by mutableStateOf(Offset.Zero) }

/** Seven days, and in each what it holds by the hour; an activity is held and carried to another day. */
@Composable
fun WeekPage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) {
    val l = all.life; val today = Days.of(m.now, 0); var week by rememberSaveable { mutableLongStateOf(weekOf(today)) }; var edit by remember { mutableStateOf<Pair<Event?, Long>?>(null) }; var looking by rememberSaveable { mutableStateOf(false) }
    val here = weekOf(today); var month by rememberSaveable { mutableStateOf(false) }; var mark by rememberSaveable { mutableLongStateOf(0L) }; var ym by rememberSaveable { mutableIntStateOf(0) }
    val cells = remember { HashMap<Long, Rect>() }; var held by remember { mutableStateOf<Carried?>(null) }; var root by remember { mutableStateOf(Offset.Zero) }; val feel = LocalHapticFeedback.current
    fun under(p: Offset) = cells.entries.firstOrNull { it.key in week..week + 6 && it.value.contains(p) }?.key
    val over = held?.let { h -> under(h.from + h.move + Offset(h.size.width / 2f, h.size.height / 2f)) }
    fun put(e: Event, seen: Long, to: Long) {
        if (seen == to) return
        if (e.again && e.every == Event.DAY) { say("«${e.title}» يجي كل يوم، فما ينتقل ليوم واحد", null) {}; return }
        val was = l.series(e); val new = was.moved(e, seen, to, e.part, today); app.swap(was, new); val now = new.now!!
        say("انتقل إلى ${Days.weekday(to)}" + (if (now.minute >= 0) "، ${Days.clock(now.minute)}" else "") + (if (e.again) "، هو وكل اللي بعده" else ""), "تراجع") { app.swap(new, was) }
    }
    val side = 52.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.35f)
    Box(Modifier.fillMaxSize().statusBarsPadding().onGloballyPositioned { root = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = held == null).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("week"), Arrangement.spacedBy(GAP)) {
            val shown = YearMonth.of(ym / 12, ym % 12 + 1).takeIf { ym > 0 } ?: YearMonth.from(LocalDate.ofEpochDay(today))
            Row {
                Box(Modifier.weight(1f)) { if (month) PageTitle("الشهر", "${Days.month(shown.atDay(1).toEpochDay())} ${shown.year}", { month = false }) else PageTitle("الأسبوع", when (week) { here -> "هالأسبوع"; here + 7 -> "الأسبوع الجاي"; here - 7 -> "الأسبوع اللي فات"; else -> "${short(week)} لين ${short(week + 6)}" }, back) }
                // right is the past, left is what comes, as Arabic reads
                fun turn(by: Int) { if (month) ym = shown.plusMonths(by.toLong()).let { it.year * 12 + it.monthValue - 1 } else { week += by * 7; mark = 0 } }
                IconButton({ turn(-1) }, Modifier.padding(top = titleDrop()).testTag("week_before")) { Icon(Icons.ChevronLeft, if (month) "الشهر اللي قبل" else "الأسبوع اللي قبل", Modifier.size(22.dp).rotate(180f), tint = c.secondary) }
                IconButton({ turn(1) }, Modifier.padding(top = titleDrop()).testTag("week_after")) { Icon(Icons.ChevronLeft, if (month) "الشهر اللي بعد" else "الأسبوع اللي بعد", Modifier.size(22.dp), tint = c.secondary) }
            }
            // the month's button takes a colour when something waits beyond this week; what it is, the month says
            val far = remember(l, today) { ahead(l, today) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Side("الأسبوع", !month, false, "to_weeks") { month = false }
                Side("الشهر", month, far > 0, "to_month") { month = true; ym = LocalDate.ofEpochDay(if (mark in week..week + 6) mark else if (week == here) today else week + 3).let { it.year * 12 + it.monthValue - 1 } }
                Spacer(Modifier.weight(1f))
                if (month && ym != LocalDate.ofEpochDay(today).let { it.year * 12 + it.monthValue - 1 } || !month && week != here) TextButton({ week = here; mark = 0; ym = LocalDate.ofEpochDay(today).let { it.year * 12 + it.monthValue - 1 } }, Modifier.testTag("to_now")) { Text(if (month) "هالشهر" else "هالأسبوع", style = t.titleSmall, color = c.tertiary) }
            }
            BackHandler(month) { month = false }
            if (month) MonthGrid(l, shown, today, { ym = it }) { d -> week = weekOf(d); mark = d; month = false } else {
            Card(Modifier.fillMaxWidth(), pad = 8) {
                (0..6).forEach { i ->
                    val day = week + i; val now = day == today; val picked = day == mark; val list = l.on(day); val hot = over == day
                    if (i > 0) HorizontalDivider(color = c.outlineVariant)
                    Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 60.dp).then(if (picked) Modifier.padding(vertical = 2.dp).border(2.dp, c.tertiary, MaterialTheme.shapes.medium).padding(4.dp).testTag("picked_day") else Modifier.padding(vertical = 4.dp))) {
                        Column(Modifier.width(side).fillMaxHeight().clip(MaterialTheme.shapes.small).background(if (now) c.primary else androidx.compose.ui.graphics.Color.Transparent).clickable(role = Role.Button, onClickLabel = "أضف") { edit = null to day }.testTag("name_$i"), Arrangement.Center, Alignment.CenterHorizontally) {
                            Text(Days.weekday(day).removePrefix("ال"), style = t.labelMedium, color = if (now) c.onPrimary else c.onSurface, maxLines = 1); Text("${LocalDate.ofEpochDay(day).dayOfMonth}", style = t.titleSmall, color = if (now) c.onPrimary else c.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp).onGloballyPositioned { cells[day] = it.boundsInRoot() }.clip(MaterialTheme.shapes.small).background(if (hot) c.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .then(if (hot) Modifier.border(1.5.dp, c.tertiary, MaterialTheme.shapes.small) else Modifier).clickable(role = Role.Button, onClickLabel = "أضف") { edit = null to day }.semantics { contentDescription = "${Days.weekday(day)}، أضف موعد" }.padding(3.dp).testTag("cell_$i"), Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                            if (list.isEmpty()) Icon(Icons.Plus, null, Modifier.padding(start = 8.dp).size(18.dp), tint = c.outline)
                            list.forEach { e -> key(e.id) {
                                var at by remember { mutableStateOf<LayoutCoordinates?>(null) }; val seen by rememberUpdatedState(e)
                                Block(e, l.isDone(e, day), Modifier.fillMaxWidth().onGloballyPositioned { at = it }.alpha(if (held?.let { it.e.id == e.id && it.day == day } == true) .25f else 1f)
                                    .pointerInput(e.id, day) { detectDragGesturesAfterLongPress({ at?.let { p -> held = Carried(seen, day, p.positionInRoot(), p.size); feel.performHapticFeedback(HapticFeedbackType.LongPress) } },
                                        { held?.let { h -> under(h.from + h.move + Offset(h.size.width / 2f, h.size.height / 2f))?.let { put(h.e, h.day, it) } }; held = null }, { held = null }) { ch, d -> ch.consume(); held?.let { it.move += d } } }
                                    .clickable(role = Role.Button, onClickLabel = "عدّل") { edit = e to day }.testTag("event_${e.title}"))
                            } }
                        }
                    }
                }
            }
            Text("اضغط اسم اليوم وأضف موعد فيه. واضغط مطوّل على موعد واسحبه ليوم ثاني.", Modifier.padding(horizontal = 16.dp), style = t.bodySmall, color = c.onSurfaceVariant)
            LookBack(all, week, today) { looking = true }
            }
        }
        held?.let { h -> val s = LocalDensity.current; Block(h.e, false, Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { (h.from + h.move - root).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }.width(with(s) { h.size.width.toDp() }).shadow(8.dp, MaterialTheme.shapes.small)) }
    }
    edit?.let { (e, at) -> key(e?.id, at) { EventSheet(e, at, today, l, app, say, { edit = null to at }) { edit = null } } }
    if (looking) ReviewSheet(all, week, today, app, say) { looking = false }
}
/** How much waits after this week: what comes once or begins then, and what comes monthly in the three weeks after it. What already comes every week or day is always there and says nothing. */
fun ahead(l: Life, today: Long): Int {
    val from = weekOf(today) + 7
    return l.events.count { e -> if (!e.again || e.day >= from) e.day >= from && !l.isDone(e, e.day) else e.every == Event.MONTH && (from until from + 21).any { e.on(it) && !l.isDone(e, it) } }
}

@Composable
private fun Side(text: String, on: Boolean, called: Boolean, tag: String, onClick: () -> Unit) {
    val bg = if (on) c.secondaryContainer else if (called) c.primary else c.surfaceContainerHigh; val ink = if (on) c.onSecondaryContainer else if (called) c.onPrimary else c.onSurface
    Row(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(bg).border(1.dp, if (on) c.tertiary else c.outline.copy(alpha = .45f), CircleShape).selectable(on, role = Role.Tab, onClick = onClick).padding(20.dp, 8.dp).semantics { if (called) contentDescription = "$text، فيه مواعيد بعد هالأسبوع" }.testTag(tag), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(text, style = t.titleSmall, color = ink); if (called) Box(Modifier.size(8.dp).clip(CircleShape).background(ink).testTag("month_calls"))
    }
}

/** The month as numbers. A day that holds something has its colour; a touch opens its week. */
@Composable
private fun MonthGrid(l: Life, month: YearMonth, today: Long, onMonth: (Int) -> Unit, onDay: (Long) -> Unit) = Card(Modifier.fillMaxWidth().testTag("month_grid"), pad = 10) {
    val first = month.atDay(1).toEpochDay(); val lead = Math.floorMod(first - 3, 7L).toInt()
    Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(4.dp)) { listOf("ح", "ن", "ث", "ر", "خ", "ج", "س").forEach { Text(it, Modifier.weight(1f), style = t.labelMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center) } }
    (0 until lead + month.lengthOfMonth()).chunked(7).forEach { row -> Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
        row.forEach { i -> if (i < lead) Spacer(Modifier.weight(1f)) else {
            val d = first + i - lead; val now = d == today
            // what comes every day would colour every day, and say nothing
            val list = l.on(d).filter { !(it.again && it.every == Event.DAY) }; val left = list.filter { !l.isDone(it, d) }
            Box(Modifier.weight(1f).heightIn(min = 54.dp).clip(MaterialTheme.shapes.small).background(if (left.isNotEmpty()) lerpOn(left.first().color) else c.surfaceContainerHigh.copy(alpha = .4f)).then(if (now) Modifier.border(2.dp, if (dark) c.primary else c.secondary, MaterialTheme.shapes.small) else Modifier)
                .clickable(role = Role.Button, onClickLabel = "افتح أسبوعه") { onDay(d) }.semantics(true) { contentDescription = Days.dayDate(d) + if (list.isEmpty()) "" else "، ${eventsCount(list.size)}" }.testTag("date_${i - lead + 1}"), Alignment.Center) {
                Text("${i - lead + 1}", style = if (list.isNotEmpty() || now) t.titleSmall else t.bodyMedium, color = if (list.isNotEmpty() || now) c.onSurface else c.onSurfaceVariant)
                // a ring is what he has done, a full dot what still waits
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), Arrangement.spacedBy(3.dp)) { list.take(3).forEach { Box(Modifier.size(6.dp).then(if (l.isDone(it, d)) Modifier.border(1.5.dp, moneyInk(it.color), CircleShape) else Modifier.background(moneyInk(it.color), CircleShape))) } }
            }
        } }
        repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
    } }
    val held = (first until first + month.lengthOfMonth()).sumOf { d -> l.on(d).count { !(it.again && it.every == Event.DAY) } }
    val daily = l.events.any { it.again && it.every == Event.DAY && it.day < first + month.lengthOfMonth() && (it.until == 0L || it.until >= first) }
    Text((if (held == 0) "ما فيه أنشطة في ${Days.month(first)}. اضغط أي يوم ويفتح لك أسبوعه وتضيف." else "عندك ${eventsCount(held)} في ${Days.month(first)}. اضغط أي يوم ويفتح لك أسبوعه.") + if (daily) " واللي يتكرر كل يوم ما يتلوّن هنا." else "", Modifier.padding(6.dp, 10.dp, 6.dp, 4.dp).testTag("month_says"), style = t.bodySmall, color = c.onSurfaceVariant)
    // what lies in a later month would not be seen from here
    val later = l.events.filter { it.day >= first + month.lengthOfMonth() && it.day >= today && !l.isDone(it, it.day) }.sortedBy { it.day }
    if (later.isNotEmpty()) TextButton({ onMonth(LocalDate.ofEpochDay(later.first().day).let { it.year * 12 + it.monthValue - 1 }) }, Modifier.offset(x = (-6).dp).lowFoot().testTag("month_later")) { Text("وبعده ${eventsCount(later.size)}${if (later.size > 1) "، أقربها" else ":"} ${Days.dayDate(later.first().day)}", style = t.titleSmall, color = c.tertiary) }
}
private fun short(day: Long) = LocalDate.ofEpochDay(day).let { "${it.dayOfMonth}/${it.monthValue}" }

@Composable
private fun Block(e: Event, done: Boolean, modifier: Modifier) = Row(modifier.heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).background(lerpOn(e.color)).semantics { if (done) stateDescription = "تم" }.padding(10.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Text(e.title, Modifier.weight(1f), style = t.titleSmall, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, textDecoration = if (done) TextDecoration.LineThrough else null)
    if (e.minute >= 0) Text(Days.clock(e.minute), style = t.labelMedium, color = moneyInk(e.color), maxLines = 1)
}
/** The colour of a block, on the card and not through it: a carried one covers what is under it. */
@Composable private fun lerpOn(i: Int) = androidx.compose.ui.graphics.lerp(c.surfaceContainer, moneyColor(i), if (dark) .30f else .24f)

private const val ONCE = -1
/** The phone's own list of tones, with a taste of each. */
private fun tonePicker(now: String) = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL).putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "صوت التنبيه")
    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true).putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (now.isEmpty()) RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) else Uri.parse(now))
private fun pickedTone(i: Intent?): String = i?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }?.takeIf { it != RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }?.toString().orEmpty()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventSheet(e: Event?, day0: Long, today: Long, l: Life, app: App, say: Say, another: (() -> Unit)? = null, shown: LongRange = weekOf(day0)..weekOf(day0) + 6, close: () -> Unit) = Sheet(close, "event_sheet", if (e == null) "نشاط أو موعد" else "عدّل «${e.title}»") {
    var title by rememberSaveable { mutableStateOf(e?.title.orEmpty()) }; var picked by rememberSaveable { mutableLongStateOf(day0) }; var minute by rememberSaveable { mutableIntStateOf(e?.minute ?: -1) }; var every by rememberSaveable { mutableIntStateOf(if (e?.again == true) e.every else ONCE) }; var sound by rememberSaveable { mutableStateOf(e?.sound.orEmpty()) }; var loud by rememberSaveable { mutableStateOf(e?.loud ?: false) }; var color by rememberSaveable { mutableIntStateOf(e?.color ?: 1) }; var days by rememberSaveable { mutableIntStateOf(if (e != null && e.again && e.every == Event.WEEK) e.days else bitOf(day0)) }
    var picking by remember { mutableStateOf(false) }; var timing by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }; val ask = askNotices(); val now = Clock.now(); val again = every != ONCE; val draft = LocalDraft.current; val quiet = app.all.collectAsState().value.prefs.hush
    if (e != null && (day0 <= today || another != null)) KeptAtOnce { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (day0 <= today) { val done = l.isDone(e, day0); Chip(if (done) "تم" else "علّمه تم", done, Modifier.testTag("event_done")) { app.toggleEvent(e, day0) } }
        // his place in the week is full of this one: another goes beside it from here
        if (another != null) Chip("أضف نشاط ثاني معه", false, Modifier.testTag("event_another"), Icons.Plus) { if (draft?.touched == true) draft.asking = true else another() }
    } }
    Field(title, { title = it.cut(60) }, "اسم الموعد، مثل: موعد أسنان، نادي", "event_title")
    Text("التكرار", style = t.titleSmall, color = c.onSurfaceVariant)
    /** A new one does not begin on a day that has passed. */
    fun coming(d: Long) = if (e == null && d < today) d + (today - d + 6) / 7 * 7 else d
    fun monthly(d: Long) = if (e == null && d < today) Event(0, "", d, 0, again = true, every = Event.MONTH).after(today - 1) ?: d else d
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ONCE to ("مرة" to "event_once"), Event.DAY to ("كل يوم" to "event_daily"), Event.WEEK to ("كل أسبوع" to "event_weekly"), Event.MONTH to ("كل شهر" to "event_monthly")).forEach { (k, v) -> Chip(v.first, every == k, Modifier.testTag(v.second)) { every = k; if (e == null) { if (k == Event.DAY) picked = maxOf(picked, today); if (k == Event.MONTH) picked = monthly(picked) } } }
    }
    /** The first of his weekdays: in the week he opened it on; what is not weekly yet, or is new, begins on none that is over. */
    fun firstOf(): Long { val w = weekOf(day0); val was = e != null && e.again && e.every == Event.WEEK; if (days == 0 || was && days and bitOf(day0) != 0) return day0; return (0..6L).map { w + it }.filter { days and bitOf(it) != 0 }.minOf { if (was) it else if (e != null && it < day0) it + 7 else coming(it) } }
    val day = if (every == Event.WEEK) firstOf() else picked
    // each asks only for what it needs: a daily one for no day, a weekly one for its weekday, the others for a date
    when (every) {
        Event.DAY -> {}
        Event.WEEK -> { Text("الأيام، وتقدر تختار أكثر من يوم.", style = t.bodySmall, color = c.onSurfaceVariant); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { (0..6).forEach { i -> val d = weekOf(day0) + i; Chip(Days.weekday(d).removePrefix("ال"), days and bitOf(d) != 0, Modifier.testTag("weekday_$i")) { days = days xor bitOf(d) } } } }
        Event.MONTH -> SettingRow(Icons.CalendarDays, "يوم الشهر", null, "يوم ${dateOf(e, day0, day, every).takeIf { it > 0 } ?: LocalDate.ofEpochDay(day).dayOfMonth}", Modifier.testTag("event_day")) { picking = true }
        else -> SettingRow(Icons.CalendarDays, "التاريخ", null, dayName(day, today), Modifier.testTag("event_day")) { picking = true }
    }
    SettingRow(Icons.Clock, "الساعة", null, if (minute >= 0) Days.clock(minute) else "اختر الساعة", Modifier.testTag("event_time")) { timing = true }
    val part = if (minute >= 0) partOf(minute) else e?.part ?: 0; val timed = minute >= 0 || e != null && e.minute < 0     // one from before, without an hour, may stay so
    val shape = Event(e?.id ?: 0, title, day, part, minute, again, color, 0, maxOf(every, 0), sound, loud, if (every == Event.WEEK) daysOf(days, day) else dateOf(e, day0, day, every))
    val start = if (minute < 0) 0L else eventMs(if (again) (shape.after(today - 1).let { d -> if (d == today && eventMs(d, minute) <= now) shape.after(today) else d } ?: day) else day, minute)
    val late = minute >= 0 && !again && start <= now; val leads = if (minute < 0) emptyList() else LEADS.filter { val at = start - it * 60_000L; (again || at > now) && (loud || !quiet.has(at)) }
    val rest = leads.drop(1).joinToString("") { "، ثم " + when (it) { 20 -> "20 دقيقة"; 10 -> "10"; else -> "دقيقة" } }
    if (again) Text(when (every) { Event.DAY -> if (day > today) "كل يوم، من ${dayName(day, today)}." else "كل يوم."; Event.MONTH -> shape.anchor.let { n -> "كل شهر يوم $n." + if (n > 28) " وفي الشهر الأقصر يجي آخر يوم منه." else "" }; else -> "كل ${(0..6L).map { weekOf(day0) + it }.filter { shape.days and bitOf(it) != 0 }.joinToString(" و") { Days.weekday(it).removePrefix("ال") }}." }, Modifier.testTag("event_when"), style = t.bodySmall, color = c.onSurfaceVariant)
    if (minute >= 0) Text(if (late) "هالوقت راح، وما فيه تذكير له." else when (leads.firstOrNull()) { null -> if (quiet.has(start - 60_000L)) "هذا وقت هدوئك، فما يرن. يجيك إشعار باسمه لما يخلص." else "باقي عليه أقل من دقيقة."; 30 -> "أذكّرك قبله بنص ساعة$rest."; 20 -> "أذكّرك قبله بـ20 دقيقة$rest."; 10 -> "أذكّرك قبله بـ10 دقايق$rest."; else -> "أذكّرك قبله بدقيقة." }, Modifier.testTag("event_says"), style = t.bodySmall, color = if (late) c.error else c.onSurfaceVariant)
    if (minute >= 0 && l.events.any { it.minute >= 0 }) Unheard("الإشعارات مقفلة، فما راح يوصلك التذكير. اضغط وافتحها.")
    if (late && day == today) Chip("خلّه بكرة", false, Modifier.testTag("event_tomorrow")) { picked = today + 1 }
    if (minute >= 0) {
        val ctx = LocalContext.current; val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) { sound = pickedTone(r.data); draft?.touched = true } }
        SettingRow(Icons.Music, "صوت التنبيه", null, remember(sound) { ctx.toneName(sound) }, Modifier.testTag("event_sound")) { runCatching { pick.launch(tonePicker(sound)) }.onFailure { say("ما لقيت قائمة الأصوات في جوالك", null) {} } }
        if (quiet.on) Chip("يرن حتى في وقت الهدوء", loud, Modifier.testTag("event_loud")) { loud = !loud }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(1, 0, 4, 3, 5, 6, 2).forEach { i -> Box(Modifier.weight(1f).height(48.dp).clip(CircleShape).selectable(i == color, role = Role.RadioButton, onClick = draft.touching { color = i }).semantics { contentDescription = "لون ${i + 1}" }, Alignment.Center) { Box(Modifier.size(if (i == color) 36.dp else 28.dp).clip(CircleShape).background(moneyColor(i)).then(if (i == color) Modifier.border(3.dp, c.onSurface, CircleShape) else Modifier)) } } }
    val needs = listOfNotNull(if (title.isBlank()) "اسم الموعد" else null, if (every == Event.WEEK && days == 0) "اليوم" else null, if (!timed) "الساعة" else null); if (needs.isNotEmpty()) Text("باقي: ${needs.joinToString("، ").let { if (needs.size == 2) needs.joinToString(" و") else it }}", Modifier.fillMaxWidth().testTag("event_needs"), style = t.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("event_save"), enabled = needs.isEmpty()) {
        if (!saved) {
            saved = true; val p = part; val base = e ?: Event(Ids.next(), "", day, p)
            val new = base.copy(title = title.trim(), day = day, part = p, minute = minute, again = again, color = color, every = maxOf(every, 0), sound = sound, loud = loud, date = if (every == Event.WEEK) shape.date else 0)
            if (e == null) { app.saveEvent(new); if (day !in shown) say("انحفظ ${dayName(day, today)}", "تراجع") { app.dropEvent(new) } }
            else {
                val was = l.series(e); val w = was.changed(e, day0, new, today); app.swap(was, w)
                if (w.now!!.id != e.id) say("تغيّر من ${dayName(day, today)}، واللي قبله على حاله", "تراجع") { app.swap(w, was) }
                // where he looks nothing would be seen of it
                else if (day !in shown && day != day0) say("انتقل إلى ${dayName(day, today)}", "تراجع") { app.swap(w, was) }
            }
            if (minute >= 0) ask(); close()
        }
    }
    if (e != null) {
        // what he has done stays: then it ends before its next time
        val was = l.series(e); val did = was.done.filter { it.day >= day0 }.maxOfOrNull { it.day }; val from = if (did == null) day0 else was.events.mapNotNull { it.after(did) }.minOrNull() ?: (did + 1)
        if (e.again && e.day < from && was.events.any { it.on(from) }) TextButton({ close(); val w = was.stopped(from); app.swap(was, w); say("«${e.title}» وقف من ${dayName(from, today)}", "تراجع") { app.swap(w, was) } }, Modifier.fillMaxWidth().testTag("event_stop")) { Text("وقّفه من ${dayName(from, today)}", style = t.labelLarge, color = c.error) }
        if (!e.again || e.day >= day0) TextButton({ close(); val w = was.without(e); app.swap(was, w); say("انحذف «${e.title}»", "تراجع") { app.swap(w, was) } }, Modifier.fillMaxWidth().testTag("event_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذفه", style = t.labelLarge, color = c.error) }
    }
    if (timing) TimeDialog("وقت البداية", if (minute >= 0) minute else (Clock.minuteOfDay(now) / 60 + 1) % 24 * 60, { timing = false }) { draft?.touched = true; minute = it }
    if (picking) DayDialog(picked, { picking = false }) { draft?.touched = true; picked = if (every == Event.MONTH) monthly(it) else it }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(day: Long, close: () -> Unit, onPick: (Long) -> Unit) {
    val s = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
    DatePickerDialog(close, { TextButton({ s.selectedDateMillis?.let { onPick(it / 86_400_000L) }; close() }, Modifier.testTag("day_ok")) { Text("اختر", style = t.labelLarge, color = c.tertiary) } }, dismissButton = { TextButton(close) { Text("إلغاء", style = t.labelLarge, color = c.onSurface) } }, colors = DatePickerDefaults.colors(containerColor = c.surfaceContainer)) {
        DatePicker(s, title = null, headline = null, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = c.surfaceContainer, selectedDayContainerColor = c.primary, selectedDayContentColor = c.onPrimary, todayContentColor = c.tertiary, todayDateBorderColor = c.tertiary))
    }
}

/** What the week held, counted, and what he wrote about it. */
@Composable
private fun LookBack(all: All, week: Long, today: Long, onOpen: () -> Unit) = Card(Modifier.fillMaxWidth().testTag("look_back")) {
    val span = week..week + 6; val r = all.life.review(week); val l = all.life
    val facts = listOfNotNull(
        all.done.count { it.day in span }.takeIf { it > 0 }?.let { "أنجزت عاداتك ${times(it)}" }, all.sessions.filter { it.day in span }.sumOf { it.seconds }.takeIf { it > 0 }?.let { "${time(it)} تعلّم" }, l.readings.filter { it.day in span }.sumOf { it.pages }.takeIf { it > 0 }?.let { "${pagesCount(it)} من كتبك" },
        l.focus.count { it.day in span && it.done }.takeIf { it > 0 }?.let { if (it == 1) "مهمة من تركيزك" else "$it من مهام تركيزك" }, l.eventsDone.count { it.day in span }.takeIf { it > 0 }?.let { eventsCount(it) })
    CardTitle("مراجعة الأسبوع")
    if (week > today) { Text("لما يجي هالأسبوع تلقى مراجعته هنا.", style = t.bodyMedium, color = c.onSurfaceVariant); return@Card }
    Text(if (facts.isEmpty() && week + 6 < today) "ما فيه شي مسجّل بهالأسبوع." else if (facts.isEmpty()) "أول ما تنجز شي هالأسبوع يطلع لك هنا." else facts.joinToString("، "), Modifier.testTag("week_facts"), style = t.bodyMedium, color = c.onSurfaceVariant)
    if (r != null) listOf("اللي نجح" to r.good, "اللي يتأجل" to r.later, "التالي" to r.next).filter { it.second.isNotBlank() }.forEach { (a, b) -> Text(a, Modifier.padding(top = 10.dp), style = t.titleSmall, color = c.tertiary); Text(b, style = t.bodyLarge) }
    QuietButton(if (r == null) "راجع أسبوعك" else "عدّل المراجعة", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("review")) { onOpen() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewSheet(all: All, week: Long, today: Long, app: App, say: Say, close: () -> Unit) = Sheet(close, "review_sheet", "مراجعة الأسبوع") {
    val r = all.life.review(week); var good by rememberSaveable { mutableStateOf(r?.good.orEmpty()) }; var later by rememberSaveable { mutableStateOf(r?.later.orEmpty()) }; var next by rememberSaveable { mutableStateOf(r?.next.orEmpty()) }
    Field(good, { good = it.cut(300) }, "اللي نجح", "review_good", lines = 2)
    // only what has had its time; and it goes to a day that is still to come
    val left = remember { val now = Clock.now(); (week..minOf(week + 6, today)).flatMap { d -> all.life.on(d).filter { !it.again && !all.life.isDone(it, d) && eventMs(d, if (it.minute >= 0) it.minute else listOf(12, 18, 24)[it.part] * 60) <= now } } }; val gone = remember { mutableStateListOf<Long>() }
    if (left.isNotEmpty()) KeptAtOnce { Text("ما تم. اضغط عليه وينتقل:", style = t.titleSmall, color = c.onSurfaceVariant); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { left.forEach { e -> val to = generateSequence(e.day + 7) { it + 7 }.first { it > today }; val on = e.id in gone; Chip("${e.title}، إلى ${Days.dayDate(to)}", on, Modifier.testTag("later_${e.title}")) { if (on) { gone.remove(e.id); app.saveEvent(e) } else { gone.add(e.id); app.saveEvent(e.copy(day = to)) } } } } }
    Field(later, { later = it.cut(300) }, "اللي يتأجل", "review_later", lines = 2); Field(next, { next = it.cut(300) }, "التالي", "review_next", lines = 2)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("review_save"), enabled = good.isNotBlank() || later.isNotBlank() || next.isNotBlank()) { app.saveReview(Review(week, good.trim(), later.trim(), next.trim())); say("انحفظت مراجعة أسبوعك", null) {}; close() }
}

/** The day's three things, no more. */
@Composable
fun FocusCard(all: All, m: Moment, app: App) = Card(Modifier.fillMaxWidth().testTag("focus")) {
    val l = all.life.focusOn(m.today); var writing by remember { mutableStateOf<Focus?>(null) }; val feel = LocalHapticFeedback.current; val left = all.life.focusOn(m.today - 1).filter { o -> !o.done && l.none { it.text == o.text } }
    Row(verticalAlignment = Alignment.CenterVertically) { CardTitle("تركيز اليوم", Modifier.weight(1f)); Text(if (l.isEmpty()) "ثلاث مهام بس" else "${l.count { it.done }} من ${l.size}", style = t.titleSmall, color = c.tertiary) }
    l.forEach { f -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).toggleable(f.done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.saveFocus(f.copy(done = it)) }.semantics { contentDescription = f.text }.testTag("focus_${f.text}"), Alignment.Center) { Tick(f.done) }
        Text(f.text, Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { writing = f }.padding(8.dp, 10.dp), style = t.bodyLarge, color = if (f.done) c.onSurfaceVariant else c.onSurface, textDecoration = if (f.done) TextDecoration.LineThrough else null)
    } }
    if (l.size < 3) {
        left.take(3 - l.size).forEach { o -> Chip("من أمس: ${o.text}", false, Modifier.padding(top = 6.dp).testTag("carry_${o.text}"), Icons.Plus) { app.carryFocus(o.text, m.today) } }
        AddLine(if (l.isEmpty()) "أهم شي اليوم" else "أضف مهمة", "focus_add", l.isEmpty()) { writing = Focus(Ids.next(), m.today, "") }
    }
    writing?.let { f -> Sheet({ writing = null }, "focus_sheet", if (f.text.isEmpty()) "مهمة لليوم" else "عدّل المهمة") {
        var text by rememberSaveable { mutableStateOf(f.text) }; Field(text, { text = it.cut(80) }, "مثل: أخلص درس الإكسل", "focus_text")
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("focus_save"), enabled = text.isNotBlank()) { app.saveFocus(f.copy(text = text.trim())); writing = null }
        if (f.text.isNotEmpty()) TextButton({ app.dropFocus(f); writing = null }, Modifier.fillMaxWidth().testTag("focus_remove")) { Text("احذفها", style = t.labelLarge, color = c.error) }
    } }
}

/** What is coming today and tomorrow, by the calendar. */
@Composable
fun EventsCard(all: All, m: Moment, app: App, say: Say, onWeek: () -> Unit) = Card(Modifier.fillMaxWidth().testTag("events")) {
    val today = Days.of(m.now, 0); val l = all.life; var edit by remember { mutableStateOf<Pair<Event?, Long>?>(null) }; val feel = LocalHapticFeedback.current
    CardHead("مواعيدك", "الأسبوع", "to_week", onWeek)
    // in the night after it, what is left of the evening stays
    val both = (if (m.today < today || Clock.minuteOfDay(m.now) < 6 * 60) listOf(today - 1 to l.on(today - 1).filter { !l.isDone(it, today - 1) }) else emptyList()) + listOf(today, today + 1).map { it to l.on(it) }
    if (both.all { it.second.isEmpty() }) Text("اليوم وبكرة فاضيين.", style = t.bodyMedium, color = c.onSurfaceVariant)
    both.filter { it.second.isNotEmpty() }.forEach { (d, list) ->
        Text(if (d < today) "باقي من ${Days.weekday(d)}" else dayName(d, today), Modifier.padding(top = 4.dp), style = t.titleSmall, color = c.onSurfaceVariant)
        list.forEach { e -> val done = l.isDone(e, d); Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d <= today) Box(Modifier.size(48.dp).clip(CircleShape).toggleable(done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.toggleEvent(e, d) }.semantics { contentDescription = e.title }.testTag("did_${e.title}"), Alignment.Center) { Tick(done) } else Spacer(Modifier.width(48.dp))
            Row(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { edit = e to d }.padding(8.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(moneyColor(e.color))); Text(e.title, Modifier.weight(1f), style = t.bodyLarge, color = if (done) c.onSurfaceVariant else c.onSurface, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (e.minute >= 0) Text(Days.clock(e.minute), style = t.titleSmall, color = c.onSurfaceVariant)
            }
        } }
    }
    AddLine("أضف موعد", "event_add", both.all { it.second.isEmpty() }) { edit = null to today }
    edit?.let { (e, d) -> EventSheet(e, d, today, l, app, say, shown = today..today + 1) { edit = null } }
}
