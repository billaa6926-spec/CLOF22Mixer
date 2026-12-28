package com.clof22.mixer.audio

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** Custom presets stored as JSON in SharedPreferences. */
object PresetStore {
    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("clof22", Context.MODE_PRIVATE)

    private fun all(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString("presets", "{}")!!) }.getOrDefault(JSONObject())

    private fun write(context: Context, json: JSONObject) =
        prefs(context).edit().putString("presets", json.toString()).apply()

    fun names(context: Context): List<String> = all(context).keys().asSequence().toList().sorted()

    fun save(context: Context, name: String, state: MixerState) =
        write(context, all(context).put(name, state.copy(preset = name).toJson()))

    fun load(context: Context, name: String): MixerState? =
        all(context).optJSONObject(name)?.let { MixerState.fromJson(it) }

    fun delete(context: Context, name: String) = write(context, all(context).apply { remove(name) })
}
