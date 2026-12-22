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
}
