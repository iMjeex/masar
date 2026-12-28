package com.imjeex.masar.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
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
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** The book is gone: no screen of it is left to come back to. */
    fun forget(id: Long) { stack.removeAll { (it is Screen.BookPage && it.id == id) || (it is Screen.Pdf && it.id == id) || (it is Screen.Kept && it.id == id) } }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** Opens the book where he left it. */
    fun open(b: Book) = go(Screen.Pdf(b.id, -1))
    /** At the nail when there is one, else where he left it. */
    fun carryOn(b: Book) { val n = b.nail ?: return open(b); go(Screen.Pdf(b.id, n.page, if (n.inText) n.offset else 0)) }
    fun goTo(b: Book, page: Int, offset: Int = 0, flash: Int = 0) = go(Screen.Pdf(b.id, page, offset, flash))

    companion object {
        /** The phone may close the app behind his back; coming back must land on the same book. */
        val Saver = listSaver<Nav, String>(
            save = { n -> n.stack.drop(1).map { s -> when (s) { is Screen.BookPage -> "book|${s.id}"; is Screen.Pdf -> "pdf|${s.id}"; is Screen.Kept -> "kept|${s.id}"; Screen.Shelves -> "book|0" } } },
            restore = { l -> Nav(listOf(Screen.Shelves) + l.map { val (k, x) = it.split("|"); val id = x.toLong(); when (k) { "text", "pdf" -> Screen.Pdf(id, -1); "kept" -> Screen.Kept(id); else -> Screen.BookPage(id) } }) })
    }
}
