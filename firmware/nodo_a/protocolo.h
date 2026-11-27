#pragma once
#include <stdint.h>
#include <stddef.h>

inline uint8_t checksum(const char *data, size_t len) {
  uint8_t sum = 0;
  for (size_t i = 0; i < len; ++i) sum += static_cast<uint8_t>(data[i]);
  return sum;
}

inline bool decimal(const char *text, uint64_t max, uint64_t &number) {
  if (!*text || (text[0] == '0' && text[1])) return false;
  number = 0;
  for (; *text; ++text) {
    if (*text < '0' || *text > '9') return false;
    const unsigned digit = *text - '0';
    if (digit > max || number > (max - digit) / 10) return false;
    number = number * 10 + digit;
  }
  return true;
}

inline int hexDigit(char ch) {
  if (ch >= '0' && ch <= '9') return ch - '0';
  if (ch >= 'a' && ch <= 'f') return ch - 'a' + 10;
  if (ch >= 'A' && ch <= 'F') return ch - 'A' + 10;
  return -1;
}

inline bool decodeHex(const char *text, size_t len, uint8_t *out, size_t count) {
  if (len != count * 2) return false;
  for (size_t i = 0; i < count; ++i) {
    const int hi = hexDigit(text[2 * i]);
    const int lo = hexDigit(text[2 * i + 1]);
    if (hi < 0 || lo < 0) return false;
    out[i] = static_cast<uint8_t>((hi << 4) | lo);
  }
  return true;
}
