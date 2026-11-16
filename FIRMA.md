# Firma de distribución de Mel

Mel usa el paquete Android `com.jcmr5720.mel`.

**Nunca subas al repositorio** archivos `.jks`, contraseñas ni el contenido de los secretos. La clave es privada. GitHub Actions firma las compilaciones de `main` si se configuran estos secretos en **Settings → Secrets and variables → Actions → New repository secret**:

| Secreto | Valor |
|---|---|
| `MEL_KEYSTORE_BASE64` | Archivo de firma `.jks` convertido a Base64 sin saltos de línea |
| `MEL_KEYSTORE_PASSWORD` | Contraseña del almacén |
| `MEL_KEY_ALIAS` | Alias de la clave de Mel |
| `MEL_KEY_PASSWORD` | Contraseña de la clave |

Para obtener el Base64 del archivo localmente:

**Windows PowerShell**

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes('C:\ruta\Mel_Firma_Permanente.jks'))
```

**Linux**

```bash
base64 -w0 Mel_Firma_Permanente.jks
```

El workflow `Mel Release` ejecuta las pruebas, compila la APK con la firma proporcionada y publica el artefacto `Mel-Release-Firmada` en GitHub Actions. Si todavía no están configurados los secretos, genera una APK **sin firmar** (no instalable directamente), para firmarla en un entorno local de confianza con `apksigner`.

## Firma local

Usa la utilidad `apksigner` del Android SDK Build Tools 36, con la misma clave de respaldo:

```bash
apksigner sign --ks Mel_Firma_Permanente.jks --ks-key-alias mel-permanente --out Mel-Firmada.apk Mel-Sin-Firmar.apk
apksigner verify --verbose --print-certs Mel-Firmada.apk
```

La consola solicitará las contraseñas; **no las escribas en comandos públicos, scripts o registros**. Al usar exactamente la misma firma, las APK posteriores con `versionCode` superior se actualizarán sin desinstalación.

**Nota:** las versiones antiguas de Mel distribuidas con firmas de depuración distintas no pueden actualizarse in situ. Es necesaria una única desinstalación para pasar a la primera versión firmada con esta clave.

**Seguridad:** el proyecto conserva pendiente el cifrado de su conexión TCP entre celulares; la firma del APK no cifra el tráfico de red.
