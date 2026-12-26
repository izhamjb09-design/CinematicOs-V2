package com.cinematic.os

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val CLOCK = Regex("(?<![\\d:])(?:(\\d{1,2}):)?(\\d{1,2}):([0-5]\\d)(?![\\d:])")
/** A time written in a text, such as "Artist • 3:45", in milliseconds. */
fun writtenLength(text: String): Long? = CLOCK.findAll(text).lastOrNull()?.groupValues?.let { (_, h, m, s) -> ((h.toLongOrNull() ?: 0L) * 3600 + m.toLong() * 60 + s.toLong()) * 1000 }?.takeIf { it > 0 }
/** The artist alone, without the time or album some apps write behind it. */
fun artistOf(line: String) = line.replace(CLOCK, " ").split('•', '·', '|').map { it.trim(' ', '-', ',') }.firstOrNull { it.isNotEmpty() }.orEmpty()
fun clockText(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

/**
 * How long songs are. First what the app itself says about a waiting song, then what the player said when that song was on, and only then
 * iTunes' public search, asked with the song's name and artist. Lengths from iTunes are marked, because another version may differ a little.
 */
object SongLengths {
    class Length(val ms: Long, val exact: Boolean)
    private val known = mutableStateMapOf<String, Length>()
    private var ready = false
    private var blocked = 0L
    private fun file(c: Context) = c.getSharedPreferences("lengths", Context.MODE_PRIVATE)
    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    private fun key(title: String, artist: String) = plain(LyricBook.clean(title)) + "|" + plain(LyricBook.first(artistOf(artist)))
    fun open(c: Context) {
        if (ready) return
        ready = true
        // Kept as milliseconds; a minus means it came from iTunes, 0 that nothing was found
        file(c).all.forEach { (k, v) -> (v as? Long)?.let { known[k] = Length(kotlin.math.abs(it), it > 0) } }
    }
    private fun keep(c: Context, k: String, l: Length) {
        known[k] = l
        val f = file(c)
        f.edit().apply { if (f.all.size > 600) clear() }.putLong(k, if (l.exact) l.ms else -l.ms).apply()
    }
    /** The player's own number for the song that is on. */
    fun note(c: Context, title: String, artist: String, ms: Long) { open(c); val k = key(title, artist); if (ms > 0 && title.isNotBlank() && known[k]?.let { it.exact && it.ms == ms } != true) keep(c, k, Length(ms, true)) }
    fun of(title: String, artist: String): Length? = known[key(title, artist)]?.takeIf { it.ms > 0 }
    fun of(item: MediaSession.QueueItem): Length? {
        val d = item.description
        d.extras?.let { x -> runCatching { x.getLong(MediaMetadata.METADATA_KEY_DURATION) }.getOrDefault(0L) }?.takeIf { it > 0 }?.let { return Length(it, true) }
        writtenLength(listOfNotNull(d.subtitle, d.description).joinToString(" "))?.let { return Length(it, true) }
        return of(d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty())
    }

    /** Looks up what is still missing, one song after another and not faster than the service allows. */
    suspend fun fill(c: Context, songs: List<Pair<String, String>>) {
        open(c)
        for ((title, artist) in songs) {
            if (title.isBlank() || artistOf(artist).isEmpty() || key(title, artist) in known) continue
            if (System.currentTimeMillis() < blocked) return
            val ms = try { ask(title, artist) } catch (e: CancellationException) { throw e } catch (e: Exception) { blocked = System.currentTimeMillis() + 120_000; return }
            keep(c, key(title, artist), Length(ms, false))
            delay(1500)
        }
    }
    private suspend fun ask(title: String, artist: String): Long = withContext(Dispatchers.IO) {
        val name = LyricBook.clean(title); val who = LyricBook.first(artistOf(artist))
        val k = URL("https://itunes.apple.com/search?media=music&entity=song&country=MY&limit=8&term=" + Uri.encode("$name $who")).openConnection() as HttpURLConnection
        k.connectTimeout = 10_000; k.readTimeout = 12_000
        try {
            val list = JSONObject(k.inputStream.use { it.readBytes().decodeToString() }).getJSONArray("results")
            // Only the same song by the same artist counts
            (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { r ->
                val a = plain(LyricBook.clean(r.optString("trackName"))); val b = plain(name); val x = plain(r.optString("artistName")); val y = plain(who)
                a.isNotEmpty() && y.isNotEmpty() && (a == b || minOf(a.length, b.length) >= 5 && (a.startsWith(b) || b.startsWith(a))) && (x.contains(y) || y.contains(x))
            }?.optLong("trackTimeMillis") ?: 0L
        } finally { k.disconnect() }
    }
}
