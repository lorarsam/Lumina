# Bitácora de verificación · Lumina EVA2

**Estado:** el rediseño publicado en `d8a59f5` pasó 12 pruebas instrumentadas y obtuvo `RESULT: PASS` en dos AVD en la corrida #20. La [evidencia conservada en el repositorio](evidencia/eva2-corrida-20.md) identifica el commit y las aserciones de ambos AVD.

## Resultados locales · Windows 11

| Prueba | Resultado y alcance |
|---|---|
| APK Debug y pruebas unitarias | Compilación correcta; 5 pruebas aprobadas. Incluye checksum, validación de lecturas y umbrales, firma, confirmaciones y validación de URL. |
| Android 17 (`Pixel_8`) | 11 pruebas instrumentadas aprobadas. Validan registro, persistencia y migración Room, navegación, historial, asistente de vinculación y comportamiento del panel ante un estado de desconexión. No prueban la radio entre los emuladores. |
| Rediseño en Android 16 (`Lumina_QA`) | 12 pruebas instrumentadas aprobadas, incluida la confirmación para reemplazar la URL y la clave del Nodo A. Esta prueba de interfaz usa un nodo simulado por el test y no verifica la conexión Wi‑Fi. |
| Android 16 y Android 17 | `AccesoYRoomTest` confirmó que un login incorrecto se rechaza y que las lecturas y alertas persisten después de reabrir la base. |
| Firmware | Compilación inicial con Arduino CLI, `esp32:esp32@2.0.17` y `ESP32Servo@1.1.2`. Las pruebas C++ locales cubrieron histéresis, posición intermedia, vencimiento manual y validación de datos. |
| `hertzbench validate firmware/eva2.yaml` | Escenario aceptado: dos nodos, duración de 120 s y semilla 11. |
| Ejemplo oficial `udp-3-scripted.yaml` | `RESULT: PASS` (5/5). Usó generadores de tráfico, sin firmware ESP32 ni Android. |
| Ejecución con ESP32 en Windows | Bloqueada inicialmente por `libqemu-xtensa not found`. La biblioteca Xtensa no estaba disponible; también se observó un aviso de RAM en un intento anterior. Se migró la prueba integrada a GitHub Actions con Ubuntu 24.04. |

## Verificación posterior en Pixel_8

`Pixel_8` es el AVD del flujo local actual. La versión de entrega compiló en Debug y Release y pasó 5 pruebas unitarias y 19 instrumentadas. Las pruebas instrumentadas cubren el acceso, la migración de SQLite, la sesión persistente, la vinculación y la interfaz. La instalación de uso conservó la cuenta, las lecturas, la URL y la clave cifrada del nodo al actualizar el APK.

Para compilar, actualizar y repetir las pruebas sin borrar datos, usa el flujo del [README](../README.md#usar-y-probar-lumina-en-pixel_8). En el recorrido con un nodo HTTP simulado se comprobaron ambos modos de control, las aperturas de 0 %, 50 % y 100 % con los botones y una posición intermedia con el dial. La integración de radio documentada a continuación corresponde a la revisión ejecutada en cada corrida.

## GitHub Actions · Hertzbench v0.4.4

| Corrida | Resultado observado | Acción o decisión |
|---|---|---|
| [#1](https://github.com/lorarsam/Lumina/actions/runs/47891468113) | Acceso de lectura y escritura a `/dev/kvm` verificado. | Ampliar el flujo para compilar QEMU y ejecutar el ejemplo oficial. |
| [#2](https://github.com/lorarsam/Lumina/actions/runs/47898026607) | QEMU Xtensa compiló. `avdmanager` no encontró el perfil `pixel_8`. | Elegir perfiles a partir del catálogo de `avdmanager`. |
| [#3](https://github.com/lorarsam/Lumina/actions/runs/47899508342) | Se escogieron perfiles disponibles, pero el script no encontró `pixel8.avd/config.ini` donde lo esperaba. | Crear los AVD en un directorio explícito de la corrida. |
| [#4](https://github.com/lorarsam/Lumina/actions/runs/47900039841) | `startup_failure` de GitHub Actions; no hubo trabajos ni logs del escenario. | Registrar como incidencia de arranque de la plataforma. |
| [#5](https://github.com/lorarsam/Lumina/actions/runs/47900411090) | En cola sin trabajos al revisar; la cancelación forzada devolvió HTTP 409. | Las corridas posteriores sí arrancaron. Esta corrida no prueba Hertzbench. |
| [#6](https://github.com/lorarsam/Lumina/actions/runs/47909446967) | Se creó el AVD y `emulator -version` falló por `libpulse.so.0`. | Instalar `libpulse0` en Ubuntu. |
| [#7](https://github.com/lorarsam/Lumina/actions/runs/47915581321) | `android-web-esp32.yaml`: Android arrancó e intentó consultar `/status`. El ESP32 registró `POWERON_RESET` y `entry 0x400805e4`, pero no `http listening on 80`. Resultado: `FAIL`. Lumina no se ejecutó. | Aislar el firmware del ejemplo con `bridge-web-esp32.yaml`, que usa el mismo `fw/web-node` sin emulador Android. |
| [#8](https://github.com/lorarsam/Lumina/actions/runs/47919926451) | `bridge-web-esp32.yaml`, sin AVD: el ESP32 registró `http listening on 80` a los 2,325 s desde el inicio de la medición. `RESULT: PASS` (1/1). | Confirmado el arranque del servidor sin Android. La diferencia con #7 orienta el diagnóstico hacia la ejecución integrada, pero no identifica la causa. |
| [#9](https://github.com/lorarsam/Lumina/actions/runs/47921571884) | `android-web-esp32.yaml`: el ESP32 inició el servidor, recibió `GET /status` y Android registró HTTP 200. `RESULT: PASS` del ejemplo oficial. El job falló en el paso posterior: `sdkmanager` no encontró `platforms;android-37`. | Corregir el identificador a `platforms;android-37.0`, tal como figura en el catálogo de Google. No hubo una corrida de Lumina. |
| [#10](https://github.com/lorarsam/Lumina/actions/runs/47923775684) | Con el SDK corregido en el flujo, el ejemplo oficial volvió a dar `RESULT: FAIL` antes del paso que lo instala. El serial del ESP32 registró `TG1WDT_SYS_RESET` y `TG0WDT_SYS_RESET`; no apareció `http listening on 80`. Android completó el arranque en unos 60,2 s. | Los resultados #7, #9 y #10 muestran que el ejemplo no pasa de manera consistente en este entorno. La corrección del SDK aún no se probó en ejecución. |
| [#11](https://github.com/lorarsam/Lumina/actions/runs/47942891222) | `android prepare` guardó el snapshot. Al restaurarlo, Android salió con un error de acceso a KVM; el escenario terminó con código 2 antes de evaluar las aserciones. | Configurar el acceso al dispositivo mediante una regla de `udev` para el usuario del runner y verificarlo después de preparar el AVD. |
| [#12](https://github.com/lorarsam/Lumina/actions/runs/47953553502) | KVM disponible antes y después de preparar `pixel8`. Se restauró el snapshot en 1,583 s y el emulador completó el arranque en 4,820 s. El ejemplo Android + ESP32 obtuvo `RESULT: PASS` (5/5). | Verificado el arranque con snapshot. El SDK `android-37.0` se instaló; Gradle se detuvo al resolver `org.gradle.toolchains.foojay-resolver-convention:1.0.0`, antes de compilar Lumina y preparar su segundo AVD. |
| [#13](https://github.com/lorarsam/Lumina/actions/runs/47956527450) | Actions leyó la versión de Java desde Gradle, instaló Temurin 25 y superó la configuración sin Foojay. El siguiente fallo fue resolver el plugin de Kotlin Compose (`2.2.10`). | Se verificó que la misma versión del plugin está publicada en Maven Central. Guardar un log detallado de resolución para identificar el error del runner. |
| [#14](https://github.com/lorarsam/Lumina/actions/runs/47956876239) | El APK de Lumina compiló en Ubuntu (`BUILD SUCCESSFUL`). El ejemplo oficial restauró el snapshot y el ESP32 abrió el servidor HTTP, pero Android dejó de detectar Wi‑Fi y no recibió HTTP 200. `RESULT: FAIL` (1/5). | El fallo de compilación no se reprodujo. Se omitieron las pruebas de Lumina porque falló el ejemplo. Comparar con un arranque en frío usando las mismas aserciones. |
| [#15](https://github.com/lorarsam/Lumina/actions/runs/47958740009) | Lumina volvió a compilar en Ubuntu. En el ejemplo oficial con arranque en frío, no se observó el anuncio del servidor HTTP del ESP32 ni una respuesta HTTP 200 en Android. `RESULT: FAIL`. | La compilación de Lumina está verificada en CI. El fallo de integración del ejemplo también apareció sin snapshot y el flujo omitió las dos corridas de Lumina. |
| [#16](https://github.com/lorarsam/Lumina/actions/runs/47962349242) | `diagnostico-lumina` ejecutó el escenario propio en dos AVD con snapshot. Ambos registraron lecturas y confirmaciones HTTP, pero fuera de varios plazos del escenario: `Pixel8` pasó 6/10 aserciones y `pixel_xl` pasó 1/10. | `RESULT: FAIL` en ambos. Revisar qué demoró la primera lectura. Mantener las mismas aserciones para comparar la siguiente prueba. |
| [#17](https://github.com/lorarsam/Lumina/actions/runs/48311018812) | Con mediciones de arranque: `Pixel8` no superó la verificación de ruta por `wlan0` de Hertzbench. En `pixel_xl`, abrir Room tardó 1,648 s, el alta temporal 43,516 s y validar la contraseña 50,866 s. La primera lectura llegó al segundo 98,307 de la simulación. | Iniciar el diagnóstico Debug con una sesión efímera sobre Room en memoria. El login con PBKDF2 se conserva y se verifica con `AccesoYRoomTest`. |
| [#18](https://github.com/lorarsam/Lumina/actions/runs/48314036984) | `diagnostico-lumina`: `Pixel8` y `pixel_xl` obtuvieron `RESULT: PASS`, 10/10 aserciones cada uno. Se mantuvieron las posiciones, los eventos de corte y los plazos de `firmware/eva2.yaml`. | Conservar los informes, seriales y métricas de cada AVD. |
| [#19](https://github.com/lorarsam/Lumina/actions/runs/48325955027) | El APK del rediseño (`d8a59f5`) compiló. En ambos AVD con snapshot, Hertzbench se detuvo antes de abrir Lumina: no encontró ruta por `wlan0` y el emulador devolvió `Network is unreachable`. | Repetir con arranque en frío y las mismas aserciones. [Artefacto #19](https://github.com/lorarsam/Lumina/actions/runs/48325955027/artifacts/16295203506). |
| [#20](https://github.com/lorarsam/Lumina/actions/runs/48328211043) | El mismo commit `d8a59f5` obtuvo `RESULT: PASS` (10/10) en `Pixel8` y `pixel_xl` con arranque en frío. | [Informes y artefacto #20](evidencia/eva2-corrida-20.md), correspondientes a la interfaz publicada. |

En #7, el emulador Android fue **37.3.10.0** y completó el arranque en unos 66,6 s. Los tiempos negativos de inicio en `serial-web.log` están referidos al inicio de la fase medida, no al reloj de pared. Revisar `resultado.txt`, `serial-web.log`, `serial-phone.log`, `worker-web.stderr.log` y `phone-emulator.log` en el [artefacto de #7](https://github.com/lorarsam/Lumina/actions/runs/47915581321/artifacts/16103334042). El fallo del ejemplo no identifica por sí solo un defecto de Hertzbench: también puede deberse al runtime o al entorno del runner.

El [artefacto de #8](https://github.com/lorarsam/Lumina/actions/runs/47919926451/artifacts/16105811049) contiene el informe, el serial del ESP32 y las métricas. La aserción valida el inicio del servidor; esta corrida no prueba una solicitud HTTP desde Android ni el escenario de Lumina.

El [artefacto de #9](https://github.com/lorarsam/Lumina/actions/runs/47921571884/artifacts/16106680883) sí verifica la comunicación en el ejemplo oficial. La diferencia entre #7 y #9 indica que el fallo anterior no se reprodujo en el segundo intento; no se atribuye una causa definitiva.

El [artefacto de #10](https://github.com/lorarsam/Lumina/actions/runs/47923775684/artifacts/16104894930) conserva ambos reinicios del ESP32. Como siguiente prueba controlada, preparar el AVD antes de iniciar el ESP32 y comparar una ejecución con snapshot con el arranque en frío. Conservar las mismas aserciones del ejemplo y registrar ambas condiciones. El registro actual ya sirve para describir el fallo intermitente en un issue; no demuestra que exista una corrección para enviar en un PR.

El [artefacto de #11](https://github.com/lorarsam/Lumina/actions/runs/47942891222/artifacts/16115364466) conserva `preparacion.log` y `phone-emulator.log`: crear la captura y restaurarla son dos comprobaciones distintas. La corrida no permite concluir si el snapshot evita los reinicios del ESP32.

El [artefacto de #12](https://github.com/lorarsam/Lumina/actions/runs/47953553502/artifacts/16120039834) contiene la confirmación de KVM, el guardado y la restauración del snapshot y el resultado del ejemplo. La comparación con los 60,2 s de arranque en frío de #10 corresponde a dos corridas de CI; no demuestra por sí sola que el snapshot elimine el fallo intermitente del ESP32.

Tras quitar la declaración de Foojay, la copia local en Windows compiló el APK y aprobó las cinco pruebas unitarias con `--no-configuration-cache`. El flujo también desactiva esa caché para la compilación de Lumina y lee la versión del JDK desde `gradle/gradle-daemon-jvm.properties`. El [artefacto de #14](https://github.com/lorarsam/Lumina/actions/runs/47956876239/artifacts/16121124910) contiene el registro de la compilación en GitHub y la evidencia del problema de radio del ejemplo: `http listening on 80` en el ESP32 y `no Wi-Fi network` en Android.

El [artefacto de #15](https://github.com/lorarsam/Lumina/actions/runs/47958740009/artifacts/16122739194) documenta el contraste con arranque en frío. Las corridas #12, #14 y #15 son evidencia para reportar un problema intermitente del ejemplo oficial en este entorno. Los síntomas difieren entre corridas y no permiten atribuirlos a una única causa.

**Reporte a los mantenedores:** [Hertzbench #127](https://github.com/Rixmerz/hertzbench/issues/127) registra el entorno, los pasos de reproducción y las corridas con y sin snapshot. El reporte documenta la incidencia del ejemplo oficial según la opción A de la guía EVA2 (pág. 8).

### Primer diagnóstico directo de Lumina

La corrida #16 probó [el commit `b7db79a` de `main`](https://github.com/lorarsam/Lumina/commit/b7db79acefb9d88a55b518a69bd1eac653eea608), anterior a la publicación del rediseño local. Los perfiles de hardware elegidos fueron `pixel_7` y `pixel_xl`; el primer AVD conserva el nombre `Pixel8` del escenario. Ambos usaron la imagen Android API 36 con arranque desde snapshot. En el [artefacto de #16](https://github.com/lorarsam/Lumina/actions/runs/47962349242/artifacts/16124158366), `version.txt` identifica el commit y la modalidad, y cada AVD tiene su propio `resultado.txt` y registros seriales.

| AVD | Primera `lectura guardada` (límite: 55 s) | Confirmación de umbral (límite: 65 s) | Otras observaciones |
|---|---:|---:|---|
| `Pixel8` | 74,583 s | 75,234 s | Se observó la pérdida del enlace y la recuperación a los 105,382 s, dentro del plazo. |
| `pixel_xl` | 113,903 s | 114,618 s | La primera lectura llegó después del movimiento de restauración del enlace a los 98 s. No se registró la secuencia de pérdida y recuperación requerida. |

Los registros de #16 muestran que Android y el ESP32 sí intercambiaron datos, pero por sí solos no identifican qué demoró la primera lectura. El [artefacto de #17](https://github.com/lorarsam/Lumina/actions/runs/48311018812/artifacts/16291517169) permite separar la demora de autenticación de un fallo de ruta en otro AVD. Además, en `pixel_xl` la primera lectura quedó registrada junto a «enlace recuperado»: era el primer contacto, no la recuperación de un enlace ya establecido. Se corrigió ese registro para que la aserción de contingencia exija haber leído al menos una vez antes del corte. Los plazos del escenario se conservan.

### Resultado de integración · corrida #18

El [artefacto de #18](https://github.com/lorarsam/Lumina/actions/runs/48314036984/artifacts/16292700291) contiene ambos `resultado.txt`, los registros seriales, las métricas y `version.txt`. Conviene descargarlo antes de que expire. La corrida usó [el commit `29ce5dd`](https://github.com/lorarsam/Lumina/commit/29ce5dd1c986771df922fadca3158bbe41e53621) y el modo `diagnostico-lumina`, con dos perfiles de AVD distintos sobre la misma imagen Android API 36 y restauración de snapshot.

| AVD | Primera lectura guardada | Umbrales confirmados | Enlace recuperado | Aserciones |
|---|---:|---:|---:|---:|
| `Pixel8` | 7,219 s | 7,864 s | 104,298 s | 10/10 |
| `pixel_xl` | 0,245 s | 1,452 s | 104,779 s | 10/10 |

Los tiempos se miden desde el inicio de cada simulación. Los dos registros confirman lecturas en Room, órdenes de umbral y del actuador, rechazos HTTP 401 y 409, vuelta a modo automático y recuperación tras el corte programado. El login real y la persistencia en disco cuentan con evidencia separada de las pruebas instrumentadas.

## Material para el informe de factibilidad

Usar la plantilla institucional `TI3V42_U4_S9_Plantilla_Informe.docx` para el documento final (hasta 25 páginas, referencias APA 6.ª). Esta bitácora sustenta sobre todo las secciones **Pruebas y validación** e **Impacto de limitaciones y restricciones**.

- **Sensor y actuador:** usar el esquema de `referencia-eva1/diagram.json` y los datos comprobables del README. Distinguir el LED y su resistencia de **220 Ω** como parte de EVA1. No atribuir al servo un modelo ni una posición física medida.
- **Comunicación inalámbrica:** ESP32 con Wi‑Fi simulado; describir el enlace HTTP, la verificación HMAC de los comandos, el contador antirrepetición y el retorno al modo automático. No atribuir cifrado al HTTP actual ni reportar ensayos físicos de antena.
- **Aplicación móvil:** capturar las pantallas de Lumina y usar la matriz anterior para diferenciar persistencia, validación del contrato y pruebas de integración.
- **Factibilidad:** analizar al menos tres entornos de aplicación. Separar viabilidad técnica, costos estimados, restricciones y recomendaciones por entorno; distinguir la alineación con buenas prácticas OT de una certificación que no se ha verificado.
- **Conclusiones:** usar los dos `RESULT: PASS` de #20 para la versión del rediseño e identificar el commit probado. Para la entrega, conservar la evidencia y preparar la demostración.

## Fuentes de verificación

- INACAP. *Guía de desarrollo EVA2: tu app Android controla tu prototipo, probado en Hertzbench* (pp. 1–9).
- Hertzbench v0.4.4. [Prueba de ESP32 y preparación del runtime Xtensa](https://github.com/Rixmerz/hertzbench/blob/v0.4.4/hertzbench/docs/e2e-esp32.md).
- Hertzbench v0.4.4. Escenarios oficiales [Android + ESP32](https://github.com/Rixmerz/hertzbench/blob/v0.4.4/hertzbench/scenarios/examples/android-web-esp32.yaml) y [ESP32 con puente HTTP](https://github.com/Rixmerz/hertzbench/blob/v0.4.4/hertzbench/scenarios/examples/bridge-web-esp32.yaml).
