package com.clof22.mixer.audio

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import com.clof22.mixer.MainActivity
import com.clof22.mixer.R

/** Foreground service that owns the capture so audio keeps flowing when the UI is closed. */
class CaptureService : Service() {
    private var projection: ProjectionHandler? = null
    private var pipeline: AudioPipeline? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SLEEP) {
            setSleepTimer(intent.getIntExtra(EXTRA_MINUTES, 0))
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) {
            shutdown("")
            return START_NOT_STICKY
        }
        try {
            // Order matters: foreground first, then obtain the MediaProjection.
            startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            release()
            MixerController.load(this)
            val data = checkNotNull(
                @Suppress("DEPRECATION") intent.getParcelableExtra<Intent>(EXTRA_DATA)
            )
            val handler = ProjectionHandler(this) { shutdown("Capture ended by Android. Tap CONNECT again.") }
            projection = handler
            handler.start(intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED), data)
            pipeline = AudioPipeline(this, handler, ::shutdown).also { it.start() }
            MixerController.setStatus(EngineStatus(Link.LIVE))
        } catch (e: Exception) {
            Log.e("CLOF22", "Could not start capture", e)
            shutdown("Could not connect: ${e.message}")
        }
        return START_NOT_STICKY // a projection consent cannot be replayed after a restart
    }

    private fun shutdown(message: String) {
        release()
        MixerController.setStatus(EngineStatus(Link.OFF, message))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val sleepTask = Runnable {
        NowPlaying.sendKey(this, KeyEvent.KEYCODE_MEDIA_PAUSE)
        shutdown("Sleep timer finished")
    }

    private fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepTask)
        MixerController.sleepAt.value = null
        if (pipeline == null) {
            stopSelf()
        } else if (minutes > 0) {
            val delayMs = minutes * 60_000L
            handler.postDelayed(sleepTask, delayMs)
            MixerController.sleepAt.value = SystemClock.elapsedRealtime() + delayMs
        }
    }

    private fun release() {
        handler.removeCallbacks(sleepTask)
        MixerController.sleepAt.value = null
        pipeline?.stop(); pipeline = null
        projection?.stop(); projection = null
    }

    override fun onDestroy() {
        release()
        if (MixerController.status.value.link != Link.OFF) MixerController.setStatus(EngineStatus())
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Mixer engine", NotificationManager.IMPORTANCE_LOW)
        )
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, stopIntent(this), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("CLOF22 Mixer is connected")
            .setContentText("Processing device audio")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL = "clof_engine"
        private const val NOTIFICATION_ID = 22
        private const val ACTION_START = "com.clof22.mixer.START"
        private const val ACTION_STOP = "com.clof22.mixer.STOP"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val ACTION_SLEEP = "com.clof22.mixer.SLEEP"
        private const val EXTRA_MINUTES = "minutes"

        fun sleepIntent(context: Context, minutes: Int) =
            Intent(context, CaptureService::class.java).setAction(ACTION_SLEEP).putExtra(EXTRA_MINUTES, minutes)

        fun startIntent(context: Context, resultCode: Int, data: Intent) =
            Intent(context, CaptureService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_CODE, resultCode).putExtra(EXTRA_DATA, data)

        fun stopIntent(context: Context) = Intent(context, CaptureService::class.java).setAction(ACTION_STOP)
    }
}
