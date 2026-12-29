package com.clof22.mixer.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.clof22.mixer.MainActivity
import com.clof22.mixer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the CLEAN EQ effect alive while the UI is closed. */
class DirectService : Service() {
    private var engine: DirectEngine? = null // meters, plus the effect in global mode
    private val sessions = LinkedHashMap<Int, DirectEngine>() // per-app mode only
    private var receiver: BroadcastReceiver? = null
    private var scope: CoroutineScope? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepTask = Runnable {
        NowPlaying.sendKey(this, KeyEvent.KEYCODE_MEDIA_PAUSE)
        shutdown("Sleep timer finished")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            null, ACTION_START -> start() // null: Android restarted the service after killing it
            ACTION_SLEEP -> sleepTimer(intent.getIntExtra(EXTRA_MINUTES, 0))
            else -> shutdown("")
        }
        return START_STICKY
    }

    private fun start() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(ID, notification())
            }
            release()
            MixerController.load(this)
            val direct = DirectEngine().also { engine = it }
            val perApp = MixerController.perApp.value
            if (perApp) listenForPlayers() else direct.start(MixerController.state.value)
            direct.startMeters()
            MixerController.meterSource = direct::readMeters
            MixerController.setStatus(
                EngineStatus(Link.LIVE, if (perApp) "Waiting for a player: close and reopen your music app" else "")
            )
            scope = CoroutineScope(Dispatchers.Main + Job()).also { scope ->
                scope.launch {
                    MixerController.state.collect {
                        runCatching {
                            direct.apply(it) // does nothing for the meter-only engine
                            sessions.values.forEach { player -> player.apply(it) }
                        }.onFailure { e -> Log.w("CLOF22", "Apply failed", e) }
                        delay(30) // each change is a system call, so limit the rate while dragging
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("CLOF22", "Clean EQ failed", e)
            shutdown("This phone rejected CLEAN EQ: ${e.message}")
        }
    }

    /** Players that support equalizers announce their audio session with these broadcasts. */
    private fun listenForPlayers() {
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val id = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                if (id <= 0) return
                sessions.remove(id)?.stop()
                if (intent.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION) {
                    // Any app can send this broadcast, so keep the number of effects bounded.
                    while (sessions.size >= 8) sessions.remove(sessions.keys.first())?.stop()
                    val player = DirectEngine()
                    runCatching { player.start(MixerController.state.value, id) }
                        .onSuccess { sessions[id] = player }
                        .onFailure { player.stop() }
                }
                MixerController.setStatus(EngineStatus(Link.LIVE, "Connected players: ${sessions.size}"))
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(this, listener, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = listener
    }

    private fun sleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepTask)
        MixerController.sleepAt.value = null
        if (engine == null) {
            stopSelf()
        } else if (minutes > 0) {
            val delayMs = minutes * 60_000L
            handler.postDelayed(sleepTask, delayMs)
            MixerController.sleepAt.value = SystemClock.elapsedRealtime() + delayMs
        }
    }

    private fun release() {
        handler.removeCallbacks(sleepTask)
        scope?.cancel(); scope = null
        receiver?.let { unregisterReceiver(it) }; receiver = null
        sessions.values.forEach { it.stop() }; sessions.clear()
        if (engine != null) {
            MixerController.meterSource = null
            MixerController.sleepAt.value = null
            engine?.stop(); engine = null
        }
    }

    private fun shutdown(message: String) {
        release()
        MixerController.setStatus(EngineStatus(Link.OFF, message))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (engine != null) MixerController.setStatus(EngineStatus())
        release()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Clean EQ", NotificationManager.IMPORTANCE_LOW)
        )
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("CLOF22 Clean EQ is on")
            .setContentIntent(PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), flags))
            .addAction(
                Notification.Action.Builder(null, "Turn off", PendingIntent.getService(this, 3, stopIntent(this), flags)).build()
            )
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "clof_direct"
        private const val ID = 23
        private const val ACTION_START = "com.clof22.mixer.DIRECT_START"
        private const val ACTION_STOP = "com.clof22.mixer.DIRECT_STOP"
        private const val ACTION_SLEEP = "com.clof22.mixer.DIRECT_SLEEP"
        private const val EXTRA_MINUTES = "minutes"

        fun startIntent(context: Context) = Intent(context, DirectService::class.java).setAction(ACTION_START)
        fun stopIntent(context: Context) = Intent(context, DirectService::class.java).setAction(ACTION_STOP)
        fun sleepIntent(context: Context, minutes: Int) =
            Intent(context, DirectService::class.java).setAction(ACTION_SLEEP).putExtra(EXTRA_MINUTES, minutes)
    }
}
