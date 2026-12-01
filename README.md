# Mel 1.3 — cámara remota para Android

Mel permite usar un teléfono en el trípode como cámara y un segundo Android como controlador, **sin internet**. Deriva del proyecto [RemoteCamera](https://github.com/landontowers/RemoteCamera), bajo licencia GNU GPL-3.0.

## Interfaz de cámara

- Un mismo tema de alto contraste para pantallas, campos y diálogos.
- PIN, IP y puerto en el modo cámara solo al activar el servicio; ayuda disponible bajo demanda.
- Selector remoto desplazable, acceso manual por IP plegable y estados de conexión concisos.
- Visor con panel de captura compacto; zoom continuo y exposición se despliegan al tocar sus indicadores.
- Galería adaptativa con filtros, miniaturas y estados de descarga.

Inspiración de diseño: [Jetpack Compose Samples](https://github.com/android/compose-samples) (Jetcaster, Jetsnack y Reply) y [Now in Android](https://github.com/android/nowinandroid). La interfaz de Mel se implementa con componentes propios, sin copiar recursos de terceros ni añadir dependencias.

## Funciones incluidas

- Pantalla inicial con **dos acciones visuales**: Usar como cámara y Controlar cámara, accesibles sin leer instrucciones largas.
- Controles que respetan las barras nativas de navegación y el teclado de Android; el obturador no tapa la selección de cámaras ni el acceso manual.
- Descubrimiento mDNS mejorado: bloqueo multicast durante la búsqueda, resoluciones de servicio serializadas, preferencia IPv4 y nueva búsqueda si no aparecen cámaras. Se mantiene la conexión manual por **IP y puerto** como alternativa.
- Autorización por PIN temporal de 6 dígitos, tokens independientes para cada teléfono controlador, bloqueo temporal tras múltiples intentos incorrectos y opción **Olvidar controladores vinculados** en el teléfono cámara.
- Reconexión con cuatro intentos escalonados, reutilización de IP conocida y respeto al botón Desconectar.
- Vista previa MJPEG de bajo consumo: preferencia 960×720, límite de codificación de 24 FPS, decodificación RGB_565 sin copias JPEG redundantes, controles con envío serializado, zoom fluido y cambio de lentes.
- **Enfoque táctil** sobre la vista previa (según compatibilidad del autofocus del dispositivo).
- **Exposición EV** con límites obtenidos de CameraX, solo en equipos compatibles.
- **Temporizador de fotos** de 0, 3, 5 o 10 segundos y cancelación del disparo pendiente.
- **Miniaturas reales en la galería** solicitadas cuando son visibles, para no descargar automáticamente fotos y videos completos.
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
5. En el segundo dispositivo abre **Controlar cámara**, introduce el PIN **solo la primera vez** y selecciona el servidor detectado. Mel recordará esa cámara para futuras conexiones.
6. Si no encuentra la cámara, Mel volverá a buscar. También puedes tocar **¿No aparece? Conectar por IP** e introducir los valores mostrados en la pantalla del teléfono cámara.
7. Utiliza el visor para enfocar con un toque, ajustar EV, elegir 0/3/5/10 segundos de temporizador, tomar fotos, cambiar zoom, grabar videos y consultar miniaturas en la galería.

8. Desde el panel de notificaciones puedes **Desconectar** la cámara o volver a **Conectar**. Para un acceso aún más directo, añade el mosaico **Mel Cámara** desde la edición de ajustes rápidos de Android. Si Android requiere permiso de cámara, la app se abrirá para solicitarlo.

Los originales se guardan en `DCIM/Mel` en el teléfono cámara. Las descargas se almacenan en `DCIM/Camera` en el dispositivo controlador.

## Seguridad y limitaciones

- Solo el teléfono cámara puede iniciar el servicio y mostrar el PIN; las funciones de visor, fotografía, control y descarga requieren autorización.
- El código PIN se renueva al iniciar el servicio y se limitan los intentos **también entre conexiones consecutivas**. Una conexión no autorizada no desplaza al controlador existente.
- **El transporte TCP/MJPEG y las credenciales no están cifrados**. No usar en Wi-Fi públicas ni compartidas con desconocidos. **Antes de distribuirla ampliamente, hace falta TLS o cifrado autenticado equivalente**.
- Solo se acepta un controlador activo por teléfono cámara.
- La disponibilidad de lentes, calidad de video y zoom depende del dispositivo.
- Las pruebas unitarias cubren el protocolo, intentos de PIN, política de reconexión y valores de toque/temporizador/exposición. GitHub Actions ejecuta compilación y pruebas. **Aún faltan pruebas físicas con dos teléfonos** de latencia, notificaciones, recuperación de red y consumo. Los 24 FPS son un límite de codificación, no una medición real. Se mantiene MJPEG mientras no existan mediciones que justifiquen reemplazarlo por H.264.

## Firma y actualizaciones

Desde Mel 1.2 las APK de distribución deben usar una **clave permanente**, no la firma temporal de depuración. El propietario dispone de su respaldo privado. La configuración de los cuatro secretos necesarios en GitHub Actions se explica en [FIRMA.md](FIRMA.md). Sin estos secretos, el workflow de release genera solamente una APK sin firmar (no instalable); no publiques ni compartas la clave privada en GitHub.

Las APK anteriores firmadas con otra clave requieren desinstalar Mel una única vez para pasar a la firma permanente. Desde entonces, las próximas APK firmadas con **esa misma clave** y número de versión superior podrán actualizar sin desinstalar.

## Compilar y probar

Requisitos: Android Studio, JDK 17, Android SDK 36 y un entorno con Gradle.

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

La compilación de depuración genera `app/build/outputs/apk/debug/Mel.apk` y GitHub Actions almacena la APK como artefacto `Mel-debug` cuando el job termina correctamente.

## Licencia

Código original: landontowers/RemoteCamera. Este proyecto conserva `LICENSE` (GNU GPL-3.0) y `NOTICE.md` con la atribución y las modificaciones.
