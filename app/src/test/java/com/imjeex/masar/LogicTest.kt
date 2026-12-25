package com.imjeex.masar

import com.imjeex.masar.data.*
import com.imjeex.masar.logic.*
import com.imjeex.masar.scene.Light
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogicTest {
    private val z = ZoneId.of("Asia/Riyadh")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(z).toInstant().toEpochMilli()

    @Test fun theDayTurnsAtThree() {
        val d = LocalDate.of(2026, 12, 24).toEpochDay()
        assertEquals(d - 1, Days.of(at("2026-12-24T14:59:59"), 900, z)); assertEquals(d, Days.of(at("2026-12-24T15:00:00"), 900, z))
        assertEquals("the night and the morning after belong to it", d, Days.of(at("2026-12-25T10:00:00"), 900, z)); assertEquals(d, Days.of(at("2026-12-24T00:00:00"), 0, z))
    }
    @Test fun theGreetingFollowsWaking() {
        assertEquals("صباح الخير", greeting(15 * 60 + 5, 15 * 60)); assertEquals("مساء الخير", greeting(2 * 60, 15 * 60)); assertEquals("وقت راحتك", greeting(9 * 60, 15 * 60))
        assertEquals("صباح الخير", greeting(7 * 60, 7 * 60)); assertEquals("مساء الخير", greeting(18 * 60, 7 * 60))
    }
    /** Against the times of the astral library for the same place. */
    @Test fun theSunIsWhereItIs() {
        fun near(day: LocalDate, rise: Int, set: Int) { assertEquals(rise.toDouble(), Sun.minute(day, true, zone = z).toDouble(), 2.0); assertEquals(set.toDouble(), Sun.minute(day, false, zone = z).toDouble(), 2.0) }
        near(LocalDate.of(2026, 12, 24), 402, 1060); near(LocalDate.of(2027, 6, 21), 335, 1132)
        assertTrue(Light.at(at("2026-12-24T23:00:00")).night > .99f); assertEquals(0f, Light.at(at("2026-12-24T12:00:00")).night)
    }
    @Test fun missedDaysTakeNothingAway() {
        val h = Habit(1, "قراءة", "book", 0, 0)
        val a = All(true, Prefs(), listOf(h), setOf(Done(1, 10), Done(1, 11), Done(1, 20)), listOf(Session(5, 20, "إكسل", 1500, true), Session(6, 21, "إكسل", 300, false)), listOf(Mood(20, 4)))
        assertEquals(4, a.activeDays); assertEquals(3, a.daysOf(h)); assertEquals(1, a.candles(20)); assertEquals(0, a.candles(21))
        assertEquals(listOf("إكسل" to 1800), a.week(21))
        assertEquals("a removed habit keeps its days", 4, a.copy(everyHabit = listOf(h.copy(hidden = true))).activeDays)
    }
    /** By the calendar of Umm al-Qura. */
    @Test fun bothCalendarsAndBothClocks() {
        fun d(s: String) = LocalDate.parse(s).toEpochDay()
        assertEquals("16 رجب (7) 1448", Days.hijri(d("2026-12-25"))); assertEquals("1 رمضان (9) 1448", Days.hijri(d("2027-02-08"))); assertEquals(12, Days.monthNumber(d("2026-12-25")))
        try { assertEquals(listOf("12:05 ص", "9:00 ص", "12:00 م", "9:30 م"), listOf(5, 540, 720, 1290).map(Days::clock)); Days.h24 = true; assertEquals(listOf("0:05", "9:00", "12:00", "21:30"), listOf(5, 540, 720, 1290).map(Days::clock)) } finally { Days.h24 = false }
        assertTrue(Prefs.of(Prefs(h24 = true).rows()).h24); assertFalse(Prefs.of(emptyList()).h24)
    }
    @Test fun backupComesBackTheSame() {
        val b = BackupData(listOf(Habit(1, "مشي \"بعد العصر\"", "walk", 0, 100), Habit(2, "x", "target", 1, 100, true)), listOf(Done(1, 100)), listOf(Session(7, 100, "دبلوم", 1500, true)), listOf(Mood(100, 5, "يوم\nزين")), Prefs(onboarded = true, name = "مجيد", fields = listOf("إكسل", "أ,ب"), salary = 5000).rows())
        val r = Backup.read(Backup.write(b))!!
        assertEquals(b.habits, r.habits); assertEquals(b.done, r.done); assertEquals(b.sessions, r.sessions); assertEquals(b.moods, r.moods); assertEquals(Prefs.of(b.settings), Prefs.of(r.settings))
        assertNull(Backup.read("{}")); assertNull(Backup.read(Backup.write(b).dropLast(40))); assertNull(Backup.read("صورة"))
    }
    @Test fun wordsForNumbers() {
        assertEquals("ساعتين و5 د", time(7500)); assertEquals("0 د", time(20)); assertEquals("ساعة", time(3600)); assertEquals("يومين", days(2)); assertEquals("11 يوم", days(11)); assertEquals("5 أيام", days(5)); assertEquals("103 أيام", days(103))
        assertEquals("3500", com.imjeex.masar.ui.digits("٣٬٥٠٠")); assertEquals("12:05 ص", Days.clock(5)); assertEquals("3:00 م", Days.clock(900))
        val r = Run(1000, "x", 1500, 1_501_000); assertEquals(1500, r.left(1000)); assertEquals(1, r.left(1_500_001)); assertEquals(0, r.left(9_999_999)); assertEquals(Prefs(run = r), Prefs.of(Prefs(run = r).rows()))
    }
}
