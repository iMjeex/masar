package com.imjeex.masar.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun riyals(n: Long): String = n.toString().reversed().chunked(3).joinToString(",").reversed() + " ريال"

@Composable
fun MeScreen(all: All, app: App, say: (String, String?, () -> Unit) -> Unit) {
    val p = all.prefs; var open by rememberSaveable { mutableStateOf("") }; var found by remember { mutableStateOf<BackupData?>(null) }; val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    fun set(f: (Prefs) -> Prefs) { app.write { prefs(f) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { val ok = withContext(Dispatchers.IO) { runCatching { val text = app.backup(); ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess }; say(if (ok) "انحفظت النسخة" else "ما قدرت أحفظ الملف. جرّب مكان ثاني", null) {} }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { val b = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()?.let(Backup::read) }; if (b == null) say("هذا مو ملف نسخة من مسار", null) {} else found = b }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = EDGE).padding(bottom = 24.dp).testTag("me"), Arrangement.spacedBy(GAP)) {
        ScreenTitle(p.name.ifBlank { "أنا" })
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Image(painterResource(stages[all.stage.ordinal]), null, Modifier.size(92.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    CardTitle(all.stage.title); Text(all.next?.let { "باقي ${points(it.from - all.points)} وتصير ${it.title}" } ?: "وصلت أكبر شجرة", style = t.bodyMedium, color = c.onSurfaceVariant)
                    Bar(all.next?.let { (all.points - all.stage.from) / (it.from - all.stage.from).toFloat() } ?: 1f)
                }
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { Fact("${all.done.size}", "مرات الإنجاز", Modifier.weight(1f)); Fact("${all.sessions.count { it.candle }}", "شموعك", Modifier.weight(1f)) }
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(GAP)) { Fact(days(all.activeDays), "سلسلتك", Modifier.weight(1f)); Fact(time(all.sessions.sumOf { it.seconds }), "وقت التعلّم", Modifier.weight(1f)) }
        Text("العادة $HABIT_POINTS نقاط، والشمعة $CANDLE_POINTS، والمزاج $MOOD_POINTS. وسلسلتك ما تنقص لو غبت يوم.", Modifier.padding(horizontal = 6.dp), style = t.bodySmall, color = c.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            CardTitle("الإعدادات")
            SettingRow(Icons.User, "اسمك", null, p.name.ifBlank { "بدون" }, Modifier.testTag("set_name")) { open = "name" }
            TimeRow("وقت صحوتك", "التحية تمشي عليه", p.wake, "set_wake", Icons.Sunrise) { v -> set { it.copy(wake = v) } }
            TimeRow("بداية يومك الجديد", "قبلها ينحسب على اليوم اللي قبله", p.dayStart, "set_start", Icons.Clock) { v ->
                val now = Clock.now(); if (Days.of(now, v) != Days.of(now, p.dayStart)) say("يومك الحين صار ${Days.weekday(Days.of(now, v))}، واللي سجلته باقي على تاريخه", null) {}
                set { it.copy(dayStart = v) }
            }
            SettingRow(Icons.Flame, "جلسات التعلّم", null, "${candles(p.candleGoal)}، ${p.sessionMinutes} د", Modifier.testTag("set_learn")) { open = "learn" }
            SettingRow(Icons.Wallet, "الراتب والميزانية", null, if (p.salary > 0) riyals(p.salary) else if (p.budget > 0) "الميزانية ${riyals(p.budget)}" else "ما حددته", Modifier.testTag("set_money")) { open = "money" }
            SettingRow(Icons.Palette, "الألوان", null, looks[p.look], Modifier.testTag("set_look")) { open = "look" }
        }
        Card(Modifier.fillMaxWidth()) {
            CardTitle("النسخة الاحتياطية"); Text("بياناتك على جوالك بس. احفظ نسخة في مكان ثاني عشان ما تضيع لو تغير الجوال.", style = t.bodyMedium, color = c.onSurfaceVariant)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                QuietButton("احفظ نسخة", Modifier.weight(1f).testTag("backup"), Icons.Upload) { runCatching { save.launch("masar-${Days.stamp(Clock.now())}.json") }.onFailure { say("ما لقيت مدير ملفات في الجوال", null) {} } }
                QuietButton("استرجع", Modifier.weight(1f).testTag("restore"), Icons.Download) { runCatching { load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }.onFailure { say("ما لقيت مدير ملفات في الجوال", null) {} } }
            }
        }
    }
    val close = { open = "" }
    when (open) {
        "name" -> Sheet(close, "name_sheet", "اسمك") { var n by rememberSaveable { mutableStateOf(p.name) }; Field(n, { n = it.take(24) }, "وش نناديك؟", "name_field"); MainButton("احفظ", Modifier.fillMaxWidth().testTag("name_save")) { set { it.copy(name = n.trim()) }; close() } }
        "learn" -> Sheet(close, "learn_sheet", "جلسات التعلّم") {
            var drop by rememberSaveable { mutableStateOf("") }
            Card(Modifier.fillMaxWidth()) { LearnGoals(p) { q -> set { it.copy(sessionMinutes = q.sessionMinutes, candleGoal = q.candleGoal) } } }
            if (p.fields.isNotEmpty()) Text("المجالات", style = t.titleSmall, color = c.onSurfaceVariant)
            p.fields.forEach { f -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(f, Modifier.weight(1f), style = t.bodyLarge); IconButton({ drop = f }, Modifier.testTag("drop_$f")) { Icon(Icons.Trash2, "شيل $f", Modifier.size(19.dp), tint = c.onSurfaceVariant) } } }
            if (drop.isNotEmpty()) Ask("تشيل مجال $drop؟", "الوقت اللي تعلمته فيه يبقى محسوب لك.", "شيله", { drop = "" }) { val f = drop; drop = ""; set { it.copy(fields = it.fields - f) } }
        }
        "money" -> Sheet(close, "money_sheet", "الراتب والميزانية") {
            var s by rememberSaveable { mutableStateOf(if (p.salary > 0) "${p.salary}" else "") }; var b by rememberSaveable { mutableStateOf(if (p.budget > 0) "${p.budget}" else "") }
            Text("نستخدمها لما تنزل شاشة الفلوس في المرحلة الجاية.", style = t.bodyMedium, color = c.onSurfaceVariant)
            Field(s, { s = digits(it) }, "راتبك الشهري بالريال", "salary", number = true); Field(b, { b = digits(it) }, "ميزانية مصاريفك بالشهر", "budget", number = true)
            MainButton("احفظ", Modifier.fillMaxWidth().testTag("money_save")) { set { it.copy(salary = s.toLongOrNull() ?: 0, budget = b.toLongOrNull() ?: 0) }; close() }
        }
        "look" -> Sheet(close, "look_sheet", "الألوان") { looks.forEachIndexed { i, l -> Chip(l, p.look == i, Modifier.fillMaxWidth().testTag("look_$i"), listOf(Icons.Sunrise, Icons.Sun, Icons.Moon)[i]) { set { it.copy(look = i) } } } }
    }
    found?.let { b -> Ask("تسترجع هالنسخة؟", "فيها: ${habitsCount(b.habits.count { !it.hidden })}، ${doneCount(b.done.size)}، ${sessionsCount(b.sessions.size)}. بتحل محل كل اللي في التطبيق الحين." + if (p.run != null) " والجلسة الشغالة ما راح تنحسب." else "", "استرجعها", { found = null }) { app.scope.launch { val ok = runCatching { app.restore(b) }.isSuccess; say(if (ok) "رجعت بياناتك" else "ما قدرت أسترجعها، وبياناتك الحالية ما تغيرت", null) {} } } }
}
val looks = listOf("مع الشمس", "فاتح", "داكن")

@Composable
fun LearnGoals(p: Prefs, onChange: (Prefs) -> Unit) {
    Stepper("مدة الجلسة", p.sessionMinutes, minutes(p.sessionMinutes), 5..180, 5, "goal_minutes") { onChange(p.copy(sessionMinutes = it)) }
    Stepper("شموع كل يوم", p.candleGoal, candles(p.candleGoal), 1..12, 1, "goal_candles") { onChange(p.copy(candleGoal = it)) }
}

@Composable
private fun Fact(big: String, small: String, modifier: Modifier) = Card(modifier.fillMaxHeight(), pad = 14) { Text(big, style = t.headlineSmall, color = c.secondary); Text(small, style = t.bodySmall, color = c.onSurfaceVariant) }
