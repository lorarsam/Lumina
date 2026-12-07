# Hertzbench en GitHub Actions

En **Actions → EVA2 - Hertzbench → Run workflow**, selecciona `main` y el alcance:

- **`ejemplo-oficial`** comprueba KVM, prepara QEMU Xtensa y ejecuta el escenario oficial Android + ESP32.
- **`ejemplo-y-lumina`** ejecuta primero el mismo ejemplo. Solo si pasa, arranca Lumina dos veces, con AVD de perfiles distintos y una ejecución por vez.

Puedes dejar vacía **`url_nodo`** para usar la URL del escenario. **`adc_demo`** también es opcional: vacío conserva la entrada analógica; un valor de 0 a 4095 activa el modo de lectura simulada identificado por el firmware y la app. Cada corrida de Lumina crea su propia clave de prueba en una carpeta temporal.

En **Summary → Artifacts**, descarga `evidencia-eva2-…`. Revisa `resultado.txt` en cada carpeta y conserva los dos `RESULT: PASS` de Lumina junto a sus logs. Si una prueba falla, el artefacto de una corrida iniciada conserva el diagnóstico. La evidencia excluye escenarios locales, firmware compilado y capturas de red.
