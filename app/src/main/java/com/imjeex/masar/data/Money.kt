package com.imjeex.masar.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.logic.QuickAdd
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToLong

// Money is kept in halalas (100 = one riyal), so sums never drift.

/** From one salary to the next. The open one has no [closedAt]. [nextPay]: the day the next salary is expected. */
@Entity(tableName = "money_month")
data class Month(@PrimaryKey val id: Long, val startedAt: Long, val salary: Long, val nextPay: Long, val closedAt: Long? = null)

/** Money beside the salary, with where it came from. */
@Entity(tableName = "money_income", indices = [Index("month")])
data class Income(@PrimaryKey val id: Long, val month: Long, val amount: Long, val source: String, val at: Long)

/** Something this month's salary owes: a bill, or this month's part of a goal or a debt ([plan]). Held back until it is paid.
 *  [month] below 0: a bill that begins with the salary after that month. */
@Entity(tableName = "money_due", indices = [Index("month")])
data class Due(@PrimaryKey val id: Long, val month: Long, val kind: Int, val plan: Long, val name: String, val amount: Long, val monthly: Boolean, val paidAt: Long? = null) {
    val paid get() = paidAt != null
    /** Left unpaid in the month before, and owed again beside the new one. */
    val late get() = Money.isLate(name)
    companion object { const val BILL = 0; const val GOAL = 1; const val DEBT = 2 }
}

/** A goal to save for, or a debt to pay off. [start]: what was saved or paid before the app knew of it. */
@Entity(tableName = "money_plan")
data class Plan(@PrimaryKey val id: Long, val kind: Int, val name: String, val target: Long, val start: Long, val monthly: Long, val hidden: Boolean = false)

/** [example]: a ready one, kept apart until it is used. */
@Entity(tableName = "money_category")
data class Category(@PrimaryKey val id: Long, val name: String, val icon: String, val color: Int, val position: Int, val example: Boolean = false, val hidden: Boolean = false) {
    /** For what comes once in years: it says nothing about how he usually spends. */
    val rare get() = icon == "rare"
}

@Entity(tableName = "money_item")
data class Item(@PrimaryKey val id: Long, val category: Long, val name: String, val hidden: Boolean = false)

/** One spend. Below 0: money that came back. [item] 0 = straight on the category. */
@Entity(tableName = "money_spend", indices = [Index("month")])
data class Spend(@PrimaryKey val id: Long, val month: Long, val category: Long, val item: Long, val amount: Long, val at: Long, val note: String = "")

/** Numbers for new rows: the moment, and never the same twice. */
object Ids { private val last = AtomicLong(); fun next(): Long = last.updateAndGet { maxOf(it + 1, Clock.now()) } }

/** Everything about money, and what follows from it. Nothing here is stored twice: totals are always counted from the rows. */
data class Money(
    val months: List<Month> = emptyList(), val incomes: List<Income> = emptyList(), val dues: List<Due> = emptyList(), val plans: List<Plan> = emptyList(),
    val everyCategory: List<Category> = emptyList(), val everyItem: List<Item> = emptyList(), val spends: List<Spend> = emptyList(),
) {
    val month: Month? = months.lastOrNull { it.closedAt == null }
    val categories = everyCategory.filter { !it.hidden }
    fun items(c: Category) = everyItem.filter { it.category == c.id && !it.hidden }

    fun incomesOf(m: Month) = incomes.filter { it.month == m.id }
    /** What each month began with from the one before it: what was in hand when that one was closed. An overspent month passes nothing on. */
    private val carry: Map<Long, Long> by lazy {
        val more = incomes.groupBy { it.month }; val paid = dues.filter { it.paid }.groupBy { it.month }; val out = spends.groupBy { it.month }; var hand = 0L
        months.associate { m -> val from = hand; hand = (from + m.salary + more[m.id].orEmpty().sumOf { it.amount } - paid[m.id].orEmpty().sumOf { it.amount } - out[m.id].orEmpty().sumOf { it.amount }).coerceAtLeast(0); m.id to from }
    }
    fun carried(m: Month): Long = carry[m.id] ?: 0
    fun before(m: Month): Month? = months.getOrNull(months.indexOfFirst { it.id == m.id } - 1)
    fun earned(m: Month) = m.salary + incomesOf(m).sumOf { it.amount }
    fun income(m: Month) = carried(m) + earned(m)
    /** Really with him now: what is held for unpaid bills is still in it. This is what goes on to the next month, and those bills go with it. */
    fun inHand(m: Month) = income(m) - duesOf(m).filter { it.paid }.sumOf { it.amount } - spent(m)
    fun duesOf(m: Month) = dues.filter { it.month == m.id }
    /** Bills that begin with the next salary; nothing is held for them yet. */
    fun waiting(m: Month) = dues.filter { it.month == -m.id }
    /** Put into a goal or a debt beside the month's part. */
    fun extras(m: Month, p: Plan) = duesOf(m).filter { it.kind == p.kind && it.plan == p.id && !it.monthly && !it.late }
    /** What is still owed of a debt from the month before. */
    fun lateOf(p: Plan, month: Long) = dues.filter { it.month == month && it.kind == p.kind && it.plan == p.id && it.late && !it.paid }.sumOf { it.amount }
    /** What a month counts: all it owes while it is open; once closed only what was paid, since the rest went on to the next. */
    fun counted(m: Month) = duesOf(m).filter { it.paid || m.closedAt == null }
    fun held(m: Month, kind: Int) = counted(m).filter { it.kind == kind }.sumOf { it.amount }
    fun spendsOf(m: Month) = spends.filter { it.month == m.id }
    fun spent(m: Month) = spendsOf(m).sumOf { it.amount }

    /** Safe to spend until the salary: what came in, less every bill, saving and instalment of the month (paid or not), less what was spent. */
    fun free(m: Month) = income(m) - counted(m).sumOf { it.amount } - spent(m)

    /** Days until the salary, today among them. */
    fun daysLeft(m: Month, today: Long): Int = (m.nextPay - today).toInt().coerceAtLeast(1)

    /** The day's limit: what was free as the day began, over the days left. It stays still while he spends. A [budget] of his own can only make it smaller. */
    data class Daily(val limit: Long, val spent: Long) { val left get() = limit - spent; val share get() = if (limit <= 0) (if (spent > 0) 1f else 0f) else spent.toFloat() / limit
        /** How much of the bar is filled. */
        val open get() = if (share >= 1f) 1f else if (limit <= 0) 0f else 1f - share }
    fun daily(m: Month, today: Long, dayStart: Int, budget: Long): Daily {
        val now = spendsOf(m).filter { Days.of(it.at, dayStart) == today }.sumOf { it.amount }.coerceAtLeast(0)     // what comes back is for all the days left, not for today
        val morning = (if (budget > 0) minOf(free(m), budget - spent(m)) else free(m)) + now
        return Daily(morning.coerceAtLeast(0) / daysLeft(m, today) / 100 * 100, now)     // whole riyals: easier to hold in mind
    }

    fun total(m: Month, c: Category) = spendsOf(m).filter { it.category == c.id }.sumOf { it.amount }
    data class Slice(val name: String, val amount: Long, val category: Category)
    /** Where it went, most first. */
    fun drains(m: Month): List<Slice> = everyCategory.map { Slice(it.name, total(m, it), it) }.filter { it.amount > 0 }.sortedByDescending { it.amount }
    fun parts(m: Month, c: Category): List<Pair<String, Long>> = spendsOf(m).filter { it.category == c.id }.groupBy { it.item }
        .map { (i, l) -> (everyItem.firstOrNull { it.id == i }?.name ?: NO_ITEM) to l.sumOf { it.amount } }.filter { it.second > 0 }.sortedByDescending { it.second }
    /** [nth]: which part of its category it is. */
    data class Portion(val name: String, val amount: Long, val category: Category, val nth: Int)
    /** As [drains], but a category he spent on in more than one of its parts is said part by part. */
    fun portions(m: Month): List<Portion> = drains(m).flatMap { d ->
        val p = parts(m, d.category); if (p.size < 2 || p.sumOf { it.second } != d.amount) listOf(Portion(d.name, d.amount, d.category, 0))
        else p.mapIndexed { i, (n, a) -> Portion(if (n == NO_ITEM) "${d.name}، $NO_ITEM" else n, a, d.category, i) }
    }

    /** What grew most against the same point of the month before. */
    fun grew(m: Month, now: Long): String? {
        val old = months.lastOrNull { it.closedAt != null && it.startedAt < m.startedAt } ?: return null; val until = old.startedAt + (now - m.startedAt)
        return everyCategory.filter { !it.rare }.mapNotNull { c ->
            val was = spendsOf(old).filter { it.category == c.id && it.at <= until }.sumOf { it.amount }; val now1 = total(m, c)
            if (was < 2000 || now1 <= was) null else Triple(c.name, now1, was)     // under 20 riyals says nothing
        }.filter { (_, a, was) -> (a - was) * 100 / was >= 20 }.maxByOrNull { (_, a, was) -> a.toDouble() / was }?.let { (n, a, was) -> "$n: ${money(a)} بدل ${money(was)} في نفس الوقت من الشهر اللي فات" }
    }
    /** At this pace, what is left when the salary comes. Null in the first two days: too early to say. */
    fun atTheEnd(m: Month, today: Long, dayStart: Int): Long? {
        val usual = spent(m) - everyCategory.filter { it.rare }.sumOf { total(m, it) }; val gone = (today - Days.of(m.startedAt, dayStart)).toInt() + 1
        return if (gone < 3 || usual <= 0) null else free(m) - usual / gone * (daysLeft(m, today) - 1)
    }

    fun reached(p: Plan) = p.start + dues.filter { it.kind == p.kind && it.plan == p.id && it.paid }.sumOf { it.amount }
    fun share(p: Plan) = if (p.target <= 0) 0f else (reached(p).toFloat() / p.target).coerceIn(0f, 1f)
    fun plansOf(kind: Int) = plans.filter { it.kind == kind && !it.hidden }

    /** The month a payment of that moment counts in: the one that ran then. What is older than all of them counts in the first. */
    fun monthAt(at: Long): Month? = months.lastOrNull { it.startedAt <= at } ?: months.firstOrNull()
    /** The same spend at another moment, in the month of that moment. */
    fun moved(s: Spend, at: Long): Spend = if (at == s.at) s else s.copy(at = at, month = monthAt(at)?.id ?: s.month)

    /** One line of all he ever paid: a spend, or a bill, a saving or an instalment on the day it was paid. */
    data class Paid(val at: Long, val name: String, val place: String, val amount: Long, val spend: Spend? = null, val due: Due? = null)
    /** The newest first. [words]: only those whose name or place has all these words, or their beginnings. */
    fun log(words: String = ""): List<Paid> {
        val all = spends.map { s -> val place = placeOf(s.category, s.item); Paid(s.at, s.note.ifBlank { nameOf(s.category, s.item) }, place, s.amount, spend = s) } +
            dues.mapNotNull { d -> d.paidAt?.let { Paid(it, bare(d.name), when (d.kind) { Due.BILL -> "الفواتير"; Due.GOAL -> "الادخار"; else -> "قسط دين" }, d.amount, due = d) } }
        val said = QuickAdd.same(words).split(' ').filter { it.isNotEmpty() }
        return all.filter { p -> said.isEmpty() || QuickAdd.same("${p.name} ${p.place}".replace(Regex("[،:()]"), " ")).split(' ').let { l -> said.all { w -> l.any { it.startsWith(w) || it.removePrefix("و").startsWith(w) } } } }.sortedByDescending { it.at }
    }
    /** Every name a spend of his may have: what he wrote before, the most used first, then his own lists. One that differs in a letter from a name he uses far more is a slip, and is not offered. */
    val names: List<String> by lazy {
        val said = spends.filter { it.note.isNotBlank() }.groupBy { QuickAdd.same(it.note) }.map { (k, l) -> Triple(k, l.groupingBy { it.note.trim() }.eachCount().maxBy { it.value }.key, l.size) }.sortedByDescending { it.third }
        val good = said.filter { (k, _, n) -> said.none { (o, _, m) -> m >= 3 * n && QuickAdd.near(k, o) } }.map { it.second }; val open = categories.map { it.id }.toSet()
        (good + everyItem.filter { !it.hidden && it.category in open }.map { it.name } + categories.map { it.name }).distinctBy { QuickAdd.same(it) }
    }

    data class Again(val name: String, val amount: Long, val category: Long, val item: Long)
    /** What he buys again and again, for one tap. */
    fun often(now: Long): List<Again> = spends.filter { it.amount > 0 && now - it.at < 60L * 86_400_000 }.groupBy { Again(it.note, it.amount, it.category, it.item) }
        .filter { (a, l) -> l.size >= 2 && categories.any { it.id == a.category } && (a.item == 0L || everyItem.any { it.id == a.item && !it.hidden }) }
        .entries.sortedWith(compareByDescending<Map.Entry<Again, List<Spend>>> { it.value.size }.thenByDescending { e -> e.value.maxOf { it.at } }).take(4)
        .map { (a, _) -> if (a.name.isNotBlank()) a else a.copy(name = nameOf(a.category, a.item)) }
    /** "السيارة: بنزين". */
    fun placeOf(category: Long, item: Long): String = everyCategory.firstOrNull { it.id == category }?.name.orEmpty() + (everyItem.firstOrNull { it.id == item }?.let { ": ${it.name}" } ?: "")
    /** The numbers start over: one open month without a salary, and in it his bills, each once and unpaid, and the month's part of every debt and saving. Null when nothing was begun. */
    fun zeroed(id: Long, now: Long, nextPay: Long): Pair<Month, List<Due>>? {
        val m = month ?: months.lastOrNull() ?: return null
        val bills = (duesOf(m) + waiting(m)).filter { it.kind == Due.BILL }.partition { !it.late }.let { (own, late) -> own + late.distinctBy { bare(it.name) }.filter { l -> own.none { bare(it.name) == bare(l.name) } } }.map { it.copy(month = id, name = bare(it.name), paidAt = null) }
        return Month(id, now, 0, nextPay) to bills + copy(dues = emptyList()).let { clean -> plans.filter { !it.hidden }.mapNotNull { clean.part(it, id, 0) } }
    }
    /** A bill of this month that these words speak of: it is held already, and must not be counted twice. */
    fun billIn(m: Month, words: String): Due? { val said = QuickAdd.same(words).split(' '); return duesOf(m).filter { it.kind == Due.BILL }.firstOrNull { d -> QuickAdd.same(bare(d.name)).split(' ').filter { it != "فاتوره" && it.isNotEmpty() }.let { it.isNotEmpty() && said.containsAll(it) } } }
    fun nameOf(category: Long, item: Long): String = everyItem.firstOrNull { it.id == item }?.name ?: everyCategory.firstOrNull { it.id == category }?.name.orEmpty()

    /** What a new salary brings with it: the monthly bills again, those left unpaid as late, the month's part of every goal and debt, and beside it the instalments left unpaid. */
    fun next(id: Long, now: Long): List<Due> {
        val old = month ?: months.lastOrNull(); val bills = old?.let(::duesOf).orEmpty().filter { it.kind == Due.BILL }
        return bills.filter { !it.paid }.map { it.copy(id = Ids.next(), month = id, name = lateName(it.name, it, old!!), monthly = false) } +
            (bills.filter { it.monthly } + old?.let(::waiting).orEmpty()).map { it.copy(id = Ids.next(), month = id, paidAt = null) } +
            plans.filter { !it.hidden }.flatMap { p ->
                val owed = if (p.kind != Due.DEBT || old == null) 0 else minOf(duesOf(old).filter { it.kind == Due.DEBT && it.plan == p.id && !it.paid }.sumOf { it.amount }, p.target - reached(p)).coerceAtLeast(0)
                // the oldest month it is owed from is the one that is said
                val first = old?.let(::duesOf).orEmpty().filter { it.kind == Due.DEBT && it.plan == p.id && !it.paid }.minByOrNull { if (it.late) 0 else 1 }
                listOfNotNull(if (owed > 0) Due(Ids.next(), id, p.kind, p.id, lateName(p.name, first!!, old!!), owed, false) else null, part(p, id, owed))
            }
    }
    private fun salaryNumber(m: Month) = LocalDate.ofEpochDay(m.nextPay).minusMonths(1).monthValue
    /** A late line says which salary it was first owed from, by its number. */
    private fun lateName(name: String, was: Due, old: Month): String {
        val said = lateMark.find(was.name)?.groupValues?.get(1)
        val n = said?.toIntOrNull() ?: salaryNumber(if (said == null) old else before(old) ?: old)
        return bare(name) + " (من شهر $n)"
    }
    /** As it is shown: one that an older version called only "last month" gets its number. */
    fun shown(d: Due): String = if (!d.name.endsWith(LATE)) d.name else months.firstOrNull { it.id == d.month }?.let(::before)?.let { "${bare(d.name)} (من شهر ${salaryNumber(it)})" } ?: d.name

    /** Trying is over and the real count begins, in the same month. */
    data class Fresh(val month: Month, val incomes: List<Income>, val spends: List<Spend>, val dues: List<Due>, val dropDues: List<Due>, val plans: List<Plan>)
    /** What would be thrown away: all dated before the salary's day, or before today when it came early. */
    fun tried(m: Month, today: Long, dayStart: Int): List<Spend> = spendsOf(m).filter { Days.of(it.at, dayStart) < minOf(m.nextPay, today) }
    /** Bills, debts and goals stay. A payment or a spend dated on the salary's day or after is real and stays too. */
    fun fresh(salary: Long, nextPay: Long, now: Long, dayStart: Int): Fresh? {
        val m = month ?: return null; val from = minOf(m.nextPay, Days.of(now, dayStart))
        fun real(at: Long) = Days.of(at, dayStart) >= from
        val gone = tried(m, Days.of(now, dayStart), dayStart); val kept = spendsOf(m) - gone.toSet()
        val bills = dues.filter { (it.month == m.id || it.month == -m.id) && it.kind == Due.BILL }.map { d -> d.copy(month = m.id, name = bare(d.name), paidAt = d.paidAt?.takeIf(::real)) }
        val paid = duesOf(m).filter { d -> d.kind != Due.BILL && d.paidAt?.let(::real) == true }
        val drop = duesOf(m).filter { d -> d.kind != Due.BILL && d !in paid }
        // what he paid of a debt or put aside before the salary is still paid: it joins what was paid before the count began
        val paidOff = plans.mapNotNull { p -> drop.filter { it.paid && it.plan == p.id && it.kind == p.kind }.sumOf { it.amount }.takeIf { it > 0 }?.let { p.copy(start = p.start + it) } }
        val after = copy(dues = dues - drop.toSet(), plans = plans.map { p -> paidOff.firstOrNull { it.id == p.id } ?: p })
        val parts = after.plans.filter { p -> !p.hidden && paid.none { it.plan == p.id && it.kind == p.kind && it.monthly } }.mapNotNull { after.part(it, m.id, 0) }
        val begun = minOf(now, kept.minOfOrNull { it.at } ?: now)
        return Fresh(m.copy(startedAt = begun, salary = salary, nextPay = nextPay), incomesOf(m).filter { !real(it.at) }, gone, bills + parts, drop, paidOff)
    }

    /** This month's part of a plan, or null when nothing is left or nothing is set. */
    fun part(p: Plan, month: Long, late: Long = lateOf(p, month)): Due? { val a = minOf(p.monthly, p.target - reached(p) - late); return if (a <= 0) null else Due(Ids.next(), month, p.kind, p.id, p.name, a, true) }

    companion object {
        /** Instalments gone since it began: the start month counts, this month's not yet. */
        fun monthsSince(month: Int?, year: Int?, today: LocalDate): Int? {
            if (month == null || month !in 1..12 || year == null || year !in 1970..today.year) return null
            return ((today.year - year) * 12 + today.monthValue - month).takeIf { it >= 0 }
        }
        /** How an older version marked a late line; now the month is said by its number. */
        const val LATE = " (من شهر فات)"
        private val lateMark = Regex(" \\(من شهر (فات|\\d{1,2})\\)$")
        fun isLate(name: String) = lateMark.containsMatchIn(name)
        fun bare(name: String) = name.replace(lateMark, "")
        private const val NO_ITEM = "بدون بند"
        private val starters = listOf("مطاعم" to "food", "بقالة" to "basket", "قهوة وشاهي" to "coffee", "السيارة" to "car", "اشتراكات وباقات" to "phone", "مغسلة" to "washer", "البيت ومنظفات" to "home", "ملابس" to "shirt", "كتب ومكتبة" to "book", "حلاق وعناية" to "scissors", "صحة وصيدلية" to "health",
            "إلكترونيات" to "tech", "ترفيه وألعاب" to "game", "هدايا ومناسبات" to "gift", "الأهل" to "family", "رياضة" to "gym", "سفر" to "plane", "مواصلات وتوصيل" to "bus", "دراسة ودورات" to "study", "صدقة وخير" to "heart", "عرضية" to "rare")
        fun starterCategories() = starters.mapIndexed { i, (n, k) -> Category(Ids.next(), n, k, i, i, example = true) }
        fun starterItems(car: Category) = listOf("بنزين", "غسيل سيارة", "تغيير زيت", "كفرات", "صيانة").map { Item(Ids.next(), car.id, it) }

        /** The payday after a salary that came on [day], counted from that day alone. One that came shortly before its payday is that payday's, so the next is a month later. */
        fun nextPay(day: Long, payday: Int): Long = paydays(day, payday).let { (a, b) -> if (a - day >= 15) a else b }
        /** The next two days a salary falls on, after [day]. The 31st of a short month is its last day. */
        fun paydays(day: Long, payday: Int): List<Long> {
            var y = YearMonth.from(LocalDate.ofEpochDay(day)); val l = ArrayList<Long>()
            while (l.size < 2) { val d = y.atDay(minOf(payday, y.lengthOfMonth())).toEpochDay(); if (d > day) l += d; y = y.plusMonths(1) }
            return l
        }
    }
}

/** "2,145" or "12.50": halalas only when there are any. */
fun money(h: Long): String {
    val a = abs(h); val whole = (a / 100).toString().reversed().chunked(3).joinToString(",").reversed(); val rest = a % 100
    return (if (h < 0) "\u200E-" else "") + if (rest == 0L) whole else "$whole.${rest.toString().padStart(2, '0')}"
}
/** What he typed, kept to digits and one point. Arabic digits become 0 to 9. */
fun amountText(s: String): String {
    val t = s.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); in '۰'..'۹' -> '0' + (it - '۰'); '٫' -> '.'; else -> it } }.filter { it in '0'..'9' || it == '.' }.joinToString("")
    val dot = t.indexOf('.'); return if (dot < 0) t.take(7) else t.take(dot).take(7) + "." + t.drop(dot + 1).filter { it != '.' }.take(2)
}
fun amount(s: String): Long = amountText(s).toDoubleOrNull()?.let { (it * 100).roundToLong() } ?: 0
fun plain(h: Long): String = money(h).replace(",", "")
fun times(n: Int) = when { n == 1 -> "مرة"; n == 2 -> "مرتين"; n % 100 in 3..10 -> "$n مرات"; else -> "$n مرة" }
/** Rounded; something is never shown as nothing. The mark before it keeps % on the same side in every line. */
fun percent(part: Long, all: Long): String = if (all <= 0) "\u200E0%" else (part * 100.0 / all).roundToLong().let { if (it == 0L && part > 0) "\u200E<1%" else "\u200E$it%" }
/** The parts of a whole in percents that make exactly a hundred: what is over goes to those nearest the next one. */
fun shares(l: List<Long>): List<String> {
    val all = l.sum(); if (all <= 0) return l.map { "\u200E0%" }; val whole = l.map { (it * 100 / all).toInt() }.toMutableList()
    l.indices.sortedByDescending { l[it] * 100 % all }.take(100 - whole.sum()).forEach { whole[it]++ }
    return whole.mapIndexed { i, n -> if (n == 0 && l[i] > 0) "\u200E<1%" else "\u200E$n%" }
}
fun itemsCount(n: Int) = when { n == 1 -> "بند واحد"; n == 2 -> "بندين"; n % 100 in 3..10 -> "$n بنود"; else -> "$n بند" }
fun monthsCount(n: Int) = when { n == 1 -> "شهر واحد"; n == 2 -> "شهرين"; n % 100 in 3..10 -> "$n شهور"; else -> "$n شهر" }
fun spendsCount(n: Int) = when { n == 0 -> "بدون مصاريف"; n == 1 -> "مصروف واحد"; n == 2 -> "مصروفين"; n % 100 in 3..10 -> "$n مصاريف"; else -> "$n مصروف" }
fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(Clock.zone).toLocalDate()
