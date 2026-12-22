package app.pasito.intervalos

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Preferences(
    @PrimaryKey val key: Int = 1,
    @Embedded val plan: Plan = Plan(),
    val voice: Boolean = true,
    val vibration: Boolean = true
)

@Entity
data class Workout(
    @PrimaryKey val id: String,
    val started: Long,
    @Embedded val plan: Plan,
    val position: Int,
    val phaseMs: Long,
    val activeMs: Long,
    val skipped: Boolean,
    val status: Status,
    val saved: Boolean
) {
    fun session() = Session(id, started, plan, 0, position, phaseMs, activeMs, skipped, status)
}

fun Session.record(saved: Boolean = false) =
    Workout(id, started, plan, index, inStep, active, skipped, status, saved)

@Dao
interface Journal {
    @Query("SELECT * FROM Preferences WHERE `key` = 1")
    suspend fun preferences(): Preferences?

    @Upsert suspend fun write(prefs: Preferences)

    @Query("SELECT * FROM Workout WHERE saved = 0 ORDER BY started DESC LIMIT 1")
    suspend fun pending(): Workout?

    @Query("SELECT * FROM Workout WHERE saved = 1 ORDER BY started DESC")
    fun history(): Flow<List<Workout>>

    @Upsert suspend fun write(workout: Workout)

    @Query("DELETE FROM Workout WHERE id = :id AND saved = 0")
    suspend fun discard(id: String)
}

@Database(entities = [Preferences::class, Workout::class], version = 1, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun journal(): Journal
}
