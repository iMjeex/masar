package com.imjeex.masar.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.imjeex.masar.Tab
import com.imjeex.masar.data.Book

/** Where he is inside his books. */
sealed interface Screen {
    data object Shelves : Screen
    data class BookPage(val id: Long) : Screen
    /** The book itself, open. [page] -1: where he left it. [offset]: a letter of that page's text to be shown, with [flash] letters of it lit for a moment. [serial] tells two openings of the same place apart. */
    data class Pdf(val id: Long, val page: Int, val offset: Int = 0, val flash: Int = 0, val serial: Long = System.nanoTime()) : Screen
    /** Highlights, words and nails: of one book, or of all when [id] is 0. */
    data class Kept(val id: Long = 0) : Screen
}

class Nav(start: List<Screen> = listOf(Screen.Shelves)) {
    val stack = mutableStateListOf<Screen>().apply { addAll(start) }
    val top get() = stack.last()
    /** A book is open: it has the whole screen. */
    val reading get() = top is Screen.Pdf
    fun go(s: Screen) { stack.add(s) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }
    /** Where he came from when it was not from inside his books. */
    var out: () -> Unit = {}
    /** One step back: the screen he was on before this one, wherever that was. */
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (stack[0] != Screen.Shelves) out() }
    /** The book is gone: no screen of it is left to come back to. */
    fun forget(id: Long) { stack.removeAll { (it is Screen.BookPage && it.id == id) || (it is Screen.Pdf && it.id == id) || (it is Screen.Kept && it.id == id) }; if (stack.isEmpty()) { stack.add(Screen.Shelves); out() } }
    fun home() = put(listOf(Screen.Shelves))
    fun put(l: List<Screen>) { stack.clear(); stack.addAll(l) }

    /** Opens the book where he left it. */
    fun open(b: Book) = go(Screen.Pdf(b.id, -1))
    /** At the nail when there is one, else where he left it. */
    fun carryOn(b: Book) { val n = b.nail ?: return open(b); go(Screen.Pdf(b.id, n.page, if (n.inText) n.offset else 0)) }
    fun goTo(b: Book, page: Int, offset: Int = 0, flash: Int = 0) = go(Screen.Pdf(b.id, page, offset, flash))

    companion object {
        fun write(s: Screen) = when (s) { is Screen.BookPage -> "book|${s.id}"; is Screen.Pdf -> "pdf|${s.id}"; is Screen.Kept -> "kept|${s.id}"; Screen.Shelves -> "shelves|0" }
        fun read(t: String): Screen { val (k, x) = t.split("|"); val id = x.toLong(); return when (k) { "pdf" -> Screen.Pdf(id, -1); "kept" -> Screen.Kept(id); "book" -> Screen.BookPage(id); else -> Screen.Shelves } }
        /** The phone may close the app behind his back; coming back must land on the same book. */
        val Saver = listSaver<Nav, String>(save = { n -> n.stack.map(::write) }, restore = { l -> Nav(l.map(::read)) })
    }
}

/** A place in the app: a part of it, the page that is open in the money part and in his own, and where he is in his books. */
data class Place(val tab: Tab, val money: String = "home", val mine: String = "home", val books: List<Screen> = listOf(Screen.Shelves))

/**
 * The way he came. Every step to another place is remembered, and back takes exactly one of them: to the place he came from,
 * never to one he did not pass. Where a place was scrolled to is kept by the screens themselves.
 */
class Way(start: Tab = Tab.TODAY, val books: Nav = Nav()) {
    var tab by mutableStateOf(start); private set
    private var moneyPage by mutableStateOf("home"); private var myPage by mutableStateOf("home")
    private val behind = mutableStateListOf<Place>()
    /** Where each part was left when he went to another: chosen from the bar, it is there again. */
    private val left = mutableMapOf<Tab, Place>()
    val canGoBack get() = behind.isNotEmpty() || tab != Tab.TODAY
    init { books.out = ::back }
    private fun here() = Place(tab, moneyPage, myPage, books.stack.toList())
    private fun put(p: Place) { tab = p.tab; moneyPage = p.money; myPage = p.mine; if (books.stack.toList() != p.books) books.put(p.books) }
    /** To another place; this one is where back leads. */
    fun go(to: Tab, money: String = "home", mine: String = "home", book: List<Screen> = listOf(Screen.Shelves)) {
        val from = here(); val next = Place(to, money, mine, book); if (from == next) return
        if (to != tab) left[tab] = from; behind.add(from); if (behind.size > 40) behind.removeAt(0); put(next)
    }
    /** A part chosen from the bar opens as he left it, and at its first page when it is the one he is in. Going round the parts does not make the way back longer: each is on it once. */
    fun pick(to: Tab) { val p = if (to != tab) left[to] ?: Place(to) else Place(to); if (to != tab) behind.removeAll { it == p }; go(to, p.money, p.mine, p.books) }
    fun back() { left.remove(tab); val p = behind.removeLastOrNull() ?: Place(Tab.TODAY); put(p) }
    /** The page of a part, as its screen knows it: another one is a step on, and "home" is the step back. */
    private fun page(get: () -> String, on: (String) -> Unit) = object : MutableState<String> {
        override var value: String get() = get(); set(v) { if (v == get()) return; if (v == "home") back() else on(v) }
        override fun component1() = value; override fun component2(): (String) -> Unit = { value = it }
    }
    val money = page({ moneyPage }) { go(Tab.MONEY, money = it) }; val mine = page({ myPage }) { go(Tab.ME, mine = it) }

    companion object {
        private fun write(p: Place) = "${p.tab}~${p.money}~${p.mine}~" + p.books.joinToString(",", transform = Nav::write)
        private fun read(t: String) = t.split("~").let { Place(Tab.valueOf(it[0]), it[1], it[2], it[3].split(",").map(Nav::read)) }
        val Saver = listSaver<Way, String>(save = { w -> listOf(write(w.here()), "${w.left.size}") + (w.left.values + w.behind).map(::write) }, restore = { l -> Way().apply { put(read(l[0])); val n = l[1].toInt(); val all = l.drop(2).map(::read); all.take(n).forEach { left[it.tab] = it }; behind.addAll(all.drop(n)) } })
    }
}
