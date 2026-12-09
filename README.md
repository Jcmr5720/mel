# MEL — Cámara remota para Android / Remote Camera

[![Validación Android manual](https://github.com/Jcmr5720/mel/actions/workflows/android.yml/badge.svg)](https://github.com/Jcmr5720/mel/actions/workflows/android.yml) [![GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE) [![Releases](https://img.shields.io/github/v/release/Jcmr5720/mel?include_prereleases)](https://github.com/Jcmr5720/mel/releases)

**English:** MEL is an open-source remote camera app: turn a spare Android phone into a private Wi-Fi camera and control it from another Android. Live preview, photos, video, gallery and encrypted local connections — no cloud required.

[Releases / Versiones](https://github.com/Jcmr5720/mel/releases) · [Security](SECURITY.md) · [Contribute](CONTRIBUTING.md) · [Changelog](CHANGELOG.md)

**Dos teléfonos. Una conexión Wi-Fi privada. Control completo a distancia.** Usa un Android como cámara en el trípode y otro como visor y control remoto, sin necesidad de internet.

### MEL 2.0 — código integrado, candidato a publicación

<img src="docs/design/captures/home.webp" alt="Inicio MEL 2.0" width="19%"> <img src="docs/design/captures/camera.webp" alt="Activación de cámara" width="19%"> <img src="docs/design/captures/pairing.webp" alt="Vinculación" width="19%"> <img src="docs/design/captures/viewfinder.webp" alt="Visor" width="19%"> <img src="docs/design/captures/gallery.webp" alt="Galería" width="19%">

> Capturas reales de Compose en un emulador Android 15. El visor y la galería contienen imágenes sintéticas deterministas de pruebas, no un flujo de cámara física. [Referencias y contrato visual](docs/design/README.md) · [Comparaciones de CI](https://github.com/Jcmr5720/mel/actions/runs/47989498828/artifacts/16136876677).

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
2. **Vinculación:** en el segundo, abre **Control remoto**, escribe el PIN y la huella TLS de 32 caracteres que aparecen en la pantalla física de la cámara; selecciona el dispositivo. Si no aparece, toca **Conectar por IP** e introduce la IP y el puerto que muestra el primer teléfono. El PIN y la huella solo se necesitan para la vinculación inicial. No obtengas la huella desde la red ni de un tercero.
3. **Captura:** usa el visor, toca la imagen para enfocar y ajusta los controles. Cambia entre foto y video y abre la galería desde el icono inferior. Para finalizar, desconecta el controlador y detén el servicio.

## Galería y archivos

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
│   ├── security/        # TLS, identidad y protección de tokens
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

- TLS 1.2/1.3 en puerto dinámico, anunciado mediante mDNS (`_melcamera-v2._tcp`).
- Huella SHA-256 (128 bits) comprobada fuera de banda antes de enviar el PIN o token; autorización por PIN y tokens aleatorios. La cámara conserva solo su hash; el controlador los cifra con AndroidKeyStore.
- Fotogramas y mensajes delimitados por cabeceras y longitud en bytes. Los archivos se transmiten en un bloque binario de longitud conocida.
- Cola de comandos por sesión, validaciones de tamaño y nombre, cancelación cuando se pierde la conexión.
- JPEG de vista previa RGB_565 y codificación limitada a 24 FPS; fotos y videos se conservan en su calidad original.

## Compilar y probar

Requisitos: Android Studio, JDK 17, Android SDK 36 y Gradle Wrapper incluido.

```bash
./gradlew --no-daemon --max-workers=1 testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

Salida local: `app/build/outputs/apk/debug/Mel.apk`. GitHub Actions no compila automáticamente al enviar cambios; se conserva la validación manual para diagnósticos. La distribución se compila por el mantenedor en Codemagic.

Las pruebas cubren autorización, reconexión, controles de cámara, conversión YUV, formato de archivos, protocolo ante datos fragmentados o incompletos, estado remoto, descargas y validación de IPv4.

## Seguridad y limitaciones

- **Desde 1.4.0:** el visor, las credenciales, los comandos y las descargas viajan por TLS; la identidad se verifica mediante la huella física del dispositivo. No hay alternativa sin cifrado. Usa una LAN de confianza; el descubrimiento mDNS no es secreto.
- Al actualizar a 2.0.0, la identidad TLS de cámara se renueva una vez para corregir la autorización de firma de Android Keystore. Verifica la nueva huella y el PIN; los archivos multimedia y la firma APK se conservan. Actualiza ambos dispositivos y vincúlalos de nuevo. Las versiones 1.3 y anteriores no cifraban la comunicación; no son compatibles con la nueva conexión. No descargues artefactos históricos como versiones oficiales.
- Un controlador autorizado activo por cámara. La autorización fallida no debe desplazar al controlador existente.
- El PIN se renueva al iniciar el servicio. **Olvidar controladores vinculados** revoca las autorizaciones.
- Los lentes, enfoque, exposición, calidad de video, audio y rendimiento dependen del hardware y sus permisos.
- El límite de 24 FPS no equivale a una medición real. Se requieren pruebas físicas con dos teléfonos para latencia, consumo, reconexión, vídeo y transferencia.

## Distribución y firma

Desde MEL 1.2, las APK de distribución deben usar la misma clave permanente. MEL 2.0.0 se compila y firma mediante Codemagic por el mantenedor. Consulta [FIRMA.md](FIRMA.md); no incluyas claves privadas en el repositorio. La publicación oficial queda pendiente de la certificación física y de verificar firma, versión y checksum. Para actualizar sin desinstalar se requiere la misma firma y un número de versión superior.

## Créditos y licencia

MEL deriva de [landontowers/RemoteCamera](https://github.com/landontowers/RemoteCamera), bajo [GNU GPL-3.0](LICENSE). Atribuciones y modificaciones: [NOTICE.md](NOTICE.md). Diseño inspirado en [Jetpack Compose Samples](https://github.com/android/compose-samples) y [Now in Android](https://github.com/android/nowinandroid), con componentes propios, sin copiar recursos gráficos de terceros.


## Estado de MEL 2.0

El rediseño tiene una interfaz OLED con recursos ópticos propios y mantiene el transporte TLS autenticado. Consulta [el contrato visual y la certificación](docs/design/README.md). Las referencias en `docs/design/references` son propuestas; `docs/design/captures` contiene capturas reales de Compose con datos de prueba. El código está preparado para Codemagic; no se ha publicado una release 2.0.0.
