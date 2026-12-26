package com.imjeex.masar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.R
import com.imjeex.masar.data.*

private val pins = listOf(R.drawable.pin_0, R.drawable.pin_1, R.drawable.pin_2)
private val pinColors = listOf(0, 1, 4)     // in the colours of the village

/** How far a goal is: by its steps, or by what has been saved for it. */
fun aimShare(a: Aim, all: All): Float = if (a.doneDay > 0) 1f else if (a.plan > 0) all.money.plans.firstOrNull { it.id == a.plan }?.let { all.money.share(it) } ?: 0f else all.life.stepsOf(a).let { l -> if (l.isEmpty()) 0f else l.count { it.done }.toFloat() / l.size }

fun aimsCount(n: Int) = if (n == 1) "هدف واحد" else if (n == 2) "هدفين" else if (n % 100 in 3..10) "$n أهداف" else "$n هدف"
fun reached(l: List<Aim>) = l.count { it.doneDay > 0 }.let { if (it == 0) "${aimsCount(l.size)} قدامك" else if (l.size == 1) "تحقق هدفك" else if (it == l.size) "تحققت كلها" else "تحقق $it من ${l.size}" }

/** Goals as photos pinned to a board, each a little crooked. */
@Composable
fun AimsPage(all: All, m: Moment, app: App, back: () -> Unit, say: Say) {
    val l = all.life.aims.filter { !it.hidden }.sortedBy { it.doneDay > 0 }; var open by remember { mutableStateOf<Aim?>(null) }; var edit by remember { mutableStateOf<Aim?>(null) }; var new by remember { mutableStateOf(false) }
    Page("aims", "أهدافي", if (l.isEmpty()) null else reached(l), back) {
        if (l.isEmpty()) item { Card(Modifier.fillMaxWidth(), pad = 24) { Image(painterResource(R.drawable.thing_goal), null, Modifier.size(128.dp).align(Alignment.CenterHorizontally)); Text("علّق هدفك هنا قدام عينك، وقسّمه خطوات صغيرة.", Modifier.fillMaxWidth().padding(top = 10.dp), style = t.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center) } }
        items(l.chunked(2)) { pair -> Row(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(16.dp)) { pair.forEachIndexed { i, a -> Photo(a, all, listOf(-2.2f, 1.7f, 1.3f, -1.6f)[(l.indexOf(a) % 4)], Modifier.weight(1f).padding(top = if (i == 1) 10.dp else 0.dp)) { open = a } }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } }
        item { QuietButton("هدف جديد", Modifier.fillMaxWidth().testTag("add_aim"), Icons.Plus) { new = true } }
    }
    if (new) AimSheet(null, all, app, say) { new = false }; edit?.let { a -> AimSheet(all.life.aims.firstOrNull { it.id == a.id } ?: a, all, app, say) { edit = null } }
    open?.let { a0 -> val a = all.life.aims.firstOrNull { it.id == a0.id } ?: a0; val feel = LocalHapticFeedback.current; val steps = all.life.stepsOf(a)
        Sheet({ open = null }, "aim_open", a.title) {
            Bar(aimShare(a, all)); Text(said(a, all), style = t.bodyMedium, color = c.onSurfaceVariant)
            steps.forEach { s -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(s.done, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.tickStep(s) }.heightIn(min = 52.dp).padding(horizontal = 8.dp).testTag("step_${s.text}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(s.done); Text(s.text, Modifier.weight(1f), style = t.bodyLarge, color = if (s.done) c.onSurfaceVariant else c.onSurface) } }
            if (a.doneDay == 0L) MainButton("تحقق الهدف", Modifier.fillMaxWidth().testTag("aim_done"), Icons.Check) { app.saveAim(a.copy(doneDay = m.today), steps); open = null; say("مبروك، تحقق «${a.title}»", "تراجع") { app.saveAim(a, steps) } }
            else QuietButton("ما تحقق للحين", Modifier.fillMaxWidth().testTag("aim_undone")) { app.saveAim(a.copy(doneDay = 0), steps); open = null }
            TextButton({ open = null; edit = a }, Modifier.fillMaxWidth().testTag("aim_edit")) { Icon(Icons.Pencil, null, Modifier.size(18.dp), tint = c.tertiary); Spacer(Modifier.width(8.dp)); Text("عدّل الهدف وخطواته", style = t.labelLarge, color = c.tertiary) }
        }
    }
}
private fun said(a: Aim, all: All): String = when { a.doneDay > 0 -> "تحقق"; a.plan > 0 -> "وفّرت ${percent((aimShare(a, all) * 1000).toLong(), 1000)} منه"; else -> all.life.stepsOf(a).let { l -> if (l.isEmpty()) "بدون خطوات للحين" else "${l.count { it.done }} من ${stepsCount(l.size)}" } }

@Composable
private fun Photo(a: Aim, all: All, turn: Float, modifier: Modifier, onClick: () -> Unit) = Box(modifier.rotate(turn).testTag("aim_${a.title}"), Alignment.TopCenter) {
    // a photo is paper by night too
    val ink = Color(0xFF3B2A1C); val tint = moneyColors[pinColors[a.pin % 3]]
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().shadow(4.dp, RectangleShape).background(if (dark) Color(0xFFEDE3D1) else Color(0xFFFFFCF5)).clickable(role = Role.Button, onClick = onClick).padding(10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.25f).background(androidx.compose.ui.graphics.lerp(tint, Color(0xFFFFF7E8), .72f)), Alignment.Center) {
            if (a.doneDay > 0) Image(painterResource(R.drawable.medal), null, Modifier.fillMaxHeight(.86f)) else if (a.plan > 0) jar(aimShare(a, all)).let { Image(painterResource(it), null, Modifier.fillMaxHeight(.8f).lifted(it)) } else Icon(habitIcon(a.icon), null, Modifier.size(52.dp), tint = androidx.compose.ui.graphics.lerp(tint, Color.Black, .25f))
        }
        Text(a.title, Modifier.padding(top = 8.dp), style = t.titleLarge, color = ink, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(6.dp).clip(CircleShape).background(Color(0xFFE6DAC5))) { Box(Modifier.fillMaxWidth(aimShare(a, all)).fillMaxHeight().clip(CircleShape).background(Color(0xFF5B7740))) }
        Text(said(a, all), style = t.labelSmall, color = Color(0xFF665040))
    }
    Image(painterResource(pins[a.pin % 3]), null, Modifier.height(36.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AimSheet(a: Aim?, all: All, app: App, say: Say, close: () -> Unit) = Sheet(close, "aim_sheet", if (a == null) "هدف جديد" else "عدّل الهدف") {
    var title by rememberSaveable { mutableStateOf(a?.title.orEmpty()) }; var icon by rememberSaveable { mutableStateOf(a?.icon ?: "target") }; var pin by rememberSaveable { mutableIntStateOf(a?.pin ?: (all.life.aims.size % 3)) }; var plan by rememberSaveable { mutableLongStateOf(a?.plan ?: 0) }; var saved by remember { mutableStateOf(false) }; val draft = LocalDraft.current
    val steps = remember { mutableStateListOf<Step>().apply { a?.let { addAll(all.life.stepsOf(it)) } } }; var new by rememberSaveable { mutableStateOf("") }; val savings = all.money.plansOf(Due.GOAL)
    fun add() { if (new.isNotBlank()) steps.add(Step(Ids.next(), a?.id ?: 0, new.trim())); new = "" }
    Field(title, { title = it.cut(50) }, "الهدف، مثل: أحترف الإكسل", "aim_title")
    if (savings.isNotEmpty() || plan != 0L) { Text("طريقة القياس", style = t.titleSmall, color = c.onSurfaceVariant); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip("بخطوات", plan == 0L, Modifier.testTag("aim_steps")) { plan = 0 }; savings.forEach { p -> Chip("ادخار ${p.name}", plan == p.id, Modifier.testTag("aim_plan_${p.name}")) { plan = p.id } } } }
    if (plan == 0L) {
        Text("خطواته", style = t.titleSmall, color = c.onSurfaceVariant)
        steps.forEachIndexed { i, s -> Row(verticalAlignment = Alignment.CenterVertically) { Field(s.text, { steps[i] = s.copy(text = it.cut(80)) }, "الخطوة ${i + 1}", "aim_step_$i", Modifier.weight(1f)); IconButton(draft.touching { steps.removeAt(i) }) { Icon(Icons.Trash2, "شيل ${s.text}", Modifier.size(18.dp), tint = c.onSurfaceVariant) } } }
        Row(verticalAlignment = Alignment.CenterVertically) { Field(new, { new = it.cut(80) }, "خطوة جديدة", "step_new", Modifier.weight(1f)); IconButton({ add() }, Modifier.testTag("step_add"), enabled = new.isNotBlank()) { Icon(Icons.Plus, "أضف الخطوة", Modifier.size(22.dp), tint = if (new.isNotBlank()) c.tertiary else c.outline) } }
        Text("رمزه", style = t.titleSmall, color = c.onSurfaceVariant)
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), maxItemsInEachRow = 6) { habitIcons.forEachIndexed { i, (k, v) -> Box(Modifier.size(48.dp).clip(CircleShape).background(if (icon == k) c.primary else c.surfaceContainerHigh).selectable(icon == k, role = Role.RadioButton, onClick = draft.touching { icon = k }).semantics { contentDescription = "رمز ${i + 1}" }, Alignment.Center) { Icon(v, null, Modifier.size(22.dp), tint = if (icon == k) c.onPrimary else c.onSurface) } }; repeat((6 - habitIcons.size % 6) % 6) { Spacer(Modifier.size(48.dp)) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) { Text("الدبوس", Modifier.weight(1f), style = t.titleSmall, color = c.onSurfaceVariant); pins.forEachIndexed { i, p -> Box(Modifier.size(52.dp).clip(CircleShape).background(if (pin == i) c.secondaryContainer else Color.Transparent).selectable(pin == i, role = Role.RadioButton, onClick = draft.touching { pin = i }).semantics { contentDescription = "دبوس ${i + 1}" }, Alignment.Center) { Image(painterResource(p), null, Modifier.height(36.dp)) } } }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("aim_save"), enabled = title.isNotBlank()) { if (!saved) { saved = true; add(); app.saveAim((a ?: Aim(Ids.next(), "", "", 0)).copy(title = title.trim(), icon = icon, pin = pin, plan = plan), steps.filter { it.text.isNotBlank() }); close() } }
    if (a != null) TextButton({ close(); app.hideAim(a, true); say("انحذف «${a.title}»", "تراجع") { app.hideAim(a, false) } }, Modifier.fillMaxWidth().testTag("aim_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذف الهدف", style = t.labelLarge, color = c.error) }
}
