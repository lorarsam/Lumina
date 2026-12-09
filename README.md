# Lumina · EVA2

Lumina controla y monitorea una persiana con un solo ESP32 por Wi‑Fi/HTTP local. La app en Kotlin y Jetpack Compose incluye acceso local, un asistente de vinculación, el panel de control, historial de actividad y perfil. Room (SQLite) guarda la cuenta, las lecturas, los eventos y un ajuste de calibración pendiente.

El Nodo A conserva el sensor de luz y el actuador de EVA1; Lumina reemplaza al Nodo B. Se eligió Wi‑Fi + HTTP para usar el enlace directo de la guía con Hertzbench y QEMU, sin depender del broker público del prototipo original. El circuito de Velxio se conserva como referencia; la prueba de entrega se ejecuta completamente en Hertzbench con dos AVD en corridas separadas.

**Autora:** Lorena Rojas.

## Nodo A

| Elemento | Cableado del export de EVA1 | Características verificables |
|---|---|---|
| Módulo LDR | AO → GPIO34, VCC → 3V3, GND → GND2 | Salida analógica; el firmware lee el ADC de 12 bits cada 500 ms (0–4095 cuentas). La app muestra cuentas ADC, no lux calibrados. |
| Servo | PWM → GPIO25, V+ → 3V3, GND → GND | PWM a 50 Hz; la biblioteca se configura con pulsos de 500–2400 µs y el firmware ordena un recorrido de 0–90°. |
| Resistencia del LED | En serie con el LED del circuito original | 220 Ω, según `referencia-eva1/diagram.json`. El indicador pertenece al prototipo EVA1. |

El export identifica componentes genéricos de simulación; no especifica modelo comercial, tolerancia de la resistencia ni parámetros mecánicos del servo.

El control local lee el ADC de 12 bits cada 500 ms. Con la configuración de fábrica abre a 90° con ADC ≥ 40, cierra a 0° con ADC ≤ 10 y conserva la posición dentro de la banda. El modo manual vence a los 5 s; el teléfono manda un latido cada 2 s mientras tiene el control y está en primer plano. El porcentaje se convierte a grados dentro del recorrido 0–90°. Los grados representan el objetivo, no una medición de la posición. Se utiliza un único cliente de control por clave; los dos AVD se prueban en corridas separadas.

`referencia-eva1/` contiene copias fieles de los originales de Velxio. El código de EVA2 está en `firmware/nodo_a/`.

## Prueba rápida en Android Studio

1. Clona este repositorio, abre su carpeta raíz en Android Studio y espera que termine la sincronización de Gradle. Instala el SDK solicitado si el IDE lo pide.
2. Selecciona la configuración **app** y un emulador, y pulsa **Run**. Para compilar sin iniciar el emulador, usa `gradlew.bat :app:assembleDebug` en Windows o `./gradlew :app:assembleDebug` en Linux/macOS.
3. Pulsa **Crear cuenta** e ingresa tus propios datos de prueba. La cuenta es local a ese emulador. Puedes **omitir** la vinculación para revisar la interfaz sin tener un ESP32 disponible. Usa un AVD separado para `connectedDebugAndroidTest`: Gradle puede desinstalar la app al terminar y borrar sus datos locales.

## Vincular el Nodo A

1. **Preparar el nodo.** Para compilar el firmware manualmente, copia `firmware/nodo_a/lumina_local.h.example` a `firmware/nodo_a/lumina_local.h`. Configura la red del entorno y genera una clave aleatoria con `python -c "import secrets; print(secrets.token_hex(32))"`. Configúrala en `LUMINA_HMAC_KEY_HEX` antes de compilar. Para el firmware se verificaron `esp32:esp32@2.0.17` y `ESP32Servo@1.1.2`. Si usas el preparador de Hertzbench, este genera la clave y la configuración local para la prueba.
2. **Ingresar la URL.** Desde **Inicio → + (Añadir persiana) → Vincular dispositivo**, introduce la dirección HTTP **accesible desde Android**. Usa `http://<IP-local-del-ESP32>/` o `http://<IP-local-del-ESP32>:<puerto>/` si el entorno expone otro puerto. Ingresa la URL base, sin `/lectura` ni `/cmd`. Una dirección interna de Velxio web solo sirve si Android puede alcanzarla; para la prueba reproducible usa [Hertzbench](docs/hertzbench-actions.md).
3. **Ingresar la clave.** Copia en **Clave hexadecimal** la misma clave de ese nodo: 64 caracteres de `0–9` y `a–f`, sin prefijo `0x`. Es independiente de la contraseña de tu cuenta. Si dejas el campo vacío al vincular una URL nueva, el enlace queda en modo de solo lectura.
4. Pulsa **Conectar**, concede el permiso de red local si Android 17 lo solicita y espera que aparezca el ADC. Si tienes control disponible, **Probar movimiento** envía una orden al nodo y permite comprobar que acepta la clave. Después pulsa **Continuar**, asigna un nombre y una ubicación opcional y finaliza.

### Vincular una nueva persiana

Lumina controla **un Nodo A a la vez**. Para cambiar de persiana, configura el segundo nodo con **su propia URL y una clave recién generada**. En Lumina, abre `+` o **Mi perfil → Añadir nueva persiana**. Ingresa la URL y la clave del segundo nodo, pulsa **Conectar** y confirma **Reemplazar conexión**. Si cancelas la confirmación, conservas el vínculo anterior. Si confirmas, la nueva conexión pasa a ser la activa y la clave del nodo anterior no se reutiliza. Para volver al primer nodo, vuelve a ingresar su URL y su clave.

Si solo cambias la clave del mismo nodo, usa **Mi perfil → Mis persianas → Cambiar conexión**. Con la URL intacta, dejar la clave vacía conserva la que ya estaba configurada. Las claves de control se guardan cifradas en el dispositivo mediante Android Keystore; la contraseña de la cuenta se verifica localmente con PBKDF2-HMAC-SHA256. Conserva las claves reales y las cabeceras generadas fuera del repositorio.

Si hay un corte, el gráfico conserva sus datos y la app sondea con espera creciente. La app guarda el ajuste de umbrales pendiente y comprueba al reconectar si sigue vigente y puede aplicarlo. A diferencia del reenvío general que propone la guía, si se pierde la confirmación de una orden de movimiento, Lumina vuelve a consultar el estado y pide que se vuelva a dar la orden manualmente: la primera solicitud pudo haber accionado el servo y perderse solo el ACK.

## Contrato HTTP

- **`GET /lectura`** → `LEC;<adc>;<alto>;<ON|OFF>;<checksum>\n`. `ON` indica una apertura mayor que 0. El checksum decimal es la suma de bytes UTF-8 módulo 256 de `<adc>;<alto>;<ON|OFF>`; por ejemplo `LEC;18;40;OFF;30`. Las cabeceras `X-Lumina-` son `Bajo`, `Modo`, `Posicion`, `Angulo`, `Edad-Ms`, `Siguiente` y `Simulado`. `Siguiente=0` indica control remoto no disponible. `GET` no renueva el manual.
- **`POST /cmd`** recibe un formulario con `accion`, `n` (entero decimal sin ceros iniciales) y `sig` (HMAC-SHA256 de `CMD;<accion>;<n>` en UTF-8, codificado en hexadecimal). `200 ACK;<accion>;OK\n` indica que el Nodo A aceptó la orden. `400`: solicitud o rango inválido; `401`: firma inválida; `409`: contador no vigente o latido sin manual; `503`: control o almacenamiento no disponible.
- Acciones: `ACT:ON`, `ACT:OFF`, `ACT:AUTO`, `POS:<0..100>`, `PING`, `UMBRAL:<alto>` y `UMBRAL:<alto>,<bajo>`. Ambos umbrales se validan juntos (`1 ≤ bajo < alto ≤ 4000`) y se guardan en NVS.
- NVS reserva un bloque nuevo de contadores por arranque. Dentro del bloque solo se aceptan valores mayores al último aceptado; la app lee el próximo valor y serializa sus envíos. Un rechazo no aplica la orden ni renueva el latido. Si se borra NVS, aprovisionar una clave nueva antes de habilitar órdenes.
- HTTP plano está pensado para una red de laboratorio. HMAC autentica los comandos, el checksum de lectura solo comprueba integridad accidental. Las lecturas, sus cabeceras y el ACK no son un canal autenticado.

## Hertzbench

**Evidencia EVA2:** el rediseño publicado en `d8a59f5` obtuvo `RESULT: PASS` (10/10) en `Pixel8` y `pixel_xl` en la [corrida #20](https://github.com/lorarsam/Lumina/actions/runs/48328211043). Consulta los [resultados conservados en el repositorio](docs/evidencia/eva2-corrida-20.md), la [bitácora](docs/verificacion-eva2.md) y la [guía para repetir la prueba en GitHub Actions](docs/hertzbench-actions.md). Las pruebas de login y persistencia se verificaron por separado.

Validar el entorno con [el ejemplo oficial `android-web-esp32`](https://github.com/Rixmerz/hertzbench/blob/v0.4.2/hertzbench/scenarios/examples/android-web-esp32.yaml). Se necesitan los AVD, el SDK con `adb`/emulador, Hertzbench y `QEMU_ESP32_LIB` apuntando a la biblioteca Xtensa compatible con los ROM requeridos. Para compilar desde el directorio del sketch, la instalación de Hertzbench también necesita el backend de Velxio y su toolchain. Si se compila por separado, el escenario puede apuntar a una **imagen de flash combinada** `.bin` compatible en lugar de `./nodo_a`.

Con el APK Debug ya compilado, desde la raíz (sustituye los nombres por los de `emulator -list-avds`):

```sh
python firmware/preparar_hertzbench.py --avd Pixel8 --segundo-avd Pixel_8 --adc 25
hertzbench validate firmware/eva2.local.yaml
hertzbench run firmware/eva2.local.yaml --out out/hzb-primero
hertzbench run firmware/eva2.second.local.yaml --out out/hzb-segundo
```

En Windows usa la ruta de `hertzbench-windows-x64.exe`. Si el SDK no está en la ruta, configura `ANDROID_HOME`. Para el AVD API 37, si la ejecución automatizada no ha concedido el permiso de red local, pulsa **Permitir acceso a la red local** o concede el permiso desde el host al AVD de pruebas, después de instalar el APK:

```sh
adb -s <serial-avd> shell pm grant cl.inacap.lumina android.permission.ACCESS_LOCAL_NETWORK
```

El preparador no sobrescribe una cabecera o un escenario local existente. Genera una clave de prueba efímera en la cabecera y en los YAML locales. No publiques esos archivos, la imagen compilada con la clave ni capturas de tráfico sin revisar. `--adc` es opcional: el perfil simulado indica «Simulado» en la app; sin ese argumento se usa `analogRead(34)`. El escenario de radio arranca con una sesión de prueba efímera y una base Room en memoria, disponibles solo en Debug mediante `hzb_test`. El login real con PBKDF2 y la persistencia en disco se verifican por separado en `AccesoYRoomTest`.

| Verificación | Resultado esperado | Dónde |
|---|---|---|
| Herramientas | `/lectura` sirve una trama y el teléfono registra `lectura guardada` | Hertzbench |
| Control | ACK de umbral y abrir/cerrar; `POS:50` ordena 45° | Hertzbench |
| Seguridad | Firma alterada → 401; repetición → 409; posición no cambia | Hertzbench |
| Contingencia | Ante la pérdida de enlace, `EV AUTO_SEGURO` y reconexión al restaurarlo | Hertzbench |
| Cuenta y datos | Contraseña errónea rechazada; lectura y alerta siguen al reabrir SQLite | `:app:connectedDebugAndroidTest` |
| Contrato y control | Casos de checksum/HMAC y límites; histéresis y vencimiento | `:app:testDebugUnitTest`; `c++ -std=c++11 firmware/tests/control_test.cpp -o control_test && ./control_test` |

Guardar el `RESULT: PASS`, los logs seriales y `metrics.json` de cada AVD para la entrega. La medición de desplazamiento físico no forma parte de la prueba emulada.
