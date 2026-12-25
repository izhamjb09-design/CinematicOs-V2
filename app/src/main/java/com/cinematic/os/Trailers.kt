package com.cinematic.os

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Xml
import androidx.compose.runtime.*
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

/*
 * Streaming previews. Viu and iQIYI offer no public trailer API to other apps, so their trailers come from their own
 * official YouTube channels: the channel's public feed gives titles, dates and views, and YouTube's own embedded
 * player shows the video. Nothing is taken from the apps, no website is read and no video address is extracted.
 */

class Channel(val id: String, val name: String)
/** One choice in the selector. [pkgs] are the apps that open it. */
class Source(val name: String, val pkgs: List<String>, val web: String, val channels: List<Channel>)

/** Channel numbers were checked against the official channel pages on 25 December 2026. */
val sources = listOf(
    Source("Viu", listOf("com.vuclip.viu"), "https://www.viu.com/", listOf(Channel("UCHCwqz2P5b8MMCx1z8N96fg", "Viu Malaysia"))),
    Source("iQIYI", listOf("com.iqiyi.i18n"), "https://www.iq.com/", listOf(Channel("UChb0JSDGfsffclCj_VfgyMA", "iQIYI Malaysia"))),
    Source("YouTube", listOf("com.google.android.youtube"), "https://www.youtube.com/", listOf(Channel("UCWOA1ZGywLbqmigxE4Qlvuw", "Netflix"), Channel("UCjmJDM5pRKbUlVIzDYYWb6g", "Warner Bros."),
        Channel("UCz97F7dMxBNOfGYu3rx8aCw", "Sony Pictures"), Channel("UCq0OueAsdxH6b8nyAspwViw", "Universal Pictures"))))

/** [trailer] is false for an ordinary official video, which is only shown while a channel has no trailer. */
class Trailer(val id: String, val title: String, val channel: String, val about: String, val time: Long, val views: Long, val trailer: Boolean) {
    val link get() = "https://www.youtube.com/watch?v=$id"
    fun picture(small: Boolean) = "https://i.ytimg.com/vi/$id/" + if (small) "mqdefault.jpg" else "hq720.jpg"
    val spare get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    /** First real sentence of the description, without links and hashtags. */
    val short get() = about.lineSequence().map { it.trim() }.firstOrNull { it.length > 25 && "http" !in it && !it.startsWith("#") }.orEmpty()
    fun line() = listOfNotNull(count(views), if (time > 0) ago(time) else null).joinToString(" · ")
}
private fun count(n: Long): String? = when {
    n <= 0 -> null
    n >= 1_000_000 -> "%.1f".format(n / 1e6) + say("M views", " juta tontonan")
    n >= 1000 -> "${n / 1000}" + say("K views", " ribu tontonan")
    else -> "$n" + say(" views", " tontonan")
}
private val WORDS = Regex("trailer|teaser|treler|first look|sneak peek|preview|promo|预告|預告", RegexOption.IGNORE_CASE)

fun parseTrailers(text: String, channel: String): List<Trailer> {
    val x = Xml.newPullParser().apply { setInput(text.reader()) }
    val out = mutableListOf<Trailer>()
    var entry = false; var id = ""; var title = ""; var about = ""; var time = 0L; var views = 0L; var short = false
    while (x.next() != XmlPullParser.END_DOCUMENT) {
        if (x.eventType == XmlPullParser.START_TAG) when (x.name) {
            "entry" -> { entry = true; id = ""; title = ""; about = ""; time = 0; views = 0; short = false }
            "yt:videoId" -> id = x.nextText()
            "title" -> { val t = x.nextText(); if (entry) title = t }
            "link" -> if (entry && "/shorts/" in x.getAttributeValue(null, "href").orEmpty()) short = true
            "published" -> { val t = x.nextText(); if (entry) time = runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrDefault(0L) }
            "media:description" -> about = x.nextText()
            "media:statistics" -> views = x.getAttributeValue(null, "views")?.toLongOrNull() ?: 0L
        } else if (x.eventType == XmlPullParser.END_TAG && x.name == "entry") {
            entry = false
            // Upright clips do not fit a wide screen
            if (id.length == 11 && title.isNotBlank() && !short && "#shorts" !in title.lowercase()) out += Trailer(id, title.trim(), channel, about, time, views, WORDS.containsMatchIn(title))
        }
    }
    return out
}

/** A feed holds a channel's newest 15 videos only, so trailers seen before are kept for up to 90 days, 40 per channel. */
private object Shelf {
    private fun file(c: Context) = c.getSharedPreferences("trailers", Context.MODE_PRIVATE)
    fun read(c: Context, channel: Channel): List<Trailer> = runCatching {
        val a = JSONArray(file(c).getString(channel.id, "[]"))
        List(a.length()) { a.getJSONObject(it) }.map { Trailer(it.getString("i"), it.getString("t"), channel.name, it.getString("a"), it.getLong("d"), it.getLong("v"), it.getBoolean("k")) }
    }.getOrDefault(emptyList())
    fun merge(c: Context, channel: Channel, fresh: List<Trailer>): List<Trailer> {
        val old = System.currentTimeMillis() - 90L * 86_400_000
        val all = (fresh + read(c, channel).filter { it.trailer && it.time > old }).distinctBy { it.id }.sortedByDescending { it.time }.take(40)
        file(c).edit().putString(channel.id, JSONArray(all.map { JSONObject().put("i", it.id).put("t", it.title).put("a", it.about.take(700)).put("d", it.time).put("v", it.views).put("k", it.trailer) }).toString()).apply()
        return all
    }
}

suspend fun loadTrailers(c: Context, source: Source): List<Trailer> {
    var problem: Exception? = null
    val all = source.channels.flatMap { ch ->
        try { Shelf.merge(c, ch, parseTrailers(Feeds.channel(c, ch.id), ch.name)) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { problem = e; Shelf.read(c, ch) }
    }
    if (all.isEmpty()) problem?.let { throw it }
    return all.filter { it.trailer }.ifEmpty { all }.sortedByDescending { it.time }
}

/** A movie of the Malaysian iTunes chart. */
class Film(val title: String, val art: String, val genre: String, val date: String, val about: String, val link: String)

fun metered(c: Context) = c.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

/** [mode] 0 plays by itself, 1 only when asked, 2 pictures only. */
data class StreamConfig(val mode: Int = 0, val mobile: Boolean = false, val saver: Boolean = false)

class StreamState {
    var source by mutableIntStateOf(0)
    var list by mutableStateOf<List<Trailer>?>(null)
    var failed by mutableStateOf(false)
    var again by mutableIntStateOf(0)
    var now by mutableStateOf<Trailer?>(null)
    /** The one video that may play. Only one player ever exists. */
    var wanted by mutableStateOf("")
    var broken by mutableStateOf(setOf<String>())
    var quiet by mutableStateOf(true)
    /** Previews that started by themselves since the last touch. */
    var row = 0
    fun show(t: Trailer) { if (t.id != now?.id) wanted = ""; now = t }
    fun next() { val l = list.orEmpty(); if (l.isNotEmpty()) show(l[(l.indexOfFirst { it.id == now?.id } + 1) % l.size]) }
}

@Composable
fun rememberStreams(context: Context, on: Boolean, start: Int): StreamState {
    val state = remember { StreamState().apply { source = start.coerceIn(sources.indices) } }
    LaunchedEffect(start) { state.source = start.coerceIn(sources.indices) }
    if (on) LaunchedEffect(state.source, state.again) {
        state.failed = false; state.list = null; state.now = null; state.wanted = ""
        try { state.list = loadTrailers(context, sources[state.source]); state.now = state.list?.firstOrNull() }
        catch (e: CancellationException) { throw e } catch (e: Exception) { state.failed = true }
    }
    return state
}

/**
 * Remembers that a player is starting. If the launcher dies at that moment, the next start sees the mark and stops
 * playing by itself, so a faulty web component can never lock the person out of Home.
 */
object PlayerGuard {
    private fun file(c: Context) = c.getSharedPreferences("player", Context.MODE_PRIVATE)
    private var checked = false
    private var bad = false
    fun safe(c: Context): Boolean {
        if (!checked) { checked = true; if (file(c).getBoolean("starting", false)) file(c).edit().putBoolean("bad", true).putBoolean("starting", false).commit(); bad = file(c).getBoolean("bad", false) }
        return !bad
    }
    fun begin(c: Context) { file(c).edit().putBoolean("starting", true).commit() }
    fun end(c: Context) { file(c).edit().putBoolean("starting", false).apply() }
    fun reset(c: Context) { bad = false; file(c).edit().clear().apply() }
}
