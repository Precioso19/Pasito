package app.pasito.intervalos

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.room.Room
import java.util.UUID
import android.net.Uri
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

class Pasito : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val journal by lazy {
        Room.databaseBuilder(this, LocalDatabase::class.java, "pasito.db").addMigrations(upgradeFromOne, upgradeFromTwo).build().journal()
    }
    val plans by lazy { journal.plans() }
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
    var backupResult by mutableStateOf<String?>(null)
    var transferring by mutableStateOf(false)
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

    fun savePlan(item: SavedPlan) { writes.trySend { journal.write(item) } }
    fun deletePlan(item: SavedPlan) { writes.trySend { journal.remove(item) } }

    fun transfer(uri: Uri, restore: Boolean) {
        if (transferring || current != null) return
        transferring = true
        writes.trySend {
            try {
                val copy = if (restore) {
                    val data = withContext(Dispatchers.IO) { Backup.read(contentResolver, uri) }
                    journal.restore(data)
                    prefs = data.preferences
                    data
                } else {
                    val data = Backup(prefs, plans.first(), history.first())
                    withContext(Dispatchers.IO) { data.export(contentResolver, uri) }
                    data
                }
                val action = if (restore) "Copia importada" else "Copia guardada y verificada"
                backupResult = "$action. Sesiones en el archivo: ${copy.workouts.size}. Planes guardados: ${copy.plans.size}."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                backupResult = if (restore) "No se pudo leer la copia. No se importaron datos."
                    else "No se pudo verificar la copia. Conserva la aplicación y vuelve a intentar en Descargas."
            } finally {
                transferring = false
            }
        }
    }

    private fun setSession(value: Session) {
        val previous = current
        current = value
        if (value.finished) getSystemService(android.app.NotificationManager::class.java).cancel(1)
        if (previous?.status != value.status || previous.index != value.index || previous.preparing != value.preparing ||
            value.active - checkpoint >= 5_000) {
            checkpoint = value.active
            writes.trySend { journal.write(value.record()) }
        }
    }

    fun startOrResume() {
        val old = current
        if (old?.finished == true || old?.running == true || saving || transferring) return
        val now = SystemClock.elapsedRealtime()
        val value = old?.resume(now) ?: Session(
            UUID.randomUUID().toString(), System.currentTimeMillis(), prefs.plan, now, prepMs = if (prefs.countdown) 5000 else 0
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

    fun resumeFromNotification() = change(Session::resume)
    fun tick() = change(Session::tick)
    fun pause() = change(Session::pause)
    fun skip() = change(Session::skip)
    fun finish() = change(Session::finish)

    fun resolve(save: Boolean, effort: Int? = null) {
        val s = current ?: return
        if (!s.finished || saving || transferring) return
        saving = true
        writes.trySend {
            if (save) journal.write(s.record(saved = true).copy(effort = effort)) else journal.discard(s.id)
            current = null
            saving = false
        }
    }
}
