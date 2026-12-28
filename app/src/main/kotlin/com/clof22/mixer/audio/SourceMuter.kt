package com.clof22.mixer.audio

import android.content.Context
import android.media.AudioManager

/**
 * Turns the media stream down so only the processed copy (played on another stream) is heard.
 * The old volume is persisted so it can be restored even if the process is killed.
 */
object SourceMuter {
    private const val KEY = "savedVolume"

    fun mute(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val prefs = PresetStore.prefs(context)
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (!prefs.contains(KEY)) prefs.edit().putInt(KEY, current).commit()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
    }

    fun restore(context: Context) {
        val prefs = PresetStore.prefs(context)
        if (!prefs.contains(KEY)) return
        context.getSystemService(AudioManager::class.java)
            .setStreamVolume(AudioManager.STREAM_MUSIC, prefs.getInt(KEY, 5), 0)
        prefs.edit().remove(KEY).apply()
    }
}
