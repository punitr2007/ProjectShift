// Device check for the Android ARM64 fiber switch. See run-fiber-test.sh.
#include <cstdio>
#include <string>

#include <rex/platform/thread.h>

using rex::platform::Fiber;

namespace {

Fiber* g_main = nullptr;
Fiber* g_worker = nullptr;
int g_steps = 0;

void Worker(void* arg) {
  // Locals held across switches sit in callee-saved registers and on the fiber stack.
  double sum = 0.5;
  std::string name = static_cast<const char*>(arg);
  for (int i = 1; i <= 1000; ++i) {
    sum += i;
    ++g_steps;
    Fiber::SwitchTo(g_main);
  }
  g_steps = (sum == 500500.5 && name == "worker") ? -1 : -2;
  Fiber::SwitchTo(g_main);
}

}  // namespace

int main() {
  g_main = Fiber::ConvertCurrentThread();
  static char name[] = "worker";
  g_worker = Fiber::Create(256 * 1024, &Worker, name);
  if (!g_main || !g_worker) {
    std::puts("FAIL: fiber creation");
    return 1;
  }
  double check = 0.25;
  for (int i = 1; i <= 1000; ++i) {
    Fiber::SwitchTo(g_worker);
    check += i;
    if (g_steps != i) {
      std::printf("FAIL: step %d, worker at %d\n", i, g_steps);
      return 1;
    }
  }
  Fiber::SwitchTo(g_worker);
  const bool ok = g_steps == -1 && check == 500500.25;
  g_worker->Destroy();
  g_main->Destroy();
  std::puts(ok ? "PASS" : "FAIL: state lost across switches");
  return ok ? 0 : 1;
}
