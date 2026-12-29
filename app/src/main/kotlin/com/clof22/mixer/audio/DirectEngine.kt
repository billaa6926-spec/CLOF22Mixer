package com.clof22.mixer.audio

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Visualizer
import android.util.Log
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * CLEAN EQ mode: Android's own DynamicsProcessing effect attached to the global output mix
 * (audio session 0). The original sound is processed in place, so there is no second copy,
 * no added delay and no capture dialog. Session 0 is deprecated by Android, so a few devices
 * refuse it or ignore it. Echo, reverb, width and mono are not available in this mode.
 */
class DirectEngine {
    private var effect: DynamicsProcessing? = null
    private var visualizer: Visualizer? = null
    private var applied: MixerState? = null

    /** [session] 0 is the global mix, any other value is one player's own session. */
    fun start(state: MixerState, session: Int = 0) {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, BANDS, true, 1, false, 0, true,
        )
            .setPreEqAllChannelsTo(DynamicsProcessing.Eq(true, true, BANDS))
            .setMbcAllChannelsTo(DynamicsProcessing.Mbc(true, true, 1))
            .setLimiterAllChannelsTo(limiter(true))
            .build()
        effect = DynamicsProcessing(0, session, config)
        apply(state)
        check(effect!!.setEnabled(true) == 0) { "Device refused the audio effect" }
    }

    fun apply(s: MixerState) {
        val fx = effect ?: return
        val old = applied
        val headroom = (0..1).maxOf { ch ->
            val eq = if (ch == 0) s.eqL else s.eqR
            (0 until BANDS).maxOf { bandGain(s, eq, it) }
        }.coerceAtLeast(0f)
        for (ch in 0..1) {
            val balance = if (ch == 0) 1 - s.balance.coerceAtLeast(0f) else 1 + s.balance.coerceAtMost(0f)
            val gain = (if (ch == 0) s.trimL else s.trimR) + s.master - headroom + 20 * log10(balance.coerceAtLeast(0.001f))
            fx.setInputGainbyChannel(ch, gain)
            val eq = if (ch == 0) s.eqL else s.eqR
            for (band in 0 until BANDS) {
                val value = bandGain(s, eq, band)
                if (old != null && value == bandGain(old, if (ch == 0) old.eqL else old.eqR, band)) continue
                fx.setPreEqBandByChannelIndex(ch, band, DynamicsProcessing.EqBand(true, UPPER_HZ[band], value))
            }
            fx.setMbcBandByChannelIndex(
                ch, 0,
                DynamicsProcessing.MbcBand(
                    s.compRatio > 1.05f, 20_000f, 20f, 250f, s.compRatio, s.compThreshold, 12f, -90f, 1f, 0f, 0f,
                ),
            )
            fx.setLimiterByChannelIndex(ch, limiter(s.limiter))
        }
        applied = s
    }

    private fun bandGain(s: MixerState, eq: List<Float>, band: Int) =
        if (s.bypass) 0f else eq[band] + s.bass * BASS_SHAPE.getOrElse(band) { 0f }

    private fun limiter(on: Boolean) = DynamicsProcessing.Limiter(true, on, 0, 5f, 120f, 10f, -0.5f, 0f)

    /** Meters are optional: if the device blocks the Visualizer, sound still works. */
    fun startMeters() {
        visualizer = try {
            Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS
                enabled = true
            }
        } catch (e: RuntimeException) {
            Log.w("CLOF22", "Meters unavailable", e)
            null
        }
    }

    /** Same layout as the native meters: peakL, peakR, rmsL, rmsR, reduction, 16 bands. */
    fun readMeters(out: FloatArray) {
        val v = visualizer ?: return
        runCatching {
            val level = Visualizer.MeasurementPeakRms()
            if (v.getMeasurementPeakRms(level) == Visualizer.SUCCESS) {
                out[0] = 10f.pow(level.mPeak / 2000f); out[1] = out[0] // millibels to linear
                out[2] = 10f.pow(level.mRms / 2000f); out[3] = out[2]
            }
            val fft = ByteArray(v.captureSize)
            if (v.getFft(fft) != Visualizer.SUCCESS) return
            val binHz = v.samplingRate / 1000f / v.captureSize
            val half = fft.size / 2
            for (i in 0 until 16) {
                val f = 40f * 400f.pow(i / 15f)
                val from = (f / 1.22f / binHz).toInt().coerceIn(1, half - 1)
                val to = (f * 1.22f / binHz).toInt().coerceIn(from, half - 1)
                var peak = 0f
                for (k in from..to) peak = maxOf(peak, hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat()))
                out[5 + i] = (sqrt(abs(peak) / 128f) * 0.5f).coerceAtMost(1f)
            }
        }
    }

    fun stop() {
        visualizer?.release(); visualizer = null
        effect?.release(); effect = null
        applied = null
    }

    private companion object {
        const val BANDS = 10
        val UPPER_HZ = floatArrayOf(45f, 90f, 180f, 355f, 710f, 1400f, 2800f, 5600f, 11200f, 20000f)
        val BASS_SHAPE = floatArrayOf(1f, 0.8f, 0.4f)
    }
}
