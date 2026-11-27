#include <WiFi.h>
#include <PubSubClient.h>
#include <ESP32Servo.h>

// ============================ CONFIG ============================
constexpr char     WIFI_SSID[]  = "Velxio-GUEST";        // Velxio reescribe la red; en hardware real usa secrets.h
constexpr char     WIFI_PASS[]  = "";                 // nunca subir credenciales reales al repositorio
constexpr char     MQTT_HOST[]  = "broker.hivemq.com";
constexpr uint16_t MQTT_PORT    = 1883;
constexpr char     GRUPO[]      = "lrsm-iot4-29a26";        // mismo valor en ambas placas
constexpr char     ROL[]        = "A";

constexpr uint8_t  PIN_LDR      = 34;                 // ADC1_CH6, solo entrada
constexpr uint8_t  PIN_SERVO    = 25;                 // PWM
constexpr uint16_t UMBRAL_MIN   = 1;
constexpr uint16_t UMBRAL_MAX   = 4000;
constexpr uint16_t UMBRAL_ALTO  = 40;               // abre
constexpr uint16_t UMBRAL_BAJO  = 10;               // cierra (histeresis)
constexpr uint8_t  ANG_ABRIR    = 90;
constexpr uint8_t  ANG_CERRAR   = 0;
constexpr uint8_t  ANG_SEGURO   = 90;                 // persiana abierta = estado menos riesgoso
constexpr uint32_t PERIODO_LEC  = 500;                // ms entre lecturas del LDR
constexpr uint32_t PERIODO_ENV  = 1000;               // ms entre envios de dato
constexpr uint32_t LIMITE_ENL   = 5000;               // ms sin latido -> volver a AUTO
constexpr size_t   TAM_TRAMA    = 48;                 // largo maximo de trama (incluye '\0')
constexpr size_t   TAM_LINEA    = 24;

// ============================ ESTADO ============================
WiFiClient   net;
PubSubClient mqtt(net);
Servo        servo;

char topicDato[TAM_TRAMA];
char topicCmd[TAM_TRAMA];
char topicAck[TAM_TRAMA];
char clientId[TAM_LINEA];

bool     modoAuto        = true;
bool     persianaAbierta = true;
uint16_t umbralAlto      = UMBRAL_ALTO;
uint16_t umbralBajo      = UMBRAL_BAJO;
int      ultimaLuz       = 0;
uint32_t tLectura        = 0;
uint32_t tEnvio          = 0;
uint32_t tUltimoLatido   = 0;
bool     avisoSeguro     = false;

// ========================== PROTOCOLO ==========================
uint8_t checksum(const char *ini, const char *fin) {
  uint8_t cs = 0;
  for (const char *p = ini; p < fin; ++p) cs ^= (uint8_t)(*p);
  return cs;
}

void construir(char *dst, size_t tam, char inicio, const char *cuerpo) {
  int n = snprintf(dst, tam, "%c%s*", inicio, cuerpo);
  if (n < 0 || (size_t)n + 3 > tam) { dst[0] = '\0'; return; }
  uint8_t cs = checksum(dst + 1, dst + n - 1);
  snprintf(dst + n, tam - n, "%02X", (unsigned)cs);
}

bool validar(const char *msg, char inicioEsperado, char *cuerpo, size_t tamCuerpo) {
  size_t len = strlen(msg);
  if (len < 4 || len >= TAM_TRAMA) return false;
  if (msg[0] != inicioEsperado) return false;
  const char *ast = strchr(msg, '*');
  if (ast == nullptr) return false;
  size_t pos = (size_t)(ast - msg);
  if (pos + 3 != len) return false;
  char hex[3] = { ast[1], ast[2], '\0' };
  unsigned int recibido = 0;
  if (sscanf(hex, "%2X", &recibido) != 1) return false;
  if (recibido != checksum(msg + 1, ast)) return false;
  size_t n = pos - 1;
  if (n >= tamCuerpo) return false;
  memcpy(cuerpo, msg + 1, n);
  cuerpo[n] = '\0';
  return true;
}

void responder(const char *estado, const char *detalle) {
  char cuerpo[TAM_TRAMA];
  char trama[TAM_TRAMA];
  if (detalle != nullptr && detalle[0] != '\0') snprintf(cuerpo, sizeof(cuerpo), "%s,%s", estado, detalle);
  else snprintf(cuerpo, sizeof(cuerpo), "%s", estado);
  construir(trama, sizeof(trama), '$', cuerpo);
  if (trama[0] != '\0' && mqtt.connected()) mqtt.publish(topicAck, trama);
}

// ========================== ACTUADOR ===========================
void aplicarPersiana(bool abrir, bool forzar) {
  if (!forzar && abrir == persianaAbierta) return;
  persianaAbierta = abrir;
  servo.write(abrir ? ANG_ABRIR : ANG_CERRAR);
}

void evaluarAuto(int luz) {
  if (luz < 0) { servo.write(ANG_SEGURO); persianaAbierta = true; return; }
  if (luz >= (int)umbralAlto)       aplicarPersiana(true, false);
  else if (luz <= (int)umbralBajo)  aplicarPersiana(false, false);
}

void publicarDato(int luz) {
  char cuerpo[TAM_TRAMA];
  char trama[TAM_TRAMA];
  snprintf(cuerpo, sizeof(cuerpo), "D,%d,%d,%c", luz, persianaAbierta ? 1 : 0, modoAuto ? 'A' : 'M');
  construir(trama, sizeof(trama), '$', cuerpo);
  if (trama[0] != '\0' && mqtt.connected()) mqtt.publish(topicDato, trama);
}

// =========================== COMANDOS ==========================
void alRecibir(char *topic, byte *payload, unsigned int len) {
  if (len == 0 || len >= TAM_TRAMA) { responder("ER", "LARGO"); return; }

  char msg[TAM_TRAMA];
  memcpy(msg, payload, len);
  msg[len] = '\0';

  char cuerpo[TAM_TRAMA];
  if (!validar(msg, '#', cuerpo, sizeof(cuerpo))) { responder("ER", "FORMATO"); return; }

  tUltimoLatido = millis();
  avisoSeguro   = false;

  if (strcmp(cuerpo, "P") == 0) return;                 // latido

  if (strcmp(cuerpo, "A") == 0) {
    modoAuto = true;
    responder("OK", "A");
    return;
  }

  if (strncmp(cuerpo, "M,", 2) == 0) {
    if (strlen(cuerpo) != 3) { responder("ER", "FORMATO"); return; }
    if (cuerpo[2] == '1')      { modoAuto = false; aplicarPersiana(true,  true); responder("OK", "M1"); return; }
    if (cuerpo[2] == '0')      { modoAuto = false; aplicarPersiana(false, true); responder("OK", "M0"); return; }
    responder("ER", "RANGO");
    return;
  }

  if (strncmp(cuerpo, "U,", 2) == 0) {
    int alto = 0, bajo = 0, consumido = 0;
    if (sscanf(cuerpo + 2, "%d,%d%n", &alto, &bajo, &consumido) != 2 || cuerpo[2 + consumido] != '\0') {
      responder("ER", "FORMATO");
      return;
    }
    if (alto < (int)UMBRAL_MIN || alto > (int)UMBRAL_MAX ||
        bajo < (int)UMBRAL_MIN || bajo > (int)UMBRAL_MAX || bajo >= alto) {
      responder("ER", "RANGO");
      return;
    }
    umbralAlto = (uint16_t)alto;
    umbralBajo = (uint16_t)bajo;
    responder("OK", "U");
    return;
  }

  responder("ER", "COMANDO");
}

// ======================== ENLACE / SEGURO ======================
void vigilarEnlace(uint32_t ahora) {
  if (!modoAuto && (ahora - tUltimoLatido > LIMITE_ENL)) {
    modoAuto = true;
    if (!avisoSeguro) {
      avisoSeguro = true;
      responder("EV", "AUTO_SEGURO");   // enlace caido: vuelve a control local seguro
    }
  }
}

// ============================ RED ==============================
void mantenerWiFi() {
  if (WiFi.status() == WL_CONNECTED) return;
  static uint32_t t = 0;
  if (millis() - t < 5000) return;
  t = millis();
  WiFi.begin(WIFI_SSID, WIFI_PASS);
}

void mantenerMQTT() {
  if (mqtt.connected()) return;
  static uint32_t t = 0;
  if (millis() - t < 3000) return;
  t = millis();
  if (mqtt.connect(clientId)) {
    mqtt.subscribe(topicCmd);
    responder("EV", "ONLINE");
  }
}

// ============================ SETUP ============================
void setup() {
  Serial.begin(115200);
  pinMode(PIN_LDR, INPUT);

  servo.setPeriodHertz(50);
  servo.attach(PIN_SERVO, 500, 2400);
  servo.write(ANG_SEGURO);
  persianaAbierta = true;

  snprintf(topicDato, sizeof(topicDato), "eva4/2026/persiana/%s/dato", GRUPO);
  snprintf(topicCmd,  sizeof(topicCmd),  "eva4/2026/persiana/%s/cmd",  GRUPO);
  snprintf(topicAck,  sizeof(topicAck),  "eva4/2026/persiana/%s/ack",  GRUPO);
  snprintf(clientId,  sizeof(clientId),  "eva4-%s-%s", ROL, GRUPO);

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASS);

  mqtt.setServer(MQTT_HOST, MQTT_PORT);
  mqtt.setCallback(alRecibir);

  tUltimoLatido = millis();
  tLectura      = millis();
  tEnvio        = millis();

  Serial.println(F("Nodo A (sensor/actuador) listo"));
}

// ============================ LOOP =============================
void loop() {
  mantenerWiFi();
  if (WiFi.status() == WL_CONNECTED) {
    mantenerMQTT();
    mqtt.loop();
  }

  uint32_t ahora = millis();

  if (ahora - tLectura >= PERIODO_LEC) {
    tLectura  = ahora;
    ultimaLuz = analogRead(PIN_LDR);
    Serial.printf("[LDR] Luz detectada: %d\n", ultimaLuz);              // 12 bits por defecto: 0..4095
    if (modoAuto) evaluarAuto(ultimaLuz);
  }

  if (ahora - tEnvio >= PERIODO_ENV && WiFi.status() == WL_CONNECTED) {
    tEnvio = ahora;
    publicarDato(ultimaLuz);
  }

  vigilarEnlace(ahora);
}