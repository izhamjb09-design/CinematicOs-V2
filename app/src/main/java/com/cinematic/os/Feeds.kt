package com.cinematic.os

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Song, album and game details: Apple iTunes Search API. TV schedule: TVmaze.com (CC BY-SA).
data class Song(val id: String, val title: String, val artist: String, val art: String, val preview: String)
data class Album(val id: String, val title: String, val artist: String, val art: String)
data class Show(val id: Int, val title: String, val channel: String, val detail: String, val image: String, val weight: Int)
data class StoreApp(val id: String, val name: String, val maker: String, val icon: String, val shots: List<String>, val released: String, val about: String)

private const val HOUR = 3_600_000L
private const val STORE = "https://itunes.apple.com"

/** Small text cache. An older copy is used when the internet is not available. */
private suspend fun fetch(context: Context, key: String, url: String, maxAge: Long): String = withContext(Dispatchers.IO) {
    require(url.startsWith("https://"))
    val folder = File(context.cacheDir, "feeds").apply { mkdirs() }
    val file = File(folder, key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100))
    if (file.exists() && System.currentTimeMillis() - file.lastModified() < maxAge) return@withContext file.readText()
    try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        try {
            connection.inputStream.use { it.readBytes().decodeToString() }.also { text ->
                runCatching { JSONObject(text) }.recoverCatching { JSONArray(text) }.getOrThrow()
                file.writeText(text)
                folder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(60)?.forEach { it.delete() }
            }
        } finally { connection.disconnect() }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { if (file.exists()) file.readText() else throw e }
}

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONObject.label(key: String) = optJSONObject(key)?.optString("label").orEmpty()
private fun JSONObject.word(key: String) = if (isNull(key)) "" else optString(key)
private fun bigger(url: String) = url.replace(Regex("/\\d+x\\d+bb"), "/400x400bb")

private fun chart(text: String): List<JSONObject> = JSONObject(text).getJSONObject("feed").optJSONArray("entry")?.objects().orEmpty()
private fun JSONObject.storeId() = optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id").orEmpty()
private fun JSONObject.cover() = bigger(optJSONArray("im:image")?.objects()?.lastOrNull()?.optString("label").orEmpty())
private fun JSONObject.sample(): String {
    val links = optJSONArray("link")?.objects() ?: listOfNotNull(optJSONObject("link"))
    return links.mapNotNull { it.optJSONObject("attributes") }.firstOrNull { it.optString("type").startsWith("audio") }?.optString("href").orEmpty()
}

fun parseSongs(text: String): List<Song> {
    val json = JSONObject(text)
    return if (json.has("feed")) chart(text).map { Song(it.storeId(), it.label("im:name"), it.label("im:artist"), it.cover(), it.sample()) }.distinctBy { it.id }
    else json.getJSONArray("results").objects().filter { it.optString("wrapperType") == "track" }.map {
        Song(it.optString("trackId"), it.word("trackName"), it.word("artistName"), bigger(it.word("artworkUrl100")), it.word("previewUrl"))
    }.distinctBy { it.id }
}

fun parseAlbums(text: String): List<Album> {
    val json = JSONObject(text)
    return if (json.has("feed")) chart(text).map { Album(it.storeId(), it.label("im:name"), it.label("im:artist"), it.cover()) }.distinctBy { it.id }
    else json.getJSONArray("results").objects().filter { it.optString("wrapperType") == "collection" }.map {
        Album(it.optString("collectionId"), it.word("collectionName"), it.word("artistName"), bigger(it.word("artworkUrl100")))
    }.distinctBy { it.id }
}

fun parseStoreApps(text: String): List<StoreApp> = JSONObject(text).getJSONArray("results").objects().map { a ->
    fun list(key: String) = a.optJSONArray(key)?.let { l -> List(l.length()) { l.getString(it) } }.orEmpty()
    StoreApp(a.optString("trackId"), a.word("trackName"), a.word("artistName"), a.word("artworkUrl512").ifEmpty { a.word("artworkUrl100") },
        // Tablet pictures suit the wide banner better
        list("ipadScreenshotUrls").ifEmpty { list("screenshotUrls") }, a.word("releaseDate").take(10), a.word("description").lineSequence().firstOrNull().orEmpty())
}

private fun JSONObject.toShow(detail: String): Show {
    val channel = optJSONObject("webChannel") ?: optJSONObject("network")
    val image = optJSONObject("image")
    return Show(optInt("id"), word("name"), channel?.word("name").orEmpty(), detail, image?.word("original").orEmpty().ifEmpty { image?.word("medium").orEmpty() }, optInt("weight"))
}

fun parseSchedule(text: String): List<Show> = JSONArray(text).objects().mapNotNull { e ->
    val show = e.optJSONObject("_embedded")?.optJSONObject("show") ?: return@mapNotNull null
    show.toShow("S${e.optInt("season")} E${e.optInt("number")}")
}.filter { it.image.isNotEmpty() }.distinctBy { it.id }.sortedByDescending { it.weight }

fun parseShowSearch(text: String): List<Show> = JSONArray(text).objects().mapNotNull { it.optJSONObject("show") }
    .map { it.toShow(it.word("premiered").take(4)) }.distinctBy { it.id }

object Feeds {
    private fun q(text: String) = Uri.encode(text.trim())
    suspend fun songs(c: Context, query: String) = parseSongs(
        if (query.isBlank()) fetch(c, "chart-songs", "$STORE/my/rss/topsongs/limit=24/json", 6 * HOUR)
        else fetch(c, "songs-$query", "$STORE/search?term=${q(query)}&country=MY&media=music&entity=song&limit=24", 24 * HOUR))
    suspend fun albums(c: Context, query: String) = parseAlbums(
        if (query.isBlank()) fetch(c, "chart-albums", "$STORE/my/rss/topalbums/limit=20/json", 6 * HOUR)
        else fetch(c, "albums-$query", "$STORE/search?term=${q(query)}&country=MY&media=music&entity=album&limit=20", 24 * HOUR))
    suspend fun tracks(c: Context, album: String) =
        parseSongs(fetch(c, "album-$album", "$STORE/lookup?id=${q(album)}&entity=song&country=MY", 24 * HOUR))

    /** Popular games in the Malaysian App Store chart, newest release first. */
    suspend fun games(c: Context): List<StoreApp> {
        val ids = chart(fetch(c, "chart-games", "$STORE/my/rss/topfreeapplications/limit=50/genre=6014/json", 12 * HOUR)).map { it.storeId() }
        return parseStoreApps(fetch(c, "games", "$STORE/lookup?id=${ids.joinToString(",")}&country=MY", 12 * HOUR))
            .filter { it.shots.isNotEmpty() }.sortedByDescending { it.released }.take(10)
    }

    /** Store page of an installed app, only when the names really match. */
    suspend fun app(c: Context, app: App): StoreApp? {
        fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val name = plain(app.name)
        return parseStoreApps(fetch(c, "app-${app.pkg}", "$STORE/search?term=${q(app.name)}&country=MY&entity=software&limit=5", 72 * HOUR))
            .firstOrNull { name.isNotEmpty() && plain(it.name).startsWith(name) }
    }
    suspend fun today(c: Context) = parseSchedule(fetch(c, "tv-today", "https://api.tvmaze.com/schedule/web?date=${LocalDate.now()}", 6 * HOUR))

    /** Today and the six days before it. A missing older day is skipped. */
    suspend fun week(c: Context): List<Show> = (today(c) + (1L..6L).flatMap { back ->
        val day = LocalDate.now().minusDays(back)
        try { parseSchedule(fetch(c, "tv-$day", "https://api.tvmaze.com/schedule/web?date=$day", 72 * HOUR)) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }).distinctBy { it.id }.sortedByDescending { it.weight }
    suspend fun shows(c: Context, query: String) = parseShowSearch(fetch(c, "tv-$query", "https://api.tvmaze.com/search/shows?q=${q(query)}", 24 * HOUR))
}

class Feed<T>(val data: T?, val failed: Boolean, val retry: () -> Unit)

/** Loads when [key] changes. Typing waits half a second before anything is sent. */
@Composable
fun <T> rememberFeed(key: Any?, wait: Long = 0, load: suspend () -> T): Feed<T> {
    var again by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<T?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, again) {
        failed = false
        delay(wait)
        try { data = load() } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    return Feed(data, failed) { again++ }
}
