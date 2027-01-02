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
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone
import kotlin.math.roundToInt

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
    @Before fun before() { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")); Live.moving = false; Live.at = 4.6f; Clock.now = { now }; Art.get(app); RingService.now.value = emptyList() }
    @After fun after() { if (::scene.isInitialized) scene.close(); app.end() }
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(Clock.zone).toInstant().toEpochMilli()
    private fun day(s: String) = LocalDate.parse(s).toEpochDay()
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(250); rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png"); rule.oneLine(name) }
    private fun see(tag: String) { try { rule.waitUntil(8_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { shot("fail_$tag"); throw AssertionError("not seen: $tag", e) } }
    private fun gone(tag: String) { rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isEmpty() } }
    private fun tap(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performClick(); rule.waitForIdle() }
    private fun tapDown(tag: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    private fun type(tag: String, s: String) { see(tag); rule.onAllNodesWithTag(tag, true).onFirst().performScrollTo().performTextReplacement(s); rule.waitForIdle() }
    private fun aside() { rule.onNodeWithTag("message").performTouchInput { swipeLeft() }; rule.waitForIdle() }
    private fun until(what: String, f: (Life) -> Boolean) { try { rule.waitUntil(10_000) { runCatching { f(app.all.value.life) }.getOrDefault(false) } } catch (e: Throwable) { shot("fail_until"); throw AssertionError("$what: ${app.all.value.life}", e) }; rule.waitForIdle() }
    /** What he earned comes before him, and goes when he has seen it. */
    private fun prize(title: String, name: String) { see("prize"); text("prize_title", title); shot(name); tap("prize_ok"); rule.waitUntil(5000) { rule.onAllNodes(hasTestTag("prize_title") and hasText(title), true).fetchSemanticsNodes().isEmpty() } }
    private fun text(tag: String, s: String) = rule.onAllNodesWithTag(tag, true).onFirst().assertTextEquals(s)
    private fun open(at: String, page: String? = null, p: Prefs = Prefs(true, "مجيد", 900, 900, kinds = 2, ver = 4)) { now = ms(at); runBlocking { app.dao.putSettings(p.rows()); app.all.first { it.ready && it.prefs.onboarded } }; scene = ActivityScenario.launch(MainActivity::class.java); if (page != null) go(page) }
    private fun go(page: String) { if (page == "books") tap("tab_BOOKS") else { tap("tab_ME"); if (rule.onAllNodesWithTag("me", true).fetchSemanticsNodes().isEmpty()) tap("tab_ME"); tapDown("go_$page") }; see(page) }
    /** The hour and the minute, typed into the dialog. */
    private fun setClock(h: Int, m: Int) { see("time_ok"); typeClock(h, m); tap("time_ok") }
    /** The hour is typed on the left, the minutes on the right. */
    private fun typeClock(h: Int, m: Int) {
        val f = rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()) and hasTestTag("event_title").not())
        fun at(right: Boolean): Int { val l = f.fetchSemanticsNodes().map { it.boundsInRoot.left }; return l.indexOf(if (right) l.max() else l.min()) }
        f[at(false)].performTextReplacement("$h"); rule.waitForIdle(); f[at(true)].performTextReplacement("%02d".format(m)); rule.waitForIdle()
    }
    private fun leave(page: String) { if (page != "books") tap("money_back") }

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
        app.dao.putCourses(listOf(Course(1, "إكسل", "chart", 60, t - 9, t - 9), Course(2, "إنجليزي", "language", 0, t - 9, t - 9), Course(3, "الدبلوم", "study", 0, t - 9, t - 9))); app.dao.putSleeps((1L..8L).map { val a = ms("2027-01-05T08:10:00") - (it - 1) * 86_400_000L + (it % 3) * 900_000L; Sleep(a, a + 23_000_000L + (it % 4) * 1_500_000L) })
        kotlinx.coroutines.withTimeout(20_000) { app.all.first { it.life.events.size == 7 && it.life.sleeps.size == 8 && it.life.steps.size == 3 && it.life.readings.size == 9 && it.moods.size == 17 } }
    }

    @Test fun theWeek() {
        lived(); open("2027-01-05T18:00:00", "week"); see("week"); shot("e0_week"); tap("cell_4"); see("event_sheet"); shot("e1_event"); text("event_needs", "باقي: اسم الموعد والساعة"); type("event_title", "تجديد الجواز"); text("event_needs", "باقي: الساعة"); tapDown("event_time"); see("time_ok"); shot("e2_time"); tap("time_ok"); text("event_says", "أنبّهك الساعة 7:00 م، وقبلها بـ30 دقيقة."); tapDown("before_2"); text("event_says", "أنبّهك الساعة 7:00 م، وقبلها بـ30 و15 دقيقة."); tapDown("before_1"); tapDown("before_2"); text("event_says", "أنبّهك الساعة 7:00 م."); tapDown("event_alarm_true"); text("event_says", "يرن لين توقفه، الساعة 7:00 م."); shot("e2d_alarm"); tapDown("event_alarm_false"); tapDown("before_1"); shot("e2e_short"); tapDown("event_save"); gone("event_sheet")
        until("kept") { l -> l.events.last().let { it.title == "تجديد الجواز" && it.day == day("2027-01-07") && it.minute == 1140 && it.part == 2 } }; val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); rule.waitUntil(5000) { alarm.scheduledAlarms.any { it.triggerAtMs == ms("2027-01-05T18:30:00") } }
        // held, and carried two rows down
        val from = rule.onNodeWithTag("event_تجديد الجواز", true).fetchSemanticsNode().boundsInRoot; val to = rule.onNodeWithTag("cell_6", true).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("event_تجديد الجواز", true).performTouchInput { down(center); advanceEventTime(900); val by = to.center - from.center; repeat(5) { moveBy(by / 5f) } }; rule.waitForIdle(); shot("e3_carried"); rule.onNodeWithTag("event_تجديد الجواز", true).performTouchInput { up() }
        until("moved") { l -> l.events.first { it.title == "تجديد الجواز" }.let { it.day == day("2027-01-09") && it.part == 2 && it.minute == 1140 } }; shot("e4_moved"); aside()
        tap("event_نادي"); see("event_sheet"); shot("e5_weekly"); tapDown("event_stop"); gone("event_sheet"); until("stopped") { l -> l.events.count { it.title == "نادي" && it.until > 0 } == 1 }; aside()
        tapDown("review"); see("review_sheet"); type("review_good", "خلصت الدروس"); tapDown("later_مذاكرة إدارة"); until("next week") { l -> l.events.first { it.id == 5L }.day == day("2027-01-11") }; shot("e6_review"); tapDown("review_save"); gone("review_sheet"); until("reviewed") { it.review(day("2027-01-03"))?.good == "خلصت الدروس" }; aside(); rule.onNodeWithTag("look_back").performScrollTo(); shot("e7_reviewed"); tapDown("week_before"); shot("e8_before")
    }
    /** The day's own name adds to it, however full it is. The hour he typed stays when he changes how hours are said. */
    @Test fun theNameOfADayAddsToIt() {
        lived(); open("2027-01-05T18:00:00", "week"); see("week"); tap("name_4"); see("event_sheet"); type("event_title", "عشاء"); tapDown("event_time"); see("time_ok"); typeClock(7, 45); shot("e2a_hours"); tap("clock_24"); shot("e2b_hours"); tap("time_ok"); tapDown("event_save"); gone("event_sheet")
        until("a quarter to eight") { l -> l.events.any { it.title == "عشاء" && it.day == day("2027-01-07") && it.minute == 19 * 60 + 45 } }; aside()
        // from a week that has passed, what repeats begins at its next time
        repeat(3) { tap("week_before") }; tap("name_1"); type("event_title", "سباحة"); tapDown("event_weekly"); tapDown("weekday_3"); shot("e2c_weekly"); tapDown("event_time"); tap("time_ok"); tapDown("event_save"); gone("event_sheet"); until("from Wednesday on, and every Monday") { l -> l.events.first { it.title == "سباحة" }.let { it.day == day("2027-01-06") && it.on(day("2027-01-11")) && it.on(day("2027-01-13")) && !it.on(day("2027-01-12")) } }; aside()
        // opened again it shows both, and one is taken off
        tap("to_now"); tap("event_سباحة"); see("event_sheet"); text("event_when", "كل اثنين وأربعاء."); tapDown("weekday_1"); text("event_when", "كل أربعاء."); tapDown("event_save"); gone("event_sheet"); until("Wednesdays only") { l -> l.events.filter { it.title == "سباحة" }.let { x -> x.any { it.on(day("2027-01-13")) } && x.none { it.on(day("2027-01-11")) } } }
    }
    /** Twenty minutes from now: a reminder half an hour before it cannot be chosen. */
    @Test fun aReminderThatIsOver() { lived(); open("2027-01-05T18:00:00", "week"); tap("cell_2"); type("event_title", "مكالمة"); tapDown("event_time"); setClock(6, 20); text("event_says", "أنبّهك الساعة 6:20 م."); rule.onNodeWithTag("before_1").assertIsNotEnabled().assertIsNotSelected(); rule.onNodeWithTag("before_2").assertIsEnabled(); shot("e9b_over") }
    @Test fun aTimeThatHasPassed() { lived(); open("2027-01-05T22:00:00", "week"); tap("cell_2"); type("event_title", "مكالمة"); tapDown("event_time"); setClock(9, 0); text("event_says", "هالوقت راح، وما فيه تذكير له."); shot("e9_passed"); tapDown("event_tomorrow"); text("event_says", "أنبّهك الساعة 9:00 م، وقبلها بـ30 دقيقة."); tapDown("event_save"); gone("event_sheet"); until("tomorrow") { l -> l.events.last().day == day("2027-01-06") } }
    @Test fun afterMidnight() { lived(); open("2027-01-06T01:00:00"); see("today"); rule.onNodeWithTag("events").performScrollTo(); shot("f4_midnight"); tapDown("did_موعد أسنان"); until("the evening, done after midnight") { l -> EventDone(3, day("2027-01-05")) in l.eventsDone } }
    private fun saying(i: Int, name: String) { if (::scene.isInitialized) scene.close(); open(LocalDate.of(2027, 1, 1).plusDays(i.toLong()).toString() + "T16:20:00"); see("saying"); rule.onNodeWithTag("saying").performScrollTo(); shot(name) }
    @Test fun aSayingForEachDay() {
        val all = Sayings.all(app); val first = day("2027-01-01"); val letters = Regex("[\u0621-\u0652 ،.:؟!]+")
        val n = all.size; assertTrue("about half a year of them at least", n >= 170); assertEquals("every one can be read aloud by anyone", emptyList<String>(), all.flatMap { it.halves }.filter { h -> h.count { it in '\u064B'..'\u0652' } * 4 < h.count { it in '\u0621'..'\u064A' } }); assertEquals("none comes twice until all have come", n, (0L until n).map { Sayings.of(app, first + it).halves }.toSet().size); assertEquals(Sayings.of(app, first), Sayings.of(app, first + n)); Sayings.of(app, first - 7)
        all.forEach { s -> val w = s.halves.joinToString(" "); assertTrue(w, s.halves.size <= 2 && w.count { it !in '\u064B'..'\u0652' } in 8..110 && s.by.length in 3..40 && s.book.length in 3..40 && (s.halves + s.by + s.book).all { it == it.trim() && letters.matches(it) }) }
        all.zipWithNext().forEach { (a, b) -> assertTrue("${a.by} two days running", a.by != b.by) }
        saying(0, "s0_first"); saying(all.indices.maxBy { all[it].halves.sumOf { h -> h.length } }, "s1_long"); saying(all.indices.filter { all[it].halves.size == 2 }.maxBy { all[it].halves.maxOf { h -> h.length } }, "s2_verse"); saying(all.indices.minBy { all[it].halves[0].length }, "s3_short")
    }
    @Test @Config(fontScale = 1.5f) fun aSayingInBigLetters() { val all = Sayings.all(app); saying(all.indices.maxBy { all[it].halves.sumOf { h -> h.length } }, "s4_big"); saying(all.indices.filter { all[it].halves.size == 2 }.maxBy { all[it].halves.maxOf { h -> h.length } }, "s5_big_verse") }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun aSayingOnASmallPhone() { val all = Sayings.all(app); saying(all.indices.maxBy { all[it].halves.sumOf { h -> h.length } }, "s6_small"); saying(all.indices.filter { all[it].halves.size == 2 }.maxBy { all[it].halves.maxOf { h -> h.length } }, "s7_small_verse") }
    @Test fun aReminderSaysItsName() {
        lived(); open("2027-01-05T18:00:00"); val nm = shadowOf(app.getSystemService(NotificationManager::class.java)); 
        fun last() = nm.allNotifications.last()
        now = ms("2027-01-05T18:30:01"); runBlocking { app.sayEvents(ms("2027-01-05T18:30:00")) }; assertEquals("موعد أسنان", shadowOf(last()).contentTitle.toString()); assertEquals("بعد 30 دقيقة، الساعة 7:00 م", shadowOf(last()).contentText.toString())
        now = ms("2027-01-05T19:00:01"); runBlocking { app.sayEvents(ms("2027-01-05T19:00:00")) }; assertEquals("one notice, not two", 1, nm.size()); assertEquals("بدأ الحين، الساعة 7:00 م", shadowOf(last()).contentText.toString())
        app.getSystemService(NotificationManager::class.java).cancelAll(); now = ms("2027-01-05T19:20:00"); runBlocking { app.back().join() }; assertEquals("told once", 0, nm.size())
    }
    /** As he did it: at 8:44 an appointment for 8:45, and the phone locked. It is told at 8:45. */
    @Test fun setAMinuteBefore() {
        lived(); open("2027-01-05T20:44:20"); val nm = app.getSystemService(NotificationManager::class.java); val s = shadowOf(nm); val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); val at = ms("2027-01-05T20:45:00"); val e = Event(40, "تجربة", day("2027-01-05"), 2, 20 * 60 + 45)
        runBlocking { app.saveEvent(e).join() }; assertTrue("the phone is to wake at its time", alarm.scheduledAlarms.any { it.triggerAtMs == at }); now = at + 900; runBlocking { app.sayEvents(at, now) }; assertEquals("تجربة" to "بدأ الحين، الساعة 8:45 م", s.allNotifications.last().let { shadowOf(it).contentTitle.toString() to shadowOf(it).contentText.toString() }); assertTrue(nm.getNotificationChannel(s.allNotifications.last().channelId).let { it.importance == NotificationManager.IMPORTANCE_HIGH && it.shouldVibrate() && it.sound != null })
        nm.cancelAll(); now = ms("2027-01-05T20:50:00"); runBlocking { app.saveEvent(e.copy(id = 41, title = "فات", minute = 20 * 60 + 40)).join(); app.back().join() }; assertEquals("written down after it began, it is no news", 0, s.size())
        // the phone was off, or had closed the app for good
        runBlocking { app.saveEvent(e.copy(id = 42, title = "وهو مقفول", minute = 21 * 60)).join() }; now = ms("2027-01-05T21:12:00"); runBlocking { app.rearm() }; assertEquals("وهو مقفول" to "بدأ الساعة 9:00 م", s.allNotifications.last().let { shadowOf(it).contentTitle.toString() to shadowOf(it).contentText.toString() })
        rule.waitUntil(5000) { app.all.value.life.events.any { it.id == 42L } }; if (::scene.isInitialized) scene.close(); open("2027-01-05T21:12:00"); see("events"); rule.onNodeWithTag("events").performScrollTo(); text("at_وهو مقفول", "بدأ 9:00 م"); shot("f5_begun")
    }
    /** An alarm rings by itself and not as a notice, and both answers end it. */
    @Test fun anAlarmRingsUntilHeAnswers() {
        lived(); open("2027-01-05T18:00:00"); val s = shadowOf(app.getSystemService(NotificationManager::class.java)); val at = ms("2027-01-05T19:00:00"); val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); runBlocking { app.saveEvent(app.dao.eventList().first { it.id == 3L }.copy(alarm = true)).join() }
        now = ms("2027-01-05T18:30:00"); runBlocking { app.sayEvents(now, now) }; assertEquals("half an hour before it is a notice", "بعد 30 دقيقة، الساعة 7:00 م", shadowOf(s.allNotifications.last()).contentText.toString()); app.getSystemService(NotificationManager::class.java).cancelAll()
        now = at; runBlocking { app.sayEvents(at, at) }; assertEquals(listOf(3L), RingService.now.value.map { it.event.id }); assertEquals(0, s.size()); runBlocking { app.answer(LATER, 3, at).join() }; assertTrue(RingService.now.value.isEmpty()); assertTrue(alarm.scheduledAlarms.any { it.triggerAtMs == at + 600_000 })
        now = at + 600_000; runBlocking { app.sayEvents(now, now) }; assertEquals("and again", 1, RingService.now.value.size); runBlocking { app.answer(STOP, 3, at).join() }; assertTrue(RingService.now.value.isEmpty()); assertTrue("stopping is not doing", runBlocking { app.dao.eventDoneList() }.none { it.event == 3L })
        now = at + 20 * 60_000; app.tellBegun(app.all.value.life.events.first { it.id == 3L }, at); assertEquals("nobody answered", "بدأ الساعة 7:00 م", shadowOf(s.allNotifications.last()).contentText.toString())
    }
    @Test fun theRingingPage() {
        now = ms("2027-01-05T20:45:00"); val e = Event(1, "موعد أسنان", day("2027-01-05"), 2, 20 * 60 + 45); RingService.now.value = listOf(RingService.Ring(e, now)); val s = ActivityScenario.launch(RingActivity::class.java)
        see("ringing"); shot("t0_ringing"); tap("ring_stop"); rule.waitUntil(5000) { RingService.now.value.isEmpty() }; s.close()
    }
    @Test fun todayWithEverything() {
        lived(); open("2027-01-05T18:00:00"); see("today"); see("events"); gone("focus"); assertEquals("his old tasks are still his", 3, app.all.value.life.focus.size)
        tapDown("did_موعد أسنان"); until("went") { l -> EventDone(3, day("2027-01-05")) in l.eventsDone }; rule.onNodeWithTag("events").performScrollTo(); shot("f1_today"); tapDown("to_week"); see("week"); tap("tab_ME"); see("me"); shot("f2_me"); rule.onNodeWithTag("me").performTouchInput { swipeUp(startY = height * .8f, endY = height * .2f) }; shot("f3_me")
    }
    @Test fun diary() {
        lived(); open("2027-01-05T18:00:00", "diary"); see("diary"); see("past_goods"); see("past_mood"); listOf("good_1", "face_0").forEach { assertTrue("$it is on the first page only", rule.onAllNodesWithTag(it, true).fetchSemanticsNodes().isEmpty()) }; shot("h0_diary"); rule.onNodeWithTag("diary_text").performScrollTo(); shot("h1_diary"); rule.onNodeWithTag("day_record").performScrollTo(); shot("h1b_record")
        // a day that has passed is read, not written
        runBlocking { app.saveJournal(Journal(day("2027-01-04"), "يوم طويل بس مر.", "خلصت بدري", "الجو حلو", "")).join() }; tapDown("day_4"); see("past_goods"); see("past_mood"); see("did_HABIT"); listOf("good_1", "diary_text", "face_0").forEach { assertTrue(it, rule.onAllNodesWithTag(it, true).fetchSemanticsNodes().isEmpty()) }; shot("h1c_past"); rule.onNodeWithTag("day_record").performScrollTo(); shot("h1d_past")
        runBlocking { app.saveJournal(Journal(day("2027-01-04"))).join() }; runBlocking { app.saveJournal(Journal(day("2027-01-05"), "سطر")).join() }; tapDown("day_5"); see("from_today"); shot("h1e_none"); type("diary_text", ""); until("nothing written, nothing kept") { it.journalOn(day("2027-01-05")) == null }; type("diary_text", "رجعت")
        tapDown("month_before"); see("month_mood"); shot("h2_december"); assertEquals("written days stay", 2, app.all.value.life.journal.size)
    }
    @Test fun aims() {
        lived(); open("2027-01-05T18:00:00", "aims"); see("aims"); shot("i0_aims"); tap("aim_أحترف الإكسل"); see("aim_open"); shot("i1_open"); tapDown("step_أتعلم الجداول المحورية"); until("all steps") { l -> l.steps.all { it.done } }; tapDown("aim_done"); gone("aim_open"); until("reached") { l -> l.aims.first { it.id == 1L }.doneDay == day("2027-01-05") }; aside()
        rule.onNodeWithTag("aims").performScrollToNode(hasTestTag("add_aim")); tap("add_aim"); type("aim_title", "وظيفة تحليل بيانات"); type("step_new", "أحدّث السيرة"); tapDown("step_add"); type("step_new", "أقدّم على 5 وظائف"); shot("i2_new"); tapDown("aim_save"); gone("aim_sheet"); until("both steps") { l -> l.aims.last().title == "وظيفة تحليل بيانات" && l.stepsOf(l.aims.last()).size == 2 }
    }
    /** Breathing, and nothing else; what he wrote of his sleep before is still there. */
    @Test fun care() {
        lived(); open("2027-01-05T18:00:00", "care"); see("care"); shot("j0_care"); listOf("sleep_week", "sleep_now", "sleep_add").forEach { gone(it) }; assertEquals(0, rule.onAllNodesWithText("نوم", substring = true).fetchSemanticsNodes().size); assertEquals(8, app.all.value.life.sleeps.size)
    }
    /** The sign follows the name while he writes it, one he picked stays, and the old cap is given to diplomas only. */
    @Test fun theSignOfASubject() {
        runBlocking { val t = day("2027-01-05"); app.dao.putCourses(listOf("تحليل البيانات" to "study", "رياضة" to "study", "الدبلوم" to "study", "سوالف" to "study", "إكسل" to "gym").mapIndexed { i, (n, k) -> Course(i + 1L, n, k, 0, t, t) }) }
        open("2027-01-05T18:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 9)); rule.waitUntil(8000) { app.all.value.prefs.ver == 11 }; assertEquals(listOf("chart", "gym", "study", "idea", "gym"), app.all.value.courses.map { it.icon })
        tap("tab_LEARN"); tapDown("new_field"); type("field_name", "تصوير"); see("sign_camera"); type("field_name", "تصوير وطبخ"); type("field_name", "محاسبة"); see("sign_calc"); shot("q0_sign"); tapDown("signs"); shot("q1_signs"); tapDown("pick_music"); see("sign_music"); type("field_name", "كيمياء"); see("sign_music"); tapDown("field_save"); gone("field_sheet"); until("kept") { true }; rule.waitUntil(8000) { app.all.value.courses.last().let { it.name == "كيمياء" && it.icon == "music" } }
    }
    /** Seven columns with the time of each day, and under them the time of each subject, with no bar that says one of them is the most there can be. */
    @Test fun sevenDays() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_LEARN"); see("learn"); rule.onNodeWithTag("seven_days").performScrollTo(); shot("q2_seven"); rule.onNodeWithTag("seven_days").onChildren().assertCountEquals(7)
    }
    /** Each thing begun anew by itself: it goes, what is counted from it does not come back, the rest stays as he saw it, and all of it can be taken back. */
    @Test fun beginAnew() {
        lived(); val t = day("2027-01-05"); runBlocking { app.dao.putHabits(listOf(Habit(1, "قراءة", "book", 0, t - 40))); app.dao.putDone((0L..9L).map { Done(1, t - it) }); app.dao.putCourses(listOf(Course(9, "ووردبريس", "code", 5, t - 30, t - 30, doneDay = t - 2))); app.dao.putSessions((0L..29L).map { Session(9000 + it, t - it, "إنجليزي", 1500, true) }) }
        open("2027-01-05T18:00:00"); rule.waitUntil(8000) { app.all.value.prefs.medals != null }
        fun all() = app.all.value
        fun medals() = earned(all()).filter { !it.startsWith("tree:") }.toSet()
        fun wait(what: String, f: () -> Boolean) { try { rule.waitUntil(10_000) { f() } } catch (e: Throwable) { throw AssertionError("$what: ${all().prefs.base}, tree ${all().grove}, ${medals()}", e) }; rule.waitForIdle() }
        val days = all().activeDays; val tree = all().grove.total; val had = medals(); val candles = all().sessions.count { it.candle }; assertTrue(had.toString(), "candle:25" in had && "habit:1:7" in had && "of:9" in had && tree > 5)
        tap("tab_ME"); tapDown("anew"); see("anew_sheet"); shot("q3_anew"); rule.onNodeWithTag("anew_go").assertIsNotEnabled(); tapDown("anew_MEDALS"); tapDown("anew_go"); see("yes"); shot("q4_sure"); tap("yes"); gone("anew_sheet")
        wait("medals gone, and only they") { medals().isEmpty() && kotlin.math.abs(all().grove.total - tree) < .001 && all().activeDays == days && all().sessions.count { it.candle } == candles && all().courses.any { it.id == 9L && it.finished } }
        runBlocking { app.dao.putSessions(listOf(Session(9900, t, "إنجليزي", 1500, true))) }; wait("a new candle is the first again") { "candle:1" in medals() && "candle:25" !in medals() }; prizes()
        // the candles alone: the tree and the days stay as they were
        runBlocking { app.beginAnew(setOf(Anew.CANDLES)) }; wait("no candles") { all().sessions.isEmpty() && kotlin.math.abs(all().grove.total - tree) < .001 && all().activeDays == days && "candle:1" in medals() }
        runBlocking { app.beginAnew(setOf(Anew.TREE, Anew.DAYS)) }; wait("a seed, and no day") { all().grove.total < .001 && all().activeDays == 0 && all().done.isEmpty() }
        runBlocking { app.beginAnew(setOf(Anew.COURSES, Anew.PLACES, Anew.MARKS, Anew.MOODS, Anew.DIARY)) }; wait("back to learning, books at their beginning") { val l = all().life; all().learning.any { it.id == 9L } && l.books.isNotEmpty() && l.books.all { it.page == 0 && it.state == Book.WANT && it.nail == null } && l.readings.isEmpty() && l.marks.isEmpty() && l.words.isEmpty() && all().moods.isEmpty() && l.journal.isEmpty() }
        assertEquals("what he set up is his", listOf(2, 7, 3), listOf(all().habits.size, all().life.events.size, all().life.steps.size)); tapDown("anew"); see("anew_sheet"); shot("q5_little"); scene.onActivity { (org.robolectric.shadows.ShadowDialog.getShownDialogs().last { it.isShowing } as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed() }; gone("anew_sheet"); tapDown("take_back"); see("yes"); shot("q6_back"); tap("yes"); wait("as before the last time") { all().life.books.any { it.page > 0 } && all().moods.isNotEmpty() && all().life.journal.isNotEmpty() && all().courses.any { it.finished } }; gone("take_back")
    }
    @Test fun hisTree() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); see("me"); tap("go_tree"); see("tree"); text("shape_name", "نبتة"); shot("k0_tree"); rule.onNodeWithTag("tree_slider").performTouchInput { click(Offset(width * .06f, centerY)) }; rule.waitForIdle(); text("shape_name", "عرعرة معمّرة"); text("tree_says", "تصير كذا بعد 237 يوم كامل"); shot("k1_end"); tapDown("tree_now"); text("shape_name", "نبتة")
        // a whole tree, and a seed beside it
        runBlocking { app.dao.putSessions((10L..259L).flatMap { b -> val d = day("2027-01-05") - b; listOf(Session(5000 + b * 3, d, "إكسل", 1500, true)) }); app.dao.putCourses(listOf(Course(1, "إكسل", "chart", 60, day("2027-01-05") - 300, day("2027-01-05") - 300))) }; prizes(); see("grove"); tapDown("tree_now"); rule.onNodeWithTag("tree").performTouchInput { swipeDown(startY = height * .2f, endY = height * .9f) }; shot("k2_two_trees"); rule.onNodeWithTag("grove").performScrollTo(); shot("k3_grove")
    }
    private fun prizes() { see("prize"); var i = 0; while (app.all.value.let { a -> earned(a).any { it !in a.prefs.medals.orEmpty() } } && i++ < 12) { see("prize_ok"); if (i == 1) shot("k2_prize"); val was = app.all.value.prefs.medals!!.size; tap("prize_ok"); rule.waitUntil(5000) { app.all.value.prefs.medals!!.size > was } }; gone("prize") }
    @Test fun medals() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); tapDown("go_medals"); see("medals"); shot("k4_medals"); tapDown("medal_good:30"); see("medal_open"); shot("k5_good"); tap("medal_close"); gone("medal_open"); tapDown("medal_إكسل"); see("medal_open"); text("medal_state", "باقي لك 50 يوم، وتعلمت 10 من 60"); shot("k6_course"); tap("medal_close"); gone("medal_open"); rule.onNodeWithTag("badges").performScrollTo(); shot("k7_badges")
    }
    /** From a new course to its medal, and back. */
    @Test fun aCourse() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_LEARN"); see("learn"); shot("q0_learn"); text("lit", "خلصت 1 من 3"); tapDown("new_field"); type("field_name", "إكسل"); rule.onNodeWithTag("field_save").assertIsNotEnabled(); type("field_name", "Power BI"); type("course_days", "2"); shot("q1_new"); tapDown("field_save"); gone("field_sheet")
        fun a() = app.all.value
        rule.waitUntil(5000) { a().learning.any { it.name == "Power BI" && it.length == 2 } }; text("chosen", "Power BI"); fun session() { tapDown("start"); rule.waitUntil(5000) { a().prefs.run != null }; see("going"); if (a().times(day("2027-01-05"))["Power BI"] == null) { now += 600_000; rule.waitForIdle(); shot("q2_going") }; now = a().prefs.run!!.endAt + 1; runBlocking { app.finishIfDue() }; rule.waitUntil(5000) { a().prefs.run == null } }
        session(); see("start"); text("been", "1 من يومين"); shot("q3_done"); session(); see("again_Power BI"); shot("q4_twice"); assertEquals(2, a().times(day("2027-01-05"))["Power BI"]); val before = a().grove.grown
        now += 24 * 3600_000L; scene.recreate(); tap("tab_LEARN"); tapDown("field_Power BI"); session(); see("course_full"); rule.onNodeWithTag("course_full").performScrollTo(); shot("q5_full"); tapDown("course_yes"); prize("خلصت Power BI", "q7_prize"); prize("أول كورس", "q8_first"); rule.waitUntil(5000) { a().learning.none { it.name == "Power BI" } }; assertTrue("the tree has its day, and one for the course", a().grove.grown > before + 1.2)
        see("finished_Power BI"); rule.onNodeWithTag("finished").performScrollTo(); shot("q9_finished"); tapDown("course_done"); shot("q6_sure"); rule.onNodeWithText("باقي لي").performClick(); rule.waitForIdle(); tapDown("finished_Power BI"); tap("yes"); rule.waitUntil(5000) { a().learning.any { it.name == "Power BI" } }; assertEquals("its days are still there", 2, learnedDays(a().learning.first { it.name == "Power BI" }, a().sessions))
        tapDown("field_Power BI"); tapDown("edit_field"); type("field_name", "باور بي آي"); tapDown("field_save"); gone("field_sheet"); rule.waitUntil(5000) { a().sessions.count { it.field == "باور بي آي" } == 3 }
    }
    @Test fun theMonth() {
        lived(); runBlocking { app.dao.putEvents(listOf(Event(20, "تجديد الجواز", day("2027-01-20"), 0, 600, color = 3), Event(21, "فواتير", day("2027-01-27"), 1, 960, true, 4, every = Event.MONTH), Event(22, "سفر", day("2027-03-02"), 0, color = 5), Event(23, "دواء", day("2027-01-03"), 0, 540, true, 6, every = Event.DAY))) }
        open("2027-01-05T18:00:00", "week"); see("month_calls"); shot("r0_week"); tap("to_month"); see("month_grid"); shot("r1_month"); tapDown("date_20"); see("picked_day"); see("event_تجديد الجواز"); shot("r2_picked"); tap("to_now"); gone("picked_day"); see("event_موعد أسنان"); tap("to_month"); tapDown("month_later"); see("date_2"); shot("r3_march"); tapDown("date_2"); see("event_سفر"); tap("to_now")
        // every one of the four ways to come back
        rule.onNode(hasTestTag("event_دواء") and hasAnyAncestor(hasTestTag("cell_4")), true).performClick(); see("event_another"); shot("r3b_another"); tap("event_another"); rule.waitForIdle(); rule.onNodeWithTag("event_title").assertTextContains("", substring = true); type("event_title", "تمرين"); tapDown("event_time"); tap("time_ok"); tapDown("event_daily"); text("event_when", "كل يوم، من الخميس 7 يناير."); assertTrue("a daily one asks for no day", rule.onAllNodesWithTag("event_day", true).fetchSemanticsNodes().isEmpty()); shot("r4_sheet"); tapDown("event_weekly"); see("weekday_4"); shot("r4b_weekly"); tapDown("weekday_0"); text("event_when", "كل أحد وخميس."); shot("r4d_days"); tapDown("weekday_0"); tapDown("weekday_4"); text("event_needs", "باقي: اليوم"); tapDown("weekday_4"); text("event_when", "كل خميس."); tapDown("event_monthly"); text("event_when", "كل شهر يوم 7."); see("event_day"); shot("r4c_monthly"); tapDown("event_daily"); tapDown("event_save"); gone("event_sheet"); until("daily, and the one that was there stays") { l -> l.events.any { it.title == "تمرين" && it.again && it.every == Event.DAY } && l.events.any { it.id == 23L && it.title == "دواء" } }; shot("r5_daily")
    }
    @Test fun quietHours() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); tapDown("set_quiet"); see("quiet_sheet"); tap("quiet_on"); rule.waitUntil(5000) { app.all.value.prefs.quiet }; shot("s0_quiet"); val nm = shadowOf(app.getSystemService(NotificationManager::class.java)); val alarm = shadowOf(app.getSystemService(AlarmManager::class.java))
        runBlocking { app.saveEvent(Event(30, "مكالمة البنك", day("2027-01-06"), 1, 13 * 60)).join() }; assertTrue("woken at the end of them", runBlocking { missed(app.lifeNow(), now, app.prefsNow().hush) }.entries.first().let { (k, v) -> k == ms("2027-01-06T15:00:00") && v.single().id == 30L })
        now = ms("2027-01-06T12:30:01"); runBlocking { app.sayEvents(ms("2027-01-06T12:30:00")) }; assertEquals("nothing rings", 0, nm.size()); runBlocking { app.ringEvents() }; assertTrue(alarm.scheduledAlarms.any { it.triggerAtMs == ms("2027-01-06T15:00:00") })
        now = ms("2027-01-06T15:00:01"); runBlocking { app.sayEvents(ms("2027-01-06T15:00:00")) }; assertEquals(1, nm.size()); assertEquals("مواعيد وقت الهدوء", shadowOf(nm.allNotifications.last()).contentTitle.toString()); assertEquals("مكالمة البنك، 1:00 م", shadowOf(nm.allNotifications.last()).contentText.toString())
    }
    /** The buttons under a notice, and a tone of its own. */
    @Test fun anAnswerToTheNotice() {
        lived(); open("2027-01-05T18:00:00"); val nm = app.getSystemService(NotificationManager::class.java); val s = shadowOf(nm); val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)); val at = ms("2027-01-05T19:00:00"); runBlocking { app.saveEvent(app.dao.eventList().first { it.id == 3L }.copy(sound = "content://settings/system/alarm_alert")).join() }
        now = ms("2027-01-05T18:30:01"); runBlocking { app.sayEvents(ms("2027-01-05T18:30:00")) }; val n = s.allNotifications.last(); assertEquals(listOf("تم", "ذكّرني بعد 10 دقايق"), n.actions.map { it.title.toString() }); assertEquals("content://settings/system/alarm_alert", nm.getNotificationChannel(n.channelId).sound.toString())
        runBlocking { app.answer("later", 3, at).join() }; assertEquals("put away", 0, s.size()); assertTrue(alarm.scheduledAlarms.any { it.triggerAtMs == now + 600_000 }); now += 600_000; runBlocking { app.sayEvents(now) }; assertEquals("بعد 20 دقيقة، الساعة 7:00 م", shadowOf(s.allNotifications.last()).contentText.toString())
        runBlocking { app.answer("done", 3, at).join() }; until("done from the notice") { l -> EventDone(3, day("2027-01-05")) in l.eventsDone }; assertEquals(0, s.size()); now = ms("2027-01-05T19:00:01"); runBlocking { app.sayEvents(ms("2027-01-05T19:00:00")) }; assertEquals("done, so no more", 0, s.size())
    }
    /** Switched off, on again and moved while they run: everything is told, and once. */
    @Test fun quietHoursChangedWhileTheyRun() {
        lived(); open("2027-01-06T07:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4, medals = emptySet(), quiet = true)); val nm = app.getSystemService(NotificationManager::class.java); val s = shadowOf(nm); fun told() = s.allNotifications.filter { shadowOf(it).contentTitle == "مواعيد وقت الهدوء" }.map { shadowOf(it).contentText.toString() }
        runBlocking { app.saveEvent(Event(30, "بنك", day("2027-01-06"), 0, 9 * 60)).join(); app.saveEvent(Event(31, "غداء", day("2027-01-06"), 1, 14 * 60 + 30)).join() }; now = ms("2027-01-06T14:00:00"); runBlocking { app.setQuiet { it.copy(quietFrom = 12 * 60) }.join() }; assertEquals(listOf("بنك، 9:00 ص"), told()); nm.cancelAll()
        now = ms("2027-01-06T14:01:00"); runBlocking { app.setQuiet { it.copy(quiet = false) }.join(); app.setQuiet { it.copy(quiet = true) }.join() }; assertEquals(0, told().size); now = ms("2027-01-06T15:00:00"); runBlocking { app.sayEvents(now, now) }; assertEquals(listOf("غداء، 2:30 م"), told())
    }
    /** The phone was off when the quiet hours ended: he is told when it is on again, and once. */
    @Test fun toldLate() {
        lived(); open("2027-01-05T18:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4, medals = emptySet(), quiet = true, summed = ms("2027-01-05T18:00:00"))); val s = shadowOf(app.getSystemService(NotificationManager::class.java))
        runBlocking { app.saveEvent(Event(30, "مكالمة البنك", day("2027-01-06"), 1, 13 * 60)).join(); now = ms("2027-01-06T15:20:00"); app.rearm() }; assertEquals("مواعيد وقت الهدوء", shadowOf(s.allNotifications.last()).contentTitle.toString()); app.getSystemService(NotificationManager::class.java).cancelAll(); runBlocking { app.rearm() }; assertEquals("once", 0, s.size())
    }
    /** At two in the night the evening he has marked still belongs to yesterday for the old version: the new rule waits for the afternoon, and nothing is cut off. */
    @Test fun updatedInTheMiddleOfHisNight() {
        lived(); runBlocking { app.dao.wipeCourses() }; val d = day("2027-01-05"); open("2027-01-06T02:00:00", p = Prefs(true, "مجيد", 900, 900, fields = listOf("إكسل"), kinds = 2)); rule.waitUntil(8000) { app.all.value.prefs.medals != null }
        val a = app.all.value; assertEquals(900, a.prefs.dayStart); assertEquals(d, Days.of(now, a.prefs.dayStart)); assertEquals(listOf("إكسل"), a.learning.map { it.name }); now = ms("2027-01-06T15:00:01"); runBlocking { app.back().join() }; rule.waitUntil(5000) { app.all.value.prefs.let { it.dayStart == 0 && it.ver == 11 && it.turn == 0L } }
        assertEquals(d + 1, Days.of(now, app.all.value.prefs.dayStart)); now = ms("2027-01-07T00:00:01"); assertEquals("and from then on at midnight", d + 2, Days.of(now, app.all.value.prefs.dayStart))
    }
    /** What the app he has now wrote on his phone (its own tables, from app/schemas) is all there after the update, in every table. */
    @Test fun nothingOfHisIsLost() {
        val file = app.getDatabasePath("old.db"); file.parentFile!!.mkdirs(); file.delete(); val v3 = org.json.JSONObject(java.io.File("schemas/com.imjeex.masar.data.MasarDb/3.json").readText()).getJSONObject("database"); val tables = v3.getJSONArray("entities").let { l -> List(l.length()) { l.getJSONObject(it) } }
        val old = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null); fun all(d: android.database.sqlite.SQLiteDatabase, t: org.json.JSONObject): List<List<String?>> { val c = t.getJSONArray("fields").let { f -> List(f.length()) { "`" + f.getJSONObject(it).getString("columnName") + "`" } }; return d.rawQuery("SELECT ${c.joinToString()} FROM `${t.getString("tableName")}` ORDER BY rowid", null).use { r -> buildList { while (r.moveToNext()) add(List(r.columnCount) { r.getString(it) }) } } }
        tables.forEach { t -> val name = t.getString("tableName"); old.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name)); t.optJSONArray("indices")?.let { x -> repeat(x.length()) { old.execSQL(x.getJSONObject(it).getString("createSql").replace("\${TABLE_NAME}", name)) } }
            val f = t.getJSONArray("fields"); repeat(3) { n -> old.insertOrThrow(name, null, android.content.ContentValues().apply { repeat(f.length()) { i -> val x = f.getJSONObject(i); if (x.getString("affinity") == "TEXT") put(x.getString("columnName"), "نص $n$i") else put(x.getString("columnName"), if (x.getString("columnName") in listOf("weekly", "candle", "done")) n % 2L else 10L * n + i + 1) } }) } }
        v3.getJSONArray("setupQueries").let { q -> repeat(q.length()) { old.execSQL(q.getString(it)) } }; old.version = 3; val before = tables.associate { it.getString("tableName") to all(old, it) }; old.close(); assertTrue(before.size >= 22 && before.values.all { it.size == 3 })
        val db = androidx.room3.Room.databaseBuilder<MasarDb>(app, "old.db").setDriver(androidx.sqlite.driver.AndroidSQLiteDriver()).build(); runBlocking { assertEquals(3, db.dao().eventList().size); assertEquals("a weekly one is a weekly one still", listOf(true to Event.WEEK), db.dao().eventList().filter { it.again }.map { it.again to it.every }); assertEquals(0, db.dao().courseList().size) }; db.close()
        val new = android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY); assertEquals(7, new.version); tables.forEach { assertEquals(it.getString("tableName"), before[it.getString("tableName")], all(new, it)) }; new.close()
    }
    /** What he ticked goes along when a weekly one gets another hour from some week on, and comes back when that is undone. */
    @Test fun ticksGoAlong() {
        lived(); open("2027-01-05T18:00:00"); val e = app.all.value.life.events.first { it.id == 1L }; val first = e.day; runBlocking { app.dao.putEventsDone(listOf(EventDone(1, first), EventDone(1, first + 7), EventDone(1, first + 14))); val seen = first + 7
            val was = app.all.first { x -> x.life.eventsDone.count { it.event == 1L } == 3 }.life.series(e); val w = was.changed(e, seen, e.copy(day = seen, minute = 1140), seen); val l = w.events; app.swap(was, w).join(); assertEquals(setOf(EventDone(1, first), EventDone(l[1].id, first + 7), EventDone(l[1].id, first + 14)), app.dao.eventDoneList().toSet()); app.swap(w, was).join(); assertEquals(setOf(EventDone(1, first), EventDone(1, first + 7), EventDone(1, first + 14)), app.dao.eventDoneList().toSet()); assertEquals(e, app.dao.eventList().first { it.id == 1L })
            val m = was.moved(e, seen, seen + 1, 2, seen); app.swap(was, m).join(); assertTrue(EventDone(m.now!!.id, first + 8) in app.dao.eventDoneList()); app.swap(m, was).join(); assertEquals(3, app.dao.eventDoneList().count { it.event == 1L }) }
    }
    /** What he has ticked stays where it is when the change only begins in a later week, and goes along to another day of its first week. */
    @Test fun ticksStay() {
        lived(); open("2027-01-05T18:00:00"); val e = app.all.value.life.events.first { it.id == 1L }; val seen = day("2027-01-04"); val was = app.all.value.life.series(e); val w = was.changed(e, seen, e.copy(day = seen + 8), seen + 1); runBlocking { app.swap(was, w).join(); val t = app.dao.eventDoneList(); assertTrue("$t", EventDone(1, seen) in t && t.none { it.event == w.now!!.id }) }
        val n = Event(40, "جديد", seen, 0, 600, true); runBlocking { app.dao.putEvents(listOf(n)); val o = Series(listOf(n), setOf(EventDone(40, seen))); val m = o.moved(n, seen, seen + 2, 0, seen); assertEquals(1, m.events.size); app.swap(o, m).join(); assertTrue(EventDone(40, seen + 2) in app.dao.eventDoneList()); app.swap(m, o).join(); assertTrue(EventDone(40, seen) in app.dao.eventDoneList() && EventDone(40, seen + 2) !in app.dao.eventDoneList()) }
    }
    /** From the sheet: a later day, then stopped from the one that is still there. Nothing of it is left, and undone it is all there. */
    @Test fun stoppedWithWhatFollows() {
        lived(); open("2027-01-05T18:00:00", "week"); runBlocking { val e = app.dao.eventList().first { it.id == 2L }; val seen = day("2027-01-06"); val was = Series(listOf(e)); app.swap(was, was.changed(e, seen, e.copy(day = seen + 8), seen - 1)).join() }; until("two") { l -> l.events.count { it.title == "نادي" && it.on(day("2027-01-14")) } == 1 }
        rule.onNode(hasTestTag("event_نادي") and hasAnyAncestor(hasTestTag("cell_3")), true).performScrollTo().performClick(); tapDown("event_stop"); until("gone") { l -> (day("2027-01-14")..day("2027-03-01")).none { d -> l.events.any { it.link == 2L && it.on(d) } } }; rule.onNodeWithText("تراجع").performClick(); until("back") { l -> l.events.any { it.link == 2L && it.on(day("2027-01-14")) } }
    }
    /** The seconds of each breath are counted down, thirty of them, and the hold without air lasts until he says so. */
    @Test fun breathesAsWimHof() {
        lived(); open("2027-01-05T18:00:00", "care"); tapDown("breath_hof"); rule.onNodeWithTag("breath_go").performScrollTo(); shot("j4_hof"); see("breath_warn"); tapDown("pace_2"); rule.onNodeWithTag("breath_go").assertIsNotEnabled(); tapDown("breath_agree"); shot("j4b_agreed"); rule.onNodeWithTag("breath_go").performScrollTo(); val clock = rule.mainClock; clock.autoAdvance = false; rule.onNodeWithTag("breath_go").performClick()
        fun now(word: String, n: String) { try { rule.onNodeWithTag("breath", true).assertTextEquals(word); rule.onNodeWithTag("breath_left", true).assertTextEquals(n) } catch (e: Throwable) { throw AssertionError("not $word $n at ${clock.currentTime}", e) } }
        clock.advanceTimeBy(300); now("شهيق", "2"); clock.advanceTimeBy(1000); now("شهيق", "1"); clock.advanceTimeBy(1000); now("زفير", "2"); shot("j5_out"); clock.advanceTimeBy(1000); now("زفير", "1"); clock.advanceTimeBy(1000); now("شهيق", "2"); text("breath_says", "النفس 2 من 30")
        while (rule.onAllNodesWithTag("breath_need", true).fetchSemanticsNodes().isEmpty()) { clock.advanceTimeBy(1000); assertTrue("${clock.currentTime}", clock.currentTime < 200_000) }; clock.advanceTimeBy(5000); rule.onNodeWithTag("breath", true).assertTextEquals("احبس"); shot("j6_empty"); rule.onNodeWithTag("breath_need", true).performScrollTo().performClick()
        clock.advanceTimeBy(300); now("شهيق", "3"); clock.advanceTimeBy(3000); now("احبس", "15"); shot("j7_full"); clock.advanceTimeBy(15_100); now("زفير", "2"); clock.advanceTimeBy(2100); now("شهيق", "2"); text("breath_says", "النفس 1 من 30"); rule.onNodeWithText("الجولة 2 من 3").assertExists()
        rule.onNodeWithTag("breath_stop", true).performClick(); clock.autoAdvance = true; see("breath_go"); rule.onNodeWithTag("breath_go").assertIsNotEnabled()
        tapDown("breath_calm"); rule.onNodeWithTag("breath_go").performScrollTo(); clock.autoAdvance = false; rule.onNodeWithTag("breath_go").performClick(); clock.advanceTimeBy(300); now("شهيق", "4"); shot("j8_calm"); clock.advanceTimeBy(4000); now("زفير", "6"); clock.advanceTimeBy(56_500); rule.onNodeWithTag("breath", true).assertTextEquals("أحسنت"); clock.autoAdvance = true
    }
    /** The phone woke two seconds late, and two things were due meanwhile: both are said. */
    @Test fun lateByTwoSeconds() {
        lived(); open("2027-01-05T18:00:00"); val s = shadowOf(app.getSystemService(NotificationManager::class.java)); val start = ms("2027-01-05T19:00:00"); runBlocking { app.saveEvent(Event(50, "ثاني", day("2027-01-05"), 2, 19 * 60 + 10)).join(); app.prefs { it.copy(later = listOf(Later(3, start, ms("2027-01-05T18:40:01")))) } }
        now = ms("2027-01-05T18:40:02"); runBlocking { app.sayEvents(ms("2027-01-05T18:40:00"), now) }; assertEquals(setOf("موعد أسنان", "ثاني"), s.allNotifications.map { shadowOf(it).contentTitle.toString() }.toSet())
    }
    /** Taken up again and then taken off, a finished course is the finished one again; and one finished today is not halved by the next. */
    @Test fun aFinishedCourseStaysHis() {
        lived(); open("2027-01-05T18:00:00"); val t = day("2027-01-05"); fun a() = app.all.value
        runBlocking { app.dao.putCourses(listOf(Course(9, "قديم", "book", 0, t - 40, t - 40, doneDay = t - 30))); app.dao.putSessions((0L..3L).map { Session(70 + it, t - 35 + it, "قديم", 1500, true) }); app.reopenCourse(app.all.first { x -> x.courses.any { it.id == 9L } && x.sessions.any { it.id == 73L } }.courses.first { it.id == 9L }).join() }
        rule.waitUntil(5000) { a().learning.any { it.name == "قديم" } }; assertTrue("first course", badges(a()).first { it.key == "course:1" }.got); val up = a().learning.first { it.name == "قديم" }; runBlocking { app.dropCourse(up).join() }; rule.waitUntil(5000) { a().courses.any { it.id == 9L && it.finished } }; assertTrue("of:9" in a().prefs.medals!!); runBlocking { app.putCourse(up).join() }; rule.waitUntil(5000) { a().courses.first { it.id == 9L }.let { !it.finished } && a().learning.any { it.name == "قديم" } }
        runBlocking { app.finishCourse(a().learning.first { it.name == "إنجليزي" }).join(); val was = app.all.first { x -> x.courses.any { it.name == "إنجليزي" && it.finished } }.grove.grown; app.saveCourse(null, "تالي", "book", 0).join(); val now = app.all.first { x -> x.learning.any { it.name == "تالي" } }.grove.grown; assertTrue("$was to $now", now >= was - 1e-9) }
    }
    /** Back leads to where he came from, and an activity he put elsewhere is spoken of. */
    @Test fun backWhereHeWas() {
        lived(); open("2027-01-05T18:00:00"); tapDown("today_tree"); see("tree"); tap("money_back"); see("greeting"); tapDown("to_week"); see("week"); tap("to_month"); tap("money_back"); see("cell_0"); tap("cell_4"); type("event_title", "بعيد"); tapDown("event_time"); tap("time_ok"); tapDown("event_day"); see("day_ok"); rule.onNodeWithTag("day_ok").performClick(); tapDown("event_save"); gone("event_sheet"); tap("money_back"); see("greeting")
        tap("tab_ME"); tapDown("go_week"); tap("money_back"); see("go_week")
    }
    /** Measured: every number of the month in the middle of its square, the arrow on the line of the title on every page, and the first card at one height. */
    @Test fun straightLines() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); fun box(tag: String) = rule.onAllNodesWithTag(tag, true).onFirst().fetchSemanticsNode().let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        val lines = listOf("week" to "الأسبوع", "habits" to "العادات", "aims" to "أهدافي", "medals" to "الميداليات", "tree" to "شجرتك").map { (p, title) -> tapDown("go_$p"); see("money_back"); rule.waitForIdle(); val arrow = box("money_back").center.y; val t = rule.onAllNodes(hasText(title) and isHeading(), true).onFirst().fetchSemanticsNode().let { it.positionInRoot.y + it.size.height / 2f }; assertEquals("$p: the arrow on the title's line", t, arrow, 2f); tap("money_back"); arrow }; assertTrue("$lines", lines.max() - lines.min() < 1f)
        tapDown("go_week"); tap("to_month"); (1..31).forEach { d -> val cell = box("date_$d"); val n = rule.onNode(hasText("$d") and hasAnyAncestor(hasTestTag("date_$d")), true).fetchSemanticsNode(); assertEquals("day $d", cell.center.y, n.positionInRoot.y + n.size.height / 2f, 1.5f); assertEquals(cell.center.x, n.positionInRoot.x + n.size.width / 2f, 1.5f) }
    }
    /** A name that has hours of its own is not given to another; adding, taking off and taking up again leave the tree as it is. */
    @Test fun coursesDoNotMix() {
        lived(); open("2027-01-05T18:00:00"); tap("tab_LEARN"); val t = day("2027-01-05"); fun a() = app.all.value
        runBlocking { app.dao.putCourses(listOf(Course(9, "قديم", "book", 0, t - 40, t - 40, doneDay = t - 30))); app.dao.putSessions(listOf(Session(77, t - 35, "قديم", 1500, true))) }; val was = a().grove.grown; runBlocking { app.saveCourse(null, "جديد", "book", 0).join() }; rule.waitUntil(5000) { a().learning.size == 4 }; assertTrue("nothing lost by adding: $was to ${a().grove.grown}", a().grove.grown >= was)
        tapDown("field_جديد"); tapDown("edit_field"); type("field_name", "قديم"); see("field_taken"); rule.onNodeWithTag("field_save").assertIsNotEnabled(); shot("t0_taken"); type("field_name", "جديد 2"); tapDown("field_save"); gone("field_sheet"); rule.waitUntil(5000) { a().learning.any { it.name == "جديد 2" } }; text("chosen", "جديد 2")
        val now2 = a().grove.grown; runBlocking { app.dropCourse(a().learning.first { it.name == "إكسل" }).join() }; rule.waitUntil(5000) { a().learning.none { it.name == "إكسل" } }; assertTrue("today stays: $now2 to ${a().grove.grown}", a().grove.grown >= now2 - 1e-6)
        runBlocking { app.saveCourse(null, "قديم", "book", 0).join(); app.reopenCourse(a().courses.first { it.id == 9L }).join() }; rule.waitForIdle(); assertEquals("not two of one name", 1, a().learning.count { it.name == "قديم" })
    }
    /** Ten fields, a name as long as it can be, courses of every colour, and one finished without a length. */
    @Test fun manyCourses() {
        lived(); val t = day("2027-01-05"); runBlocking { app.dao.putCourses((4L..10L).map { Course(it, if (it == 4L) "تحليل البيانات بباور بي آي متقدم" else "كورس $it", listOf("chart", "book", "code", "language")[(it % 4).toInt()], if (it == 5L) 7 else 0, t - 9, t - 9) } + (11L..15L).map { Course(it, "دورة ${it - 10}", "book", 0, t - 60, t - 60, doneDay = t - 20 + it) }); app.dao.putSessions((11L..15L).map { Session(900 + it, t - 30, "دورة ${it - 10}", 1500, true) } + (0L..6L).map { Session(950 + it, t - it, "كورس 5", 1500, true) }) }
        open("2027-01-05T18:00:00"); tap("tab_LEARN"); text("chosen", "كورس 5"); see("course_full"); shot("t1_ten"); rule.onNodeWithTag("course_full").performScrollTo(); shot("t2_question"); tapDown("course_more"); shot("t3_more"); tapDown("more_15"); rule.waitUntil(5000) { app.all.value.learning.any { it.id == 5L && it.length == 22 } }; gone("course_full")
        tapDown("field_تحليل البيانات بباور بي آي متقدم"); rule.mainClock.advanceTimeBy(600); rule.waitForIdle(); shot("t4_long"); rule.onNodeWithTag("finished").performScrollTo(); shot("t5_finished"); tap("tab_ME"); tapDown("go_medals"); shot("t6_medals"); tapDown("medal_دورة 3"); see("medal_open"); shot("t7_ribbon")
    }
    @Test fun theMonthAtNight() { lived(); open("2027-01-05T22:00:00", "week"); tap("to_month"); shot("t8_month_night") }
    @Test fun anEmptyMonth() { open("2027-01-05T18:00:00", "week"); tap("to_month"); text("month_says", "ما فيه أنشطة في يناير. اضغط أي يوم ويفتح لك أسبوعه وتضيف."); shot("t9_month_empty") }

    /** Measured on the picture itself: the middle of the sign against the middle of the disc it lies on, in shares of the disc. */
    private fun signs(name: String, least: Int) {
        shot(name); val b = android.graphics.BitmapFactory.decodeFile("build/shots/$name.png"); val root = rule.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size; val k = b.width / root.width.toFloat(); var seen = 0; val said = StringBuilder()
        fun light(x: Int, y: Int) = b.getPixel(x, y).let { (it shr 16 and 255) * .3f + (it shr 8 and 255) * .59f + (it and 255) * .11f }
        rule.onAllNodesWithTag("medal", true).fetchSemanticsNodes().forEach { m ->
            val at = m.positionInRoot; val l = (at.x * k).roundToInt(); val tp = (at.y * k).roundToInt(); val w = (m.size.width * k).roundToInt(); val h = (m.size.height * k).roundToInt(); if (tp < 0 || tp + h > b.height * .88f) return@forEach
            fun out(x: Int, y: Int): Boolean { val p = b.getPixel(x, y); val q = b.getPixel((l - 3).coerceAtLeast(0), y); return listOf(16, 8, 0).sumOf { s -> kotlin.math.abs((p shr s and 255) - (q shr s and 255)) } < 30 }
            val row = tp + (h * .7f).toInt(); val left = (l..l + w).first { !out(it, row) }; val right = (l + w downTo l).first { !out(it, row) }; val cx = (left + right) / 2f; val r = (right - left) / 2f; val low = (minOf(tp + h + 2, b.height - 1) downTo tp).first { !out(cx.toInt(), it) }; val cy = low - r
            // the sign is what is much darker, or by night lighter, than the disc around it
            val box = (r * .56f).toInt(); val spots = (-box..box).flatMap { y -> (-box..box).map { x -> x to y } }.filter { (x, y) -> x * x + y * y < box * box }; val mean = spots.map { (x, y) -> light(cx.toInt() + x, cy.toInt() + y) }.sorted().let { it[it.size * 3 / 4] }; val ink = spots.filter { (x, y) -> light(cx.toInt() + x, cy.toInt() + y) < mean - 45 }
            assertTrue("$name: a sign is there", ink.size > 12); val dx = (ink.minOf { it.first } + ink.maxOf { it.first }) / 2f / (2 * r); val dy = (ink.minOf { it.second } + ink.maxOf { it.second }) / 2f / (2 * r); said.append("%.3f %.3f  ".format(dx, dy)); assertTrue("$name: the sign is off its disc by $dx, $dy of its width", kotlin.math.abs(dx) < .05f && kotlin.math.abs(dy) < .05f); seen++
        }
        File("build/shots/$name.txt").writeText(said.toString()); assertTrue("$name: $seen measured", seen >= least)
    }
    private fun everySign(name: String) { lived(); open("2027-01-05T18:00:00"); tap("tab_LEARN"); rule.onNodeWithTag("start").performScrollTo(); signs("${name}_learn", 1); tap("tab_ME"); tapDown("go_medals"); signs("${name}_a", 3); rule.onNodeWithTag("badges").performScrollTo(); signs("${name}_b", 3) }
    @Test fun signsInTheMiddle() = everySign("u0")
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun signsInTheMiddleOnASmallPhone() = everySign("u1")
    @Test @Config(fontScale = 1.5f) fun signsInTheMiddleWithBigLetters() = everySign("u2")
    @Test @Config(qualifiers = "ar-w412dp-h915dp-xxhdpi") fun signsInTheMiddleOnHisPhone() = everySign("u3")

    /** What an older version left: the day began at three, and the fields were names in a list. */
    @Test fun theSettingsOfTheVersionBefore() {
        lived(); runBlocking { app.dao.wipeCourses() }; open("2027-01-05T18:00:00", p = Prefs(true, "مجيد", 900, 900, fields = listOf("إكسل", "محاسبة"), kinds = 2)); rule.waitUntil(8000) { app.all.value.prefs.medals != null }
        val a = app.all.value; assertEquals(0, a.prefs.dayStart); assertEquals(listOf("إكسل" to day("2027-01-05") - 9, "محاسبة" to day("2027-01-05")), a.learning.map { it.name to it.day }); assertTrue(a.prefs.fields.isEmpty()); assertEquals("nothing old is announced", earned(a).toSet(), a.prefs.medals); Thread.sleep(300); rule.waitForIdle(); assertTrue(rule.onAllNodesWithTag("prize").fetchSemanticsNodes().isEmpty())
    }
    /** From every door on the first page, in the budget and in his own page, and from there back: with the phone's back and with the arrow, to the same page at the same height. */
    @Test fun everyWayBackIsOneStep() {
        lived(); open("2027-01-05T18:00:00"); see("today")
        fun top(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y ?: -9999f
        fun phoneBack() { scene.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
        fun round(from: String, door: String, to: String) = listOf(false, true).forEach { arrow ->
            see(from); rule.onAllNodesWithTag(door, true).onFirst().performScrollTo(); rule.waitForIdle(); val was = top(door); tap(door); see(to)
            val arrows = rule.onAllNodesWithTag("money_back", true); if (arrow && arrows.fetchSemanticsNodes().isNotEmpty()) { arrows.onFirst().performClick(); rule.waitForIdle() } else phoneBack()
            see(from); gone(to); assertEquals("$from, $door, ${if (arrow) "arrow" else "phone"}", was, top(door), 1f)
        }
        listOf("to_habits" to "habits", "today_safe" to "money", "today_book" to "book_page", "learn_go" to "learn", "to_week" to "week", "today_tree" to "tree").forEach { (d, t) -> round("today", d, t) }
        tap("tab_ME"); listOf("go_tree", "go_diary", "go_habits", "go_week", "go_care", "go_aims", "go_medals").forEach { round("me", it, it.removePrefix("go_")) }; round("me", "set_view", "view")
        tap("tab_MONEY"); listOf("go_bills", "go_goals", "go_debts", "go_incomes", "go_spends").forEach { round("money", it, it.removePrefix("go_")) }
        // the parts one after another, then all the way back in the same order
        tap("tab_LEARN"); see("learn"); phoneBack(); see("money"); phoneBack(); see("me"); phoneBack(); see("today")
    }
    @Test fun views() {
        lived(); open("2027-01-05T12:00:00"); tap("tab_ME"); tapDown("set_view"); see("view"); shot("l0_views"); rule.onNodeWithTag("view").performScrollToNode(hasTestTag("view_5"))
        for (i in listOf(5, 1, 3, 2, 4)) { rule.onNodeWithTag("view").performScrollToNode(hasTestTag("view_$i")); tap("view_$i"); rule.waitUntil(5000) { app.all.value.prefs.scene == i }; tap("tab_TODAY"); see("view_line"); shot("l$i"); tap("tab_ME"); see("view") }
    }
    @Test fun nothingYet() { open("2027-01-05T18:00:00"); rule.onNodeWithTag("events").performScrollTo(); shot("m0_today"); tap("tab_LEARN"); shot("m0_learn"); tap("tab_ME"); listOf("week", "books", "habits", "aims", "care", "tree", "medals", "diary").forEach { go(it); shot("m_$it"); leave(it) } }
    @Test fun atNight() { lived(); open("2027-01-05T22:00:00"); tap("tab_ME"); shot("n0_me"); rule.onNodeWithText("وقت التعلّم", useUnmergedTree = true).performScrollTo(); rule.waitForIdle(); shot("n0_facts"); tap("tab_LEARN"); shot("n0_learn"); tap("tab_ME"); listOf("week", "books", "aims", "tree", "medals", "diary").forEach { go(it); shot("n_$it"); leave(it) } }
    @Test @Config(fontScale = 1.5f) fun bigLetters() { lived(); open("2027-01-05T18:00:00"); tap("tab_ME"); shot("o0_me"); rule.onNodeWithText("وقت التعلّم", useUnmergedTree = true).performScrollTo(); rule.waitForIdle(); shot("o0_facts"); tap("tab_LEARN"); shot("o0_learn"); tap("tab_ME"); listOf("week", "books", "aims", "care", "tree", "medals").forEach { go(it); shot("o_$it"); leave(it) } }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi") fun smallPhone() { lived(); open("2027-01-05T18:00:00"); tap("tab_LEARN"); shot("p0_learn"); tap("tab_ME"); listOf("week", "books", "diary", "aims", "tree", "medals").forEach { go(it); shot("p_$it"); leave(it) } }

    /** Some weeks of moods, good and bad. */
    private fun weeks(from: String, to: String) = runBlocking {
        val a = day(from); (a..day(to)).forEach { d -> val i = (d - a).toInt(); app.dao.putMoods(listOf(Mood(d, if (i % 3 == 0) (if (i % 9 == 0) 4 else 2) else (if (i % 8 == 0) 3 else 4 + i % 2)))) }
    }
    /** The month on one sheet, once. */
    @Test fun whatHisDaysSay() {
        lived(); weeks("2026-12-01", "2027-01-02"); open("2027-01-03T18:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4)); see("month_ready"); rule.onNodeWithTag("month_ready").performScrollTo(); shot("w0_ready"); tap("month_ready"); see("month_sheet"); shot("w1_month"); rule.onNodeWithTag("month_ok").performScrollTo(); shot("w1_month_down"); see("month_tip"); tapDown("month_ok"); gone("month_sheet"); gone("month_ready"); assertEquals(day("2026-12-01"), app.all.value.prefs.summary)
        go("diary"); shot("w2_diary"); assertTrue(rule.onAllNodesWithTag("month_open", true).fetchSemanticsNodes().isEmpty()); tapDown("month_before"); tapDown("month_open"); see("month_sheet"); tapDown("month_ok"); gone("month_sheet")
    }
    @Test @Config(qualifiers = "ar-w320dp-h568dp-xhdpi", fontScale = 1.3f) fun daysOnASmallPhone() { lived(); weeks("2026-12-01", "2027-01-02"); open("2027-01-03T22:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4, look = 2)); tapDown("month_ready"); shot("w5_month_small"); tapDown("month_ok"); gone("month_sheet"); go("diary"); rule.onNodeWithTag("day_record").performScrollTo(); shot("w6_record_small") }
    /** A habit is met at seven days, and the medal of it is not taken back. */
    @Test fun stationsOfAHabit() {
        open("2027-01-05T18:00:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4, medals = emptySet())); val t = day("2027-01-05"); runBlocking { app.dao.putHabits(listOf(Habit(1, "قراءة", "book", 0, t - 9), Habit(2, "مشي", "walk", 1, t - 70))); app.dao.putDone((1L..6L).map { Done(1, t - it) } + (0L..31L).map { Done(2, t - 30 - it) }) }
        see("prize"); shot("w7_first"); while (rule.onAllNodesWithTag("prize_ok", true).fetchSemanticsNodes().isNotEmpty()) { tap("prize_ok"); Thread.sleep(200); rule.waitForIdle() }; go("habits"); tap("done_1"); prize("قراءة، 7 أيام", "w8_station"); shot("w9_habits"); tap("done_1"); rule.waitForIdle(); tap("done_1"); Thread.sleep(600); rule.waitForIdle(); assertTrue("once", rule.onAllNodesWithTag("prize", true).fetchSemanticsNodes().isEmpty()); go("medals"); rule.onNodeWithTag("habit_medals").performScrollTo(); shot("w10_medals"); tapDown("medal_habit_قراءة"); text("medal_state", "وصلت ميدالية 7 أيام. باقي 23 يوم على ميدالية 30"); shot("w11_told")
    }
    /** Begun a minute before midnight and ended in the morning: it is the day's on which it was begun. */
    @Test fun aSessionBelongsToItsBeginning() {
        lived(); open("2027-01-05T23:59:00", p = Prefs(true, "مجيد", 900, 0, kinds = 2, ver = 4)); val d = day("2027-01-05"); see("greeting"); runBlocking { app.startSession("إنجليزي", 3 * 3600).join() }; rule.waitForIdle(); now = ms("2027-01-06T06:00:00"); runBlocking { app.finishIfDue() }; rule.waitUntil(5000) { app.all.value.sessions.any { it.field == "إنجليزي" } }; assertEquals(d, app.all.value.sessions.first { it.field == "إنجليزي" }.day)
        rule.waitUntil(8000) { rule.onAllNodes(hasText("نورت شمعة بطريقك: إنجليزي، وانحسبت ليوم الثلاثاء"), true).fetchSemanticsNodes().isNotEmpty() }; runBlocking { app.startSession("إنجليزي", 1800).join() }; now += 300_000; runBlocking { app.stopSession().join() }; assertEquals(d + 1, app.dao.let { runBlocking { it.sessionList() } }.maxBy { it.id }.day)
    }
    /** From the second stage, as it is on his phone now. */
    @Test fun theUpdateKeepsHisMoney() = update(2)
    /** The one that is on his phone now: his appointments go on being told half an hour before, with a short tone. */
    @Test fun theUpdateKeepsHisAppointments() = update(5)
    /** And from the third, with its week. */
    @Test fun theUpdateKeepsHisWeek() = update(3)
    @Test fun theUpdateKeepsHisBooks() = update(4)
    @Test fun theUpdateFromTheVersionHeHas() = update(6)
    private fun update(from: Int) {
        val f = app.getDatabasePath("masar.db").apply { parentFile!!.mkdirs(); delete() }; val o = JSONObject(File("schemas/com.imjeex.masar.data.MasarDb/$from.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            o.getJSONArray("entities").let { a -> repeat(a.length()) { i -> val e = a.getJSONObject(i); val t = e.getString("tableName"); d.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", t)); e.optJSONArray("indices")?.let { x -> repeat(x.length()) { j -> d.execSQL(x.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", t)) } } } }
            o.getJSONArray("setupQueries").let { a -> repeat(a.length()) { d.execSQL(a.getString(it)) } }; d.version = from
            d.execSQL("INSERT INTO money_month VALUES (1,5,25000,20814,NULL)"); d.execSQL("INSERT INTO money_category VALUES (3,'قهوة وشاهي','coffee',2,2,0,0)"); d.execSQL("INSERT INTO money_spend VALUES (9,1,3,0,1500,6,'قهوة')"); d.execSQL("INSERT INTO mood VALUES (20810,4,'زين')")
            if (from >= 3) { d.execSQL("INSERT INTO event (id,title,day,part,minute,weekly,color,until) VALUES (1,'نادي',20820,2,1200,1,3,0)"); d.execSQL("INSERT INTO event_done VALUES (1,20820)"); d.execSQL("INSERT INTO session VALUES (7,20810,'إكسل',1500,1)") }
            if (from == 4) { d.execSQL("INSERT INTO book VALUES (5,'كتاب','مؤلف',300,120,2,1,20800,0)"); d.execSQL("INSERT INTO book VALUES (6,'ثاني','',90,90,0,2,20700,20750)"); d.execSQL("INSERT INTO reading VALUES (8,5,20810,30)") }
        }
        runBlocking { val m = app.moneyNow(); assertEquals(listOf(Month(1, 5, 250_00, 20814)), m.months); assertEquals(listOf(Spend(9, 1, 3, 0, 15_00, 6, "قهوة")), m.spends); assertEquals(1, m.everyCategory.size); assertEquals(listOf(Mood(20810, 4, "زين")), app.dao.moodList()); if (from >= 3) { assertEquals(listOf(Event(1, "نادي", 20820, 2, 1200, true, 3)), app.lifeNow().events); assertTrue(app.lifeNow().events[0].on(20827)); assertEquals(1, app.dao.sessionList().size); assertEquals(1, app.dao.eventDoneList().size) } else assertEquals(Life(), app.lifeNow())
            if (from == 4) { val l = app.lifeNow(); assertEquals("his typed books stay as they were", listOf(Book(5, "كتاب", "مؤلف", 300, 120, 2, Book.READING, 20800, 0), Book(6, "ثاني", "", 90, 90, 0, Book.DONE, 20700, 20750)), l.books); assertEquals(listOf(Reading(8, 5, 20810, 30)), l.readings) }
            app.dao.putBooks(listOf(Book(1, "ك", "", 10, 0, 0, 1))); val text = app.backup(); val l = app.lifeNow(); app.library.deleteBook(1); app.restore(Backup.read(text)!!); assertEquals(l, app.lifeNow()); assertEquals(m.spends, app.moneyNow().spends) }
    }
}
