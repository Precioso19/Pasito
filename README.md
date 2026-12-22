# Pasito

Entrenamientos por intervalos para Android 8 o posterior. Alterna carrera y caminata con avisos en español, vibración opcional e historial en el dispositivo. No requiere cuenta, GPS ni conexión durante el entrenamiento.

## Instalar desde el teléfono

1. En Chrome, inicia sesión en GitHub y abre [Pasito Android en Actions](https://github.com/Precioso19/Pasito/actions/workflows/android.yml). Elige una ejecución con marca verde de la rama que quieras probar.
2. En **Summary**, baja hasta **Artifacts** y descarga **Pasito-debug**. Si falta la sección, prueba la vista de escritorio de Chrome. El archivo se conserva 14 días.
3. Desde **Mis archivos → Descargas**, extrae el ZIP y abre **app-debug.apk**. Si Android lo pide, autoriza temporalmente a Mis archivos a instalar esta aplicación y revoca el permiso después.
4. Abre Pasito. Al iniciar la primera sesión, permite las notificaciones para ver la fase en la pantalla de bloqueo. Si las rechazas, puedes regresar abriendo la app.

Es una compilación de prueba. Cada entorno puede usar una firma de depuración diferente. Si Android avisa de un conflicto, desinstalar la versión anterior borra el historial y el plan. Conserva la versión instalada si necesitas esos datos. La firma estable de distribución queda pendiente.

## Prueba rápida de 40 segundos

- En **Plan**, baja hasta **Cargar prueba de 40 segundos** y pulsa **Guardar plan**. En **Inicio**, toca **Iniciar entrenamiento**.
- Bloquea la pantalla. Espera 5 s de calentamiento, dos bloques de 10 s corriendo y 5 s caminando, y 5 s de enfriamiento. Comprueba que los avisos coincidan con los cambios. Al volver, guarda la sesión y revisa **Historial → Ver plan**.
- Repite la prueba con la voz desactivada en el engranaje de Inicio. Pausa, sal a Inicio, cambia el plan y vuelve a la sesión. Debe seguir en pausa con el plan anterior. Reanuda, salta una fase y termina. Comprueba que **Descartar** no añada una entrada.
- Para recuperar el ejemplo inicial, usa **Plan → Restaurar plan de 35 min 30 s → Guardar plan**.

Si falta la voz, comprueba el volumen multimedia y los datos de voz en español del motor de texto a voz de Android. Prueba en modo avión para comprobar que funcionan sin conexión. La guía visual sigue disponible.

## Cómo cuenta el tiempo

El plan inicial incluye 5 min de calentamiento, 3 bloques de 7 min corriendo y 90 s caminando, y 5 min de enfriamiento. Cada bloque termina caminando. Los campos se editan en segundos. El calentamiento y el enfriamiento admiten de 0 a 1800, cada tramo de carrera o caminata de 1 a 3600, y el plan de 1 a 30 bloques.

El cronómetro usa un reloj monotónico. Pausar o saltar no suma tiempo sin realizar. Terminar antes o saltar una fase produce una sesión parcial. Al final se elige guardar o descartar. El historial muestra hasta siete barras recientes y conserva la copia del plan de cada sesión.

Pasito registra el progreso en Room al cambiar de fase o de estado y aproximadamente cada cinco segundos. Si Android mata el proceso o se reinicia el teléfono, abre la app para recuperar el último punto escrito y reanudarlo manualmente. Los avisos se interrumpen mientras el proceso está cerrado.

## Desarrollo

Kotlin, Jetpack Compose, Material 3, Room, JDK 17, SDK 35 y Gradle Wrapper 8.10.2. El identificador provisional es `app.pasito.intervalos`.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Las pruebas cubren el motor, la persistencia en Room, el servicio, los avisos simulados y un recorrido por la interfaz en Robolectric. El flujo de GitHub Actions también se puede lanzar manualmente cuando está en la rama principal.

La sesión se inicia desde una pantalla visible. Mientras corre, usa una notificación, un servicio en primer plano de tipo [specialUse](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) y un bloqueo parcial de CPU con límite temporal. El temporizador no mide actividad física. Revisar la declaración del servicio y la política de Google Play antes de distribuir. La pantalla puede apagarse.

### Validación pendiente en el Galaxy A54

- Repetir una sesión completa con la pantalla bloqueada y comparar el resultado con el ahorro de batería activado. Comprobar consumo y puntualidad.
- Probar la voz local, una instalación sin voz española, la vibración y el regreso desde la notificación.
- Probar TalkBack, fuente grande, rotación, cierre desde recientes, detención del proceso y reinicio. Confirmar que el tiempo de cierre no se contabiliza.
