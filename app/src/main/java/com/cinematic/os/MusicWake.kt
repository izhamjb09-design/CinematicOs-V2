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
 * Play for a music app that has been quiet for long. The tablet closes such an app to save battery and its media session goes with it, or stays behind
 * without an answer. Play is then tried in three ways, each only when the one before did not start the song, and always checked at the player itself:
 *  1. the session Android still lists;
 *  2. the app's own media service, the one car displays use. Binding to it starts the app without showing it;
 *  3. the play key of a headset, sent to that app alone.
 * Only when all three fail is the app opened.
 */
object MusicWake {
    private val main = Handler(Looper.getMainLooper())
    private var browser: MediaBrowser? = null
    private var run = 0
    private fun book(c: Context) = c.getSharedPreferences("music_wake", Context.MODE_PRIVATE)

    /** The app that played last, noted when it plays. Apps inside GBox and GSpace cannot be woken from outside. */
    fun note(c: Context, pkg: String) { if (!VirtualAppBridge.isHost(pkg) && last(c) != pkg) book(c).edit().putString("last", pkg).apply() }
    fun last(c: Context): String? = book(c).getString("last", null)?.takeIf { p -> runCatching { c.packageManager.getApplicationInfo(p, 0).enabled }.getOrDefault(false) }

    private fun going(p: MediaController) = runCatching { p.playbackState?.state }.getOrNull().let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING || it == PlaybackState.STATE_CONNECTING }
    private fun plays(c: Context, pkg: String) = musicSessions(c).orEmpty().any { it.packageName == pkg && going(it) }

    fun play(context: Context, player: MediaController?, pkg: String?, open: (() -> Unit)? = null) {
        val c = context.applicationContext; val me = ++run
        val app = player?.packageName ?: pkg ?: last(c)
        if (app == null) { open?.invoke(); return }
        /** Runs [next] unless the song plays by then or another press came in between. */
        fun orElse(wait: Long, next: () -> Unit) {
            val end = android.os.SystemClock.uptimeMillis() + wait
            fun look() { if (me != run) return; if (plays(c, app)) { main.postDelayed({ if (me == run) free() }, 4000); return }
                if (android.os.SystemClock.uptimeMillis() >= end) next() else main.postDelayed(::look, 250) }
            main.postDelayed(::look, 250)
        }
        fun last() { free(); if (open != null) open() else runCatching { c.packageManager.getLaunchIntentForPackage(app)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
        fun key() { if (press(c, app)) orElse(3000) { last() } else last() }
        fun wake() { if (service(c, app)) orElse(4000) { key() } else key() }
        if (player != null && runCatching { player.transportControls.play() }.isSuccess) orElse(1800) { if (VirtualAppBridge.isHost(app)) last() else wake() }
        else if (VirtualAppBridge.isHost(app)) last() else wake()
    }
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
    private fun press(c: Context, pkg: String): Boolean {
        val to = runCatching { c.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0).firstOrNull()?.activityInfo }.getOrNull() ?: return false
        return runCatching {
            for (way in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) c.sendOrderedBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(to.packageName, to.name))
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(way, KeyEvent.KEYCODE_MEDIA_PLAY)), null)
        }.isSuccess
    }
}
