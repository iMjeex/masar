package com.imjeex.masar.ui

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import kotlin.math.roundToInt

/** The name of a day as he says it: today, tomorrow, or its weekday and date. */
fun dayName(day: Long, today: Long) = when (day) { today -> "اليوم"; today + 1 -> "بكرة"; today - 1 -> "أمس"; else -> Days.dayDate(day) }

/** A piece of the week, being carried: what, from which day, and where the finger is. */
private class Carried(val e: Event, val day: Long, val from: Offset, val size: androidx.compose.ui.unit.IntSize) { var move by mutableStateOf(Offset.Zero) }

/** Seven rows, three parts of the day; a block is held and carried to its place. */
@Composable
fun WeekPage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) {
    val l = all.life; val today = Days.of(m.now, 0); var week by rememberSaveable { mutableLongStateOf(weekOf(today)) }; var edit by remember { mutableStateOf<Pair<Event?, Pair<Long, Int>>?>(null) }; var looking by rememberSaveable { mutableStateOf(false) }
    val cells = remember { HashMap<Pair<Long, Int>, Rect>() }; var held by remember { mutableStateOf<Carried?>(null) }; var root by remember { mutableStateOf(Offset.Zero) }; val feel = LocalHapticFeedback.current
    fun under(p: Offset) = cells.entries.firstOrNull { it.key.first in week..week + 6 && it.value.contains(p) }?.key
    val over = held?.let { h -> under(h.from + h.move + Offset(h.size.width / 2f, h.size.height / 2f)) }
    fun put(e: Event, seen: Long, to: Pair<Long, Int>) {
        if (seen == to.first && e.part == to.second) return
        val l2 = moved(e, seen, to.first, to.second); app.putEvents(l2); val now = l2.last()
        say("انتقل إلى ${partNames[to.second]} ${Days.weekday(to.first)}" + if (now.minute >= 0) "، ${Days.clock(now.minute)}" else "", "تراجع") { app.putBack(e, l2) }
    }
    val side = 52.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.35f)
    Box(Modifier.fillMaxSize().statusBarsPadding().onGloballyPositioned { root = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = held == null).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("week"), Arrangement.spacedBy(GAP)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PageTitle("الأسبوع", when (week) { weekOf(today) -> "هالأسبوع"; weekOf(today) + 7 -> "الأسبوع الجاي"; weekOf(today) - 7 -> "الأسبوع اللي فات"; else -> "${short(week)} لين ${short(week + 6)}" }, back) }
                // right is the past, left is what comes, as Arabic reads
                IconButton({ week -= 7 }, Modifier.testTag("week_before")) { Icon(Icons.ChevronLeft, "الأسبوع اللي قبل", Modifier.size(22.dp).rotate(180f), tint = c.secondary) }
                IconButton({ week += 7 }, Modifier.testTag("week_after")) { Icon(Icons.ChevronLeft, "الأسبوع اللي بعد", Modifier.size(22.dp), tint = c.secondary) }
            }
            Card(Modifier.fillMaxWidth(), pad = 8) {
                Row(Modifier.padding(bottom = 4.dp)) { Spacer(Modifier.width(side)); partNames.forEach { Text(it, Modifier.weight(1f), style = t.labelMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center) } }
                (0..6).forEach { i ->
                    val day = week + i; val now = day == today
                    if (i > 0) HorizontalDivider(color = c.outlineVariant)
                    Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 60.dp).padding(vertical = 4.dp)) {
                        Column(Modifier.width(side).fillMaxHeight().clip(MaterialTheme.shapes.small).background(if (now) c.primary else androidx.compose.ui.graphics.Color.Transparent), Arrangement.Center, Alignment.CenterHorizontally) {
                            Text(Days.weekday(day).removePrefix("ال"), style = t.labelMedium, color = if (now) c.onPrimary else c.onSurface, maxLines = 1); Text("${LocalDate.ofEpochDay(day).dayOfMonth}", style = t.titleSmall, color = if (now) c.onPrimary else c.onSurfaceVariant)
                        }
                        val list = l.on(day)
                        (0..2).forEach { part ->
                            val here = day to part; val hot = over == here
                            Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp).onGloballyPositioned { cells[here] = it.boundsInRoot() }.clip(MaterialTheme.shapes.small).background(if (hot) c.secondaryContainer else c.surfaceContainerHigh.copy(alpha = .45f))
                                .then(if (hot) Modifier.border(1.5.dp, c.tertiary, MaterialTheme.shapes.small) else Modifier).clickable(role = Role.Button, onClickLabel = "أضف") { edit = null to here }.padding(3.dp).testTag("cell_${i}_$part"), Arrangement.spacedBy(3.dp)) {
                                list.filter { it.part == part }.forEach { e -> key(e.id) {
                                    var at by remember { mutableStateOf<LayoutCoordinates?>(null) }; val seen by rememberUpdatedState(e)
                                    Block(e, l.isDone(e, day), Modifier.fillMaxWidth().onGloballyPositioned { at = it }.alpha(if (held?.let { it.e.id == e.id && it.day == day } == true) .25f else 1f)
                                        .pointerInput(e.id, day) { detectDragGesturesAfterLongPress({ at?.let { p -> held = Carried(seen, day, p.positionInRoot(), p.size); feel.performHapticFeedback(HapticFeedbackType.LongPress) } },
                                            { held?.let { h -> under(h.from + h.move + Offset(h.size.width / 2f, h.size.height / 2f))?.let { put(h.e, h.day, it) } }; held = null }, { held = null }) { ch, d -> ch.consume(); held?.let { it.move += d } } }
                                        .clickable(role = Role.Button, onClickLabel = "عدّل") { edit = e to here }.testTag("event_${e.title}"))
                                } }
                            }
                        }
                    }
                }
            }
            Text("اضغط على خانة وأضف. واضغط مطوّل على نشاط واسحبه لمكان ثاني.", Modifier.padding(horizontal = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant)
            LookBack(all, week, today) { looking = true }
        }
        held?.let { h -> val s = LocalDensity.current; Block(h.e, false, Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { (h.from + h.move - root).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }.width(with(s) { h.size.width.toDp() }).shadow(8.dp, MaterialTheme.shapes.small)) }
    }
    edit?.let { (e, at) -> EventSheet(e, at.first, at.second, today, l, app, say) { edit = null } }
    if (looking) ReviewSheet(all, week, today, app, say) { looking = false }
}
private fun short(day: Long) = LocalDate.ofEpochDay(day).let { "${it.dayOfMonth}/${it.monthValue}" }

@Composable
private fun Block(e: Event, done: Boolean, modifier: Modifier) = Column(modifier.clip(MaterialTheme.shapes.small).background(lerpOn(e.color)).padding(6.dp, 4.dp)) {
    Text(e.title, style = t.labelSmall, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, textDecoration = if (done) TextDecoration.LineThrough else null)
    if (e.minute >= 0) Text(Days.clock(e.minute), style = t.labelSmall, color = moneyInk(e.color), maxLines = 1)
}
/** The colour of a block, on the card and not through it: a carried one covers what is under it. */
@Composable private fun lerpOn(i: Int) = androidx.compose.ui.graphics.lerp(c.surfaceContainer, moneyColor(i), if (dark) .30f else .24f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventSheet(e: Event?, day0: Long, part0: Int, today: Long, l: Life, app: App, say: Say, close: () -> Unit) = Sheet(close, "event_sheet", if (e == null) "نشاط أو موعد" else "عدّل «${e.title}»") {
    var title by rememberSaveable { mutableStateOf(e?.title.orEmpty()) }; var day by rememberSaveable { mutableLongStateOf(day0) }; var part by rememberSaveable { mutableIntStateOf(e?.part ?: part0) }; var minute by rememberSaveable { mutableIntStateOf(e?.minute ?: -1) }; var weekly by rememberSaveable { mutableStateOf(e?.weekly ?: false) }; var color by rememberSaveable { mutableIntStateOf(e?.color ?: 1) }
    var picking by remember { mutableStateOf(false) }; var timing by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }; val ask = askNotices(); val now = Clock.now()
    if (e != null && day0 <= today) { val done = l.isDone(e, day0); Chip(if (done) "تم" else "تم؟", done, Modifier.testTag("event_done")) { app.toggleEvent(e, day0) } }
    Field(title, { title = it.cut(60) }, "وش هو؟ مثل: موعد أسنان، نادي", "event_title")
    SettingRow(Icons.CalendarDays, "أي يوم؟", null, dayName(day, today), Modifier.testTag("event_day")) { picking = true }
    Text("متى؟", style = t.titleSmall, color = c.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        partNames.forEachIndexed { i, n -> Chip(n, minute < 0 && part == i, Modifier.testTag("part_$i")) { part = i; minute = -1 } }
        Chip(if (minute >= 0) Days.clock(minute) else "ساعة محددة", minute >= 0, Modifier.testTag("event_time"), Icons.Clock) { timing = true }
    }
    val late = minute >= 0 && !weekly && eventMs(day, minute) <= now; val leads = if (minute < 0) emptyList() else if (weekly) LEADS else LEADS.filter { eventMs(day, minute) - it * 60_000L > now }
    val rest = leads.drop(1).joinToString("") { "، ثم " + when (it) { 20 -> "20 دقيقة"; 10 -> "10"; else -> "دقيقة" } }
    Text(if (minute < 0) "بدون ساعة محددة ما فيه تذكير." else if (late) "هالوقت راح، وما فيه تذكير له." else when (leads.firstOrNull()) { null -> "باقي عليه أقل من دقيقة."; 30 -> "أذكرك قبله بنص ساعة$rest."; 20 -> "أذكرك قبله بـ20 دقيقة$rest."; 10 -> "أذكرك قبله بـ10 دقايق$rest."; else -> "أذكرك قبله بدقيقة." }, Modifier.testTag("event_says"), style = t.bodySmall, color = if (late) c.error else c.onSurfaceVariant)
    if (late && day == today) Chip("تقصد بكرة؟", false, Modifier.testTag("event_tomorrow")) { day = today + 1 }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("مرة وحدة", !weekly, Modifier.testTag("event_once")) { weekly = false }; Chip("كل أسبوع", weekly, Modifier.testTag("event_weekly")) { weekly = true } }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(1, 0, 4, 3, 5, 6, 2).forEach { i -> Box(Modifier.size(44.dp).clip(CircleShape).selectable(i == color, role = Role.RadioButton) { color = i }.semantics { contentDescription = "لون ${i + 1}" }, Alignment.Center) { Box(Modifier.size(if (i == color) 36.dp else 28.dp).clip(CircleShape).background(moneyColor(i)).then(if (i == color) Modifier.border(3.dp, c.onSurface, CircleShape) else Modifier)) } } }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("event_save"), enabled = title.isNotBlank()) {
        if (!saved) {
            saved = true; val p = if (minute >= 0) partOf(minute) else part; val base = e ?: Event(Ids.next(), "", day, p)
            val new = base.copy(title = title.trim(), day = day, part = p, minute = minute, weekly = weekly, color = color); val l2 = if (e == null) listOf(new) else changed(e, day0, new)
            app.putEvents(l2); if (l2.size > 1 && day == day0 && l.isDone(e!!, day0)) app.toggleEvent(l2[1], day); if (minute >= 0) ask(); close(); if (e != null && l2.size > 1) say("تغيّر من ${dayName(day, today)}، والأسابيع اللي قبله على حالها", "تراجع") { app.putBack(e, l2) }
        }
    }
    if (e != null) {
        // what he has done stays: then it ends after that week
        val from = if (l.isDone(e, day0)) day0 + 7 else day0
        if (e.weekly && e.day < from) TextButton({ close(); app.saveEvent(stopped(e, from)); say("«${e.title}» وقف من ${dayName(from, today)}", "تراجع") { app.saveEvent(e) } }, Modifier.fillMaxWidth().testTag("event_stop")) { Text("وقفه من ${dayName(from, today)}", style = t.labelLarge, color = c.error) }
        if (!e.weekly || e.day >= day0) TextButton({ close(); app.dropEvent(e); say("انحذف «${e.title}»", "تراجع") { app.saveEvent(e) } }, Modifier.fillMaxWidth().testTag("event_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذفه", style = t.labelLarge, color = c.error) }
    }
    if (timing) TimeDialog("متى يبدأ؟", if (minute >= 0) minute else partHour[part] * 60, { timing = false }) { minute = it; part = partOf(it) }
    if (picking) DayDialog(day, { picking = false }) { day = it }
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
    Text(if (facts.isEmpty()) "أول ما تنجز شي هالأسبوع يطلع لك هنا." else facts.joinToString("، "), Modifier.testTag("week_facts"), style = t.bodyMedium, color = c.onSurfaceVariant)
    if (r != null) listOf("وش نجح" to r.good, "وش يتأجل" to r.later, "وش التالي" to r.next).filter { it.second.isNotBlank() }.forEach { (a, b) -> Text(a, Modifier.padding(top = 10.dp), style = t.titleSmall, color = c.tertiary); Text(b, style = t.bodyLarge) }
    QuietButton(if (r == null) "راجع أسبوعك" else "عدّل المراجعة", Modifier.fillMaxWidth().padding(top = 12.dp).testTag("review")) { onOpen() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewSheet(all: All, week: Long, today: Long, app: App, say: Say, close: () -> Unit) = Sheet(close, "review_sheet", "مراجعة الأسبوع") {
    val r = all.life.review(week); var good by rememberSaveable { mutableStateOf(r?.good.orEmpty()) }; var later by rememberSaveable { mutableStateOf(r?.later.orEmpty()) }; var next by rememberSaveable { mutableStateOf(r?.next.orEmpty()) }
    Field(good, { good = it.cut(300) }, "وش نجح؟", "review_good", lines = 2)
    // only what has had its time; and it goes to a day that is still to come
    val left = remember { val now = Clock.now(); (week..minOf(week + 6, today)).flatMap { d -> all.life.on(d).filter { !it.weekly && !all.life.isDone(it, d) && eventMs(d, if (it.minute >= 0) it.minute else listOf(12, 18, 24)[it.part] * 60) <= now } } }; val gone = remember { mutableStateListOf<Long>() }
    if (left.isNotEmpty()) { Text("ما تم. اضغط عليه وينتقل:", style = t.titleSmall, color = c.onSurfaceVariant); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { left.forEach { e -> val to = generateSequence(e.day + 7) { it + 7 }.first { it > today }; val on = e.id in gone; Chip("${e.title}، إلى ${Days.dayDate(to)}", on, Modifier.testTag("later_${e.title}")) { if (on) { gone.remove(e.id); app.saveEvent(e) } else { gone.add(e.id); app.saveEvent(e.copy(day = to)) } } } } }
    Field(later, { later = it.cut(300) }, "وش يتأجل؟", "review_later", lines = 2); Field(next, { next = it.cut(300) }, "وش التالي؟", "review_next", lines = 2)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("review_save"), enabled = good.isNotBlank() || later.isNotBlank() || next.isNotBlank()) { app.saveReview(Review(week, good.trim(), later.trim(), next.trim())); say("انحفظت مراجعة أسبوعك", null) {}; close() }
}

/** The day's three things, no more. */
@Composable
fun FocusCard(all: All, m: Moment, app: App) = Card(Modifier.fillMaxWidth().testTag("focus")) {
    val l = all.life.focusOn(m.today); var writing by remember { mutableStateOf<Focus?>(null) }; val feel = LocalHapticFeedback.current; val left = all.life.focusOn(m.today - 1).filter { o -> !o.done && l.none { it.text == o.text } }
    Row(verticalAlignment = Alignment.CenterVertically) { CardTitle("تركيز اليوم", Modifier.weight(1f)); Text(if (l.isEmpty()) "ثلاث مهام بس" else "${l.count { it.done }} من ${l.size}", style = t.titleSmall, color = c.tertiary) }
    l.forEach { f -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).toggleable(f.done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.saveFocus(f.copy(done = it)) }.semantics { contentDescription = f.text }.testTag("focus_${f.text}"), Alignment.Center) { Tick(f.done) }
        Text(f.text, Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { writing = f }.padding(8.dp, 10.dp), style = t.bodyLarge, color = if (f.done) c.onSurfaceVariant else c.onSurface, textDecoration = if (f.done) TextDecoration.LineThrough else null)
    } }
    if (l.size < 3) {
        left.take(3 - l.size).forEach { o -> Chip("من أمس: ${o.text}", false, Modifier.padding(top = 6.dp).testTag("carry_${o.text}"), Icons.Plus) { app.carryFocus(o.text, m.today) } }
        TextButton({ writing = Focus(Ids.next(), m.today, "") }, Modifier.testTag("focus_add")) { Icon(Icons.Plus, null, Modifier.size(18.dp), tint = c.tertiary); Spacer(Modifier.width(6.dp)); Text(if (l.isEmpty()) "وش أهم شي اليوم؟" else "أضف مهمة", style = t.titleSmall, color = c.tertiary) }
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
    Row(verticalAlignment = Alignment.CenterVertically) { CardTitle("مواعيدك", Modifier.weight(1f)); TextButton(onWeek, Modifier.testTag("to_week")) { Text("الأسبوع", style = t.titleSmall, color = c.tertiary) } }
    // after midnight his day still goes on: what is left of the evening stays
    val both = (if (m.today < today) listOf(m.today to l.on(m.today).filter { !l.isDone(it, m.today) }) else emptyList()) + listOf(today, today + 1).map { it to l.on(it) }
    if (both.all { it.second.isEmpty() }) Text("اليوم وبكرة فاضية.", style = t.bodyMedium, color = c.onSurfaceVariant)
    both.filter { it.second.isNotEmpty() }.forEach { (d, list) ->
        Text(if (d < today) "باقي من ${Days.weekday(d)}" else dayName(d, today), Modifier.padding(top = 4.dp), style = t.titleSmall, color = c.onSurfaceVariant)
        list.forEach { e -> val done = l.isDone(e, d); Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d <= today) Box(Modifier.size(44.dp).clip(CircleShape).toggleable(done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.toggleEvent(e, d) }.semantics { contentDescription = e.title }.testTag("did_${e.title}"), Alignment.Center) { Tick(done) }
            Row(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { edit = e to d }.padding(8.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(moneyColor(e.color))); Text(e.title, Modifier.weight(1f), style = t.bodyLarge, color = if (done) c.onSurfaceVariant else c.onSurface, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (e.minute >= 0) Days.clock(e.minute) else partNames[e.part], style = t.titleSmall, color = c.onSurfaceVariant)
            }
        } }
    }
    TextButton({ edit = null to today }, Modifier.testTag("event_add")) { Icon(Icons.Plus, null, Modifier.size(18.dp), tint = c.tertiary); Spacer(Modifier.width(6.dp)); Text("أضف موعد", style = t.titleSmall, color = c.tertiary) }
    edit?.let { (e, d) -> EventSheet(e, d, e?.part ?: 2, today, l, app, say) { edit = null } }
}
