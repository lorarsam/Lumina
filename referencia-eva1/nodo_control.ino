#include <WiFi.h>
#include <PubSubClient.h>

// ============================ CONFIG ============================
constexpr char     WIFI_SSID[]      = "Velxio-GUEST";
constexpr char     WIFI_PASS[]      = "";
constexpr char     MQTT_HOST[]      = "broker.hivemq.com";
constexpr uint16_t MQTT_PORT        = 1883;
constexpr char     GRUPO[]          = "lrsm-iot4-29a26";     // mismo valor en ambas placas
constexpr char     ROL[]            = "B";

constexpr uint8_t  PIN_LED          = 2;
constexpr uint32_t PERIODO_LATIDO   = 2000;            // ms entre latidos #P
constexpr uint32_t LIMITE_ENLACE    = 5000;            // ms sin dato -> SIN ENLACE
constexpr size_t   TAM_TRAMA        = 48;
constexpr size_t   TAM_LINEA        = 24;

// ============================ ESTADO ============================
WiFiClient   net;
PubSubClient mqtt(net);

char topicDato[TAM_TRAMA];
char topicCmd[TAM_TRAMA];
char topicAck[TAM_TRAMA];
char clientId[TAM_LINEA];

uint32_t tLatido     = 0;
uint32_t tUltimoDato = 0;
bool     sinEnlace   = false;
char     linea[TAM_LINEA];
size_t   idxLinea    = 0;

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

// =========================== RECEPCION =========================
void alRecibir(char *topic, byte *payload, unsigned int len) {
  if (len == 0 || len >= TAM_TRAMA) return;

  char msg[TAM_TRAMA];
  memcpy(msg, payload, len);
  msg[len] = '\0';

  char cuerpo[TAM_TRAMA];
  if (!validar(msg, '$', cuerpo, sizeof(cuerpo))) {
    Serial.println(F("[RX] trama invalida (formato/checksum)"));
    return;
  }

  if (strcmp(topic, topicDato) == 0) {
    int  luz = 0, servo = 0, consumido = 0;
    char modo = '?';
    if (sscanf(cuerpo, "D,%d,%d,%c%n", &luz, &servo, &modo, &consumido) == 3 && cuerpo[consumido] == '\0') {
      tUltimoDato = millis();
      if (sinEnlace) {
        sinEnlace = false;
        digitalWrite(PIN_LED, LOW);
        Serial.println(F("[ENLACE] restablecido"));
      }
      Serial.printf("[DATO] luz=%d servo=%s modo=%c\n", luz, servo ? "ABIERTA" : "CERRADA", modo);
    } else {
      Serial.println(F("[RX] dato con formato invalido"));
    }
  } else if (strcmp(topic, topicAck) == 0) {
    Serial.printf("[ACK] %s\n", cuerpo);
  }
}

// ============================ ENVIO ============================
void enviarComando(const char *cuerpo) {
  char trama[TAM_TRAMA];
  construir(trama, sizeof(trama), '#', cuerpo);
  if (trama[0] == '\0')      { Serial.println(F("[TX] trama invalida")); return; }
  if (!mqtt.connected())     { Serial.println(F("[TX] sin conexion MQTT")); return; }
  if (mqtt.publish(topicCmd, trama)) Serial.printf("[TX] %s\n", trama);
  else                               Serial.println(F("[TX] fallo al publicar"));
}

void procesarLinea(char *l) {
  while (*l == ' ') ++l;
  size_t n = strlen(l);
  while (n > 0 && (l[n - 1] == ' ' || l[n - 1] == '\r')) l[--n] = '\0';
  if (n == 0) return;

  if (strcmp(l, "on") == 0)   { enviarComando("M,1"); return; }
  if (strcmp(l, "off") == 0)  { enviarComando("M,0"); return; }
  if (strcmp(l, "auto") == 0) { enviarComando("A");   return; }
  if (strcmp(l, "ping") == 0) { enviarComando("P");   return; }

  if (strncmp(l, "u ", 2) == 0) {
    int alto = 0, bajo = 0;
    if (sscanf(l + 2, "%d %d", &alto, &bajo) == 2) {
      char cuerpo[TAM_TRAMA];
      snprintf(cuerpo, sizeof(cuerpo), "U,%d,%d", alto, bajo);
      enviarComando(cuerpo);
    } else {
      Serial.println(F("[CMD] uso: u <alto> <bajo>   ej: u 2500 1800"));
    }
    return;
  }

  Serial.println(F("[CMD] comandos: on | off | auto | ping | u <alto> <bajo>"));
}

void leerSerial() {
  while (Serial.available()) {
    char c = (char)Serial.read();
    if (c == '\n' || c == '\r') {
      if (idxLinea > 0) {
        linea[idxLinea] = '\0';
        procesarLinea(linea);
        idxLinea = 0;
      }
    } else if (idxLinea < TAM_LINEA - 1) {
      linea[idxLinea++] = c;
    } else {
      idxLinea = 0;
      Serial.println(F("[CMD] linea demasiado larga"));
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
    mqtt.subscribe(topicDato);
    mqtt.subscribe(topicAck);
    Serial.println(F("[MQTT] conectado"));
  }
}

// ============================ SETUP ============================
void setup() {
  Serial.begin(115200);
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, HIGH);                 // sin enlace hasta el primer dato

  snprintf(topicDato, sizeof(topicDato), "eva4/2026/persiana/%s/dato", GRUPO);
  snprintf(topicCmd,  sizeof(topicCmd),  "eva4/2026/persiana/%s/cmd",  GRUPO);
  snprintf(topicAck,  sizeof(topicAck),  "eva4/2026/persiana/%s/ack",  GRUPO);
  snprintf(clientId,  sizeof(clientId),  "eva4-%s-%s", ROL, GRUPO);

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASS);

  mqtt.setServer(MQTT_HOST, MQTT_PORT);
  mqtt.setCallback(alRecibir);

  tUltimoDato = millis();
  tLatido     = millis();

  Serial.println(F("Nodo B (control) listo. Comandos: on | off | auto | ping | u <alto> <bajo>"));
}

// ============================ LOOP =============================
void loop() {
  mantenerWiFi();
  if (WiFi.status() == WL_CONNECTED) {
    mantenerMQTT();
    mqtt.loop();
  }

  leerSerial();

  uint32_t ahora = millis();

  if (mqtt.connected() && (ahora - tLatido >= PERIODO_LATIDO)) {
    tLatido = ahora;
    enviarComando("P");
  }

  if (!sinEnlace && (ahora - tUltimoDato > LIMITE_ENLACE)) {
    sinEnlace = true;
    digitalWrite(PIN_LED, HIGH);
    Serial.println(F("[ENLACE] SIN ENLACE - revisar nodo sensor"));
  }
}