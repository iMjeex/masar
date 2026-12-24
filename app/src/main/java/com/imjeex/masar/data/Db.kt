package com.imjeex.masar.data

import android.content.Context
import androidx.room3.AutoMigration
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

/** A daily habit. A removed one is only hidden: the days and points it brought stay. */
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
}

/** 2: money came. Each version is written down in app/schemas, so an update keeps what is there. */
@Database(entities = [Habit::class, Done::class, Session::class, Mood::class, Setting::class, Month::class, Income::class, Due::class, Plan::class, Category::class, Item::class, Spend::class], version = 2, autoMigrations = [AutoMigration(1, 2)])
abstract class MasarDb : RoomDatabase() {
    abstract fun dao(): MasarDao

    /** A backup takes the place of everything, or of nothing. */
    suspend fun replaceAll(b: BackupData) = withWriteTransaction {
        dao().run {
            wipeHabits(); wipeDone(); wipeSessions(); wipeMoods(); wipeSettings()
            putHabits(b.habits); putDone(b.done); putSessions(b.sessions); putMoods(b.moods); putSettings(b.settings)
            wipeMonths(); wipeIncomes(); wipeDues(); wipePlans(); wipeCategories(); wipeItems(); wipeSpends()
            b.money.run { putMonths(months); putIncomes(incomes); putDues(dues); putPlans(plans); putCategories(everyCategory); putItems(everyItem); putSpends(spends) }
        }
    }
    companion object {
        fun open(ctx: Context): MasarDb = Room.databaseBuilder<MasarDb>(ctx, "masar.db")
            .setDriver(AndroidSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    }
}
