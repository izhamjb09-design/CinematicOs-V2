package com.cinematic.os

import android.content.ComponentName
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Android requires an enabled notification listener before it shares media sessions
class MediaListener : NotificationListenerService()

@Composable
fun MediaControls(apps: List<App>, selected: String, select: (String) -> Unit, open: (App) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var seek by remember { mutableStateOf<Float?>(null) }
    var menu by remember { mutableStateOf(false) }
    val factor = LocalPerf.current.updateFactor
    WhileVisible(factor) { while (true) { delay(1000L * factor); tick++ } }
    val chosen = apps.find { it.pkg == selected }
    val sessions = remember(tick) {
        runCatching {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(context, MediaListener::class.java))
        }.getOrNull()
    }
    val player = sessions?.firstOrNull { selected.isEmpty() || it.packageName == selected }
    val state = player?.playbackState
    val playing = state?.state == PlaybackState.STATE_PLAYING
    val data = player?.metadata
    val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val art: Bitmap? = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    // Shuffle and repeat work only if the music app offers them
    fun custom(word: String) = state?.customActions?.firstOrNull { it.name.toString().contains(word, true) }
    val elapsed = if (state == null) 0L else
        state.position + if (playing) ((android.os.SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L
    val position = elapsed.coerceIn(0L, maxOf(length, 0L))
    fun time(ms: Long) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(say("Music Player", "Pemain Muzik"), style = MaterialTheme.typography.headlineSmall)
        Box {
            OutlinedButton({ menu = true }) { Text(say("Music app: ", "Aplikasi muzik: ") + (chosen?.name ?: say("Any app", "Mana-mana"))) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(say("Any app", "Mana-mana")) }, { select(""); menu = false })
                apps.forEach { a -> DropdownMenuItem({ Text(a.name) }, { select(a.pkg); menu = false }) }
            }
        }
        if (chosen != null) Button({ open(chosen) }) { Text(say("Open ", "Buka ") + chosen.name) }
        if (sessions == null) {
            Text(say("To control playback, allow Notification access for Cinematic OS.", "Untuk kawal lagu, benarkan Akses notifikasi bagi Cinematic OS."))
            Button({ runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Text(tr("Allow access")) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(140.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3B2A8C), Color(0xFFB64FD8))))) {
                if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("Now playing"), style = MaterialTheme.typography.titleLarge)
                Text(data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: say("Nothing playing. Choose a song below.", "Tiada lagu dimainkan. Pilih lagu di bawah."))
                Text(data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(time(position))
                    Slider(
                        value = seek ?: position.toFloat(),
                        onValueChange = { seek = it },
                        onValueChangeFinished = { seek?.let { player?.transportControls?.seekTo(it.toLong()) }; seek = null },
                        valueRange = 0f..maxOf(length, 1L).toFloat(), enabled = length > 0, modifier = Modifier.weight(1f))
                    Text(time(maxOf(length, 0L)))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            @Composable
            fun control(symbol: String, label: String, enabled: Boolean, big: Boolean = false, click: () -> Unit) {
                val modifier = Modifier.size(if (big) 80.dp else 56.dp).semantics { contentDescription = label }
                if (big) FilledTonalButton(click, modifier, enabled, CircleShape, contentPadding = PaddingValues(0.dp)) { LineIcon(symbol, size = 30.dp) }
                else TextButton(click, modifier, enabled, CircleShape, contentPadding = PaddingValues(0.dp)) { LineIcon(symbol, size = 24.dp) }
            }
            val shuffle = custom("shuffle")
            val repeat = custom("repeat")
            control("shuffle", tr("Shuffle"), shuffle != null) { shuffle?.let { player?.transportControls?.sendCustomAction(it, null) } }
            control("prev", tr("Previous"), player != null) { player?.transportControls?.skipToPrevious() }
            control(if (playing) "pause" else "play", if (playing) tr("Pause") else tr("Play"), player != null, true) {
                if (playing) player?.transportControls?.pause() else player?.transportControls?.play()
            }
            control("next", tr("Next"), player != null) { player?.transportControls?.skipToNext() }
            control("repeat", tr("Repeat"), repeat != null) { repeat?.let { player?.transportControls?.sendCustomAction(it, null) } }
        }
    }
}
