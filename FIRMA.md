# Firma y versiones de MEL

El identificador de aplicación permanece `com.jcmr5720.mel`. Conserva tu **misma clave permanente** y aumenta `versionCode` en `app/build.gradle.kts` en cada versión que distribuyas. Usa `versionName` semántica (por ejemplo, 1.4.0).

## Distribución con Codemagic

El mantenedor compila y firma MEL 2.0.0 en Codemagic, desde `main`, con JDK 17, SDK 36 y la firma permanente existente. No se añade un archivo de configuración de Codemagic ni se cambian sus ajustes externos. Si se utiliza el signing de Gradle, las variables que espera `app/build.gradle.kts` son `MEL_KEYSTORE_PATH`, `MEL_KEYSTORE_PASSWORD`, `MEL_KEY_ALIAS` y `MEL_KEY_PASSWORD`; configúralas únicamente en el entorno privado de compilación. El comando de distribución es `./gradlew --no-daemon --max-workers=1 assembleRelease`. La salida es `app/build/outputs/apk/release/Mel.apk`. Comprueba el certificado contra la versión instalada y el SHA-256 antes de publicar. No distribuyas una APK sin firma ni firmada con una clave distinta.

## Alternativa histórica: GitHub Actions (solo manual)

No se ejecuta al actualizar `main` ni es el flujo de distribución elegido para MEL 2.0.0.

El workflow **Mel Release** de rama main compila y prueba una APK sin credenciales de producción. Un runner separado descarga la APK y la firma si existen estos secretos de GitHub (Settings → Secrets and variables → Actions):

| Secreto | Valor |
|---|---|
| `MEL_KEYSTORE_BASE64` | Archivo de firma convertido a Base64 |
| `MEL_KEYSTORE_PASSWORD` | Contraseña del almacén |
| `MEL_KEY_ALIAS` | Alias de la clave |
| `MEL_KEY_PASSWORD` | Contraseña de la clave |

Nunca pegues los valores en un issue, commit, chat, configuración versionada ni captura. El archivo temporal se elimina al terminar la firma. No se entrega la clave a Gradle ni a código de pull requests.

La firma genera `Mel-Release-Firmada` y `SHA256SUMS.txt`; si no hay secretos, solo `Mel-Release-Sin-Firmar`. Para publicar una versión oficial, ejecuta manualmente el workflow en main con **publish_release**: exige firma, verifica la integridad y crea la etiqueta `v<versionName>` y release. No reemplaza etiquetas publicadas.

## Firma local alternativa

Construye la APK en un entorno de confianza:

```bash
./gradlew --no-daemon testDebugUnitTest assembleRelease
zipalign -P 16 -f 4 app/build/outputs/apk/release/Mel.apk Mel-aligned.apk
apksigner sign --ks /ruta/privada/mel.jks --ks-key-alias mel-permanente --out Mel-Firmada.apk Mel-aligned.apk
apksigner verify --verbose --print-certs Mel-Firmada.apk
sha256sum Mel-Firmada.apk
```

Usa Android SDK Build Tools 36. Los comandos solicitan las contraseñas; no las escribas en el historial. En Windows, la suma SHA-256 se obtiene con `Get-FileHash Mel-Firmada.apk -Algorithm SHA256`. Publica únicamente el APK firmado y su checksum. Conserva un respaldo privado del almacén.

Las compilaciones de depuración se firman con otra clave y no son versiones oficiales. Una instalación con otra firma exige desinstalar primero; actualizaciones posteriores con la misma clave y versionCode superior se instalan normalmente. TLS protege la comunicación; la firma del APK protege el origen de la aplicación.
