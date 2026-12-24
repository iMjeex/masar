package com.imjeex.masar.data

import org.json.JSONArray
import org.json.JSONObject

data class BackupData(val habits: List<Habit>, val done: List<Done>, val sessions: List<Session>, val moods: List<Mood>, val settings: List<Setting>, val money: Money = Money())

/** The backup file: plain text, so it can be read again by any later version. */
object Backup {
    private const val VERSION = 2     // 2: money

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
        .toString(1)
    private fun <T> rows(l: List<T>, f: (T) -> List<Any>) = JSONArray(l.map { JSONArray(f(it)) })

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
        )
    }.getOrNull()
}
