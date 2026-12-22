package app.pasito.intervalos

import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

fun durationWords(seconds: Int): String = listOfNotNull(
    when (val min = seconds / 60) { 0 -> null; 1 -> "un minuto"; else -> "$min minutos" },
    when (val sec = seconds % 60) { 0 -> null; 1 -> "un segundo"; else -> "$sec segundos" }
).joinToString(" y ").ifEmpty { "cero segundos" }

fun Session.instruction(detailed: Boolean): String {
    if (finished) return if (detailed) "Entrenamiento terminado. Tiempo activo, ${durationWords(elapsed)}."
        else "Entrenamiento terminado"
    if (!detailed || preparing || remaining < 8) return step.phase.cue
    val block = if (step.phase == Phase.Run) "Bloque ${step.block} de ${plan.blocks}. " else ""
    return "$block${step.phase.cue} durante ${durationWords(remaining)}."
}

class TimerService : Service() {
    private val app get() = application as Pasito
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val wake by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Pasito:Intervalos")
            .apply { setReferenceCounted(false) }
    }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val request by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).build()
    }
    private var focused = false
    private var utterance = 0L
    private val releaseFocus = Runnable {
        if (focused) audio.abandonAudioFocusRequest(request)
        focused = false
    }
    private var tts: TextToSpeech? = null
    private var ready = false
    private var lastIndex = -2
    private var lastId: String? = null
    private var warned = false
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
        startForeground(1, notification(app.current))
        handle(intent)
        return START_NOT_STICKY
    }

    private fun handle(intent: Intent?) {
        if (!app.loaded) {
            handler.postDelayed({ handle(intent) }, 100)
            return
        }
        val s = app.current
        if (s != null && s.id == intent?.getStringExtra("id")) {
            when (intent.action) {
                "pause" -> app.pause()
                "skip" -> if (s.running && intent.getIntExtra("index", -1) == s.index) app.skip()
                "resume" -> app.resumeFromNotification()
            }
        }
        lastIndex = -2
        refresh()
    }

    private fun notification(s: Session?): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).setAction("sesion"), flags
        )
        val b = Notification.Builder(this, "sesion")
            .setSmallIcon(R.drawable.timer).setOnlyAlertOnce(true)
            .setContentTitle("Pasito").setContentText("Toca para ver la sesión")
            .setContentIntent(open).setOngoing(true)
        if (s == null || s.finished) return b.build()
        fun action(command: String, label: String) {
            val intent = Intent(this, TimerService::class.java).setAction(command)
                .putExtra("id", s.id).putExtra("index", s.index)
            b.addAction(Notification.Action.Builder(null, label,
                PendingIntent.getForegroundService(this, 0, intent, flags)).build())
        }
        val block = if (s.step.block > 0) " · Bloque ${s.step.block}/${s.plan.blocks}" else ""
        b.setContentTitle(s.step.phase.title + block)
        if (s.running) {
            val left = if (s.preparing) s.prepMs else s.step.seconds * 1000L - s.inStep
            b.setWhen(System.currentTimeMillis() + left).setUsesChronometer(true).setChronometerCountDown(true)
            action("pause", "Pausar")
            if (!s.preparing) action("skip", "Saltar fase")
        } else {
            b.setContentText("En pausa · ${clock(s.remaining)}").setOngoing(false)
            action("resume", "Reanudar")
        }
        return b.build()
    }

    private fun refresh() {
        app.tick()
        val s = app.current
        if (s == null || !s.running) {
            if (wake.isHeld) wake.release()
            if (s?.finished == true && lastId == s.id) {
                notifications.notify(1, notification(s))
                cue(s.instruction(app.prefs.detailed))
                if (ready && app.prefs.voice) handler.postDelayed(stop, if (app.prefs.detailed) 8000 else 3000)
                else stopSelf()
            } else {
                if (s != null && !s.finished) {
                    notifications.notify(1, notification(s))
                    stopForeground(STOP_FOREGROUND_DETACH)
                }
                stopSelf()
            }
            return
        }
        if (!wake.isHeld) wake.acquire((s.plan.total() - s.elapsed + 15L) * 1000)
        if (app.prefs.voice && tts == null) prepareSpeech()
        if (!app.prefs.voice && tts != null) releaseSpeech()
        val index = if (s.preparing) -1 else s.index
        if (index != lastIndex || s.id != lastId) {
            lastIndex = index
            lastId = s.id
            warned = s.remaining <= 30
            notifications.notify(1, notification(s))
            cue(s.instruction(app.prefs.detailed))
        } else if (!warned && s.step.seconds >= 60 && s.remaining == 30 && app.prefs.detailed) {
            warned = true
            speak("Faltan treinta segundos")
        }
        val fraction = if (s.preparing) 5000 - s.prepMs else s.inStep
        handler.postDelayed(loop, minOf(250L, 1000L - fraction % 1000))
    }

    @Suppress("DEPRECATION")
    private fun cue(text: String) {
        if (app.prefs.vibration) getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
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
                if (!ready) return@post
                engine.setAudioAttributes(attributes)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        handler.post {
                            if (id == utterance.toString()) {
                                releaseFocus.run()
                                if (app.current?.running != true) stopSelf()
                            }
                        }
                    }
                    @Deprecated("Android")
                    override fun onError(id: String?) = onDone(id)
                })
                app.current?.takeIf { it.running }?.let { speak(it.instruction(app.prefs.detailed)) }
            }
        }
    }

    private fun speak(message: String) {
        if (!ready || !app.prefs.voice) return
        handler.removeCallbacks(releaseFocus)
        if (app.prefs.duck) {
            focused = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            handler.postDelayed(releaseFocus, 12000)
        } else releaseFocus.run()
        app.voiceUnavailable = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, (++utterance).toString()) !=
            TextToSpeech.SUCCESS
        if (app.voiceUnavailable) releaseFocus.run()
    }

    private fun releaseSpeech() {
        releaseFocus.run()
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
