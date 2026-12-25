package com.imjeex.masar.data

import com.imjeex.masar.logic.Days

private fun n(n: Int, one: String, two: String, few: String, many: String) = when { n == 1 -> one; n == 2 -> two; n % 100 in 3..10 -> "$n $few"; else -> "$n $many" }
fun marksCount(x: Int) = if (x == 0) "ولا تظليل" else n(x, "تظليل واحد", "تظليلين", "تظليلات", "تظليل")
fun wordsCount(x: Int) = n(x, "مفردة وحدة", "مفردتين", "مفردات", "مفردة")
fun percent(n: Int) = "\u200E$n%"

/** "اليوم", "أمس", "قبل 5 أيام", counted in calendar days. */
fun agoLabel(at: Long, today: Long): String {
    val d = (today - Days.of(at, 0)).toInt()
    return when {
        d <= 0 -> "اليوم"; d == 1 -> "أمس"; d == 2 -> "قبل يومين"; d < 30 -> "قبل ${days(d)}"; d < 60 -> "قبل شهر"; d < 90 -> "قبل شهرين"
        d < 330 -> "قبل ${d / 30} شهور"; d < 700 -> "قبل سنة"; else -> "قبل أكثر من سنة"
    }
}

/** Turns a failure into one short sentence he can act on. */
fun sayError(e: Throwable?): String {
    val m = generateSequence(e) { it.cause }.joinToString(" ") { it.message.orEmpty() }
    return when {
        "ENOSPC" in m || m.contains("no space", true) || m.contains("disk is full", true) -> "المساحة في جوالك ما تكفي. فضّ شوي وجرّب مرة ثانية"
        e is SecurityException || "EACCES" in m || m.contains("permission denied", true) -> "ما عندي صلاحية أفتح هذا الملف. جرّب تختاره مرة ثانية"
        e is java.io.FileNotFoundException || "ENOENT" in m -> "الملف مو موجود. يمكن انحذف أو انتقل"
        e is OutOfMemoryError -> "الصفحة كبيرة على ذاكرة الجوال"
        m.contains("password", true) -> "الملف محمي بكلمة سر"
        else -> "صار خطأ وما كمل. جرّب مرة ثانية"
    }
}
