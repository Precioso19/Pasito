package app.pasito.intervalos

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.room.Room
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

class Pasito : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val journal by lazy {
        Room.databaseBuilder(this, LocalDatabase::class.java, "pasito.db").build().journal()
    }
    val history by lazy { journal.history() }
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    var loaded by mutableStateOf(false)
        private set
    var prefs by mutableStateOf(Preferences())
        private set
    var current by mutableStateOf<Session?>(null)
        private set
    var warning by mutableStateOf<String?>(null)
    var voiceUnavailable by mutableStateOf(false)
    var saving by mutableStateOf(false)
        private set
    private var checkpoint = 0L

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            prefs = journal.preferences() ?: Preferences()
            current = journal.pending()?.session()?.recover()
            loaded = true
            // Orden estricto: un punto de control tardío nunca sobrescribe el guardado final.
            for (write in writes) {
                try {
                    write()
                } catch (e: android.database.SQLException) {
                    saving = false
                    warning = "Error al guardar. Revisa el espacio disponible e inténtalo de nuevo."
                }
            }
        }
    }

    fun update(value: Preferences) {
        prefs = value
        writes.trySend { journal.write(value) }
    }

    private fun setSession(value: Session) {
        val previous = current
        current = value
        if (previous?.status != value.status || previous.index != value.index ||
            value.active - checkpoint >= 5_000) {
            checkpoint = value.active
            writes.trySend { journal.write(value.record()) }
        }
    }

    fun startOrResume() {
        val old = current
        if (old?.finished == true || old?.running == true || saving) return
        val now = SystemClock.elapsedRealtime()
        val value = old?.resume(now) ?: Session(
            UUID.randomUUID().toString(), System.currentTimeMillis(), prefs.plan, now
        )
        setSession(value)
        try {
            startForegroundService(Intent(this, TimerService::class.java))
        } catch (e: IllegalStateException) {
            setSession(value.pause(now))
            warning = "Android no pudo iniciar el temporizador. Abre Pasito y pulsa Reanudar."
        }
    }

    private fun change(action: (Session, Long) -> Session) {
        val s = current ?: return
        if (!s.finished) setSession(action(s, SystemClock.elapsedRealtime()))
    }

    fun tick() = change(Session::tick)
    fun pause() = change(Session::pause)
    fun skip() = change(Session::skip)
    fun finish() = change(Session::finish)

    fun resolve(save: Boolean) {
        val s = current ?: return
        if (!s.finished || saving) return
        saving = true
        writes.trySend {
            if (save) journal.write(s.record(saved = true)) else journal.discard(s.id)
            current = null
            saving = false
        }
    }
}
