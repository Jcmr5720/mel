# MEL 2.0.0 — certificación física pendiente

Estado: NO CERTIFICADO. La compilación y firma se realizan en Codemagic por el mantenedor. Este registro no acredita pruebas que aún no se han ejecutado.

Registrar commit, SHA-256 de APK, huella del certificado de firma, modelos de los dos teléfonos, versiones Android, red de prueba y fecha. Usar dispositivos de prueba propios, con consentimiento explícito y sin material personal. No desinstalar la aplicación existente ni borrar datos para forzar una actualización.

| Prueba | Criterio | Estado |
| --- | --- | --- |
| Actualización 1.4.0 → 2.0.0 | Misma firma, versionCode 6, conserva multimedia; nueva vinculación TLS según diseño | Pendiente |
| Activación y detención | Solo con permiso explícito, indicador visible, detención efectiva por propietario | Pendiente |
| Descubrimiento mDNS | Ambos teléfonos en misma Wi-Fi privada; descubre cámara, también sin internet | Pendiente |
| Vinculación | PIN correcto y huella verificada en el dispositivo; errores correctos ante credenciales equivocadas | Pendiente |
| IP manual y reconexión | IP y puerto válidos; recuperación tras interrupción y reinicio de cámara | Pendiente |
| Visor | Fotogramas reales, orientación, encuadre, enfoque, zoom, EV y flash según hardware | Pendiente |
| Fotografía y temporizador | Una captura por acción, confirmación real, original conservado | Pendiente |
| Vídeo | Inicio/fin, duración, audio opcional, gestión de desconexión | Pendiente |
| Galería | Filtros, fecha, duración, actualización y descarga de originales íntegros | Pendiente |
| Permisos y ciclo de vida | Denegación, revocación, cierre y reapertura sin activación no consentida | Pendiente |
| Accesibilidad y pantalla | TalkBack, fuente ampliada, orientación y navegación del sistema | Pendiente |
| Rendimiento | Comparar 1.4.0 y 2.0.0 en el mismo hardware, red y escenario: CPU, RAM, batería, FPS y latencia | Pendiente |
| Firma y distribución | Verificar APK firmada, certificado coincidente, SHA-256, versión y publicación solo tras aprobación | Pendiente |

Completar con resultados reales. No usar las capturas sintéticas de Compose para certificar cámara, red o rendimiento físico.
