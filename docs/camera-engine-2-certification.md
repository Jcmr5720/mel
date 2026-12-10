# MEL Camera Engine 2.0 — primera fase

## Alcance del candidato

- La preparación de cámara requiere sensor OPEN sin error y recepción de un fotograma de análisis de la vinculación actual.
- Al perder el sensor o recibir un error de CameraX, la sesión termina y el anfitrión debe iniciar otra sesión explícitamente. No se intenta recuperar el sensor de otra aplicación ni eludir las restricciones de Android.
- El servicio deja de aceptar comandos de captura y de transmitir cuando el sensor no está disponible. Los cambios de lente o formato restablecen la confirmación de disponibilidad.
- La interfaz anfitriona distingue un error de una inicialización normal. El controlador recibe el cierre de conexión; una causa específica en su interfaz permanece pendiente.
- Se conserva el protocolo TLS, MediaStore, la activación local y el diseño MEL 2.0.

## Segunda intervención

- Máquina de estados independiente por generación, con límite de 15 segundos y descarte de eventos atrasados.
- Controles locales de fotografía y vídeo en la pantalla anfitriona, sin crear una segunda sesión ni activar la cámara automáticamente.
- Mensajes locales de captura y guardado, con exclusión de capturas simultáneas y temporizadores pendientes.
- Siete pruebas JUnit añadidas en `CameraReadinessTest`. Se ejecutaron siete casos equivalentes con Kotlin/JVM, todos aprobados; el hash del archivo probado coincide con el blob del repositorio (52df346b1697e35763bee7143c19ae2e5b9ebf14). No se ejecutó Gradle ni la suite Android.

## Validación pendiente

No se certifica la APK ni el dispositivo físico con esta modificación. Ejecutar en una instalación de desarrollo:

```bash
./gradlew --no-daemon --max-workers=1 testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

La distribución oficial sigue correspondiendo a Codemagic; no activar compilaciones automáticas en GitHub Actions.

| Caso | Resultado esperado |
| --- | --- |
| Inicio autorizado, sin fotogramas | La interfaz no indica cámara activa |
| Sensor abierto y primer fotograma | Cámara activa |
| Abrir otra aplicación y provocar pérdida de sensor | Finalizar sesión, mostrar explicación local |
| Cerrar aplicación competidora | No iniciar otra sesión sin acción del anfitrión |
| Reactivar MEL explícitamente | Nueva sesión autorizada si Android permite el sensor |
| Cambiar lente/formato durante sesión | No indicar captura disponible hasta confirmar la nueva vinculación |
| Desactivar MEL o revocar autorización | Cerrar acceso del controlador |
| Revocar permiso o activar interruptor de privacidad de cámara | No capturar ni restablecer el permiso automáticamente |
| Grabación en conflicto | Finalizar captura y verificar integridad del archivo |
| Denegar audio | Probar foto y vídeo sin audio cuando esté permitido |
| Android 10, 13, 14, 15 y 16, dos dispositivos físicos | Verificar estados, notificación, permisos, TLS y archivos |

## Pendientes

Pruebas físicas, supervisión de fotogramas estancados, mensajes específicos de error al controlador, cámara local profesional, capacidades y controles por sensor, alternativas de calidad, rendimiento, temperatura y certificación completa. Verificar además los controles locales, la concurrencia con comandos existentes y el diseño en pantallas pequeñas. El visor local completo aún no está integrado. No considerar M1–M12 concluidos.
