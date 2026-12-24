package com.imjeex.masar

import android.app.AlarmManager
import android.app.NotificationManager
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.imjeex.masar.data.*
import com.imjeex.masar.logic.Clock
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone

/** The pages of the third stage, used as he would use them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class LifeScreensTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scene: ActivityScenario<MainActivity>
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var now = 0L
    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app) }
    @After fun after() { if (::scene.isInitialized) scene.close(); app.db.close() }
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(Clock.zone).toInstant().toEpochMilli()
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png") }
    private fun see(tag: String) { try { rule.waitUntil(8_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { shot("fail_$tag"); throw AssertionError("not seen: $tag", e) } }
    private fun gone(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun tapDown(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performTextReplacement(s); rule.waitForIdle() }
    private fun aside() { rule.onNodeWithTag("message").performTouchInput { swipeLeft() }; rule.waitForIdle() }
    private fun until(what: String, f: (Life) -> Boolean) { try { rule.waitUntil(10_000) { f(app.all.value.life) } } catch (e: Throwable) { shot("fail_until"); throw AssertionError("$what: ${app.all.value.life}", e) }; rule.waitForIdle() }
    private fun text(tag: String, s: String) = rule.onAllNodesWithTag(tag, true).onFirst().assertTextEquals(s)
    private fun open(at: String, page: String? = null, p: Prefs = Prefs(true, "مجيد", 900, 900, kinds = 2)) { now = ms(at); runBlocking { app.dao.putSettings(p.rows()); app.all.first { it.ready && it.prefs.onboarded } }; scene = ActivityScenario.launch(MainActivity::class.java); if (page != null) { tap("tab_ME"); tapDown("go_$page") } }

    /** Some weeks of a life, on Tuesday 5 January 2027 at six in the evening. */
    private fun lived() = runBlocking {
        val t = day("2027-01-05"); val s = t - 2
        app.dao.putHabits(listOf(Habit(1, "قراءة", "book", 0, t - 30), Habit(2, "مشي", "walk", 1, t - 30))); app.dao.putDone((0L..18L).filter { it % 4 != 3L }.flatMap { listOf(Done(1, t - it), Done(2, t - it)) }); app.dao.putMoods((0L..20L).filter { it % 5 != 4L }.map { Mood(t - it, listOf(4, 5, 3, 4, 2, 4, 1)[(it % 7).toInt()], if (it == 1L) "يوم هادي" else "") })
        app.dao.putSessions((0L..9L).map { Session(1000 + it, t - it, "إكسل", 1500, true) })
        app.dao.putEvents(listOf(Event(1, "نادي", s - 14 + 1, 2, 20 * 60, true, 1), Event(2, "نادي", s - 14 + 3, 2, 20 * 60, true, 1), Event(3, "موعد أسنان", t, 2, 19 * 60, color = 0), Event(4, "غداء مع الأهل", s + 5, 1, 13 * 60 + 30, color = 4), Event(5, "مذاكرة إدارة", s + 1, 0, color = 3), Event(6, "تنظيف البيت", s + 6, 0, color = 6), Event(7, "مكالمة خالد", t + 1, 1, 16 * 60, color = 5)))
        app.dao.putEventsDone(listOf(EventDone(1, s + 1))); app.dao.putFocus(listOf(Focus(1, t, "أخلص درس الإكسل", true), Focus(2, t, "أرتب ملفات الجامعة"), Focus(3, t - 1, "أرد على الإيميل"))); app.dao.putReviews(listOf(Review(s - 7, "مشيت 5 أيام", "ترتيب الغرفة", "أبدأ كتاب جديد")))
        app.dao.putBooks(listOf(Book(1, "العادات الذرية", "جيمس كلير", 320, 118, 1, Book.READING, t - 9), Book(2, "الخيميائي", "باولو كويلو", 190, 190, 0, Book.DONE, t - 40, t - 3), Book(3, "الأب الغني والأب الفقير", "روبرت كيوساكي", 260, 260, 2, Book.DONE, t - 80, t - 20), Book(4, "فن اللامبالاة", "مارك مانسون", 210, 210, 3, Book.DONE, t - 90, t - 30), Book(5, "نظرية الفستق", "فهد الأحمدي", 420, 420, 6, Book.DONE, t - 99, t - 60), Book(6, "قوة الآن", "إيكهارت تول", 230, 0, 5, Book.WANT)))
        app.dao.putReadings((0L..8L).map { Reading(50 + it, 1, t - it, 13) }); app.dao.putJournal(listOf(Journal(t, "بديت اليوم بدري وخلصت الدرس.\nالجو بارد.", "قهوة الصباح", "كلمت أمي", ""), Journal(t - 3, "يوم عادي", "", "", "")))
        app.dao.putPlans(listOf(Plan(60, Due.GOAL, "لابتوب", 5_000_00, 1_500_00, 500_00))); app.dao.putAims(listOf(Aim(1, "أحترف الإكسل", "chart", 0), Aim(2, "لابتوب جديد", "target", 1, 60), Aim(3, "أمشي 5 كيلو", "walk", 2, 0, t - 5))); app.dao.putSteps(listOf(Step(1, 1, "أخلص الكورس", true), Step(2, 1, "أسوي ملف ميزانية", true), Step(3, 1, "أتعلم الجداول المحورية")))
        app.dao.putSleeps((1L..8L).map { val a = ms("2027-01-05T08:10:00") - (it - 1) * 86_400_000L + (it % 3) * 900_000L; Sleep(a, a + 23_000_000L + (it % 4) * 1_500_000L) })
        kotlinx.coroutines.withTimeout(20_000) { app.all.first { it.life.events.size == 7 && it.life.sleeps.size == 8 && it.life.steps.size == 3 && it.life.readings.size == 9 && it.moods.size == 17 } }
    }

    @Test fun theWeek() {
        lived(); open("2027-01-05T18:00:00", "week"); see("week"); shot("e0_week"); tap("cell_4_0"); see("event_sheet"); shot("e1_event"); type("event_title", "تجديد الجواز"); tapDown("event_time"); see("time_ok"); shot("e2_time"); tap("time_ok"); text("event_says", "أذكرك قبله بنص ساعة، ثم 20 دقيقة، ثم 10، ثم دقيقة."); tapDown("event_save"); gone("event_sheet")
        until("kept") { l -> l.events.last().let { it.title == "تجديد الجواز" && it.day == day("2027-01-07") && it.minute == 540 && it.part == 0 } }; val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); rule.waitUntil(5000) { alarm.scheduledAlarms.any { it.triggerAtMs == ms("2027-01-05T18:30:00") } }
        // held, and carried two rows down
        val from = rule.onNodeWithTag("event_تجديد الجواز", true).fetchSemanticsNode().boundsInRoot; val to = rule.onNodeWithTag("cell_6_2", true).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("event_تجديد الجواز", true).performTouchInput { down(center); advanceEventTime(900); val by = to.center - from.center; repeat(5) { moveBy(by / 5f) } }; rule.waitForIdle(); shot("e3_carried"); rule.onNodeWithTag("event_تجديد الجواز", true).performTouchInput { up() }
        until("moved") { l -> l.events.first { it.title == "تجديد الجواز" }.let { it.day == day("2027-01-09") && it.part == 2 && it.minute == 1200 } }; shot("e4_moved"); aside()
        tap("event_نادي"); see("event_sheet"); shot("e5_weekly"); tapDown("event_stop"); gone("event_sheet"); until("stopped") { l -> l.events.count { it.title == "نادي" && it.until > 0 } == 1 }; aside()
        tapDown("review"); see("review_sheet"); type("review_good", "خلصت الدروس"); tapDown("later_مذاكرة إدارة"); until("next week") { l -> l.events.first { it.id == 5L }.day == day("2027-01-11") }; shot("e6_review"); tapDown("review_save"); gone("review_sheet"); until("reviewed") { it.review(day("2027-01-03"))?.good == "خلصت الدروس" }; aside(); rule.onNodeWithTag("look_back").performScrollTo(); shot("e7_reviewed"); tapDown("week_before"); shot("e8_before")
    }
    @Test fun aTimeThatHasPassed() { lived(); open("2027-01-05T22:00:00", "week"); tap("cell_2_1"); type("event_title", "مكالمة"); tapDown("event_time"); tap("time_ok"); text("event_says", "هالوقت راح، وما فيه تذكير له."); shot("e9_passed"); tapDown("event_tomorrow"); text("event_says", "أذكرك قبله بنص ساعة، ثم 20 دقيقة، ثم 10، ثم دقيقة."); tapDown("event_save"); gone("event_sheet"); until("tomorrow") { l -> l.events.last().day == day("2027-01-06") } }
    @Test fun afterMidnight() { lived(); open("2027-01-06T01:00:00"); see("today"); rule.onNodeWithTag("events").performScrollTo(); shot("f4_midnight"); tapDown("did_موعد أسنان"); until("the evening, done after midnight") { l -> EventDone(3, day("2027-01-05")) in l.eventsDone } }
    @Test fun aReminderSaysItsName() {
        lived(); open("2027-01-05T18:00:00"); val nm = shadowOf(app.getSystemService(NotificationManager::class.java)); 
        fun last() = nm.allNotifications.last()
        now = ms("2027-01-05T18:30:01"); runBlocking { app.sayEvents(ms("2027-01-05T18:30:00")) }; assertEquals("موعد أسنان", shadowOf(last()).contentTitle.toString()); assertEquals("بعد 30 دقيقة، الساعة 7:00 م", shadowOf(last()).contentText.toString())
        now = ms("2027-01-05T18:59:02"); runBlocking { app.sayEvents(ms("2027-01-05T18:59:00")) }; assertEquals("one notice, not four", 1, nm.size()); assertEquals("بعد دقيقة، الساعة 7:00 م", shadowOf(last()).contentText.toString())
        now = ms("2027-01-05T19:20:00"); nm.setNotificationsEnabled(true); app.getSystemService(NotificationManager::class.java).cancelAll(); runBlocking { app.sayEvents(ms("2027-01-05T18:59:00")) }; assertEquals("too late is no news", 0, nm.size())
    }
    @Test fun todayWithEverything() {
        lived(); open("2027-01-05T18:00:00"); see("today"); rule.onNodeWithTag("focus").performScrollTo(); shot("f0_today"); tapDown("focus_أرتب ملفات الجامعة"); until("done") { l -> l.focus.first { it.id == 2L }.done }; tapDown("carry_أرد على الإيميل"); until("carried") { l -> l.focusOn(day("2027-01-05")).size == 3 }
        tapDown("did_موعد أسنان"); until("went") { l -> EventDone(3, day("2027-01-05")) in l.eventsDone }; rule.onNodeWithTag("events").performScrollTo(); shot("f1_today"); tapDown("to_week"); see("week"); tap("tab_ME"); see("me"); shot("f2_me"); rule.onNodeWithTag("me").performTouchInput { swipeUp(startY = height * .8f, endY = height * .2f) }; shot("f3_me")
    }
    @Test fun books() {
        lived(); open("2027-01-05T18:00:00", "books"); see("books"); shot("g0_books"); tap("log_العادات الذرية"); see("log_sheet"); tap("log_20"); shot("g1_log"); tapDown("log_save"); gone("log_sheet"); until("read on") { l -> l.books.first { it.id == 1L }.page == 138 && l.readings.sumOf { it.pages } == 137 }; aside()
        tap("log_العادات الذرية"); type("log_page", "130"); tapDown("log_save"); gone("log_sheet"); until("corrected") { l -> l.books.first { it.id == 1L }.page == 130 && l.readings.sumOf { it.pages } == 129 }; aside(); tap("log_العادات الذرية"); tap("log_all"); tapDown("log_save"); gone("log_sheet"); until("finished") { l -> l.books.first { it.id == 1L }.let { it.state == Book.DONE && it.doneDay == day("2027-01-05") } }; see("spine_العادات الذرية"); shot("g2_finished"); aside()
        tap("spine_العادات الذرية"); tapDown("book_again"); type("book_at", "125"); shot("g4_again"); tapDown("book_save"); gone("book_sheet"); until("read again") { l -> l.books.first { it.id == 1L }.let { it.page == 125 && it.state == Book.READING && it.doneDay == 0L } && l.readings.sumOf { it.pages } == 124 }
        rule.onNodeWithTag("books").performScrollToNode(hasTestTag("add_book")); tap("add_book"); type("book_title", "ساق البامبو"); type("book_pages", "٣٩٦"); shot("g3_new"); tapDown("book_save"); gone("book_sheet"); until("new") { l -> l.books.last().let { it.pages == 396 && it.state == Book.READING } }
    }
    @Test fun diary() {
        lived(); open("2027-01-05T18:00:00", "diary"); see("diary"); shot("h0_diary"); type("good_3", "نمت زين"); until("good") { it.journalOn(day("2027-01-05"))?.good3 == "نمت زين" }; rule.onNodeWithTag("diary_text").performScrollTo(); shot("h1_diary"); rule.onNodeWithTag("diary").performTouchInput { swipeDown(startY = height * .1f, endY = height * .95f) }; tapDown("day_1"); type("diary_text", "كتبتها بعدين"); until("another day") { it.journalOn(day("2027-01-01"))?.text == "كتبتها بعدين" }; type("diary_text", ""); until("nothing written, nothing kept") { it.journalOn(day("2027-01-01")) == null }
        tapDown("month_before"); see("month_mood"); shot("h2_december"); assertEquals("written days stay", 2, app.all.value.life.journal.size)
    }
    @Test fun aims() {
        lived(); open("2027-01-05T18:00:00", "aims"); see("aims"); shot("i0_aims"); tap("aim_أحترف الإكسل"); see("aim_open"); shot("i1_open"); tapDown("step_أتعلم الجداول المحورية"); until("all steps") { l -> l.steps.all { it.done } }; tapDown("aim_done"); gone("aim_open"); until("reached") { l -> l.aims.first { it.id == 1L }.doneDay == day("2027-01-05") }; aside()
        rule.onNodeWithTag("aims").performScrollToNode(hasTestTag("add_aim")); tap("add_aim"); type("aim_title", "وظيفة تحليل بيانات"); type("step_new", "أحدّث السيرة"); tapDown("step_add"); type("step_new", "أقدّم على 5 وظائف"); shot("i2_new"); tapDown("aim_save"); gone("aim_sheet"); until("both steps") { l -> l.aims.last().title == "وظيفة تحليل بيانات" && l.stepsOf(l.aims.last()).size == 2 }
    }
    @Test fun care() {
        lived(); open("2027-01-05T18:00:00", "care"); see("care"); shot("j0_care"); rule.onNodeWithTag("sleep_week").performScrollTo(); shot("j1_sleep"); tapDown("sleep_now"); rule.waitUntil(5000) { app.all.value.prefs.asleepAt == now }; see("woke"); shot("j2_asleep"); now += 7 * 3_600_000L; tapDown("woke"); until("slept") { l -> l.sleeps.last().minutes == 420 }; assertEquals(0L, app.all.value.prefs.asleepAt)
        tapDown("sleep_add"); see("sleep_sheet"); shot("j3_add"); tapDown("sleep_save"); gone("sleep_sheet"); until("added") { it.sleeps.size >= 9 }
    }
    @Test fun year() { lived(); open("2027-01-05T18:00:00", "year"); see("year"); shot("k0_year"); rule.onNodeWithTag("year_slider").performTouchInput { click(Offset(width * .06f, centerY)) }; rule.waitForIdle(); shot("k1_end"); text("year_says", "لو كملت على نفس مشيك"); rule.onNodeWithTag("badges").performScrollTo(); shot("k2_badges"); tapDown("year_today") }
    @Test fun views() {
        lived(); open("2027-01-05T12:00:00"); tap("tab_ME"); tapDown("set_view"); see("view"); shot("l0_views"); rule.onNodeWithTag("view").performScrollToNode(hasTestTag("view_5"))
        for (i in listOf(5, 1, 3, 2, 4)) { rule.onNodeWithTag("view").performScrollToNode(hasTestTag("view_$i")); tap("view_$i"); rule.waitUntil(5000) { app.all.value.prefs.scene == i }; tap("tab_TODAY"); see("view_line"); shot("l$i"); tap("tab_ME"); see("view") }
    }
    @Test fun nothingYet() { open("2027-01-05T18:00:00"); rule.onNodeWithTag("events").performScrollTo(); shot("m0_today"); tap("tab_ME"); listOf("week", "books", "aims", "care", "year", "diary").forEach { see("me"); tapDown("go_$it"); see(it); shot("m_$it"); tap("money_back") } }
    @Test fun atNight() { lived(); open("2027-01-05T22:00:00"); tap("tab_ME"); shot("n0_me"); listOf("week", "books", "aims", "year", "diary").forEach { see("me"); tapDown("go_$it"); see(it); shot("n_$it"); tap("money_back") } }
    @Test @Config(fontScale = 1.5f) fun bigLetters() { lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); shot("o0_me"); listOf("week", "books", "aims", "care", "year").forEach { see("me"); tapDown("go_$it"); see(it); shot("o_$it"); tap("money_back") } }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun smallPhone() { lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); listOf("week", "books", "diary", "aims").forEach { see("me"); tapDown("go_$it"); see(it); shot("p_$it"); tap("money_back") } }

    /** From the second stage, as it is on his phone now. */
    @Test fun theUpdateKeepsHisMoney() {
        val f = app.getDatabasePath("masar.db").apply { parentFile!!.mkdirs(); delete() }; val o = JSONObject(File("schemas/com.imjeex.masar.data.MasarDb/2.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            o.getJSONArray("entities").let { a -> repeat(a.length()) { i -> val e = a.getJSONObject(i); val t = e.getString("tableName"); d.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", t)); e.optJSONArray("indices")?.let { x -> repeat(x.length()) { j -> d.execSQL(x.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", t)) } } } }
            o.getJSONArray("setupQueries").let { a -> repeat(a.length()) { d.execSQL(a.getString(it)) } }; d.version = 2
            d.execSQL("INSERT INTO money_month VALUES (1,5,25000,20814,NULL)"); d.execSQL("INSERT INTO money_category VALUES (3,'قهوة وشاهي','coffee',2,2,0,0)"); d.execSQL("INSERT INTO money_spend VALUES (9,1,3,0,1500,6,'قهوة')"); d.execSQL("INSERT INTO mood VALUES (20810,4,'زين')")
        }
        runBlocking { val m = app.moneyNow(); assertEquals(listOf(Month(1, 5, 250_00, 20814)), m.months); assertEquals(listOf(Spend(9, 1, 3, 0, 15_00, 6, "قهوة")), m.spends); assertEquals(1, m.everyCategory.size); assertEquals(listOf(Mood(20810, 4, "زين")), app.dao.moodList()); assertEquals(Life(), app.lifeNow())
            app.saveBook(Book(1, "ك", "", 10, 0, 0, 1)).join(); val text = app.backup(); val l = app.lifeNow(); app.dropBook(l.books[0]).join(); app.restore(Backup.read(text)!!); assertEquals(l, app.lifeNow()); assertEquals(m.spends, app.moneyNow().spends) }
    }
}
