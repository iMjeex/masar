package com.imjeex.masar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.Subjects
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LearnScreen(all: All, m: Moment, app: App, wish: MutableState<String>, length: MutableIntState, say: Say) {
    val run = all.prefs.run; var adding by rememberSaveable { mutableStateOf(false) }; val times = all.times(m.today)
    // what he touched; or what has come to its end and waits for his word; or the next thing not learned today
    val now = all.learning.firstOrNull { it.name == wish.value } ?: all.learning.firstOrNull { it.length in 1..learnedDays(it, all.sessions) } ?: all.learning.firstOrNull { it.name !in times } ?: all.learning.firstOrNull()
    val card = remember { BringIntoViewRequester() }; val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("learn"), Arrangement.spacedBy(GAP)) {
        ScreenTitle("التعلّم", if (all.learning.isEmpty()) "أضف كورس أو مجال، وكل جلسة تخلصها تضوي شمعته" else null)
        // what comes and goes brings its own room with it, so nothing is left between the cards when it is away
        Column {
        AnimatedContent(run != null, label = "session") { going -> if (going) run?.let { Box(Modifier.padding(bottom = GAP)) { Going(it, app, say) } } ?: Box(Modifier.fillMaxWidth()) }
        Fields(all, m, run, times, now) { if (it == null) adding = true else if (run != null) say("جلسة ${run.field} شغالة الحين", null) {} else { wish.value = it.name; scope.launch { delay(60); card.bringIntoView() } } }
        AnimatedContent(run == null && now != null, Modifier.bringIntoViewRequester(card), label = "start") { free -> if (free) now?.let { Box(Modifier.padding(top = GAP)) { Start(it, all, app, length, wish, say) } } ?: Box(Modifier.fillMaxWidth()) }
        }
        val week = all.week(m.today)
        Card(Modifier.fillMaxWidth()) {
            CardTitle("آخر 7 أيام")
            if (week.isEmpty()) Text("أول جلسة تخلصها، يطلع لك هنا كم تعلمت في كل مجال.", style = t.bodyMedium, color = c.onSurfaceVariant)
            else {
                Text("المجموع ${time(week.sumOf { it.second })}", Modifier.testTag("week_total"), style = t.bodyMedium, color = c.onSurfaceVariant); SevenDays(all, m.today)
                week.forEach { (f, s) -> Row(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("week_$f")) { Text(f, Modifier.weight(1f), style = t.titleSmall); Text(time(s), style = t.titleSmall, color = c.onSurfaceVariant) } }
            }
        }
        val done = all.courses.filter { it.finished }.sortedByDescending { it.doneDay }; var back by remember { mutableStateOf<Course?>(null) }
        if (done.isNotEmpty()) Card(Modifier.fillMaxWidth().testTag("finished")) {
            CardTitle("كورسات خلصتها")
            done.forEach { x -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "رجّعه") { back = x }.padding(vertical = 10.dp).testTag("finished_${x.name}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Medal(habitIcon(x.icon), 1f, ribbon(x, all), Modifier.height(56.dp)); Column(Modifier.weight(1f)) { Text(x.name, style = t.titleMedium); Text(record(x, all), style = t.bodySmall, color = c.onSurfaceVariant) }; Text("رجّعه", Modifier.padding(start = 8.dp), style = t.titleSmall, color = c.tertiary)
            } }
        }
        back?.let { x -> if (all.learning.any { it.name == x.name }) { LaunchedEffect(x) { back = null; say("عندك مجال بهالاسم الحين. غيّر اسمه أول، وبعدها رجّع هذا.", null) {} } } else Ask("رجوع «${x.name}» لمجالاتك", "يرجع ينحسب من تعلّمك كل يوم، وترجع ميداليته ${if (x.length > 0) "على التقدّم اللي وصلته" else "رمادية"} لين تخلصه مرة ثانية.", "رجّعه", { back = null }, loses = false) { app.reopenCourse(x); say("رجع «${x.name}» لمجالاتك", null) {} } }
    }
    if (adding) CourseSheet(null, all, app, say, { adding = false }) { wish.value = it }
}
/** A column for each of the seven days, as high as the time that was learned on it, with that time written above it. */
@Composable
private fun SevenDays(all: All, today: Long) {
    val l = (today - 6..today).map { d -> d to all.sessions.filter { it.day == d }.sumOf { it.seconds } }; val most = l.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("seven_days"), Arrangement.spacedBy(6.dp), Alignment.Bottom) { l.forEach { (d, s) ->
        val m = s / 60; val said = if (m == 0) "ما تعلمت" else time(s)
        Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${if (d == today) "اليوم" else Days.weekday(d)}: $said" }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (m > 0) Text(if (m < 60) "$m د" else if (m % 60 == 0) "${m / 60} س" else "${m / 60} س\n${m % 60} د", style = t.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth(.62f).height(if (m == 0) 3.dp else (72 * s / most.toFloat()).coerceAtLeast(6f).dp).clip(MaterialTheme.shapes.extraSmall).background(if (m == 0) c.outline.copy(alpha = .4f) else c.tertiary))
            Text(if (d == today) "اليوم" else if (LocalDensity.current.fontScale > 1.2f) Days.letter(d) else Days.weekday(d).removePrefix("ال"), Modifier.padding(top = 6.dp), style = t.labelSmall, color = if (d == today) c.tertiary else c.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
    } }
}
/** "60 يوم، 60 ساعة، 25 فبراير" */
fun record(x: Course, all: All): String = listOfNotNull(learnedDays(x, all.sessions).takeIf { it > 0 }?.let { days(it) }, all.sessions.filter { x.has(it) }.sumOf { it.seconds }.takeIf { it >= 60 }?.let { time(it) }, x.doneDay.takeIf { it > 0 }?.let { "خلصته ${com.imjeex.masar.logic.Days.dayDate(it)}" }).joinToString("، ")

/** Every field with its candle: grey until it is learned, with a gold edge while it is going on, green when it is done today. */
@Composable
private fun Fields(all: All, m: Moment, run: Run?, times: Map<String, Int>, now: Course?, onPick: (Course?) -> Unit) = Card(Modifier.fillMaxWidth(), pad = 12) {
    val l = all.learning; val done = l.count { it.name in times }; val wide = if (LocalDensity.current.fontScale > 1.25f) 2 else 3
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { CardTitle("مجالاتك اليوم", Modifier.weight(1f)); if (l.isNotEmpty()) Text(if (done == l.size) "خلصتها كلها" else "خلصت $done من ${l.size}", Modifier.testTag("lit"), style = t.titleSmall, color = c.tertiary) }
    (l + null).chunked(wide).forEach { row -> Row(Modifier.padding(top = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        row.forEach { x -> val place = Modifier.weight(1f).fillMaxHeight()
            if (x == null) Column(place.heightIn(min = 104.dp).clip(MaterialTheme.shapes.medium).border(1.dp, c.outline.copy(alpha = .5f), MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(null) }.padding(8.dp).testTag("new_field"), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Icon(Icons.Plus, null, Modifier.size(24.dp), tint = c.tertiary); Text(if (l.isEmpty()) "أضف أول كورس أو مجال" else "كورس أو مجال", style = t.titleSmall, color = c.tertiary, textAlign = TextAlign.Center) }
            else FieldTile(x, times[x.name] ?: 0, run?.field == x.name, run == null && x.id == now?.id, place) { onPick(x) }
        }
        repeat(wide - row.size) { Spacer(Modifier.weight(1f)) }
    } }
}

@Composable
private fun FieldTile(x: Course, times: Int, going: Boolean, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val done = times > 0; val bg by animateColorAsState(if (done) c.tertiaryContainer else if (dark) Color(0xFF3A414D) else Color(0xFFE2E1DE), tween(400), label = "field"); val ink = if (done) c.onTertiaryContainer else c.onSurface
    Box(modifier.heightIn(min = 104.dp).clip(MaterialTheme.shapes.medium).background(bg)
        .then(if (picked || going) Modifier.border(2.dp, if (going) c.primary else c.tertiary, MaterialTheme.shapes.medium) else Modifier).selectable(picked, role = Role.RadioButton, onClick = onClick).semantics { stateDescription = if (going) "شغال الحين" else if (done) "خلصته اليوم" + if (times > 1) " ${times(times)}" else "" else "ما سويته اليوم" }.testTag("field_${x.name}")) {
        Column(Modifier.fillMaxWidth().align(Alignment.Center).padding(6.dp, 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Candle(done, Modifier.size(56.dp, 52.dp).absoluteOffset(x = 2.5.dp), (x.id % 7) * 1.3f)     // its handle is not part of its middle
            Text(x.name, style = t.titleSmall, color = ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (done) Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(c.tertiary), Alignment.Center) { Icon(Icons.Check, null, Modifier.size(14.dp), tint = c.onTertiary) }
        if (times > 1) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).height(22.dp).clip(CircleShape).background(c.tertiary).padding(horizontal = 7.dp), Alignment.Center) { Text("\u2066×$times\u2069", Modifier.offset(y = 1.dp).testTag("again_${x.name}"), style = t.labelMedium, color = c.onTertiary) }
    }
}

/** The chosen field: how far it is, and a session of it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Start(x: Course, all: All, app: App, length: MutableIntState, wish: MutableState<String>, say: Say) = Card(Modifier.fillMaxWidth()) {
    val minutes = if (length.intValue > 0) length.intValue else all.prefs.sessionMinutes; var edit by remember { mutableStateOf<Course?>(null) }; var ending by remember { mutableStateOf<Course?>(null) }; var more by remember(x.id) { mutableStateOf(false) }
    val ctx = LocalContext.current; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}; val been = learnedDays(x, all.sessions); val spent = all.sessions.filter { x.has(it) }.sumOf { it.seconds }; val full = x.length in 1..been
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Medal(habitIcon(x.icon), courseShare(x, all), ribbon(x, all), Modifier.height(72.dp))
        Column(Modifier.weight(1f)) { Text(x.name, Modifier.testTag("chosen"), style = t.titleLarge, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(if (x.length > 0) "$been من ${days(x.length)}" else if (been > 0) "تعلمته ${days(been)}" else if (spent >= 60) "تعلمت فيه ${time(spent)}، وباقي تكمل جلسة لآخرها" else "ما بديت فيه للحين", Modifier.testTag("been"), style = t.bodyMedium, color = c.onSurfaceVariant) }
        IconButton({ edit = x }, Modifier.offset(x = 14.dp).testTag("edit_field")) { Icon(Icons.Pencil, "عدّل ${x.name}", Modifier.size(20.dp), tint = c.onSurfaceVariant) }
    }
    if (full) {
        Text("كملت المدة اللي حددتها (${days(x.length)}). إذا خلصت الكورس علّمه.", Modifier.padding(top = 10.dp).testTag("course_full"), style = t.titleSmall)
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { MainButton("أنهِ الكورس", Modifier.weight(1f).testTag("course_yes")) { app.finishCourse(x) }; QuietButton("مدّد المدة", Modifier.weight(1f).testTag("course_more")) { more = !more } }
        if (more) FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { listOf(7 to "أسبوع", 15 to "15 يوم", 30 to "30 يوم").forEach { (n, text) -> Chip("زد $text", false, Modifier.testTag("more_$n")) { app.saveCourse(x, x.name, x.icon, maxOf(x.length, been) + n) } } }
    }
    Stepper("مدة الجلسة", minutes, length(minutes), 5..180, 5, "minutes") { length.intValue = it }
    if (all.sessions.isNotEmpty()) Unheard()     // before the first session he has not been asked yet
    MainButton("ابدأ جلسة", Modifier.fillMaxWidth().testTag("start"), Icons.Play) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) runCatching { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        app.startSession(x.name, minutes * 60)
    }
    if (!full && (been > 0 || x.length > 0)) TextButton({ ending = x }, Modifier.lowFoot().fillMaxWidth().testTag("course_done")) { Icon(Icons.Trophy, null, Modifier.size(18.dp), tint = c.tertiary); Spacer(Modifier.width(8.dp)); Text("خلصت الكورس", style = t.titleSmall, color = c.tertiary) }
    edit?.let { e -> CourseSheet(e, all, app, say, { edit = null }) { wish.value = it } }
    ending?.let { x -> val gift = gift(x, all.courses, all.sessions); Ask("إنهاء «${x.name}»", "تصير ميداليته ذهبية، ${if (gift > 0) "وينضاف لشجرتك ${fullDays(gift)}، " else ""}ويطلع من مجالاتك اليومية. وتقدر ترجّعه بعدين.", "أنهِ الكورس", { ending = null }, "باقي لي", false) { app.finishCourse(x) } }
}
/** How much of a course's medal has its colour: all of it only when he has said that it is finished. */
fun courseShare(x: Course, all: All): Float = if (x.doneDay > 0) 1f else if (x.length > 0) (learnedDays(x, all.sessions) / x.length.toFloat()).coerceAtMost(.999f) else 0f
/** The colour of its ribbon: they are given out in turn, and a course keeps its own when it is taken up again. */
fun ribbon(x: Course, all: All): Long = all.courses.map { it.name to it.since }.distinct().indexOf(x.name to x.since).coerceAtLeast(0) % 5 + 1L

/** One line when the phone would keep a reminder to itself while the app is closed. */
@Composable
fun Unheard() {
    val seen = rememberHeard(); var open by remember { mutableStateOf(false) }
    if (seen != null && !(seen.first && seen.second)) TextButton({ open = true }, Modifier.fillMaxWidth().testTag("unheard")) { Text("جوالك ممكن يوقف التنبيه والتطبيق مغلق. اضغط وشف الحل.", style = t.bodySmall, color = c.secondary, textAlign = TextAlign.Center) }
    if (open) AlertsSheet { open = false }
}

/** A course or a field: its name, the days it should take, and its picture. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseSheet(x: Course?, all: All, app: App, say: Say, close: () -> Unit, onSaved: (String) -> Unit) = Sheet(close, "field_sheet", if (x == null) "كورس أو مجال جديد" else "عدّل «${x.name}»") {
    var name by rememberSaveable { mutableStateOf(x?.name.orEmpty()) }; var length by rememberSaveable { mutableStateOf(x?.length?.takeIf { it > 0 }?.toString().orEmpty()) }; // the sign follows the name until he picks one himself
    var icon by rememberSaveable { mutableStateOf(x?.icon ?: Subjects.NEUTRAL) }; var his by rememberSaveable { mutableStateOf(x != null && x.icon != Subjects.icon(x.name)) }; var every by rememberSaveable { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }; var sure by remember { mutableStateOf(false) }; val draft = LocalDraft.current
    val n = name.trim(); val twice = all.learning.any { it.name == n && it.id != x?.id }
    // two that have the same name have the same hours: they could not be told apart again
    val used = !twice && if (x == null) all.courses.any { it.name == n && it.finished } else n != x.name && (all.courses.any { it.name == n } || all.sessions.any { it.field == n })
    Field(name, { name = it.cut(30); if (!his) icon = Subjects.icon(name) }, "مثل: كورس إكسل، إنجليزي", "field_name"); if (twice || used) Text(if (twice) "عندك مجال بهالاسم." else if (x == null) "عندك كورس خلصته بهالاسم. رجّعه من «كورسات خلصتها»، أو اختر اسم ثاني." else "هالاسم لمجال قديم له وقته، ولو أخذته تختلط الأوقات. اختر اسم ثاني.", Modifier.testTag("field_taken"), style = t.bodySmall, color = c.error)
    Field(length, { length = digits(it).take(3) }, "عدد أيام التعلّم (اختياري)", "course_days", number = true)
    Text("ينحسب كل يوم تكمل فيه جلسة، وتتلوّن ميداليته معه، ولما تكمل المدة أسألك إذا خلصته. ولو ما له نهاية، خلّ المدة فاضية.", style = t.bodySmall, color = c.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(c.primary).testTag("sign_$icon"), Alignment.Center) { Icon(habitIcon(icon), null, Modifier.size(24.dp), tint = c.onPrimary) }
        Column(Modifier.weight(1f)) { Text("رمزه على الميدالية", style = t.titleSmall); if (!his) Text("اختاره التطبيق من الاسم", style = t.bodySmall, color = c.onSurfaceVariant) }
        TextButton({ every = !every }, Modifier.testTag("signs")) { Text(if (every) "أخفِ الرموز" else "غيّر الرمز", style = t.titleSmall, color = c.tertiary) }
    }
    if (every) FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), maxItemsInEachRow = 6) {
        val signs = remember { courseIcons.distinctBy { it.second } }
        signs.forEachIndexed { i, (k, v) -> val on = habitIcon(icon) == v; Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHigh).selectable(on, role = Role.RadioButton, onClick = draft.touching { icon = k; his = true }).semantics { contentDescription = "رمز ${i + 1}" }.testTag("pick_$k"), Alignment.Center) { Icon(v, null, Modifier.size(22.dp), tint = if (on) c.onPrimary else c.onSurface) } }
        repeat((6 - signs.size % 6) % 6) { Spacer(Modifier.size(48.dp)) }
    }
    MainButton(if (x == null) "أضفه" else "احفظ", Modifier.fillMaxWidth().testTag("field_save"), enabled = n.isNotEmpty() && !twice && !used) { if (!saved) { saved = true; app.saveCourse(x, n, icon, length.toIntOrNull() ?: 0); onSaved(n); close() } }
    if (x != null) { val going = all.prefs.run?.field == x.name
        TextButton({ sure = true }, Modifier.fillMaxWidth().testTag("field_remove"), enabled = !going) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = if (going) c.outline else c.error); Spacer(Modifier.width(8.dp)); Text("شيله من مجالاتي", style = t.labelLarge, color = if (going) c.outline else c.error) }
        if (sure) Ask("إزالة «${x.name}»", if (all.courses.any { it.id != x.id && it.name == x.name && it.since == x.since && it.doneDay > 0 }) "يرجع لـ«كورسات خلصتها» بميداليته، والوقت اللي تعلمته يبقى محسوب لك." else "الوقت اللي تعلمته فيه يبقى محسوب لك، وعدّاد أيامه وميداليته ينشالون معه.", "شيله", { sure = false }) { close(); app.dropCourse(x); say("انشال «${x.name}»", "تراجع") { app.putCourse(x) } } }
}

@Composable
private fun Going(r: Run, app: App, say: Say) = Card(Modifier.fillMaxWidth()) {
    var now by remember { mutableLongStateOf(Clock.now()) }; var stopping by remember { mutableStateOf(false) }; val paused = r.pausedLeft != null; val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(r) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = Clock.now(); if (!paused && now >= r.endAt) app.finishIfDue(); if (!Live.moving) break; delay(250) } } }
    // the candle stays in sight while he learns
    DisposableEffect(paused) { view.keepScreenOn = !paused; onDispose { view.keepScreenOn = false } }
    val left = r.left(now); val share = 1 - left / r.total.toFloat(); val track = c.surfaceContainerHighest; val ring = c.primary
    Column(Modifier.fillMaxWidth().testTag("going"), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(if (paused) "${r.field} · موقفة" else r.field, style = t.titleMedium, color = c.onSurfaceVariant)
        Box(Modifier.size(250.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) { val w = 9.dp.toPx(); drawArc(track, 0f, 360f, false, style = Stroke(w)); if (share > 0) drawArc(ring, -90f, 360f * share, false, style = Stroke(w, cap = StrokeCap.Round)) }
            Candle(!paused, Modifier.size(164.dp, 153.dp).absoluteOffset(14.dp, (-7).dp))
        }
        Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", Modifier.testTag("left"), style = t.displayLarge, color = c.onSurface, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            if (paused) MainButton("كمّل", Modifier.weight(1f).testTag("resume"), Icons.Play) { app.resumeSession() } else MainButton("وقفة", Modifier.weight(1f).testTag("pause"), Icons.Pause) { app.pauseSession() }
            QuietButton("أنهيها", Modifier.weight(1f).testTag("stop"), Icons.Square) { stopping = true }
        }
        Unheard()
    }
    if (stopping) Ask("إنهاء الجلسة قبل وقتها", if (r.total - left >= 60) "ينحسب لك ${time(r.total - left)} تعلّم. الشمعة تضوي لما تكمل الجلسة لآخرها." else "ما صار لها دقيقة، فما راح تنحسب.", "أنهِ الجلسة", { stopping = false }, "كمّل الجلسة") { val spent = r.total - r.left(Clock.now()); app.stopSession(); if (spent >= 60) say("انحسب لك ${time(spent)} في ${r.field}", null) {} }
}
