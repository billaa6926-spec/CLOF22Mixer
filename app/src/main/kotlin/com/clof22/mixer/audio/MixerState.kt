package com.clof22.mixer.audio

import org.json.JSONArray
import org.json.JSONObject

val BAND_NAMES = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

data class MixerState(
    val eqL: List<Float> = List(10) { 0f },
    val eqR: List<Float> = List(10) { 0f },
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
    val compRatio: Float = 1f, // 1:1 = compressor off
    val preset: String = "Flat",
    val mono: Boolean = false,
    val balance: Float = 0f,
    val width: Float = 1f,
    val bass: Float = 0f,
    val bypass: Boolean = false,
) {
    /** Order must match enum Param in dsp.h. */
    fun toParams(): FloatArray = (eqL + eqR + listOf(
        trimL, trimR, master, reverbSend, room, damping, reverbMix,
        echoSend, echoMs, feedback, echoMix, if (limiter) 1f else 0f, compThreshold, compRatio,
        if (mono) 1f else 0f, balance, width, bass, if (bypass) 1f else 0f,
    )).toFloatArray()

    fun toJson(): JSONObject = JSONObject()
        .put("eqL", JSONArray(eqL.map { it.toDouble() })).put("eqR", JSONArray(eqR.map { it.toDouble() }))
        .put("mono", mono).put("balance", balance.toDouble())
        .put("width", width.toDouble()).put("bass", bass.toDouble())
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
                return List(10) { i ->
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
                mono = o.optBoolean("mono", false), balance = num("balance", 0f, -1f, 1f),
                width = num("width", 1f, 0f, 2f), bass = num("bass", 0f, 0f, 12f),
            )
        }
    }
}

/** Built-in presets change only the EQ; trims, FX and master stay as set. */
val FACTORY_PRESETS: Map<String, List<Float>> = linkedMapOf(
    "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Bass Boost" to listOf(7f, 6f, 5f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Vocal" to listOf(-3f, -3f, -2f, 0f, 2f, 4f, 4f, 3f, 1f, 0f),
    "Rock" to listOf(5f, 4f, 2f, -1f, -2f, 0f, 2f, 3f, 4f, 4f),
    "Electronic" to listOf(6f, 5f, 2f, 0f, -2f, 0f, 1f, 2f, 4f, 5f),
    "Pop" to listOf(-1f, 0f, 2f, 3f, 3f, 1f, 0f, 0f, 1f, 2f),
    "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
    "Dangdut" to listOf(6f, 6f, 4f, 0f, -1f, 1f, 3f, 3f, 3f, 2f),
    "Podcast" to listOf(-6f, -4f, -1f, 0f, 2f, 3f, 4f, 2f, 0f, -2f),
)
