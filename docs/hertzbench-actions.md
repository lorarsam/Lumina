# Hertzbench en GitHub Actions

En **Actions → EVA2 - Hertzbench → Run workflow**, selecciona `main` y el alcance:

- **`diagnostico-esp32`** ejecuta `bridge-web-esp32.yaml`, que reutiliza el firmware del ejemplo Android + ESP32 y comprueba el arranque del servidor sin levantar un AVD.
- **`diagnostico-lumina`** prueba el escenario de Lumina en dos AVD, uno a la vez, sin ejecutar el ejemplo oficial. Usa las mismas aserciones y los mismos registros de evidencia de Lumina que el flujo de evaluación.
- **`ejemplo-oficial`** comprueba KVM, prepara QEMU Xtensa y ejecuta el escenario oficial Android + ESP32.
- **`ejemplo-y-lumina`** compila primero el APK de Lumina usando el JDK indicado por `gradle/gradle-daemon-jvm.properties`. Después ejecuta el ejemplo oficial. Solo si el ejemplo pasa, arranca Lumina dos veces, con AVD de perfiles distintos y una ejecución por vez.

La opción **`preparar_snapshot`** está activada por defecto. En los escenarios con Android, Hertzbench arranca el AVD y guarda su estado antes de iniciar la simulación. La copia temporal del ejemplo conserva las aserciones del original; solo cambia el modo de arranque y resuelve las rutas del firmware y APK. Para repetir la prueba con arranque en frío, desmarca esa opción. Compara `preparacion.log`, `phone-emulator.log` y `serial-web.log` en el artefacto.

Puedes dejar vacía **`url_nodo`** para usar la URL del escenario. **`adc_demo`** también es opcional: vacío conserva la entrada analógica; un valor de 0 a 4095 activa el modo de lectura simulada identificado por el firmware y la app. Cada corrida de Lumina crea su propia clave de prueba en una carpeta temporal.

En **Summary → Artifacts**, descarga `evidencia-eva2-…`. `version.txt` registra el commit, la modalidad, el uso de snapshot y las revisiones de Hertzbench y QEMU. Revisa `resultado.txt` en cada carpeta y conserva los dos `RESULT: PASS` de Lumina junto a sus logs. Si una prueba falla, el artefacto conserva el diagnóstico. La evidencia excluye escenarios locales, firmware compilado y capturas de red.

Consulta la [bitácora de verificación](verificacion-eva2.md) para el informe.
