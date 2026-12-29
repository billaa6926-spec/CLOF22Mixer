package com.clof22.mixer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clof22.mixer.audio.CaptureService
import com.clof22.mixer.audio.DirectService
import com.clof22.mixer.audio.MixerController
import com.clof22.mixer.audio.MixerState
import com.clof22.mixer.audio.NativeDsp
import com.clof22.mixer.audio.NowPlaying
import com.clof22.mixer.audio.PresetStore
import com.clof22.mixer.audio.FACTORY_PRESETS
import com.clof22.mixer.audio.Link
import com.clof22.mixer.ui.Skin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class Meters(val values: FloatArray = FloatArray(NativeDsp.METERS))

class MixerViewModel(app: Application) : AndroidViewModel(app) {
    private val context = app.applicationContext

    init { MixerController.load(context) }

    val state = MixerController.state
    val status = MixerController.status
    val isolate = MixerController.isolate
    val direct = MixerController.direct
    val perApp = MixerController.perApp

    fun setPerApp(on: Boolean) {
        if (status.value.link == Link.OFF) MixerController.setPerApp(context, on)
    }

    /** The mode can only be changed while disconnected. */
    fun setDirect(on: Boolean) {
        if (status.value.link == Link.OFF) MixerController.setDirect(context, on)
    }
    val sleepAt = MixerController.sleepAt.asStateFlow()

    fun setSleepTimer(minutes: Int) {
        context.startService(
            if (direct.value) DirectService.sleepIntent(context, minutes)
            else CaptureService.sleepIntent(context, minutes)
        )
    }

    /** About 30 fps, only while the UI is collecting. */
    val meters = flow {
        while (true) {
            val values = FloatArray(NativeDsp.METERS)
            if (MixerController.status.value.link == Link.LIVE) {
                MixerController.meterSource?.invoke(values) ?: NativeDsp.getMeters(values)
            }
            emit(Meters(values))
            delay(33)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), Meters())

    val playingApp = flow {
        while (true) { emit(NowPlaying.appName(context)); delay(1500) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val _presets = MutableStateFlow(PresetStore.names(context))
    val customPresets = _presets.asStateFlow()

    private val _skin = MutableStateFlow(
        PresetStore.prefs(context).getString("skin", null)
            ?.let { name -> Skin.entries.firstOrNull { it.name == name } }
    )
    /** null = default (Blue Moonlight). */
    val skin = _skin.asStateFlow()

    fun setSkin(skin: Skin?) {
        _skin.value = skin
        PresetStore.prefs(context).edit().putString("skin", skin?.name).apply()
    }

    fun update(change: (MixerState) -> MixerState) = MixerController.update(change)
    fun setEq(right: Boolean, band: Int, db: Float) = MixerController.setEq(right, band, db)
    fun setIsolate(on: Boolean) = MixerController.setIsolate(context, on)

    fun applyFactory(name: String) {
        val gains = FACTORY_PRESETS[name] ?: return
        update { it.copy(eqL = gains, eqR = gains, preset = name) }
    }

    fun savePreset(name: String) {
        val clean = name.trim().take(30)
        if (clean.isEmpty()) return
        PresetStore.save(context, clean, state.value)
        _presets.value = PresetStore.names(context)
        update { it.copy(preset = clean) }
    }

    fun loadPreset(name: String) {
        PresetStore.load(context, name)?.let { loaded -> update { loaded } }
    }

    fun deletePreset(name: String) {
        PresetStore.delete(context, name)
        _presets.value = PresetStore.names(context)
    }
}
