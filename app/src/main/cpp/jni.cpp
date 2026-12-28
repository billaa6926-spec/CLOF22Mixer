// JNI bridge for com.clof22.mixer.audio.NativeDsp. One process-wide engine, never destroyed,
// so the UI thread can never touch a freed object.
#include <jni.h>
#include "dsp.h"

static clof::Engine gEngine;

#define FN(name) Java_com_clof22_mixer_audio_NativeDsp_##name

extern "C" {

JNIEXPORT void JNICALL FN(reset)(JNIEnv*, jobject, jint sampleRate) { gEngine.reset(float(sampleRate)); }

JNIEXPORT void JNICALL FN(setParams)(JNIEnv* env, jobject, jfloatArray values) {
    float v[clof::PARAM_COUNT];
    const jsize n = std::min<jsize>(env->GetArrayLength(values), clof::PARAM_COUNT);
    env->GetFloatArrayRegion(values, 0, n, v);
    for (int i = 0; i < n; ++i) gEngine.setParam(i, v[i]);
}

JNIEXPORT void JNICALL FN(process)(JNIEnv* env, jobject, jfloatArray audio, jint frames) {
    if (frames <= 0 || env->GetArrayLength(audio) < frames * 2) return;
    float* data = env->GetFloatArrayElements(audio, nullptr);
    if (!data) return;
    gEngine.process(data, frames);
    env->ReleaseFloatArrayElements(audio, data, 0);
}

JNIEXPORT void JNICALL FN(getMeters)(JNIEnv* env, jobject, jfloatArray out) {
    float m[clof::kMeterCount];
    gEngine.getMeters(m);
    env->SetFloatArrayRegion(out, 0, std::min<jsize>(env->GetArrayLength(out), clof::kMeterCount), m);
}

JNIEXPORT void JNICALL FN(response)(JNIEnv* env, jobject, jfloatArray gains, jfloatArray freqs, jfloatArray out) {
    float g[clof::kBands];
    env->GetFloatArrayRegion(gains, 0, clof::kBands, g);  // 10 values
    const jsize n = std::min(env->GetArrayLength(freqs), env->GetArrayLength(out));
    for (jsize i = 0; i < n; ++i) {
        float f;
        env->GetFloatArrayRegion(freqs, i, 1, &f);
        const float db = clof::eqResponseDb(g, f, 48000.f);
        env->SetFloatArrayRegion(out, i, 1, &db);
    }
}

}  // extern "C"
