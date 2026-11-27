#include <cassert>
#include <cstring>
#include "../nodo_a/control.h"
#include "../nodo_a/protocolo.h"

int main() {
  Control c;
  assert(c.automatic && c.angle() == 90);
  c.sample(10, 0);
  c.sample(25, 500);
  assert(c.angle() == 0);
  c.sample(40, 1000);
  c.sample(11, 1500);
  assert(c.angle() == 90);
  c.manual(50, 1500);
  c.sample(10, 2000);
  assert(c.angle() == 45 && !c.automatic);
  c.lastHeartbeat = 3500;
  assert(!c.expire(8499));
  assert(c.expire(8500) && c.angle() == 0);
  c.sample(25, 9000);
  c.manual(50, UINT32_MAX - 3000);
  assert(c.expire(2000) && c.angle() == 45);
  assert(Control::validThresholds(40, 10) && !Control::validThresholds(40, 40));
  const char *data = "18;40;OFF";
  assert(checksum(data, strlen(data)) == 30);
  uint64_t n;
  assert(decimal("9223372036854775807", INT64_MAX, n) && n == INT64_MAX);
  assert(!decimal("9223372036854775808", INT64_MAX, n));
  assert(!decimal("+50", 100, n) && !decimal("050", 100, n) && !decimal("101", 100, n));
}
