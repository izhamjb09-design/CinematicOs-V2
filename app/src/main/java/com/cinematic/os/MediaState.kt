package com.cinematic.os

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** What is playing now, for the Control Center and the notification shade. Every value comes from the player itself. */
class Playing(val player: MediaController?, val said: NoteMedia?, val title: String?, val artist: String?, val art: Bitmap?, val length: Long, val position: Long, val running: Boolean) {
    val any get() = player != null || said != null
    val part get() = if (length > 0) (position / length.toFloat()).coerceIn(0f, 1f) else 0f
}

/** Reads the sessions again whenever the caller is drawn again. Null access simply gives an empty result. */
@Composable
fun rememberPlaying(): Playing {
    val sessions = musicSessions(LocalContext.current)
    val player = sessions?.firstOrNull()
    // An app that shares only its notification still shows its title, picture and own buttons
    val said = if (player == null) rememberNoteMedia(sessions, "") else null
    val data = player?.metadata
    val state = player?.playbackState
    val running = state?.state == PlaybackState.STATE_PLAYING
    val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val position = if (state == null) 0L else (state.position + if (running) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L).coerceIn(0L, maxOf(length, 0L))
    return Playing(player, said, data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: said?.title, data?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: said?.text,
        data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: said?.art, length, position, running)
}
