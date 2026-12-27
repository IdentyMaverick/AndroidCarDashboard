package com.cardashboard.tablet

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent

data class NowPlaying(
    val title: String?,
    val artist: String?,
    val playing: Boolean,
    val hasSessionAccess: Boolean
)

class MusicControls(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun send(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun playPause() = send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun next() = send(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous() = send(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun readNowPlaying(): NowPlaying {
        val listener = ComponentName(context, MediaNotificationListener::class.java)
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        return try {
            val sessions: List<MediaController> = manager.getActiveSessions(listener)
            val active = sessions.firstOrNull { controller ->
                val state = controller.playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            } ?: sessions.firstOrNull()
            val meta = active?.metadata
            val title = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            val artist = meta?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            val playing = active?.playbackState?.state == PlaybackState.STATE_PLAYING
            NowPlaying(title, artist, playing, hasSessionAccess = true)
        } catch (_: SecurityException) {
            NowPlaying(null, null, audioManager.isMusicActive, hasSessionAccess = false)
        }
    }
}
