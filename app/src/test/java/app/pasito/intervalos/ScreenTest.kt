package app.pasito.intervalos

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        ui.runOnIdle {
            val view = ui.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val file = File("build/screens/$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun firstStepsWorkout() {
        val app = ui.activity.application as Pasito
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ui.waitUntil(10000) { ui.onAllNodesWithText("Inicio").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Plan").performClick()
        capture("plan")
        ui.onNodeWithText("Elegir plan · Mis planes").performClick()
        ui.onNodeWithText("Primeros pasos").performClick()
        ui.onNodeWithText("Guardar plan").performScrollTo().performClick()
        ui.onNodeWithText("Primeros pasos").assertIsDisplayed()
        ui.onNodeWithText("28:00").assertIsDisplayed()
        ui.onNodeWithText("0 de 3 sesiones").assertIsDisplayed()
        capture("primeros-pasos")
        ui.onNodeWithText("Iniciar entrenamiento").performClick()
        ui.onNodeWithText("Empezar ya").performClick()
        ui.runOnIdle {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(858000))
            app.tick()
        }
        ui.onNodeWithText("Bloque 4 de 6").assertIsDisplayed()
        ui.onNodeWithContentDescription("Quedan 42 segundos").assertIsDisplayed()
        ui.onNodeWithText("14:18").assertIsDisplayed()
        ui.onNodeWithText("Caminar · 02:00").assertIsDisplayed()
        capture("carrera")
        ui.onNodeWithText("Saltar fase").performClick()
        ui.onNodeWithText("Caminar").assertIsDisplayed()
        capture("caminata")
        ui.onNodeWithText("Pausar").performClick()
        ui.onNodeWithText("En pausa · Bloque 4 de 6").assertIsDisplayed()
    }

    @Test fun editStartPauseAndSave() {
        val app = ui.activity.application as Pasito
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ui.waitUntil(10000) { app.loaded }
        ui.onNodeWithText("35:30").assertIsDisplayed()
        capture("inicio")
        ui.onNodeWithText("Plan").performClick()
        ui.onNodeWithText("Cargar prueba de 40 segundos").performScrollTo().performClick()
        ui.onNodeWithText("Guardar plan").performScrollTo().performClick()
        ui.onNodeWithText("00:40").assertIsDisplayed()
        ui.onNodeWithText("Iniciar entrenamiento").performScrollTo().performClick()
        capture("sesion")
        ui.onNodeWithText("Empezar ya").performScrollTo().performClick()
        ui.onNodeWithText("Pausar").performScrollTo().performClick()
        ui.onNodeWithText("Reanudar").assertExists()
        ui.onNodeWithText("Saltar fase").performScrollTo().performClick()
        ui.onNodeWithText("Correr").assertExists()
        ui.onNodeWithText("Terminar sesión").performScrollTo().performClick()
        ui.onNodeWithText("3").performClick()
        capture("resultado")
        ui.onNodeWithText("Guardar sesión").performScrollTo().performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Historial").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Historial").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("SIN SESIONES").fetchSemanticsNodes().isEmpty() }
        ui.onAllNodes(hasScrollToIndexAction())[0].performScrollToNode(hasText("PARCIAL"))
        ui.onNodeWithText("Ver plan").performScrollTo().performClick()
        ui.onNodeWithText("Plan previsto · 00:40").assertExists()
        ui.onNodeWithText("Esfuerzo · 3 de 5").assertExists()
        ui.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(0)
        capture("historial")
        ui.onNodeWithContentDescription("Calendario").performClick()
        ui.onNodeWithText("Cerrar").performClick()
        ui.onNodeWithText("Inicio").performClick()
        ui.onNodeWithContentDescription("Ajustes").performClick()
        ui.onNodeWithText("Exportar copia").assertIsDisplayed()
        capture("ajustes")
    }
}
