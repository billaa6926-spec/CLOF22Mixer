package com.clof22.mixer.audio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

enum class Link { OFF, CONNECTING, LIVE }

data class EngineStatus(val link: Link = Link.OFF, val message: String = "", val silent: Boolean = false)

/**
 * Single source of truth shared by the UI (through MixerViewModel) and CaptureService.
 * It outlives the Activity, so sound settings survive while the service runs in the background.
 */
object MixerController {
    private val _state = MutableStateFlow(MixerState())
    val state = _state.asStateFlow()
    private val _status = MutableStateFlow(EngineStatus())
    val status = _status.asStateFlow()
    private val _isolate = MutableStateFlow(false)
    /** "Mute source" mode, see AudioPipeline. */
    val isolate = _isolate.asStateFlow()

    /** elapsedRealtime() at which the sleep timer fires, or null. Owned by CaptureService. */
    val sleepAt = MutableStateFlow<Long?>(null)

    private val _direct = MutableStateFlow(true)
    /** true = CLEAN EQ (DirectService), false = FX CAPTURE (CaptureService). */
    val direct = _direct.asStateFlow()

    fun setDirect(context: Context, on: Boolean) {
        _direct.value = on
        PresetStore.prefs(context).edit().putBoolean("direct", on).apply()
    }

    private val _perApp = MutableStateFlow(false)
    /** CLEAN EQ attaches to each player's session instead of the global mix. */
    val perApp = _perApp.asStateFlow()

    fun setPerApp(context: Context, on: Boolean) {
        _perApp.value = on
        PresetStore.prefs(context).edit().putBoolean("perApp", on).apply()
    }

    /** Set by DirectService; when null the native meters are used. */
    @Volatile var meterSource: ((FloatArray) -> Unit)? = null

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = PresetStore.prefs(context)
        _isolate.value = prefs.getBoolean("isolate", false)
        _direct.value = prefs.getBoolean("direct", true)
        _perApp.value = prefs.getBoolean("perApp", false)
        val saved = prefs.getString("last", null)
        _state.value = saved?.let { runCatching { MixerState.fromJson(JSONObject(it)) }.getOrNull() } ?: MixerState()
        NativeDsp.setParams(_state.value.toParams())
    }

    fun save(context: Context) {
        PresetStore.prefs(context).edit().putString("last", _state.value.toJson().toString()).apply()
    }

    fun update(change: (MixerState) -> MixerState) {
        _state.update(change)
        NativeDsp.setParams(_state.value.toParams())
    }

    fun setEq(right: Boolean, band: Int, db: Float) = update { s ->
        fun List<Float>.with() = toMutableList().also { it[band] = db }
        s.copy(
            eqL = if (!right || s.linked) s.eqL.with() else s.eqL,
            eqR = if (right || s.linked) s.eqR.with() else s.eqR,
            preset = "Custom",
        )
    }

    fun setIsolate(context: Context, on: Boolean) {
        _isolate.value = on
        PresetStore.prefs(context).edit().putBoolean("isolate", on).apply()
    }

    fun setStatus(status: EngineStatus) { _status.value = status }
}
