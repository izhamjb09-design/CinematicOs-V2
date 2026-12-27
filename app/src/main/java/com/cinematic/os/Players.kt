package com.cinematic.os

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One album picture. [id] stays the same as long as it shows the same thing, also when the player hands over a new or sharper copy. */
class Art(val id: Int, var picture: Bitmap, val print: IntArray)

/**
 * Android gives a new copy of the album picture with every reading of a player. Compared by what they show, all those copies are one picture again:
 * nothing is faded or prepared anew, and the copies can be thrown away.
 */
object Arts {
    private val kept = ArrayDeque<Art>()
    private var next = 1

    fun of(picture: Bitmap?): Art? {
        if (picture == null || picture.isRecycled || picture.width < 2 || picture.height < 2) return null
        kept.firstOrNull { it.picture === picture }?.let { return it }
        val print = runCatching { print(picture) }.getOrNull() ?: return Art(next++, picture, IntArray(0))
        val old = kept.firstOrNull { samePrint(it.print, print) }
        if (old != null) { if (picture.width > old.picture.width * 1.2f) old.picture = picture; return old }
        return Art(next++, picture, print).also { kept.addFirst(it); if (kept.size > 4) kept.removeLast() }
    }
    /** Keeps only the newest one. */
    fun trim() { while (kept.size > 1) kept.removeLast() }

    /** The mean colours of an 8 by 8 field, each from nine points. */
    private fun print(b: Bitmap): IntArray {
        val s = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
        val n = 24
        return IntArray(64 * 3).also { out ->
            for (y in 0 until n) for (x in 0 until n) {
                val p = s.getPixel((x * 2 + 1) * s.width / (n * 2), (y * 2 + 1) * s.height / (n * 2)); val i = (y / 3 * 8 + x / 3) * 3
                out[i] += p shr 16 and 255; out[i + 1] += p shr 8 and 255; out[i + 2] += p and 255
            }
            for (i in out.indices) out[i] /= 9
        }
    }
}
/** Two prints of the same picture differ a little when one copy is smaller or was compressed again. */
fun samePrint(a: IntArray, b: IntArray): Boolean {
    if (a.isEmpty() || a.size != b.size) return false
    var sum = 0; for (i in a.indices) sum += abs(a[i] - b[i])
    return sum <= a.size * 9
}

/**
 * The music players of the tablet, listened to instead of asked. Each one reports when its song, state or queue changes; only then is it read, once,
 * for every part of the launcher together. Nothing is registered while no part of the launcher shows music.
 */
object Players {
    class Told(val player: MediaController) {
        var data: MediaMetadata? = null; var state: PlaybackState? = null; var queue: List<MediaSession.QueueItem> = emptyList()
        /** The picture to show. The last song's one stays until the new song's one arrives, at most [LATE] milliseconds. */
        var art: Art? = null
        var title: String? = null
        internal var call: MediaController.Callback? = null
        val playing get() = state?.state == PlaybackState.STATE_PLAYING
    }
    private const val LATE = 1500L

    /** Goes up when something about a player changed. */
    var sign by mutableIntStateOf(0)
        private set
    private var told: List<Told> = emptyList()
    private var allowed = true
    /** The one that plays comes first. Null without notification access. */
    val list: List<Told>? get() = if (allowed) told.sortedByDescending { it.playing } else null

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var users = 0
    private var sessions: MediaSessionManager.OnActiveSessionsChangedListener? = null
    // Several signs of one change arrive together and are passed on as one
    private var posted = false
    private fun soon() { if (!posted) { posted = true; main.postDelayed({ posted = false; sign++ }, 30) } }

    fun hold(c: Context) { app = c.applicationContext; users++; if (users == 1) { told.forEach { read(it) }; check() } }
    fun release() { users = (users - 1).coerceAtLeast(0); if (users == 0) stop() }
    /** A first reading for a panel that is just opening. */
    fun look(c: Context) { app = c.applicationContext; if (users == 0) { told.forEach { read(it) }; check() } }

    /** Reads which players there are. The states are read as well, in case a report was missed. */
    fun check() {
        val c = app ?: return
        val now = musicSessions(c)
        if ((now != null) != allowed) { allowed = now != null; soon() }
        if (now == null) { told.forEach(::drop); told = emptyList(); return }
        if (users > 0 && sessions == null) {
            val l = MediaSessionManager.OnActiveSessionsChangedListener { check() }
            if (runCatching { manager(c).addOnActiveSessionsChangedListener(l, ComponentName(c, MediaListener::class.java), main) }.isSuccess) sessions = l
        }
        val before = told
        val fresh = now.distinctBy { it.sessionToken }.map { m -> before.find { it.player.sessionToken == m.sessionToken } ?: Told(m).also(::read) }
        before.filter { it !in fresh }.forEach(::drop)
        fresh.forEach { t ->
            if (users > 0 && t.call == null) watch(t)
            val s = runCatching { t.player.playbackState }.getOrNull()
            if (s?.state != t.state?.state || s?.position != t.state?.position) { t.state = s; soon() }
        }
        if (fresh.size != before.size || fresh.any { it !in before }) { told = fresh; soon() }
    }
    private fun manager(c: Context) = c.getSystemService(MediaSessionManager::class.java)
    private fun stop() {
        sessions?.let { l -> app?.let { c -> runCatching { manager(c).removeOnActiveSessionsChangedListener(l) } } }; sessions = null
        told.forEach(::drop)
    }
    private fun drop(t: Told) { t.call?.let { runCatching { t.player.unregisterCallback(it) } }; t.call = null }
    private fun watch(t: Told) {
        val call = object : MediaController.Callback() {
            override fun onMetadataChanged(data: MediaMetadata?) { song(t, data); soon() }
            override fun onPlaybackStateChanged(state: PlaybackState?) { t.state = state; if (t.playing) app?.let { MusicWake.note(it, t.player.packageName) }; soon() }
            override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) { t.queue = queue.orEmpty(); soon() }
            override fun onSessionDestroyed() = check()
        }
        t.call = call
        runCatching { t.player.registerCallback(call, main) }
    }
    private fun read(t: Told) {
        song(t, runCatching { t.player.metadata }.getOrNull())
        t.state = runCatching { t.player.playbackState }.getOrNull()
        t.queue = runCatching { t.player.queue }.getOrNull().orEmpty()
        if (t.playing) app?.let { MusicWake.note(it, t.player.packageName) }
    }
    private fun song(t: Told, data: MediaMetadata?) {
        val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val art = Arts.of(data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART))
        val same = title == t.title
        t.data = data; t.title = title
        if (art != null) t.art = art
        else if (title == null) t.art = null
        // Players often send the name first and the picture a moment later, or leave the picture out of an update
        else if (!same && t.art != null) main.postDelayed({ if (t.data === data) { t.art = null; soon() } }, LATE)
    }
}

/** The players as they are now, and again whenever one of them reports something. */
@Composable
fun rememberPlayers(): List<Players.Told>? {
    val context = LocalContext.current
    remember { Players.look(context); true }
    WhileVisible(Unit) {
        Players.hold(context)
        try { coroutineScope {
            // Players that only a notification points to, and the access itself
            launch { snapshotFlow { MediaListener.active to MediaListener.service }.collect { Players.check() } }
            while (true) { delay(20_000); Players.check() }
        } } finally { Players.release() }
    }
    Players.sign
    return Players.list
}

/**
 * The new content fades in over the old one, which stays whole until it is covered. In an ordinary cross-fade both are half clear in the middle, so the
 * ground shines through for a moment, and that is what looks like a blink.
 */
@Composable
fun <T> FadeOver(target: T, millis: Int, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val pages = remember { mutableStateListOf(FadePage(target, 1f)) }
    LaunchedEffect(target) {
        if (pages.last().item != target) {
            // One that was still on its way stays below, as clear as it was
            pages.removeAll { it.item == target }
            pages.add(FadePage(target, 0f))
            if (pages.size > 4) pages.removeAt(0)
        }
        pages.last().fade.animateTo(1f, tween(millis))
        while (pages.size > 1) pages.removeAt(0)
    }
    Box(modifier) { pages.forEach { page -> key(page) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = page.fade.value }) { content(page.item) } } } }
}
private class FadePage<T>(val item: T, first: Float) { val fade = Animatable(first) }
