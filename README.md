# Pasito

Entrenamientos por intervalos para Android 8 o posterior. Alterna carrera y caminata con avisos en español, vibración opcional e historial en el dispositivo. No requiere cuenta, GPS ni conexión durante el entrenamiento.

## Instalar Pasito 0.2.1 desde el teléfono

Con una sesión iniciada en GitHub, abre [Pasito Android en Actions](https://github.com/Precioso19/Pasito/actions/workflows/android.yml). Elige una ejecución verde de **main** que haya completado el trabajo **firmar**. En **Artifacts**, descarga **Pasito-0.2.1**, extrae el ZIP en Mis archivos y abre **Pasito-0.2.1.apk**. Si Android solicita permiso para instalar desde Mis archivos, puedes revocarlo al terminar. El artefacto dura hasta 90 días. El archivo `sin-firmar` solo sirve para el trabajo de firma.

Si ya tienes una versión firmada con el mismo certificado, abre la nueva para actualizarla sin desinstalar. Si Android avisa de un conflicto, detente y comprueba la firma antes de borrar datos.

### Si usas la versión de prueba 0.1.0

1. Guarda o descarta cualquier sesión pendiente. Instala la actualización de transición generada **con la misma clave de depuración que tu APK original**. Android debe ofrecer actualizar. Si falla, conserva la aplicación y el historial. El APK de depuración de otro entorno o de otra ejecución de Actions puede tener otra firma.
2. Comprueba el historial y entra en **Inicio → engranaje → Exportar copia**. Guarda el JSON en Descargas. Espera el aviso **Copia guardada y verificada** y comprueba que indique el número esperado de sesiones. Conserva una segunda copia en una ubicación segura.
3. Solo tras verificar la copia y disponer del APK firmado, desinstala la aplicación de prueba. Android borra los datos internos en este paso. Instala la versión firmada e importa el JSON desde **Ajustes → Importar copia**. Confirma el historial y el plan.
4. El JSON incluye preferencias, plan activo, planes guardados y sesiones finalizadas guardadas. No se cifra. Al importar se mantienen los registros existentes con el mismo identificador y se sustituyen las preferencias y el plan activo. Límite de 4 MiB.

## Diseño de la 0.2.1

- **Inicio** muestra el nombre y la duración del plan, la secuencia por colores y el progreso semanal. Toca la tarjeta de la semana para consultar el historial o el lápiz para editar el plan.
- **Sesión** muestra el bloque, el tiempo restante y la siguiente fase. El arco disminuye al avanzar la fase. Cada fase tiene texto, icono y degradado propio. La pantalla deja de recibir pulsos del temporizador al salir del primer plano, mientras el servicio sigue dando los avisos.
- La actualización desde la 0.2.0 conserva los registros, las preferencias y los planes. Si varios planes antiguos tenían los mismos tiempos, vuelve a seleccionar el que quieras por nombre. Las copias anteriores siguen siendo compatibles.
- La tipografía [Outfit](https://github.com/Outfitio/Outfit-Fonts) se incluye en la aplicación con su [licencia SIL OFL](app/src/main/assets/Outfit-OFL.txt).

## Funciones

- **Plan → Elegir plan · Mis planes** incluye cuatro planes iniciales. Escribe un nombre antes de guardar. Elige un plan guardado para editarlo, pulsa + para duplicarlo o usa la papelera para eliminarlo.
- **Ajustes** permite configurar cinco segundos de preparación, avisos de voz básicos o detallados, atenuación de música, vibración y un objetivo de una a siete sesiones semanales. La música depende del comportamiento del reproductor.
- **Notificación** permite pausar, reanudar y saltar una fase durante la sesión. Android puede pedir desbloquear el teléfono. Las acciones se ven al expandir la notificación.
- **Historial** compara la semana en curso, desde el lunes, con la semana anterior completa. Las sesiones con tiempo activo cuentan para el objetivo. El calendario marca los días de entrenamiento. El esfuerzo de 1 a 5 es opcional. Las sesiones parciales de la 0.1.0 conservan la duración total sin inventar un reparto por fase.

## Prueba rápida de 40 segundos

- En **Plan**, baja hasta **Cargar prueba de 40 segundos** y pulsa **Guardar plan**. En **Inicio**, toca **Iniciar entrenamiento**.
- Bloquea la pantalla. Después de la preparación opcional, espera 5 s de calentamiento, dos bloques de 10 s corriendo y 5 s caminando, y 5 s de enfriamiento. Comprueba que los avisos coincidan con los cambios. Al volver, guarda la sesión y revisa **Historial → Ver plan**.
- Repite la prueba con la voz desactivada en el engranaje de Inicio. Pausa, sal a Inicio, cambia el plan y vuelve a la sesión. Debe seguir en pausa con el plan anterior. Reanuda, salta una fase y termina. Comprueba que **Descartar** no añada una entrada.
- Para recuperar el ejemplo inicial, usa **Plan → Restaurar plan de 35 min 30 s → Guardar plan**.

Si falta la voz, comprueba el volumen multimedia y los datos de voz en español del motor de texto a voz de Android. Prueba en modo avión para comprobar que funcionan sin conexión. La guía visual sigue disponible.

## Cómo cuenta el tiempo

El plan inicial incluye 5 min de calentamiento, 3 bloques de 7 min corriendo y 90 s caminando, y 5 min de enfriamiento. Cada bloque termina caminando. Los campos se editan en segundos. El calentamiento y el enfriamiento admiten de 0 a 1800, cada tramo de carrera o caminata de 1 a 3600, y el plan de 1 a 30 bloques.

El cronómetro usa un reloj monotónico. Pausar o saltar no suma tiempo sin realizar. Terminar antes o saltar una fase produce una sesión parcial. Al final se elige guardar o descartar. El historial muestra hasta siete barras recientes y conserva la copia del plan de cada sesión.

Pasito registra el progreso en Room al cambiar de fase o de estado y aproximadamente cada cinco segundos. Si Android mata el proceso o se reinicia el teléfono, abre la app para recuperar el último punto escrito y reanudarlo manualmente. Los avisos se interrumpen mientras el proceso está cerrado.

## Desarrollo

Kotlin, Jetpack Compose, Material 3, Room, JDK 17, SDK 35 y Gradle Wrapper 8.10.2. El identificador que se debe conservar es `app.pasito.intervalos`.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Las pruebas cubren el motor, la persistencia en Room, el servicio, los avisos simulados y un recorrido por la interfaz en Robolectric. Las solicitudes de cambios generan un APK de depuración y compilan la variante de distribución sin acceso a la clave. Los cambios en main y las ejecuciones manuales de main firman el APK en un trabajo aparte sin ejecutar código del proyecto. El entorno `firma-apk` debe restringirse a main y contener `PASITO_KEYSTORE_BASE64` (PKCS12, alias pasito) y `PASITO_KEYSTORE_PASSWORD`. Guarda aparte la clave y su contraseña. No las incluyas en el repositorio. Aumenta versionCode y actualiza versionName en app/build.gradle antes de cada versión.

El ZIP incluye el certificado público descrito en certificado.txt y la suma SHA-256 del APK. Compara la huella SHA-256 del certificado con la que muestra Termux al ejecutar `keytool -list -v -keystore ~/.pasito-firma/pasito-release.p12 -alias pasito`. La huella del certificado se conserva entre versiones. La suma del APK cambia.

La sesión se inicia desde una pantalla visible. Mientras corre, usa una notificación, un servicio en primer plano de tipo [specialUse](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) y un bloqueo parcial de CPU con límite temporal. El temporizador no mide actividad física. Revisar la declaración del servicio y la política de Google Play antes de distribuir. La pantalla puede apagarse.

### Validación pendiente en el Galaxy A54

- Repetir una sesión completa con la pantalla bloqueada y comparar el resultado con el ahorro de batería activado. Comprobar consumo y puntualidad.
- Probar la voz local, una instalación sin voz española, la vibración y el regreso desde la notificación.
- Probar TalkBack, fuente grande, rotación, cierre desde recientes, detención del proceso y reinicio. Confirmar que el tiempo de cierre no se contabiliza.
