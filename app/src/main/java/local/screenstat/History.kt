package local.screenstat

import android.content.Context
import androidx.room.*

@Entity(tableName = "days")
internal data class SavedDay(
    @PrimaryKey val day: Long, // local calendar date as epochDay
    val zone: String,
    val updated: Long,
    val incomplete: Boolean,
    val closed: Boolean
)

@Entity(tableName = "durations", primaryKeys = ["day", "pkg"],
    foreignKeys = [ForeignKey(entity = SavedDay::class, parentColumns = ["day"],
        childColumns = ["day"], onDelete = ForeignKey.CASCADE)])
internal data class DurationRow(val day: Long, val pkg: String, val ms: Long)

@Entity(tableName = "apps")
internal data class SavedApp(@PrimaryKey val pkg: String, val name: String)

internal fun shouldReplace(old: SavedDay?, next: SavedDay): Boolean =
    old == null || (old.zone == next.zone && next.updated >= old.updated &&
        !(old.closed && (!next.closed || !old.incomplete && next.incomplete)))

@Dao
internal abstract class HistoryDao {
    @Query("SELECT * FROM days WHERE day BETWEEN :first AND :last")
    abstract fun days(first: Long, last: Long): List<SavedDay>

    @Query("SELECT * FROM durations WHERE day BETWEEN :first AND :last")
    abstract fun durations(first: Long, last: Long): List<DurationRow>

    @Transaction
    open fun range(first: Long, last: Long) = days(first, last) to durations(first, last)

    @Query("DELETE FROM days")
    abstract fun clearDays()

    @Query("SELECT * FROM days WHERE day = :day")
    abstract fun snapshot(day: Long): SavedDay?

    @Query("SELECT * FROM durations WHERE day = :day ORDER BY ms DESC")
    abstract fun rows(day: Long): List<DurationRow>

    @Query("SELECT name FROM apps WHERE pkg = :pkg")
    abstract fun label(pkg: String): String?

    @Upsert
    abstract fun remember(app: SavedApp)

    @Query("DELETE FROM days WHERE day < :first")
    abstract fun expire(first: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insertDay(value: SavedDay)

    @Insert
    abstract fun insertRows(rows: List<DurationRow>)

    @Transaction
    open fun replace(value: SavedDay, rows: List<DurationRow>) {
        if (rows.isEmpty() || !shouldReplace(snapshot(value.day), value)) return
        // REPLACE removes the previous parent and cascades to its durations.
        insertDay(value)
        insertRows(rows)
    }

    @Transaction
    open fun load(day: Long): Pair<SavedDay, List<DurationRow>>? =
        snapshot(day)?.let { it to rows(day) }
}

@Database(entities = [SavedDay::class, DurationRow::class, SavedApp::class, LimitRule::class, DaySpend::class],
    version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)])
internal abstract class History : RoomDatabase() {
    abstract fun dao(): HistoryDao
    abstract fun limits(): LimitDao

    companion object {
        @Volatile private var instance: History? = null

        fun open(context: Context): History = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, History::class.java,
                "screenstat.db").build().also { instance = it }
        }
    }
}
