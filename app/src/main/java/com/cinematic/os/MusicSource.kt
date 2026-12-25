package com.cinematic.os

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Media sessions of other apps, the playing one first. Null without notification access. */
fun musicSessions(context: Context): List<MediaController>? = runCatching {
    val active = context.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(context, MediaListener::class.java))
    (active + noteSessions(context, active)).onEach { VirtualAppBridge.hear(context, it) }
        .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }
}.getOrNull()

/** What the current music app shares about itself. */
class NowPlaying(val pkg: String, val artist: String, val queue: List<MediaSession.QueueItem>, val activeId: Long, val controller: MediaController)

/** The part of a long queue around the song that is playing. */
private fun near(queue: List<MediaSession.QueueItem>, active: Long) = queue.drop((queue.indexOfFirst { it.queueId == active } - 10).coerceAtLeast(0)).take(80)

@Composable
fun rememberNowPlaying(selected: String): NowPlaying? {
    val context = LocalContext.current
    var now by remember(selected) { mutableStateOf<NowPlaying?>(null) }
    WhileVisible(selected) {
        while (true) {
            val c = musicSessions(context)?.firstOrNull { selected.isEmpty() || VirtualAppBridge.belongs(it.packageName, selected) }
            val next = c?.let {
                NowPlaying(it.packageName, it.metadata?.run { getString(MediaMetadata.METADATA_KEY_ARTIST) ?: getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) }.orEmpty(),
                    near(runCatching { it.queue }.getOrNull().orEmpty(), it.playbackState?.activeQueueItemId ?: -1L), it.playbackState?.activeQueueItemId ?: -1L, it)
            }
            // Only a real change redraws the lists
            if (next?.pkg != now?.pkg || next?.artist != now?.artist || next?.activeId != now?.activeId ||
                next?.queue?.map { it.queueId } != now?.queue?.map { it.queueId } || next?.controller?.sessionToken != now?.controller?.sessionToken) now = next
            delay(2500)
        }
    }
    return now
}

/** The library a music app offers to other apps, the same one car displays use. Apps may refuse. */
private class Library(private val context: Context, private val pkg: String) {
    var items by mutableStateOf<List<MediaBrowser.MediaItem>>(emptyList())
        private set
    var path by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    /** The first level opened up: the app's own shelves, such as Playlists or Recently played. */
    var shelves by mutableStateOf<List<Pair<MediaBrowser.MediaItem, List<MediaBrowser.MediaItem>>>>(emptyList())
        private set
    var refused by mutableStateOf(false)
        private set
    private val watched = mutableListOf<String>()
    private var browser: MediaBrowser? = null
    private var shown: String? = null

    fun connect() {
        val service = runCatching {
            context.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).firstOrNull()?.serviceInfo
        }.getOrNull() ?: run { refused = true; return }
        runCatching {
            browser = MediaBrowser(context, ComponentName(service.packageName, service.name), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() { runCatching { browser?.root?.let { load(it) } } }
                override fun onConnectionFailed() { refused = true }
                override fun onConnectionSuspended() { items = emptyList(); path = emptyList() }
            }, null).also { it.connect() }
        }.onFailure { refused = true }
    }
    private fun load(id: String) {
        val b = browser ?: return
        shown?.let { runCatching { b.unsubscribe(it) } }
        shown = id
        watched -= id
        b.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                if (parentId != shown) return
                items = children.take(100)
                if (path.isEmpty()) openShelves(children.filter { it.isBrowsable }.take(8))
            }
            override fun onError(parentId: String) { if (parentId == shown) items = emptyList() }
        })
    }
    private fun openShelves(folders: List<MediaBrowser.MediaItem>) {
        val b = browser ?: return
        shelves = folders.map { f -> f to shelves.find { it.first.mediaId == f.mediaId }?.second.orEmpty() }
        folders.mapNotNull { it.mediaId }.filter { it !in watched }.forEach { id ->
            watched += id
            runCatching { b.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) { shelves = shelves.map { if (it.first.mediaId == parentId) it.first to children.take(60).toList() else it } }
            }) }
        }
    }
    fun open(item: MediaBrowser.MediaItem) {
        val id = item.mediaId ?: return
        if (item.isPlayable) runCatching { MediaController(context, browser!!.sessionToken).transportControls.playFromMediaId(id, null) }
        else runCatching { path = path + (id to item.description.title?.toString().orEmpty()); load(id) }
    }
    fun back() { runCatching { path = path.dropLast(1); load(path.lastOrNull()?.first ?: browser!!.root) } }
    fun close() { runCatching { browser?.disconnect() }; browser = null }
}

@Composable
private fun MediaCard(title: String, subtitle: String, art: Any?, on: Boolean, folder: Boolean, click: () -> Unit) {
    Surface(click, Modifier.width(230.dp), shape = RoundedCornerShape(Radius.small), contentColor = MaterialTheme.colorScheme.onBackground,
        color = if (on) MaterialTheme.colorScheme.primary.copy(alpha = .24f) else MaterialTheme.colorScheme.surface.copy(alpha = .6f)) {
        Row(Modifier.padding(8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
                LineIcon(if (folder) "files" else "music", size = 18.dp)
                if (art != null) AsyncImage(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                if (subtitle.isNotEmpty()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            if (folder) LineIcon("right", size = 14.dp)
        }
    }
}

/** A large cover for the queue; the song that plays now has a coloured edge. */
@Composable
private fun BigCard(title: String, subtitle: String, art: Any?, on: Boolean, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(176.dp).clip(RoundedCornerShape(Radius.medium)).clickable(onClick = click), Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(176.dp).clip(RoundedCornerShape(Radius.medium)).background(colors.surfaceVariant)
            .border(if (on) 3.dp else 0.dp, if (on) colors.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(Radius.medium)), Alignment.Center) {
            LineIcon("music", size = 44.dp)
            if (art != null) AsyncImage(art, null, Modifier.fillMaxSize().padding(if (on) 3.dp else 0.dp).clip(RoundedCornerShape(Radius.medium)), contentScale = ContentScale.Crop)
        }
        Text(title, Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp), color = if (on) colors.primary else colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp), color = colors.onBackground.copy(alpha = .7f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Queue and library of the app that is playing now, or of the chosen app. */
@Composable
fun AppMusic(now: NowPlaying?, selected: String, apps: List<App>) {
    val context = LocalContext.current
    val pkg = selected.ifEmpty { now?.pkg.orEmpty() }
    if (pkg.isEmpty()) return
    val name = (if (now != null) VirtualAppBridge.player(apps, now.pkg, selected) else apps.find { it.pkg == pkg })?.name ?: say("this app", "app ini")
    val library = remember(pkg) { Library(context, pkg) }
    DisposableEffect(library) { library.connect(); onDispose { library.close() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val queue = now?.queue.orEmpty()
        if (now != null && queue.isNotEmpty()) {
            Text(say("Up next in $name", "Giliran di $name"), style = MaterialTheme.typography.titleLarge)
            val row = rememberLazyListState()
            LaunchedEffect(now.activeId, queue.size) { queue.indexOfFirst { it.queueId == now.activeId }.let { if (it >= 0) row.animateScrollToItem(it) } }
            LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(queue, key = { _, it -> it.queueId }) { _, item ->
                    val d = item.description
                    BigCard(d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap ?: d.iconUri, item.queueId == now.activeId) {
                        runCatching { now.controller.transportControls.skipToQueueItem(item.queueId) }
                    }
                }
            }
        }
        if (library.path.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(library.path.last().second, style = MaterialTheme.typography.titleLarge)
                TextButton({ library.back() }) { Text(say("Back", "Kembali")) }
            }
            if (library.items.isEmpty()) Text(say("Nothing shared here", "Tiada kandungan dikongsi di sini"))
            Shelf(library.items, library)
        } else {
            library.items.filter { !it.isBrowsable }.let { if (it.isNotEmpty()) { Text(say("From $name", "Dari $name"), style = MaterialTheme.typography.titleLarge); Shelf(it, library) } }
            library.shelves.forEach { (folder, items) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(folder.description.title?.toString() ?: name, style = MaterialTheme.typography.titleLarge)
                    TextButton({ library.open(folder) }) { Text(say("Open", "Buka")) }
                }
                Shelf(items, library)
            }
        }
        if (queue.isEmpty() && library.items.isEmpty() && library.path.isEmpty())
            Text(if (library.refused) say("Play a song in $name and its queue appears here.", "Mainkan satu lagu dalam $name dan gilirannya akan keluar di sini.")
                else say("$name shares no songs yet. Open it once and play a song.", "$name belum berkongsi lagu. Buka app itu sekali dan mainkan satu lagu."),
                style = MaterialTheme.typography.bodySmall)
        PlayedSongs(pkg, name)
    }
}

@Composable
private fun Shelf(items: List<MediaBrowser.MediaItem>, library: Library) = LazyRow(Modifier.reveal(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    itemsIndexed(items) { _, item ->
        val d = item.description
        MediaCard(d.title?.toString().orEmpty(), d.subtitle?.toString().orEmpty(), d.iconBitmap ?: d.iconUri, false, !item.isPlayable) { library.open(item) }
    }
}

/** What this app has really played on the tablet. A tap plays it again in the app. */
@Composable
private fun PlayedSongs(pkg: String, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Played.open(context) }
    val songs = Played.list.filter { it.first == pkg }.take(30)
    if (songs.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(say("Played in $name", "Pernah dimainkan di $name"), style = MaterialTheme.typography.titleLarge)
        TextButton({ Played.clear(context) }) { Text(say("Clear", "Kosongkan")) }
    }
    LazyRow(Modifier.reveal(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(songs) { _, s -> MediaCard(s.second, s.third, null, false, false) { scope.launch { sendSong(context, pkg, s.second, s.third) } } }
    }
}
