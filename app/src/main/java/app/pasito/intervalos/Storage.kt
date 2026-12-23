package app.pasito.intervalos

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity
data class SavedPlan(@PrimaryKey val id: String, val name: String, @Embedded val plan: Plan)

@Entity
data class Preferences(
    @PrimaryKey val key: Int = 1,
    @Embedded val plan: Plan = Plan(),
    val voice: Boolean = true,
    val vibration: Boolean = true,
    val countdown: Boolean = true,
    val detailed: Boolean = true,
    val duck: Boolean = true,
    val weeklyGoal: Int = 3,
    val activePlanId: String? = null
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
    val saved: Boolean,
    val prepMs: Long = 0,
    val runMs: Long? = null,
    val walkMs: Long? = null,
    val effort: Int? = null
) {
    fun session() = Session(id, started, plan, 0, position, phaseMs, activeMs, skipped, status, prepMs, runMs, walkMs)
}

fun Session.record(saved: Boolean = false) =
    Workout(id, started, plan, index, inStep, active, skipped, status, saved, prepMs, runMs, walkMs)

@Dao
interface Journal {
    @Query("SELECT * FROM SavedPlan ORDER BY name COLLATE NOCASE, id")
    fun plans(): Flow<List<SavedPlan>>

    @Upsert suspend fun write(plan: SavedPlan)
    @Delete suspend fun remove(plan: SavedPlan)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addPlans(list: List<SavedPlan>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addWorkouts(list: List<Workout>)

    @Transaction
    suspend fun restore(copy: Backup) {
        addWorkouts(copy.workouts)
        addPlans(copy.plans)
        write(copy.preferences)
    }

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

@Database(entities = [Preferences::class, Workout::class, SavedPlan::class], version = 3, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun journal(): Journal
}

val upgradeFromOne = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE SavedPlan (
            id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
            warm INTEGER NOT NULL, run INTEGER NOT NULL, walk INTEGER NOT NULL,
            blocks INTEGER NOT NULL, cool INTEGER NOT NULL)""")
        for (key in listOf("countdown", "detailed", "duck", "weeklyGoal")) {
            val value = if (key == "weeklyGoal") 3 else 1
            db.execSQL("ALTER TABLE Preferences ADD COLUMN $key INTEGER NOT NULL DEFAULT $value")
        }
        db.execSQL("ALTER TABLE Workout ADD COLUMN prepMs INTEGER NOT NULL DEFAULT 0")
        for (key in listOf("runMs", "walkMs", "effort"))
            db.execSQL("ALTER TABLE Workout ADD COLUMN $key INTEGER")
        // La versión 1 no registraba la distribución de tiempo si se saltaron fases.
        db.execSQL("""UPDATE Workout SET runMs = run * blocks * 1000,
            walkMs = walk * blocks * 1000 WHERE status = 'Complete'""")
    }
}

val upgradeFromTwo = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Preferences ADD COLUMN activePlanId TEXT")
    }
}
