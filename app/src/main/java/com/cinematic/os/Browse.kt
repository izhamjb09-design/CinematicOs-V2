package com.cinematic.os

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** The one search field used everywhere: a quiet pill with an icon and a clear button. */
@Composable
fun SearchField(value: String, change: (String) -> Unit, hint: String, modifier: Modifier = Modifier, submit: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.widthIn(max = 640.dp).fillMaxWidth(), shape = CircleShape, color = colors.surface.copy(alpha = .72f),
        contentColor = colors.onBackground, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            LineIcon("search", colors.onBackground.copy(alpha = .7f), 20.dp)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(hint, color = colors.onBackground.copy(alpha = .55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground), cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit() }))
            }
            if (value.isNotEmpty()) IconButton({ change("") }, Modifier.semantics { contentDescription = say("Clear", "Kosongkan") }) { LineIcon("close", size = 18.dp) }
        }
    }
}

/** Pick any installed app. Used for streaming apps, games, the dock and the Home preview. */
@Composable
fun AppPicker(title: String, apps: List<App>, chosen: (App) -> Boolean, toggle: (App) -> Unit, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        KeepFullScreen()
        Surface(Modifier.padding(24.dp).widthIn(max = 760.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large),
            color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    TextButton(close) { Text(say("Done", "Selesai")) }
                }
                SearchField(query, { query = it }, tr("Search apps"))
                LazyVerticalGrid(GridCells.Adaptive(220.dp), Modifier.heightIn(max = 440.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(apps.filter { it.name.contains(query.trim(), true) }, key = { it.pkg }) { app ->
                        val on = chosen(app)
                        Surface({ toggle(app) }, shape = RoundedCornerShape(Radius.small),
                            color = if (on) MaterialTheme.colorScheme.primary.copy(alpha = .22f) else MaterialTheme.colorScheme.surfaceVariant) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                                Image(app.icon, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
                                Text(app.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (on) LineIcon("check", MaterialTheme.colorScheme.primary, 20.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> FeedStatus(feed: Feed<T>) {
    if (feed.data != null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (feed.failed) {
            Text(say("Could not load. Check the internet connection.", "Tidak dapat dimuatkan. Semak sambungan internet."))
            TextButton(feed.retry) { Text(say("Try again", "Cuba lagi")) }
        } else {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(say("Loading…", "Memuatkan…"))
        }
    }
}

// ---- Banner ----

class Slide(val key: String, val title: String, val subtitle: String, val image: Any?, val poster: Boolean = false,
            val icon: ImageBitmap? = null, val credit: String = "", val actions: List<Pair<String, () -> Unit>> = emptyList())

/** Wide banner: swipe it by hand, or let it move by itself. Tall posters are shown whole on the right over a dimmed copy. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Banner(slides: List<Slide>, tools: List<Pair<String, () -> Unit>>, empty: String) {
    val count = slides.size
    val pager = rememberPagerState { slides.size.coerceAtLeast(1) }
    val scope = rememberCoroutineScope()
    var paused by remember { mutableStateOf(false) }
    val perf = LocalPerf.current
    val page = pager.settledPage
    val calm = perf.level == AnimLevel.LOW || perf.reducedMotion
    fun go(to: Int) { scope.launch { if (calm) pager.scrollToPage(to.mod(count)) else pager.animateScrollToPage(to.mod(count)) } }
    if (!calm) WhileVisible(listOf(count, paused, page, pager.isScrollInProgress)) {
        if (count > 1 && !paused && !pager.isScrollInProgress) { delay(7000); go(page + 1) }
    }
    Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(Radius.large))
        .background(Brush.linearGradient(listOf(Color(0xFF14202E), Color(0xFF0A0E15))))) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { slides.getOrNull(it)?.key ?: "empty$it" }) { index -> SlideView(slides.getOrNull(index), tools, empty) }
        if (count > 1) CompositionLocalProvider(LocalContentColor provides Color.White) {
            Row(Modifier.align(Alignment.TopEnd).padding(14.dp), Arrangement.spacedBy(8.dp)) {
                @Composable fun round(icon: String, label: String, click: () -> Unit) = Surface(click, Modifier.size(42.dp).semantics { contentDescription = label },
                    shape = CircleShape, color = Color(0x80080B10), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon(icon, size = 18.dp) } }
                round("left", tr("Previous")) { go(page - 1) }
                round(if (paused) "play" else "pause", if (paused) tr("Play") else tr("Pause")) { paused = !paused }
                round("right", tr("Next")) { go(page + 1) }
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(20.dp), Arrangement.spacedBy(5.dp)) {
                repeat(count) { val on = it == pager.currentPage; Box(Modifier.size(if (on) 18.dp else 6.dp, 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 1f else .4f))) }
            }
        }
    }
}

@Composable
private fun SlideView(slide: Slide?, tools: List<Pair<String, () -> Unit>>, empty: String) {
    Box(Modifier.fillMaxSize()) {
        if (slide?.image != null) {
            AsyncImage(slide.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (slide.poster) .35f else 1f)
            if (slide.poster) AsyncImage(slide.image, null, Modifier.align(Alignment.CenterEnd).padding(end = 188.dp, top = 24.dp, bottom = 24.dp)
                .fillMaxHeight().clip(RoundedCornerShape(Radius.medium)), contentScale = ContentScale.Fit)
        } else if (slide?.icon != null) Image(slide.icon, null, Modifier.align(Alignment.CenterEnd).padding(end = 188.dp).size(170.dp)
            .clip(RoundedCornerShape(36.dp)))
        // Keeps the text readable on any picture
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xD9080B10), Color(0x66080B10), Color.Transparent))))
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            val white = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF10141B))
            val dim = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = .16f), contentColor = Color.White)
            Column(Modifier.align(Alignment.BottomStart).padding(28.dp).fillMaxWidth(.6f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(slide?.title ?: empty, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!slide?.subtitle.isNullOrEmpty()) Text(slide!!.subtitle, color = Color.White.copy(alpha = .8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    slide?.actions?.forEach { (name, click) -> Button(click, colors = white) { Text(name, maxLines = 1) } }
                    tools.forEach { (name, click) -> Button(click, colors = dim) { Text(name, maxLines = 1) } }
                }
            }
            if (!slide?.credit.isNullOrEmpty()) Text(slide!!.credit, Modifier.align(Alignment.TopStart).padding(horizontal = 28.dp, vertical = 16.dp),
                color = Color.White.copy(alpha = .6f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

private val channels = mapOf("com.netflix.mediaclient" to "Netflix", "com.disney.disneyplus" to "Disney+", "com.vuclip.viu" to "Viu",
    "com.iqiyi.i18n" to "iQIYI", "com.amazon.avod.thirdpartyclient" to "Prime Video", "com.google.android.youtube" to "YouTube",
    "com.tencent.qqlivei18n" to "Tencent QQ", "com.bstar.intl" to "Bilibili", "com.apple.atve.androidtv.appletv" to "Apple TV")

/** Home banner. Each chosen app gets current titles, chart songs or its store pictures from the internet. */
@Composable
fun LivePreview(apps: List<App>, isMusic: (App) -> Boolean, open: (App) -> Unit, browse: (App) -> Unit, choose: () -> Unit) {
    val context = LocalContext.current
    val feed = rememberFeed(apps.map { it.pkg } to malay) {
        var problem: Exception? = null
        suspend fun <T> attempt(load: suspend () -> T): T? = try { load() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { problem = e; null }
        val groups = apps.map { app ->
            val go = listOfNotNull(say("Open ", "Buka ") + app.name to { open(app) }, if (app.pkg in sites) say("Browse here", "Lihat di sini") to { browse(app) } else null)
            val channel = channels[app.pkg]
            val shows = if (channel == null) emptyList() else attempt { Feeds.week(context) }.orEmpty().filter { it.channel == channel }.take(4)
            val songs = if (isMusic(app)) attempt { Feeds.songs(context, "") }.orEmpty().take(4) else emptyList()
            when {
                shows.isNotEmpty() -> shows.map { Slide("${app.pkg}${it.id}", it.title, say("New this week on ", "Baharu minggu ini di ") + "${it.channel} · ${it.detail}", it.image, true, credit = "TVmaze.com", actions = go) }
                songs.isNotEmpty() -> songs.map { Slide("${app.pkg}${it.id}", it.title, it.artist + say(" · Popular in Malaysia", " · Popular di Malaysia"), it.art, true, credit = "iTunes", actions = go) }
                else -> {
                    val page = attempt { Feeds.app(context, app) }
                    if (page == null || page.shots.isEmpty()) listOf(Slide(app.pkg, app.name, "", null, icon = app.icon, actions = go))
                    else page.shots.take(3).mapIndexed { n, shot -> Slide("${app.pkg}$n", app.name, page.about, shot, true, credit = say("App Store pictures", "Gambar App Store"), actions = go) }
                }
            }
        }
        // One slide from each app in turn
        val mixed = (0 until (groups.maxOfOrNull { it.size } ?: 0)).flatMap { n -> groups.mapNotNull { it.getOrNull(n) } }
        mixed to (problem != null)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Banner(feed.data?.first ?: apps.map { Slide(it.pkg, it.name, say("Loading…", "Memuatkan…"), null, icon = it.icon, actions = listOf(say("Open", "Buka") to { open(it) })) },
            listOf(say("Choose apps", "Pilih aplikasi") to choose), say("Choose apps to preview here", "Pilih aplikasi untuk dipaparkan di sini"))
        if (feed.data?.second == true) TextButton(feed.retry) { Text(say("Some previews could not load. Try again", "Sebahagian preview gagal dimuatkan. Cuba lagi")) }
    }
}

// ---- Movies ----

@Composable
fun ShowBrowser(watch: Set<String>, toggle: (String) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val feed = rememberFeed(query.trim(), if (query.isBlank()) 0 else 500) {
        if (query.isBlank()) Feeds.week(context).filter { it.channel in channels.values }.take(20) else Feeds.shows(context, query)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SearchField(query, { query = it }, say("Search shows and series", "Cari drama dan siri"))
        val title = query.trim()
        if (title.isNotEmpty() && title !in watch) TextButton({ toggle(title); query = "" }) {
            Text(say("Add \"$title\" to watchlist", "Tambah \"$title\" ke senarai tonton"))
        }
        Text(if (title.isEmpty()) say("New this week", "Baharu minggu ini") else say("Results", "Hasil carian"), style = MaterialTheme.typography.titleLarge)
        FeedStatus(feed)
        if (feed.data?.isEmpty() == true) Text(tr("No matches."))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(feed.data.orEmpty(), key = { it.id }) { show ->
                val saved = show.title in watch
                Column(Modifier.width(150.dp).clip(RoundedCornerShape(Radius.medium)).clickable { toggle(show.title) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        AsyncImage(show.image, null, Modifier.size(150.dp, 215.dp).clip(RoundedCornerShape(Radius.medium))
                            .background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                        Surface(Modifier.align(Alignment.TopEnd).padding(8.dp), shape = CircleShape, color = Color(0xB3080B10), contentColor = Color.White) {
                            Box(Modifier.padding(7.dp)) { LineIcon(if (saved) "check" else "plus", size = 16.dp) }
                        }
                    }
                    Text(show.title, Modifier.padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(listOf(show.channel, show.detail).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(start = 6.dp, end = 4.dp, bottom = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (watch.isNotEmpty()) {
            Text(tr("Watchlist"), style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(watch.sorted()) { InputChip(true, { toggle(it) }, { Text(it) }, trailingIcon = { LineIcon("close", size = 14.dp) }) }
            }
        }
        Text(say("Show data: TVmaze.com", "Data rancangan: TVmaze.com"), style = MaterialTheme.typography.labelSmall)
    }
}

// ---- Music ----

/** Asks the chosen music app to play a search. Falls back to YouTube Music on the web. */
fun playSong(context: Context, app: String, title: String, artist: String) {
    val query = "$title $artist"
    val sessions = runCatching {
        context.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(context, MediaListener::class.java))
    }.getOrNull().orEmpty()
    val live = sessions.firstOrNull {
        (app.isEmpty() || it.packageName == app) && ((it.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L
    }
    if (live != null) {
        live.transportControls.playFromSearch(query, Bundle())
        return toast(context, say("Sent to your music app", "Dihantar ke aplikasi muzik"))
    }
    val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
        .putExtra(MediaStore.EXTRA_MEDIA_TITLE, title).putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist).putExtra(SearchManager.QUERY, query)
    val search = Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, query)
    if (app.isNotEmpty()) { play.setPackage(app); search.setPackage(app) }
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query)))
    val tries = if (app.isNotEmpty()) listOf(play, search, web) else listOf(play, web)
    if (tries.none { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess })
        toast(context, say("No app can play this", "Tiada aplikasi boleh mainkan lagu ini"))
}

private class Sampler {
    var playing by mutableStateOf("")
    private var player: MediaPlayer? = null
    fun stop() { player?.release(); player = null; playing = "" }
    fun play(song: Song, failed: () -> Unit) {
        stop()
        playing = song.id
        val next = MediaPlayer()
        player = next
        runCatching {
            next.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            next.setOnPreparedListener { it.start() }
            next.setOnCompletionListener { stop() }
            next.setOnErrorListener { _, _, _ -> stop(); failed(); true }
            next.setDataSource(song.preview)
            next.prepareAsync()
        }.onFailure { stop(); failed() }
    }
}

@Composable
fun MusicBrowser(selected: String, apps: List<App>) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var album by remember { mutableStateOf<Album?>(null) }
    val sampler = remember { Sampler() }
    DisposableEffect(Unit) { onDispose { sampler.stop() } }
    val wait = if (query.isBlank()) 0L else 500L
    val now = rememberNowPlaying(selected)
    // Songs picked here go to the app that is playing, unless another one was chosen
    val app = selected.ifEmpty { now?.pkg.orEmpty() }
    // Without a search, the lists follow the artist that is playing
    val artist = now?.artist.orEmpty().trim()
    val term = query.trim().ifEmpty { artist }
    val albums = rememberFeed(term, wait) { Feeds.albums(context, term).ifEmpty { if (query.isBlank()) Feeds.albums(context, "") else emptyList() } }
    val songs = rememberFeed(term to album?.id, if (album == null) wait else 0) {
        album?.let { Feeds.tracks(context, it.id) } ?: Feeds.songs(context, term).ifEmpty { if (query.isBlank()) Feeds.songs(context, "") else emptyList() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppMusic(now, selected, apps)
        SearchField(query, { query = it; album = null }, say("Search songs, albums or artists", "Cari lagu, album atau artis"))
        Text(if (query.isBlank() && artist.isNotEmpty()) say("Albums from ", "Album daripada ") + artist else if (query.isBlank()) say("Popular albums", "Album popular") else say("Albums", "Album"), style = MaterialTheme.typography.titleLarge)
        FeedStatus(albums)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums.data.orEmpty(), key = { it.id }) { a ->
                Column(Modifier.width(140.dp).clip(RoundedCornerShape(Radius.medium)).clickable { album = if (album?.id == a.id) null else a },
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AsyncImage(a.art, null, Modifier.size(140.dp).clip(RoundedCornerShape(Radius.medium)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                    Text(a.title, Modifier.padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
                        color = if (album?.id == a.id) MaterialTheme.colorScheme.primary else Color.Unspecified)
                    Text(a.artist, Modifier.padding(start = 6.dp, end = 4.dp, bottom = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(album?.title ?: if (query.isBlank() && artist.isNotEmpty()) say("More from ", "Lagi daripada ") + artist else if (query.isBlank()) say("Popular songs", "Lagu popular") else say("Songs", "Lagu"),
                Modifier.weight(1f, false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            if (album != null) TextButton({ album = null }) { Text(say("Back", "Kembali")) }
        }
        FeedStatus(songs)
        if (songs.data?.isEmpty() == true) Text(tr("No matches."))
        BoxWithConstraints {
            val columns = if (maxWidth >= 720.dp) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                songs.data.orEmpty().chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { song ->
                            Surface({ sampler.stop(); playSong(context, app, song.title, song.artist) }, Modifier.weight(1f), shape = RoundedCornerShape(Radius.small),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = .6f), contentColor = MaterialTheme.colorScheme.onBackground) {
                                Row(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                    AsyncImage(song.art, null, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                                    Column(Modifier.weight(1f)) {
                                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                    }
                                    val on = sampler.playing == song.id
                                    if (song.preview.startsWith("https://")) TextButton({
                                        if (on) sampler.stop() else sampler.play(song) { toast(context, say("This sample could not play", "Cebisan ini tidak dapat dimainkan")) }
                                    }) { Text(if (on) say("Stop", "Henti") else say("30s", "30 saat")) }
                                }
                            }
                        }
                        if (row.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Text(say("Song details and samples provided courtesy of iTunes. Tap a song to play it in your music app.",
            "Maklumat dan cebisan lagu ihsan iTunes. Ketik lagu untuk mainkannya di aplikasi muzik anda."), style = MaterialTheme.typography.labelSmall)
    }
}
