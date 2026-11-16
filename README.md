# Mel — Cámara remota Android

Aplicación Android para usar un segundo teléfono como mando de cámara, por Wi-Fi local sin internet. Incluye visor, foto, zoom, video, lentes y galería.

## Compilación

Android Studio, JDK 17 y SDK Android 36. Ejecuta `./gradlew testDebugUnitTest assembleDebug`. Archivos originales en `DCIM/Mel`.

## Uso

1. Conecta dos dispositivos Android 10+ a la misma red Wi-Fi privada o hotspot.
2. En el teléfono del trípode activa **Cámara**.
3. En el teléfono controlador abre **Control** y selecciona el servidor detectado.
4. Ajusta zoom, toma fotos, graba y descarga archivos.

**Seguridad:** la conexión TCP local no ofrece cifrado. Usa una Wi-Fi privada y autorizada; no actives el servicio en redes compartidas con desconocidos.

## Licencia

Adaptación de [RemoteCamera](https://github.com/landontowers/RemoteCamera), GNU GPL-3.0. Ver `LICENSE` y `NOTICE.md`.
