package com.cinematic.os

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * What was watched in YouTube Kids: the title, channel and picture the app itself shares with Android's media controls. Nothing else is
 * read, nothing leaves the tablet, and the video itself cannot be shown here because Android gives no app another app's picture.
 *
 * Inside GBox and GSpace every app shares under the container's name. So it only listens from the moment YouTube Kids is opened from this
 * launcher until the launcher is back, and leaves out whatever was already playing before.
 */
object KidsSeen {
    class Clip(val title: String, val channel: String, val art: String, val time: Long) { val key get() = "$title|$channel" }
    var list by mutableStateOf<List<Clip>>(emptyList()); private set
    /** The person's choice in the parent's settings. */
    var on by mutableStateOf(true); private set
    /** The entry that stands for YouTube Kids, set by the launcher. */
    var target = ""

    private var ready = false
    private var from = 0L
    private var owner = ""
    private val before = HashSet<Any>()
    private val own = HashSet<Any>()
    private val watched = HashMap<Any, Pair<MediaController, MediaController.Callback>>()
    private var sessions: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val main = Handler(Looper.getMainLooper())
    private fun file(c: Context) = c.getSharedPreferences("kidsseen", Context.MODE_PRIVATE)
    private fun folder(c: Context) = File(c.filesDir, "kidsseen").apply { mkdirs() }

    fun open(c: Context) {
        if (ready) return
        ready = true
        on = file(c).getBoolean("on", true)
        list = runCatching { val a = JSONArray(file(c).getString("list", "[]")); List(a.length()) { a.getJSONObject(it) }.map { Clip(it.getString("t"), it.getString("c"), it.getString("a"), it.getLong("d")) } }.getOrDefault(emptyList())
    }
    private fun save(c: Context) = file(c).edit().putString("list", JSONArray(list.map { JSONObject().put("t", it.title).put("c", it.channel).put("a", it.art).put("d", it.time) }).toString()).apply()
    fun keep(c: Context, value: Boolean) { on = value; file(c).edit().putBoolean("on", value).apply() }
    fun clear(c: Context) { list = emptyList(); file(c).edit().remove("list").apply(); folder(c).listFiles()?.forEach { it.delete() } }

    private fun manager(c: Context) = c.getSystemService(MediaSessionManager::class.java)
    private fun active(c: Context): List<MediaController> {
        val known = runCatching { manager(c).getActiveSessions(ComponentName(c, MediaListener::class.java)) }.getOrNull().orEmpty()
        return (known + runCatching { noteSessions(c, known) }.getOrDefault(emptyList())).filter { it.packageName == owner || VirtualAppBridge.isHost(owner) && VirtualAppBridge.mainOf(it.packageName) == VirtualAppBridge.mainOf(owner) }
    }

    /** [key] was just opened. Only YouTube Kids is followed. */
    fun start(context: Context, key: String) {
        val c = context.applicationContext
        stop(c, false)
        open(c)
        if (!on || MediaListener.service == null || key.isEmpty() || key != target && key != YT_KIDS) return
        owner = ownerOf(key); from = System.currentTimeMillis()
        before.clear(); if (VirtualAppBridge.isHost(owner)) active(c).map { it.sessionToken }.filterTo(before) { it !in own }
        val l = MediaSessionManager.OnActiveSessionsChangedListener { look(c) }
        sessions = l
        runCatching { manager(c).addOnActiveSessionsChangedListener(l, ComponentName(c, MediaListener::class.java), main) }
        look(c)
    }

    /** Called when sessions or media notifications change while YouTube Kids is open. */
    fun look(c: Context) {
        if (from == 0L) return
        active(c).filter { it.sessionToken !in before }.forEach { m ->
            own += m.sessionToken
            if (m.sessionToken !in watched) {
                val call = object : MediaController.Callback() { override fun onMetadataChanged(data: MediaMetadata?) = read(c, data) }
                watched[m.sessionToken] = m to call
                runCatching { m.registerCallback(call, main) }
            }
            read(c, m.metadata)
        }
        // A player that shares only its notification
        if (watched.isEmpty()) hostNotes().filter { it.postTime >= from && VirtualAppBridge.mainOf(it.packageName) == VirtualAppBridge.mainOf(owner) }.forEach { n ->
            val x = n.notification.extras
            add(c, x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), x.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(), runCatching { n.notification.getLargeIcon()?.loadDrawable(c)?.toBitmap() }.getOrNull())
        }
    }
    private fun read(c: Context, data: MediaMetadata?) {
        val m = data ?: return
        add(c, m.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(), m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
    }
    private fun add(c: Context, title: String, channel: String, picture: Bitmap?) {
        if (title.isBlank() || title.equals("YouTube Kids", true)) return
        val key = "$title|$channel"
        val old = list.find { it.key == key }
        val art = if (old != null && old.art.isNotEmpty() || picture == null) old?.art.orEmpty() else MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".jpg"
        if (old != null && old === list.firstOrNull() && old.art == art) return
        list = (listOf(Clip(title.trim(), channel.trim(), art, System.currentTimeMillis())) + list.filter { it.key != key }).take(20)
        save(c)
        val keepOnly = list.map { it.art }.toSet()
        thread {
            if (picture != null && art.isNotEmpty() && old?.art != art) runCatching {
                val w = minOf(picture.width, 960)
                val small = if (w == picture.width) picture else Bitmap.createScaledBitmap(picture, w, picture.height * w / picture.width, true)
                val f = File(folder(c), "$art.part"); f.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }; f.renameTo(File(folder(c), art))
                main.post { list = list.toList() }
            }
            folder(c).listFiles()?.filter { it.name !in keepOnly && !it.name.endsWith(".part") }?.forEach { it.delete() }
        }
    }
    fun picture(c: Context, clip: Clip): File? = if (clip.art.isEmpty()) null else File(folder(c), clip.art).takeIf { it.exists() }

    /** The launcher is in front. A container passes through several windows while it opens, so it counts only when the launcher stays there. */
    fun back(context: Context, inFront: () -> Boolean) {
        if (from == 0L) return
        val c = context.applicationContext
        main.postDelayed({ if (inFront()) stop(c) }, 1500)
    }

    /** The launcher is in front again: one last look, then nothing is followed any more. */
    fun stop(c: Context, last: Boolean = true) {
        if (from == 0L) return
        if (last) look(c)
        from = 0L
        sessions?.let { l -> runCatching { manager(c).removeOnActiveSessionsChangedListener(l) } }; sessions = null
        watched.values.forEach { (m, call) -> runCatching { m.unregisterCallback(call) } }; watched.clear()
    }
}
