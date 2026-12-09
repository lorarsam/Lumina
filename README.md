# Lumina · EVA2

Lumina controla y monitorea una persiana con un solo ESP32 por Wi‑Fi/HTTP local. Kotlin y Jetpack Compose implementan el acceso, Inicio, Calibración y Alertas. Room (SQLite) guarda la cuenta local, las lecturas, las alertas y un ajuste de calibración pendiente.

**Autora:** Lorena Rojas.

## Nodo A

| Elemento | Cableado del export de EVA1 |
|---|---|
| LDR | AO → GPIO34, VCC → 3V3, GND → GND2 |
| Servo | PWM → GPIO25, V+ → 3V3, GND → GND |

El control local lee el ADC de 12 bits cada 500 ms. Con la configuración de fábrica abre a 90° con ADC ≥ 40, cierra a 0° con ADC ≤ 10 y conserva la posición dentro de la banda. El modo manual vence a los 5 s; el teléfono manda un latido cada 2 s mientras tiene el control y está en primer plano. El porcentaje se convierte a grados dentro del recorrido 0–90°. Los grados representan el objetivo, no una medición de la posición. Se utiliza un único cliente de control por clave; los dos AVD se prueban en corridas separadas.

`referencia-eva1/` contiene copias fieles de los originales de Velxio. El código de EVA2 está en `firmware/nodo_a/`.

## Configuración

1. **Firmware:** copiar `firmware/nodo_a/lumina_local.h.example` a `firmware/nodo_a/lumina_local.h`. Configurar la red y una clave aleatoria de 32 bytes en hexadecimal. Puedes generarla localmente con `python -c "import secrets; print(secrets.token_hex(32))"`. La cabecera local está ignorada por Git. Para compilar el sketch se verificó `esp32:esp32@2.0.17` con `ESP32Servo@1.1.2`.
2. **Android:** compilar con `gradlew.bat :app:assembleDebug` (en Linux/macOS, `./gradlew`). En el primer inicio, crear una cuenta local. Abrir **Cuenta → Conexión del Nodo A**, ingresar la URL HTTP con IP local del ESP32 y la misma clave. Solo las URLs IPv4 locales se admiten. En Android 17, conceder el permiso de red local cuando la app lo solicite.
3. La contraseña de la cuenta se verifica mediante PBKDF2-HMAC-SHA256 con sal aleatoria. La clave de control se guarda cifrada con Android Keystore. El login no se envía al ESP32. La app puede leer sin clave, pero para ordenar cambios necesita la clave y un contador disponible.

Si hay un corte, el gráfico conserva sus datos y la app sondea con espera creciente. Un cambio de umbrales pendiente se descarga de la cola solo si se confirma, vence o entra en conflicto con la configuración vigente. Si no se confirma una orden de movimiento, la app vuelve a leer el estado; no repite el movimiento automáticamente.

## Contrato HTTP

- **`GET /lectura`** → `LEC;<adc>;<alto>;<ON|OFF>;<checksum>\n`. `ON` indica una apertura mayor que 0. El checksum decimal es la suma de bytes UTF-8 módulo 256 de `<adc>;<alto>;<ON|OFF>`; por ejemplo `LEC;18;40;OFF;30`. Las cabeceras `X-Lumina-` son `Bajo`, `Modo`, `Posicion`, `Angulo`, `Edad-Ms`, `Siguiente` y `Simulado`. `Siguiente=0` indica control remoto no disponible. `GET` no renueva el manual.
- **`POST /cmd`** recibe un formulario con `accion`, `n` (entero decimal sin ceros iniciales) y `sig` (HMAC-SHA256 de `CMD;<accion>;<n>` en UTF-8, codificado en hexadecimal). `200 ACK;<accion>;OK\n` indica que el Nodo A aceptó la orden. `400`: solicitud o rango inválido; `401`: firma inválida; `409`: contador no vigente o latido sin manual; `503`: control o almacenamiento no disponible.
- Acciones: `ACT:ON`, `ACT:OFF`, `ACT:AUTO`, `POS:<0..100>`, `PING`, `UMBRAL:<alto>` y `UMBRAL:<alto>,<bajo>`. Ambos umbrales se validan juntos (`1 ≤ bajo < alto ≤ 4000`) y se guardan en NVS.
- NVS reserva un bloque nuevo de contadores por arranque. Dentro del bloque solo se aceptan valores mayores al último aceptado; la app lee el próximo valor y serializa sus envíos. Un rechazo no aplica la orden ni renueva el latido. Si se borra NVS, aprovisionar una clave nueva antes de habilitar órdenes.
- HTTP plano está pensado para una red de laboratorio. HMAC autentica los comandos, el checksum de lectura solo comprueba integridad accidental. Las lecturas, sus cabeceras y el ACK no son un canal autenticado.

## Hertzbench

**Evidencia EVA2:** el escenario de Lumina obtuvo `RESULT: PASS` (10/10) en `Pixel8` y `pixel_xl` en la [corrida #18](https://github.com/lorarsam/Lumina/actions/runs/48314036984), sobre el commit `29ce5dd`. Consulta la [bitácora de verificación](docs/verificacion-eva2.md#resultado-de-integración--corrida-18) y el [flujo de GitHub Actions](docs/hertzbench-actions.md) para reproducir las pruebas.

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
