package com.clof22.mixer.audio

import org.json.JSONArray
import org.json.JSONObject

val BAND_NAMES = listOf("SUB", "LOW", "MID-LOW", "MID-HIGH", "HIGH")

data class MixerState(
    val eqL: List<Float> = List(5) { 0f },
    val eqR: List<Float> = List(5) { 0f },
    val linked: Boolean = true,
    val trimL: Float = 0f,
    val trimR: Float = 0f,
    val master: Float = 0f,
    val reverbSend: Float = 1f,
    val room: Float = 0.5f,
    val damping: Float = 0.5f,
    val reverbMix: Float = 0f,
    val echoSend: Float = 1f,
    val echoMs: Float = 300f,
    val feedback: Float = 0.35f,
    val echoMix: Float = 0f,
    val limiter: Boolean = true,
    val compThreshold: Float = -12f,
    val compRatio: Float = 2f,
    val preset: String = "Flat",
) {
    /** Order must match enum Param in dsp.h. */
    fun toParams(): FloatArray = (eqL + eqR + listOf(
        trimL, trimR, master, reverbSend, room, damping, reverbMix,
        echoSend, echoMs, feedback, echoMix, if (limiter) 1f else 0f, compThreshold, compRatio,
    )).toFloatArray()

    fun toJson(): JSONObject = JSONObject()
        .put("eqL", JSONArray(eqL.map { it.toDouble() })).put("eqR", JSONArray(eqR.map { it.toDouble() }))
        .put("linked", linked).put("limiter", limiter).put("preset", preset)
        .put("trimL", trimL.toDouble()).put("trimR", trimR.toDouble()).put("master", master.toDouble())
        .put("reverbSend", reverbSend.toDouble()).put("room", room.toDouble())
        .put("damping", damping.toDouble()).put("reverbMix", reverbMix.toDouble())
        .put("echoSend", echoSend.toDouble()).put("echoMs", echoMs.toDouble())
        .put("feedback", feedback.toDouble()).put("echoMix", echoMix.toDouble())
        .put("compThreshold", compThreshold.toDouble()).put("compRatio", compRatio.toDouble())

    companion object {
        /** Tolerant and range-checked: imported files are untrusted input. */
        fun fromJson(o: JSONObject): MixerState {
            val d = MixerState()
            fun num(k: String, def: Float, lo: Float, hi: Float): Float {
                val v = o.optDouble(k, def.toDouble()).toFloat()
                return if (v.isFinite()) v.coerceIn(lo, hi) else def
            }
            fun bands(k: String): List<Float> {
                val a = o.optJSONArray(k)
                return List(5) { i ->
                    val v = a?.optDouble(i, 0.0)?.toFloat() ?: 0f
                    if (v.isFinite()) v.coerceIn(-12f, 12f) else 0f
                }
            }
            return MixerState(
                eqL = bands("eqL"), eqR = bands("eqR"),
                linked = o.optBoolean("linked", true),
                trimL = num("trimL", 0f, -12f, 12f), trimR = num("trimR", 0f, -12f, 12f),
                master = num("master", 0f, -12f, 12f),
                reverbSend = num("reverbSend", d.reverbSend, 0f, 1f), room = num("room", d.room, 0f, 1f),
                damping = num("damping", d.damping, 0f, 1f), reverbMix = num("reverbMix", 0f, 0f, 1f),
                echoSend = num("echoSend", d.echoSend, 0f, 1f), echoMs = num("echoMs", d.echoMs, 20f, 1500f),
                feedback = num("feedback", d.feedback, 0f, 0.9f), echoMix = num("echoMix", 0f, 0f, 1f),
                limiter = o.optBoolean("limiter", true),
                compThreshold = num("compThreshold", d.compThreshold, -36f, 0f),
                compRatio = num("compRatio", d.compRatio, 1f, 10f),
                preset = o.optString("preset", "Custom").take(30),
            )
        }
    }
}

/** Built-in presets change only the EQ; trims, FX and master stay as set. */
val FACTORY_PRESETS: Map<String, List<Float>> = linkedMapOf(
    "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
    "Bass Boost" to listOf(7f, 5f, 1f, 0f, 0f),
    "Vocal" to listOf(-3f, -2f, 1f, 4f, 2f),
    "Rock" to listOf(4f, 2f, -2f, 1f, 4f),
    "Electronic" to listOf(6f, 3f, -2f, 0f, 4f),
)
