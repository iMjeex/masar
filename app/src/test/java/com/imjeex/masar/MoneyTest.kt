package com.imjeex.masar

import com.imjeex.masar.data.*
import com.imjeex.masar.data.Month
import com.imjeex.masar.logic.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.*
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MoneyTest {
    private val z = ZoneId.of("Asia/Riyadh")
    init { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")) }
    private fun at(s: String) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()

    private val cats = listOf(Category(1, "مطاعم", "food", 0, 0), Category(2, "قهوة وشاهي", "coffee", 1, 1), Category(3, "السيارة", "car", 2, 2), Category(4, "بقالة", "basket", 3, 3), Category(9, "أخرى وعرضية", "package", 6, 9))
    private val items = listOf(Item(31, 3, "بنزين"), Item(32, 3, "غسيل سيارة"), Item(33, 3, "تغيير زيت"))
    private fun base(vararg spends: Spend) = Money(listOf(Month(100, at("2026-12-27T16:00:00"), 7_500_00, day("2027-01-27"))), everyCategory = cats, everyItem = items, spends = spends.toList())

    @Test fun whatIsSafeToSpend() {
        val m = base(Spend(1, 100, 2, 0, 15_00, at("2026-12-28T17:00:00")), Spend(2, 100, 1, 0, 60_00, at("2026-12-27T17:00:00")), Spend(3, 100, 1, 0, -20_00, at("2026-12-28T18:00:00"))).copy(
            incomes = listOf(Income(5, 100, 500_00, "بيع", 0)), dues = listOf(Due(6, 100, Due.BILL, 0, "إيجار", 2_000_00, true, 5), Due(7, 100, Due.BILL, 0, "زين", 300_00, true), Due(8, 100, Due.GOAL, 50, "لابتوب", 500_00, true), Due(9, 100, Due.DEBT, 60, "قرض", 700_00, true)))
        val x = m.month!!; assertEquals(8_000_00, m.income(x)); assertEquals("bills paid or not, saving, instalment, spending", (8000 - 2000 - 300 - 500 - 700 - 55) * 100L, m.free(x))
        val today = day("2026-12-28"); assertEquals(30, m.daysLeft(x, today)); val d = m.daily(x, today, 900, 0); assertEquals("a refund is not room for today", 0, d.spent); assertEquals("whole riyals, and the refund is over all the days", m.free(x) / 30 / 100 * 100, d.limit)
        assertEquals("his own budget can only make it smaller", (1_000_00L - 55_00) / 30 / 100 * 100, m.daily(x, today, 900, 1_000_00).limit); assertEquals(1, m.daysLeft(x, day("2027-02-03")))
        assertEquals("after an over-spent start nothing is open", 0, m.copy(months = listOf(x.copy(salary = 0))).daily(x.copy(salary = 0), today, 900, 0).limit)
    }
    @Test fun overTheLimitTodayAndANewOneTomorrow() {
        val x = base().month!!; val today = day("2026-12-30"); val whole = base().daily(x, today, 900, 0).limit; val m = base(Spend(1, 100, 1, 0, whole + 100_00, at("2026-12-30T20:00:00")))
        assertEquals("below nothing by what went over", -100_00L, m.daily(x, today, 900, 0).left)
        val next = m.daily(x, today + 1, 900, 0); assertEquals("nothing spent yet, so green again", 0f, next.share); assertEquals("a new limit out of what is left", m.free(x) / m.daysLeft(x, today + 1) / 100 * 100, next.limit); assertEquals(next.limit, next.left)
        assertEquals("whole as the day begins", 1f, next.open); assertEquals("shorter as he spends", .25f, Money.Daily(100, 75).open); assertEquals("all red when passed", 1f, Money.Daily(100, 140).open); assertEquals("nothing to spend, nothing filled", 0f, Money.Daily(0, 0).open)
    }
    @Test fun theBarWarmsLittleByLittle() {
        val g = androidx.compose.ui.graphics.Color(0xFF557139); val a = androidx.compose.ui.graphics.Color(0xFFD09A22); val r = androidx.compose.ui.graphics.Color(0xFFA33B2A); fun h(s: Float) = com.imjeex.masar.ui.heat(s, g, a, r)
        assertEquals(g, h(0f)); assertEquals(r, h(1f)); assertEquals(r, h(1.4f)); assertEquals("no two steps alike", 11, (0..10).map { h(it / 10f) }.toSet().size)
    }
    @Test fun theLimitStaysStillWhileHeSpends() {
        val x = base().month!!; val today = day("2026-12-30"); val a = base().daily(x, today, 900, 0); val b = base(Spend(1, 100, 1, 0, 80_00, at("2026-12-30T20:00:00"))).daily(x, today, 900, 0)
        assertEquals(a.limit, b.limit); assertEquals(a.left - 80_00, b.left)
        assertEquals("the small hours belong to the day that began at three", 80_00, base(Spend(1, 100, 1, 0, 80_00, at("2026-12-31T02:00:00"))).daily(x, today, 900, 0).spent)
    }
    @Test fun goalsAndDebts() {
        val laptop = Plan(50, Due.GOAL, "لابتوب", 3_000_00, 1_000_00, 800_00); val m = base().copy(plans = listOf(laptop), dues = listOf(Due(1, 100, Due.GOAL, 50, "لابتوب", 800_00, true, 9), Due(2, 100, Due.GOAL, 50, "لابتوب", 900_00, false, 9), Due(3, 100, Due.GOAL, 50, "لابتوب", 800_00, true)))
        assertEquals("only what was put in", 2_700_00, m.reached(laptop)); assertEquals("the last part is only what is left", 300_00, m.part(laptop, 200)!!.amount); assertNull(m.part(laptop.copy(target = 2_700_00), 200)); assertNull(m.part(laptop.copy(monthly = 0), 200)); assertEquals(.9f, m.share(laptop), .001f)
    }
    @Test fun aNewSalaryBringsItsBills() {
        val m = base().copy(dues = listOf(Due(1, 100, Due.BILL, 0, "إيجار", 2_000_00, true, 5), Due(2, 100, Due.BILL, 0, "كهرب", 200_00, true), Due(3, 100, Due.BILL, 0, "مخالفة", 150_00, false), Due(4, 100, Due.BILL, 0, "هدية", 100_00, false, 5), Due(5, 100, Due.GOAL, 50, "سفرة", 300_00, true)), plans = listOf(Plan(50, Due.GOAL, "سفرة", 1_000_00, 0, 300_00), Plan(51, Due.DEBT, "قديم", 100_00, 0, 100_00, true)))
        assertEquals(listOf("كهرب (من شهر 12)" to false, "مخالفة (من شهر 12)" to false, "إيجار" to true, "كهرب" to true, "سفرة" to true), m.next(200, 0).map { it.name to it.monthly }); assertTrue(m.next(200, 0).all { !it.paid && it.month == 200L }); assertEquals("each its own", 5, m.next(200, 0).map { it.id }.toSet().size)
        val again = m.copy(months = m.months + Month(200, 1, 1, 1), dues = listOf(Due(9, 200, Due.BILL, 0, "كهرب (من شهر فات)", 200_00, false))).let { it.copy(months = it.months.sortedBy { x -> x.id }) }
        assertEquals("late is said once, and from the salary it was first owed from", listOf("كهرب (من شهر 12)"), again.next(300, 0).filter { it.kind == Due.BILL }.map { it.name })
    }
    @Test fun whatIsLeftGoesOn() {
        val a = Month(100, at("2026-12-24T20:00:00"), 1_000_00, day("2026-12-27"), at("2026-12-27T16:00:00")); val b = Month(200, at("2026-12-27T16:00:00"), 7_500_00, day("2027-01-27")); val old = Due(1, 100, Due.BILL, 0, "زين", 300_00, true)
        val m = Money(listOf(a, b), dues = listOf(old, Due(2, 100, Due.BILL, 0, "كهرب", 100_00, true, 5), Due(3, 200, Due.BILL, 0, "زين (من شهر فات)", 300_00, false)), spends = listOf(Spend(1, 100, 1, 0, 200_00, 6)))
        assertEquals("the unpaid bill went on, so its money did too", 700_00, m.carried(b)); assertEquals("the closed month says the same", 700_00, m.free(a)); assertEquals("and it is held once", (700 + 7500 - 300) * 100L, m.free(b)); assertEquals(7_500_00, m.earned(b)); assertEquals("نوفمبر", Days.salaryMonth(a.nextPay)); assertEquals("ديسمبر", Days.salaryMonth(b.nextPay))
        val c = Month(300, at("2027-01-27T16:00:00"), 7_500_00, day("2027-02-27")); val three = m.copy(months = listOf(a, b.copy(closedAt = c.startedAt), c)); assertEquals("month after month", (700 + 7500) * 100L, three.carried(c))
        assertEquals("an overspent month passes nothing on", 0, m.copy(spends = listOf(Spend(1, 100, 1, 0, 5_000_00, 6))).carried(b)); assertEquals("the first month begins with nothing", 0, m.carried(a)); assertEquals(1_000_00L - 100_00 - 200_00, m.inHand(a))
    }
    @Test fun anInstalmentLeftUnpaidIsOwedTwice() {
        val loan = Plan(60, Due.DEBT, "قرض", 9_000_00, 0, 800_00); val m = base().copy(plans = listOf(loan), dues = listOf(Due(1, 100, Due.DEBT, 60, "قرض", 800_00, true)))
        fun n(x: Money) = x.next(200, 0).map { it.name to it.amount }
        assertEquals(listOf("قرض (من شهر 12)" to 800_00L, "قرض" to 800_00L), n(m)); assertEquals("paid is paid", listOf("قرض" to 800_00L), n(m.copy(dues = m.dues.map { it.copy(paidAt = 5) })))
        val two = m.copy(dues = listOf(Due(1, 100, Due.DEBT, 60, "قرض", 800_00, true), Due(2, 100, Due.DEBT, 60, "قرض (من شهر فات)", 800_00, false))); assertEquals("two months late is one line", listOf("قرض (من شهر 12)" to 1_600_00L, "قرض" to 800_00L), n(two)); assertEquals(1_600_00L - 800_00, two.lateOf(loan, 100))
        assertEquals("never more than the debt", listOf("قرض (من شهر 12)" to 800_00L, "قرض" to 200_00L), n(m.copy(plans = listOf(loan.copy(target = 1_000_00))))); assertTrue("a goal is not a debt", m.copy(plans = listOf(loan.copy(kind = Due.GOAL)), dues = listOf(Due(1, 100, Due.GOAL, 60, "قرض", 800_00, true))).next(200, 0).none { it.late }); assertEquals("the late part is not an extra", 0, two.extras(two.month!!, loan).size)
    }
    @Test fun tryingThenTheRealCount() {
        val car = Plan(60, Due.DEBT, "قرض", 9_000_00, 1_000_00, 800_00); val phone = Plan(50, Due.GOAL, "جوال", 900_00, 0, 300_00)
        val x = Month(100, at("2026-12-20T10:00:00"), 2_000_00, day("2026-12-27"))
        val m = Money(listOf(x), incomes = listOf(Income(5, 100, 50_00, "بيع", at("2026-12-22T10:00:00"))), plans = listOf(car, phone),
            dues = listOf(Due(1, 100, Due.BILL, 0, "إيجار", 1_800_00, true, at("2026-12-21T10:00:00")), Due(2, -100, Due.BILL, 0, "زين", 300_00, true), Due(3, 100, Due.DEBT, 60, "قرض", 800_00, true, at("2026-12-22T10:00:00")), Due(4, 100, Due.DEBT, 60, "قرض", 500_00, false, at("2026-12-23T10:00:00")), Due(5, 100, Due.GOAL, 50, "جوال", 300_00, true, at("2026-12-27T09:00:00"))),
            spends = listOf(Spend(1, 100, 1, 0, 40_00, at("2026-12-21T12:00:00")), Spend(2, 100, 1, 0, 60_00, at("2026-12-27T08:00:00"))))
        val f = m.fresh(7_500_00, day("2027-01-27"), at("2026-12-27T16:00:00"), 0)!!
        assertEquals("the same month, so nothing is carried and there is nothing to go back to", 100L, f.month.id); assertEquals(7_500_00, f.month.salary)
        assertEquals("only what was tried", listOf(1L), f.spends.map { it.id }); assertEquals(listOf(5L), f.incomes.map { it.id })
        assertEquals("bills stay, unpaid, and the waiting one begins", listOf("إيجار" to false, "زين" to false), f.dues.filter { it.kind == Due.BILL }.map { it.name to it.paid }); assertTrue(f.dues.all { it.month == 100L })
        assertEquals("what he paid of the debt before the salary leaves the month", setOf(3L, 4L), f.dropDues.map { it.id }.toSet()); assertEquals("and is still paid", listOf(60L to 2_300_00L), f.plans.map { it.id to it.start }); assertEquals(listOf(800_00L), f.dues.filter { it.kind == Due.DEBT }.map { it.amount }); assertTrue("what was saved on the salary's day stays", f.dues.none { it.kind == Due.GOAL } && f.dropDues.none { it.id == 5L })
        assertEquals("the salary that comes early ends it too: that day's spends are real", listOf(1L), m.fresh(1, day("2027-01-27"), at("2026-12-26T16:00:00"), 0)!!.spends.map { it.id })
    }
    /** Two purchases may carry one name; only the late copy of a bill that is there goes. */
    @Test fun startingOverKeepsBothOfOneName() {
        val m = Money(listOf(Month(100, 0, 1, 50)), dues = listOf(Due(1, 100, Due.BILL, 0, "تمارا", 220_00, false), Due(2, 100, Due.BILL, 0, "تمارا", 90_00, false), Due(3, 100, Due.BILL, 0, "إيجار", 1_800_00, true), Due(4, 100, Due.BILL, 0, "إيجار (من شهر 12)", 1_800_00, false)))
        assertEquals(listOf("تمارا" to 220_00L, "تمارا" to 90_00L, "إيجار" to 1_800_00L), m.zeroed(7, 0, 60)!!.second.map { it.name to it.amount })
    }
    @Test fun monthsSinceItBegan() {
        val today = LocalDate.parse("2026-12-26"); assertEquals(48, Money.monthsSince(12, 2022, today)); assertEquals(0, Money.monthsSince(12, 2026, today)); assertNull(Money.monthsSince(1, 2027, today)); assertNull(Money.monthsSince(13, 2022, today)); assertNull(Money.monthsSince(null, 2022, today))
    }
    @Test fun paydays() {
        listOf("2026-12-26", "2026-12-27", "2026-12-29").forEach { assertEquals("salary on $it", day("2027-01-27"), Money.nextPay(day(it), 27)) }
        assertEquals(listOf(day("2026-12-27"), day("2027-01-27")), Money.paydays(day("2026-12-24"), 27)); assertEquals(listOf(day("2027-01-27"), day("2027-02-27")), Money.paydays(day("2026-12-27"), 27))
        assertEquals("the 31st of a short month is its last day", listOf(day("2027-02-28"), day("2027-03-31")), Money.paydays(day("2027-01-31"), 31))
    }
    @Test fun oneLineIsUnderstood() {
        fun r(s: String) = QuickAdd.read(s).map { Triple(it.name, it.amount, it.back) }
        assertEquals(listOf(Triple("قهوة", 15_00L, false)), r("قهوة 15")); assertEquals(r("قهوة 15"), r("قهوة ١٥ ريال")); assertEquals(r("قهوة 15"), r("قهوة بـ15")); assertEquals(r("قهوة 15"), r("15 قهوة")); assertEquals(r("قهوة 15"), r("قهوة 15ريال"))
        assertEquals(listOf(Triple("قهوة", 15_00L, false), Triple("بنزين", 50_00L, false)), r("قهوة 15 وبنزين 50")); assertEquals(r("قهوة 15 وبنزين 50"), r("15 قهوة و50 بنزين")); assertEquals(r("قهوة 15 وبنزين 50"), r("قهوة 15، بنزين 50"))
        assertEquals("a word that begins with و stays whole", listOf(Triple("قهوة", 15_00L, false), Triple("وجبة", 30_00L, false)), r("قهوة 15 وجبة 30")); assertEquals(listOf(Triple("فاتورة مغسلة", 12_50L, false)), r("فاتورة مغسلة 12.5")); assertEquals(listOf(Triple("ثلاجة", 2_500_00L, false)), r("ثلاجة 2,500"))
        assertEquals(listOf(Triple("أمازون", 100_00L, true)), r("استرجاع أمازون 100")); assertEquals(listOf(Triple("", 20_00L, false)), r("20")); assertEquals(emptyList<Any>(), r("قهوة")); assertEquals(emptyList<Any>(), r("")); assertEquals(emptyList<Any>(), r("قهوة 0"))
    }
    @Test fun aBillThatBeginsWithTheNextSalary() {
        val m = base().copy(dues = listOf(Due(1, -100, Due.BILL, 0, "إيجار", 1_800_00, true), Due(2, -50, Due.BILL, 0, "قديم", 9_00, true))); val x = m.month!!
        assertEquals("nothing is held for it", 7_500_00, m.free(x)); assertEquals(listOf("إيجار"), m.waiting(x).map { it.name }); assertEquals("once, in the new month", listOf(Triple(200L, "إيجار", true)), m.next(200, 0).map { Triple(it.month, it.name, it.monthly) })
        val b = base().copy(dues = listOf(Due(1, 100, Due.BILL, 0, "فاتورة الكهرب", 300_00, true))); assertEquals(1L, b.billIn(x, "فاتورة كهرب")?.id); assertNull(b.billIn(x, "قهوة")); assertNull(b.billIn(x, ""))
    }
    @Test fun linesAsPeopleWriteThem() {
        fun r(s: String) = QuickAdd.read(s).joinToString("+") { "${it.name}=${plain(it.amount)}${if (it.back) "رجع" else ""}" }
        listOf("٣ قهوة ب٤٥" to "3 قهوة=45", "قهوة 2 ب 30" to "قهوة 2=30", "بنزين 91 ب50" to "بنزين 91=50", "2 كيلو لحم 90" to "2 كيلو لحم=90", "ايجار 2 الف" to "ايجار=2000", "ايجار ألف وخمسمية" to "ايجار=1500", "خمسين بنزين" to "بنزين=50",
            "قهوة 15,5" to "قهوة=15.50", "قهوة ١٥،٥" to "قهوة=15.50", "ثلاجة ٢٬٥٠٠" to "ثلاجة=2500", "0551234567" to "", "تحويل 0551234567 200" to "تحويل 0551234567=200", "اشتراك 2026 150" to "اشتراك 2026=150", "ايفون 17 4500" to "ايفون 17=4500", "ps5 2100" to "ps5=2100",
            "استرجعت 50 من نون" to "نون=50رجع", "رجعولي 80" to "=80رجع", "رجع لي 50 من نون" to "نون=50رجع", "صرفت 50 بنزين" to "بنزين=50", "اليوم صرفت 30 على الغداء" to "الغداء=30", "قهوة 15 وقود 100" to "قهوة=15+وقود=100", "قهوة 15 ورز 10" to "قهوة=15+رز=10", "قهوة 15 - بنزين 50" to "قهوة=15+بنزين=50",
            "قهوة 15 بنزين 50" to "قهوة=15+بنزين=50", "15 قهوة 50 بنزين" to "قهوة=15+بنزين=50", "قهوة15" to "قهوة=15", "قهوة 15﷼" to "قهوة=15", "3 قهوة ب45 و2 شاي ب10" to "3 قهوة=45+2 شاي=10", "مية 5" to "مية=5", "20 30" to "=20+=30", "قهوة وشاهي 15" to "قهوة وشاهي=15").forEach { (a, b) -> assertEquals(a, b, r(a)) }
        val m = base(); listOf("البيك" to 1L, "العثيم" to 4L, "الدانوب" to 4L, "كودو" to 1L, "وقود" to 3L, "زيت زيتون" to 4L, "تأمين سيارة" to 3L).forEach { (a, b) -> assertEquals(a, b, QuickAdd.place(a, m)!!.first) }; assertEquals("the car, not its washing", 3L to 0L, QuickAdd.place("سيارة", m))
    }
    @Test fun aWordFindsItsPlace() {
        val m = base(); fun p(s: String, x: Money = m) = QuickAdd.place(s, x)
        assertEquals(2L to 0L, p("قهوة")); assertEquals(2L to 0L, p("لاتيه")); assertEquals(3L to 31L, p("بنزين")); assertEquals(3L to 33L, p("زيت")); assertEquals(1L to 0L, p("شاورما")); assertEquals(4L to 0L, p("البقالة")); assertNull("he is asked, it is not thrown among the rare", p("شي غريب")); assertNull(p(""))
        assertEquals("as he put it the last time", 1L to 0L, p("القهوة", base(Spend(1, 100, 1, 0, 15_00, 0, "قهوة")))); assertEquals("not to a place that is gone", 2L to 0L, p("قهوة", base(Spend(1, 100, 1, 0, 15_00, 0, "قهوة")).let { it.copy(everyCategory = it.everyCategory.map { c -> if (c.id == 1L) c.copy(hidden = true) else c }) })); assertNull(QuickAdd.place("قهوة", Money()))
        assertEquals("a renamed category is still found by its picture", 2L to 0L, p("كابتشينو", m.copy(everyCategory = cats.map { if (it.id == 2L) it.copy(name = "مشروبات") else it })))
    }
    @Test fun theReadyCategoriesKnowTheirWords() {
        val c = Money.starterCategories(); val m = Money(everyCategory = c, everyItem = Money.starterItems(c[3])); assertEquals("each picture once", c.size, c.map { it.icon }.toSet().size); assertEquals("عرضية", c.last().name)
        listOf("منظفات" to "البيت ومنظفات", "شراء كتب" to "كتب ومكتبة", "اغراض مكتبة" to "كتب ومكتبة", "ملابس" to "ملابس", "غسيل ملابس" to "مغسلة", "حلاق" to "حلاق وعناية", "شحن جوال" to "اشتراكات وباقات", "كفر جوال" to "إلكترونيات", "جوال" to "عرضية", "سلفة لصديقي" to "عرضية", "النهدي" to "صحة وصيدلية", "هدية لأمي" to "هدايا ومناسبات", "اوبر" to "مواصلات وتوصيل", "مقاضي البيت" to "بقالة", "بنزين" to "السيارة: بنزين", "غسيل سيارة" to "السيارة: غسيل سيارة", "صيانة مكيف" to "البيت ومنظفات")
            .forEach { (a, b) -> assertEquals(a, b, QuickAdd.place(a, m)?.let { m.placeOf(it.first, it.second) }) }
        val x = base(Spend(1, 100, 9, 0, 3_000_00, at("2026-12-28T17:00:00"), "جوال"), Spend(2, 100, 1, 0, 90_00, at("2026-12-28T18:00:00"))).let { b -> b.copy(everyCategory = b.everyCategory.map { if (it.id == 9L) it.copy(icon = "rare") else it }) }
        assertEquals("a phone bought once does not say how he spends", x.free(x.month!!) - 90_00 / 3 * 28, x.atTheEnd(x.month!!, day("2026-12-29"), 900))
    }
    @Test fun whatTheNumbersSay() {
        val old = Month(50, at("2026-11-27T16:00:00"), 7_500_00, 0, at("2026-12-27T16:00:00"))
        val m = base(Spend(1, 100, 2, 0, 90_00, at("2026-12-29T17:00:00"), "قهوة"), Spend(2, 100, 3, 31, 40_00, at("2026-12-29T18:00:00")), Spend(3, 100, 3, 32, 60_00, at("2026-12-28T18:00:00")), Spend(4, 50, 2, 0, 50_00, at("2026-11-28T18:00:00"), "قهوة"), Spend(5, 50, 2, 0, 500_00, at("2026-12-20T18:00:00"))).let { it.copy(months = listOf(old) + it.months) }
        val x = m.month!!; assertEquals(listOf("السيارة" to 100_00L, "قهوة وشاهي" to 90_00L), m.drains(x).map { it.name to it.amount }); assertEquals("a category with parts is said by its parts, each with what it took", listOf("غسيل سيارة" to 60_00L, "بنزين" to 40_00L, "قهوة وشاهي" to 90_00L), m.portions(x).map { it.name to it.amount })
        assertEquals("what has no part keeps the name of its category", listOf("غسيل سيارة", "بنزين", "السيارة، بدون بند", "قهوة وشاهي"), m.copy(spends = m.spends + Spend(6, 100, 3, 0, 5_00, at("2026-12-29T18:00:00"))).portions(x).map { it.name }); assertEquals("one part only is its category", listOf("السيارة"), base(Spend(1, 100, 3, 31, 40_00, at("2026-12-29T18:00:00"))).let { it.portions(it.month!!) }.map { it.name })
        assertEquals("قهوة وشاهي: 90 بدل 50 في نفس الوقت من الشهر اللي فات", m.grew(x, at("2026-12-29T20:00:00"))); assertNull("too early to say", m.atTheEnd(x, day("2026-12-28"), 900)); assertEquals(m.free(x) - 190_00 / 3 * 28, m.atTheEnd(x, day("2026-12-29"), 900))
    }
    /** A letter is enough to be offered the name he means, so that a slip does not make another one of it. */
    @Test fun namesAreOfferedAsHeWrites() {
        fun s(id: Long, note: String, cat: Long = 1) = Spend(id, 100, cat, 0, 11_00, at("2026-12-28T17:00:00") + id, note)
        val m = base(s(1, "بوفيه"), s(2, "بوفيه"), s(3, "بوفيه"), s(4, "بوفبه"), s(5, "بيض", 4), s(6, "ورد", 4)); val n = m.names; fun offered(t: String) = QuickAdd.suggest(t, n)
        assertEquals("the one he uses most is first, and his slip is not offered", listOf("بوفيه", "بيض"), offered("11 ب").take(2)); assertFalse("بوفبه" in offered("11 بو")); assertEquals(listOf("بوفيه"), offered("بوف")); assertEquals("a slip of one letter", listOf("بوفيه"), offered("11 بوفبه")); assertEquals("written to its end, there is nothing to offer", emptyList<String>(), offered("11 بوفيه"))
        assertEquals("the و that joins", listOf("بوفيه"), offered("قهوة 15 وبو")); assertEquals("a name that begins with و", listOf("ورد"), offered("ور")); assertEquals("words inside a name", listOf("غسيل سيارة"), offered("20 غس")); assertEquals(emptyList<String>(), offered("قهوة 15")); assertEquals(emptyList<String>(), offered("")); assertTrue("with its ال or without", "السيارة" in offered("سيا") && "السيارة" in offered("السي"))
        assertEquals("11 بوفيه ", QuickAdd.complete("11 بو", "بوفيه")); assertEquals("قهوة 15 وبوفيه ", QuickAdd.complete("قهوة 15 وبو", "بوفيه")); assertEquals("15 ريال بوفيه ", QuickAdd.complete("15 ريال بو", "بوفيه")); assertEquals("بوفيه ", QuickAdd.complete("ب", "بوفيه")); assertEquals(listOf(Quick("بوفيه", 11_00)), QuickAdd.read(QuickAdd.complete("11 بو", "بوفيه")))
        assertTrue(QuickAdd.near("بوفيه", "بوفييه") && QuickAdd.near("بوفيه", "بفويه") && QuickAdd.near("بوفيه", "بوفي")); assertFalse("short words are not guessed", QuickAdd.near("شاي", "شال")); assertFalse(QuickAdd.near("بوفيه", "بقاله"))
    }
    /** When did he fill the car last? Every month is looked through, and the bills he paid with it. */
    @Test fun allHeEverPaid() {
        val old = Month(50, at("2026-11-27T16:00:00"), 7_500_00, day("2026-12-27"), at("2026-12-27T16:00:00"))
        val m = base(Spend(1, 50, 3, 31, 80_00, at("2026-12-20T17:00:00")), Spend(2, 100, 3, 32, 20_00, at("2026-12-29T17:00:00")), Spend(3, 100, 1, 0, 34_00, at("2026-12-30T17:00:00"), "غداء بنزين")).let { it.copy(months = listOf(old) + it.months, dues = listOf(Due(7, 100, Due.BILL, 0, "اشتراك شات (من شهر 11)", 75_00, true, at("2026-12-28T10:00:00")), Due(8, 100, Due.BILL, 0, "إيجار", 1_000_00, true))) }
        assertEquals("the newest first, and only what is paid", listOf("غداء بنزين", "غسيل سيارة", "اشتراك شات", "بنزين"), m.log().map { it.name }); assertEquals(listOf(3L, 1L), m.log("بنز").map { it.spend!!.id }); assertEquals("a bill is found too", 7L, m.log("اشتراك").single().due!!.id); assertEquals("by its category", listOf(2L, 1L), m.log("السيارة").map { it.spend!!.id }); assertEquals(1, m.log("سياره غسيل").size); assertEquals(0, m.log("قطار").size)
    }
    /** What he forgot to write down is given its own day, and the salary of that day pays for it. */
    @Test fun aSpendOnAnotherDay() {
        val old = Month(50, at("2026-11-27T16:00:00"), 7_500_00, day("2026-12-27"), at("2026-12-27T16:00:00")); val s = Spend(1, 100, 1, 0, 40_00, at("2026-12-29T17:00:00")); val m = base(s).let { it.copy(months = listOf(old) + it.months) }
        assertEquals(s, m.moved(s, s.at)); assertEquals(100, m.moved(s, at("2026-12-28T09:00:00")).month); assertEquals("before the salary came down", 50, m.moved(s, at("2026-12-27T15:00:00")).month); assertEquals(50, m.moved(s, at("2026-12-20T09:00:00")).month); assertEquals("older than all the app knows", 50, m.moved(s, at("2026-10-01T09:00:00")).month)
        val now = at("2027-01-02T18:27:00"); com.imjeex.masar.logic.Days.h24 = false; fun said(x: String) = com.imjeex.masar.logic.Days.stampOf(at(x), now)
        assertEquals("اليوم 6:27 م", said("2027-01-02T18:27:00")); assertEquals("أمس 9:10 ص", said("2027-01-01T09:10:00")); assertEquals("الخميس 31 ديسمبر، 9:31 م", said("2026-12-31T21:31:00")); assertEquals("the year, where it may be mistaken", "الجمعة 2 يناير 2026، 1:00 م", said("2026-01-02T13:00:00"))
    }
    @Test fun whatHeBuysAgain() {
        val now = at("2027-01-05T16:00:00"); fun s(i: Long, a: Long, n: String, d: Int, c: Long = 2) = Spend(i, 100, c, 0, a, now - d * 86_400_000L, n)
        val m = base(s(1, 15_00, "قهوة", 1), s(2, 15_00, "قهوة", 2), s(3, 15_00, "قهوة", 3), s(4, 9_00, "كرك", 1), s(5, 30_00, "", 1, 1), s(6, 30_00, "", 4, 1), s(7, 5_00, "قديم", 90), s(8, 5_00, "قديم", 91))
        assertEquals(listOf("قهوة" to 15_00L, "مطاعم" to 30_00L), m.often(now).map { it.name to it.amount })
    }
    @Test fun moneyIsWrittenAndRead() {
        assertEquals("a hundred, and the rest is what the page says above", listOf("50%", "4%", "3%", "2%", "1%", "1%", "39%"), shares(listOf(3969L, 324, 210, 159, 125, 60, 3103)).map { it.drop(1) }); assertEquals(listOf("0%"), shares(listOf(0L)).map { it.drop(1) })
        assertEquals("2,145", money(2_145_00)); assertEquals("12.50", money(12_50)); assertEquals("\u200E-5", money(-5_00)); assertEquals("0", money(0)); assertEquals("1,000,000.05", money(1_000_000_05))
        assertEquals("12.5", amountText("١٢٫٥")); assertEquals("2500", amountText("2,500")); assertEquals("1.23", amountText("1.2.345")); assertEquals(12_50, amount("12.5")); assertEquals(0, amount(".")); assertEquals(0, amount("")); assertEquals(29, amount("0.29"))
    }
    private fun full() = base(Spend(1, 100, 3, 31, 40_00, at("2026-12-29T18:00:00"), "بنزين & <91>"), Spend(2, 100, 2, 0, -5_50, at("2026-12-30T18:00:00"))).copy(incomes = listOf(Income(5, 100, 500_00, "بيع \"جوال\"", 7)), dues = listOf(Due(6, 100, Due.BILL, 0, "إيجار", 2_000_00, true, 5), Due(7, 100, Due.DEBT, 60, "قرض", 700_00, true)), plans = listOf(Plan(60, Due.DEBT, "قرض", 9_000_00, 0, 700_00)))
    @Test fun theBackupHoldsMoney() {
        val b = BackupData(emptyList(), emptyList(), emptyList(), emptyList(), Prefs(true, payday = 25).rows(), full()); val text = Backup.write(b); val r = Backup.read(text)!!; assertEquals(b.money, r.money); assertEquals(25, Prefs.of(r.settings).payday)
        val old = JSONObject(text).apply { remove("money"); put("version", 1) }.toString(); assertEquals("a file from the first stage", Money(), Backup.read(old)!!.money); assertNull(Backup.read(JSONObject(text).put("version", 6).toString()))
    }
    @Test fun theExcelFile() { val f = File("build/shots").apply { mkdirs() }; File(f, "money.xlsx").writeBytes(Xlsx.write(full().let { monthPages(it, it.months.last()) })) }
}
