# Mel — cámara remota para Android

Mel permite usar un teléfono en el trípode como cámara y un segundo Android como controlador, **sin internet**. Deriva del proyecto [RemoteCamera](https://github.com/landontowers/RemoteCamera), bajo licencia GNU GPL-3.0.

## Funciones incluidas

- Descubrimiento de cámaras mediante mDNS en Wi-Fi local.
- Autorización con PIN temporal de 6 dígitos visible en el teléfono cámara; recuerda el dispositivo para futuras conexiones en la misma red.
- Vista previa MJPEG con fotogramas limitados a 24 FPS para reducir CPU/red, disparo prioritario, zoom fluido y cambio de lentes admitidos por el teléfono.
- Grabación de video con audio cuando se concede el permiso, flash/linterna, rotación del visor y telemetría de batería/espacio.
- Galería remota y descarga de fotos/videos originales al segundo teléfono.
- Acciones de **Conectar/Desconectar** desde las notificaciones tanto en modo cámara como controlador.
- Mosaico opcional **Mel Cámara** en los ajustes rápidos de Android (añadirlo manualmente desde Editar controles).
- Servidor Android en primer plano con notificación visible. El servicio no se inicia por sí solo al reiniciarse.

## Cómo usar

1. Instala Mel en **dos Android 10 o superiores**.
2. Conecta los teléfonos a una misma Wi-Fi privada, o activa el punto de acceso de uno de ellos.
3. En el teléfono del trípode selecciona **Cámara**, concede permisos y activa el servidor.
4. Observa el **PIN de seis dígitos** que aparece en la pantalla de la cámara.
5. En el segundo dispositivo abre **Control**, introduce el PIN **solo la primera vez** y selecciona el servidor detectado. Mel recordará esa cámara para reconexiones posteriores.
6. Utiliza el visor para tomar fotos, cambiar zoom, grabar videos y consultar la galería.

7. Desde el panel de notificaciones puedes **Desconectar** la cámara o volver a **Conectar**. Para un acceso aún más directo, añade el mosaico **Mel Cámara** desde la edición de ajustes rápidos de Android. Si Android requiere permiso de cámara, la app se abrirá para solicitarlo.

Los originales se guardan en `DCIM/Mel` en el teléfono cámara. Las descargas se almacenan en `DCIM/Camera` en el dispositivo controlador.

## Seguridad y limitaciones

- Solo el teléfono cámara puede iniciar el servicio y mostrar el PIN; las funciones de visor, fotografía, control y descarga requieren autorización.
- El código PIN se renueva al iniciar el servicio y se limitan los intentos por conexión.
- **La transmisión TCP/MJPEG no está cifrada**. No usar en redes públicas ni compartidas con desconocidos. Para producción se requiere cifrado y protección adicional contra intentos reiterados de conexión.
- Solo se acepta un controlador activo por teléfono cámara.
- La disponibilidad de lentes, calidad de video y zoom depende del dispositivo.
- Compila y ejecuta las pruebas unitarias desde GitHub Actions; **aún falta validar la baja latencia, las notificaciones y la reconexión en dos teléfonos físicos**. Los 24 FPS son un límite de codificación, no una medición de fluidez en dispositivos.

## Compilar y probar

Requisitos: Android Studio, JDK 17, Android SDK 36 y un entorno con Gradle.

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

La compilación de depuración genera `app/build/outputs/apk/debug/Mel.apk` y GitHub Actions almacena la APK como artefacto `Mel-debug` cuando el job termina correctamente.

## Licencia

Código original: landontowers/RemoteCamera. Este proyecto conserva `LICENSE` (GNU GPL-3.0) y `NOTICE.md` con la atribución y las modificaciones.
