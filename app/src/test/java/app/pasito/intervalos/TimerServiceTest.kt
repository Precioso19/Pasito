package app.pasito.intervalos

import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimerServiceTest {
    private val main get() = shadowOf(Looper.getMainLooper())

    private fun exercise(voice: Boolean, check: (Pasito) -> Unit) {
        val app = RuntimeEnvironment.getApplication() as Pasito
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!app.loaded && System.nanoTime() < limit) {
            main.idle()
            Thread.sleep(5)
        }
        assertTrue(app.loaded)
        app.update(Preferences(plan = Plan(0, 2, 2, 1, 0), voice = voice, vibration = false))
        app.startOrResume()
        val controller = Robolectric.buildService(TimerService::class.java).create()
        try {
            val service = controller.get()
            service.onStartCommand(null, 0, 1)
            assertNotNull(shadowOf(service).lastForegroundNotification)
            check(app)
            main.idleFor(8, TimeUnit.SECONDS)
            assertEquals(Status.Complete, app.current?.status)
            assertEquals(4000L, app.current?.active)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test fun silentModeDoesNotCreateSpeechEngine() = exercise(false) {
        assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance())
    }

    @Test fun unavailableVoiceDoesNotStopTimer() = exercise(true) { app ->
        val engine = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        engine.onInitListener.onInit(TextToSpeech.SUCCESS)
        main.idle()
        assertTrue(app.voiceUnavailable)
        assertNull(engine.lastSpokenText)
    }

    @Test fun spanishCuesFollowPhases() {
        ShadowTextToSpeech.addVoice(Voice("local", Locale("es"), 300, 300, false, emptySet()))
        exercise(true) {
            val engine = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
            engine.onInitListener.onInit(TextToSpeech.SUCCESS)
            main.idle()
            assertEquals("Empieza a correr", engine.lastSpokenText)
            main.idleFor(2, TimeUnit.SECONDS)
            assertEquals("Comienza a caminar", engine.lastSpokenText)
            main.idleFor(2, TimeUnit.SECONDS)
            assertEquals("Entrenamiento terminado", engine.lastSpokenText)
        }
    }
}
