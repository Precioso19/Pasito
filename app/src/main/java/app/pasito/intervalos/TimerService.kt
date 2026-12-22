package app.pasito.intervalos

import android.app.*
import android.content.Intent
import android.os.*
import android.speech.tts.TextToSpeech
import java.util.Locale

class TimerService : Service() {
    private val app get() = application as Pasito
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val wake by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Pasito:Intervalos")
            .apply { setReferenceCounted(false) }
    }
    private var tts: TextToSpeech? = null
    private var ready = false
    private var lastIndex = -1
    private var lastId: String? = null
    private var endAnnounced = false
    private val loop = Runnable { refresh() }
    private val stop = Runnable { stopSelf() }

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel("sesion", "Entrenamiento", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(stop)
        handler.removeCallbacks(loop)
        lastIndex = -1
        endAnnounced = false
        startForeground(1, notification(app.current))
        refresh()
        return START_NOT_STICKY
    }

    private fun notification(s: Session?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).setAction("sesion"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(this, "sesion")
            .setSmallIcon(R.drawable.timer).setOnlyAlertOnce(true)
            .setContentTitle(if (s?.running == true) s.step.phase.title else "Pasito")
            .setContentText("Toca para ver la sesión")
            .setContentIntent(open).setOngoing(true)
        if (s?.running == true) {
            b.setWhen(System.currentTimeMillis() + s.step.seconds * 1000L - s.inStep)
                .setUsesChronometer(true).setChronometerCountDown(true)
        }
        return b.build()
    }

    private fun refresh() {
        app.tick()
        val s = app.current
        if (s == null || !s.running) {
            if (wake.isHeld) wake.release()
            if (s?.finished == true && !endAnnounced && lastId == s.id) {
                endAnnounced = true
                notifications.notify(1, notification(s))
                cue("Entrenamiento terminado")
                handler.postDelayed(stop, 3000)
            } else stopSelf()
            return
        }
        if (!wake.isHeld) wake.acquire((s.plan.total() - s.elapsed + 10L) * 1000)
        if (app.prefs.voice && tts == null) prepareSpeech()
        if (!app.prefs.voice && tts != null) releaseSpeech()
        if (s.index != lastIndex || s.id != lastId) {
            lastIndex = s.index
            lastId = s.id
            notifications.notify(1, notification(s))
            cue(s.step.phase.cue)
        }
        handler.postDelayed(loop, minOf(250L, 1000L - s.inStep % 1000))
    }

    @Suppress("DEPRECATION")
    private fun cue(text: String) {
        if (app.prefs.vibration) {
            getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        speak(text)
    }

    private fun prepareSpeech() {
        app.voiceUnavailable = false
        tts = TextToSpeech(this) { status ->
            handler.post {
                val engine = tts ?: return@post
                val voice = if (status == TextToSpeech.SUCCESS) engine.voices.orEmpty()
                    .filter { it.locale.language == "es" && !it.isNetworkConnectionRequired &&
                        "notInstalled" !in it.features.orEmpty() }
                    .maxByOrNull { it.locale.country == Locale.getDefault().country }
                else null
                ready = voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS
                app.voiceUnavailable = !ready
                app.current?.takeIf { it.running }?.let { speak(it.step.phase.cue) }
            }
        }
    }

    private fun speak(message: String) {
        if (ready && app.prefs.voice) {
            app.voiceUnavailable = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "fase") !=
                TextToSpeech.SUCCESS
        }
    }

    private fun releaseSpeech() {
        ready = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (wake.isHeld) wake.release()
        releaseSpeech()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
