# MEL — Cámara remota para Android

**Dos teléfonos. Una conexión Wi-Fi privada. Control completo a distancia.** Usa un Android como cámara en el trípode y otro como visor y control remoto, sin necesidad de internet.

![Flujo visual de MEL: cámara, conexión y visor](docs/images/mel-overview.svg)

> Las imágenes son ilustraciones originales de la interfaz y su funcionamiento, no capturas de un dispositivo físico. Los datos de conexión son ejemplos.

## Qué puedes hacer

| Cámara | Control remoto |
| --- | --- |
| 📷 Fotos de máxima calidad disponible | 👁️ Visor MJPEG en directo |
| 🎬 Video con audio opcional | 🔍 Zoom, enfoque táctil y exposición |
| 🔐 PIN de seis dígitos y vinculación | ⏱️ Temporizador de 0, 3, 5 o 10 s |
| 🔋 Batería y espacio disponible | 📁 Galería, miniaturas y descarga de originales |

También incluye cambio de lente, flash/linterna, rotación del visor, reconexión, notificaciones y un mosaico opcional **Mel Cámara** en los ajustes rápidos.

## Uso en tres pasos

1. **Cámara:** instala MEL en dos dispositivos Android 10 o posteriores. Conéctalos a la misma Wi-Fi privada o a un hotspot. En el primero, selecciona **Cámara**, concede los permisos y activa el servicio.
2. **Vinculación:** en el segundo, abre **Control remoto**, escribe el PIN que muestra la cámara y selecciona el dispositivo. Si no aparece, toca **Conectar por IP** e introduce la IP y el puerto que muestra el primer teléfono. El PIN solo se necesita para la vinculación inicial.
3. **Captura:** usa el visor, toca la imagen para enfocar y ajusta los controles. Cambia entre foto y video y abre la galería desde el icono inferior. Para finalizar, desconecta el controlador y detén el servicio.

## Galería y archivos

![Galería remota: filtros, miniaturas y progreso de descarga](docs/images/gallery.svg)

Las fotos y videos originales se guardan en `DCIM/Mel` en la cámara. Al tocar una miniatura se transfiere el original a `DCIM/Camera` del controlador. Solo se confirma la descarga después de recibir todos los bytes y publicar el archivo; si falla, se elimina el archivo parcial.

## Arquitectura y organización

![Diagrama de arquitectura modular, comunicación y almacenamiento](docs/images/architecture.svg)

MEL usa Kotlin, Jetpack Compose, CameraX, coroutines, StateFlow, Android MediaStore y descubrimiento mDNS. El servicio de primer plano controla el ciclo de vida de cámara y la sesión TCP; CameraX, el almacenamiento, la decodificación y las pantallas se mantienen separados.

```text
app/src/main/java/com/jcmr5720/mel/
├── camera/
│   ├── engine/          # CameraX: captura, grabación, lentes y zoom
│   └── ...              # YUV a JPEG, enfoque y reglas de captura
├── media/               # Consulta de originales y almacenamiento de descargas
├── net/
│   ├── controller/      # Sesión, conexión y estados remotos
│   ├── protocol/        # Lectura/escritura de fotogramas y archivos
│   └── ...              # mDNS, vinculación, autorización y reconexión
├── notification/        # Notificaciones y mosaico Android
├── service/             # Coordinación del servicio y telemetría
├── theme/               # Colores y tema compartido
└── ui/
    ├── camera/          # Modo cámara local
    ├── components/      # Componentes Compose reutilizables
    ├── controller/
    │   ├── discovery/   # Selección, búsqueda y conexión por IP
    │   └── viewfinder/  # Vista previa y controles de captura
    ├── gallery/         # Galería y componentes de archivo
    └── main/            # Pantalla inicial

app/src/test/            # Pruebas unitarias agrupadas por responsabilidad
docs/images/             # Ilustraciones SVG originales del README
```

### Contrato de comunicación

- TCP en puerto dinámico, anunciado mediante mDNS (`_melcamera._tcp`).
- Autorización por PIN o token persistente; límite de intentos por dirección.
- Fotogramas y mensajes delimitados por cabeceras y longitud en bytes. Los archivos se transmiten en un bloque binario de longitud conocida.
- Cola de comandos por sesión, validaciones de tamaño y nombre, cancelación cuando se pierde la conexión.
- JPEG de vista previa RGB_565 y codificación limitada a 24 FPS; fotos y videos se conservan en su calidad original.

## Compilar y probar

Requisitos: Android Studio, JDK 17, Android SDK 36 y Gradle Wrapper incluido.

```bash
./gradlew --no-daemon testDebugUnitTest assembleDebug
```

Salida: `app/build/outputs/apk/debug/Mel.apk`. El workflow [Android Mel](../../actions) ejecuta las pruebas y guarda el artefacto `Mel-debug`.

Las pruebas cubren autorización, reconexión, controles de cámara, conversión YUV, formato de archivos, protocolo ante datos fragmentados o incompletos, estado remoto, descargas y validación de IPv4.

## Seguridad y limitaciones

- **El tráfico TCP/MJPEG y las credenciales no están cifrados.** Usar únicamente una red privada y de confianza; hace falta TLS o cifrado autenticado equivalente antes de una distribución amplia.
- Un controlador autorizado activo por cámara. La autorización fallida no debe desplazar al controlador existente.
- El PIN se renueva al iniciar el servicio. **Olvidar controladores vinculados** revoca las autorizaciones.
- Los lentes, enfoque, exposición, calidad de video, audio y rendimiento dependen del hardware y sus permisos.
- El límite de 24 FPS no equivale a una medición real. Se requieren pruebas físicas con dos teléfonos para latencia, consumo, reconexión, vídeo y transferencia.

## Distribución y firma

Desde MEL 1.2, las APK de distribución deben usar la misma clave permanente. Consulta [FIRMA.md](FIRMA.md) para configurar los secretos de firma; nunca incluyas la clave privada en el repositorio. Sin los secretos, el workflow de release produce una APK sin firmar. No es instalable hasta firmarla. Para actualizar sin desinstalar se requiere la misma firma y un número de versión superior.

## Créditos y licencia

MEL deriva de [landontowers/RemoteCamera](https://github.com/landontowers/RemoteCamera), bajo [GNU GPL-3.0](LICENSE). Atribuciones y modificaciones: [NOTICE.md](NOTICE.md). Diseño inspirado en [Jetpack Compose Samples](https://github.com/android/compose-samples) y [Now in Android](https://github.com/android/nowinandroid), con componentes propios, sin copiar recursos gráficos de terceros.
