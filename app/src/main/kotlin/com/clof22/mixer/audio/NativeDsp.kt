package com.clof22.mixer.audio

/** JNI facade over cpp/dsp.h. */
object NativeDsp {
    const val METERS = 15

    init { System.loadLibrary("clofdsp") }

    external fun reset(sampleRate: Int)
    external fun setParams(values: FloatArray)
    /** Processes interleaved stereo float frames in place. Audio thread only. */
    external fun process(audio: FloatArray, frames: Int)
    external fun getMeters(out: FloatArray)
    /** EQ magnitude in dB of [gains] (5 values) at each of [freqs]. */
    external fun response(gains: FloatArray, freqs: FloatArray, out: FloatArray)
}
