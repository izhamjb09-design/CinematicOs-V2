package com.cinematic.os

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Xml
import androidx.compose.runtime.*
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

/*
 * Streaming previews. The services offer no public trailer list to other apps, so their trailers come from their own official YouTube
 * channels: the channel's public feed gives titles, dates and views, and YouTube's own embedded player shows the video. Nothing is taken
 * from the apps, no website is read and no video address is extracted. An app without a known official channel gets its store pictures.
 */

class Channel(val id: String, val name: String)
/** One choice in the selector. [pkgs] are the apps that open it, [guide] is its name in TVmaze's schedule, [app] the installed app. */
class Source(val name: String, val pkgs: List<String>, val web: String, val channels: List<Channel>, val guide: String = name, val app: App? = null) {
    val key get() = app?.pkg ?: pkgs.first()
    fun of(a: App?) = Source(name, pkgs, web, channels, guide, a)
}

private fun source(name: String, pkg: String, web: String, channel: String, id: String, guide: String = name) = Source(name, listOf(pkg), web, listOf(Channel(id, channel)), guide)
/** Always offered. Channel numbers were checked against the official channel pages on 25 and 26 December 2026. */
private val basic = listOf(
    source("Viu", "com.vuclip.viu", "https://www.viu.com/", "Viu Malaysia", "UCHCwqz2P5b8MMCx1z8N96fg"),
    source("iQIYI", "com.iqiyi.i18n", "https://www.iq.com/", "iQIYI Malaysia", "UChb0JSDGfsffclCj_VfgyMA"),
    Source("YouTube", listOf("com.google.android.youtube"), "https://www.youtube.com/", listOf(Channel("UCjmJDM5pRKbUlVIzDYYWb6g", "Warner Bros."),
        Channel("UCz97F7dMxBNOfGYu3rx8aCw", "Sony Pictures"), Channel("UCq0OueAsdxH6b8nyAspwViw", "Universal Pictures")), ""))
/** Offered as soon as the app is among the streaming apps. */
private val more = listOf(
    source("Netflix", "com.netflix.mediaclient", "https://www.netflix.com/", "Netflix Malaysia", "UCZoC-XeDO7HxbAdeCaRPPCw"),
    source("bilibili", "com.bstar.intl", "https://www.bilibili.tv/", "Made By Bilibili", "UCQFyMGc6h30NMCd6HCk0ZPA", "Bilibili"),
    source("Disney+", "com.disney.disneyplus", "https://www.disneyplus.com/", "Disney Plus", "UCIrgJInjLS2BhlHOMDW7v0g"),
    source("Prime Video", "com.amazon.avod.thirdpartyclient", "https://www.primevideo.com/", "Prime Video", "UCQJWtTnAHhEG5w4uN0udnUQ"),
    source("WeTV", "com.tencent.qqlivei18n", "https://wetv.vip/", "WeTV Malaysia", "UC7b6yHzI7GLLU1RoKyXWuHQ", "Tencent QQ"),
    source("Apple TV", "com.apple.atve.androidtv.appletv", "https://tv.apple.com/", "Apple TV", "UC1Myj674wRVXB9I4c6Hm5zA"),
    source("Crunchyroll", "com.crunchyroll.crunchyroid", "https://www.crunchyroll.com/", "Crunchyroll", "UCj6MO6Ys5Vw71ebN4SMRKvg"))
val known = basic + more
/** The services behind "New this week". */
val WEEKLY = listOf("Netflix", "Viu", "iQIYI", "bilibili")
fun knownSource(name: String) = known.firstOrNull { it.name == name || it.guide.isNotEmpty() && it.guide == name }

private fun simple(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
/** The service an app stands for, by its package or, inside GBox and GSpace, by its name. */
fun serviceOf(a: App): Source? = known.firstOrNull { a.real in it.pkgs } ?: if (isShortcut(a.pkg)) known.firstOrNull { simple(it.name) == simple(a.name) } else null

/** The selector: the three that are always there, then every streaming app the person has added, each once. */
fun sourcesFor(apps: List<App>): List<Source> {
    val by = apps.map { it to serviceOf(it) }
    val first = basic.map { b -> b.of(by.firstOrNull { it.second?.name == b.name }?.first) }
    val rest = by.filter { (_, s) -> s == null || basic.none { it.name == s.name } }.map { (a, s) -> s?.of(a) ?: Source(a.name, listOf(a.real), "", emptyList(), "", a) }
    return (first + rest).distinctBy { it.name.lowercase() }
}

/** [trailer] is false for an ordinary official video, which is only shown while a channel has no trailer. */
class Trailer(val id: String, val title: String, val channel: String, val about: String, val time: Long, val views: Long, val trailer: Boolean) {
    val link get() = "https://www.youtube.com/watch?v=$id"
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
    // Android's reader gives names without their prefix: "yt:videoId" arrives as "videoId"
    val x = Xml.newPullParser().apply { setInput(text.reader()) }
    val out = mutableListOf<Trailer>()
    var entry = false; var id = ""; var title = ""; var about = ""; var time = 0L; var views = 0L; var short = false
    while (x.next() != XmlPullParser.END_DOCUMENT) {
        if (x.eventType == XmlPullParser.START_TAG) when (x.name) {
            "entry" -> { entry = true; id = ""; title = ""; about = ""; time = 0; views = 0; short = false }
            "videoId" -> id = x.nextText()
            "title" -> { val t = x.nextText(); if (entry && title.isEmpty()) title = t }
            "link" -> if (entry && "/shorts/" in x.getAttributeValue(null, "href").orEmpty()) short = true
            "published" -> { val t = x.nextText(); if (entry) time = runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrDefault(0L) }
            "description" -> about = x.nextText()
            "statistics" -> views = x.getAttributeValue(null, "views")?.toLongOrNull() ?: 0L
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
    suspend fun read(ch: Channel, long: Boolean) = try { parseTrailers(Feeds.channel(c, ch.id, long), ch.name) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { problem = e; null }
    // All channels at once; each has two public lists and either one is enough
    val all = coroutineScope {
        source.channels.map { ch -> async {
            val lists = listOf(true, false).map { async { read(ch, it) } }.awaitAll().filterNotNull()
            if (lists.isEmpty()) Shelf.read(c, ch) else Shelf.merge(c, ch, lists.flatten())
        } }.awaitAll().flatten()
    }
    if (all.isEmpty()) problem?.let { throw it }
    // Channels that post few trailers are filled up with their other official videos, which keep their own label
    val (trailers, rest) = all.sortedByDescending { it.time }.partition { it.trailer }
    return if (trailers.size >= 8) trailers else trailers + rest.take(8 - trailers.size)
}

/** A movie of the Malaysian iTunes chart. */
class Film(val title: String, val art: String, val genre: String, val date: String, val about: String, val link: String)

/**
 * One title in the Movies tab, from whichever source: a trailer, a TVmaze show or an iTunes movie.
 * [video] is the number of an official YouTube video, empty when there is none for this title.
 */
data class Content(val key: String, val title: String, val source: String, val channel: String, val facts: List<String>, val about: String,
                   val wide: String, val poster: String, val video: String, val official: Boolean, val link: String, val views: Long = 0, val show: Int = 0) {
    fun picture(quality: Int) = when { video.isEmpty() -> wide.ifEmpty { poster }; quality == 2 -> "https://i.ytimg.com/vi/$video/mqdefault.jpg"; quality == 1 -> "https://i.ytimg.com/vi/$video/maxresdefault.jpg"; else -> "https://i.ytimg.com/vi/$video/hq720.jpg" }
    val spare get() = if (video.isEmpty()) poster else "https://i.ytimg.com/vi/$video/hqdefault.jpg"
    /** First real sentence, without links and hashtags. */
    val short get() = about.lineSequence().map { it.trim() }.firstOrNull { it.length > 25 && "http" !in it && !it.startsWith("#") }.orEmpty()
    fun save(): JSONObject = JSONObject().put("k", key).put("t", title).put("s", source).put("c", channel).put("f", JSONArray(facts)).put("a", about.take(600)).put("w", wide).put("p", poster).put("v", video).put("o", official).put("l", link).put("i", show)
}
private fun content(j: JSONObject) = Content(j.getString("k"), j.getString("t"), j.getString("s"), j.getString("c"), j.getJSONArray("f").let { f -> List(f.length()) { f.getString(it) } },
    j.getString("a"), j.getString("w"), j.getString("p"), j.getString("v"), j.getBoolean("o"), j.getString("l"), 0, j.optInt("i"))

private val CLIP = Regex("[\\[(【][^\\])】]*(trailer|teaser|treler|promo|preview|预告|預告)[^\\])】]*[\\])】]", RegexOption.IGNORE_CASE)
private val CLIP_WORD = Regex("\\b(official|rasmi|teaser|trailer|treler)\\b|预告|預告|\\((BM|ENG|EN|MY|Malay) ?Sub\\)", RegexOption.IGNORE_CASE)
private val TAG = Regex("#(\\S+)")
private val HUMP = Regex("(?<=\\p{Ll})(?=\\p{Lu})")
/** The name of the title itself: a poster is not a trailer, so words about the clip and the service's own name go. */
/** A hashtag often holds the name of the series, so it is written out; one about the service itself goes. */
fun posterTitle(title: String, service: String): String = title.replace(TAG) { m -> m.groupValues[1].let { if (it.contains(service, true) || it.startsWith("viu", true)) " " else it.replace(HUMP, " ") } }.replace(CLIP, " ").split(Regex("\\s*[|｜]\\s*|\\s+[-–—]\\s+")).map { it.replace(CLIP_WORD, " ").replace(Regex("\\s+"), " ").trim(' ', ':', '-', ',') }
    .filter { p -> p.any { it.isLetterOrDigit() } && !p.equals(service, true) && !p.equals("$service Malaysia", true) }.take(2).joinToString(" · ").ifEmpty { title }
fun Trailer.content(source: String) = Content("v$id", posterTitle(title, source), source, channel, listOf(if (time > 0) ago(time) else "").filter { it.isNotEmpty() }, about, "", "", id, trailer, link, views)

private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
/** An official trailer whose name really holds this title. Short names match too easily and are left alone. */
private fun List<Trailer>.of(title: String): Trailer? = plain(title.substringBefore(" (")).let { t -> if (t.length < 5) null else firstOrNull { it.trailer && t in plain(it.title) } }
fun Show.content(trailers: List<Trailer>, scene: String = "") = trailers.of(title).let { v -> Content("s$id", title, channel, v?.channel.orEmpty(), facts().take(5) + detail, about, scene, image, v?.id.orEmpty(), v != null, "https://www.tvmaze.com/shows/$id", 0, id) }
fun Film.content(trailers: List<Trailer>) = trailers.of(title).let { v -> Content("f$link", title, "iTunes", v?.channel.orEmpty(), listOf(genre, date.take(4)).filter { it.isNotEmpty() }, about, "", art, v?.id.orEmpty(), v != null, link) }

/** What the person chose and liked in this launcher. It stays on the tablet and says nothing about progress inside Viu or iQIYI. */
object FilmShelf {
    var picked by mutableStateOf<List<Content>>(emptyList())
        private set
    var liked by mutableStateOf<List<Content>>(emptyList())
        private set
    private var ready = false
    private fun file(c: Context) = c.getSharedPreferences("library", Context.MODE_PRIVATE)
    fun open(c: Context) {
        if (ready) return
        ready = true
        fun read(key: String) = runCatching { val a = JSONArray(file(c).getString(key, "[]")); List(a.length()) { content(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        picked = read("picked"); liked = read("liked")
    }
    private fun save(c: Context, key: String, list: List<Content>) = file(c).edit().putString(key, JSONArray(list.map { it.save() }).toString()).apply()
    private fun front(list: List<Content>, item: Content) = (listOf(item) + list.filter { it.key != item.key }).take(30)
    fun pick(c: Context, item: Content) { picked = front(picked, item); save(c, "picked", picked) }
    fun like(c: Context, item: Content) { liked = if (liked.any { it.key == item.key }) liked.filter { it.key != item.key } else front(liked, item); save(c, "liked", liked) }
    fun forget(c: Context) { picked = emptyList(); file(c).edit().remove("played").remove("picked").apply() }
}

fun metered(c: Context) = c.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
fun online(c: Context) = c.getSystemService(ConnectivityManager::class.java).activeNetwork != null

/** [rotate]: posters change by themselves after [seconds]. [picture] 0 automatic, 1 sharpest, 2 small. */
data class StreamConfig(val saver: Boolean = false, val rotate: Boolean = true, val seconds: Int = 12, val picture: Int = 0) {
    val quality get() = if (saver) 2 else picture
}

/** [reel] moves the posters under the finger; it lives here because the posters lie behind the whole tab and the words in its page. */
class StreamState(first: Source, val reel: Reel) {
    /** The posters beside the one on show, fixed while it is on. Set where they are drawn. */
    var near: Pair<Content?, Content?> = null to null
    fun turn(to: Int) { if (to > 0) near.second?.let { show(it) } else near.first?.let { step(it) } }
    val many get() = (list?.size ?: 0) > 1
    var sources by mutableStateOf(listOf(first))
    var source by mutableStateOf(first)
    var list by mutableStateOf<List<Content>?>(null)
    var failed by mutableStateOf(false)
    var again by mutableIntStateOf(0)
    var now by mutableStateOf<Content?>(null)
    /** Changes made without a touch; after a while the page rests to save battery and data. */
    var alone = 0
    /** How far the page is scrolled, in pixels. Read while drawing only. */
    var scroll: () -> Float = { 0f }
    private val back = ArrayDeque<Content>()

    fun show(c: Content, remember: Boolean = true) {
        if (c.key == now?.key) return
        if (remember) now?.let { back.addLast(it); if (back.size > 30) back.removeFirst() }
        now = c
    }
    /** The one shown before this; at the start, the last of the list. */
    fun before(): Content? = back.lastOrNull() ?: list.orEmpty().let { l -> if (l.size < 2) null else l[(l.indexOfFirst { it.key == now?.key }.coerceAtLeast(0) - 1).mod(l.size)] }.takeIf { it?.key != now?.key }
    /** Goes back to [c], which [before] gave. */
    fun step(c: Content) { if (back.lastOrNull()?.key == c.key) back.removeLast(); show(c, false) }
    /** The next title that was not on lately; when all were, the one shown longest ago. */
    fun next() { after()?.let { show(it) } }
    fun after(): Content? {
        val l = list.orEmpty()
        if (l.size < 2) return null
        val seen = back.map { it.key }.reversed().distinct().take(l.size / 2)
        val from = l.indexOfFirst { it.key == now?.key }
        val order = (1..l.size).map { l[(from + it).mod(l.size)] }.filter { it.key != now?.key }
        return order.firstOrNull { it.key !in seen } ?: order.maxByOrNull { seen.indexOf(it.key) }
    }
    fun reset() { back.clear(); now = null }
}

/** Store pictures of an app that has no known official channel. Its own name must match the store's. */
private suspend fun storePictures(c: Context, source: Source): List<Content> {
    val app = source.app ?: return emptyList()
    val page = Feeds.app(c, app)
    val facts = listOfNotNull(page?.genre, page?.rating).filter { it.isNotEmpty() }
    return page?.shots.orEmpty().take(6).mapIndexed { i, url -> Content("p${app.pkg}$i", source.name, source.name, "", facts, page?.about.orEmpty(), url, "", "", false, "") }
        .ifEmpty { listOf(Content("p${app.pkg}", source.name, source.name, "", emptyList(), say("No posters are shared for this app. It opens as usual.", "Tiada poster dikongsi untuk app ini. App ini dibuka seperti biasa."), "", "", "", false, "")) }
}

/** Pictures of the chosen source's newest official videos with its current shows in between. */
private suspend fun loadContents(c: Context, source: Source): List<Content> {
    if (source.channels.isEmpty()) return storePictures(c, source)
    var problem: Exception? = null
    suspend fun <T> attempt(load: suspend () -> T): T? = try { load() } catch (e: CancellationException) { throw e } catch (e: Exception) { problem = e; null }
    val trailers = attempt { loadTrailers(c, source) }.orEmpty()
    val shows = if (source.guide.isEmpty()) emptyList() else attempt { Feeds.week(c) }.orEmpty().filter { it.channel == source.guide }.take(4).map { s -> val scene = attempt { Feeds.scene(c, s.id) }.orEmpty(); s.content(if (scene.isEmpty()) trailers else emptyList(), scene) }
    val videos = trailers.take(16).map { it.content(source.name) }
    val mixed = videos.chunked(2).flatMapIndexed { i, pair -> pair + listOfNotNull(shows.getOrNull(i)) } + shows.drop((videos.size + 1) / 2)
    if (mixed.isEmpty()) problem?.let { throw it }
    return mixed.distinctBy { it.key }
}

/** [apps] are the streaming apps, [chosen] the app or service on show. */
@Composable
fun rememberStreams(context: Context, on: Boolean, chosen: String, apps: List<App>): StreamState {
    val list = remember(apps) { sourcesFor(apps) }
    val now = list.firstOrNull { it.key == chosen || chosen in it.pkgs } ?: list.first()
    val reel = rememberReel()
    val state = remember { StreamState(now, reel) }
    SideEffect { state.sources = list; state.source = now }
    if (on) LaunchedEffect(now.name, now.key, state.again) {
        FilmShelf.open(context)
        state.failed = false; state.list = null; state.reset()
        try { state.list = loadContents(context, now); state.now = state.list?.firstOrNull() }
        catch (e: CancellationException) { throw e } catch (e: Exception) { state.failed = true }
    }
    return state
}

/** A title for "New this week": a show of the schedule, or an official trailer of a service that has few shows there. */
class Fresh(val service: String, val show: Show?, val trailer: Trailer?) { val key get() = show?.let { "s${it.id}" } ?: "v${trailer?.id}" }
/** What Netflix, Viu, iQIYI and bilibili brought out lately, taking turns. No free source lists their whole Malaysian catalogue. */
suspend fun loadFresh(c: Context): List<Fresh> = coroutineScope {
    val week = async { try { Feeds.week(c, if (metered(c)) 7 else 14) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    val rows = WEEKLY.map { name -> async {
        val s = knownSource(name)!!
        val shows = week.await().orEmpty().filter { it.channel == s.guide }.take(12).map { Fresh(name, it, null) }
        val videos = if (shows.size >= 8) emptyList() else try { loadTrailers(c, s) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        shows + videos.filter { v -> shows.none { v.title.contains(it.show!!.title, true) } }.take(8 - minOf(8, shows.size)).map { Fresh(name, null, it) }
    } }.awaitAll()
    if (rows.all { it.isEmpty() }) throw java.io.IOException("nothing")
    (0 until rows.maxOf { it.size }).flatMap { i -> rows.mapNotNull { it.getOrNull(i) } }
}

val categories get() = listOf(0 to say("Trending movies", "Filem sohor kini"), 1 to say("Popular drama", "Drama popular"), 2 to say("Korean drama", "Drama Korea"), 3 to "Anime", 4 to say("Action movies", "Filem aksi"),
    5 to say("Romance", "Romantik"), 6 to say("Comedy", "Komedi"), 7 to say("Documentary", "Dokumentari"), 9 to say("Recommended", "Dicadangkan"))

/** One category, read only when it is opened. Movies: iTunes charts. Shows: this week's TVmaze schedule. */
suspend fun loadCategory(c: Context, index: Int, watch: Set<String>, sources: List<Source>): List<Content> {
    val only = emptyList<Trailer>()
    suspend fun movies(genre: Int?) = Feeds.movies(c, genre).map { it.content(only) }
    // Only what the person's own services show, together with those of "New this week"
    val mine = sources.map { it.guide }.toSet() + WEEKLY.map { knownSource(it)!!.guide }
    suspend fun shows(test: (Show) -> Boolean) = Feeds.week(c).filter { it.channel in mine && test(it) }.take(20).map { it.content(only) }
    fun mix(a: List<Content>, b: List<Content>) = (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }.take(24)
    return when (index) {
        0 -> movies(null)
        1 -> shows { "Drama" in it.genres }
        2 -> shows { it.language == "Korean" }
        3 -> shows { "Anime" in it.genres }
        4 -> movies(4401)
        5 -> mix(shows { "Romance" in it.genres }, movies(4412))
        6 -> mix(movies(4404), shows { "Comedy" in it.genres })
        7 -> movies(4405)
        else -> {
            val taste = watch.take(5).flatMap { t -> Feeds.shows(c, t).firstOrNull()?.genres.orEmpty() }.groupingBy { it }.eachCount()
            if (taste.isEmpty()) emptyList() else Feeds.week(c).filter { it.title !in watch && it.genres.any(taste::containsKey) }.sortedByDescending { s -> s.genres.sumOf { taste[it] ?: 0 } }.take(20).map { it.content(only) }
        }
    }.distinctBy { it.key }
}

/** Removes saved feeds, trailer lists and pictures. Favourites, history and settings stay. Returns the freed bytes. */
@OptIn(coil.annotation.ExperimentalCoilApi::class)
fun clearPreviews(c: Context): Long {
    var freed = 0L
    java.io.File(c.cacheDir, "feeds").listFiles()?.filter { it.name.startsWith("yt-") || it.name.startsWith("tv-") || it.name.startsWith("chart-movies") }?.forEach { val n = it.length(); if (it.delete()) freed += n }
    c.getSharedPreferences("trailers", Context.MODE_PRIVATE).edit().clear().apply()
    val images = coil.Coil.imageLoader(c)
    freed += images.diskCache?.size ?: 0L
    images.diskCache?.clear(); images.memoryCache?.clear()
    return freed
}
