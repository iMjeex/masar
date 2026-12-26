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
private fun Since(now: Boolean, onPick: (Boolean) -> Unit) { Text("من أي راتب ينحجز؟", style = t.titleSmall, color = c.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("راتبي الحالي", now, Modifier.testTag("since_now")) { onPick(true) }; Chip("الراتب الجاي", !now, Modifier.testTag("since_next")) { onPick(false) } } }
private fun early(mo: Month, m: Moment) = mo.nextPay - Days.of(m.now, 0) >= 15

/** The next salary, one of two days: the coming one, or the one after it. */
@Composable
private fun PayDays(from: Long, today: Long, payday: Int, now: Long, onPick: (Long) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("متى راتبك الجاي؟", style = t.titleSmall, color = c.onSurfaceVariant)
    Money.paydays(from, payday).forEachIndexed { i, d -> Chip(Days.dayDate(d) + if (d > today) "، بعد ${days((d - today).toInt())}" else "", d == now, Modifier.fillMaxWidth().testTag("pay_$i")) { onPick(d) } }
}

@Composable
fun SalaryForm(all: All, m: Moment, app: App, onDone: () -> Unit) {
    val calendar = Days.of(m.now, 0); val first = all.money.months.isEmpty(); val open = all.money.month; val trying = all.prefs.trial && open != null
    // the salary that is entered before its day is that day's: the next one is a month after it
    val early = open != null && !trying && calendar < open.nextPay
    val from = if (early) open!!.nextPay + 14 else calendar
    val two = Money.paydays(from, all.prefs.payday)
    var trial by rememberSaveable { mutableStateOf(false) }; var ask by remember { mutableStateOf(false) }
    var next by rememberSaveable { mutableLongStateOf(if (first || two[0] - calendar >= 15) two[0] else two[1]) }
    // beginning late in the month, the salary is mostly gone: what counts is what is left of it
    val rest = first && next - calendar < 15; var salary by rememberSaveable { mutableStateOf(if (all.prefs.salary > 0 && !rest) "${all.prefs.salary}" else "") }
    val sums = rememberSaveable(saver = texts) { mutableStateListOf() }; val names = rememberSaveable(saver = texts) { mutableStateListOf() }; var saved by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
        MoneyField(salary, { salary = it }, if (rest) "كم باقي معك الحين؟" else "كم نزل راتبك؟", "salary_amount", big = true)
        if (first) Text(if (rest) (if (all.prefs.salary > 0) "راتبك ${money(all.prefs.salary * 100)} محفوظ. " else "") + "وقته قرّب، فنبدأ باللي بقي معك. ولما ينزل سجّله من «نزل الراتب»." else "لو صرفت منه، اكتب اللي باقي معك الحين.", style = t.bodyMedium, color = c.onSurfaceVariant)
        // only the first time asks when: afterwards the next payday follows from his day, and «راتب هالشهر» changes it if it moved
        if (first) PayDays(from, calendar, all.prefs.payday, next) { next = it }
        else Text("راتبك الجاي ${Days.dayDate(next)}، بعد ${days((next - calendar).toInt())}", Modifier.testTag("next_pay"), style = t.bodyMedium, color = c.onSurfaceVariant)
        if (first) {
            Text("من متى نحسب؟", style = t.titleSmall, color = c.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("احسب من الحين", !trial, Modifier.testTag("real_now")) { trial = false }; Chip("أجرّب لين ينزل راتبي", trial, Modifier.testTag("trial_on")) { trial = true } }
            if (trial) Text("اللي تسجله من مصاريف قبل ${Days.dayDate(next)} ينمسح لما تسجّل راتبك، وفواتيرك وديونك وأهدافك تبقى. تصير مرة وحدة بس.", style = t.bodyMedium, color = c.onSurfaceVariant)
        }
        sums.indices.forEach { i -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(sums[i], { sums[i] = it }, "دخل إضافي، كم؟", "extra_$i", Modifier.weight(1f))
            IconButton({ sums.removeAt(i); names.removeAt(i) }) { Icon(Icons.X, "شيل هالمبلغ", Modifier.size(18.dp), tint = c.onSurfaceVariant) }
        }; Source(names[i], "extra_name_$i") { names[i] = it } }
        QuietButton("مصدر دخل إضافي", Modifier.fillMaxWidth().testTag("extra_add"), Icons.Plus) { sums.add(""); names.add("") }
        if (sums.any { amount(it) > 0 }) Text("المجموع ${money(amount(salary) + sums.sumOf { amount(it) })} ريال", Modifier.testTag("month_sum"), style = t.titleMedium)
        fun begin() { if (!saved) { saved = true; val extra = sums.indices.map { amount(sums[it]) to names[it].trim() }.filter { it.first > 0 }; if (trying) app.beginReal(amount(salary), extra, next) else app.startMonth(amount(salary), extra, next, first && trial); onDone() } }
        MainButton("ابدأ الشهر", Modifier.fillMaxWidth().testTag("month_start"), enabled = amount(salary) > 0) { if (open != null) ask = true else begin() }
        if (ask && open != null) {
            if (trying) { val n = all.money.tried(open, calendar, all.prefs.dayStart).size; Ask("تبدأ الحساب الحقيقي؟", (if (n == 0) "ما فيه مصاريف تجربة تنمسح." else "ينمسح اللي جربته: ${spendsCount(n)}.") + " وفواتيرك وديونك وأهدافك تبقى.", "ابدأ", { ask = false }, loses = n > 0) { begin() } }
            // one press too many would close his month: nothing is counted until he says so
            else Ask("متأكد نزل الراتب؟", "يبدأ شهر جديد من الحين براتب ${money(amount(salary))} ريال، وراتبك الجاي ${Days.dayDate(next)}.", "إيه، ابدأ", { ask = false }, loses = false) { begin() }
        }
    }
}
private val texts = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() })

@Composable
fun MonthSheet(all: All, mo: Month, m: Moment, app: App, onUndo: () -> Unit, close: () -> Unit) = Sheet(close, "month_sheet", "راتب هالشهر") {
    var salary by rememberSaveable { mutableStateOf(plain(mo.salary)) }; var next by rememberSaveable { mutableLongStateOf(mo.nextPay) }; val began = Days.of(mo.startedAt, 0)
    MoneyField(salary, { salary = it }, "الراتب", "salary_edit", big = true); PayDays(began, Days.of(m.now, 0), all.prefs.payday, next) { next = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("month_save"), enabled = amount(salary) > 0) { app.editMonth(amount(salary), next); close() }
    // for a salary entered by mistake; later there is too much in it to throw away
    if (all.money.months.size > 1 && Days.of(m.now, 0) - began < 7) Remove("تراجع عن هالشهر", "month_undo", "تتراجع عن هالشهر؟", "ينحذف كل اللي سجلته من ${Days.date(mo.startedAt)}: الراتب والمصاريف والفواتير الجديدة. ويرجع شهرك اللي قبله مفتوح مثل ما كان.") { app.undoMonth(); onUndo() }
}

/** Where money beside the salary comes from, in his own words. */
@Composable
private fun Source(value: String, tag: String, onChange: (String) -> Unit) = Field(value, { onChange(it.cut(30)) }, "من وين؟ (اختياري)", tag)

@Composable
fun ExtraSheet(app: App, close: () -> Unit, say: Say) = Sheet(close, "extra_sheet", "مصدر دخل إضافي") {
    var sum by rememberSaveable { mutableStateOf("") }; var from by rememberSaveable { mutableStateOf("") }; var saved by remember { mutableStateOf(false) }
    MoneyField(sum, { sum = it }, "كم؟", "income_amount", big = true); Source(from, "income_from") { from = it }
    MainButton("أضفه", Modifier.fillMaxWidth().testTag("income_save"), enabled = amount(sum) > 0) { if (!saved) { saved = true; app.addIncome(amount(sum), from.trim()); say("انضاف ${money(amount(sum))} لدخلك", null) {}; close() } }
}

@Composable
private fun Remove(text: String, tag: String, title: String, why: String, yes: String = "احذف", onYes: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    TextButton({ ask = true }, Modifier.fillMaxWidth().testTag(tag)) { Icon(Icons.Trash2, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(8.dp)); Text(text, style = t.labelLarge, color = c.error) }
    if (ask) Ask(title, why, yes, { ask = false }) { onYes() }
}

@Composable
fun BillSheet(d: Due?, mo: Month, m: Moment, app: App, close: () -> Unit) = Sheet(close, "bill_sheet", if (d == null) "فاتورة جديدة" else "عدّل الفاتورة") {
    var name by rememberSaveable { mutableStateOf(d?.name.orEmpty()) }; var sum by rememberSaveable { mutableStateOf(d?.let { plain(it.amount) }.orEmpty()) }; var monthly by rememberSaveable { mutableStateOf(d?.monthly ?: true) }; var now by rememberSaveable { mutableStateOf(if (d == null) early(mo, m) else d.month > 0) }; var saved by remember { mutableStateOf(false) }
    val ask = askNotices()
    Field(name, { name = it.cut(40) }, "اسم الفاتورة (إيجار، زين، تمارا)", "bill_name"); MoneyField(sum, { sum = it }, "المبلغ", "bill_amount")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("كل شهر", monthly, Modifier.testTag("bill_monthly")) { monthly = true }; Chip("مرة وحدة", !monthly, Modifier.testTag("bill_once")) { monthly = false } }
    if (d?.paid != true) Since(now) { now = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("bill_save"), enabled = name.isNotBlank() && amount(sum) > 0) { if (!saved) { saved = true; app.saveBill(d, name.trim(), amount(sum), monthly, now); ask(); close() } }
    if (d != null && d.paid && d.monthly) Remove("وقّفها", "bill_stop", "توقّف «${d.name}»؟", "ما تنزل لك الشهر الجاي، واللي دفعته هالشهر يبقى محسوب. لو سجلتها بالغلط، شيل علامة الدفع وبعدها احذفها.", "وقّفها") { app.stopBill(d); close() }
    else if (d != null) Remove("احذف الفاتورة", "bill_remove", "تحذف «${d.name}»؟", if (d.month < 0) "ما تنزل لك مع راتبك الجاي." else "يرجع مبلغها لـ«آمن للصرف»، وما تنزل لك الشهر الجاي.") { app.dropDue(d); close() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanSheet(b: Money, p: Plan?, kind: Int, mo: Month, m: Moment, app: App, close: () -> Unit) {
    val goal = kind == Due.GOAL; val mine = p?.let { x -> b.duesOf(mo).firstOrNull { it.kind == kind && it.plan == x.id && it.monthly } }; var since by rememberSaveable { mutableStateOf(if (p == null || p.monthly <= 0) early(mo, m) else mine != null) }
    Sheet(close, "plan_sheet", if (p == null) (if (goal) "هدف جديد" else "دين جديد") else (if (goal) "عدّل الهدف" else "عدّل الدين")) {
        var name by rememberSaveable { mutableStateOf(p?.name.orEmpty()) }; var target by rememberSaveable { mutableStateOf(p?.let { plain(it.target) }.orEmpty()) }; var start by rememberSaveable { mutableStateOf(p?.start?.takeIf { it > 0 }?.let(::plain).orEmpty()) }; var monthly by rememberSaveable { mutableStateOf(p?.monthly?.takeIf { it > 0 }?.let(::plain).orEmpty()) }; var saved by remember { mutableStateOf(false) }; val ask = askNotices()
        Field(name, { name = it.cut(40) }, if (goal) "وش الهدف؟ مثل: لابتوب، سفرة، طوارئ" else "لمين أو وش هو؟ مثل: قرض السيارة", "plan_name")
        MoneyField(target, { target = it }, if (goal) "كم تبي توصل له؟" else "كم الدين كامل؟ (مع الأرباح)", "plan_target"); MoneyField(monthly, { monthly = it }, if (goal) "كم تحجز له من كل راتب؟" else "كم القسط كل شهر؟", "plan_monthly")
        // what was paid before: as an amount, as a number of months, or counted from when it began
        var way by rememberSaveable { mutableIntStateOf(0) }; var months by rememberSaveable { mutableStateOf("") }; var from by rememberSaveable { mutableStateOf("") }; var year by rememberSaveable { mutableStateOf("") }
        val today = LocalDate.ofEpochDay(Days.of(m.now, 0))
        val counted: Int? = when (way) { 1 -> months.toIntOrNull(); 2 -> Money.monthsSince(from.toIntOrNull(), year.toIntOrNull(), today); else -> null }
        val before = if (goal || way == 0) amount(start) else counted?.let { minOf(it * amount(monthly), amount(target)) } ?: 0
        val draft = LocalDraft.current
        fun digits(s: String, n: Int) = s.mapNotNull { Character.digit(it, 10).takeIf { d -> d >= 0 }?.toString() }.joinToString("").take(n)
        if (goal) MoneyField(start, { start = it }, "وفّرت منه شي قبل؟ (اختياري)", "plan_start")
        else {
            Text("سددت منه شي قبل؟ (اختياري)", style = t.titleSmall, color = c.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("بالمبلغ", "بعدد الشهور", "من تاريخ البداية").forEachIndexed { i, s -> Chip(s, way == i, Modifier.testTag("paid_way_$i")) { if (i == 0 && way != 0 && counted != null) start = plain(before); way = i } } }
            when (way) {
                0 -> MoneyField(start, { start = it }, "كم سددت؟", "plan_start")
                1 -> NumberField(months, { v -> digits(v, 3).let { if (it != months) draft?.touched = true; months = it } }, "كم شهر سددت؟", "plan_months")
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
        if (mine?.paid != true && amount(monthly) > 0) Since(since) { since = it }
        MainButton("احفظ", Modifier.fillMaxWidth().testTag("plan_save"), enabled = name.isNotBlank() && amount(target) > 0) { if (!saved) { saved = true; app.savePlan(p, kind, name.trim(), amount(target), before, amount(monthly), since); if (!goal) ask(); close() } }
        if (p != null) Remove(if (goal) "احذف الهدف" else "احذف الدين", "plan_remove", "تحذف «${p.name}»؟", if (b.reached(p) > p.start) "اللي ${if (goal) "وفّرته" else "سددته"} من قبل يبقى محسوب في شهوره، وينفك حجز هالشهر لو ما دفعته." else "وينفك المبلغ المحجوز له هالشهر.") { app.dropPlan(p); close() }
    }
}

@Composable
fun MoreSheet(b: Money, p: Plan, mo: Month, app: App, close: () -> Unit, say: Say) = Sheet(close, "more_sheet", if (p.kind == Due.GOAL) "أضف لـ«${p.name}»" else "سدّد زيادة من «${p.name}»") {
    var sum by rememberSaveable { mutableStateOf("") }; var saved by remember { mutableStateOf(false) }
    val late = b.lateOf(p, mo.id); val rest = (p.target - b.reached(p) - late).coerceAtLeast(0); val a = amount(sum); val over = a > rest
    Text(if (over) "باقي ${money(rest)} بس" + if (late > 0) "، غير ${money(late)} من الشهر اللي فات" else ". اكتبها أو أقل." else "ينقص من «آمن للصرف» وينضاف له.", Modifier.testTag("more_says"), style = t.bodyMedium, color = if (over) c.error else c.onSurfaceVariant); MoneyField(sum, { sum = it }, "كم؟", "more_amount", big = true)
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
fun PutSheet(b: Money, mo: Month, at: MoneySheet.Put, app: App, m: Moment, dayStart: Int, close: () -> Unit, say: Say) {
    val cat = b.everyCategory.firstOrNull { it.id == at.category } ?: return; val name = b.nameOf(at.category, at.item); val here = b.spendsOf(mo).filter { it.category == at.category && (at.item == 0L || it.item == at.item) }.sortedByDescending { it.at }
    var back by rememberSaveable { mutableStateOf(false) }; var sum by rememberSaveable { mutableStateOf("") }; var note by rememberSaveable { mutableStateOf("") }; var editing by remember { mutableStateOf<Spend?>(null) }; var saved by remember { mutableStateOf(false) }
    val a = amount(sum); val all = here.sumOf { it.amount }; val free = b.free(mo); val tooMuch = back && a > all
    Sheet(close, "put_sheet", if (at.item == 0L) name else "$name (${cat.name})") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("صرفت", !back, Modifier.testTag("put_out")) { back = false }; Chip("رجع لي مبلغ", back, Modifier.testTag("put_back")) { back = true } }
        MoneyField(sum, { sum = it }, if (back) "كم رجع لك؟" else "كم صرفت؟", "put_amount", big = true); Field(note, { note = it.cut(40) }, if (back) "وش رجّعت؟ (اختياري)" else "ملاحظة (اختياري)", "put_note")
        if (a > 0) Text(when { tooMuch -> "صرفت على $name هالشهر ${money(all.coerceAtLeast(0))} بس. لو اللي رجّعته من شهر فات، عادي سجّله."; back -> "مجموع $name يصير ${money(all - a)}، ويبقى لك ${money(free + a)}"; else -> "مجموع $name يصير ${money(all + a)}، ويبقى لك ${money(free - a)}" }, Modifier.testTag("put_says"), style = t.bodyMedium, color = if (!back && free - a < 0) c.error else c.onSurfaceVariant)
        MainButton(if (back) "سجّل الاسترجاع" else "سجّلها", Modifier.fillMaxWidth().testTag("put_save"), enabled = a > 0) {
            if (!saved) { saved = true; val l = listOf(Spend(Ids.next(), mo.id, at.category, at.item, if (back) -a else a, Clock.now(), note.trim())); app.spend(l); say(if (back) "رجع لك ${money(a)} من $name" else "انسجلت ${money(a)} على $name", "تراجع") { app.dropSpends(l) }; close() }
        }
        if (here.isNotEmpty()) {
            Text("سجل $name هالشهر", style = t.titleSmall, color = c.onSurfaceVariant)
            here.take(60).forEach { s -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(c.surfaceContainerHigh).padding(start = 14.dp).heightIn(min = 56.dp).testTag("spend_${abs(s.amount) / 100}"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text((if (s.amount < 0) "\u200E+" else "") + money(abs(s.amount)), style = t.titleSmall, color = if (s.amount < 0) c.tertiary else c.onSurface); Text(listOfNotNull("استرجاع".takeIf { s.amount < 0 }, s.note.ifBlank { null }, b.nameOf(0, s.item).ifBlank { null }?.takeIf { at.item == 0L }, ago(s.at, m.today, dayStart)).joinToString("، "), style = t.bodySmall, color = c.onSurfaceVariant) }
                IconButton({ editing = s }, Modifier.testTag("mend_${abs(s.amount) / 100}")) { Icon(Icons.Pencil, "عدّل ${money(abs(s.amount))}", Modifier.size(18.dp), tint = c.onSurfaceVariant) }
            } }
        }
    }
    editing?.let { s -> MendSheet(b, s, app) { editing = null } }
}

@Composable
fun MendSheet(b: Money, s: Spend, app: App, close: () -> Unit) = Sheet(close, "mend_sheet", "عدّل ${money(abs(s.amount))} ريال") {
    var sum by rememberSaveable { mutableStateOf(plain(abs(s.amount))) }; var note by rememberSaveable { mutableStateOf(s.note) }; var place by remember { mutableStateOf(s.category to s.item) }
    MoneyField(sum, { sum = it }, "المبلغ", "mend_amount", big = true); Field(note, { note = it.cut(40) }, "ملاحظة (اختياري)", "mend_note"); Text("في أي تصنيف؟", style = t.titleSmall, color = c.onSurfaceVariant); Places(b, place) { place = it }
    MainButton("احفظ", Modifier.fillMaxWidth().testTag("mend_save"), enabled = amount(sum) > 0) { app.spend(listOf(s.copy(amount = if (s.amount < 0) -amount(sum) else amount(sum), note = note.trim(), category = place.first, item = place.second))); close() }
    Remove("احذفها", "mend_remove", "تحذف ${money(abs(s.amount))}؟", if (s.amount < 0) "ينشال الاسترجاع كأنه ما صار." else "يرجع المبلغ لـ«آمن للصرف» كأنه ما انصرف.") { app.dropSpends(listOf(s)); close() }
}
