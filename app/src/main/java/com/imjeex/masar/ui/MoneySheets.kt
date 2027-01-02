package com.imjeex.masar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.imjeex.masar.*
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import java.time.LocalDate
import kotlin.math.abs

/** An amount in riyals; halalas after a point if he wants them. */
@Composable
fun MoneyField(value: String, onChange: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier, big: Boolean = false) =
    OutlinedTextField(value, LocalDraft.current.let { d -> { s: String -> val a = amountText(s); if (a != value) d?.touched = true; onChange(a) } }, modifier.fillMaxWidth().testTag(tag), label = { Text(label, style = LocalTextStyle.current) }, suffix = { Text("ريال", style = t.bodyMedium, color = c.onSurfaceVariant) }, singleLine = true,
        textStyle = if (big) number else t.bodyLarge, shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.tertiary, focusedLabelColor = c.tertiary, cursorColor = c.tertiary, unfocusedBorderColor = c.outline))

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, tag: String, modifier: Modifier = Modifier) =
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().testTag(tag), label = { Text(label, style = LocalTextStyle.current) }, singleLine = true, textStyle = t.bodyLarge, shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.tertiary, focusedLabelColor = c.tertiary, cursorColor = c.tertiary, unfocusedBorderColor = c.outline))

/** From which salary it is held. Near the end of the month most of it is paid already, so the next one is offered. */
@Composable
private fun Since(now: Boolean, onPick: (Boolean) -> Unit) { Text("بداية الحجز", style = t.titleSmall, color = c.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("راتبي الحالي", now, Modifier.testTag("since_now")) { onPick(true) }; Chip("الراتب الجاي", !now, Modifier.testTag("since_next")) { onPick(false) } } }
private fun early(mo: Month, m: Moment) = mo.nextPay - Days.of(m.now, 0) >= 15

/** The one question before a salary is counted: one press to say it came, and this one to be sure. It says all that is about to change. */
@Composable
fun SalaryCame(all: All, mo: Month, m: Moment, onDismiss: () -> Unit, onYes: (salary: Long, next: Long) -> Unit) {
    val b = all.money; val p = all.prefs; val calendar = Days.of(m.now, 0); val salary = if (p.salary > 0) p.salary * 100L else mo.salary; val next = Money.nextPay(calendar, p.payday)
    val said = buildList {
        add((if (LocalCovered.current) "" else "راتبك ${money(salary)} ريال. ") + "يبدأ الحساب من الحين إلى ${Days.dayDate(next)}.")
        if (p.trial || mo.salary == 0L) {
            val gone = b.tried(mo, calendar, p.dayStart).size; val came = b.incomesOf(mo).any { Days.of(it.at, p.dayStart) < minOf(mo.nextPay, calendar) }
            if (gone > 0) add("تنمسح المصاريف المسجلة قبله: ${spendsCount(gone)}."); if (came) add("ينمسح الدخل الإضافي المسجل قبله.")
        } else {
            val open = b.duesOf(mo).filter { !it.paid }
            open.filter { it.kind != Due.GOAL }.takeIf { it.isNotEmpty() }?.let { l -> add("بدون علامة دفع، وتنتقل للشهر الجديد: ${l.joinToString("، ") { b.shown(it) }}.") }
            open.filter { it.kind == Due.GOAL }.takeIf { it.isNotEmpty() }?.let { l -> add("ما ادخرت لـ: ${l.joinToString("، ") { it.name }}، ومبلغها يرجع مع الفائض.") }
            b.inHand(mo).takeIf { it > 0 }?.let { add("باقي معك ${secret(it)} ريال، تنضاف كفائض من راتب ${Days.salaryMonth(mo.nextPay)}.") }
        }
    }
    Ask("تأكيد نزول الراتب", said.joinToString("\n\n"), "تأكيد", onDismiss, loses = false) { onYes(salary, next) }
}

/** Everything about the salary in one place: how much, on which day, and the most he wants to spend of it. */
@Composable
fun SalarySheet(all: All, mo: Month, m: Moment, app: App, onUndo: () -> Unit, close: () -> Unit) = Sheet(close, "month_sheet", "الراتب") {
    val p = all.prefs; val running = mo.salary > 0; val began = Days.of(mo.startedAt, 0)
    var salary by rememberSaveable { mutableStateOf(if (running) plain(mo.salary) else if (p.salary > 0) "${p.salary}" else "") }; var day by rememberSaveable { mutableIntStateOf(p.payday) }; var limit by rememberSaveable { mutableStateOf(if (p.budget > 0) "${p.budget}" else "") }
    MoneyField(salary, { salary = it }, "الراتب كامل", "salary_edit", big = true); Stepper("يوم نزول الراتب", day, "يوم $day", 1..31, 1, "payday") { day = it }
    MoneyField(limit, { limit = it }, "حد المصاريف بالشهر (اختياري)", "budget"); Text("إذا كتبته، ينحسب حد اليوم منه بدل الراتب كامل.", style = t.bodySmall, color = c.onSurfaceVariant)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("month_save"), enabled = amount(salary) > 0) { app.saveSalary(amount(salary), day, amount(limit) / 100); close() }
    // for a salary entered by mistake; later there is too much in it to throw away
    if (running && all.money.months.size > 1 && Days.of(m.now, 0) - began < 7) Remove("تراجع عن هالشهر", "month_undo", "التراجع عن هالشهر", "ينحذف كل اللي سجلته من ${Days.date(mo.startedAt)}: الراتب والمصاريف والفواتير الجديدة. ويرجع شهرك اللي قبله مفتوح مثل ما كان.") { app.undoMonth(); onUndo() }
}

/** Where money beside the salary comes from, in his own words. */
@Composable
private fun Source(value: String, tag: String, onChange: (String) -> Unit) = Field(value, { onChange(it.cut(30)) }, "المصدر (اختياري)", tag)

@Composable
fun ExtraSheet(app: App, close: () -> Unit, say: Say) = Sheet(close, "extra_sheet", "مصدر دخل إضافي") {
    var sum by rememberSaveable { mutableStateOf("") }; var from by rememberSaveable { mutableStateOf("") }; var saved by remember { mutableStateOf(false) }
    MoneyField(sum, { sum = it }, "المبلغ", "income_amount", big = true); Source(from, "income_from") { from = it }
    MainButton("أضفه", Modifier.fillMaxWidth().testTag("income_save"), enabled = amount(sum) > 0) { if (!saved) { saved = true; app.addIncome(amount(sum), from.trim()); say("انضاف ${money(amount(sum))} للدخل", null) {}; close() } }
}

@Composable
private fun Remove(text: String, tag: String, title: String, why: String, yes: String = "احذف", onYes: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    TextButton({ ask = true }, Modifier.fillMaxWidth().testTag(tag)) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text(text, style = t.labelLarge, color = c.error) }
    if (ask) Ask(title, why, yes, { ask = false }) { onYes() }
}

@Composable
fun BillSheet(d: Due?, mo: Month, m: Moment, app: App, close: () -> Unit) = Sheet(close, "bill_sheet", if (d == null) "فاتورة جديدة" else "عدّل الفاتورة") {
    var name by rememberSaveable { mutableStateOf(d?.name.orEmpty()) }; var sum by rememberSaveable { mutableStateOf(d?.let { plain(it.amount) }.orEmpty()) }; var monthly by rememberSaveable { mutableStateOf(d?.monthly ?: true) }; var now by rememberSaveable { mutableStateOf(if (d == null) mo.salary == 0L || early(mo, m) else d.month > 0) }; var saved by remember { mutableStateOf(false) }
    val ask = askNotices()
    Field(name, { name = it.cut(40) }, "اسم الفاتورة (إيجار، زين، تمارا)", "bill_name"); MoneyField(sum, { sum = it }, "المبلغ", "bill_amount")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("كل شهر", monthly, Modifier.testTag("bill_monthly")) { monthly = true }; Chip("مرة وحدة", !monthly, Modifier.testTag("bill_once")) { monthly = false } }
    if (d?.paid != true && mo.salary > 0) Since(now) { now = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("bill_save"), enabled = name.isNotBlank() && amount(sum) > 0) { if (!saved) { saved = true; app.saveBill(d, name.trim(), amount(sum), monthly, now); ask(); close() } }
    if (d != null && d.paid && d.monthly) Remove("وقّفها من الشهر الجاي", "bill_stop", "إيقاف «${d.name}»", "ما تنزل لك الشهر الجاي، واللي دفعته هالشهر يبقى محسوب.", "وقّفها") { app.stopBill(d); close() }
    if (d != null) Remove("احذف الفاتورة", "bill_remove", "حذف «${d.name}»", if (d.month < 0) "ما تنزل لك مع راتبك الجاي." else if (d.paid) "تنشال هي ودفعتها كأنها ما انسجلت، ويرجع ${money(d.amount)} لـ«آمن للصرف» و«الموجود الحين». لو دفعتها فعلاً، وقّفها بدل ما تحذفها." else "يرجع ${money(d.amount)} لـ«آمن للصرف» وحد يومك، وما تنزل لك الشهر الجاي.") { app.dropDue(d); close() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanSheet(b: Money, p: Plan?, kind: Int, mo: Month, m: Moment, app: App, close: () -> Unit) {
    val goal = kind == Due.GOAL; val mine = p?.let { x -> b.duesOf(mo).firstOrNull { it.kind == kind && it.plan == x.id && it.monthly } }; var since by rememberSaveable { mutableStateOf(if (p == null || p.monthly <= 0) mo.salary == 0L || early(mo, m) else mine != null) }
    Sheet(close, "plan_sheet", if (p == null) (if (goal) "هدف جديد" else "دين جديد") else (if (goal) "عدّل الهدف" else "عدّل الدين")) {
        var name by rememberSaveable { mutableStateOf(p?.name.orEmpty()) }; var target by rememberSaveable { mutableStateOf(p?.let { plain(it.target) }.orEmpty()) }; var start by rememberSaveable { mutableStateOf(p?.start?.takeIf { it > 0 }?.let(::plain).orEmpty()) }; var monthly by rememberSaveable { mutableStateOf(p?.monthly?.takeIf { it > 0 }?.let(::plain).orEmpty()) }; var saved by remember { mutableStateOf(false) }; val ask = askNotices()
        Field(name, { name = it.cut(40) }, if (goal) "اسم الهدف، مثل: لابتوب، سفرة، طوارئ" else "اسم الدين، مثل: قرض السيارة", "plan_name")
        MoneyField(target, { target = it }, if (goal) "المبلغ المطلوب" else "مبلغ الدين كامل (مع الأرباح)", "plan_target"); MoneyField(monthly, { monthly = it }, if (goal) "المحجوز له من كل راتب" else "القسط الشهري", "plan_monthly")
        // what was paid before: as an amount, as a number of months, or counted from when it began
        var way by rememberSaveable { mutableIntStateOf(0) }; var months by rememberSaveable { mutableStateOf("") }; var from by rememberSaveable { mutableStateOf("") }; var year by rememberSaveable { mutableStateOf("") }
        val today = LocalDate.ofEpochDay(Days.of(m.now, 0))
        val counted: Int? = when (way) { 1 -> months.toIntOrNull(); 2 -> Money.monthsSince(from.toIntOrNull(), year.toIntOrNull(), today); else -> null }
        val before = if (goal || way == 0) amount(start) else counted?.let { minOf(it * amount(monthly), amount(target)) } ?: 0
        val draft = LocalDraft.current
        fun digits(s: String, n: Int) = s.mapNotNull { Character.digit(it, 10).takeIf { d -> d >= 0 }?.toString() }.joinToString("").take(n)
        if (goal) MoneyField(start, { start = it }, "اللي وفرته من قبل (اختياري)", "plan_start")
        else {
            Text("المسدد من قبل (اختياري)", style = t.titleSmall, color = c.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("بالمبلغ", "بعدد الشهور", "من تاريخ البداية").forEachIndexed { i, s -> Chip(s, way == i, Modifier.testTag("paid_way_$i")) { if (i == 0 && way != 0 && counted != null) start = plain(before); way = i } } }
            when (way) {
                0 -> MoneyField(start, { start = it }, "المبلغ المسدد", "plan_start")
                1 -> NumberField(months, { v -> digits(v, 3).let { if (it != months) draft?.touched = true; months = it } }, "عدد الشهور المسددة", "plan_months")
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(from, { v -> digits(v, 2).let { if (it != from) draft?.touched = true; from = it } }, "بدأ في شهر (1-12)", "plan_from_month", Modifier.weight(1f))
                    NumberField(year, { v -> digits(v, 4).let { if (it != year) draft?.touched = true; year = it } }, "سنة (مثل ${today.year})", "plan_from_year", Modifier.weight(1f))
                }
            }
            val paid = before + (p?.let { b.reached(it) - it.start } ?: 0); val rest = (amount(target) - paid).coerceAtLeast(0); val each = amount(monthly)
            if (amount(target) > 0 && each > 0 && (before > 0 || way > 0 && counted != null)) {
                val left = ((rest + each - 1) / each).toInt(); val first = LocalDate.ofEpochDay(mo.nextPay).minusMonths(if (since) 1 else 0)
                Note("سددت ${money(paid)}، وباقي ${money(rest)}" + if (left > 0) "، وينتهي في ${Days.month(first.plusMonths(left - 1L).toEpochDay())} ${first.plusMonths(left - 1L).year}" else "", Icons.Info, 2, Modifier.testTag("plan_preview"))
                if (way > 0) Text("لو الرقم ما يطابق، اختر «بالمبلغ» وعدّله.", style = t.bodySmall, color = c.onSurfaceVariant)
            }
        }
        if (mine?.paid != true && mo.salary > 0 && amount(monthly) > 0) Since(since) { since = it }
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("plan_save"), enabled = name.isNotBlank() && amount(target) > 0) { if (!saved) { saved = true; app.savePlan(p, kind, name.trim(), amount(target), before, amount(monthly), since); if (!goal) ask(); close() } }
        if (p != null) Remove(if (goal) "احذف الهدف" else "احذف الدين", "plan_remove", "حذف «${p.name}»", b.duesOf(mo).filter { it.kind == kind && it.plan == p.id }.let { l -> val paid = l.filter { it.paid }.sumOf { it.amount }; val held = l.sumOf { it.amount }
            (if (held > 0) "يرجع ${money(held)} لـ«آمن للصرف» وحد يومك" + (if (paid > 0) "، وتنشال دفعات هالشهر (${money(paid)}) كأنها ما انسجلت" else "") + "." else "ما عليه شي محجوز هالشهر.") + if (b.reached(p) - p.start > paid) " واللي ${if (goal) "وفّرته" else "سددته"} بشهور فاتت يبقى محسوب فيها." else "" }) { app.dropPlan(p); close() }
    }
}

@Composable
fun MoreSheet(b: Money, p: Plan, mo: Month, app: App, close: () -> Unit, say: Say) = Sheet(close, "more_sheet", if (p.kind == Due.GOAL) "أضف لـ«${p.name}»" else "سدّد زيادة من «${p.name}»") {
    var sum by rememberSaveable { mutableStateOf("") }; var saved by remember { mutableStateOf(false) }
    val late = b.lateOf(p, mo.id); val rest = (p.target - b.reached(p) - late).coerceAtLeast(0); val a = amount(sum); val over = a > rest
    Text(if (over) "باقي ${money(rest)} بس" + if (late > 0) "، غير ${money(late)} من الشهر اللي فات" else ". اكتبها أو أقل." else "ينقص من «آمن للصرف» وينضاف له.", Modifier.testTag("more_says"), style = t.bodyMedium, color = if (over) c.error else c.onSurfaceVariant); MoneyField(sum, { sum = it }, "المبلغ", "more_amount", big = true)
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("more_save"), enabled = a > 0 && !over) { if (!saved) { saved = true; val e = Due(Ids.next(), mo.id, p.kind, p.id, p.name, a, false, Clock.now()); app.addToPlan(p, e); say("انضاف ${money(a)} لـ«${p.name}»", "تراجع") { app.dropExtra(p, e) }; close() } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorySheet(b: Money, x: Category?, app: App, close: () -> Unit, say: Say) = Sheet(close, "category_sheet", if (x == null) "تصنيف جديد" else "عدّل التصنيف") {
    var name by rememberSaveable { mutableStateOf(x?.name.orEmpty()) }; var icon by rememberSaveable { mutableStateOf(x?.icon ?: "store") }; var color by rememberSaveable { mutableIntStateOf(x?.color ?: (moneyColors.indices.firstOrNull { i -> b.categories.none { it.color == i } } ?: 0)) }; var saved by remember { mutableStateOf(false) }; val draft = LocalDraft.current
    val items = remember { mutableStateListOf<Item>().apply { x?.let { addAll(b.items(it)) } } }; val gone = remember { mutableStateListOf<Item>() }; var new by rememberSaveable { mutableStateOf("") }
    fun add() { val n = new.trim(); if (n.isNotEmpty() && items.none { it.name == n }) items.add(Item(Ids.next(), x?.id ?: 0, n)); new = "" }
    Field(name, { name = it.cut(30) }, "اسم التصنيف", "category_name")
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, maxItemsInEachRow = 7) { moneyColors.indices.forEach { i -> Box(Modifier.size(40.dp).clip(CircleShape).selectable(i == color, role = Role.RadioButton, onClick = draft.touching { color = i }).semantics { contentDescription = "لون ${i + 1}" }, Alignment.Center) { Box(Modifier.size(if (i == color) 36.dp else 28.dp).clip(CircleShape).background(moneyColor(i)).then(if (i == color) Modifier.border(3.dp, c.onSurface, CircleShape) else Modifier)) } } }
    if (x?.rare == true) Text("هذا للأشياء النادرة. ينحسب من فلوسك، وما يدخل في توقع آخر الشهر.", style = t.bodyMedium, color = c.onSurfaceVariant)
    else FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), maxItemsInEachRow = 6) {
        moneyIcons.forEachIndexed { i, (k, v) -> Box(Modifier.size(48.dp).clip(CircleShape).background(if (icon == k) c.primary else c.surfaceContainerHigh).selectable(icon == k, role = Role.RadioButton, onClick = draft.touching { icon = k }).semantics { contentDescription = "رمز ${i + 1}" }, Alignment.Center) { Icon(v, null, Modifier.size(22.dp), tint = if (icon == k) c.onPrimary else c.onSurface) } }
        repeat((6 - moneyIcons.size % 6) % 6) { Spacer(Modifier.size(48.dp)) }
    }
    Text("بنوده (اختياري)", style = t.titleSmall, color = c.onSurfaceVariant)
    items.forEachIndexed { n, i -> Row(verticalAlignment = Alignment.CenterVertically) { Field(i.name, { items[n] = i.copy(name = it.cut(30)) }, "البند", "item_name_$n", Modifier.weight(1f)); IconButton(draft.touching { items.removeAt(n); gone.add(i.copy(hidden = true)) }) { Icon(Icons.Trash2, "شيل ${i.name}", Modifier.size(19.dp), tint = c.onSurfaceVariant) } } }
    Row(verticalAlignment = Alignment.CenterVertically) { Field(new, { new = it.cut(30) }, "بند جديد، مثل: بنزين", "item_new", Modifier.weight(1f)); IconButton({ add() }, Modifier.testTag("item_add"), enabled = new.isNotBlank()) { Icon(Icons.Plus, "أضف البند", Modifier.size(22.dp), tint = if (new.isNotBlank()) c.tertiary else c.outline) } }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("category_save"), enabled = name.isNotBlank()) { if (!saved) { saved = true; add(); val old = x?.let { b.items(it).map { o -> o.id } }.orEmpty(); app.saveCategory(x, name.trim(), icon, color, items.filter { it.name.isNotBlank() }.map { it.copy(name = it.name.trim()) } + gone.filter { it.id in old }); close() } }
    if (x != null) TextButton({ close(); app.hideCategory(x, true); say("انحذف تصنيف «${x.name}»، ومصاريفه باقية محسوبة", "تراجع") { app.hideCategory(x, false) } }, Modifier.fillMaxWidth().testTag("category_remove")) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text("احذف التصنيف", style = t.labelLarge, color = c.error) }
}

/** Puts a spend on one place, or money that came back from it, and keeps every one of the month open to mending. */
@Composable
fun PutSheet(b: Money, mo: Month, at: MoneySheet.Put, app: App, m: Moment, close: () -> Unit, say: Say) {
    val cat = b.everyCategory.firstOrNull { it.id == at.category } ?: return; val name = b.nameOf(at.category, at.item); val here = b.spendsOf(mo).filter { it.category == at.category && (at.item == 0L || it.item == at.item) }.sortedByDescending { it.at }
    var back by rememberSaveable { mutableStateOf(false) }; var sum by rememberSaveable { mutableStateOf("") }; var note by rememberSaveable { mutableStateOf("") }; var editing by remember { mutableStateOf<Spend?>(null) }; var saved by remember { mutableStateOf(false) }
    val a = amount(sum); val all = here.sumOf { it.amount }; val free = b.free(mo); val tooMuch = back && a > all
    val none = mo.salary == 0L || LocalCovered.current; fun left(h: Long) = if (none) "" else "، ويبقى لك ${money(h)}"     // before the salary there is nothing to be left of
    Sheet(close, "put_sheet", if (at.item == 0L) name else "$name (${cat.name})") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("صرفت", !back, Modifier.testTag("put_out")) { back = false }; Chip("رجع لي مبلغ", back, Modifier.testTag("put_back")) { back = true } }
        MoneyField(sum, { sum = it }, if (back) "المبلغ اللي رجع" else "المبلغ", "put_amount", big = true); NoteField(note, { note = it.cut(40) }, if (back) "اللي رجّعته (اختياري)" else "ملاحظة (اختياري)", "put_note", remember(b) { b.copy(spends = b.spends.filter { it.category == at.category }, everyItem = emptyList(), everyCategory = emptyList()).names })
        if (a > 0) Text(when { tooMuch -> "صرفت على $name هالشهر ${money(all.coerceAtLeast(0))} بس. لو اللي رجّعته من شهر فات، عادي سجّله."; back -> "مجموع $name يصير ${money(all - a)}" + left(free + a); else -> "مجموع $name يصير ${money(all + a)}" + left(free - a) }, Modifier.testTag("put_says"), style = t.bodyMedium, color = if (!back && !none && free - a < 0) c.error else c.onSurfaceVariant)
        MainButton(if (back) "سجّل الاسترجاع" else "سجّلها", Modifier.fillMaxWidth().testTag("put_save"), enabled = a > 0) {
            if (!saved) { saved = true; val l = listOf(Spend(Ids.next(), mo.id, at.category, at.item, if (back) -a else a, Clock.now(), note.trim())); app.spend(l); say(if (back) "رجع لك ${money(a)} من $name" else "انسجلت ${money(a)} على $name", "تراجع") { app.dropSpends(l) }; close() }
        }
        if (here.isNotEmpty()) {
            Text("سجل $name هالشهر", style = t.titleSmall, color = c.onSurfaceVariant)
            here.take(60).forEach { s -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHigh).padding(start = 14.dp).heightIn(min = 56.dp).testTag("spend_${abs(s.amount) / 100}"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text((if (s.amount < 0) "\u200E+" else "") + money(abs(s.amount)), style = t.titleSmall, color = if (s.amount < 0) c.tertiary else c.onSurface); Text(listOfNotNull("استرجاع".takeIf { s.amount < 0 }, s.note.ifBlank { null }, b.nameOf(0, s.item).ifBlank { null }?.takeIf { at.item == 0L }, Days.stampOf(s.at, m.now)).joinToString("، "), style = t.bodySmall, color = c.onSurfaceVariant) }
                IconButton({ editing = s }, Modifier.testTag("mend_${abs(s.amount) / 100}")) { Icon(Icons.Pencil, "عدّل ${money(abs(s.amount))}", Modifier.size(18.dp), tint = c.onSurfaceVariant) }
            } }
        }
    }
    editing?.let { s -> MendSheet(b, s, m.now, app) { editing = null } }
}

@Composable
fun MendSheet(b: Money, s: Spend, now: Long, app: App, close: () -> Unit) = Sheet(close, "mend_sheet", "عدّل ${money(abs(s.amount))} ريال") {
    var sum by rememberSaveable { mutableStateOf(plain(abs(s.amount))) }; var note by rememberSaveable { mutableStateOf(s.note) }; var place by remember { mutableStateOf(s.category to s.item) }
    MoneyField(sum, { sum = it }, "المبلغ", "mend_amount", big = true); NoteField(note, { note = it.cut(40) }, "ملاحظة (اختياري)", "mend_note", b.names)
    var at by rememberSaveable { mutableLongStateOf(s.at) }; WhenRows(at, now, "mend") { at = it }
    // another month's salary pays for it then: he is told what that does
    val new = b.moved(s, at); val to = b.months.firstOrNull { it.id == new.month }; if (new.month != s.month && to != null) { val mo = b.month; val was = mo?.let(b::free) ?: 0; val free = mo?.let { b.copy(spends = b.spends.map { x -> if (x.id == s.id) new else x }).free(it) } ?: 0
        Note("ينحسب على راتب ${Days.salaryMonth(to.nextPay)}، لأنه قبل راتبك الحالي.".takeIf { mo?.id == s.month } ?: "ينحسب على راتب ${Days.salaryMonth(to.nextPay)}.", Icons.Info, 4, Modifier.testTag("mend_month")); if (free != was) Text("«آمن للصرف» يصير ${secret(free.coerceAtLeast(0))} بدل ${secret(was.coerceAtLeast(0))}.", Modifier.testTag("mend_free"), style = t.bodyMedium, color = c.onSurfaceVariant) }
    Text("التصنيف", style = t.titleSmall, color = c.onSurfaceVariant); Places(b, place) { place = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("mend_save"), enabled = amount(sum) > 0 && at <= now) { app.spend(listOf(new.copy(amount = if (s.amount < 0) -amount(sum) else amount(sum), note = note.trim(), category = place.first, item = place.second))); close() }
    Remove("احذفها", "mend_remove", "حذف ${money(abs(s.amount))}", if (s.amount < 0) "ينشال الاسترجاع كأنه ما صار." else "يرجع المبلغ لـ«آمن للصرف» كأنه ما انصرف.") { app.dropSpends(listOf(s)); close() }
}

/** The day a bill or an instalment was really paid. */
@Composable
fun PaidSheet(b: Money, d: Due, now: Long, app: App, close: () -> Unit) = Sheet(close, "paid_sheet", "${Money.bare(d.name)}، ${money(d.amount)} ريال") {
    var at by rememberSaveable { mutableLongStateOf(d.paidAt ?: now) }; Text("متى دفعتها؟ اسمها ومبلغها يتعدلون من صفحتها في الميزانية.", style = t.bodyMedium, color = c.onSurfaceVariant)
    WhenRows(at, now, "paid") { at = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("paid_save"), enabled = at <= now) { if (at != d.paidAt) app.paidAt(d, at); close() }
}
