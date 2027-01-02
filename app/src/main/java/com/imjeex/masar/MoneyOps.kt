package com.imjeex.masar

import java.time.LocalDate
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.Xlsx
import android.provider.MediaStore
import android.os.Environment
import android.content.ContentValues
import android.content.ContentUris
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Moment
import com.imjeex.masar.logic.Page
import com.imjeex.masar.logic.QuickAdd
import com.imjeex.masar.logic.Riyals
import kotlinx.coroutines.launch
import java.time.Instant

suspend fun App.moneyNow() = Money(dao.monthList(), dao.incomeList(), dao.dueList(), dao.planList(), dao.categoryList(), dao.itemList(), dao.spendList())
/** A change to money; the daily reminder follows what is left to pay. */
private fun App.change(f: suspend App.(Money) -> Unit) = write { f(moneyNow()); remind() }

// ---------------------------------------------------------------- the month
/** There is always an open month: before his first salary its numbers are zero, and his bills, debts and savings already have their place in it. */
suspend fun App.openMonth() {
    if (dao.monthList().isNotEmpty()) return
    val now = Clock.now(); if (dao.categoryList().isEmpty()) { starters(); prefs { it.copy(kinds = 2) } }
    dao.putMonths(listOf(Month(Ids.next(), now, 0, Money.paydays(Days.of(now, 0) - 1, prefsNow().payday)[0]))); prefs { it.copy(trial = true) }
}
private suspend fun App.starters() { val l = Money.starterCategories(); dao.putCategories(l); dao.putItems(Money.starterItems(l.first { it.icon == "car" })) }
/** What he is paid, on which day, and the most he wants to spend in a month (0: no such limit). The open month follows. */
fun App.saveSalary(salary: Long, payday: Int, limit: Long) = change { m ->
    val was = prefsNow().payday; prefs { it.copy(salary = salary / 100, payday = payday, budget = limit) }; val mo = m.month ?: return@change; val today = Days.of(Clock.now(), 0)
    if (mo.salary == 0L) dao.putMonths(listOf(mo.copy(nextPay = Money.paydays(today - 1, payday)[0])))
    else dao.putMonths(listOf(mo.copy(salary = salary, nextPay = if (payday == was) mo.nextPay else Money.nextPay(Days.of(mo.startedAt, 0), payday).let { if (it > today) it else Money.paydays(today, payday)[0] })))
}
/** The salary came: the open month is closed and kept, and a new one begins with the same bills. */
fun App.startMonth(salary: Long, extra: List<Pair<Long, String>>, nextPay: Long, trying: Boolean = false) = change { m ->
    if (trying) prefs { it.copy(trial = true) }
    val now = Clock.now(); val id = Ids.next(); val new = m.next(id, now)
    dao.putDues(new); dao.putIncomes(extra.map { (a, s) -> Income(Ids.next(), id, a, s, now) })
    dao.putMonths(listOfNotNull(m.month?.copy(closedAt = now), Month(id, now, salary, nextPay)))     // last and at once: there is never a month without its bills
    if (m.everyCategory.isEmpty()) { starters(); prefs { it.copy(kinds = 2) } }
}
/** He asked to start the numbers over: every salary, spend and payment goes. The lists he set up stay, and the count begins with the salary he records next. */
fun App.wipeMoney() = change { m ->
    val now = Clock.now(); val (month, dues) = m.zeroed(Ids.next(), now, Money.paydays(Days.of(now, 0) - 1, prefsNow().payday)[0]) ?: return@change
    dao.wipeSpends(); dao.wipeIncomes(); dao.wipeDues(); dao.wipeMonths(); dao.putDues(dues); dao.putMonths(listOf(month)); prefs { it.copy(trial = true) }
}
/** The first real salary after trying: the same month begins anew, and nothing is carried. It happens once. */
fun App.beginReal(salary: Long, extra: List<Pair<Long, String>>, nextPay: Long) = change { m ->
    val now = Clock.now(); val x = m.fresh(salary, nextPay, now, prefsNow().dayStart) ?: return@change
    x.spends.forEach { dao.dropSpend(it.id) }; x.incomes.forEach { dao.dropIncome(it.id) }; x.dropDues.forEach { dao.dropDue(it.id) }
    dao.putPlans(x.plans); dao.putDues(x.dues); dao.putIncomes(extra.map { (a, s) -> Income(Ids.next(), x.month.id, a, s, now) }); dao.putMonths(listOf(x.month))
    prefs { it.copy(trial = false) }
}
/** Once, for a phone that began with the first seven categories: the fuller set is added, "أخرى" becomes only for the rare, and what fell into it because the app did not know the word goes where it belongs. */
suspend fun App.freshen() {
    val m = moneyNow(); if (prefsNow().kinds >= 2 || m.everyCategory.isEmpty()) return
    val named = mapOf("أخرى وعرضية" to ("عرضية" to "rare"), "مغسلة ملابس" to ("مغسلة" to "washer"), "اشتراكات جوال" to ("اشتراكات وباقات" to "phone")); val last = m.everyCategory.maxOf { it.position }
    val his = m.everyCategory.map { c -> named[c.name]?.let { (n, i) -> c.copy(name = n, icon = i, position = if (i == "rare") last + 50 else c.position, color = if (i == "rare") 20 else c.color) } ?: c }
    fun w(s: String) = QuickAdd.same(s).split(' ').map { it.removePrefix("و") }.filter { it.length > 2 }.toSet()
    val new = Money.starterCategories().filter { s -> his.none { h -> h.icon == s.icon || w(h.name).any { it in w(s.name) } } }.mapIndexed { i, s -> s.copy(position = last + 1 + i + if (s.rare) 50 else 0) }
    val all = m.copy(everyCategory = his + new, spends = emptyList()); val rare = his.firstOrNull { it.rare }
    val moved = m.spends.filter { it.category == rare?.id && it.note.isNotBlank() }.mapNotNull { s -> QuickAdd.place(s.note, all)?.takeIf { it.first != rare?.id }?.let { s.copy(category = it.first, item = it.second) } }
    dao.putCategories((his + new).map { c -> if (moved.any { it.category == c.id }) c.copy(example = false) else c }); dao.putSpends(moved); prefs { it.copy(kinds = 2) }
}
/** Takes back a salary entered by mistake: the month before is open again, as it was. */
fun App.undoMonth() = change { m ->
    val cur = m.month ?: return@change
    m.months.lastOrNull { it.id != cur.id }?.let { dao.putMonths(listOf(it.copy(closedAt = null))) }
    dao.dropMonth(cur.id); dao.dropIncomes(cur.id); dao.dropDues(cur.id); dao.dropDues(-cur.id); dao.dropSpends(cur.id)
}
fun App.addIncome(amount: Long, source: String) = change { m -> m.month?.let { dao.putIncomes(listOf(Income(Ids.next(), it.id, amount, source, Clock.now()))) } }
fun App.dropIncome(i: Income) = change { dao.dropIncome(i.id) }

// ---------------------------------------------------------------- bills, goals, debts
/** [now]: held from this salary; else it begins with the next one. */
fun App.saveBill(d: Due?, name: String, amount: Long, monthly: Boolean, now: Boolean = true) = change { m ->
    val mo = m.month ?: return@change; val month = if (now) mo.id else -mo.id
    dao.putDues(listOf(d?.copy(month = month, name = name, amount = amount, monthly = monthly) ?: Due(Ids.next(), month, Due.BILL, 0, name, amount, monthly)))
}
fun App.dropDue(d: Due) = change { dao.dropDue(d.id) }
/** It is paid, so it stays counted; it only stops coming back. */
fun App.stopBill(d: Due) = change { dao.putDues(listOf(d.copy(monthly = false))) }
fun App.pay(d: Due) = change { m -> m.dues.firstOrNull { it.id == d.id }?.let { dao.putDues(listOf(it.copy(paidAt = if (it.paid) null else Clock.now()))) } }

/** This month's part set anew by what is left. One that is paid stays as he paid it, but never more than what was owed; [again]: the debt itself was set right, so its instalment is too. */
private suspend fun App.setPart(p: Plan, month: Long, now: Boolean, again: Boolean = false) {
    val m = moneyNow(); val mine = m.dues.filter { it.month == month && it.kind == p.kind && it.plan == p.id && it.monthly }
    mine.firstOrNull { it.paid }?.let { d ->
        val a = minOf(if (again && p.monthly > 0) p.monthly else d.amount, p.target - (m.reached(p) - d.amount) - m.lateOf(p, month))
        if (a <= 0) dao.dropDue(d.id) else if (a != d.amount) dao.putDues(listOf(d.copy(amount = a))); return
    }
    mine.forEach { dao.dropDue(it.id) }
    // the debt itself was made smaller than what is late of it
    val rest = (p.target - m.reached(p)).coerceAtLeast(0); if (m.lateOf(p, month) > rest) { m.dues.filter { it.month == month && it.plan == p.id && it.kind == p.kind && it.late && !it.paid }.forEach { if (rest > 0) dao.putDues(listOf(it.copy(amount = rest))) else dao.dropDue(it.id) }; return }
    if (now) m.part(p, month)?.let { dao.putDues(listOf(it)) }
}
/** Saves a goal or a debt. [now]: its part is held from this salary too. */
fun App.savePlan(p: Plan?, kind: Int, name: String, target: Long, start: Long, monthly: Long, now: Boolean = true) = change { m ->
    val new = p?.copy(name = name, target = target, start = start, monthly = monthly) ?: Plan(Ids.next(), kind, name, target, start, monthly)
    dao.putPlans(listOf(new)); m.month?.let { setPart(new, it.id, now, p != null && p.monthly == monthly) }
}
/** This month is as if it had never been: what was held for it, and what was marked as paid. What was paid in months that are over stays in them. */
fun App.dropPlan(p: Plan) = change { m -> dao.putPlans(listOf(p.copy(hidden = true))); m.month?.let { mo -> m.duesOf(mo).filter { it.kind == p.kind && it.plan == p.id }.forEach { dao.dropDue(it.id) } } }
/** Something more, beside the month's part; when little is left, that part becomes smaller. */
fun App.addToPlan(p: Plan, extra: Due) = change { m -> dao.putDues(listOf(extra)); if (m.dues.any { it.month == extra.month && it.kind == p.kind && it.plan == p.id && it.monthly }) setPart(p, extra.month, true) }
fun App.dropExtra(p: Plan, extra: Due) = change { m -> dao.dropDue(extra.id); if (m.reached(p) >= p.target || m.dues.any { it.month == extra.month && it.kind == p.kind && it.plan == p.id && it.monthly }) setPart(p, extra.month, true) }

// ---------------------------------------------------------------- spending
fun App.spend(l: List<Spend>) = change { m -> dao.putSpends(l); dao.putCategories(m.everyCategory.filter { c -> c.example && l.any { it.category == c.id } }.map { it.copy(example = false) }) }     // a starter that is used is his
/** He paid it on another day than the one he ticked it. */
fun App.paidAt(d: Due, at: Long) = change { m -> m.dues.firstOrNull { it.id == d.id && it.paid }?.let { dao.putDues(listOf(it.copy(paidAt = at))) } }
fun App.dropSpends(l: List<Spend>) = change { l.forEach { dao.dropSpend(it.id) } }
fun App.saveCategory(c: Category?, name: String, icon: String, color: Int, items: List<Item>) = change { m ->
    val new = c?.copy(name = name, icon = icon, color = color, example = false) ?: Category(Ids.next(), name, icon, color, (m.everyCategory.maxOfOrNull { it.position } ?: 0) + 1)
    dao.putCategories(listOf(new)); dao.putItems(items.map { if (it.category == new.id) it else it.copy(category = new.id) })
}
/** It leaves the list; what was spent on it stays spent. */
fun App.hideCategory(c: Category, hidden: Boolean) = change { dao.putCategories(listOf(c.copy(hidden = hidden))) }
fun App.orderCategories(ids: List<Long>) = change { m -> dao.putCategories(m.categories.map { it.copy(position = ids.indexOf(it.id).let { i -> if (i < 0) it.position else i }) }) }

// ---------------------------------------------------------------- once a day, what is left to pay
private const val CHANNEL = "money"
private fun App.wait() = PendingIntent.getBroadcast(this, 3, Intent(this, MoneyReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
private fun unpaid(m: Money) = m.month?.takeIf { it.salary > 0 }?.let(m::duesOf).orEmpty().filter { !it.paid && it.kind != Due.GOAL }.map { it.copy(name = m.shown(it)) }

/** Sets the next reminder at his waking time, or none when all is paid. */
suspend fun App.remind() {
    val am = getSystemService(AlarmManager::class.java); if (unpaid(moneyNow()).isEmpty()) { am.cancel(wait()); getSystemService(NotificationManager::class.java).cancel(2); return }
    val now = Clock.now(); val p = prefsNow(); val wake = p.wake; val q = p.hush; fun heard(ms: Long) = if (q.has(ms)) q.end(ms) else ms     // not in his quiet hours
    var at = Instant.ofEpochMilli(now).atZone(Clock.zone).toLocalDate().atStartOfDay(Clock.zone).plusMinutes(wake.toLong())
    if (heard(at.toInstant().toEpochMilli()) <= now) at = at.plusDays(1)
    val ms = heard(at.toInstant().toEpochMilli())
    wakeUp(ms, wait())
}
/** The names only: an amount is nobody's business on a locked screen. */
suspend fun App.sayUnpaid() {
    val l = unpaid(moneyNow()); if (l.isEmpty()) return
    val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel(CHANNEL, "الفواتير والأقساط", NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(this, 4, Intent(this, MainActivity::class.java).putExtra("tab", Tab.MONEY.name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    nm.notify(2, NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_flame).setContentTitle("باقي عليك هالشهر").setContentText(l.joinToString("، ") { it.name }).setStyle(NotificationCompat.BigTextStyle().bigText(l.joinToString("، ") { it.name }))
        .setContentIntent(open).setAutoCancel(true).build())
}
class MoneyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { val wait = goAsync(); val app = ctx.app; app.scope.launch { try { app.write { sayUnpaid(); remind() }.join() } finally { wait.finish() } } }
}

// ---------------------------------------------------------------- for Excel
/** "راتب ديسمبر 2026": the month whose salary it was. */
fun monthName(x: Month) = "راتب ${Days.salaryMonth(x.nextPay)} ${LocalDate.ofEpochDay(x.nextPay).minusMonths(1).year}"
/** One month as an Excel file: what came in it and what went out of it, and nothing of another. */
fun monthPages(m: Money, x: Month): List<Page> {
    fun cat(id: Long) = m.everyCategory.firstOrNull { it.id == id }?.name.orEmpty()
    val kinds = listOf("فاتورة", "ادخار", "دين"); val carried = m.carried(x); val extra = m.incomesOf(x).sortedBy { it.at }
    return listOf(
        Page("الملخص", listOf("البند", "المبلغ"), listOfNotNull(listOf("الراتب", Riyals(x.salary)), listOf("الدخل الإضافي", Riyals(extra.sumOf { it.amount })), if (carried != 0L) listOf("فائض من ${m.before(x)?.let(::monthName) ?: "الشهر اللي قبله"}", Riyals(carried)) else null,
            listOf("الفواتير", Riyals(-m.held(x, Due.BILL))), listOf("الادخار", Riyals(-m.held(x, Due.GOAL))), listOf("أقساط الديون", Riyals(-m.held(x, Due.DEBT))), listOf("المصاريف", Riyals(-m.spent(x))), listOf("الباقي", Riyals(m.free(x))),
            listOf("بداية الشهر", Moment(x.startedAt)), listOf("نهايته", x.closedAt?.let(::Moment) ?: "للحين مفتوح"))),
        Page("الدخل", listOf("التاريخ", "المصدر", "المبلغ"), listOf(listOf(Moment(x.startedAt), "الراتب", Riyals(x.salary))) + extra.map { listOf(Moment(it.at), it.source.ifBlank { "دخل إضافي" }, Riyals(it.amount)) }),
        Page("المصاريف", listOf("التاريخ", "التصنيف", "البند", "الملاحظة", "المبلغ", "النوع"), m.spendsOf(x).sortedBy { it.at }.map { listOf(Moment(it.at), cat(it.category), m.everyItem.firstOrNull { i -> i.id == it.item }?.name, it.note.ifBlank { null }, Riyals(it.amount), if (it.amount < 0) "استرجاع" else "مصروف") }),
        Page("الالتزامات", listOf("النوع", "الاسم", "المبلغ", "الحالة", "تاريخ الدفع"), m.duesOf(x).map { listOf(kinds[it.kind], it.name, Riyals(it.amount), if (it.paid) "مدفوع" else if (x.closedAt == null) "ما اندفع" else if (it.kind == Due.GOAL) "ما تم الادخار" else "انتقل للشهر اللي بعده", it.paidAt?.let(::Moment)) }),
    )
}
/** Puts the files into the phone's own downloads, where he finds them without looking for a place first. One that is there already is written anew. */
suspend fun App.exportMonths(ids: List<Long>): Boolean = withContext(Dispatchers.IO) { runCatching {
    val m = moneyNow(); val where = "${Environment.DIRECTORY_DOWNLOADS}/مسار/"; val all = MediaStore.Downloads.EXTERNAL_CONTENT_URI; val used = HashSet<String>()
    m.months.filter { it.id in ids }.forEach { x ->
        val name = generateSequence(1) { it + 1 }.map { monthName(x) + (if (it > 1) " ($it)" else "") + ".xlsx" }.first(used::add)
        val old = contentResolver.query(all, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(name, where), null)?.use { if (it.moveToFirst()) ContentUris.withAppendedId(all, it.getLong(0)) else null }
        val to = old ?: contentResolver.insert(all, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); put(MediaStore.MediaColumns.RELATIVE_PATH, where) })!!
        contentResolver.openOutputStream(to, "wt")!!.use { it.write(Xlsx.write(monthPages(m, x))) }
    }
}.onFailure { android.util.Log.w("masar", "export", it) }.isSuccess }
