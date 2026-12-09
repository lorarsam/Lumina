# Evidencia de integración EVA2 · corrida #20

- [Ejecución de GitHub Actions](https://github.com/lorarsam/Lumina/actions/runs/48328211043)
- [Artefacto completo: informes, seriales, métricas y versión](https://github.com/lorarsam/Lumina/actions/runs/48328211043/artifacts/16299595753)
- Commit probado: [`d8a59f5`](https://github.com/lorarsam/Lumina/commit/d8a59f50d46c66281c6e6e982577d348e6ffb3e2).
- Escenario `eva2-lumina`, semilla 11, duración 120 s, modo `diagnostico-lumina`, arranque en frío en dos AVD de Android API 36, uno a la vez.

Los bloques siguientes conservan la sección `Assertions` de los dos `resultado.txt` del artefacto. Los tiempos negativos corresponden a eventos registrados antes del inicio de la medición del escenario.

## Pixel8

```text
Assertions
  PASS  serial nodo contains "http listening on 80" within 30000 ms  (seen at -37160.394 ms)
  PASS  serial phone contains "lectura guardada" within 55000 ms  (seen at 3383.734 ms)
  PASS  serial phone contains "-> 200 ACK;UMBRAL" within 65000 ms  (seen at 4711.743 ms)
  PASS  serial phone contains "-> 200 ACK;ACT:OFF" within 75000 ms  (seen at 4834.371 ms)
  PASS  serial nodo contains "cmd OK ACT:ON" within 75000 ms  (seen at 5189.436 ms)
  PASS  serial nodo contains "servo objetivo 45" within 80000 ms  (seen at 5551.044 ms)
  PASS  serial phone contains "firma invalida -> 401" within 80000 ms  (seen at 5726.652 ms)
  PASS  serial phone contains "repeticion -> 409" within 80000 ms  (seen at 5785.759 ms)
  PASS  serial nodo contains "EV AUTO_SEGURO" within 105000 ms  (seen at 88383.165 ms)
  PASS  serial phone contains "enlace recuperado" within 120000 ms  (seen at 103920.412 ms)

RESULT: PASS
```

## pixel_xl

```text
Assertions
  PASS  serial nodo contains "http listening on 80" within 30000 ms  (seen at -50457.964 ms)
  PASS  serial phone contains "lectura guardada" within 55000 ms  (seen at 2848.844 ms)
  PASS  serial phone contains "-> 200 ACK;UMBRAL" within 65000 ms  (seen at 4376.683 ms)
  PASS  serial phone contains "-> 200 ACK;ACT:OFF" within 75000 ms  (seen at 4640.651 ms)
  PASS  serial nodo contains "cmd OK ACT:ON" within 75000 ms  (seen at 5121.386 ms)
  PASS  serial nodo contains "servo objetivo 45" within 80000 ms  (seen at 5514.800 ms)
  PASS  serial phone contains "firma invalida -> 401" within 80000 ms  (seen at 5722.278 ms)
  PASS  serial phone contains "repeticion -> 409" within 80000 ms  (seen at 5800.187 ms)
  PASS  serial nodo contains "EV AUTO_SEGURO" within 105000 ms  (seen at 88160.426 ms)
  PASS  serial phone contains "enlace recuperado" within 120000 ms  (seen at 103714.361 ms)

RESULT: PASS
```
