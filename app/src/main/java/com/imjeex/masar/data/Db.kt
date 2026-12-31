package com.imjeex.masar.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import androidx.room3.withWriteTransaction
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/** A daily habit. A removed one is only hidden: the days it brought stay. */
@Entity(tableName = "habit")
data class Habit(@PrimaryKey val id: Long, val name: String, val icon: String, val position: Int, val createdDay: Long, val hidden: Boolean = false)

/** A habit done on a day (days since 1970, by the user's own start of day). */
@Entity(tableName = "habit_done", primaryKeys = ["habitId", "day"], indices = [Index("day")])
data class Done(val habitId: Long, val day: Long)

/** Learning time. [id] is the moment it began, so finishing it twice writes one row. [candle]: it was finished to the end. */
@Entity(tableName = "session", indices = [Index("day")])
data class Session(@PrimaryKey val id: Long, val day: Long, val field: String, val seconds: Int, val candle: Boolean)

/** How the day was: 1 bad … 5 excellent. */
@Entity(tableName = "mood")
data class Mood(@PrimaryKey val day: Long, val level: Int, val note: String = "")

@Entity(tableName = "setting")
data class Setting(@PrimaryKey val name: String, val value: String)

@Dao
interface MasarDao {
    @Query("SELECT * FROM habit ORDER BY position, id") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM habit_done") fun done(): Flow<List<Done>>
    @Query("SELECT * FROM session ORDER BY id") fun sessions(): Flow<List<Session>>
    @Query("SELECT * FROM mood ORDER BY day") fun moods(): Flow<List<Mood>>
    @Query("SELECT * FROM setting") fun settings(): Flow<List<Setting>>

    @Query("SELECT * FROM habit ORDER BY position, id") suspend fun habitList(): List<Habit>
    @Query("SELECT * FROM habit_done") suspend fun doneList(): List<Done>
    @Query("SELECT * FROM session ORDER BY id") suspend fun sessionList(): List<Session>
    @Query("SELECT * FROM mood ORDER BY day") suspend fun moodList(): List<Mood>
    @Query("SELECT * FROM setting") suspend fun settingList(): List<Setting>

    @Upsert suspend fun putHabits(h: List<Habit>)
    @Upsert suspend fun putDone(d: List<Done>)
    @Upsert suspend fun putSessions(s: List<Session>)
    @Upsert suspend fun putMoods(m: List<Mood>)
    @Upsert suspend fun putSettings(s: List<Setting>)

    @Query("DELETE FROM habit_done WHERE habitId = :id AND day = :day") suspend fun undo(id: Long, day: Long): Int
    @Query("DELETE FROM mood WHERE day = :day") suspend fun clearMood(day: Long)
    @Query("DELETE FROM habit") suspend fun wipeHabits()
    @Query("DELETE FROM habit_done") suspend fun wipeDone()
    @Query("DELETE FROM session") suspend fun wipeSessions()
    @Query("DELETE FROM mood") suspend fun wipeMoods()
    @Query("DELETE FROM setting") suspend fun wipeSettings()

    // money
    @Query("SELECT * FROM money_month ORDER BY startedAt, id") fun months(): Flow<List<Month>>
    @Query("SELECT * FROM money_month ORDER BY startedAt, id") suspend fun monthList(): List<Month>
    @Upsert suspend fun putMonths(l: List<Month>)
    @Query("DELETE FROM money_month") suspend fun wipeMonths()
    @Query("SELECT * FROM money_income ORDER BY id") fun incomes(): Flow<List<Income>>
    @Query("SELECT * FROM money_income ORDER BY id") suspend fun incomeList(): List<Income>
    @Upsert suspend fun putIncomes(l: List<Income>)
    @Query("DELETE FROM money_income") suspend fun wipeIncomes()
    @Query("SELECT * FROM money_due ORDER BY id") fun dues(): Flow<List<Due>>
    @Query("SELECT * FROM money_due ORDER BY id") suspend fun dueList(): List<Due>
    @Upsert suspend fun putDues(l: List<Due>)
    @Query("DELETE FROM money_due") suspend fun wipeDues()
    @Query("SELECT * FROM money_plan ORDER BY id") fun plans(): Flow<List<Plan>>
    @Query("SELECT * FROM money_plan ORDER BY id") suspend fun planList(): List<Plan>
    @Upsert suspend fun putPlans(l: List<Plan>)
    @Query("DELETE FROM money_plan") suspend fun wipePlans()
    @Query("SELECT * FROM money_category ORDER BY position, id") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM money_category ORDER BY position, id") suspend fun categoryList(): List<Category>
    @Upsert suspend fun putCategories(l: List<Category>)
    @Query("DELETE FROM money_category") suspend fun wipeCategories()
    @Query("SELECT * FROM money_item ORDER BY id") fun items(): Flow<List<Item>>
    @Query("SELECT * FROM money_item ORDER BY id") suspend fun itemList(): List<Item>
    @Upsert suspend fun putItems(l: List<Item>)
    @Query("DELETE FROM money_item") suspend fun wipeItems()
    @Query("SELECT * FROM money_spend ORDER BY at, id") fun spends(): Flow<List<Spend>>
    @Query("SELECT * FROM money_spend ORDER BY at, id") suspend fun spendList(): List<Spend>
    @Upsert suspend fun putSpends(l: List<Spend>)
    @Query("DELETE FROM money_spend") suspend fun wipeSpends()
    @Query("DELETE FROM money_month WHERE id = :id") suspend fun dropMonth(id: Long)
    @Query("DELETE FROM money_income WHERE month = :month") suspend fun dropIncomes(month: Long)
    @Query("DELETE FROM money_due WHERE month = :month") suspend fun dropDues(month: Long)
    @Query("DELETE FROM money_spend WHERE month = :month") suspend fun dropSpends(month: Long)
    @Query("DELETE FROM money_income WHERE id = :id") suspend fun dropIncome(id: Long)
    @Query("DELETE FROM money_due WHERE id = :id") suspend fun dropDue(id: Long)
    @Query("DELETE FROM money_spend WHERE id = :id") suspend fun dropSpend(id: Long)

    @Query("SELECT * FROM course ORDER BY id") fun courses(): Flow<List<Course>>
    @Query("SELECT * FROM course ORDER BY id") suspend fun courseList(): List<Course>
    @Upsert suspend fun putCourses(l: List<Course>)
    @Query("DELETE FROM course") suspend fun wipeCourses()
    @Query("UPDATE session SET field = :new WHERE field = :old AND day BETWEEN :from AND :to") suspend fun renameField(old: String, new: String, from: Long, to: Long)

    // ---- the third stage
    @Query("SELECT * FROM event ORDER BY id") fun events(): Flow<List<Event>>
    @Query("SELECT * FROM event ORDER BY id") suspend fun eventList(): List<Event>
    @Upsert suspend fun putEvents(l: List<Event>)
    @Query("DELETE FROM event") suspend fun wipeEvents()
    @Query("SELECT * FROM event_done ORDER BY day") fun eventsDone(): Flow<List<EventDone>>
    @Query("SELECT * FROM event_done ORDER BY day") suspend fun eventDoneList(): List<EventDone>
    @Upsert suspend fun putEventsDone(l: List<EventDone>)
    @Query("DELETE FROM event_done") suspend fun wipeEventsDone()
    @Query("SELECT * FROM focus ORDER BY id") fun focus(): Flow<List<Focus>>
    @Query("SELECT * FROM focus ORDER BY id") suspend fun focusList(): List<Focus>
    @Upsert suspend fun putFocus(l: List<Focus>)
    @Query("DELETE FROM focus") suspend fun wipeFocus()
    @Query("SELECT * FROM review ORDER BY week") fun reviews(): Flow<List<Review>>
    @Query("SELECT * FROM review ORDER BY week") suspend fun reviewList(): List<Review>
    @Upsert suspend fun putReviews(l: List<Review>)
    @Query("DELETE FROM review") suspend fun wipeReviews()
    /** The one he only looks into too: its number is below zero. */
    @Query("SELECT * FROM book ORDER BY id") fun books(): Flow<List<Book>>
    @Query("SELECT * FROM book WHERE id > 0 ORDER BY id") suspend fun bookList(): List<Book>
    @Upsert suspend fun putBooks(l: List<Book>)
    @Query("DELETE FROM book") suspend fun wipeBooks()
    @Query("SELECT * FROM reading WHERE book >= 0 ORDER BY id") fun readings(): Flow<List<Reading>>
    @Query("SELECT * FROM reading WHERE book >= 0 ORDER BY id") suspend fun readingList(): List<Reading>
    @Upsert suspend fun putReadings(l: List<Reading>)
    @Query("DELETE FROM reading") suspend fun wipeReadings()
    @Query("SELECT * FROM journal ORDER BY day") fun journal(): Flow<List<Journal>>
    @Query("SELECT * FROM journal ORDER BY day") suspend fun journalList(): List<Journal>
    @Upsert suspend fun putJournal(l: List<Journal>)
    @Query("DELETE FROM journal") suspend fun wipeJournal()
    @Query("SELECT * FROM aim ORDER BY id") fun aims(): Flow<List<Aim>>
    @Query("SELECT * FROM aim ORDER BY id") suspend fun aimList(): List<Aim>
    @Upsert suspend fun putAims(l: List<Aim>)
    @Query("DELETE FROM aim") suspend fun wipeAims()
    @Query("SELECT * FROM step ORDER BY id") fun steps(): Flow<List<Step>>
    @Query("SELECT * FROM step ORDER BY id") suspend fun stepList(): List<Step>
    @Upsert suspend fun putSteps(l: List<Step>)
    @Query("DELETE FROM step") suspend fun wipeSteps()
    @Query("SELECT * FROM sleep ORDER BY start") fun sleeps(): Flow<List<Sleep>>
    @Query("SELECT * FROM sleep ORDER BY start") suspend fun sleepList(): List<Sleep>
    @Upsert suspend fun putSleeps(l: List<Sleep>)
    @Query("DELETE FROM sleep") suspend fun wipeSleeps()
    @Query("DELETE FROM event WHERE id = :id") suspend fun dropEvent(id: Long)
    @Query("DELETE FROM event_done WHERE event = :event AND day = :day") suspend fun undoEvent(event: Long, day: Long): Int
    /** What was ticked goes with its event to a new place. */
    @Query("DELETE FROM event_done WHERE event = :id") suspend fun dropTicks(id: Long)
    @Query("DELETE FROM focus WHERE id = :id") suspend fun dropFocus(id: Long)
    @Query("DELETE FROM journal WHERE day = :day") suspend fun dropJournal(day: Long)
    @Query("DELETE FROM step WHERE id = :id") suspend fun dropStep(id: Long)
    @Query("DELETE FROM sleep WHERE start = :start") suspend fun dropSleep(start: Long)
}

/** The library: what the readers write while a book is open, and what is kept beside it. */
@Dao
interface BooksDao {
    @Query("SELECT * FROM shelf ORDER BY position") fun shelves(): Flow<List<Shelf>>
    @Query("SELECT * FROM shelf ORDER BY position") suspend fun shelfList(): List<Shelf>
    @Query("SELECT * FROM highlight ORDER BY bookId, page, start") fun highlights(): Flow<List<Highlight>>
    @Query("SELECT * FROM highlight WHERE bookId >= 0 ORDER BY bookId, page, start") suspend fun highlightList(): List<Highlight>
    @Query("SELECT * FROM word ORDER BY createdAt DESC") fun words(): Flow<List<Word>>
    @Query("SELECT * FROM word WHERE bookId >= 0 ORDER BY createdAt DESC") suspend fun wordList(): List<Word>

    @Query("SELECT * FROM book WHERE id = :id") suspend fun book(id: Long): Book?
    @Query("SELECT * FROM book WHERE hash = :hash AND id > 0 LIMIT 1") suspend fun bookWithHash(hash: String): Book?
    @Query("SELECT * FROM page_text WHERE bookId = :id ORDER BY page") suspend fun pages(id: Long): List<PageText>
    @Query("SELECT COUNT(*) FROM page_text WHERE bookId = :id") suspend fun pagesOf(id: Long): Int
    @Query("SELECT text FROM page_text WHERE bookId = :id AND page = :page") suspend fun pageText(id: Long, page: Int): String?
    @Query("SELECT * FROM page_text WHERE bookId = :id AND instr(text, :word) > 0 ORDER BY page") suspend fun pagesWith(id: Long, word: String): List<PageText>
    @Query("SELECT * FROM highlight WHERE bookId = :id AND page = :page") suspend fun highlightsOn(id: Long, page: Int): List<Highlight>
    @Query("SELECT * FROM highlight WHERE id = :id") suspend fun highlight(id: Long): Highlight?
    @Query("SELECT * FROM reading WHERE day = :day AND book = :id ORDER BY id DESC LIMIT 1") suspend fun readingOn(day: Long, id: Long): Reading?

    @Query("SELECT * FROM book WHERE id < 0") suspend fun guests(): List<Book>
    @Query("UPDATE page_text SET bookId = :to WHERE bookId = :from") suspend fun movePages(from: Long, to: Long)
    @Query("UPDATE highlight SET bookId = :to WHERE bookId = :from") suspend fun moveHighlights(from: Long, to: Long)
    @Query("UPDATE word SET bookId = :to WHERE bookId = :from") suspend fun moveWords(from: Long, to: Long)
    @Query("UPDATE reading SET book = :to WHERE book = :from") suspend fun moveReadings(from: Long, to: Long)
    @Query("DELETE FROM reading WHERE book = :id") suspend fun dropReadings(id: Long)

    @Upsert suspend fun putBook(b: Book)
    @Upsert suspend fun putPages(l: List<PageText>)
    @Upsert suspend fun putShelves(l: List<Shelf>)
    @Upsert suspend fun putHighlights(l: List<Highlight>)
    @Upsert suspend fun putWords(l: List<Word>)
    @Upsert suspend fun putReading(r: Reading)

    /** One page turn writes one row and nothing else. */
    @Query("UPDATE book SET lastOpenedAt = :at, page = :page + 1, lastOffset = :offset, lastSnippet = :snippet WHERE id = :id") suspend fun setPlace(id: Long, at: Long, page: Int, offset: Int, snippet: String)

    @Query("DELETE FROM book WHERE id = :id") suspend fun dropBook(id: Long)
    @Query("DELETE FROM page_text WHERE bookId = :id") suspend fun dropPages(id: Long)
    @Query("DELETE FROM highlight WHERE bookId = :id") suspend fun dropHighlights(id: Long)
    @Query("DELETE FROM word WHERE bookId = :id") suspend fun dropWords(id: Long)
    @Query("DELETE FROM highlight WHERE id = :id") suspend fun deleteHighlight(id: Long)
    @Query("DELETE FROM word WHERE id = :id") suspend fun deleteWord(id: Long)
    @Query("DELETE FROM shelf WHERE id = :id") suspend fun deleteShelf(id: Long)
    @Query("UPDATE book SET shelfId = 0 WHERE shelfId = :id") suspend fun offShelf(id: Long)
    @Query("DELETE FROM setting WHERE name = :name") suspend fun dropFixes(name: String)
    @Query("DELETE FROM shelf") suspend fun wipeShelves()
    @Query("DELETE FROM highlight") suspend fun wipeHighlights()
    @Query("DELETE FROM word") suspend fun wipeWords()
}

/** 2: money came. 3: the week, books, journal, goals and sleep. 4: courses, and how an activity comes back and sounds. 5: books that are read here, with their shelves, marks and words. 6: when an appointment is told. 7: his own order of the books. Each version is written down in app/schemas, so an update keeps what is there. */
@Database(entities = [Habit::class, Done::class, Session::class, Mood::class, Setting::class, Month::class, Income::class, Due::class, Plan::class, Category::class, Item::class, Spend::class,
    Event::class, EventDone::class, Focus::class, Review::class, Book::class, Reading::class, Journal::class, Aim::class, Step::class, Sleep::class, Course::class,
    Shelf::class, PageText::class, Highlight::class, Word::class], version = 7, autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4), AutoMigration(4, 5), AutoMigration(5, 6), AutoMigration(6, 7)])
@ColumnTypeConverters(Lists::class)
abstract class MasarDb : RoomDatabase() {
    abstract fun dao(): MasarDao
    abstract fun booksDao(): BooksDao

    /** A backup takes the place of everything, or of nothing. */
    suspend fun replaceAll(b: BackupData) = withWriteTransaction {
        dao().run {
            wipeHabits(); wipeDone(); wipeSessions(); wipeMoods(); wipeSettings()
            putHabits(b.habits); putDone(b.done); putSessions(b.sessions); putMoods(b.moods); putSettings(b.settings); wipeCourses(); putCourses(b.courses)
            wipeMonths(); wipeIncomes(); wipeDues(); wipePlans(); wipeCategories(); wipeItems(); wipeSpends()
            b.money.run { putMonths(months); putIncomes(incomes); putDues(dues); putPlans(plans); putCategories(everyCategory); putItems(everyItem); putSpends(spends) }
            wipeEvents(); wipeEventsDone(); wipeFocus(); wipeReviews(); wipeBooks(); wipeReadings(); wipeJournal(); wipeAims(); wipeSteps(); wipeSleeps()
            b.life.run { putEvents(events); putEventsDone(eventsDone.toList()); putFocus(focus); putReviews(reviews); putBooks(books); putReadings(readings); putJournal(journal); putAims(aims); putSteps(steps); putSleeps(sleeps) }
            booksDao().run { wipeShelves(); wipeHighlights(); wipeWords(); b.life.run { putShelves(shelves); putHighlights(marks); putWords(words) } }
        }
    }
    /** All that is in [which], or nothing of it. */
    suspend fun wipe(which: Set<com.imjeex.masar.Anew>) = withWriteTransaction {
        val d = dao(); val b = booksDao()
        which.forEach { w -> when (w) {
            com.imjeex.masar.Anew.MEDALS, com.imjeex.masar.Anew.TREE -> {}     // they are counted from the rest: only from where changes
            com.imjeex.masar.Anew.DAYS -> d.wipeDone(); com.imjeex.masar.Anew.CANDLES -> d.wipeSessions(); com.imjeex.masar.Anew.MOODS -> d.wipeMoods(); com.imjeex.masar.Anew.DIARY -> d.wipeJournal()
            com.imjeex.masar.Anew.COURSES -> { val l = d.courseList(); val open = l.filter { it.open }.map { it.name }.toMutableSet(); d.putCourses(l.filter { it.doneDay > 0 }.map { x -> if (x.finished && open.add(x.name)) x.copy(doneDay = 0) else x.copy(doneDay = 0, goneDay = maxOf(x.goneDay, x.doneDay + 1)) }) }
            com.imjeex.masar.Anew.PLACES -> { d.wipeReadings(); d.putBooks(d.bookList().map { it.copy(page = 0, state = Book.WANT, startedDay = 0, doneDay = 0, lastOpenedAt = 0, lastOffset = 0, lastSnippet = "") }) }
            com.imjeex.masar.Anew.MARKS -> { b.wipeHighlights(); b.wipeWords(); d.putBooks(d.bookList().map { it.copy(nail = null) }) }
        } }
    }
    suspend fun swap(old: Series, new: Series) = withWriteTransaction { dao().run { old.events.forEach { dropEvent(it.id); dropTicks(it.id) }; putEvents(new.events); putEventsDone(new.done.toList()) } }
    companion object {
        fun open(ctx: Context): MasarDb = Room.databaseBuilder<MasarDb>(ctx, "masar.db")
            .setDriver(AndroidSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    }
}
