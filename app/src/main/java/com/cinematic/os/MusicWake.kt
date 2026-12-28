package com.cinematic.os

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/**
 * Play for a music app that has been quiet for long. The tablet freezes or closes such an app to save battery and its media session goes with it, or stays
 * behind without an answer. Play is then tried in several ways, each only when the one before did not start the song, and always checked at the player itself:
 *  1. the session Android still lists. One that only keeps loading, because its stream has run out meanwhile, is told its place again;
 *  2. the play key through Android itself, which knows who played last and wakes that app. It reaches players inside GBox and GSpace too;
 *  3. the app's own media service, the one car displays use. Binding to it starts the app without showing it;
 *  4. the play key of a headset, sent to that app alone.
 * Only when all of them fail is the app opened, and as soon as its player answers it is asked to play once more.
 */
object MusicWake {
    private val main = Handler(Looper.getMainLooper())
    private var browser: MediaBrowser? = null
    private var run = 0
    private fun book(c: Context) = c.getSharedPreferences("music_wake", Context.MODE_PRIVATE)

    /** The app that played last, noted when it plays. For a player inside GBox or GSpace that is the container. */
    fun note(c: Context, pkg: String) { if (last(c) != pkg) book(c).edit().putString("last", pkg).apply() }
    fun last(c: Context): String? = book(c).getString("last", null)?.takeIf { p -> runCatching { c.packageManager.getApplicationInfo(p, 0).enabled }.getOrDefault(false) }
    /** The entry of the launcher that played last, so that the Music tab still knows it once its session is gone. */
    fun entry(c: Context, key: String) { if (entry(c) != key) book(c).edit().putString("entry", key).apply() }
    fun entry(c: Context): String? = book(c).getString("entry", null)

    private fun state(p: MediaController) = runCatching { p.playbackState?.state }.getOrNull()
    private fun loads(p: MediaController) = state(p).let { it == PlaybackState.STATE_BUFFERING || it == PlaybackState.STATE_CONNECTING }
    private fun of(c: Context, app: String) = musicSessions(c).orEmpty().filter { it.packageName == app || runCatching { VirtualAppBridge.belongs(it.packageName, app) }.getOrDefault(false) }
    private fun plays(c: Context, app: String) = of(c, app).any { state(it) == PlaybackState.STATE_PLAYING }

    fun play(context: Context, player: MediaController?, pkg: String?, open: (() -> Unit)? = null) {
        val c = context.applicationContext; val me = ++run
        val app = player?.packageName ?: pkg ?: last(c)
        if (app == null) { open?.invoke(); return }
        val held = VirtualAppBridge.isHost(app); val before = musicSessions(c).orEmpty().filter { state(it) == PlaybackState.STATE_PLAYING }.map { it.sessionToken }
        /** Runs [next] unless the song plays by then or another press came in between. A player that is loading gets [LOAD] in all, and halfway its place once more. */
        fun orElse(wait: Long, next: () -> Unit) {
            val start = android.os.SystemClock.uptimeMillis(); var told = false
            fun look() { if (me != run) return; if (plays(c, app)) { main.postDelayed({ if (me == run) free() }, 4000); return }
                val gone = android.os.SystemClock.uptimeMillis() - start; val slow = of(c, app).firstOrNull(::loads)
                if (slow != null && !told && gone >= LOAD / 2) { told = true; runCatching { slow.transportControls.run { pause(); seekTo((slow.playbackState?.position ?: 0L).coerceAtLeast(0L)); play() } } }
                if (gone >= (if (slow != null) LOAD else wait)) next() else main.postDelayed(::look, 250) }
            main.postDelayed(::look, 250)
        }
        /** The app is in front now. Its player often comes back paused, so play is said again until it answers. */
        fun again(left: Int, idle: Int) { if (me != run || left <= 0 || plays(c, app)) return
            val p = of(c, app).firstOrNull(); val ask = p != null && !loads(p) && idle <= 0
            if (ask) runCatching { p!!.transportControls.play() }
            main.postDelayed({ again(left - 1, if (ask) 4 else idle - 1) }, 600) }
        fun last() { free(); if (open != null) open() else runCatching { c.packageManager.getLaunchIntentForPackage(app)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }; main.postDelayed({ again(33, 0) }, 1200) }
        fun key() { if (press(c, app)) orElse(2500) { last() } else last() }
        fun wake() { if (held) last() else if (service(c, app)) orElse(3500) { key() } else key() }
        /** Only when this app was the last to play: Android sends the key to whoever that was. */
        fun system() { if (last(c) != app && !(last(c)?.let { runCatching { VirtualAppBridge.belongs(it, app) }.getOrDefault(false) } ?: false) || !press(c)) { wake(); return }
            orElse(2200) { musicSessions(c).orEmpty().firstOrNull { state(it) == PlaybackState.STATE_PLAYING && it.sessionToken !in before && it.packageName != app }?.let { runCatching { it.transportControls.pause() } }; wake() } }
        if (player != null && runCatching { player.transportControls.play() }.isSuccess) orElse(1500) { system() } else system()
    }
    private const val LOAD = 9000L
    /** Pause also ends a wake that is still on its way. */
    fun pause(player: MediaController?) { run++; free(); runCatching { player?.transportControls?.pause() } }
    private fun free() { runCatching { browser?.disconnect() }; browser = null }

    private fun service(c: Context, pkg: String): Boolean {
        val s = runCatching { c.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).firstOrNull()?.serviceInfo }.getOrNull() ?: return false
        free(); val me = run
        return runCatching {
            browser = MediaBrowser(c, ComponentName(s.packageName, s.name), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() { if (me == run) runCatching { MediaController(c, browser!!.sessionToken).transportControls.play() } }
                // An app may refuse strangers. It is awake by now, so orElse goes on to the key
                override fun onConnectionFailed() {}
            }, null).also { it.connect() }
        }.isSuccess
    }
    private fun press(c: Context) = runCatching { val a = c.getSystemService(android.media.AudioManager::class.java); val t = android.os.SystemClock.uptimeMillis()
        for (way in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) a.dispatchMediaKeyEvent(KeyEvent(t, t, way, KeyEvent.KEYCODE_MEDIA_PLAY, 0)) }.isSuccess
    private fun press(c: Context, pkg: String): Boolean {
        val to = runCatching { c.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0).firstOrNull()?.activityInfo }.getOrNull() ?: return false
        return runCatching {
            for (way in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.sendOrderedBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(to.packageName, to.name))
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(way, KeyEvent.KEYCODE_MEDIA_PLAY)), null)
        }.isSuccess
    }
}
