# MEL — Certificación energética M11

## Preparación

Comparar el candidato con el commit anterior usando el mismo teléfono, versión Android, perfil, brillo, Wi-Fi, orientación, escena y temperatura inicial comparable. Desactivar aplicaciones de prueba ajenas y dejar que el equipo se enfríe entre sesiones. Utilizar exclusivamente escenas de prueba y activación explícita por el propietario. No modificar permisos ni desactivar indicadores del sistema.

## Protocolo

1. Registrar modelo, versión Android, commit, perfil, temperatura ambiente, porcentaje y temperatura iniciales de batería, almacenamiento y estado térmico. No incluir PIN, huellas, direcciones IP ni archivos privados.
2. Medir 20 minutos por caso: MEL inactivo; sesión autorizada sin visor; visor local; grabación local con perfil equilibrado. Comparar también ligero y máxima calidad cuando el dispositivo los soporte.
3. Repetir tres veces por variante, alternando el orden de los commits. Mantener la alimentación desconectada durante la ventana de medición. Si se usa ADB, consultar métricas al inicio y fin sin mantener una carga USB durante la prueba.
4. Capturar las métricas disponibles mediante herramientas de desarrollo Android (Battery Historian, Android Studio Profiler o `adb shell dumpsys batterystats`). Si el equipo ofrece contador de carga, registrar diferencia en mAh; no confundir corriente instantánea con energía ni atribuir el consumo total del dispositivo exclusivamente a MEL.
5. Registrar temperatura máxima, estado térmico, errores, duración real, tamaño y dimensiones de grabación. Detener inmediatamente si Android advierte de temperatura severa o se compromete la integridad del dispositivo.
6. Comparar medianas y dispersión. Un resultado inconcluso se marca como tal; no declarar ahorro si las mediciones no lo sustentan.

## Registro (sin datos físicos todavía)

| Commit / equipo | Caso / perfil | Duración | Batería inicial/final | Carga inicial/final (mAh) | Temperatura máxima | Estado térmico | Errores |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Pendiente | Pendiente | — | — | — | — | — | — |

## Aceptación

Verificar ausencia de regresiones en captura local, advertencias visibles, desactivación, cierre de sesión y funcionamiento de los perfiles. La reducción teórica de consultas de almacenamiento no es un resultado de energía. La certificación requiere datos físicos y archivos válidos.
