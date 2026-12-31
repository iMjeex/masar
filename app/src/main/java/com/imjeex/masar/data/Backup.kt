package com.imjeex.masar.data

import org.json.JSONArray
import org.json.JSONObject

data class BackupData(val habits: List<Habit>, val done: List<Done>, val sessions: List<Session>, val moods: List<Mood>, val settings: List<Setting>, val money: Money = Money(), val life: Life = Life(), val courses: List<Course> = emptyList())

/** The backup file: plain text, so it can be read again by any later version. */
object Backup {
    private const val VERSION = 5     // 2: money, 3: the week, books, journal, goals, sleep, 4: courses, 5: shelves, marks and words

    fun write(b: BackupData): String = JSONObject().put("app", "masar").put("version", VERSION)
        .put("habits", JSONArray(b.habits.map { JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("position", it.position).put("createdDay", it.createdDay).put("hidden", it.hidden) }))
        .put("done", JSONArray(b.done.map { JSONArray(listOf(it.habitId, it.day)) }))
        .put("sessions", JSONArray(b.sessions.map { JSONObject().put("id", it.id).put("day", it.day).put("field", it.field).put("seconds", it.seconds).put("candle", it.candle) }))
        .put("moods", JSONArray(b.moods.map { JSONObject().put("day", it.day).put("level", it.level).put("note", it.note) }))
        .put("settings", JSONObject().also { o -> b.settings.filter { it.name != "run" }.forEach { o.put(it.name, it.value) } })
        .put("money", b.money.run { JSONObject()
            .put("months", rows(months) { listOf(it.id, it.startedAt, it.salary, it.nextPay, it.closedAt ?: 0L) })
            .put("incomes", rows(incomes) { listOf(it.id, it.month, it.amount, it.source, it.at) })
            .put("dues", rows(dues) { listOf(it.id, it.month, it.kind, it.plan, it.name, it.amount, it.monthly, it.paidAt ?: 0L) })
            .put("plans", rows(plans) { listOf(it.id, it.kind, it.name, it.target, it.start, it.monthly, it.hidden) })
            .put("categories", rows(everyCategory) { listOf(it.id, it.name, it.icon, it.color, it.position, it.example, it.hidden) })
            .put("items", rows(everyItem) { listOf(it.id, it.category, it.name, it.hidden) })
            .put("spends", rows(spends) { listOf(it.id, it.month, it.category, it.item, it.amount, it.at, it.note) }) })
        .put("life", b.life.run { JSONObject()
            .put("events", rows(events) { listOf(it.id, it.title, it.day, it.part, it.minute, it.again, it.color, it.until, it.every, it.sound, it.loud, it.date, it.link, it.before, it.alarm) })
            .put("eventsDone", rows(eventsDone.toList()) { listOf(it.event, it.day) })
            .put("focus", rows(focus) { listOf(it.id, it.day, it.text, it.done) })
            .put("reviews", rows(reviews) { listOf(it.week, it.good, it.later, it.next) })
            .put("books", rows(books) { listOf(it.id, it.title, it.author, it.pages, it.page, it.color, it.state, it.startedDay, it.doneDay, it.language, it.shelfId, JSONArray(it.tags), it.hash, it.addedAt, it.customCover, it.coverAt, it.lastOpenedAt, it.lastOffset, it.lastSnippet, it.text) + (it.nail?.run { listOf(page, inText, offset, fraction.toDouble(), snippet, at) } ?: emptyList()) })
            .put("order", rows(books) { listOf(it.id, it.position) })
            .put("readings", rows(readings) { listOf(it.id, it.book, it.day, it.pages, it.seconds) })
            .put("shelves", rows(shelves) { listOf(it.id, it.name, it.position) })
            .put("marks", rows(marks) { listOf(it.id, it.bookId, it.page, it.start, it.end, it.text, JSONArray(it.tags), it.note, it.createdAt) })
            .put("words", rows(words) { listOf(it.id, it.bookId, it.word, it.sentence, it.meaning, it.page, it.createdAt) })
            .put("journal", rows(journal) { listOf(it.day, it.text, it.good1, it.good2, it.good3) })
            .put("aims", rows(aims) { listOf(it.id, it.title, it.icon, it.pin, it.plan, it.doneDay, it.hidden) })
            .put("steps", rows(steps) { listOf(it.id, it.aim, it.text, it.done) })
            .put("sleeps", rows(sleeps) { listOf(it.start, it.stop) }) })
        .put("courses", rows(b.courses) { listOf(it.id, it.name, it.icon, it.length, it.day, it.since, it.doneDay, it.goneDay) })
        .toString(1)
    private fun <T> rows(l: List<T>, f: (T) -> List<Any>) = JSONArray(l.map { JSONArray(f(it)) })
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }

    /** Null when the file is not one of ours or is cut off. Nothing is written before the whole file has been understood. */
    fun read(text: String): BackupData? = runCatching {
        val o = JSONObject(text)
        if (o.getString("app") != "masar" || o.getInt("version") > VERSION) return null
        fun <T> list(k: String, f: (JSONArray, Int) -> T): List<T> = o.getJSONArray(k).let { a -> List(a.length()) { f(a, it) } }
        val s = o.getJSONObject("settings")
        BackupData(
            list("habits") { a, i -> a.getJSONObject(i).let { Habit(it.getLong("id"), it.getString("name"), it.getString("icon"), it.getInt("position"), it.getLong("createdDay"), it.getBoolean("hidden")) } },
            list("done") { a, i -> a.getJSONArray(i).let { Done(it.getLong(0), it.getLong(1)) } },
            list("sessions") { a, i -> a.getJSONObject(i).let { Session(it.getLong("id"), it.getLong("day"), it.getString("field"), it.getInt("seconds"), it.getBoolean("candle")) } },
            list("moods") { a, i -> a.getJSONObject(i).let { Mood(it.getLong("day"), it.getInt("level").coerceIn(1, 5), it.getString("note")) } },
            s.keys().asSequence().map { Setting(it, s.getString(it)) }.toList(),
            // a file from before money has none of it
            o.optJSONObject("money")?.let { p ->
                fun <T> all(k: String, f: (JSONArray) -> T): List<T> = p.getJSONArray(k).let { a -> List(a.length()) { f(a.getJSONArray(it)) } }
                Money(
                    all("months") { Month(it.getLong(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getLong(4).takeIf { t -> t > 0 }) },
                    all("incomes") { Income(it.getLong(0), it.getLong(1), it.getLong(2), it.getString(3), it.getLong(4)) },
                    all("dues") { Due(it.getLong(0), it.getLong(1), it.getInt(2).coerceIn(0, 2), it.getLong(3), it.getString(4), it.getLong(5), it.getBoolean(6), it.getLong(7).takeIf { t -> t > 0 }) },
                    all("plans") { Plan(it.getLong(0), it.getInt(1).coerceIn(1, 2), it.getString(2), it.getLong(3), it.getLong(4), it.getLong(5), it.getBoolean(6)) },
                    all("categories") { Category(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), it.getInt(4), it.getBoolean(5), it.getBoolean(6)) },
                    all("items") { Item(it.getLong(0), it.getLong(1), it.getString(2), it.getBoolean(3)) },
                    all("spends") { Spend(it.getLong(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getLong(4), it.getLong(5), it.getString(6)) },
                )
            } ?: Money(),
            o.optJSONObject("life")?.let { p ->
                fun <T> all(k: String, f: (JSONArray) -> T): List<T> = p.getJSONArray(k).let { a -> List(a.length()) { f(a.getJSONArray(it)) } }
                Life(
                    all("events") { Event(it.getLong(0), it.getString(1), it.getLong(2), it.getInt(3).coerceIn(0, 2), it.getInt(4).coerceIn(-1, 1439), it.getBoolean(5), it.getInt(6), it.getLong(7), it.optInt(8, 0), it.optString(9, ""), it.optBoolean(10, false), it.optInt(11, 0).coerceIn(0, 127), it.optLong(12, 0), it.optInt(13, Event.HALF).coerceIn(0, 3), it.optBoolean(14, false)) },
                    all("eventsDone") { EventDone(it.getLong(0), it.getLong(1)) }.toSet(),
                    all("focus") { Focus(it.getLong(0), it.getLong(1), it.getString(2), it.getBoolean(3)) },
                    all("reviews") { Review(it.getLong(0), it.getString(1), it.getString(2), it.getString(3)) },
                    all("books") { Book(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), it.getInt(4), it.getInt(5), it.getInt(6).coerceIn(0, 2), it.getLong(7), it.getLong(8), it.optString(9, "ar"), it.optLong(10, 0), it.optJSONArray(11).strings(), it.optString(12, ""), it.optLong(13, 0), it.optBoolean(14, false), it.optLong(15, 0), it.optLong(16, 0), it.optInt(17, 0), it.optString(18, ""), it.optInt(19, 0).coerceIn(0, 3),
                        if (it.length() < 26) null else Nail(it.getInt(20), it.getBoolean(21), it.getInt(22), it.getDouble(23).toFloat(), it.getString(24), it.getLong(25))) },
                    all("readings") { Reading(it.getLong(0), it.getLong(1), it.getLong(2), it.getInt(3), it.optLong(4, 0)) },
                    all("journal") { Journal(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4)) },
                    all("aims") { Aim(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), it.getLong(4), it.getLong(5), it.getBoolean(6)) },
                    all("steps") { Step(it.getLong(0), it.getLong(1), it.getString(2), it.getBoolean(3)) },
                    all("sleeps") { Sleep(it.getLong(0), it.getLong(1)) },
                ).let { l -> val at = all("order") { it.getLong(0) to it.getInt(1) }.toMap(); if (at.isEmpty()) l else l.copy(books = l.books.map { b -> b.copy(position = at[b.id] ?: 0) }) }.let { l -> if (!p.has("shelves")) l else l.copy(shelves = all("shelves") { Shelf(it.getLong(0), it.getString(1), it.getInt(2)) },
                    marks = all("marks") { Highlight(it.getLong(0), it.getLong(1), it.getInt(2), it.getInt(3), it.getInt(4), it.getString(5), it.getJSONArray(6).strings(), it.getString(7), it.getLong(8)) },
                    words = all("words") { Word(it.getLong(0), it.getLong(1), it.getString(2), it.getString(3), it.getString(4), it.getInt(5), it.getLong(6)) }) }
            } ?: Life(),
            o.optJSONArray("courses")?.let { a -> List(a.length()) { i -> a.getJSONArray(i).let { Course(it.getLong(0), it.getString(1), it.getString(2), it.getInt(3), it.getLong(4), it.getLong(5), it.getLong(6), it.getLong(7)) } } } ?: emptyList(),
        )
    }.getOrNull()
}
