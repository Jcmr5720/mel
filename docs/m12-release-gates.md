# MEL Camera Engine 2.0 — Puertas de certificación M12

Estado: candidato de desarrollo; no certificado para distribución.

| Puerta | Evidencia | Estado |
| --- | --- | --- |
| Lógica Kotlin independiente | 37/37 casos equivalentes, seis blobs coincidentes | Aprobada para este alcance |
| Pruebas Gradle del proyecto | testDebugUnitTest | Pendiente |
| Análisis Android | lintDebug | Pendiente |
| Compilación Android | assembleDebug / assembleDebugAndroidTest | Pendiente |
| Pruebas instrumentadas | Un emulador o dispositivo a la vez | Pendiente |
| Comparación visual | Cinco pantallas y estados nuevos, fuentes grandes | Pendiente |
| Certificación física | Dos teléfonos, activación explícita, revocación, archivos y errores | Pendiente |
| Medición de energía | Protocolo energy-certification.md | Pendiente |

## Validación previa a distribución

En Codemagic o un entorno local de desarrollo configurado con el SDK y JDK requeridos por el proyecto, desde la rama candidata:

```bash
./gradlew --no-daemon --max-workers=1 testDebugUnitTest lintDebug
```

Después, ejecutar la compilación y las pruebas Android de acuerdo con el procedimiento existente. No activar GitHub Actions. No distribuir como certificado si faltan los resultados físicos o de compilación. Conservar informes, SHA y evidencia de los casos ejecutados; no incluir datos privados.

## Alcance pendiente

M7: ISO, obturación y balance de blancos manuales no implementados.
M8: diagnóstico de códecs disponible; selección y uso efectivo de codificación por hardware no certificados.
M10: comparación visual pendiente.
M11: ahorro energético real no medido.
M12: compilación y certificación física pendientes.

La activación por el anfitrión, los permisos, las restricciones del sistema y la revocación permanecen como condiciones obligatorias.

## Revisión antes de integrar en main — 2026-12-10

- Recompilados los seis componentes independientes y el verificador con kotlinc-jvm 1.9.0 y Java 21; nueva ejecución 37/37. Se comprobaron los seis hashes Git contra la rama candidata.
- Las pruebas instrumentadas comprueban ahora la visibilidad real de las dos advertencias tras desplazamiento, además de su presencia semántica. Pendientes de ejecución en Android.
- La rama candidata era descendiente directa de main, sin divergencias. La integración de código no implica certificación de la APK.
- Las referencias de Compose para produceState con claves variables y los métodos de prueba se revisaron contra la documentación oficial. No se dispone de SDK Android ni Gradle en este entorno, y no se han ejecutado las tareas Android ni GitHub Actions. La compilación mediante Codemagic permanece como puerta obligatoria de distribución.
