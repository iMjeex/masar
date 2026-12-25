package com.imjeex.masar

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
/** The salary came: the open month is closed and kept, and a new one begins with the same bills. */
fun App.startMonth(salary: Long, extra: List<Pair<Long, String>>, nextPay: Long) = change { m ->
    val now = Clock.now(); val id = Ids.next(); val new = m.next(id, now)
    dao.putDues(new); dao.putIncomes(extra.map { (a, s) -> Income(Ids.next(), id, a, s, now) })
    dao.putMonths(listOfNotNull(m.month?.copy(closedAt = now), Month(id, now, salary, nextPay)))     // last and at once: there is never a month without its bills
    if (m.everyCategory.isEmpty()) { val l = Money.starterCategories(); dao.putCategories(l); dao.putItems(Money.starterItems(l.first { it.icon == "car" })); prefs { it.copy(kinds = 2) } }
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
fun App.editMonth(salary: Long, nextPay: Long) = change { m -> m.month?.let { dao.putMonths(listOf(it.copy(salary = salary, nextPay = nextPay))) } }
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

/** This month's part set anew by what is left, unless it is paid. */
private suspend fun App.setPart(p: Plan, month: Long, now: Boolean) {
    val m = moneyNow(); val mine = m.dues.filter { it.month == month && it.kind == p.kind && it.plan == p.id && it.monthly }; if (mine.any { it.paid }) return
    mine.forEach { dao.dropDue(it.id) }
    // the debt itself was made smaller than what is late of it
    val rest = (p.target - m.reached(p)).coerceAtLeast(0); if (m.lateOf(p, month) > rest) { m.dues.filter { it.month == month && it.plan == p.id && it.kind == p.kind && it.late && !it.paid }.forEach { if (rest > 0) dao.putDues(listOf(it.copy(amount = rest))) else dao.dropDue(it.id) }; return }
    if (now) m.part(p, month)?.let { dao.putDues(listOf(it)) }
}
/** Saves a goal or a debt. [now]: its part is held from this salary too. */
fun App.savePlan(p: Plan?, kind: Int, name: String, target: Long, start: Long, monthly: Long, now: Boolean = true) = change { m ->
    val new = p?.copy(name = name, target = target, start = start, monthly = monthly) ?: Plan(Ids.next(), kind, name, target, start, monthly)
    dao.putPlans(listOf(new)); m.month?.let { setPart(new, it.id, now) }
}
/** What was put into it stays counted; what was still to be put this month is free again. */
fun App.dropPlan(p: Plan) = change { m -> dao.putPlans(listOf(p.copy(hidden = true))); m.month?.let { mo -> m.duesOf(mo).filter { it.kind == p.kind && it.plan == p.id && !it.paid }.forEach { dao.dropDue(it.id) } } }
/** Something more, beside the month's part; when little is left, that part becomes smaller. */
fun App.addToPlan(p: Plan, extra: Due) = change { m -> dao.putDues(listOf(extra)); if (m.dues.any { it.month == extra.month && it.kind == p.kind && it.plan == p.id && it.monthly }) setPart(p, extra.month, true) }
fun App.dropExtra(p: Plan, extra: Due) = change { m -> dao.dropDue(extra.id); if (m.reached(p) >= p.target || m.dues.any { it.month == extra.month && it.kind == p.kind && it.plan == p.id && it.monthly }) setPart(p, extra.month, true) }

// ---------------------------------------------------------------- spending
fun App.spend(l: List<Spend>) = change { m -> dao.putSpends(l); dao.putCategories(m.everyCategory.filter { c -> c.example && l.any { it.category == c.id } }.map { it.copy(example = false) }) }     // a starter that is used is his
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
private fun unpaid(m: Money) = m.month?.let(m::duesOf).orEmpty().filter { !it.paid && it.kind != Due.GOAL }

/** Sets the next reminder at his waking time, or none when all is paid. */
suspend fun App.remind() {
    val am = getSystemService(AlarmManager::class.java); if (unpaid(moneyNow()).isEmpty()) { am.cancel(wait()); getSystemService(NotificationManager::class.java).cancel(2); return }
    val now = Clock.now(); val p = prefsNow(); val wake = p.wake; val q = p.hush; fun heard(ms: Long) = if (q.has(ms)) q.end(ms) else ms     // not in his quiet hours
    var at = Instant.ofEpochMilli(now).atZone(Clock.zone).toLocalDate().atStartOfDay(Clock.zone).plusMinutes(wake.toLong())
    if (heard(at.toInstant().toEpochMilli()) <= now) at = at.plusDays(1)
    val ms = heard(at.toInstant().toEpochMilli())
    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, wait()) } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, wait()) }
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
fun moneyPages(m: Money): List<Page> {
    fun label(id: Long) = m.months.firstOrNull { it.id == id }?.let { dateOf(it.startedAt).toString() }.orEmpty()
    fun cat(id: Long) = m.everyCategory.firstOrNull { it.id == id }?.name.orEmpty()
    val kinds = listOf("فاتورة", "ادخار", "دين")
    return listOf(
        Page("المصاريف", listOf("التاريخ", "التصنيف", "البند", "الملاحظة", "المبلغ", "النوع", "شهر الراتب"), m.spends.sortedBy { it.at }.map { listOf(Moment(it.at), cat(it.category), m.everyItem.firstOrNull { i -> i.id == it.item }?.name, it.note.ifBlank { null }, Riyals(it.amount), if (it.amount < 0) "استرجاع" else "مصروف", label(it.month)) }),
        Page("الالتزامات", listOf("شهر الراتب", "النوع", "الاسم", "المبلغ", "الحالة", "تاريخ الدفع"), m.dues.filter { it.month > 0 }.map { listOf(label(it.month), kinds[it.kind], it.name, Riyals(it.amount), if (it.paid) "مدفوع" else if (it.month == m.month?.id) "ما اندفع" else if (it.kind == Due.GOAL) "ما تم الادخار" else "انتقل للشهر اللي بعده", it.paidAt?.let(::Moment)) }),
        Page("الدخل", listOf("التاريخ", "المصدر", "المبلغ", "شهر الراتب"), (m.months.map { listOf(Moment(it.startedAt), "الراتب", Riyals(it.salary), label(it.id)) to it.startedAt } + m.incomes.map { listOf(Moment(it.at), it.source.ifBlank { "بدون مصدر" }, Riyals(it.amount), label(it.month)) to it.at }).sortedBy { it.second }.map { it.first }),
        Page("الشهور", listOf("بداية الشهر", "نهايته", "فائض من قبل", "الدخل", "الفواتير", "الادخار", "الديون", "المصاريف", "الباقي"), m.months.map { listOf(Moment(it.startedAt), it.closedAt?.let(::Moment), Riyals(m.carried(it)), Riyals(m.earned(it)), Riyals(m.held(it, Due.BILL)), Riyals(m.held(it, Due.GOAL)), Riyals(m.held(it, Due.DEBT)), Riyals(m.spent(it)), Riyals(m.free(it))) }),
        Page("الادخار والديون", listOf("النوع", "الاسم", "المبلغ كامل", "وصلت", "الباقي", "كل شهر"), m.plans.map { listOf(if (it.kind == Due.GOAL) "هدف" else "دين", it.name, Riyals(it.target), Riyals(m.reached(it)), Riyals((it.target - m.reached(it)).coerceAtLeast(0)), Riyals(it.monthly)) }),
    )
}
