package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Xml
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

class Track(val title: String, val artist: String, val art: String, val link: String)
/** A playlist the person sent from a music app with its own Share button. [link] opens it in that app. */
class Playlist(val link: String, val title: String, val art: String, val tracks: List<Track>) {
    val host = Uri.parse(link).host.orEmpty()
    fun belongs(pkg: String) = when { "youtube" in host -> "youtube.music" in pkg; "spotify" in host -> "spotify" in pkg; "joox" in host -> "joox" in pkg; "soundcloud" in host -> "soundcloud" in pkg; "apple" in host -> "apple" in pkg; else -> false }
}

private val WEB = Regex("https://[^\\s]+")
private val LIST = Regex("[?&]list=([A-Za-z0-9_-]+)")
private val SPOTIFY = Regex("open\\.spotify\\.com/(?:intl-[a-z]+/)?(playlist|album)/([A-Za-z0-9]+)")
private val HOSTS = listOf("youtube.com", "spotify.com", "spotify.link", "joox.com", "soundcloud.com", "apple.com")

/** A clean playlist address from shared text, or null when the text has none from a known music service. */
fun playlistLink(text: String): String? {
    val url = WEB.find(text)?.value ?: return null
    val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return null
    if (HOSTS.none { host == it || host.endsWith(".$it") }) return null
    if (host.endsWith("youtube.com")) return LIST.find(url)?.let { "https://music.youtube.com/playlist?list=" + it.groupValues[1] }
    SPOTIFY.find(url)?.let { return "https://open.spotify.com/${it.groupValues[1]}/${it.groupValues[2]}" }
    return url
}

private fun load(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 12_000; c.readTimeout = 15_000
    try { return c.inputStream.use { it.readBytes().decodeToString() } } finally { c.disconnect() }
}

/** YouTube's public feed of a playlist: its name and newest 15 songs. Private lists have no feed. */
private fun readFeed(text: String, id: String): Pair<String, List<Track>> {
    val x = Xml.newPullParser().apply { setInput(text.reader()) }
    var name = ""; var title = ""; var by = ""; var video = ""; var art = ""; var entry = false
    val out = mutableListOf<Track>()
    while (x.next() != XmlPullParser.END_DOCUMENT) {
        if (x.eventType == XmlPullParser.START_TAG) when (x.name) {
            "entry" -> { entry = true; title = ""; by = ""; video = ""; art = "" }
            "title" -> { val t = x.nextText(); if (entry) title = t else name = t }
            "name" -> { val t = x.nextText(); if (entry) by = t }
            "yt:videoId" -> video = x.nextText()
            "media:thumbnail" -> art = x.getAttributeValue(null, "url").orEmpty()
        } else if (x.eventType == XmlPullParser.END_TAG && x.name == "entry") {
            entry = false
            if (video.isNotEmpty()) out += Track(title, by.removeSuffix(" - Topic"), art, "https://music.youtube.com/watch?v=$video&list=$id")
        }
    }
    return name to out
}

object Playlists {
    var all by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    private var ready = false
    private fun file(context: Context) = context.getSharedPreferences("playlists", Context.MODE_PRIVATE)

    fun open(context: Context) {
        if (ready) return
        ready = true
        all = runCatching {
            val a = JSONArray(file(context).getString("all", "[]"))
            List(a.length()) { a.getJSONObject(it) }.map { p ->
                val t = p.getJSONArray("t")
                Playlist(p.getString("l"), p.getString("n"), p.getString("a"), List(t.length()) { t.getJSONObject(it) }.map { Track(it.getString("n"), it.getString("b"), it.getString("a"), it.getString("l")) })
            }
        }.getOrDefault(emptyList())
    }
    private fun save(context: Context, list: List<Playlist>) {
        all = list
        file(context).edit().putString("all", JSONArray(list.map { p -> JSONObject().put("l", p.link).put("n", p.title).put("a", p.art)
            .put("t", JSONArray(p.tracks.map { JSONObject().put("n", it.title).put("b", it.artist).put("a", it.art).put("l", it.link) })) }).toString()).apply()
    }
    fun remove(context: Context, p: Playlist) = save(context, all.filter { it.link != p.link })

    private suspend fun read(link: String, name: String, old: Playlist?): Playlist = withContext(Dispatchers.IO) {
        val id = if ("youtube" in link) LIST.find(link)?.groupValues?.get(1) else null
        val card = when { id != null -> "https://www.youtube.com/oembed?format=json&url=" + Uri.encode("https://www.youtube.com/playlist?list=$id"); "spotify.com" in link -> "https://open.spotify.com/oembed?url=" + Uri.encode(link); else -> null }
            ?.let { runCatching { JSONObject(load(it)) }.getOrNull() }
        val feed = id?.let { runCatching { readFeed(load("https://www.youtube.com/feeds/videos.xml?playlist_id=$it"), it) }.getOrNull() }
        val tracks = feed?.second.orEmpty().ifEmpty { old?.tracks.orEmpty() }
        val title = listOf(card?.optString("title").orEmpty(), feed?.first.orEmpty(), old?.title.orEmpty(), name).firstOrNull { it.isNotBlank() } ?: "Playlist"
        Playlist(link, title, card?.optString("thumbnail_url").orEmpty().ifEmpty { old?.art.orEmpty() }.ifEmpty { tracks.firstOrNull()?.art.orEmpty() }, tracks)
    }
    fun add(context: Context, scope: CoroutineScope, text: String, name: String = ""): Boolean {
        open(context)
        val link = playlistLink(text) ?: return false
        scope.launch { busy = true; try { val p = read(link, name.trim(), all.find { it.link == link }); save(context, listOf(p) + all.filter { it.link != link }) } finally { busy = false } }
        return true
    }
    /** Reads every list again, so songs added in the music app appear here too. */
    suspend fun refresh(context: Context) {
        open(context)
        for (p in all) { val fresh = read(p.link, p.title, p); if (all.any { it.link == p.link }) save(context, all.map { if (it.link == p.link) fresh else it }) }
    }
}

/** Songs that music apps really played on this tablet, newest first. Kept on the tablet only. */
object Played {
    var list by mutableStateOf<List<Triple<String, String, String>>>(emptyList())
        private set
    private var ready = false
    private fun file(context: Context) = context.getSharedPreferences("played", Context.MODE_PRIVATE)
    fun open(context: Context) {
        if (ready) return
        ready = true
        list = runCatching { val a = JSONArray(file(context).getString("all", "[]")); List(a.length()) { a.getJSONArray(it) }.map { Triple(it.getString(0), it.getString(1), it.getString(2)) } }.getOrDefault(emptyList())
    }
    fun add(context: Context, pkg: String, title: String, artist: String) {
        open(context)
        val item = Triple(pkg, title, artist)
        if (title.isBlank() || list.firstOrNull() == item) return
        val own = (listOf(item) + list.filter { it != item }).take(80)
        list = own
        file(context).edit().putString("all", JSONArray(own.map { JSONArray(listOf(it.first, it.second, it.third)) }).toString()).apply()
    }
    fun clear(context: Context) { list = emptyList(); file(context).edit().clear().apply() }
}

private fun openLink(context: Context, pkg: String, link: String) {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (listOf(Intent(view).setPackage(pkg), view).none { runCatching { context.startActivity(it) }.isSuccess })
        Toast.makeText(context, say("The music app could not be opened", "App muzik tidak dapat dibuka"), Toast.LENGTH_SHORT).show()
}

@Composable
fun SharedPlaylists(pkg: String, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { Playlists.refresh(context) } }
    val mine = Playlists.all.filter { it.belongs(pkg) } + Playlists.all.filter { !it.belongs(pkg) }
    var open by remember { mutableStateOf<String?>(null) }
    var help by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(say("My playlists", "Playlist saya"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (Playlists.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            FilledTonalButton({ help = !help }) { LineIcon("plus", size = 16.dp); Spacer(Modifier.width(8.dp)); Text(say("Add playlist", "Tambah playlist")) }
        }
        if (help || mine.isEmpty()) Surface(shape = RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surface.copy(alpha = .6f), contentColor = MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
                Text(say("Open a playlist in $name, press Share, then choose \"Add to CinematicOS\". The playlist must be public or unlisted for its songs to be listed here.",
                    "Buka playlist dalam $name, tekan Kongsi, kemudian pilih \"Tambah ke CinematicOS\". Playlist perlu Awam atau Tidak tersenarai supaya lagunya boleh dipaparkan di sini."))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(link, { link = it }, say("Or paste the playlist link", "Atau tampal pautan playlist"), Modifier.weight(1f))
                    Button({ if (Playlists.add(context, scope, link)) { link = ""; help = false } else Toast.makeText(context, say("This is not a playlist link", "Ini bukan pautan playlist"), Toast.LENGTH_SHORT).show() }, enabled = link.isNotBlank()) { Text(say("Add", "Tambah")) }
                }
            }
        }
        LazyRow(Modifier.reveal(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(mine, key = { it.link }) { p ->
                Column(Modifier.width(150.dp).clip(RoundedCornerShape(Radius.medium)).clickable { if (p.tracks.isEmpty()) openLink(context, pkg, p.link) else open = if (open == p.link) null else p.link }, Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(150.dp).clip(RoundedCornerShape(Radius.medium)).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
                        LineIcon("music", size = 40.dp)
                        if (p.art.startsWith("https://")) AsyncImage(p.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Text(p.title, Modifier.padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = if (open == p.link) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified)
                    Text(if (p.tracks.isEmpty()) say("Opens in the app", "Buka dalam app") else say("${p.tracks.size} newest songs", "${p.tracks.size} lagu terbaru"), Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        mine.find { it.link == open }?.let { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ openLink(context, pkg, p.link) }) { LineIcon("play", size = 16.dp); Spacer(Modifier.width(8.dp)); Text(say("Open the whole playlist", "Buka seluruh playlist")) }
                TextButton({ Playlists.remove(context, p); open = null }) { Text(say("Remove", "Buang")) }
            }
            p.tracks.forEach { t ->
                Surface({ openLink(context, pkg, t.link) }, Modifier.reveal().fillMaxWidth(), shape = RoundedCornerShape(Radius.small), color = MaterialTheme.colorScheme.surface.copy(alpha = .6f), contentColor = MaterialTheme.colorScheme.onBackground) {
                    Row(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        AsyncImage(t.art, null, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f)) {
                            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                            Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        LineIcon("play", size = 18.dp)
                    }
                }
            }
        }
    }
}
