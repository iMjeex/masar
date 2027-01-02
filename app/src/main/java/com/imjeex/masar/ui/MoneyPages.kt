package com.imjeex.masar.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.imjeex.masar.*
import com.imjeex.masar.R
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import kotlinx.coroutines.launch

/** A page of the money part: a way back, a title, and its list. */
@Composable
fun Page(tag: String, title: String, sub: String?, back: (() -> Unit)?, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag(tag), contentPadding = PaddingValues(EDGE, 0.dp, EDGE, 24.dp), verticalArrangement = Arrangement.spacedBy(GAP)) { item { if (back == null) ScreenTitle(title, sub) else PageTitle(title, sub, back) }; content() }
@Composable
fun PageTitle(title: String, sub: String?, back: () -> Unit) = Row(Modifier.offset(x = (-12).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { IconButton(back, Modifier.padding(top = titleDrop()).testTag("money_back")) { Icon(Icons.ArrowRight, "رجوع", Modifier.size(24.dp), tint = c.secondary) }; ScreenTitle(title, sub) }

/** One thing to pay this month: a tap on the circle says it is paid. */
@Composable
private fun DueRow(d: Due, name: String, app: App, onEdit: (() -> Unit)?) {
    val feel = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(CircleShape).toggleable(d.paid, role = Role.Checkbox) { if (it) feel.performHapticFeedback(HapticFeedbackType.Confirm); app.pay(d) }.semantics { contentDescription = if (d.kind == Due.GOAL) "ادّخرت لـ${name}" else "دفعت ${name}" }.testTag("pay_${d.name}"), Alignment.Center) { Tick(d.paid, 28) }
        Row(Modifier.weight(1f).heightIn(min = 52.dp).clip(MaterialTheme.shapes.small).then(if (onEdit == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = "عدّل", onClick = onEdit)).padding(horizontal = 8.dp).testTag("due_${d.name}"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(name, style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(d.paidAt?.let { "${if (d.kind == Due.GOAL) "ادّخرته" else "تم الدفع"} ${Days.date(it)}" } ?: if (d.kind == Due.BILL && !d.monthly) "باقي، مرة وحدة" else "باقي", style = t.bodySmall, color = c.onSurfaceVariant) }
            Text(money(d.amount), style = t.titleMedium, color = if (d.paid) c.onSurfaceVariant else c.onSurface); if (onEdit != null) Icon(Icons.Pencil, null, Modifier.size(16.dp), tint = c.outline) else Spacer(Modifier.width(16.dp))
        }
    }
}

/** "باقي 900 من 2,100": what a list still owes, of all it is. */
private fun leftOf(l: List<Due>): String { val sum = l.sumOf { it.amount }; val left = l.filter { !it.paid }.sumOf { it.amount }; return if (left == 0L) "خلصتها كلها، ${money(sum)} ريال" else "باقي ${money(left)} من ${money(sum)} ريال" }
@Composable
private fun DuesTitle(title: String, l: List<Due>) = Column(Modifier.padding(8.dp)) { CardTitle(title); if (l.isNotEmpty()) Text(leftOf(l), Modifier.testTag("left_$title"), style = t.bodyMedium, color = c.onSurfaceVariant) }

@Composable
fun BillsPage(b: Money, mo: Month, app: App, back: () -> Unit, open: (MoneySheet) -> Unit) {
    val all = b.duesOf(mo); val bills = all.filter { it.kind == Due.BILL }
    Page("bills", "الالتزامات", if (all.isEmpty()) "إيجار، جوال، كهرب، أقساط" else leftOf(all), back) {
        item { Card(Modifier.fillMaxWidth().testTag("list_0"), pad = 8) { DuesTitle("الفواتير", bills); bills.forEach { d -> DueRow(d, b.shown(d), app) { open(MoneySheet.Bill(d)) } }; QuietButton("أضف فاتورة", Modifier.fillMaxWidth().padding(8.dp).testTag("add_bill"), Icons.Plus) { open(MoneySheet.Bill(null)) } } }
        b.waiting(mo).takeIf { it.isNotEmpty() }?.let { l -> item { Card(Modifier.fillMaxWidth(), pad = 8) { CardTitle("تبدأ من راتبك الجاي", Modifier.padding(8.dp)); l.forEach { d -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = "عدّل") { open(MoneySheet.Bill(d)) }.padding(horizontal = 8.dp).testTag("wait_${d.name}"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(d.name, Modifier.weight(1f), style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(money(d.amount), style = t.titleMedium, color = c.onSurfaceVariant); Icon(Icons.Pencil, null, Modifier.size(16.dp), tint = c.outline) } } } } }
        // debts, then savings, each by itself; ticked here as the bills are
        listOf(Due.DEBT to "الديون", Due.GOAL to "الادخار").forEach { (kind, title) ->
            val rows = b.plansOf(kind).map { p -> p to all.filter { it.kind == kind && it.plan == p.id && (it.monthly || it.late) } }.filter { (p, l) -> l.isNotEmpty() || p.monthly > 0 && p.target > b.reached(p) }
            if (rows.isNotEmpty()) item { Card(Modifier.fillMaxWidth().testTag("list_$kind"), pad = 8) { DuesTitle(title, all.filter { it.kind == kind })
                rows.forEach { (p, l) ->
                    l.sortedByDescending { it.late }.forEach { DueRow(it, b.shown(it), app, null) }
                    // nothing of it is held this month: it is still here, with the day it begins
                    if (l.isEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 60.dp, end = 8.dp).testTag("later_${p.name}"), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(p.name, style = t.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${if (kind == Due.GOAL) "أول ادخار" else "أول قسط"} ${Days.dayDate(mo.nextPay)}", style = t.bodySmall, color = c.onSurfaceVariant) }
                        Text(money(minOf(p.monthly, p.target - b.reached(p))), style = t.titleMedium, color = c.onSurfaceVariant); Spacer(Modifier.width(16.dp))
                    }
                    // paid beside the month's part: it is in the sum above, so it is said here
                    b.extras(mo, p).forEach { e -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 60.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text("زيادة على ${p.name}", Modifier.weight(1f), style = t.bodyMedium, color = c.onSurfaceVariant); Text(money(e.amount), style = t.titleSmall, color = c.onSurfaceVariant); Spacer(Modifier.width(16.dp)) } }
                }
            } }
        }
        item { Column { if (all.any { !it.paid && it.kind != Due.GOAL }) Unheard(); Note("اللي ما دفعته محجوز من راتبك عشان ما تصرفه بالغلط. والفواتير الشهرية تنزل لك مع كل راتب.", Icons.Info, 7) } }
    }
}

/** Goals and debts are the same road: from where he began to the whole amount. */
@Composable
fun PlansPage(b: Money, mo: Month, kind: Int, app: App, back: () -> Unit, say: Say, open: (MoneySheet) -> Unit) {
    val goal = kind == Due.GOAL; val l = b.plansOf(kind)
    Page(if (goal) "goals" else "debts", if (goal) "الادخار" else "الديون", when { l.isEmpty() -> if (goal) "ينحجز لكل هدف من راتبك" else "سجّل اللي عليك ونقسّطه من كل راتب"; goal -> "وفّرت ${money(l.sumOf { b.reached(it) })} ريال"; else -> "باقي عليك ${money(l.sumOf { (it.target - b.reached(it)).coerceAtLeast(0) })} ريال" }, back) {
        items(l, { it.id }) { p ->
            val got = b.reached(p); val rest = (p.target - got).coerceAtLeast(0); val due = b.duesOf(mo).firstOrNull { it.kind == kind && it.plan == p.id && it.monthly }; val late = b.duesOf(mo).firstOrNull { it.kind == kind && it.plan == p.id && it.late }; val lateLeft = b.lateOf(p, mo.id)
            Card(Modifier.fillMaxWidth().testTag("plan_${p.name}")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Image(painterResource(if (goal) jar(b.share(p)) else chain(b.share(p))), null, Modifier.size(84.dp).lifted(if (goal) jar(b.share(p)) else chain(b.share(p))))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { CardTitle(p.name, Modifier.weight(1f)); IconButton({ open(MoneySheet.EditPlan(p, kind)) }, Modifier.offset(x = 14.dp).testTag("edit_plan_${p.name}")) { Icon(Icons.Pencil, "عدّل ${p.name}", Modifier.size(19.dp), tint = c.onSurfaceVariant) } }
                        Text((if (goal) "وفّرت " else "سددت ") + "${money(got)} من ${money(p.target)}", Modifier.testTag("got_${p.name}"), style = t.bodyMedium, color = c.onSurfaceVariant); Bar(b.share(p))
                        Text(when { rest == 0L -> if (goal) "كمّلته" else "خلصت منه"; p.monthly <= 0 -> "باقي ${money(rest)}، وما حددت له مبلغ شهري"; else -> "كل شهر ${money(p.monthly)}، " + ((rest - lateLeft - (due?.takeIf { !it.paid }?.amount ?: 0)).coerceAtLeast(0) + p.monthly - 1).div(p.monthly).toInt().let { n -> if (due == null && n == 0) "وما بقي إلا حق الشهر اللي فات" else if (due == null) "أول قسط ${Days.dayDate(mo.nextPay)}، ويخلص في ${monthsCount(n)}" else if (n == 0) "ويكمل هالشهر" else "ويبقى ${monthsCount(n)} بعد هالشهر" } }, style = t.bodySmall, color = c.onSurfaceVariant)
                    }
                }
                if (late != null) Chip(if (late.paid) "سددت ${money(late.amount)} المتأخرة" else "سجّل سداد ${money(late.amount)} المتأخرة", late.paid, Modifier.padding(top = 10.dp).testTag("late_${p.name}")) { app.pay(late) }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (due != null) Chip(if (due.paid) (if (goal) "ادّخرت حق هالشهر" else "سددت قسط هالشهر") else (if (goal) "سجّل ادخار ${money(due.amount)}" else "سجّل سداد ${money(due.amount)}"), due.paid, Modifier.weight(1f, false).testTag("part_${p.name}")) { app.pay(due) }
                    if (rest - lateLeft > 0) Chip(if (goal) "أضف له" else "سدّد زيادة", false, Modifier.testTag("more_${p.name}"), Icons.Plus) { open(MoneySheet.More(p)) }
                }
                b.extras(mo, p).forEach { e -> Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("${if (goal) "أضفت له" else "سددت زيادة"} ${money(e.amount)}، ${Days.date(e.paidAt ?: mo.startedAt)}", Modifier.weight(1f), style = t.bodyMedium, color = c.onSurfaceVariant)
                    IconButton({ app.dropExtra(p, e); say("انشالت ${money(e.amount)}، ورجعت لـ«آمن للصرف»", "تراجع") { app.addToPlan(p, e) } }, Modifier.offset(x = 14.dp).testTag("drop_extra_${e.amount / 100}")) { Icon(Icons.Trash2, "شيل ${money(e.amount)}", Modifier.size(18.dp), tint = c.onSurfaceVariant) } } }
            }
        }
        if (l.isEmpty()) item { Card(Modifier.fillMaxWidth(), pad = 24) { (if (goal) R.drawable.jar_0 else R.drawable.chain_2).let { Image(painterResource(it), null, Modifier.size(120.dp).align(Alignment.CenterHorizontally).lifted(it)) }; Text(if (goal) "كل هدف له جرّة، تمتلي كل ما وفّرت له." else "كل دين له سلسلة، تنفك كل ما سددت منه.", Modifier.fillMaxWidth().padding(top = 8.dp), style = t.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center) } }
        item { QuietButton(if (goal) "أضف هدف" else "أضف دين", Modifier.fillMaxWidth().testTag("add_plan"), Icons.Plus) { open(MoneySheet.EditPlan(null, kind)) } }
    }
}

/** All categories, in his own order: hold the handle and carry one to its place. */
@Composable
fun SpendsPage(b: Money, mo: Month, m: Moment, dayStart: Int, app: App, back: () -> Unit, open: (MoneySheet) -> Unit) {
    val list = rememberLazyListState(); val feel = LocalHapticFeedback.current; val gap = with(LocalDensity.current) { GAP.toPx() }
    val mine = b.categories.filter { !it.example }; val ready = b.categories.filter { it.example }; var showReady by rememberSaveable { mutableStateOf(mine.isEmpty()) }
    val byId = mine.associateBy { it.id }; var order by remember(mine.map { it.id }) { mutableStateOf(mine.map { it.id }) }
    var held by remember { mutableStateOf<Long?>(null) }; var dy by remember { mutableFloatStateOf(0f) }; var opened by rememberSaveable { mutableLongStateOf(0) }
    fun carry(by: Float) {
        val id = held ?: return; dy += by; val i = order.indexOf(id); val seen = list.layoutInfo.visibleItemsInfo; val to = if (dy > 0) i + 1 else i - 1
        val other = order.getOrNull(to)?.let { o -> seen.firstOrNull { it.key == o } } ?: return
        if (kotlin.math.abs(dy) > other.size / 2f) { order = order.toMutableList().apply { add(to, removeAt(i)) }; dy += if (dy > 0) -(other.size + gap) else other.size + gap; feel.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
    fun move(id: Long, by: Int) { val i = order.indexOf(id); if (i + by in order.indices) { order = order.toMutableList().apply { add(i + by, removeAt(i)) }; app.orderCategories(order) } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("spends"), list, PaddingValues(EDGE, 0.dp, EDGE, 24.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
        item { PageTitle("المصاريف", "صرفت ${money(b.spent(mo))} ريال هالشهر", back) }
        items(order.mapNotNull { byId[it] }, { it.id }) { x ->
            val up = held == x.id; val items = b.items(x); val mine = b.spendsOf(mo).filter { it.category == x.id }; val isOpen = opened == x.id && items.isNotEmpty()
            Card((if (up) Modifier else Modifier.animateItem()).zIndex(if (up) 1f else 0f).graphicsLayer { if (up) { translationY = dy; scaleX = 1.02f; scaleY = 1.02f } }.fillMaxWidth().testTag("cat_${x.name}"), pad = 6) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp, 52.dp).pointerInput(x.id) { detectDragGestures({ held = x.id; dy = 0f; feel.performHapticFeedback(HapticFeedbackType.LongPress) }, { held = null; dy = 0f; app.orderCategories(order) }, { held = null; dy = 0f }) { ch, a -> ch.consume(); carry(a.y) } }
                        .semantics { contentDescription = "رتّب ${x.name}"; customActions = listOf(CustomAccessibilityAction("انقلها لفوق") { move(x.id, -1); true }, CustomAccessibilityAction("انقلها لتحت") { move(x.id, 1); true }) }.testTag("drag_${x.name}"), Alignment.Center) { Icon(Icons.GripVertical, null, Modifier.size(20.dp), tint = c.outline) }
                    Row(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { if (items.isEmpty()) open(MoneySheet.Put(x.id, 0)) else opened = if (isOpen) 0 else x.id }.padding(4.dp).testTag("open_${x.name}"), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Round(x.icon, x.color)
                        Column(Modifier.weight(1f)) { Text(x.name, style = t.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); val n = mine.count { it.amount > 0 }; Text(when { mine.sumOf { it.amount } < 0 -> "رجع لك أكثر من اللي صرفت"; n > 0 -> times(n) + if (items.isNotEmpty()) "، ${itemsCount(items.size)}" else ""; items.isNotEmpty() -> itemsCount(items.size); else -> "ما صرفت عليه" }, style = t.bodySmall, color = c.onSurfaceVariant) }
                        Text(money(mine.sumOf { it.amount }), style = t.titleMedium)
                    }
                    IconButton({ open(MoneySheet.Put(x.id, 0)) }, Modifier.testTag("plus_${x.name}")) { Icon(Icons.Plus, "سجّل على ${x.name}", Modifier.size(22.dp), tint = c.tertiary) }
                    IconButton({ open(MoneySheet.EditCategory(x)) }, Modifier.testTag("edit_${x.name}")) { Icon(Icons.Pencil, "عدّل ${x.name}", Modifier.size(18.dp), tint = c.onSurfaceVariant) }
                }
                if (isOpen) items.forEach { i ->
                    val s = mine.filter { it.item == i.id }; val sum = s.sumOf { it.amount }; val whole = mine.sumOf { it.amount }
                    Row(Modifier.fillMaxWidth().padding(start = 94.dp).heightIn(min = 54.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { open(MoneySheet.Put(x.id, i.id)) }.testTag("item_${i.name}"), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(i.name, style = t.bodyLarge); Text(if (sum < 0) "رجع لك أكثر من اللي صرفت" else if (s.none { it.amount > 0 }) "ما صرفت عليه" else times(s.count { it.amount > 0 }) + "، ${if (s.count { it.amount > 0 } > 1) "آخرها " else ""}${ago(s.maxOf { it.at }, m.today, dayStart)}" + if (whole > 0 && sum > 0) "، ${percent(sum, whole)}" else "", style = t.bodySmall, color = c.onSurfaceVariant) }
                        Text(money(sum), Modifier.padding(horizontal = 8.dp), style = t.titleSmall); Icon(Icons.Plus, null, Modifier.padding(end = 62.dp).size(20.dp), tint = c.tertiary)
                    }
                }
            }
        }
        if (ready.isNotEmpty()) item { Card(Modifier.fillMaxWidth(), pad = 8) {
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { showReady = !showReady }.padding(8.dp).heightIn(min = 44.dp).testTag("ready"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("تصنيفات جاهزة (${ready.size})", style = t.titleMedium); Text("أول ما تصرف على وحدة تطلع فوق مع تصنيفاتك", style = t.bodySmall, color = c.onSurfaceVariant) }; Icon(Icons.ChevronDown, null, Modifier.size(20.dp).graphicsLayer { rotationZ = if (showReady) 180f else 0f }, tint = c.tertiary)
            }
            if (showReady) ready.forEach { x -> Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { open(MoneySheet.Put(x.id, 0)) }.padding(8.dp, 6.dp).testTag("open_${x.name}"), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Round(x.icon, x.color); Text(x.name, style = t.titleSmall) }
                IconButton({ open(MoneySheet.EditCategory(x)) }, Modifier.testTag("edit_${x.name}")) { Icon(Icons.Pencil, "عدّل ${x.name}", Modifier.size(18.dp), tint = c.onSurfaceVariant) }
            } }
        } }
        // spent on, then deleted: still in the sum, so it is still said
        val lost = b.everyCategory.filter { it.hidden && b.spendsOf(mo).any { s -> s.category == it.id } }
        if (lost.isNotEmpty()) item { Card(Modifier.fillMaxWidth()) { Text("حذفتها، وصرفك عليها باقي محسوب", style = t.titleSmall, color = c.onSurfaceVariant); lost.forEach { x -> Row(verticalAlignment = Alignment.CenterVertically) { Text(x.name, Modifier.weight(1f), style = t.bodyLarge); Text(money(b.total(mo, x)), style = t.titleSmall); TextButton({ app.hideCategory(x, false) }, Modifier.offset(x = 12.dp).testTag("bring_${x.name}")) { Text("رجّعها", style = t.titleSmall, color = c.tertiary) } } } } }
        item { QuietButton("تصنيف جديد", Modifier.fillMaxWidth().testTag("add_category"), Icons.Plus) { open(MoneySheet.EditCategory(null)) } }
    }
}
fun ago(ms: Long, today: Long, dayStart: Int): String = when (val n = (today - Days.of(ms, dayStart)).toInt()) { in Int.MIN_VALUE..0 -> "اليوم"; 1 -> "أمس"; 2 -> "قبل يومين"; else -> "قبل ${days(n)}" }

@Composable
fun IncomesPage(b: Money, mo: Month, app: App, back: () -> Unit, say: Say, open: (MoneySheet) -> Unit) {
    val by = b.incomes.groupBy { it.source.trim().ifEmpty { "بدون مصدر" } }.entries.sortedByDescending { e -> e.value.maxOf { it.at } }
    Page("incomes", "الدخل", "${secret(b.income(mo))} ريال هالشهر", back) {
        item { Card(Modifier.fillMaxWidth()) { SettingRow(Icons.Banknote, "الراتب", if (mo.salary == 0L) "ما نزل للحين" else "نزل ${Days.date(mo.startedAt)}", secret(mo.salary), Modifier.testTag("edit_month")) { open(MoneySheet.EditMonth) } } }
        if (b.carried(mo) > 0) item { Card(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth().testTag("carried"), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(Icons.Wallet, null, Modifier.size(22.dp), tint = c.tertiary); Column(Modifier.weight(1f)) { Text("فائض راتب ${b.before(mo)?.let { Days.salaryMonth(it.nextPay) }.orEmpty()}", style = t.titleMedium); Text("انتقل معك من الشهر اللي قبله", style = t.bodySmall, color = c.onSurfaceVariant) }; Text(secret(b.carried(mo)), Modifier.testTag("carried_sum"), style = t.titleSmall, color = c.onSurfaceVariant); Spacer(Modifier.width(18.dp)) } } }
        item { QuietButton("مصدر دخل إضافي", Modifier.fillMaxWidth().testTag("add_income"), Icons.Plus) { open(MoneySheet.Extra) } }
        items(by, { it.key }) { (n, l) -> Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { val before = l.filter { it.month != mo.id }.sumOf { it.amount }; Text(n, style = t.titleMedium); Text("هالشهر" + if (before > 0) "، ومن قبل ${money(before)}" else "", style = t.bodySmall, color = c.onSurfaceVariant) }; Text(money(l.filter { it.month == mo.id }.sumOf { it.amount }), style = number, color = c.secondary); Spacer(Modifier.width(32.dp)) }
            l.sortedByDescending { it.at }.forEach { i -> Row(verticalAlignment = Alignment.CenterVertically) { Text(Days.date(i.at), Modifier.weight(1f), style = t.bodyMedium, color = c.onSurfaceVariant); Text(money(i.amount), style = t.titleSmall)
                if (i.month == mo.id) Box(Modifier.width(32.dp).height(48.dp), Alignment.Center) { IconButton({ app.dropIncome(i); say("انشالت ${money(i.amount)} من الدخل", "تراجع") { app.addIncome(i.amount, i.source) } }, Modifier.requiredSize(48.dp).offset(x = 7.dp).testTag("drop_income")) { Icon(Icons.Trash2, "شيل ${money(i.amount)}", Modifier.size(18.dp), tint = c.onSurfaceVariant) } } else Spacer(Modifier.width(32.dp)) } }
        } }
        if (by.isEmpty()) item { Text("أي دخل غير الراتب تضيفه من هنا، ويدخل في «آمن للصرف».", style = t.bodyLarge, color = c.onSurfaceVariant) }
    }
}

@Composable
fun MonthsPage(b: Money, back: () -> Unit) {
    val l = b.months.filter { it.closedAt != null }.reversed()
    Page("months", "الشهور اللي فاتت", if (l.isEmpty()) null else monthsCount(l.size), back) {
        if (l.isEmpty()) item { Text("أول ما ينزل راتبك الجاي وتسجّله، ينحفظ شهرك هذا هنا لحاله بكل تفاصيله.", style = t.bodyLarge, color = c.onSurfaceVariant) }
        items(l, { it.id }) { x -> Card(Modifier.fillMaxWidth().testTag("month")) {
            CardTitle("راتب ${Days.salaryMonth(x.nextPay)}"); Text("من ${Days.date(x.startedAt)} لين ${Days.date(x.closedAt!!)}", style = t.bodySmall, color = c.onSurfaceVariant); val rest = b.free(x)
            @Composable fun line(a: String, h: Long, strong: Boolean = false, own: Boolean = false) = Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { Text(a, Modifier.weight(1f), style = if (strong) t.titleSmall else t.bodyMedium, color = if (strong) c.onSurface else c.onSurfaceVariant); Text(if (own) secret(h) else money(h), style = t.titleSmall) }
            if (b.carried(x) > 0) line("فائض من قبل", b.carried(x), own = true); line("الدخل", b.earned(x), own = true); line("الفواتير", b.held(x, Due.BILL)); line("الادخار", b.held(x, Due.GOAL)); line("أقساط الديون", b.held(x, Due.DEBT)); line("المصاريف", b.spent(x)); line(if (rest >= 0) "الفائض" else "زاد صرفك", kotlin.math.abs(rest), true, true)
            val drains = b.drains(x); val all = drains.sumOf { it.amount }
            if (drains.isNotEmpty()) Text("توزيع المصاريف", Modifier.padding(top = 14.dp), style = t.titleSmall)
            drains.forEach { d -> Row(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("month_${d.name}"), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Round(d.category.icon, d.category.color, 32); Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { Row { Text(d.name, Modifier.weight(1f), style = t.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${money(d.amount)}، ${percent(d.amount, all)}", style = t.titleSmall) }; Bar(d.amount.toFloat() / all, color = moneyColor(d.category.color)) } } }
            drains.firstOrNull { !it.category.rare }?.let { Note("أكثر شي: ${it.name} ${money(it.amount)}" + (b.parts(x, it.category).firstOrNull()?.takeIf { p -> p.first != "بدون بند" }?.let { p -> "، وأكثرها ${p.first}" } ?: ""), Icons.Coins, it.category.color, Modifier.padding(top = 10.dp)) }
        } }
    }
}

/** All he ever paid, the newest first and under its day, and a place to ask when something was paid last. */
@Composable
fun LogPage(b: Money, now: Long, back: () -> Unit, open: (MoneySheet) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }; val l = remember(b, words) { b.log(words) }; val days = remember(l) { l.groupBy { Days.of(it.at, 0) }.entries.toList() }; val asked = words.isNotBlank()
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding().testTag("log"), contentPadding = PaddingValues(EDGE, 0.dp, EDGE, 24.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
        item { PageTitle("سجل المصاريف", "ومعها الفواتير والأقساط اللي دفعتها", back) }
        item { Field(words, { words = it.cut(40) }, "ابحث باسم المصروف أو تصنيفه", "log_find") }
        if (l.isEmpty()) item { Text(if (asked) "ما لقيت شي بهالاسم." else "ما سجّلت شي للحين.", Modifier.testTag("log_none"), style = t.bodyLarge, color = c.onSurfaceVariant) }
        else if (asked) item { Note("آخر مرة: ${Days.stampOf(l[0].at, now)}" + if (l.size > 1) ". المجموع ${money(l.sumOf { it.amount })} على ${times(l.size)}" else "", Icons.Clock, 1, Modifier.testTag("log_last")) }
        items(days, { it.key }) { (day, list) -> Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) { Text(when (Days.of(now, 0) - day) { 0L -> "اليوم، "; 1L -> "أمس، "; else -> "" } + Days.full(day, now), Modifier.weight(1f), style = t.titleSmall, color = c.secondary); val sum = list.sumOf { it.amount }; if (list.size > 1 && sum > 0) Text(money(sum), style = t.titleSmall, color = c.onSurfaceVariant) }
            list.forEach { p ->
                val cat = p.spend?.let { s -> b.everyCategory.firstOrNull { it.id == s.category } }
                SpendLine(p.name, listOfNotNull(p.place.takeIf { it != p.name }, Days.clock(com.imjeex.masar.logic.Clock.minuteOfDay(p.at))).joinToString("، "), p.amount, Modifier.testTag("log_${p.spend?.id ?: p.due?.id}"), { if (p.due != null) Round("card", 3) else Round(cat?.icon ?: "package", cat?.color ?: 7) }) { p.spend?.let { open(MoneySheet.Mend(it)) } ?: p.due?.let { open(MoneySheet.PaidOn(it)) } }
            }
        } }
    }
}

/** The months he wants as Excel files, each one a file of its own. They stay kept in the app whether he takes them out or not. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportSheet(b: Money, app: App, close: () -> Unit, say: Say) = Sheet(close, "export_sheet", "صدّر لإكسل", guard = false) {
    val l = b.months.reversed(); val on = remember { mutableStateListOf<Long>() }; var going by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Text("شهورك محفوظة في التطبيق. اختر اللي تحتاجه، وكل شهر ينزل بملف لحاله.", style = t.bodyMedium, color = c.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (l.size > 1) Chip("كلها", on.size == l.size, Modifier.testTag("export_all")) { val all = on.size == l.size; on.clear(); if (!all) on.addAll(l.map { it.id }) }
        l.forEach { x -> Chip(monthName(x) + if (x.closedAt == null) "، مفتوح" else "", x.id in on, Modifier.testTag("export_${x.id}")) { if (!on.remove(x.id)) on.add(x.id) } }
    }
    MainButton(if (on.isEmpty()) "اختر شهر" else "صدّر ${monthsCount(on.size)}", Modifier.fillMaxWidth().testTag("export_go"), Icons.FileSpreadsheet, enabled = on.isNotEmpty() && !going) {
        going = true
        scope.launch { val n = on.size; val ok = app.exportMonths(on.toList()); going = false; if (ok) close(); say(if (ok) (if (n == 1) "انحفظ الملف" else "انحفظت الملفات") + " في التنزيلات، مجلد «مسار»" else "ما قدرت أحفظ الملفات. جرّب مرة ثانية", null) {} }
    }
}
