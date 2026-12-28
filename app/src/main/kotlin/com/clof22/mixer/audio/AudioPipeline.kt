package com.clof22.mixer.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.max

/**
 * capture (AudioRecord) -> native DSP -> AudioTrack, on one urgent-audio thread.
 *
 * Android capture makes a COPY: the original app keeps playing. With isolate = false you hear
 * both (fine for FX, but EQ cuts are masked). With isolate = true the copy is played on the
 * accessibility stream and the media stream is set to 0. This depends on the device: some phones
 * tie the two volumes together or silence the capture too. Always test on the target phone.
 */
class AudioPipeline(
    private val context: Context,
    private val projection: ProjectionHandler,
    private val onError: (String) -> Unit,
) {
    @Volatile private var running = false
    private var worker: Thread? = null
    private var record: AudioRecord? = null

    fun start() {
        val inFormat = format(AudioFormat.CHANNEL_IN_STEREO)
        val minIn = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, ENCODING)
        val rec = projection.createRecord(inFormat, max(minIn, BLOCK * BYTES_PER_FRAME * 4))
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord failed to initialise" }
        record = rec
        NativeDsp.reset(RATE)
        running = true
        worker = thread(name = "clof-dsp") { loop(rec) }
    }

    fun stop() {
        running = false
        runCatching { record?.stop() } // unblocks read()
        worker?.join(1000)
        worker = null
        record = null
        SourceMuter.restore(context)
    }

    private fun loop(rec: AudioRecord) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buffer = FloatArray(BLOCK * 2)
        val audio = context.getSystemService(AudioManager::class.java)
        var track: AudioTrack? = null
        var isolated = false
        var lastSound = SystemClock.elapsedRealtime()
        try {
            rec.startRecording()
            while (running) {
                val wanted = MixerController.isolate.value
                if (track == null || wanted != isolated) {
                    track?.release()
                    isolated = wanted
                    track = createTrack(isolated).also { it.play() }
                    if (isolated) SourceMuter.mute(context) else SourceMuter.restore(context)
                }
                val read = rec.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                if (read < 0) error("Capture read error $read")
                if (read == 0) continue

                val now = SystemClock.elapsedRealtime()
                if ((0 until read).any { buffer[it] != 0f } || !audio.isMusicActive) lastSound = now
                val silent = now - lastSound > 4000
                if (silent != MixerController.status.value.silent) {
                    MixerController.setStatus(EngineStatus(Link.LIVE, silent = silent))
                }

                NativeDsp.process(buffer, read / 2)
                track.write(buffer, 0, read, AudioTrack.WRITE_BLOCKING)
            }
        } catch (e: Exception) {
            Log.e("CLOF22", "Audio loop failed", e)
            if (running) Handler(Looper.getMainLooper()).post { onError("Audio error: ${e.message}") }
        } finally {
            track?.release()
            rec.release()
            SourceMuter.restore(context)
        }
    }

    private fun createTrack(isolated: Boolean): AudioTrack {
        val attributes = AudioAttributes.Builder()
            .setUsage(if (isolated) AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY else AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
            .build()
        val minOut = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, ENCODING)
        return AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format(AudioFormat.CHANNEL_OUT_STEREO))
            .setBufferSizeInBytes(max(minOut, BLOCK * BYTES_PER_FRAME * 4))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun format(mask: Int) = AudioFormat.Builder()
        .setEncoding(ENCODING).setSampleRate(RATE).setChannelMask(mask).build()

    private companion object {
        const val RATE = 48_000
        const val BLOCK = 256 // frames, about 5 ms
        const val ENCODING = AudioFormat.ENCODING_PCM_FLOAT
        const val BYTES_PER_FRAME = 8
    }
}
