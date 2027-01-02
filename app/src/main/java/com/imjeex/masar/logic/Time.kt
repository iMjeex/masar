package com.imjeex.masar.logic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The one place that says what time it is, so a test can set it. */
object Clock {
    @Volatile var now: () -> Long = System::currentTimeMillis
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun minuteOfDay(ms: Long = now()): Int = Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }
}

object Days {
    /** The day a moment belongs to when the day begins at [start] (minutes after midnight). Before it, it is still yesterday. */
    fun of(ms: Long, start: Int, zone: ZoneId = Clock.zone): Long =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().minusMinutes(start.toLong()).toLocalDate().toEpochDay()

    private val names = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
    private val months = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    fun date(ms: Long): String = Instant.ofEpochMilli(ms).atZone(Clock.zone).let { "${names[it.dayOfWeek.value - 1]} ${it.dayOfMonth} ${months[it.monthValue - 1]}" }
    /** When something was: "اليوم 6:27 م", "أمس 9:10 م", "الخميس 31 ديسمبر، 9:31 م". By the calendar, as a bank's message says it; the year is said once it may be mistaken. */
    fun stampOf(ms: Long, now: Long): String { val time = clock(Clock.minuteOfDay(ms)); return when (of(now, 0) - of(ms, 0)) { 0L -> "اليوم $time"; 1L -> "أمس $time"; else -> "${full(of(ms, 0), now)}، $time" } }
    fun full(day: Long, now: Long): String = dayDate(day) + if (of(now, 0) - day > 330) " ${LocalDate.ofEpochDay(day).year}" else ""
    fun dayDate(day: Long): String = LocalDate.ofEpochDay(day).let { "${names[it.dayOfWeek.value - 1]} ${it.dayOfMonth} ${months[it.monthValue - 1]}" }
    /** The month whose salary runs until [nextPay]: until 27 January it is "ديسمبر", also when it came a little early or late. */
    fun salaryMonth(nextPay: Long): String = months[LocalDate.ofEpochDay(nextPay).minusMonths(1).monthValue - 1]
    fun monthNumber(day: Long): Int = LocalDate.ofEpochDay(day).monthValue
    fun month(day: Long): String = months[LocalDate.ofEpochDay(day).monthValue - 1]
    fun weekday(day: Long): String = names[LocalDate.ofEpochDay(day).dayOfWeek.value - 1]
    /** One letter for the row of days: ح ن ث ر خ ج س. */
    fun letter(day: Long): String = listOf("ن", "ث", "ر", "خ", "ج", "س", "ح")[LocalDate.ofEpochDay(day).dayOfWeek.value - 1]

    /** The day by the calendar of Umm al-Qura, with the number of its month: "16 رجب (7) 1448". */
    fun hijri(day: Long): String = HijrahDate.from(LocalDate.ofEpochDay(day)).let { val m = it.get(ChronoField.MONTH_OF_YEAR); "${it.get(ChronoField.DAY_OF_MONTH)} ${hijriMonths[m - 1]} ($m) ${it.get(ChronoField.YEAR)}" }
    private val hijriMonths = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")

    /** He reads the clock with 24 hours. It follows his settings, and every screen that shows a time follows it. */
    var h24 by mutableStateOf(false)
    fun clock(minute: Int): String {
        val h = minute / 60; val m = minute % 60; if (h24) return "$h:${m.toString().padStart(2, '0')}"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12:${m.toString().padStart(2, '0')} ${if (h < 12) "ص" else "م"}"
    }
    /** "1:05": minutes and seconds left. */
    fun span(s: Int): String = "\u200E${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    fun stamp(ms: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US).format(Instant.ofEpochMilli(ms).atZone(Clock.zone))
}

/** The greeting follows the hour he woke up, not the sun: three in the afternoon can be a morning. */
fun greeting(minute: Int, wake: Int): String = when (((minute - wake) % 1440 + 1440) % 1440 / 60) {
    in 0..4 -> "صباح الخير"
    in 5..9 -> "يومك سعيد"
    in 10..15 -> "مساء الخير"
    else -> "وقت راحتك"
}

/** Where the sun stands over النماص, worked out on the phone (NOAA's short formulas; good to a fraction of a degree). */
object Sun {
    private const val LAT = 19.12
    private const val LON = 42.13
    private const val R = PI / 180

    private fun place(ms: Long): Pair<Double, Double> {   // altitude, hour angle (degrees, below 0 = before noon)
        val d = ms / 86_400_000.0 + 2440587.5 - 2451545.0
        val g = (357.529 + 0.98560028 * d) * R
        val l = (280.459 + 0.98564736 * d + 1.915 * sin(g) + 0.020 * sin(2 * g)) * R
        val e = (23.439 - 0.00000036 * d) * R
        val ra = atan2(cos(e) * sin(l), cos(l)) / R
        val dec = asin(sin(e) * sin(l))
        val sidereal = (18.697374558 + 24.06570982441908 * d) * 15 + LON
        var h = (sidereal - ra) % 360; if (h > 180) h -= 360; if (h < -180) h += 360
        return asin(sin(LAT * R) * sin(dec) + cos(LAT * R) * cos(dec) * cos(h * R)) / R to h
    }
    fun altitude(ms: Long): Double = place(ms).first
    fun rising(ms: Long): Boolean = place(ms).second < 0

    /** The minute of the day the sun passes [altitude] in the morning or in the evening. -0.83 is sunrise and sunset. */
    fun minute(day: LocalDate, morning: Boolean, altitude: Double = -0.83, zone: ZoneId = Clock.zone): Int {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val range = if (morning) 0..719 else 1439 downTo 720
        return range.first { altitude(start + it * 60_000L) >= altitude }
    }
    /** Degrees west of noon: below 0 in the morning, about ±82 to ±98 at sunrise and sunset here. */
    fun hourAngle(ms: Long): Double = place(ms).second
}

fun smooth(a: Float, b: Float, x: Float): Float { val u = ((x - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }
