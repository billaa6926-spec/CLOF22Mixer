package com.clof22.mixer.audio

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

/** Empty listener: enabling it grants access to the active media sessions. */
class NowPlayingListener : NotificationListenerService()

object NowPlaying {
    /** Name of the playing app, or null when notification access is not granted. */
    fun appName(context: Context): String? = try {
        val sessions = context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(ComponentName(context, NowPlayingListener::class.java))
        val active = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull()
        if (active == null) "No player" else {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(active.packageName, 0)).toString()
        }
    } catch (e: SecurityException) {
        null
    } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
        "Unknown app"
    }

    /** Transport buttons act on whichever app currently holds the media session. */
    fun sendKey(context: Context, keyCode: Int) {
        val audio = context.getSystemService(AudioManager::class.java)
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
