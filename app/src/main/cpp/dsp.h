// CLOF22 DSP engine: plain C++17 with no Android dependencies, so it can be tested on a PC.
// Chain: trim -> 10-band EQ (L/R) + bass boost -> echo -> reverb -> mono/width -> balance
//        -> master gain -> compressor -> limiter -> meters and 16-band spectrum.
// Threading: setParam()/getMeters() from any thread; process()/reset() from the audio thread only.
#pragma once
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstring>
#include <vector>

namespace clof {

constexpr int kBands = 10;
constexpr int kSpectrum = 16;
constexpr float kPi = 3.14159265358979f;

// Keep these IDs in sync with MixerState.toParams() in Kotlin.
enum Param {
    EQ_L = 0, EQ_R = 10, TRIM_L = 20, TRIM_R, MASTER, REV_SEND, ROOM, DAMP, REV_MIX,
    ECHO_SEND, ECHO_MS, FEEDBACK, ECHO_MIX, LIMITER_ON, COMP_THRESH, COMP_RATIO,
    MONO, BALANCE, WIDTH, BASS, BYPASS, PARAM_COUNT
};
// peakL, peakR, rmsL, rmsR, gainReductionDb, spectrum[16]
constexpr int kMeterCount = 5 + kSpectrum;

inline float dbToLin(float db) { return std::pow(10.f, db / 20.f); }

struct Coeffs { float b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0; };

// RBJ Audio EQ Cookbook filters.
enum class Shape { LowShelf, Peak, HighShelf, BandPass };

inline Coeffs design(Shape shape, float fs, float f0, float q, float db) {
    const float A = std::pow(10.f, db / 40.f);
    const float w = 2 * kPi * std::min(f0, fs * 0.45f) / fs;
    const float cw = std::cos(w), alpha = std::sin(w) / (2 * q), sq = 2 * std::sqrt(A) * alpha;
    float b0, b1, b2, a0, a1, a2;
    switch (shape) {
        case Shape::LowShelf:
            b0 = A * ((A + 1) - (A - 1) * cw + sq); b1 = 2 * A * ((A - 1) - (A + 1) * cw);
            b2 = A * ((A + 1) - (A - 1) * cw - sq); a0 = (A + 1) + (A - 1) * cw + sq;
            a1 = -2 * ((A - 1) + (A + 1) * cw);     a2 = (A + 1) + (A - 1) * cw - sq;
            break;
        case Shape::HighShelf:
            b0 = A * ((A + 1) + (A - 1) * cw + sq); b1 = -2 * A * ((A - 1) + (A + 1) * cw);
            b2 = A * ((A + 1) + (A - 1) * cw - sq); a0 = (A + 1) - (A - 1) * cw + sq;
            a1 = 2 * ((A - 1) - (A + 1) * cw);      a2 = (A + 1) - (A - 1) * cw - sq;
            break;
        case Shape::Peak:
            b0 = 1 + alpha * A; b1 = -2 * cw; b2 = 1 - alpha * A;
            a0 = 1 + alpha / A; a1 = -2 * cw; a2 = 1 - alpha / A;
            break;
        default: // BandPass, 0 dB peak
            b0 = alpha; b1 = 0; b2 = -alpha; a0 = 1 + alpha; a1 = -2 * cw; a2 = 1 - alpha;
    }
    return {b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0};
}

// Ten octave bands, 31 Hz to 16 kHz.
struct BandDef { Shape shape; float freq, q; };
constexpr BandDef kBandDefs[kBands] = {
    {Shape::LowShelf, 45.f, 0.707f}, {Shape::Peak, 62.f, 1.4f},    {Shape::Peak, 125.f, 1.4f},
    {Shape::Peak, 250.f, 1.4f},      {Shape::Peak, 500.f, 1.4f},   {Shape::Peak, 1000.f, 1.4f},
    {Shape::Peak, 2000.f, 1.4f},     {Shape::Peak, 4000.f, 1.4f},  {Shape::Peak, 8000.f, 1.4f},
    {Shape::HighShelf, 11000.f, 0.707f}};

inline float spectrumFreq(int i) { return 40.f * std::pow(400.f, float(i) / (kSpectrum - 1)); } // 40 Hz-16 kHz

struct Biquad {
    Coeffs c; float z1 = 0, z2 = 0;
    float run(float x) {                       // transposed direct form II
        const float y = c.b0 * x + z1;
        z1 = c.b1 * x - c.a1 * y + z2;
        z2 = c.b2 * x - c.a2 * y;
        return y;
    }
    void clear() { z1 = z2 = 0; }
};

// Magnitude of the combined EQ at one frequency, used to draw the OLED curve.
inline float eqResponseDb(const float* gains, float f, float fs) {
    float db = 0;
    const float w = 2 * kPi * f / fs;
    for (int i = 0; i < kBands; ++i) {
        const Coeffs c = design(kBandDefs[i].shape, fs, kBandDefs[i].freq, kBandDefs[i].q, gains[i]);
        const float nr = c.b0 + c.b1 * std::cos(w) + c.b2 * std::cos(2 * w);
        const float ni = -(c.b1 * std::sin(w) + c.b2 * std::sin(2 * w));
        const float dr = 1 + c.a1 * std::cos(w) + c.a2 * std::cos(2 * w);
        const float di = -(c.a1 * std::sin(w) + c.a2 * std::sin(2 * w));
        db += 10 * std::log10((nr * nr + ni * ni) / (dr * dr + di * di));
    }
    return db;
}

// Freeverb-style reverb: 8 damped combs in parallel, then 4 all-passes in series.
struct Reverb {
    struct Comb {
        std::vector<float> buf; size_t i = 0; float store = 0;
        float run(float in, float fb, float damp) {
            const float out = buf[i];
            store = out * (1 - damp) + store * damp;
            buf[i] = in + store * fb;
            if (++i >= buf.size()) i = 0;
            return out;
        }
    };
    struct AllPass {
        std::vector<float> buf; size_t i = 0;
        float run(float in) {
            const float b = buf[i];
            buf[i] = in + b * 0.5f;
            if (++i >= buf.size()) i = 0;
            return b - in;
        }
    };
    Comb comb[8]; AllPass ap[4];
    void init(float fs, int spread) {
        static const int c[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        static const int a[4] = {556, 441, 341, 225};
        for (int k = 0; k < 8; ++k) { comb[k] = {}; comb[k].buf.assign(size_t((c[k] + spread) * fs / 44100), 0); }
        for (int k = 0; k < 4; ++k) { ap[k] = {}; ap[k].buf.assign(size_t((a[k] + spread) * fs / 44100), 0); }
    }
    float run(float in, float room, float damp) {
        const float fb = 0.7f + 0.28f * room, d = 0.4f * damp, x = in * 0.015f;
        float out = 0;
        for (auto& c : comb) out += c.run(x, fb, d);
        for (auto& a : ap) out = a.run(out);
        return out * 3.f;
    }
};

class Engine {
public:
    Engine() {
        for (auto& p : target_) p.store(0);
        target_[REV_SEND] = 1; target_[ECHO_SEND] = 1; target_[ROOM] = 0.5f; target_[DAMP] = 0.5f;
        target_[ECHO_MS] = 300; target_[FEEDBACK] = 0.35f; target_[LIMITER_ON] = 1;
        target_[COMP_THRESH] = -12; target_[COMP_RATIO] = 2; target_[WIDTH] = 1;
        for (auto& m : meters_) m.store(0);
        reset(48000);
    }

    void setParam(int id, float v) {
        if (id >= 0 && id < PARAM_COUNT && std::isfinite(v)) target_[id].store(v, std::memory_order_relaxed);
    }

    void reset(float fs) {
        fs_ = fs;
        for (int i = 0; i < PARAM_COUNT; ++i) cur_[i] = target_[i].load();
        for (int i = 0; i < kSpectrum; ++i) {
            analyser_[i].clear();
            analyser_[i].c = design(Shape::BandPass, fs, spectrumFreq(i), 2.5f, 0);
            spectrum_[i] = 0;
        }
        for (int ch = 0; ch < 2; ++ch) {
            for (auto& bq : eq_[ch]) bq.clear();
            bass_[ch].clear();
            echo_[ch].assign(size_t(fs * 2) + 2, 0);
            reverb_[ch].init(fs, ch * 23);
            peak_[ch] = ms_[ch] = 0;
        }
        echoPos_ = 0; delaySamples_ = cur_[ECHO_MS] * fs / 1000; compEnv_ = 0; limGain_ = 1;
    }

    // In-place processing of interleaved stereo float audio.
    void process(float* io, int frames) {
        for (int start = 0; start < frames; start += 32)
            block(io + 2 * start, std::min(32, frames - start));
        publishMeters();
    }

    void getMeters(float* out) const {
        for (int i = 0; i < kMeterCount; ++i) out[i] = meters_[i].load(std::memory_order_relaxed);
    }

private:
    void block(float* io, int n) {
        // Smooth every parameter (~20 ms) so that moving a knob never clicks.
        const float k = 1 - std::exp(-n / (0.02f * fs_));
        for (int i = 0; i < PARAM_COUNT; ++i)
            cur_[i] += k * (target_[i].load(std::memory_order_relaxed) - cur_[i]);
        const bool bypass = target_[BYPASS].load(std::memory_order_relaxed) > 0.5f;
        const float dry = bypass ? 0.f : 1.f; // A/B: bypass flattens EQ, bass and FX
        for (int ch = 0; ch < 2; ++ch) {
            for (int b = 0; b < kBands; ++b)
                eq_[ch][b].c = design(kBandDefs[b].shape, fs_, kBandDefs[b].freq, kBandDefs[b].q,
                                      dry * cur_[(ch ? EQ_R : EQ_L) + b]);
            bass_[ch].c = design(Shape::LowShelf, fs_, 90.f, 0.9f, dry * cur_[BASS]);
        }

        const float trim[2] = {dbToLin(cur_[TRIM_L]), dbToLin(cur_[TRIM_R])};
        const float master = dbToLin(cur_[MASTER]);
        const float atk = std::exp(-1 / (0.005f * fs_)), rel = std::exp(-1 / (0.150f * fs_));
        const float limRel = 1 - std::exp(-1 / (0.080f * fs_));
        const float slope = 1 - 1 / std::max(1.f, cur_[COMP_RATIO]);
        const bool limit = target_[LIMITER_ON].load(std::memory_order_relaxed) > 0.5f;
        const int len = int(echo_[0].size());

        for (int f = 0; f < n; ++f) {
            float x[2];
            delaySamples_ += 0.0005f * (cur_[ECHO_MS] * fs_ / 1000 - delaySamples_);
            const float d = std::clamp(delaySamples_, 1.f, float(len - 2));
            float rp = echoPos_ - d; if (rp < 0) rp += len;
            const int i0 = int(rp), i1 = (i0 + 1) % len;
            const float frac = rp - i0;

            for (int ch = 0; ch < 2; ++ch) {
                float s = io[2 * f + ch];
                if (!std::isfinite(s)) s = 0;
                s *= trim[ch];
                for (auto& bq : eq_[ch]) s = bq.run(s);
                s = bass_[ch].run(s);

                const float echoed = echo_[ch][i0] + frac * (echo_[ch][i1] - echo_[ch][i0]);
                echo_[ch][echoPos_] = s * cur_[ECHO_SEND] + echoed * std::min(cur_[FEEDBACK], 0.9f);
                s += dry * cur_[ECHO_MIX] * (echoed - s);

                const float wet = reverb_[ch].run(s * cur_[REV_SEND], cur_[ROOM], cur_[DAMP]);
                s += dry * cur_[REV_MIX] * (wet - s);
                x[ch] = s;
            }
            echoPos_ = (echoPos_ + 1) % len;

            // Stereo width, then mono fold-down (cur_[MONO] is smoothed, so switching is click-free).
            const float mid = 0.5f * (x[0] + x[1]);
            const float side = 0.5f * (x[0] - x[1]) * cur_[WIDTH] * (1 - cur_[MONO]);
            x[0] = (mid + side) * master * std::min(1.f, 1 - cur_[BALANCE]);
            x[1] = (mid - side) * master * std::min(1.f, 1 + cur_[BALANCE]);

            // Stereo-linked compressor, then a zero-latency peak limiter (ceiling -0.3 dBFS).
            const float in = std::max(std::fabs(x[0]), std::fabs(x[1]));
            compEnv_ = in + (in > compEnv_ ? atk : rel) * (compEnv_ - in);
            float comp = 1, gr = 0;
            if (limit) {
                const float over = 20 * std::log10(compEnv_ + 1e-9f) - cur_[COMP_THRESH];
                if (over > 0) { gr = over * slope; comp = dbToLin(-gr); }
                const float p = in * comp;
                const float need = p > kCeil ? kCeil / p : 1.f;
                limGain_ = need < limGain_ ? need : limGain_ + limRel * (need - limGain_);
                gr -= 20 * std::log10(limGain_);
            } else {
                limGain_ = 1;
            }
            reduction_ = gr;

            for (int ch = 0; ch < 2; ++ch) {
                const float y = std::clamp(x[ch] * comp * (limit ? limGain_ : 1.f), -1.f, 1.f);
                io[2 * f + ch] = y;
                peak_[ch] = std::max(std::fabs(y), peak_[ch] * (1 - 1 / (0.3f * fs_)));
                ms_[ch] += (y * y - ms_[ch]) / (0.1f * fs_);
            }
            const float m = 0.5f * (io[2 * f] + io[2 * f + 1]);
            for (int i = 0; i < kSpectrum; ++i)
                spectrum_[i] = std::max(std::fabs(analyser_[i].run(m)), spectrum_[i] * (1 - 1 / (0.12f * fs_)));
        }
    }

    void publishMeters() {
        float v[kMeterCount] = {peak_[0], peak_[1], std::sqrt(ms_[0]), std::sqrt(ms_[1]), reduction_};
        for (int i = 0; i < kSpectrum; ++i) v[5 + i] = spectrum_[i];
        for (int i = 0; i < kMeterCount; ++i) meters_[i].store(v[i], std::memory_order_relaxed);
    }

    static constexpr float kCeil = 0.966f;
    std::atomic<float> target_[PARAM_COUNT];
    std::atomic<float> meters_[kMeterCount];
    float cur_[PARAM_COUNT] = {};
    float fs_ = 48000, delaySamples_ = 0, compEnv_ = 0, limGain_ = 1, reduction_ = 0;
    float peak_[2] = {}, ms_[2] = {}, spectrum_[kSpectrum] = {};
    Biquad eq_[2][kBands], bass_[2], analyser_[kSpectrum];
    std::vector<float> echo_[2];
    int echoPos_ = 0;
    Reverb reverb_[2];
};

}  // namespace clof
