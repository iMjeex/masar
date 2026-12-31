package com.imjeex.masar.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.Anew
import com.imjeex.masar.R
import com.imjeex.masar.beginAnew
import com.imjeex.masar.keptAt
import com.imjeex.masar.takeBack
import com.imjeex.masar.remind
import com.imjeex.masar.setQuiet
import com.imjeex.masar.wipeMoney
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Light
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun riyals(n: Long): String = n.toString().reversed().chunked(3).joinToString(",").reversed() + " ريال"

@Composable
fun MeScreen(all: All, m: Moment, app: App, page: MutableState<String>, say: Say) {
    val home = { page.value = "home" }     // the step back, to where he came from
    BackHandler(page.value != "home") { home() }; val scroll = rememberScrollState()
    AnimatedContent(page.value, transitionSpec = { Flow.along(targetState != "home") }, label = "mine") { at -> when (at) {
        "week" -> WeekPage(all, m, app, home, say)
        "diary" -> DiaryPage(all, m, app, home)
        "habits" -> HabitsScreen(all, m, app, home, say)
        "aims" -> AimsPage(all, m, app, home, say)
        "care" -> CarePage(home)
        "tree" -> TreePage(all, m, home)
        "medals" -> MedalsPage(all, home)
        "view" -> ViewPage(all, m, app, home)
        else -> MeHome(all, m, app, scroll, say) { page.value = it }
    } }
}

/** What each view adds to the greeting. */
fun viewLine(scene: Int, rain: Boolean): String? = if (rain) "مطر خفيف على الجبل" else when (scene) { 1 -> "ضباب الفجر على القرية"; 2 -> "شمس الصبح على المدرجات"; 3 -> "عصر ذهبي هادي"; 4 -> "الليل هادي والفوانيس مضوّية"; else -> null }
val views = listOf("مع وقتك الفعلي", "فجر ضبابي", "صباح المدرجات", "عصر ذهبي", "ليل القرية", "مطر الجبل")

/** Six pictures of the village to choose from. They stand still here; the chosen one lives on the first page. */
@Composable
fun ViewPage(all: All, m: Moment, app: App, back: () -> Unit) = Page("view", "المناظر", "المنظر يغيّر القرية وألوان التطبيق", back) {
    items(views.indices.toList().chunked(2)) { row -> Row(horizontalArrangement = Arrangement.spacedBy(GAP)) { row.forEach { i ->
        val on = all.prefs.scene == i; val light = remember(i, m.now / 600_000) { Light.view(i, m.now) }
        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(c.surfaceContainer).then(if (on) Modifier.border(2.dp, c.tertiary, MaterialTheme.shapes.large) else Modifier).selectable(on, role = Role.RadioButton) { app.write { prefs { it.copy(scene = i) } } }.testTag("view_$i")) {
            VillageScene(light, Modifier.fillMaxWidth().aspectRatio(1.1f), alive = false)
            Row(Modifier.fillMaxWidth().padding(12.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(views[i], Modifier.weight(1f), style = t.titleSmall); if (on) Icon(Icons.CircleCheck, "مختار", Modifier.size(20.dp), tint = c.tertiary) }
        }
    } } }
}

@Composable
private fun Door(title: String, sub: String, art: Int, tag: String, modifier: Modifier, onClick: () -> Unit) = Card(modifier.fillMaxHeight().testTag(tag), onClick, 14) {
    Image(painterResource(art), null, Modifier.height(64.dp).align(Alignment.End)); Text(title, Modifier.padding(top = 6.dp), style = t.titleMedium); Text(sub, style = t.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun MeHome(all: All, m: Moment, app: App, scroll: ScrollState, say: Say, go: (String) -> Unit) {
    val p = all.prefs; var open by rememberSaveable { mutableStateOf("") }; var found by remember { mutableStateOf<BackupData?>(null) }; val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    fun set(f: (Prefs) -> Prefs) { app.write { prefs(f) } }; val heard = rememberHeard()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { val ok = withContext(Dispatchers.IO) { runCatching { val text = app.backup(); ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess }; say(if (ok) "انحفظت النسخة" else "ما قدرت أحفظ الملف. جرّب مكان ثاني", null) {} }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { val b = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()?.let(Backup::read) }; if (b == null) say("هذا مو ملف نسخة من مسار", null) {} else found = b }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("me"), Arrangement.spacedBy(GAP)) {
        ScreenTitle(p.name.ifBlank { "أنا" })
        val g = all.grove
        Card(Modifier.fillMaxWidth().testTag("go_tree"), { go("tree") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Image(rememberSmall(trees[g.shape], 96.dp), null, Modifier.size(96.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Text("شجرة تعلّمك" + if (g.done.isEmpty()) "" else "، واكتملت لك ${treesCount(g.done.size)}", style = t.labelMedium, color = c.onSurfaceVariant); CardTitle(shapeNames[g.shape]); Text(treeSays(g), Modifier.testTag("tree_line"), style = t.bodyMedium, color = c.onSurfaceVariant)
                    Bar(g.way)
                }
            }
        }
        val l = all.life; val today = Days.of(m.now, 0); val coming = l.on(today).count { !l.isDone(it, today) }; val aims = l.aims.filter { !it.hidden }
        Group("كل يوم")
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            Door("اليوميات", if (l.journalOn(m.today) != null) "كتبت اليوم" else "اكتب يومك", R.drawable.thing_journal, "go_diary", Modifier.weight(1f)) { go("diary") }
            Door("العادات", if (all.habits.isEmpty()) "أضف أول عادة" else "${all.doneOn(m.today)} من ${all.habits.size} اليوم", R.drawable.plant_daisy, "go_habits", Modifier.weight(1f)) { go("habits") }
        }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            Door("الأسبوع", if (coming > 0) "عندك اليوم ${eventsCount(coming)}" else if (l.on(today).isEmpty()) "اليوم فاضي" else "خلصت أنشطة اليوم", R.drawable.thing_week, "go_week", Modifier.weight(1f)) { go("week") }
            Door("التنفس", "خذ لك نفس", R.drawable.thing_care, "go_care", Modifier.weight(1f)) { go("care") }
        }
        Group("على المدى البعيد")
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) {
            Door("أهدافي", if (aims.isEmpty()) "علّق أول هدف" else reached(aims), R.drawable.thing_goal, "go_aims", Modifier.weight(1f)) { go("aims") }
            Door("الميداليات", (badges(all).count { it.got } + all.courses.count { it.finished && all.prefs.base["of:${it.id}"] == null } + all.habits.count { stationAt(all.medalDays(it)) > 0 }).let { if (it == 0) "أولها قريب" else "أخذت ${medalsCount(it)}" }, R.drawable.medal, "go_medals", Modifier.weight(1f)) { go("medals") }
        }
        Group("أرقامك للحين")
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { Fact("${all.done.size}", "مرات الإنجاز", Modifier.weight(1f)); Fact("${all.sessions.count { it.candle }}", "شموعك", Modifier.weight(1f)) }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { Fact(days(all.activeDays), "أيام إنجازك", Modifier.weight(1f)); Fact(time(all.sessions.sumOf { it.seconds }), "وقت التعلّم", Modifier.weight(1f)) }
        Card(Modifier.fillMaxWidth()) {
            CardTitle("الإعدادات")
            SettingRow(Icons.User, "اسمك", null, p.name.ifBlank { "بدون" }, Modifier.testTag("set_name")) { open = "name" }
            TimeRow("وقت صحوتك", "التحية والتذكير يمشون عليه", p.wake, "set_wake", Icons.Sunrise) { v -> app.write { prefs { it.copy(wake = v) }; remind() } }
            TimeRow("بداية يومك الجديد", if (p.turn > 0 && p.dayStart == 15 * 60) "يصير من 12 الليل لحاله، بعد 3 العصر اليوم" else "قبلها ينحسب على اليوم اللي قبله", p.dayStart, "set_start", Icons.Clock) { v ->
                val now = Clock.now(); if (Days.of(now, v) != Days.of(now, p.dayStart)) say("يومك الحين صار ${Days.weekday(Days.of(now, v))}، واللي سجلته باقي على تاريخه", null) {}
                set { it.copy(dayStart = v) }
            }
            SettingRow(Icons.Clock, "شكل الساعة", null, if (p.h24) "24 ساعة" else "12 ساعة", Modifier.testTag("set_clock")) { open = "clock" }
            SettingRow(Icons.Flame, "مدة جلسة التعلّم", null, length(p.sessionMinutes), Modifier.testTag("set_learn")) { open = "learn" }
            SettingRow(Icons.Moon, "ساعات الهدوء", "ما يرن فيها إلا اللي تختاره", if (p.quiet) "${Days.clock(p.quietFrom)} إلى ${Days.clock(p.quietTo)}" else "مقفلة", Modifier.testTag("set_quiet")) { open = "quiet" }
            SettingRow(Icons.Bell, "التنبيه والتطبيق مغلق", null, if (heard == null) "" else if (heard.first && heard.second) "مضبوط" else "يحتاج منك خطوة", Modifier.testTag("set_alerts")) { open = "alerts" }
            SettingRow(Icons.House, "المنظر", null, views[p.scene], Modifier.testTag("set_view")) { go("view") }
            SettingRow(Icons.Palette, "الألوان", null, looks[p.look], Modifier.testTag("set_look")) { open = "look" }
        }
        if (all.money.months.any { it.salary > 0 } || all.money.spends.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
            var sure by remember { mutableStateOf(false) }
            CardTitle("تصفير الميزانية"); Text("يمسح الأرقام المسجلة: الرواتب والمصاريف وكل دفعة سجلتها. وتبقى قوائمك مثل ما جهزتها: الفواتير والديون والادخار والتصنيفات.", style = t.bodyMedium, color = c.onSurfaceVariant)
            QuietButton("صفّر الميزانية", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("money_wipe")) { sure = true }
            if (sure) Ask("مسح أرقام الميزانية", "تنمسح الرواتب والمصاريف والدفعات، وتبقى قوائم الفواتير والديون والادخار. الممسوح ما يرجع إلا من نسخة احتياطية. لو تبغى ترجع لها بعدين، احفظ نسخة أول.", "امسح الأرقام", { sure = false }) { app.wipeMoney(); say("تصفّرت الأرقام، وقوائمك باقية", null) {} }
        }
        Card(Modifier.fillMaxWidth()) {
            var looked by remember { mutableIntStateOf(0) }; val kept = remember(all, looked) { app.keptAt() }; var sure by remember { mutableStateOf(false) }
            CardTitle("تصفير التقدم"); Text("اختر وش تبغاه يبدأ من جديد. عاداتك ومجالاتك ومواعيدك وكتبك وميزانيتك تبقى مثل ما هي.", style = t.bodyMedium, color = c.onSurfaceVariant)
            QuietButton("اختر وش يتصفّر", Modifier.fillMaxWidth().padding(top = 10.dp).testTag("anew")) { open = "anew" }
            if (kept > 0) TextButton({ sure = true }, Modifier.fillMaxWidth().testTag("take_back")) { Icon(Icons.Undo2, null, Modifier.size(18.dp), tint = c.tertiary); Spacer(Modifier.width(8.dp)); Text("تراجع عن آخر تصفير", style = t.titleSmall, color = c.tertiary) }
            if (sure) Ask("التراجع عن التصفير", "يرجع التطبيق كله مثل ما كان ${Days.date(kept)} قبل التصفير، وكل شي سجلته بعده ينشال.", "رجّعه", { sure = false }) { scope.launch { val ok = app.takeBack(); looked++; say(if (ok) "رجع كل شي مثل ما كان" else "ما قدرت أقرا النسخة المحفوظة", null) {} } }
        }
        Card(Modifier.fillMaxWidth()) {
            CardTitle("النسخة الاحتياطية"); Text("بياناتك على جوالك بس. احفظ نسخة في مكان ثاني عشان ما تضيع لو تغيّر الجوال. ملفات الكتب نفسها ما تدخل في النسخة، بس تظليلاتك ومكانك فيها.", style = t.bodyMedium, color = c.onSurfaceVariant)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                QuietButton("احفظ نسخة", Modifier.weight(1f).testTag("backup"), Icons.Upload) { runCatching { save.launch("masar-${Days.stamp(Clock.now())}.json") }.onFailure { say("ما لقيت مدير ملفات في الجوال", null) {} } }
                QuietButton("استرجع", Modifier.weight(1f).testTag("restore"), Icons.Download) { runCatching { load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }.onFailure { say("ما لقيت مدير ملفات في الجوال", null) {} } }
            }
        }
    }
    val close = { open = "" }
    when (open) {
        "name" -> Sheet(close, "name_sheet", "اسمك") { var n by rememberSaveable { mutableStateOf(p.name) }; Field(n, { n = it.cut(24) }, "الاسم", "name_field"); MainButton("احفظ", Modifier.fillMaxWidth().testTag("name_save")) { set { it.copy(name = n.trim()) }; close() } }
        "clock" -> Sheet(close, "clock_sheet", "شكل الساعة") { Text("يمشي على كل الأوقات في التطبيق.", style = t.bodyMedium, color = c.onSurfaceVariant); ClockChoice(app) }
        "learn" -> Sheet(close, "learn_sheet", "مدة جلسة التعلّم") { Card(Modifier.fillMaxWidth()) { LearnGoals(p) { set(it) } }; Text("تطلع لك جاهزة مع كل جلسة، وتقدر تغيّرها وقتها. ومجالاتك وكورساتك تعدلها من شاشة التعلّم.", style = t.bodyMedium, color = c.onSurfaceVariant) }
        "quiet" -> Sheet(close, "quiet_sheet", "ساعات الهدوء") {
            fun put(f: (Prefs) -> Prefs) { app.setQuiet(f) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("مقفلة", !p.quiet, Modifier.testTag("quiet_off")) { put { it.copy(quiet = false) } }; Chip("شغالة", p.quiet, Modifier.testTag("quiet_on")) { put { it.copy(quiet = true) } } }
            if (p.quiet) Card(Modifier.fillMaxWidth()) { TimeRow("من", null, p.quietFrom, "quiet_from", Icons.Moon) { v -> put { it.copy(quietFrom = v) } }; TimeRow("إلى", null, p.quietTo, "quiet_to", Icons.Sunrise) { v -> put { it.copy(quietTo = v) } } }
            if (p.quiet && p.quietFrom == p.quietTo) Text("البداية والنهاية نفس الوقت، فما فيه هدوء.", style = t.bodyMedium, color = c.error)
            if (p.quiet && all.life.events.any { it.minute >= 0 }) Unheard()
            Text("مواعيدك ما ترن في هالوقت، ولما يخلص يجيك إشعار واحد باللي مرّ فيه. والموعد المهم تقدر تخليه يرن حتى في الهدوء، من صفحته. نهاية جلسة التعلّم ترن دايم، لأنك أنت اللي بديتها.", style = t.bodyMedium, color = c.onSurfaceVariant)
        }
        "alerts" -> AlertsSheet(close)
        "anew" -> AnewSheet(all, app, scope, say, close)
        "look" -> Sheet(close, "look_sheet", "الألوان") { looks.forEachIndexed { i, l -> Chip(l, p.look == i, Modifier.fillMaxWidth().testTag("look_$i"), listOf(Icons.Sunrise, Icons.Sun, Icons.Moon)[i]) { set { it.copy(look = i) } } } }
    }
    found?.let { b -> Ask("استرجاع النسخة", "فيها: ${habitsCount(b.habits.count { !it.hidden })}، ${doneCount(b.done.size)}، ${sessionsCount(b.sessions.size)}، ${spendsCount(b.money.spends.size)}، ${booksCount(b.life.books.size)}، ${b.courses.count { it.goneDay == 0L }.let { if (it == 0) "بدون كورسات" else if (it == 1) "كورس واحد" else if (it == 2) "كورسين" else if (it % 100 in 3..10) "$it كورسات" else "$it كورس" }}. بتحل محل كل اللي في التطبيق الحين." + (if (b.money.months.isEmpty() && all.money.months.isNotEmpty()) " وما فيها بيانات الميزانية، فراتبك وفواتيرك وأهدافك ومصاريفك المسجلة بتنشال." else "") + (if (b.life == Life() && all.life != Life()) " وما فيها أسبوعك وكتبك ويومياتك وأهدافك، فبتنشال." else "") + if (p.run != null) " والجلسة الشغالة ما راح تنحسب." else "", "استرجعها", { found = null }) { app.scope.launch { val ok = runCatching { app.restore(b) }.isSuccess; say(if (ok) "رجعت بياناتك" else "ما قدرت أسترجعها، وبياناتك الحالية ما تغيرت", null) {} } } }
}
/** Everything that can begin anew, with how much of it there is; he marks what he means, and is told it once more before it goes. */
@Composable
private fun AnewSheet(all: All, app: App, scope: kotlinx.coroutines.CoroutineScope, say: Say, close: () -> Unit) = Sheet(close, "anew_sheet", "تصفير التقدم") {
    val there = Anew.entries.mapNotNull { a -> a.held(all)?.let { a to it } }; val marked = remember { mutableStateListOf<Anew>() }; var sure by remember { mutableStateOf(false) }; var going by remember { mutableStateOf(false) }
    if (there.isEmpty()) { Text("ما فيه شي يتصفّر للحين.", Modifier.testTag("anew_none"), style = t.bodyLarge, color = c.onSurfaceVariant); return@Sheet }
    val every = marked.size == there.size
    Chip(if (every) "شيل التحديد" else "حدد الكل", every, Modifier.testTag("anew_all")) { marked.clear(); if (!every) marked.addAll(there.map { it.first }) }
    Card(Modifier.fillMaxWidth(), pad = 8) { there.forEach { (a, held) -> val on = a in marked
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.small).toggleable(on, role = Role.Checkbox) { if (it) marked.add(a) else marked.remove(a) }.padding(8.dp).testTag("anew_${a.name}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(on); Column(Modifier.weight(1f)) { Text(a.title, style = t.titleSmall); Text(held, style = t.bodySmall, color = c.onSurfaceVariant) } }
    } }
    MainButton(if (going) "لحظة" else "صفّر المحدد", Modifier.fillMaxWidth().testTag("anew_go"), enabled = marked.isNotEmpty() && !going) { sure = true }
    if (sure) Ask("تصفير ${if (marked.size == 1) marked[0].title else "المحدد"}", "بيتصفّر: ${Anew.entries.filter { it in marked }.joinToString("، ") { it.title }}. والباقي ما ينلمس. قبلها ينحفظ كل شي داخل التطبيق، وتقدر تتراجع من نفس المكان.", "صفّرها", { sure = false }) {
        going = true; scope.launch { val ok = app.beginAnew(marked.toSet()); close(); say(if (ok) "تصفّر اللي حددته" else "ما قدرت أحفظ نسخة قبل التصفير، فما لمست شي", null) {} }
    }
}
val looks = listOf("مع الشمس", "فاتح", "داكن")

@Composable
fun LearnGoals(p: Prefs, onChange: ((Prefs) -> Prefs) -> Unit) {
    Stepper("مدة الجلسة", p.sessionMinutes, length(p.sessionMinutes), 5..180, 5, "goal_minutes") { v -> onChange { it.copy(sessionMinutes = v) } }
}

@Composable private fun Group(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, style = t.titleMedium, color = c.onSurfaceVariant)

@Composable
private fun Fact(big: String, small: String, modifier: Modifier) = Card(modifier.fillMaxHeight(), pad = 14) { RollingLine(big, "me:$small", style = t.headlineSmall, color = c.secondary); Text(small, style = t.bodySmall, color = c.onSurfaceVariant) }
