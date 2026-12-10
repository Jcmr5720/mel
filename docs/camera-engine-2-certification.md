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

## Tercera intervención — visor anfitrión

- Visor local opcional dentro de la pantalla Cámara, con cuadrícula y rotación de imagen según el fotograma de CameraX.
- Comparte la sesión existente, sin solicitar otro sensor, sin modificar la autenticación y sin agregar un canal de red.
- El visor se abre por acción del propietario y se limita al ciclo de vida RESUMED; al cerrarlo o perder disponibilidad se invalida su token y se limpia el flujo local en memoria.
- Máximo teórico de 8 fps para la vista local; se reutiliza una sola conversión JPEG cuando coincide con la vista remota. No constituye una medición física.
- Botón de desactivación disponible durante la inicialización del sensor.
- No se ha compilado ni certificado el nuevo visor en Android.

## Cuarta intervención — capacidades del lente

- Lectura de las capacidades de CameraX y Camera2 del lente actualmente vinculado, sin crear otra sesión.
- Diagnóstico local de flash, límites de zoom, compensación EV, ISO, obturación, enfoque manual, modos de balance de blancos, RAW y estabilización.
- Los datos se invalidan durante cambio de lente, interrupción y cierre del servicio.
- La interfaz distingue capacidad del hardware de funcionalidad implementada; no añade controles manuales no certificados ni modifica el protocolo remoto.
- Android SDK y Gradle no están disponibles en el entorno de esta intervención. La compilación y la comprobación física del diagnóstico siguen pendientes.

## Quinta intervención — perfiles de captura

- Selector de calidad local, disponible con el servicio detenido: máxima (2160/1080/720/480), equilibrada (1080/720/480) y ligera (720/480). Son preferencias de resolución de video, no una garantía de salida.
- Preferencia persistida en almacenamiento privado de la aplicación. La sesión nueva la aplica en CameraX mediante una lista de calidades ordenadas.
- El modo ligero usa CAPTURE_MODE_MINIMIZE_LATENCY; los otros priorizan calidad fotográfica. No se cambia el perfil durante una grabación ni por protocolo remoto.
- Se añadieron cuatro casos JUnit; cuatro casos equivalentes ejecutados con Kotlin/JVM resultaron aprobados. El archivo probado coincide con el blob 1a35e25a18a95a6ed29e3afdddfc14e1b31186d6.
- La prueba de JVM no valida CameraX, el selector Compose ni las combinaciones de superficies. Pendiente compilación Android y medición de archivos reales.

## Sexta intervención — diagnóstico de recursos del anfitrión

- Panel local con batería, carga, temperatura de batería, almacenamiento, estado térmico del sistema y modo ahorro de energía.
- Advertencias orientativas: batería <= 15 % sin carga, espacio < 512 MiB o estado térmico severo y superiores. Lecturas no disponibles se muestran como desconocidas.
- Muestreo cada cinco segundos fuera del hilo de UI, solo mientras la pantalla anfitriona está RESUMED y el servicio activo. No se modifican permisos ni el protocolo remoto.
- Cuatro pruebas JUnit añadidas; cuatro casos equivalentes ejecutados con Kotlin/JVM y aprobados. Blob verificado: 59697028a756a72b6673aeec4aa61d05f6f30acf.
- No se ha medido ahorro energético real. El nuevo diagnóstico no modifica automáticamente el funcionamiento de la cámara.

## Séptima intervención — controles ópticos locales y diagnóstico de códecs

- M7: zoom, compensación EV y enfoque central ya presentes en el candidato; disponibles en el visor anfitrión sin controlador conectado ni grabación activa. ISO, obturación y balance de blancos manuales siguen pendientes.
- M8 (parcial): inventario local H.264/H.265 de codificadores regulares, sin alias, mediante MediaCodecList. Distingue hardware declarado, software, tipo no confirmado, ausencia y error de lectura. La consulta es bajo demanda, fuera del hilo principal y con la cámara detenida.
- No abre un codificador ni modifica la captura, el protocolo, las autorizaciones o las transmisiones. No demuestra qué códec usa CameraX, compatibilidad con resoluciones concretas ni ahorro de energía.
- Siete casos equivalentes de clasificación ejecutados con Kotlin/JVM, aprobados; blob local probado 71dcbb03f27a620430e2f0b4c12be702deb2ba34. Pendiente Gradle y validación en Android.

## Octava intervención — M10 consolidación visual parcial

- Separa la vinculación de dispositivos del estado del teléfono. Batería, estado térmico, almacenamiento y alertas quedan visibles; temperatura y ahorro de energía se despliegan bajo demanda.
- Las filas de información se apilan en anchuras reducidas y con escalado de fuente >= 1.3, sin truncar textos.
- Etiqueta accesible para el interruptor de cuadrícula. Se conservan recursos gráficos, colores, activación explícita y controles de desactivación.
- Dos pruebas instrumentadas añadidas para alertas visibles con detalles plegados y ausencia de telemetría. No ejecutadas; falta certificación visual en emulador y teléfono.
- Sin cambios de permisos, red, captura ni servicio.

## Novena intervención — M11 muestreo de recursos

- Batería, temperatura y estado térmico mantienen el intervalo de cinco segundos mientras el anfitrión está RESUMED.
- Almacenamiento: intervalo de 15 segundos con al menos 1 GiB libre y sin grabación; cinco segundos con grabación, menos de 1 GiB o lectura desconocida. Puede existir un retraso de hasta 15 segundos ante una reducción repentina del espacio.
- El caché local se descarta al cambiar el estado de grabación o salir de RESUMED. Un fallo de consulta invalida el valor al refrescar. No afecta la telemetría remota.
- En condiciones estables, el número de consultas de almacenamiento pasa teóricamente de 12 a 4 por minuto; no equivale a una reducción del consumo energético del dispositivo.
- Ocho casos equivalentes Kotlin/JVM ejecutados y aprobados (blob fa2f875f24bf3d0afa74b377153f18a3da46d38a). Se añaden ocho pruebas JUnit, pendientes de ejecución con Gradle.
- Protocolo físico reproducible en `docs/energy-certification.md`. No hay resultados físicos todavía.

## Décima intervención — M12 revisión de candidato

- Referencia de validación: `f673cdff40aa73775b9d5330125d17f1dc5a090f`.
- Validación independiente con Kotlin/JVM 1.9.0 y Java 21: 37/37 casos equivalentes aprobados; no constituye ejecución de las clases JUnit originales ni compilación Android.
- Se verificó la identidad Git de los seis archivos fuente probados: CameraReadiness (52df346b1697e35763bee7143c19ae2e5b9ebf14), CaptureProfile (1a35e25a18a95a6ed29e3afdddfc14e1b31186d6), OwnerOptics (83d2dae849e70f329a8fef7ddf91c4d0a93e5c5d), OwnerCodecSupport (71dcbb03f27a620430e2f0b4c12be702deb2ba34), OwnerDeviceHealth (59697028a756a72b6673aeec4aa61d05f6f30acf) y OwnerStorageSampler (fa2f875f24bf3d0afa74b377153f18a3da46d38a).
- Casos por componente: disponibilidad 7, perfiles 5, óptica 4, códecs 7, diagnóstico 6, almacenamiento 8.
- Pruebas instrumentadas del panel de salud ajustadas para desplazarse hasta los controles en pantallas estrechas y exigir tres lecturas desconocidas cuando no hay telemetría. No ejecutadas.
- Sin cambios del motor, permisos, activación, transporte ni políticas de autorización durante esta intervención.
- Entorno sin Android SDK ni Gradle instalado; sin acceso de red al repositorio desde el contenedor. Acceso al código por conector GitHub. No se ejecutó GitHub Actions ni se generó APK.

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
| Abrir y cerrar el visor local | Solo se muestran fotogramas mientras está visible y autorizado |
| Salir de MEL con el visor abierto | Limpiar el flujo local y descartar fotogramas pendientes |
| Rotación del teléfono y cambio de lente | Verificar orientación, proporción y cuadrícula en ambas cámaras |
| Fotografía y grabación desde el anfitrión | Comprobar guardado, estados y ausencia de conflictos |
| Desactivar durante la inicialización | Finalizar la sesión sin reactivación automática |
| Cambiar de lente con diagnóstico abierto | Limpiar datos anteriores y mostrar las capacidades del lente vigente |
| Lente sin RAW, enfoque manual o datos Camera2 | Mostrar estado compatible/no compatible/sin datos según corresponda, sin activar modos inexistentes |
| Seleccionar perfil y reiniciar aplicación | Conservar preferencia y aplicarla en la próxima activación |
| Grabar con los tres perfiles | Verificar dimensiones del archivo, audio, integridad y alternativas compatibles |
| Intentar cambiar perfil durante sesión | Rechazar cambio sin modificar la grabación ni la sesión |
| Abrir/cerrar pantalla anfitriona | Iniciar/detener muestreo local sin conservar lecturas obsoletas |
| Estado térmico severo, batería baja y espacio escaso | Mostrar advertencias y conservar control de desactivación |
| Consultar compatibilidad de vídeo con cámara detenida | Mostrar H.264/H.265 sin activar sensor ni encoder, sin mostrar como certificado el soporte declarado |
| Android 10, 13, 14, 15 y 16, dos dispositivos físicos | Verificar estados, notificación, permisos, TLS y archivos |

## Pendientes

Pruebas físicas, supervisión de fotogramas estancados, mensajes específicos de error al controlador, cámara local profesional, validación física de capacidades y controles manuales por sensor, alternativas de calidad, rendimiento, temperatura y certificación completa. Verificar además los controles locales, la concurrencia con comandos existentes y el diseño en pantallas pequeñas. El visor local básico está integrado en código; faltan controles profesionales, verificación visual y pruebas de rendimiento. No considerar M1–M12 concluidos.
