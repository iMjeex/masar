package com.imjeex.masar

import android.app.AlarmManager
import android.app.NotificationManager
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
import com.imjeex.masar.logic.Days
import com.imjeex.masar.scene.Art
import com.imjeex.masar.ui.Live
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.util.TimeZone

/** The money pages, used as he would use them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class MoneyScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scene: ActivityScenario<MainActivity>
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var now = 0L
    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app) }
    @After fun after() { if (::scene.isInitialized) scene.close(); app.end() }
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(Clock.zone).toInstant().toEpochMilli()
    private fun see(tag: String) { try { rule.waitUntil(8_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { shot("fail_$tag"); throw AssertionError("not seen: $tag", e) } }
    /** Pushes the message aside, as he would. */
    private fun aside() { rule.onNodeWithTag("message").performTouchInput { swipeLeft() }; rule.waitForIdle() }
    private fun gone(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun tapDown(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    private fun find(list: String, tag: String) { see(list); rule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag)); rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performTextReplacement(s); rule.waitForIdle() }
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png"); rule.oneLine(name) }
    private fun until(what: String, f: (Money) -> Boolean) { try { rule.waitUntil(10_000) { f(app.all.value.money) } } catch (e: Throwable) { throw AssertionError("$what: ${app.all.value.money}", e) }; rule.waitForIdle() }
    private fun down(tag: String, by: Float) { rule.onNodeWithTag(tag).performTouchInput { swipeUp(startY = height * .8f, endY = height * (.8f - by)) }; rule.waitForIdle() }
    private fun text(tag: String, s: String) = rule.onAllNodesWithTag(tag, true).onFirst().assertTextEquals(s)
    private fun open(at: String, look: Int = 0, salary: Long = 7500) { now = ms(at); runBlocking { app.dao.putSettings(Prefs(true, "مجيد", 900, 900, salary = salary, look = look, kinds = 2).rows()); app.all.first { it.ready && it.prefs.onboarded } }; scene = ActivityScenario.launch(MainActivity::class.java); tap("tab_MONEY") }
    private fun back(tag: String) { scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; gone(tag) }

    /** A month with a bit of everything, ten days old, and the one before it. */
    private fun lived() = runBlocking {
        val a = ms("2026-11-27T16:00:00"); val b = ms("2026-12-27T16:00:00"); val h = 3600_000L; val d = 24 * h
        val cats = listOf("مطاعم" to "food", "بقالة" to "basket", "قهوة وشاهي" to "coffee", "السيارة" to "car", "اشتراكات جوال" to "phone", "مغسلة ملابس" to "shirt", "أخرى وعرضية" to "package").mapIndexed { i, (n, k) -> Category(i + 1L, n, k, i, i, example = i == 5) }; val car = Money.starterItems(cats[3]).mapIndexed { i, x -> x.copy(id = 40L + i) }
        app.dao.putMonths(listOf(Month(1, a, 3_500_00, java.time.LocalDate.of(2026, 12, 27).toEpochDay(), b), Month(2, b, 7_500_00, java.time.LocalDate.of(2027, 1, 27).toEpochDay())))
        app.dao.putCategories(cats); app.dao.putItems(car + Item(50, 3, "قهوة") + Item(51, 3, "شاهي"))
        app.dao.putPlans(listOf(Plan(60, Due.GOAL, "لابتوب", 5_000_00, 1_500_00, 500_00), Plan(61, Due.GOAL, "سفرة", 3_000_00, 0, 300_00), Plan(62, Due.DEBT, "قرض السيارة", 12_000_00, 6_000_00, 800_00)))
        app.dao.putDues(listOf(Due(70, 1, Due.BILL, 0, "إيجار", 1_800_00, true, a + d), Due(71, 1, Due.GOAL, 60, "لابتوب", 500_00, true, a + d), Due(72, 2, Due.BILL, 0, "إيجار", 1_800_00, true, b + d), Due(73, 2, Due.BILL, 0, "فاتورة زين", 349_00, true), Due(74, 2, Due.BILL, 0, "تمارا", 220_00, false), Due(75, 2, Due.GOAL, 60, "لابتوب", 500_00, true, b + d), Due(76, 2, Due.GOAL, 61, "سفرة", 300_00, true), Due(77, 2, Due.DEBT, 62, "قرض السيارة", 800_00, true)))
        app.dao.putIncomes(listOf(Income(80, 2, 450_00, "أرباح أسهم", b + 2 * d), Income(81, 1, 200_00, "أرباح أسهم", a + 2 * d)))
        app.dao.putSpends((0..8).flatMap { listOf(Spend(100L + it, 2, 3, 50, 15_00, b + it * d + 3 * h, "قهوة"), Spend(200L + it, 2, 1, 0, 32_00 + it * 100L, b + it * d + 5 * h)) } + listOf(Spend(300, 2, 4, 40, 90_00, b + 2 * d), Spend(301, 2, 4, 41, 35_00, b + 4 * d), Spend(302, 2, 2, 0, 210_00, b + d, "مقاضي"), Spend(303, 2, 3, 51, 24_00, b + 3 * d), Spend(304, 2, 7, 0, 120_00, b + 5 * d, "أمازون"), Spend(305, 2, 7, 0, -60_00, b + 6 * d, "أمازون"), Spend(400, 1, 3, 50, 40_00, a + 2 * d), Spend(401, 1, 1, 0, 700_00, a + 9 * d)))
        kotlinx.coroutines.withTimeout(20_000) { app.all.first { it.money.spends.size == 26 && it.money.plans.size == 3 && it.money.months.size == 2 && it.money.dues.size == 8 && it.money.everyItem.size == 7 } }
    }

    @Test fun theFirstSalary() {
        // before any salary: every list is there and can be filled, and nothing is asked first
        open("2026-12-24T20:00:00", salary = 0); see("money"); listOf("go_bills", "go_goals", "go_debts", "go_incomes", "add_salary").forEach { see(it) }; shot("80_start"); tapDown("add_salary"); see("month_sheet"); rule.onNodeWithTag("month_save").assertIsNotEnabled(); type("salary_edit", "7500"); shot("80b_salary"); tapDown("month_save"); gone("month_sheet"); see("salary_sum"); text("salary_sum", "7,500"); shot("80c_added")
        until("not counted yet") { m -> m.months.single().salary == 0L }; tapDown("salary_late"); see("yes"); shot("80d_sure"); tap("yes"); until("begun") { m -> m.month?.let { it.salary == 7_500_00L && it.nextPay == java.time.LocalDate.of(2027, 1, 27).toEpochDay() } == true && m.categories.size == 21 && m.everyItem.size == 5 }; app.addIncome(500_00, "بيع جوال"); until("and more") { m -> m.income(m.month!!) == 8_000_00L }; shot("81_empty"); text("free", "8,000")
        down("money", .6f); shot("81b_empty_down")
        type("quick", "قهوة 15 وبنزين 50"); see("read_1"); text("place_0", "قهوة وشاهي"); text("place_1", "السيارة: بنزين"); rule.onNodeWithTag("quick").performScrollTo(); shot("82_quick"); tapDown("quick_save"); until("two spends") { m -> m.spends.map { it.amount to it.note } == listOf(15_00L to "قهوة", 50_00L to "بنزين") && m.categories.count { !it.example } == 2 }; text("free", "7,935")
        type("quick", "قهوة 15"); tap("read_0"); see("place_sheet"); shot("83_place"); tapDown("place_مطاعم"); type("place_amount", "18"); tapDown("place_done"); gone("place_sheet"); text("place_0", "مطاعم"); text("sum_0", "18"); tapDown("quick_save"); until("moved") { it.spends.last().category == it.categories.first { c -> c.name == "مطاعم" }.id && it.spends.last().amount == 18_00L }
        type("quick", "قهوة 20"); text("place_0", "مطاعم")     // as he put it the last time
        type("quick", "قهوة"); see("quick_ask"); type("quick", ""); see("last_18"); rule.onNodeWithTag("quick").performScrollTo(); shot("83b_last"); tapDown("last_50"); see("mend_sheet"); type("mend_amount", "55"); tapDown("mend_save"); gone("mend_sheet"); until("mended") { m -> m.spends.any { it.amount == 55_00L } }
        // the rent may begin with the next salary
        aside(); type("quick", "شي غريب 9"); text("place_0", "اختر تصنيفها"); rule.onNodeWithTag("quick").performScrollTo(); shot("83c_ask"); tapDown("quick_save"); see("place_sheet"); shot("83d_choose"); tapDown("place_الأهل"); gone("place_sheet"); text("place_0", "الأهل"); tapDown("quick_save"); until("kept there") { m -> m.spends.last().let { it.amount == 9_00L && m.nameOf(it.category, 0) == "الأهل" } }; type("quick", "شي غريب 12"); text("place_0", "الأهل"); type("quick", ""); aside()
        tapDown("go_spends"); see("ready"); shot("83e_ready"); tap("ready"); see("open_ملابس"); shot("83f_ready_open"); tap("money_back"); val was = app.all.value.money.let { it.free(it.month!!) }; tapDown("go_bills"); tap("add_bill"); type("bill_name", "إيجار"); type("bill_amount", "1800"); shot("84b_since"); tapDown("since_next"); tapDown("bill_save"); gone("bill_sheet"); see("wait_إيجار"); shot("84c_waiting"); until("nothing held") { it.free(it.month!!) == was }
        app.startMonth(7_500_00, emptyList(), 20900); until("held now") { m -> m.months.size == 2 && m.duesOf(m.month!!).map { it.name } == listOf("إيجار") }; app.undoMonth(); until("waiting again") { m -> m.months.size == 1 && m.waiting(m.month!!).size == 1 }
    }
    @Test fun preparedBeforeTheSalary() {
        open("2026-12-20T20:00:00"); see("money"); type("quick", "قهوة 15"); tapDown("quick_save"); until("written") { it.spends.size == 1 }; aside()
        tapDown("go_bills"); tap("add_bill"); type("bill_name", "إيجار"); type("bill_amount", "1800"); tapDown("bill_save"); gone("bill_sheet"); see("pay_إيجار"); tap("money_back")
        tapDown("go_debts"); tap("add_plan"); type("plan_name", "قرض عقاري"); type("plan_target", "240000"); type("plan_monthly", "2000"); tapDown("paid_way_2"); type("plan_from_month", "12"); type("plan_from_year", "2022"); see("plan_preview"); shot("t1_debt_date"); tapDown("plan_save"); gone("plan_sheet"); until("48 months") { it.plans.single().start == 96_000_00L }; tap("money_back"); shot("t2_ready")
        rule.onNodeWithTag("where_waits").performScrollTo(); shot("t2b_where"); tapDown("go_debts"); tapDown("part_قرض عقاري"); until("paid before the salary") { m -> m.reached(m.plans.single()) == 98_000_00L }; tap("money_back")
        now = ms("2026-12-27T17:00:00"); scene.recreate(); tap("tab_MONEY"); tapDown("salary_late"); see("yes"); shot("t3_confirm"); tap("yes"); until("real") { m -> m.months.size == 1 && m.spends.isEmpty() && m.month!!.salary == 7_500_00L && m.month!!.nextPay == java.time.LocalDate.of(2027, 1, 27).toEpochDay() && m.carried(m.month!!) == 0L && m.duesOf(m.month!!).map { it.name }.toSet() == setOf("إيجار", "قرض عقاري") && m.duesOf(m.month!!).none { it.paid } && m.plans.single().let { it.start == 98_000_00L && m.reached(it) == 98_000_00L } }
    }
    /** As banks do: the salary and what is left of it are covered with one touch, here and on the first page. */
    @Test fun theEyeCoversTheSalary() {
        lived(); open("2027-01-05T17:00:00"); text("salary_sum", "7,500"); tap("eye"); rule.waitUntil(5000) { app.all.value.prefs.hide }; rule.waitForIdle(); listOf("salary_sum", "free", "daily_left").forEach { text(it, com.imjeex.masar.ui.COVERED) }; shot("e0_covered")
        // nothing further down, on its pages or in its sheets tells what the covered number is
        fun told(what: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(what, substring = true), true).fetchSemanticsNodes().size
        val b = app.all.value.money; val mo = b.month!!; val hidden = listOf(b.free(mo), b.carried(mo), b.earned(mo), b.income(mo), mo.salary).filter { it > 0 }.map { com.imjeex.masar.data.money(it) }.toSet(); fun covered(where: String) = hidden.forEach { assertEquals("$it on $where", 0, told(it)) }
        covered("the budget"); assertEquals(0, told("الباقي")); rule.onNodeWithTag("where").performScrollTo(); shot("e1_where"); tapDown("go_incomes"); see("incomes"); covered("the incomes"); shot("e2_incomes"); tap("money_back"); tapDown("go_months"); see("months"); covered("the months"); shot("e3_months"); tap("money_back"); tapDown("salary"); see("yes"); covered("the question"); shot("e4_sure"); scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing }).dismiss() }; rule.waitForIdle()
        tap("tab_TODAY"); see("today_free"); text("today_free", com.imjeex.masar.ui.COVERED); assertTrue(runBlocking { app.prefsNow().hide }); tap("tab_MONEY"); tapDown("eye"); rule.waitUntil(5000) { !app.all.value.prefs.hide }; rule.waitForIdle(); text("salary_sum", "7,500")
    }
    /** Recorded twice, or long before the open month's day: the next payday is still counted from today. */
    @Test fun aSecondPressDoesNotJumpAMonth() {
        lived(); open("2026-12-28T16:00:00"); tap("tab_MONEY"); see("money"); tapDown("salary"); see("yes"); shot("b2b_twice"); tap("yes")
        until("still 27 January") { it.months.size == 3 && it.month?.nextPay == java.time.LocalDate.of(2027, 1, 27).toEpochDay() }
    }
    @Test fun startingOverKeepsHisLists() {
        lived(); open("2027-01-05T18:00:00"); val was = runBlocking { app.moneyNow() }; tap("tab_ME"); see("me"); tapDown("money_wipe"); see("yes"); shot("w0_sure"); tap("yes")
        fun lists(m: Money) = m.plans == was.plans && m.everyCategory == was.everyCategory && m.everyItem == was.everyItem && m.duesOf(m.month!!).let { l -> l.none { it.paid || it.late } && l.filter { it.kind == Due.BILL }.map { it.name }.sorted() == listOf("إيجار", "تمارا", "فاتورة زين") && l.any { it.kind == Due.DEBT } && l.any { it.kind == Due.GOAL } }
        until("numbers gone, lists stay") { m -> m.months.size == 1 && m.month!!.salary == 0L && m.spends.isEmpty() && m.incomes.isEmpty() && lists(m) && m.plans.all { m.reached(it) == it.start } }
        tap("tab_MONEY"); see("money"); see("go_bills"); see("go_goals"); see("go_debts"); shot("w1_after"); aside(); tapDown("go_bills"); see("bills"); shot("w2_bills"); tap("money_back")
        now = ms("2027-01-27T17:00:00"); scene.recreate(); tap("tab_MONEY"); see("money"); tapDown("salary_late"); see("yes"); shot("w3_begin"); tap("yes")
        until("counts from the salary") { m -> m.months.size == 1 && m.month!!.salary == 7_500_00L && m.carried(m.month!!) == 0L && m.month!!.nextPay == java.time.LocalDate.of(2027, 2, 27).toEpochDay() && lists(m) }
    }
    /** As the version before left it: no month at all. Every page is there all the same. */
    @Test fun emptiedByTheVersionBefore() {
        runBlocking { app.dao.putCategories(Money.starterCategories()) }; open("2026-12-26T05:00:00"); see("money"); listOf("go_bills", "go_goals", "go_debts").forEach { see(it) }; shot("w4_emptied"); until("one month, with zeros") { it.months.single().salary == 0L }
    }
    @Test fun theDayWarmsAndTheNextIsGreen() {
        runBlocking { app.dao.putCategories(Money.starterCategories()); app.dao.putMonths(listOf(Month(1, ms("2026-12-27T16:00:00"), 3_000_00, java.time.LocalDate.of(2027, 1, 27).toEpochDay()))) }
        open("2026-12-28T16:00:00", 2); val food = runBlocking { app.dao.categoryList().first().id }; val limit = runBlocking { app.moneyNow() }.let { it.daily(it.month!!, java.time.LocalDate.of(2026, 12, 28).toEpochDay(), 900, 0).limit }
        listOf(.2, .5, .8, 1.0, 1.4).forEachIndexed { i, s -> runBlocking { app.dao.wipeSpends(); app.dao.putSpends(listOf(Spend(1, 1, food, 0, (limit * s).toLong(), now))) }; until("spent") { it.spends.singleOrNull()?.amount == (limit * s).toLong() }; rule.onNodeWithTag("daily").performScrollTo(); rule.waitForIdle(); shot("d$i") }
        assertTrue(rule.onNodeWithTag("daily_left", true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("").contains(Regex("[-−]")))
        now = ms("2026-12-29T16:00:00"); scene.recreate(); tap("tab_MONEY"); see("daily"); rule.onNodeWithTag("daily").performScrollTo(); rule.waitForIdle(); shot("d9")
    }
    /** Every touch on a bill or a debt, and the whole way back from it. */
    @Test fun whatIsUndoneLeavesNoTrace() {
        lived(); open("2027-01-05T17:00:00"); val today = java.time.LocalDate.of(2027, 1, 5).toEpochDay(); fun n(m: Money) = m.month!!.let { mo -> listOf(m.free(mo), m.inHand(mo), m.counted(mo).filter { it.paid }.sumOf { it.amount }, m.daily(mo, today, 900, 0).limit) }
        val was = n(app.all.value.money); see("in_hand"); text("paid_of", "2,300 من 3,969"); shot("x0_in_hand")
        // ticked by mistake, then the tick taken away
        tapDown("go_bills"); see("bills"); text("left_الفواتير", "باقي 569 من 2,369 ريال"); shot("x1_dues"); tapDown("pay_فاتورة زين"); until("paid") { n(it) == listOf(was[0], was[1] - 349_00, was[2] + 349_00, was[3]) }; text("left_الفواتير", "باقي 220 من 2,369 ريال"); tapDown("pay_فاتورة زين"); until("as it was") { n(it) == was }
        // ticked, then deleted: what was held and what was paid are both free again
        tapDown("pay_فاتورة زين"); until("paid") { n(it)[2] == was[2] + 349_00 }; tapDown("due_فاتورة زين"); see("bill_stop"); tapDown("bill_remove"); see("yes"); shot("x2_sure"); tap("yes"); until("no trace") { m -> n(m).let { it[0] == was[0] + 349_00 && it[1] == was[1] && it[2] == was[2] && it[3] > was[3] } }; tap("money_back")
        // a debt: its month paid, then what is left of it set right, then forgotten altogether
        tapDown("go_debts"); tapDown("part_قرض السيارة"); until("its part is paid") { n(it)[2] == was[2] + 800_00 }; val debt = app.all.value.money.plans.first { it.id == 62L }
        fun mend(target: Long) = runBlocking { app.savePlan(debt, Due.DEBT, debt.name, target, debt.start, debt.monthly).join() }
        fun part(m: Money) = m.duesOf(m.month!!).filter { it.plan == 62L && it.kind == Due.DEBT }.map { it.amount to it.paid }
        mend(6_300_00); until("only 300 were left") { part(it) == listOf(300_00L to true) && n(it)[0] == was[0] + 349_00 + 500_00 }; mend(12_000_00); until("and back") { part(it) == listOf(800_00L to true) && n(it)[0] == was[0] + 349_00 }
        runBlocking { app.dropPlan(app.all.value.money.plans.first { it.id == 62L }).join() }; until("forgotten") { m -> part(m).isEmpty() && n(m)[0] == was[0] + 349_00 + 800_00 && n(m)[1] == was[1] && n(m)[2] == was[2] }
    }
    @Test fun billsGoalsDebts() {
        open("2026-12-27T16:30:00"); tapDown("salary_late"); see("yes"); tap("yes"); see("money"); until("next month's salary") { it.month?.nextPay == java.time.LocalDate.of(2027, 1, 27).toEpochDay() }
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); assertNull("nothing to remind of", alarm.peekNextScheduledAlarm())
        aside(); tapDown("go_bills"); see("bills"); tap("add_bill"); type("bill_name", "إيجار"); type("bill_amount", "1800"); shot("84_bill"); tapDown("bill_save"); gone("bill_sheet"); tap("add_bill"); type("bill_name", "زين"); type("bill_amount", "349.50"); tapDown("bill_once"); tapDown("bill_save"); gone("bill_sheet")
        until("held") { m -> m.free(m.month!!) == (7500 - 1800) * 100L - 349_50 }; rule.waitUntil(5000) { alarm.peekNextScheduledAlarm() != null }; assertEquals("at his waking time tomorrow", ms("2026-12-28T15:00:00"), alarm.peekNextScheduledAlarm()!!.triggerAtMs)
        tap("pay_إيجار"); until("paid, and still held") { m -> m.dues.first { it.name == "إيجار" }.paid && m.free(m.month!!) == (7500 - 1800) * 100L - 349_50 }; shot("85_bills")
        now = ms("2026-12-28T15:00:00"); runBlocking { app.sayUnpaid(); app.remind() }; val n = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.last(); assertEquals("زين", shadowOf(n).contentText.toString()); assertFalse("no amounts on a locked screen", n.extras.toString().contains("349")); assertEquals(ms("2026-12-29T15:00:00"), alarm.peekNextScheduledAlarm()!!.triggerAtMs)
        tap("pay_زين"); rule.waitUntil(5000) { alarm.peekNextScheduledAlarm() == null }; tap("money_back"); see("money")
        tapDown("go_goals"); see("goals"); shot("86_no_goals"); tap("add_plan"); type("plan_name", "لابتوب"); type("plan_target", "3000"); type("plan_monthly", "500"); type("plan_start", "1000"); shot("87_goal"); tapDown("plan_save"); gone("plan_sheet"); until("a part of the month") { m -> m.dues.any { it.kind == Due.GOAL && it.amount == 500_00L } && m.reached(m.plans[0]) == 1_000_00L }
        tap("part_لابتوب"); until("put in") { it.reached(it.plans[0]) == 1_500_00L }; tap("more_لابتوب"); type("more_amount", "1600"); rule.onNodeWithTag("more_save").assertIsNotEnabled(); type("more_amount", "1500"); tapDown("more_save"); gone("more_sheet"); until("full") { it.share(it.plans[0]) == 1f }; shot("88b_extra"); tapDown("drop_extra_1500"); until("taken back") { it.reached(it.plans[0]) == 1_500_00L }; tapDown("more_لابتوب"); type("more_amount", "1500"); tapDown("more_save"); gone("more_sheet"); until("full again") { it.share(it.plans[0]) == 1f }; shot("88_goal_full")
        aside(); tap("money_back"); tapDown("go_debts"); tap("add_plan"); type("plan_name", "قرض"); type("plan_target", "9000"); type("plan_monthly", "700"); tapDown("plan_save"); gone("plan_sheet"); until("debt") { m -> m.dues.any { it.kind == Due.DEBT && it.amount == 700_00L } }
        tap("edit_plan_قرض"); type("plan_monthly", "900"); tapDown("plan_save"); gone("plan_sheet"); until("its part follows") { m -> m.dues.filter { it.kind == Due.DEBT }.map { it.amount } == listOf(900_00L) }; tap("more_قرض"); type("more_amount", "8500"); tapDown("more_save"); gone("more_sheet"); until("little is left") { m -> m.dues.filter { it.kind == Due.DEBT }.map { it.amount }.sorted() == listOf(500_00L, 8_500_00L) }; tapDown("drop_extra_8500"); until("as before") { m -> m.dues.filter { it.kind == Due.DEBT }.map { it.amount } == listOf(900_00L) }; aside(); tap("edit_plan_قرض"); tapDown("plan_remove"); tap("yes"); until("gone and free again") { m -> m.dues.none { it.kind == Due.DEBT } && m.plansOf(Due.DEBT).isEmpty() }
    }
    @Test fun aLivedMonth() {
        lived(); open("2027-01-05T17:00:00"); see("money"); shot("90_home"); tap("tab_TODAY"); see("today_free"); rule.onNodeWithTag("today_safe").performScrollTo(); shot("90a_first_page"); tap("today_safe"); see("safe"); val b = app.all.value.money; val mo = b.month!!; text("free", money(b.free(mo))); assertEquals("what November left is in it", 660_00, b.carried(mo)); assertEquals(660_00 + 7_950_00 - 1_800_00 - 349_00 - 220_00 - 500_00 - 300_00 - 800_00 - b.spent(mo), b.free(mo))
        tap("safe"); see("line_bills"); shot("91_how"); rule.onNodeWithTag("safe").performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, 60f)) }; rule.waitForIdle(); down("money", .5f); shot("92_home_2"); down("money", .7f); shot("93_home_3"); down("money", .7f); shot("94_home_4")
        rule.onNodeWithTag("money").performTouchInput { swipeDown(startY = height * .1f, endY = height * .95f) }; rule.waitForIdle(); tapDown("go_bills"); see("bills"); shot("95_bills"); tap("money_back"); tapDown("go_goals"); see("goals"); shot("96_goals"); tap("money_back"); tapDown("go_debts"); see("debts"); shot("97_debts"); tap("money_back"); tapDown("go_incomes"); see("incomes"); shot("98_incomes"); tap("edit_month"); see("month_sheet"); shot("98b_month"); type("salary_edit", "8000"); tapDown("month_save"); gone("month_sheet"); until("salary") { it.month?.salary == 8_000_00L }
        tap("money_back"); tapDown("go_months"); see("months"); shot("99_months")
    }
    @Test fun spendingInItsPlaces() {
        lived(); open("2027-01-05T17:00:00"); tapDown("go_spends"); see("spends"); shot("a0_spends"); tap("open_السيارة"); see("item_بنزين"); shot("a1_items"); val was = app.all.value.money.let { it.free(it.month!!) }
        tap("item_بنزين"); see("put_sheet"); type("put_amount", "60"); type("put_note", "فل"); shot("a2_put"); tapDown("put_save"); gone("put_sheet"); until("spent") { m -> m.free(m.month!!) == was - 60_00 && m.spends.last().let { it.item == 40L && it.note == "فل" } }
        aside(); find("spends", "plus_أخرى وعرضية"); tap("plus_أخرى وعرضية"); tap("put_back"); type("put_amount", "100"); rule.onNodeWithTag("put_save").assertIsEnabled(); shot("a3_too_much"); type("put_amount", "20"); tapDown("put_save"); gone("put_sheet"); until("came back") { m -> m.free(m.month!!) == was - 40_00 }
        aside(); find("spends", "open_أخرى وعرضية"); tap("open_أخرى وعرضية"); tapDown("mend_120"); see("mend_sheet"); shot("a4_mend"); type("mend_amount", "100"); tapDown("place_بقالة"); tapDown("mend_save"); gone("mend_sheet"); until("mended and moved") { m -> m.spends.first { it.id == 304L }.let { it.amount == 100_00L && it.category == 2L } && m.spends.size == 28 }
        back("put_sheet"); aside(); find("spends", "add_category"); tap("add_category"); type("category_name", "حيوانات"); type("item_new", "أكل"); tap("item_add"); see("item_name_0"); shot("a5_category"); tapDown("category_save"); gone("category_sheet"); until("a new one, last") { m -> m.categories.last().let { it.name == "حيوانات" && m.items(it).map { i -> i.name } == listOf("أكل") } }
        rule.onNodeWithTag("spends").performScrollToIndex(0); val first = app.all.value.money.categories.map { it.name }.take(2); rule.onNodeWithTag("drag_${first[0]}", true).performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, 40f)); repeat(6) { moveBy(androidx.compose.ui.geometry.Offset(0f, 30f)) }; up() }; until("carried down") { it.categories.map { c -> c.name }.take(2) == first.reversed() }
        find("spends", "edit_مطاعم"); tap("edit_مطاعم"); tapDown("category_remove"); until("hidden, still counted") { m -> m.categories.none { it.name == "مطاعم" } && m.drains(m.month!!).any { it.name == "مطاعم" } }; shot("a6_removed"); aside(); find("spends", "bring_مطاعم"); shot("a7_lost"); rule.onNode(androidx.compose.ui.test.hasText("رجع لك أكثر من اللي صرفت"), useUnmergedTree = true).assertExists(); tap("bring_مطاعم"); until("back") { m -> m.categories.any { it.name == "مطاعم" } }
    }
    /** An income beside the salary: from a ready source, or in his own words. */
    @Test fun anotherIncome() {
        lived(); open("2027-01-05T17:00:00"); val was = app.all.value.money.let { it.free(it.month!!) }; rule.onNodeWithTag("extra_income").performScrollTo(); shot("9a_income_door"); tapDown("extra_income"); see("extra_sheet"); type("income_amount", "30000"); type("income_from", "بيع سيارة"); shot("9b_income"); tapDown("income_save"); gone("extra_sheet")
        until("the car") { m -> m.incomes.any { it.source == "بيع سيارة" && it.amount == 30_000_00L } && m.free(m.month!!) == was + 30_000_00 }; aside(); tapDown("go_incomes"); tap("add_income"); type("income_amount", "200"); type("income_from", "تصميم شعار"); tapDown("income_save"); gone("extra_sheet"); until("in his own words") { m -> m.incomes.any { it.source == "تصميم شعار" } }; aside(); shot("9c_incomes")
    }
    /** Every month is kept by itself, and he takes out the ones he wants. */
    @Test fun monthsToExcel() {
        lived(); open("2027-01-05T17:00:00"); tapDown("export"); see("export_sheet"); rule.onNodeWithTag("export_go").assertIsNotEnabled(); shot("9d_export"); tap("export_1"); rule.onNodeWithTag("export_go").assertIsEnabled(); tap("export_all"); shot("9e_export_all"); rule.onNodeWithText("صدّر شهرين").assertExists(); tap("export_all"); rule.onNodeWithTag("export_go").assertIsNotEnabled()
        val m = app.all.value.money; m.months.forEach { x -> val p = monthPages(m, x).associateBy { it.name }; assertEquals("only its own", m.incomesOf(x).size + 1, p.getValue("الدخل").rows.size); assertEquals(m.spendsOf(x).size, p.getValue("المصاريف").rows.size); java.io.File("build/shots").mkdirs(); java.io.File("build/shots/${x.id}.xlsx").writeBytes(com.imjeex.masar.logic.Xlsx.write(monthPages(m, x))) }
        assertEquals(listOf("راتب نوفمبر 2026", "راتب ديسمبر 2026"), m.months.map(::monthName))
    }
    /** An amount alone is something he wrote: leaving asks about it. */
    /** A letter, a press, and it is kept under the name he uses. */
    @Test fun aNameIsFinishedForHim() {
        lived(); runBlocking { app.dao.putSpends((0..2).map { Spend(600L + it, 2, 1, 0, 12_00, ms("2027-01-02T10:00:00") + it, "بوفيه") }) }; open("2027-01-05T17:00:00"); until("there") { m -> m.spends.count { it.note == "بوفيه" } == 3 }
        rule.onNodeWithTag("quick").performScrollTo(); type("quick", "11 ب"); see("suggest_بوفيه"); shot("h0_suggest"); tap("suggest_بوفيه"); rule.onNodeWithTag("quick").assertTextContains("11 بوفيه "); shot("h1_taken"); tapDown("quick_save"); until("kept") { m -> m.spends.last().let { it.note == "بوفيه" && it.amount == 11_00L && it.category == 1L } }
        type("quick", "بوفبه"); see("suggest_بوفيه"); type("quick", "")
    }
    /** All of it, with its day and hour; he looks for when he paid something last, and sets a day right. */
    @Test fun allHisSpending() {
        lived(); open("2027-01-05T17:00:00"); rule.onNodeWithTag("go_log").performScrollTo(); shot("h2_last"); tap("go_log"); see("log"); shot("h3_log"); find("log", "log_70"); shot("h4_log_before"); rule.onNodeWithTag("log").performScrollToIndex(0)
        type("log_find", "بنزين"); see("log_last"); shot("h5_found"); assertTrue("only those", rule.onAllNodesWithTag("log_302", true).fetchSemanticsNodes().isEmpty()); tap("log_300"); see("mend_sheet"); shot("h6_mend"); tapDown("mend_day"); see("day_ok"); shot("h7_day"); tap("day_ok"); tapDown("mend_time"); see("time_ok"); tap("clock_24"); tap("time_ok"); scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; tap("draft_drop"); gone("mend_sheet"); type("log_find", "لا شي مثله"); see("log_none"); shot("h8_none"); type("log_find", "إيجار"); tap("log_72"); see("paid_sheet"); shot("h9_paid"); tap("paid_save"); gone("paid_sheet")
    }
    /** A spend moved before the salary is the old salary's, and he is told. */
    @Test fun aForgottenSpend() {
        lived(); open("2027-01-05T17:00:00"); val s = app.all.value.money.spends.first { it.id == 302L }; val b = app.all.value.money; val new = b.moved(s, ms("2026-12-20T12:00:00")); app.spend(listOf(new)); until("with the month before") { m -> m.spends.first { it.id == 302L }.month == 1L }
        tapDown("go_log"); type("log_find", "مقاضي"); tap("log_302"); see("mend_sheet"); rule.onAllNodesWithTag("mend_month").assertCountEquals(0); shot("h10_moved")
    }
    @Test fun anAmountIsNotLost() {
        lived(); open("2027-01-05T17:00:00"); tapDown("go_spends"); tap("open_السيارة"); tap("item_بنزين"); see("put_amount"); type("put_amount", "250")
        scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; see("draft_save"); shot("a2b_unsaved"); tap("draft_save"); until("kept") { m -> m.spends.any { it.amount == 250_00L } }
    }
    @Test fun aNewSalary() {
        lived(); open("2027-01-27T16:00:00"); see("salary_late"); shot("b0_late"); tap("salary_late"); see("yes"); shot("b1b_sure"); tap("yes")
        until("a new month with its bills") { m -> m.months.size == 3 && m.month!!.let { x -> x.nextPay == java.time.LocalDate.of(2027, 2, 27).toEpochDay() && m.duesOf(x).map { it.name }.toSet() == setOf("فاتورة زين (من شهر 12)", "تمارا (من شهر 12)", "إيجار", "فاتورة زين", "لابتوب", "سفرة", "قرض السيارة", "قرض السيارة (من شهر 12)") && m.spent(x) == 0L && m.carried(x) == (660_00 + 7_950_00 - 1_800_00 - 500_00 - 878_00).toLong() && m.free(x) == m.carried(x) + 7_500_00 - 349_00 - 220_00 - 1_800_00 - 349_00 - 500_00 - 300_00 - 1_600_00 } }; shot("b2_new"); tap("safe"); see("line_carry"); shot("b2b_how"); tap("line_debts"); see("debts"); shot("b2c_debts"); tap("late_قرض السيارة"); until("paid") { m -> m.reached(m.plans.first { it.id == 62L }) == 6_800_00L && m.lateOf(m.plans.first { it.id == 62L }, m.month!!.id) == 0L }; tap("money_back"); aside(); tapDown("go_months"); see("months"); shot("b2d_months"); tap("money_back"); rule.onNodeWithTag("surplus").performScrollTo(); shot("b2e_where")
        app.undoMonth(); until("as it was") { m -> m.months.size == 2 && m.month?.id == 2L && m.dues.size == 8 }; shot("b3_undone")
    }
    /** A phone that began with the first seven categories. */
    @Test fun theOldCategoriesBecomeTheNew() {
        lived(); runBlocking { app.dao.putSpends(listOf(Spend(600, 2, 7, 0, 40_00, ms("2027-01-04T18:00:00"), "منظفات"), Spend(601, 2, 7, 0, 11_00, ms("2027-01-04T18:00:00"), "كذا"))); val was = app.moneyNow(); app.freshen(); val m = app.moneyNow()
            assertEquals("every riyal stays", was.spent(was.month!!), m.spent(m.month!!)); assertEquals("البيت ومنظفات", m.nameOf(m.spends.first { it.id == 600L }.category, 0)); assertEquals("عرضية", m.nameOf(m.spends.first { it.id == 601L }.category, 0)); assertEquals("the rare is last", "عرضية", m.categories.last().name)
            assertEquals(21, m.categories.size); assertEquals(listOf("مغسلة", "اشتراكات وباقات"), listOf(6L, 5L).map { m.nameOf(it, 0) }); assertEquals("a used one is his", false, m.categories.first { it.name == "البيت ومنظفات" }.example); app.freshen(); assertEquals("once", m, app.moneyNow()) }
        open("2027-01-05T17:00:00"); tapDown("go_spends"); see("spends"); shot("a8_fresh"); tap("edit_قهوة وشاهي"); see("category_sheet"); shot("a9_icons")
    }
    /** Nothing is left, and he spends: the two texts must say the same. */
    @Test fun whenItRunsOut() { lived(); runBlocking { app.dao.putSpends(listOf(Spend(500, 2, 2, 0, 4_000_00, ms("2027-01-04T18:00:00"), "ثلاجة"), Spend(501, 2, 1, 0, 50_00, ms("2027-01-05T16:00:00")))); app.prefs { it } }; open("2027-01-05T17:00:00"); until("gone") { it.free(it.month!!) < 0 }; text("free", "0"); shot("d0_out"); down("money", .5f); shot("d1_out") }
    @Test fun atNight() { lived(); open("2027-01-05T23:00:00"); shot("c0_night"); tapDown("go_log"); shot("h11_log_night"); find("log", "log_302"); tap("log_302"); shot("h12_mend_night"); back("mend_sheet"); rule.onNodeWithTag("log").performScrollToIndex(0); tap("money_back"); see("money"); down("money", .8f); shot("c1_night"); down("money", .7f); shot("c2_night"); rule.onNodeWithTag("money").performTouchInput { swipeDown(startY = height * .1f, endY = height * .95f) }; tapDown("go_spends"); shot("c3_night") }
    @Test @Config(fontScale = 1.5f) fun bigLetters() { lived(); open("2027-01-05T17:00:00"); shot("c4_big"); down("money", .6f); shot("c5_big"); down("money", .6f); shot("c6_big") }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun smallPhone() { lived(); open("2027-01-05T17:00:00"); shot("c7_small"); down("money", .7f); shot("c8_small") }

    /** The phone holds a database of the first stage: the update must leave all of it as it was. */
    @Test fun theUpdateKeepsWhatIsThere() {
        val f = app.getDatabasePath("masar.db").apply { parentFile!!.mkdirs(); delete() }; val o = JSONObject(File("schemas/com.imjeex.masar.data.MasarDb/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            o.getJSONArray("entities").let { a -> repeat(a.length()) { i -> val e = a.getJSONObject(i); val t = e.getString("tableName"); d.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", t)); e.optJSONArray("indices")?.let { x -> repeat(x.length()) { j -> d.execSQL(x.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", t)) } } } }
            o.getJSONArray("setupQueries").let { a -> repeat(a.length()) { d.execSQL(a.getString(it)) } }; d.version = 1
            d.execSQL("INSERT INTO habit VALUES (1,'قراءة','book',0,20800,0)"); d.execSQL("INSERT INTO habit_done VALUES (1,20810)"); d.execSQL("INSERT INTO session VALUES (7,20810,'إكسل',1500,1)"); d.execSQL("INSERT INTO mood VALUES (20810,4,'زين')"); Prefs(true, "مجيد", salary = 7500).rows().filter { it.name != "payday" }.forEach { d.execSQL("INSERT INTO setting VALUES (?,?)", arrayOf(it.name, it.value)) }
        }
        runBlocking {
            assertEquals(listOf(Habit(1, "قراءة", "book", 0, 20800)), app.dao.habitList()); assertEquals(listOf(Done(1, 20810)), app.dao.doneList()); assertEquals(listOf(Session(7, 20810, "إكسل", 1500, true)), app.dao.sessionList()); assertEquals(listOf(Mood(20810, 4, "زين")), app.dao.moodList()); assertEquals(Prefs(true, "مجيد", salary = 7500), app.prefsNow()); assertEquals(Money(), app.moneyNow())
            app.startMonth(7_500_00, emptyList(), 20900).join(); assertEquals(1, app.moneyNow().months.size); val text = app.backup(); val m = app.moneyNow(); app.db.replaceAll(BackupData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())); assertEquals(Money(), app.moneyNow()); app.restore(Backup.read(text)!!); assertEquals(m, app.moneyNow()); assertEquals(1, app.dao.habitList().size)
        }
    }
    /** The figures roll; what is said of them is always the true number, from the first moment. */
    @Test fun numbersRoll() {
        lived(); open("2027-01-05T17:00:00"); see("free"); val a = app.all.value.money; val was = a.free(a.month!!); rule.mainClock.autoAdvance = false
            runBlocking { app.dao.putSpends(listOf(Spend(900, a.month!!.id, 1, 0, 123_00, ms("2027-01-05T16:30:00")))) }; rule.waitUntil(5000) { rule.mainClock.advanceTimeByFrame(); app.all.value.money.let { it.free(it.month!!) } == was - 123_00 }
            repeat(6) { rule.mainClock.advanceTimeByFrame() }; captureScreenRoboImage("build/shots/n1_rolling.png"); rule.mainClock.advanceTimeBy(1500); captureScreenRoboImage("build/shots/n2_rolled.png"); rule.mainClock.autoAdvance = true; text("free", money(was - 123_00))
    }
}
