#include <WiFi.h>
#include <WebServer.h>
#include <ESP32Servo.h>
#include <Preferences.h>
#include <mbedtls/md.h>
#include "control.h"
#include "protocolo.h"

#if __has_include("lumina_local.h")
#include "lumina_local.h"
#endif
#ifndef LUMINA_WIFI_SSID
#define LUMINA_WIFI_SSID ""
#define LUMINA_WIFI_PASSWORD ""
#define LUMINA_WIFI_CHANNEL 0
#endif
#ifndef LUMINA_HMAC_KEY_HEX
#define LUMINA_HMAC_KEY_HEX ""
#endif

WebServer server(80);
Servo servo;
Preferences store;
Control control;
SemaphoreHandle_t controlLock;
bool commandsReady = false;
uint8_t key[32];
// A whole block is committed before use. No flash writes for polling or heartbeats.
constexpr uint64_t COUNTER_BLOCK = 1000000000ULL;
constexpr uint64_t MAX_COUNTER = INT64_MAX;
uint64_t lastCounter = 0;
uint64_t counterLimit = 0;

static void lockControl() { xSemaphoreTake(controlLock, portMAX_DELAY); }
static void unlockControl() { xSemaphoreGive(controlLock); }

static bool reserveCounters() {
  const uint64_t reserved = store.getULong64("reserved", 0);
  if ((store.isKey("reserved") && reserved == 0) || reserved > MAX_COUNTER - COUNTER_BLOCK) return false;
  const uint64_t limit = reserved + COUNTER_BLOCK;
  if (store.putULong64("reserved", limit) != sizeof(limit)) return false;
  lastCounter = reserved;
  counterLimit = limit;
  return true;
}

static void controlTask(void *) {
  int writtenAngle = -1;
  uint32_t sampledAt = millis() - Control::SAMPLE_MS;
  for (;;) {
    const uint32_t now = millis();
    const bool due = now - sampledAt >= Control::SAMPLE_MS;
    int adc = -1;
    if (due) {
      sampledAt = now;
#ifdef LUMINA_HZB_SIM_ADC
      static_assert(LUMINA_HZB_SIM_ADC >= 0 && LUMINA_HZB_SIM_ADC <= 4095, "ADC fuera de rango");
      adc = LUMINA_HZB_SIM_ADC;
#else
      adc = analogRead(Control::LDR_PIN);
#endif
    }
    lockControl();
    if (due) control.sample(adc, now);
    const bool expired = control.expire(millis());
    const int angle = control.angle();
    unlockControl();
    if (angle != writtenAngle) {
      servo.write(angle);
      writtenAngle = angle;
      Serial.printf("servo objetivo %d\n", angle);
    }
    if (expired) Serial.println("EV AUTO_SEGURO");
    vTaskDelay(pdMS_TO_TICKS(20));
  }
}

static void respond(int code, const String &payload) {
  server.sendHeader("Cache-Control", "no-store");
  server.send(code, "text/plain; charset=utf-8", payload);
}

static void lectura() {
  lockControl();
  const Control state = control;
  unlockControl();
  if (state.adc < 0) { respond(503, "sin muestra\n"); return; }
  char data[40];
  snprintf(data, sizeof(data), "%d;%d;%s", state.adc, state.high, state.position ? "ON" : "OFF");
  char next[24];
  snprintf(next, sizeof(next), "%llu", static_cast<unsigned long long>(commandsReady ? lastCounter + 1 : 0));
  server.sendHeader("X-Lumina-Bajo", String(state.low));
  server.sendHeader("X-Lumina-Modo", state.automatic ? "AUTO" : "MANUAL");
  server.sendHeader("X-Lumina-Posicion", String(state.position));
  server.sendHeader("X-Lumina-Angulo", String(state.angle()));
  server.sendHeader("X-Lumina-Edad-Ms", String(millis() - state.lastSample));
  server.sendHeader("X-Lumina-Siguiente", next);
#ifdef LUMINA_HZB_SIM_ADC
  server.sendHeader("X-Lumina-Simulado", "1");
#else
  server.sendHeader("X-Lumina-Simulado", "0");
#endif
  respond(200, String("LEC;") + data + ";" + static_cast<unsigned>(checksum(data, strlen(data))) + "\n");
}

static bool signedCommand(const String &action, const String &counter, const String &signature) {
  const String message = String("CMD;") + action + ";" + counter;
  uint8_t received[32], expected[32];
  if (!decodeHex(signature.c_str(), signature.length(), received, sizeof(received))) return false;
  const auto *info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
  if (!info || mbedtls_md_hmac(info, key, sizeof(key), reinterpret_cast<const uint8_t *>(message.c_str()),
                                message.length(), expected) != 0) return false;
  volatile uint8_t difference = 0;
  for (size_t i = 0; i < sizeof(expected); ++i) difference |= received[i] ^ expected[i];
  return difference == 0;
}

static bool thresholds(const String &action, int &high, int &low) {
  const int separator = action.indexOf(',');
  uint64_t number;
  if (!decimal(action.substring(7, separator < 0 ? action.length() : separator).c_str(), 4000, number)) return false;
  high = static_cast<int>(number);
  if (separator >= 0) {
    if (!decimal(action.substring(separator + 1).c_str(), 4000, number)) return false;
    low = static_cast<int>(number);
  }
  return Control::validThresholds(high, low);
}

static void cmd() {
  if (!commandsReady) { respond(503, "control remoto no configurado\n"); return; }
  const String action = server.arg("accion");
  const String counter = server.arg("n");
  const String signature = server.arg("sig");
  uint64_t n;
  if (server.args() != 3 || !action.length() || action.length() > 32 || counter.length() > 19 ||
      !decimal(counter.c_str(), MAX_COUNTER, n) || n == 0) {
    respond(400, "solicitud invalida\n"); return;
  }
  for (size_t i = 0; i < action.length(); ++i) {
    const char c = action[i];
    if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == ':' || c == ',')) {
      respond(400, "accion invalida\n"); return;
    }
  }
  if (!signedCommand(action, counter, signature)) {
    Serial.println("seguridad RECHAZADO firma");
    respond(401, "firma invalida\n"); return;
  }
  if (n <= lastCounter || n > counterLimit) {
    Serial.println("seguridad RECHAZADO repeticion");
    respond(409, "contador no vigente\n"); return;
  }

  int code = 200;
  bool expired = false;
  lockControl();
  const uint32_t now = millis();
  expired = control.expire(now);
  uint64_t position = 0;
  if (action == "ACT:AUTO") control.autoMode();
  else if (action == "ACT:ON" || action == "ACT:OFF") control.manual(action == "ACT:ON" ? 100 : 0, now);
  else if (action.startsWith("POS:") && decimal(action.substring(4).c_str(), 100, position))
    control.manual(static_cast<int>(position), now);
  else if (action == "PING") {
    if (control.automatic) code = 409;
    else control.lastHeartbeat = now;
  } else if (action.startsWith("UMBRAL:")) {
    int h = control.high, l = control.low;
    if (!thresholds(action, h, l)) code = 400;
    else if (h != control.high || l != control.low) {
      const uint32_t packed = (static_cast<uint32_t>(h) << 16) | static_cast<uint32_t>(l);
      if (store.putUInt("thresholds", packed) != sizeof(packed)) code = 503;
      else {
        control.high = h;
        control.low = l;
        if (control.automatic) control.evaluate();
      }
    }
  } else code = 400;
  if (code == 200) lastCounter = n;
  unlockControl();
  if (expired) Serial.println("EV AUTO_SEGURO");
  if (code == 200) {
    if (lastCounter == counterLimit) commandsReady = reserveCounters();
    if (action != "PING") Serial.printf("cmd OK %s\n", action.c_str());
    respond(200, String("ACK;") + action + ";OK\n");
  } else respond(code, code == 409 ? "sin manual vigente\n" : code == 503 ? "no se pudo guardar\n" : "accion o rango invalido\n");
}

void setup() {
  Serial.begin(115200);
  pinMode(Control::LDR_PIN, INPUT);
  analogReadResolution(12);
  servo.setPeriodHertz(50);
  servo.attach(Control::SERVO_PIN, 500, 2400);
  servo.write(Control::OPEN_DEG);

  if (store.begin("lumina", false)) {
    const uint32_t raw = store.getUInt("thresholds", 0);
    const int h = raw >> 16, l = raw & 0xffff;
    if (Control::validThresholds(h, l)) { control.high = h; control.low = l; }
    constexpr char keyText[] = LUMINA_HMAC_KEY_HEX;
    commandsReady = decodeHex(keyText, sizeof(keyText) - 1, key, sizeof(key)) && reserveCounters();
  }
  controlLock = xSemaphoreCreateMutex();
  if (!controlLock || xTaskCreate(controlTask, "lumina-auto", 4096, nullptr, 2, nullptr) != pdPASS) {
    Serial.println("error al iniciar control local");
    return;
  }

#ifdef LUMINA_HZB_SIM_ADC
  Serial.println("ADC simulado (Hertzbench)");
#endif
  if (!commandsReady) Serial.println("control remoto no configurado; AUTO disponible");
  server.on("/lectura", HTTP_GET, lectura);
  server.on("/cmd", HTTP_POST, cmd);
  server.onNotFound([] {
    if (server.uri() == "/cmd" || server.uri() == "/lectura") respond(405, "metodo no permitido\n");
    else respond(404, "ruta desconocida\n");
  });
  if (strlen(LUMINA_WIFI_SSID)) {
    WiFi.persistent(false);
    WiFi.mode(WIFI_STA);
    WiFi.begin(LUMINA_WIFI_SSID, LUMINA_WIFI_PASSWORD, LUMINA_WIFI_CHANNEL);
  }
}

void loop() {
  static bool listening = false;
  static uint32_t retryAt = millis();
  if (WiFi.status() == WL_CONNECTED) {
    if (!listening) {
      server.begin();
      listening = true;
      Serial.println("http listening on 80");
    }
    server.handleClient();
  } else if (strlen(LUMINA_WIFI_SSID)) {
    if (listening) { server.stop(); listening = false; }
    if (millis() - retryAt >= 5000) {
      retryAt = millis();
      WiFi.reconnect();
    }
  }
  delay(5);
}
