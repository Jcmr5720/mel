# 2.0.0 (candidato; no publicado)

- Identidad óptica MEL, inicio OLED, activación explícita, vinculación con seis casillas y huella TLS.
- Visor profesional, zoom según hardware, compensación, cuadrícula, enfoque táctil, modo foto/video y duración real.
- Galería de tres columnas, fecha y duración de los archivos, ordenamiento y descarga de originales.
- Reconexión mDNS sin reutilizar puertos caducados, estado de Wi-Fi real y mensajes claros.
- Corrige la autorización de firma del hash TLS en Android Keystore. La identidad TLS se renueva una vez al actualizar; vuelve a vincular con PIN y huella verificada. No cambia la firma APK ni elimina archivos multimedia.
- 34 pruebas unitarias y 33 ejecuciones instrumentadas aprobadas (11 en cada uno de tres perfiles). Las últimas capturas del perfil grande no se recuperaron; el cierre automatizado completo sigue pendiente.
- Compilación de distribución delegada a Codemagic; GitHub Actions queda únicamente bajo invocación manual. Pendiente certificación física, firma y publicación.

# Changelog

## 1.4.0

- Mandatory encrypted TLS 1.2/1.3 transport and out-of-band camera identity verification.
- Non-exportable device identity, encrypted controller tokens and hashed camera tokens.
- Old pairings invalidated; both devices must upgrade and pair again.
- Structured modules for CameraX, networking, gallery and UI inherited from the 1.3 refactor.
- Regression tests for certificate fingerprints and device-level TLS/keystore tests.
- Isolated release signing runner, checksums, verified release option and pinned CI actions.
- Open-source contributor documentation and vulnerability reporting policy.

## 1.3

- Compact interface, remote viewfinder, exposure, focus, timer and media previews.
- Connection recovery, modular Kotlin/Compose implementation and safer file transfers.
- Legacy plaintext transport; upgrade to 1.4.0 for secure connections.
