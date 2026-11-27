#pragma once
#include <stdint.h>

struct Control {
  static constexpr int LDR_PIN = 34;
  static constexpr int SERVO_PIN = 25;
  static constexpr int CLOSED_DEG = 0;
  static constexpr int OPEN_DEG = 90;
  static constexpr uint32_t SAMPLE_MS = 500;
  static constexpr uint32_t MANUAL_MS = 5000;
  int high = 40;
  int low = 10;
  int adc = -1;
  int position = 100;
  bool automatic = true;
  uint32_t lastSample = 0;
  uint32_t lastHeartbeat = 0;

  static bool validThresholds(int h, int l) { return l >= 1 && l < h && h <= 4000; }
  int angle() const { return CLOSED_DEG + ((OPEN_DEG - CLOSED_DEG) * position + 50) / 100; }
  void evaluate() {
    if (adc < 0 || adc >= high) position = 100;
    else if (adc <= low) position = 0;
  }
  void sample(int value, uint32_t now) {
    adc = value;
    lastSample = now;
    if (automatic) evaluate();
  }
  void autoMode() { automatic = true; evaluate(); }
  void manual(int percent, uint32_t now) {
    if (automatic) lastHeartbeat = now;
    automatic = false;
    position = percent;
  }
  bool expire(uint32_t now) {
    if (automatic || now - lastHeartbeat < MANUAL_MS) return false;
    autoMode();
    return true;
  }
};
