package com.imjeex.masar.data

import org.json.JSONArray
import org.json.JSONObject

data class BackupData(val habits: List<Habit>, val done: List<Done>, val sessions: List<Session>, val moods: List<Mood>, val settings: List<Setting>)

/** The backup file: plain text, so it can be read again by any later version. */
object Backup {
    private const val VERSION = 1

    fun write(b: BackupData): String = JSONObject().put("app", "masar").put("version", VERSION)
        .put("habits", JSONArray(b.habits.map { JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("position", it.position).put("createdDay", it.createdDay).put("hidden", it.hidden) }))
        .put("done", JSONArray(b.done.map { JSONArray(listOf(it.habitId, it.day)) }))
        .put("sessions", JSONArray(b.sessions.map { JSONObject().put("id", it.id).put("day", it.day).put("field", it.field).put("seconds", it.seconds).put("candle", it.candle) }))
        .put("moods", JSONArray(b.moods.map { JSONObject().put("day", it.day).put("level", it.level).put("note", it.note) }))
        .put("settings", JSONObject().also { o -> b.settings.filter { it.name != "run" }.forEach { o.put(it.name, it.value) } })
        .toString(1)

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
        )
    }.getOrNull()
}
