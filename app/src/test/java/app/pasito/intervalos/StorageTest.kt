package app.pasito.intervalos

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class StorageTest {
    private lateinit var db: LocalDatabase
    private val dao get() = db.journal()
    private val s = Session("1", 123, Plan(), 0)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LocalDatabase::class.java).build()
    }

    @After fun close() = db.close()

    @Test fun savedIsUniqueAndDiscardIsInvisible() = runBlocking {
        val partial = s.finish(6000)
        dao.write(partial.record())
        assertEquals(partial.active, dao.pending()!!.activeMs)
        assertTrue(dao.history().first().isEmpty())
        dao.discard(s.id)
        assertNull(dao.pending())
        assertTrue(dao.history().first().isEmpty())
        repeat(2) { dao.write(partial.record(saved = true)) }
        val complete = s.copy(id = "2", started = 124).tick(2130000)
        dao.write(complete.record(saved = true))
        dao.discard("2")
        assertNull(dao.pending())
        assertEquals(listOf(Status.Complete, Status.Partial), dao.history().first().map { it.status })
    }

    @Test fun planAndVoiceDoNotOverwriteSession() = runBlocking {
        dao.write(s.tick(32100).record())
        val prefs = Preferences(plan = Plan(blocks = 6), voice = false)
        dao.write(prefs)
        assertEquals(prefs, dao.preferences())
        val recovered = dao.pending()!!.session().recover()
        assertEquals(s.plan, recovered.plan)
        assertEquals(32100L, recovered.inStep)
        assertEquals(Status.Interrupted, recovered.status)
    }

    @Test fun migrateRealV1LayoutAndExport() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = "legacy.db"
        context.openOrCreateDatabase(file, 0, null).use { old ->
            val plan = """warm INTEGER NOT NULL, run INTEGER NOT NULL, walk INTEGER NOT NULL,
                blocks INTEGER NOT NULL, cool INTEGER NOT NULL"""
            old.execSQL("""CREATE TABLE Preferences (`key` INTEGER NOT NULL PRIMARY KEY,
                voice INTEGER NOT NULL, vibration INTEGER NOT NULL, $plan)""")
            old.execSQL("""CREATE TABLE Workout (id TEXT NOT NULL PRIMARY KEY, started INTEGER NOT NULL,
                position INTEGER NOT NULL, phaseMs INTEGER NOT NULL, activeMs INTEGER NOT NULL,
                skipped INTEGER NOT NULL, status TEXT NOT NULL, saved INTEGER NOT NULL, $plan)""")
            old.execSQL("INSERT INTO Preferences VALUES (1,0,1,300,420,90,3,300)")
            old.execSQL("INSERT INTO Workout VALUES ('abc',123,7,300000,2130000,0,'Complete',1,300,420,90,3,300)")
            old.execSQL("INSERT INTO Workout VALUES ('def',100,2,10000,12000,1,'Partial',1,300,420,90,3,300)")
            old.version = 1
        }
        val upgraded = Room.databaseBuilder(context, LocalDatabase::class.java, file)
            .addMigrations(upgradeFromOne, upgradeFromTwo).build()
        try {
            val source = upgraded.journal()
            val prefs = source.preferences()!!
            assertFalse(prefs.voice)
            val history = source.history().first()
            assertEquals(1260000L, history.first().runMs)
            assertEquals(270000L, history.first().walkMs)
            assertNull(history.last().runMs)
            val data = Backup(prefs, source.plans().first(), history)
            val uri = android.net.Uri.fromFile(java.io.File(context.cacheDir, "copia.json"))
            data.export(context.contentResolver, uri)
            dao.restore(Backup.read(context.contentResolver, uri))
            assertEquals(history, dao.history().first())
            assertEquals(prefs, dao.preferences())
        } finally {
            upgraded.close()
        }
    }

    @Test fun restoreTwiceKeepsOneCopy() = runBlocking {
        val plan = SavedPlan("abc", "Miércoles", s.plan)
        val w = s.finish(9999).record(true).copy(effort = 3)
        val data = Backup(Preferences(weeklyGoal = 5, activePlanId = plan.id), listOf(plan), listOf(w))
        repeat(2) { dao.restore(Backup.decode(data.encode())) }
        assertEquals(data, Backup(dao.preferences()!!, dao.plans().first(), dao.history().first()))
        assertThrows(IllegalArgumentException::class.java) {
            Backup.decode(data.copy(workouts = listOf(w.copy(effort = 8))).encode())
        }
        dao.remove(plan)
        assertTrue(dao.plans().first().isEmpty())
        assertEquals(listOf(w), dao.history().first())
    }

    @Test fun upgradeFrom020PreservesSelectedDurationsAndSavedPlans() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = "version2.db"
        context.openOrCreateDatabase(file, 0, null).use { old ->
            val intervals = """warm INTEGER NOT NULL, run INTEGER NOT NULL, walk INTEGER NOT NULL,
                blocks INTEGER NOT NULL, cool INTEGER NOT NULL"""
            old.execSQL("""CREATE TABLE Preferences (`key` INTEGER NOT NULL PRIMARY KEY, voice INTEGER NOT NULL,
                vibration INTEGER NOT NULL, countdown INTEGER NOT NULL, detailed INTEGER NOT NULL,
                duck INTEGER NOT NULL, weeklyGoal INTEGER NOT NULL, $intervals)""")
            old.execSQL("""CREATE TABLE SavedPlan (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, $intervals)""")
            old.execSQL("""CREATE TABLE Workout (id TEXT NOT NULL PRIMARY KEY, started INTEGER NOT NULL,
                position INTEGER NOT NULL, phaseMs INTEGER NOT NULL, activeMs INTEGER NOT NULL,
                skipped INTEGER NOT NULL, status TEXT NOT NULL, saved INTEGER NOT NULL,
                prepMs INTEGER NOT NULL, runMs INTEGER, walkMs INTEGER, effort INTEGER, $intervals)""")
            old.execSQL("INSERT INTO Preferences VALUES (1,1,0,1,1,1,4,300,60,120,6,300)")
            old.execSQL("INSERT INTO SavedPlan VALUES ('a','Primeros pasos',300,60,120,6,300)")
            old.execSQL("INSERT INTO Workout VALUES ('w',123,13,300000,1680000,0,'Complete',1,0,360000,720000,3,300,60,120,6,300)")
            old.version = 2
        }
        val upgraded = Room.databaseBuilder(context, LocalDatabase::class.java, file)
            .addMigrations(upgradeFromTwo).build()
        try {
            val source = upgraded.journal()
            val prefs = source.preferences()!!
            val plans = source.plans().first()
            assertNull(prefs.activePlanId)
            assertEquals("Primeros pasos", prefs.selection(plans)?.name)
            assertEquals(4, prefs.weeklyGoal)
            assertFalse(prefs.vibration)
            assertEquals(3, source.history().first().single().effort)
            val more = plans + plans.single().copy(id = "b", name = "Domingo")
            assertNull(prefs.selection(more))
            assertEquals("Domingo", prefs.copy(activePlanId = "b").selection(more)?.name)
        } finally {
            upgraded.close()
        }
    }
}
