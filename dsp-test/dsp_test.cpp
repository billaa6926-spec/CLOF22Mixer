// Host test: g++ -std=c++17 -O2 dsp_test.cpp -o t && ./t
#include <cstdio>
#include <cstdlib>
#include <limits>
#include "../app/src/main/cpp/dsp.h"
using namespace clof;

static int failures = 0;
static void check(bool ok, const char* what, float got) {
    printf("%s  %-44s %8.3f\n", ok ? "PASS" : "FAIL", what, got);
    if (!ok) ++failures;
}
static std::vector<float> sine(float f, float amp, int frames) {
    std::vector<float> v(frames * 2);
    for (int i = 0; i < frames; ++i) v[2 * i] = v[2 * i + 1] = amp * std::sin(2 * kPi * f * i / 48000);
    return v;
}
static float peakOfTail(const std::vector<float>& v) {
    float p = 0;
    for (size_t i = v.size() / 2; i < v.size(); ++i) p = std::max(p, std::fabs(v[i]));
    return p;
}
static float run(Engine& e, float f, float amp) {
    e.reset(48000);
    auto v = sine(f, amp, 48000);
    e.process(v.data(), 48000);
    return peakOfTail(v);
}

int main() {
    { Engine e; e.setParam(LIMITER_ON, 0);
      float p = run(e, 1000, 0.25f); check(std::fabs(p - 0.25f) < 0.003f, "flat chain is transparent", p); }
    { Engine e; e.setParam(LIMITER_ON, 0); e.setParam(MASTER, 6);
      float p = run(e, 1000, 0.25f); check(std::fabs(p - 0.499f) < 0.006f, "+6 dB master doubles level", p); }
    { Engine e; e.setParam(LIMITER_ON, 0); e.setParam(EQ_L + 3, 12); e.setParam(EQ_R + 3, 12);
      float p = run(e, 1000, 0.1f); check(std::fabs(20 * std::log10(p / 0.1f) - 12) < 0.3f, "MID-HIGH +12 dB at 1 kHz (dB)", 20 * std::log10(p / 0.1f)); }
    { Engine e; e.setParam(MASTER, 12); e.setParam(TRIM_L, 12); e.setParam(TRIM_R, 12);
      for (int b = 0; b < 10; ++b) e.setParam(b, 12);
      e.reset(48000); auto v = sine(100, 1.f, 48000); e.process(v.data(), 48000);
      float p = 0; for (float s : v) p = std::max(p, std::fabs(s));
      check(p <= 0.9665f, "limiter ceiling holds at max boost", p); }
    { Engine e; e.setParam(ECHO_MIX, 0.5f); e.setParam(ECHO_MS, 100); e.setParam(LIMITER_ON, 0); e.reset(48000);
      std::vector<float> v(2 * 9600, 0); v[0] = v[1] = 0.8f; e.process(v.data(), 9600);
      check(std::fabs(v[2 * 4800] - 0.4f) < 0.02f, "echo repeat arrives at 100 ms", v[2 * 4800]); }
    { Engine e; e.setParam(REV_MIX, 1); e.setParam(ROOM, 1); e.setParam(DAMP, 0); e.setParam(FEEDBACK, 0.9f); e.reset(48000);
      std::vector<float> v(2 * 48000 * 5, 0); v[0] = v[1] = 1; e.process(v.data(), 48000 * 5);
      float p = peakOfTail(v); check(p > 0 && p < 0.2f, "max reverb tail decays", p); }
    { Engine e; e.reset(48000); std::vector<float> v(256, std::numeric_limits<float>::quiet_NaN());
      e.process(v.data(), 128); check(std::isfinite(v[100]), "NaN input is discarded", v[100]); }
    { float g[5] = {12, 0, 0, 0, 0}; float lo = eqResponseDb(g, 20, 48000), hi = eqResponseDb(g, 5000, 48000);
      check(lo > 11 && std::fabs(hi) < 0.1f, "SUB shelf response at 20 Hz (dB)", lo); }
    return failures ? EXIT_FAILURE : EXIT_SUCCESS;
}
