package com.clof22.mixer.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.Process

/**
 * HOW THE GLOBAL CONNECTION WORKS
 * 1. The Activity shows the system consent dialog (createScreenCaptureIntent).
 * 2. CaptureService enters the foreground with type mediaProjection (required BEFORE step 3).
 * 3. The consent result becomes a MediaProjection. A consent can be used only once (Android 14+).
 * 4. AudioPlaybackCaptureConfiguration builds an AudioRecord that receives the mix of every app
 *    playing with usage MEDIA, GAME or UNKNOWN, except this app and apps that opted out.
 * No per-app audio session ID is needed: the capture is device-wide.
 */
class ProjectionHandler(private val context: Context, private val onStopped: () -> Unit) {
    private var projection: MediaProjection? = null

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() = onStopped() // status-bar chip, screen lock (Android 15+), another capture app
    }

    fun start(resultCode: Int, data: Intent) {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        projection = checkNotNull(manager.getMediaProjection(resultCode, data)) { "Capture consent rejected" }
            .also { it.registerCallback(callback, Handler(Looper.getMainLooper())) }
    }

    /** The caller has already checked RECORD_AUDIO. */
    @SuppressLint("MissingPermission")
    fun createRecord(format: AudioFormat, bufferBytes: Int): AudioRecord {
        val config = AudioPlaybackCaptureConfiguration.Builder(checkNotNull(projection))
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid())
            .build()
        return AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setAudioPlaybackCaptureConfig(config)
            .build()
    }

    fun stop() {
        projection?.let { it.unregisterCallback(callback); it.stop() }
        projection = null
    }
}
