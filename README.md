# Lumina · EVA2

Lumina controla y monitorea una persiana con un solo ESP32 por Wi‑Fi/HTTP local. La app en Kotlin y Jetpack Compose incluye acceso local, un asistente de vinculación, el panel de control, historial de actividad y perfil. Room (SQLite) guarda la cuenta, las lecturas, los eventos y un ajuste de calibración pendiente.

El Nodo A conserva el sensor de luz y el actuador de EVA1; Lumina reemplaza al Nodo B. Se eligió Wi‑Fi + HTTP para usar el enlace directo de la guía con Hertzbench y QEMU, sin depender del broker público del prototipo original. El trabajo local, las pruebas de la app y las capturas se concentran en **Pixel_8**. La evidencia de integración de EVA2 con Hertzbench se registró por separado en GitHub Actions.

**Autora:** Lorena Rojas.

## Nodo A

| Elemento | Cableado del export de EVA1 | Características verificables |
|---|---|---|
| Módulo LDR | AO → GPIO34, VCC → 3V3, GND → GND2 | Salida analógica; el firmware lee el ADC de 12 bits cada 500 ms (0–4095 cuentas). La app muestra cuentas ADC, no lux calibrados. |
| Servo | PWM → GPIO25, V+ → 3V3, GND → GND | PWM a 50 Hz; la biblioteca se configura con pulsos de 500–2400 µs y el firmware ordena un recorrido de 0–90°. |
| Resistencia del LED | En serie con el LED del circuito original | 220 Ω, según `referencia-eva1/diagram.json`. El indicador pertenece al prototipo EVA1. |

El export identifica componentes genéricos de simulación; no especifica modelo comercial, tolerancia de la resistencia ni parámetros mecánicos del servo.

El control local lee el ADC de 12 bits cada 500 ms. Con la configuración de fábrica abre a 90° con ADC ≥ 40, cierra a 0° con ADC ≤ 10 y conserva la posición dentro de la banda. El modo manual vence a los 5 s; el teléfono manda un latido cada 2 s mientras tiene el control y está en primer plano. El porcentaje se convierte a grados dentro del recorrido 0–90°. Los grados representan el objetivo, no una medición de la posición. Se utiliza un único cliente de control por clave.

`referencia-eva1/` contiene copias fieles de los originales de Velxio. El código de EVA2 está en `firmware/nodo_a/`.

## Usar y probar Lumina en Pixel_8

1. Clona este repositorio, abre su carpeta raíz en Android Studio y espera que termine la sincronización de Gradle. Instala el SDK solicitado si el IDE lo pide.
2. En **Device Manager**, inicia el AVD **Pixel_8** (o créalo con ese nombre y una imagen de Android 17 si aún no existe). Usa `adb devices` para ver su serial. Desde la raíz del proyecto, ejecuta en PowerShell (reemplaza `emulator-5554` por el serial que corresponda):

   ```powershell
   .\scripts\pixel8.ps1 -Serial emulator-5554           # Compila, actualiza y abre Lumina
   .\scripts\pixel8.ps1 -Serial emulator-5554 -Pruebas  # Incluye pruebas unitarias e instrumentadas
   ```

   Si todas las dependencias ya están descargadas, puedes añadir `-Offline`. El script comprueba que el serial sea de `Pixel_8`, actualiza con `adb install -r` y ejecuta las pruebas de Android sin la limpieza de Gradle. Las pruebas de Room usan bases temporales en la caché, separadas de `lumina.db`.
3. Si es la primera instalación, pulsa **Crear cuenta** e ingresa tus propios datos de prueba. Si ya hay una cuenta y Lumina solicita acceso, pulsa **Iniciar sesión**. Puedes **omitir** la vinculación para revisar la interfaz sin un ESP32 disponible.

**Conservar los datos de Pixel_8.** Usa el mismo AVD, identificador de app y firma Debug al actualizar. Room guarda en `lumina.db` la cuenta, las lecturas, el historial y la calibración pendiente; la URL activa se guarda en las preferencias de Lumina, y la clave hexadecimal y la sesión recordada están cifradas con Android Keystore. No borres los datos de la app, no la desinstales ni uses **Wipe Data** o `:app:connectedDebugAndroidTest` en ese AVD: se pueden perder la cuenta, la sesión y el vínculo. Si una instalación rechaza la firma del APK, recupera la firma Debug con la que se instaló antes de continuar.

Al iniciar sesión, Lumina mantiene el acceso incluso si cierras la app o reinicias `Pixel_8`. Para salir, usa **Mi perfil → Cerrar sesión**. Al actualizar, una sesión anterior que siga vigente se conserva automáticamente. Si ya había vencido, inicia sesión una vez con tu cuenta existente; la URL y la clave se recuperan del vínculo guardado.

## Vincular el Nodo A

1. **Preparar el nodo.** Para compilar el firmware manualmente, copia `firmware/nodo_a/lumina_local.h.example` a `firmware/nodo_a/lumina_local.h`. Configura la red del entorno y genera una clave aleatoria con `python -c "import secrets; print(secrets.token_hex(32))"`. Configúrala en `LUMINA_HMAC_KEY_HEX` antes de compilar. Para el firmware se verificaron `esp32:esp32@2.0.17` y `ESP32Servo@1.1.2`. Si usas el preparador de Hertzbench, este genera la clave y la configuración local para la prueba.
2. **Ingresar la URL.** Desde **Inicio → + (Añadir persiana) → Vincular dispositivo**, introduce la dirección HTTP **accesible desde Android**. Usa `http://<IP-local-del-ESP32>/` o `http://<IP-local-del-ESP32>:<puerto>/` si el entorno expone otro puerto. Ingresa la URL base, sin `/lectura` ni `/cmd`. Una dirección interna de Velxio web solo sirve si Android puede alcanzarla; para la prueba reproducible usa [Hertzbench](#hertzbench).
3. **Ingresar la clave.** Copia en **Clave hexadecimal** la misma clave de ese nodo: 64 caracteres de `0–9` y `a–f`, sin prefijo `0x`. Es independiente de la contraseña de tu cuenta. Si dejas el campo vacío al vincular una URL nueva, el enlace queda en modo de solo lectura.
4. Pulsa **Conectar**, concede el permiso de red local si Android 17 lo solicita y espera que aparezca el ADC. Si tienes control disponible, **Probar movimiento** envía una orden al nodo y permite comprobar que acepta la clave. Después pulsa **Continuar**, asigna un nombre y una ubicación opcional y finaliza.

### Vincular una nueva persiana

Lumina controla **un Nodo A a la vez**. Para cambiar de persiana, configura el segundo nodo con **su propia URL y una clave recién generada**. En Lumina, abre `+` o **Mi perfil → Añadir nueva persiana**. Ingresa la URL y la clave del segundo nodo, pulsa **Conectar** y confirma **Reemplazar conexión**. Si cancelas la confirmación, conservas el vínculo anterior. Si confirmas, la nueva conexión pasa a ser la activa y la clave del nodo anterior no se reutiliza. Para volver al primer nodo, vuelve a ingresar su URL y su clave.

Si solo cambias la clave del mismo nodo, usa **Mi perfil → Mis persianas → Cambiar conexión**. Con la URL intacta, dejar la clave vacía conserva la que ya estaba configurada. Las claves de control se guardan cifradas en el dispositivo mediante Android Keystore; la contraseña de la cuenta se verifica localmente con PBKDF2-HMAC-SHA256. Conserva las claves reales y las cabeceras generadas fuera del repositorio.

Si hay un corte, el gráfico conserva sus datos y la app sondea con espera creciente. La app guarda el ajuste de umbrales pendiente y comprueba al reconectar si sigue vigente y puede aplicarlo. A diferencia del reenvío general que propone la guía, si se pierde la confirmación de una orden de movimiento, Lumina vuelve a consultar el estado y pide que se vuelva a dar la orden manualmente: la primera solicitud pudo haber accionado el servo y perderse solo el ACK.

Al alternar entre **Automático** y **Manual**, el interruptor y el dial reaccionan de inmediato e indican que el cambio está por confirmarse. Si ajustas el dial mientras se confirma el paso a manual, Lumina conserva el último ajuste y lo envía al confirmar ese modo. Ante un rechazo o corte, el panel vuelve al último estado confirmado.

## Contrato HTTP

- **`GET /lectura`** → `LEC;<adc>;<alto>;<ON|OFF>;<checksum>\n`. `ON` indica una apertura mayor que 0. El checksum decimal es la suma de bytes UTF-8 módulo 256 de `<adc>;<alto>;<ON|OFF>`; por ejemplo `LEC;18;40;OFF;30`. Las cabeceras `X-Lumina-` son `Bajo`, `Modo`, `Posicion`, `Angulo`, `Edad-Ms`, `Siguiente` y `Simulado`. `Siguiente=0` indica control remoto no disponible. `GET` no renueva el manual.
- **`POST /cmd`** recibe un formulario con `accion`, `n` (entero decimal sin ceros iniciales) y `sig` (HMAC-SHA256 de `CMD;<accion>;<n>` en UTF-8, codificado en hexadecimal). `200 ACK;<accion>;OK\n` indica que el Nodo A aceptó la orden. `400`: solicitud o rango inválido; `401`: firma inválida; `409`: contador no vigente o latido sin manual; `503`: control o almacenamiento no disponible.
- Acciones: `ACT:ON`, `ACT:OFF`, `ACT:AUTO`, `POS:<0..100>`, `PING`, `UMBRAL:<alto>` y `UMBRAL:<alto>,<bajo>`. Ambos umbrales se validan juntos (`1 ≤ bajo < alto ≤ 4000`) y se guardan en NVS.
- NVS reserva un bloque nuevo de contadores por arranque. Dentro del bloque solo se aceptan valores mayores al último aceptado; la app lee el próximo valor y serializa sus envíos. Un rechazo no aplica la orden ni renueva el latido. Si se borra NVS, aprovisionar una clave nueva antes de habilitar órdenes.
- HTTP plano está pensado para una red de laboratorio. HMAC autentica los comandos, el checksum de lectura solo comprueba integridad accidental. Las lecturas, sus cabeceras y el ACK no son un canal autenticado.

## Hertzbench

**Evidencia EVA2:** el rediseño publicado en `d8a59f5` obtuvo `RESULT: PASS` (10/10) en `Pixel8` y `pixel_xl` en la [corrida #20](https://github.com/lorarsam/Lumina/actions/runs/48328211043). Consulta los [resultados conservados en el repositorio](https://github.com/lorarsam/Lumina/blob/main/docs/evidencia/eva2-corrida-20.md), la [bitácora](docs/verificacion-eva2.md) y la [guía para repetir la prueba en GitHub Actions](https://github.com/lorarsam/Lumina/blob/main/docs/hertzbench-actions.md). No necesitas duplicar la configuración local de `Pixel_8` para trabajar en Lumina. Usa GitHub Actions para repetir la integración de Hertzbench sin tocar el emulador con tu cuenta.

El preparador de Hertzbench no sobrescribe una cabecera o un escenario local existente. Genera una clave de prueba efímera en la cabecera y en los YAML locales. No publiques esos archivos, la imagen compilada con la clave ni capturas de tráfico sin revisar. El escenario de radio arranca con una sesión efímera y una base Room en memoria, disponibles solo en Debug mediante `hzb_test`. El login real con PBKDF2 y la persistencia en disco se verifican con las pruebas de `Pixel_8`.

| Verificación | Resultado esperado | Dónde |
|---|---|---|
| Herramientas | `/lectura` sirve una trama y el teléfono registra `lectura guardada` | Hertzbench |
| Control | ACK de umbral y abrir/cerrar; `POS:50` ordena 45° | Hertzbench |
| Seguridad | Firma alterada → 401; repetición → 409; posición no cambia | Hertzbench |
| Contingencia | Ante la pérdida de enlace, `EV AUTO_SEGURO` y reconexión al restaurarlo | Hertzbench |
| Cuenta y datos | Contraseña errónea rechazada; cuenta, lecturas e historial persisten al actualizar | `Pixel_8` · `scripts/pixel8.ps1 -Pruebas` y revisión de la sesión tras reabrir la app |
| Contrato y control | Casos de checksum/HMAC y límites; histéresis y vencimiento | `:app:testDebugUnitTest`; `c++ -std=c++11 firmware/tests/control_test.cpp -o control_test && ./control_test` |

Guardar el `RESULT: PASS`, los logs seriales y `metrics.json` de cada AVD para la entrega. La medición de desplazamiento físico no forma parte de la prueba emulada.
