package com.imjeex.masar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imjeex.masar.App
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Days
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** What a new user can choose from. Nothing is chosen for him. */
val suggestions = listOf("أذكار" to "sparkles", "قراءة" to "book", "مراجعة الدبلوم" to "study", "إنجليزي" to "language", "تدريب إكسل" to "chart", "مشي" to "walk", "تمرين" to "gym", "نوم بوقته" to "moon", "ساعة بدون جوال" to "phone", "ترتيب المكان" to "home")

@Composable
fun HabitsScreen(all: All, m: Moment, app: App, back: () -> Unit, say: (String, String?, () -> Unit) -> Unit) {
    var editing by remember { mutableStateOf<Habit?>(null) }; var adding by rememberSaveable { mutableStateOf(false) }; val feel = LocalHapticFeedback.current
    val moving = rememberMoving(all.habits.map { it.id }) { app.orderHabits(it) }; val by = all.habits.associateBy { it.id }; val list = rememberLazyListState(); val order = rememberReorderableLazyListState(list) { from, to -> moving.move(from.key, to.key) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("habits"), list, PaddingValues(EDGE, 0.dp, EDGE, 24.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
        item(key = "head") { PageTitle("العادات", if (all.habits.isEmpty()) "ابدأ بعادة أو ثنتين، والباقي يجي" else "علّم اللي سويته اليوم. واللي سويته قبل تلقاه في اليوميات", back) }
        items(moving.ids.mapNotNull { by[it] }, key = { it.id }) { h -> ReorderableItem(order, h.id) { taken ->
            Card(Modifier.fillMaxWidth().held(taken).steps(moving, h.id).longPressDraggableHandle(onDragStarted = { moving.taken() }, onDragStopped = { moving.let() }), pad = 0) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c.tertiaryContainer), Alignment.Center) { Icon(habitIcon(h.icon), null, Modifier.size(20.dp), tint = c.onTertiaryContainer) }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(h.name, style = t.titleMedium); Text(all.daysOf(h).let { if (it == 0) "ابدأها اليوم" else "أنجزتها ${days(it)}" + (all.medalDays(h).let { m -> stationNext(m)?.let { n -> n - m } }?.let { n -> "، وباقي ${days(n)} على ميداليتك الجاية" } ?: "، وأخذت كل ميدالياتها") }, Modifier.testTag("days_${h.id}"), style = t.bodySmall, color = c.onSurfaceVariant) }
                    IconButton({ editing = h }, Modifier.testTag("edit_${h.id}")) { Icon(Icons.Pencil, "عدّل ${h.name}", Modifier.size(19.dp), tint = c.onSurfaceVariant) }
                }
                val on = all.isDone(h, m.today)
                Row(Modifier.fillMaxWidth().padding(8.dp).heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium).background(if (on) c.tertiaryContainer else c.surfaceContainerHigh).toggleable(on, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.toggle(h, m.today) }.padding(horizontal = 14.dp).testTag("done_${h.id}").semantics { contentDescription = h.name }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Tick(on); Text(if (on) "سويتها اليوم" else "اضغط هنا لما تسويها", style = t.titleSmall, color = if (on) c.onTertiaryContainer else c.onSurface)
                }
            } }
        }
        if (all.habits.size > 1) item(key = "how") { Text("اضغط على العادة مطوّل واسحبها عشان ترتّبها.", Modifier.padding(horizontal = 16.dp), style = t.bodySmall, color = c.onSurfaceVariant) }
        item(key = "add") { QuietButton("أضف عادة", Modifier.fillMaxWidth().testTag("add_habit"), Icons.Plus) { adding = true } }
    }
    if (adding || editing != null) HabitSheet(editing, all, { adding = false; editing = null }, { h ->
        app.hideHabit(h, true); say("انحذفت عادة «${h.name}»، وأيامها باقية لك لو رجّعتها", "تراجع") { app.hideHabit(h, false) }
    }) { name, icon -> app.saveHabit(editing, name, icon) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitSheet(h: Habit?, all: All, onDismiss: () -> Unit, onRemove: (Habit) -> Unit, onSave: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(h?.name.orEmpty()) }; var icon by rememberSaveable { mutableStateOf(h?.icon ?: "target") }; var saved by remember { mutableStateOf(false) }
    Sheet(onDismiss, "habit_sheet", if (h == null) "عادة جديدة" else "عدّل العادة") {
        Field(name, { n -> name = n.cut(40); if (icon == "target") suggestions.toMap()[name.trim()]?.let { icon = it } }, "اسم العادة", "habit_name")
        if (h == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.filter { s -> all.habits.none { it.name == s.first } }.take(6).forEach { (n, i) -> Chip(n, name == n, icon = habitIcon(i)) { name = n; icon = i } }
        }
        Text("رمزها", style = t.titleSmall, color = c.onSurfaceVariant)
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), maxItemsInEachRow = 6) {
            habitIcons.forEachIndexed { i, (k, v) -> Box(Modifier.size(48.dp).clip(CircleShape).background(if (icon == k) c.primary else c.surfaceContainerHigh).selectable(icon == k, role = Role.RadioButton, onClick = LocalDraft.current.touching { icon = k }).semantics { contentDescription = "رمز ${i + 1}" }, Alignment.Center) { Icon(v, null, Modifier.size(22.dp), tint = if (icon == k) c.onPrimary else c.onSurface) } }
            repeat((6 - habitIcons.size % 6) % 6) { Spacer(Modifier.size(48.dp)) }
        }
        MainButton(if (h == null) "أضفها" else "احفظ", Modifier.fillMaxWidth().testTag("habit_save"), enabled = name.isNotBlank()) { if (!saved) { saved = true; onSave(name.trim(), icon); onDismiss() } }
        if (h != null) TextButton({ onDismiss(); onRemove(h) }, Modifier.fillMaxWidth().testTag("habit_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذف العادة", style = t.labelLarge, color = c.error) }
    }
}
