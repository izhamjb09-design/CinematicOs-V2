package com.cinematic.os

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private fun view(c: Context, url: String, pkg: String? = null) {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (listOfNotNull(pkg?.let { Intent(i).setPackage(it) }, i).none { runCatching { c.startActivity(it) }.isSuccess })
        Toast.makeText(c, say("Can't open this on this device", "Tidak boleh dibuka pada peranti ini"), Toast.LENGTH_SHORT).show()
}

private const val ORIGIN = "https://com.cinematic.os"
/** The page around YouTube's own player. It reports through its title, so no code of the launcher is open to the web. */
private fun playerPage(id: String) = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%;border:0;display:block}</style></head><body><div id="p"></div><script>
var n=0,p,go=false;function say(k,v){document.title=k+'|'+v+'|'+(++n)}
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',host:'https://www.youtube.com',playerVars:{playsinline:1,rel:0,fs:0,origin:'$ORIGIN'},
events:{onReady:function(){p.mute();say('ready',0);if(go)p.playVideo()},onStateChange:function(e){say('state',e.data)},onError:function(e){say('error',e.data)}}})}
function start(){go=true;if(p&&p.playVideo)p.playVideo()}function rest(){go=false;if(p&&p.pauseVideo)p.pauseVideo()}
function quiet(q){if(p&&p.mute){if(q)p.mute();else{p.unMute();p.setVolume(100)}}}
</script><script src="https://www.youtube.com/iframe_api" onerror="say('error',-1)"></script></body></html>"""

/** YouTube's embedded player. It starts muted, waits while [active] is false and is destroyed when it leaves the page. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TrailerPlayer(id: String, active: Boolean, quiet: Boolean, modifier: Modifier, event: (String, Int) -> Unit) {
    val context = LocalContext.current
    val send by rememberUpdatedState(event)
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    val lifecycle = (context as androidx.activity.ComponentActivity).lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { web?.evaluateJavascript("rest()", null); web?.onPause() }
            else if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) web?.onResume()
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher); PlayerGuard.end(context) }
    }
    LaunchedEffect(ready, active) { if (ready) web?.evaluateJavascript(if (active) "start()" else "rest()", null) }
    LaunchedEffect(ready, quiet) { if (ready) web?.evaluateJavascript("quiet($quiet)", null) }
    LaunchedEffect(Unit) { delay(15_000); if (!ready) send("error", -2) }
    val shown by animateFloatAsState(if (ready) 1f else 0f, tween(500), label = "player")
    AndroidView(modifier = modifier.graphicsLayer { alpha = shown }, factory = { c ->
        PlayerGuard.begin(c)
        WebView(c).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame && !request.hasGesture()) return false
                    // The player's own links open in YouTube
                    if (request.hasGesture() && request.url.scheme == "https") view(c, request.url.toString())
                    return true
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { web = null; send("error", -3); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, title: String?) {
                    val p = title.orEmpty().split('|')
                    if (p.size != 3) return
                    if (p[0] == "ready") { ready = true; PlayerGuard.end(c) }
                    send(p[0], p[1].toIntOrNull() ?: 0)
                }
            }
            loadDataWithBaseURL("$ORIGIN/", playerPage(id), "text/html", "utf-8", null)
            web = this
        }
    }, onRelease = { if (web === it) web = null; it.stopLoading(); it.destroy() })
}

@Composable
private fun TrailerPicture(t: Trailer, small: Boolean, modifier: Modifier) {
    var spare by remember(t.id) { mutableStateOf(false) }
    AsyncImage(if (spare) t.spare else t.picture(small), null, modifier, contentScale = ContentScale.Crop, onError = { spare = true })
}

@Composable
private fun rememberThumb(t: Trailer?): Bitmap? {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, t?.id) {
        value = null
        if (t != null) value = try { (context.imageLoader.execute(ImageRequest.Builder(context).data(t.picture(true)).allowHardware(false).size(160).build()).drawable as? BitmapDrawable)?.bitmap }
            catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }
    return art
}

private val white @Composable get() = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF10141B))
private val line @Composable get() = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
private val edge = BorderStroke(1.dp, Color.White.copy(alpha = .45f))

/** The large banner of Home. [active] is false when it is scrolled away, covered or another tab is open. */
@Composable
fun StreamHero(state: StreamState, config: StreamConfig, apps: List<App>, active: Boolean, choose: (Int) -> Unit, openApp: (App) -> Unit, settings: () -> Unit) {
    val context = LocalContext.current
    val t = state.now
    val source = sources[state.source]
    val app = apps.firstOrNull { it.pkg in source.pkgs }
    var details by remember { mutableStateOf<Trailer?>(null) }
    details?.let { TrailerDetails(it, { view(context, it.link, "com.google.android.youtube") }) { details = null } }
    val problem = t != null && t.id in state.broken
    // Plays by itself only when chosen in settings, on Wi-Fi (or with permission) and with the banner in view
    LaunchedEffect(t?.id, active, config) {
        if (t == null || !active || problem || state.wanted == t.id) return@LaunchedEffect
        if (config.mode == 0 && !config.saver && state.row < 3 && PlayerGuard.safe(context) && (config.mobile || !metered(context))) { delay(2200); state.row++; state.wanted = t.id }
    }
    LaunchedEffect(config.mode) { if (config.mode == 2) state.wanted = "" }
    // A banner left for a while gives its memory back
    LaunchedEffect(active) { if (!active) { delay(20_000); state.wanted = "" } }
    val watch = {
        if (state.source == 2 && t != null) view(context, t.link, "com.google.android.youtube")
        else if (app != null) openApp(app) else view(context, source.web)
    }
    val art = rememberThumb(t)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.large)).background(Color(0xFF0A0E17))) {
        CompositionLocalProvider(LocalSongWall provides 2) { if (t != null && art != null) SongWallpaper(t.id, art, active, Modifier.matchParentSize()) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xD9080C16), Color(0x73080C16)))))
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(24.dp)) {
                val wide = maxWidth > 760.dp
                val panel = if (wide) minOf(maxWidth * .53f, 660.dp) else maxWidth
                val words: @Composable (Modifier) -> Unit = { m ->
                    Column(m, Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            sources.forEachIndexed { i, s ->
                                val own = apps.firstOrNull { it.pkg in s.pkgs }
                                Row(Modifier.clip(CircleShape).background(if (i == state.source) Color.White else Color.White.copy(alpha = .14f)).clickable { state.row = 0; choose(i) }.padding(horizontal = 14.dp, vertical = 9.dp),
                                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                    if (own != null) Image(own.icon, null, Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
                                    Text(s.name, color = if (i == state.source) Color(0xFF10141B) else Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        AnimatedContent(t, transitionSpec = { (fadeIn(tween(450, 150)) + slideInVertically(tween(500, 150)) { it / 10 }) togetherWith fadeOut(tween(200)) }, contentKey = { it?.id }, label = "trailer") { v ->
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text(v?.title ?: if (state.failed) say("Trailers could not load", "Trailer tidak dapat dimuatkan") else if (state.list?.isEmpty() == true) say("No trailers now", "Tiada trailer sekarang") else say("Loading…", "Memuatkan…"),
                                    style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                if (v != null) Text(source.name + " · " + v.channel + " · " + v.line(), color = Color.White.copy(alpha = .82f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                if (!v?.short.isNullOrEmpty()) Text(v!!.short, color = Color.White.copy(alpha = .75f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            if (t != null || app != null) Button(watch, colors = white) { LineIcon("play", Color(0xFF10141B), 16.dp); Spacer(Modifier.width(8.dp)); Text(if (state.source == 2) say("Watch now", "Tonton sekarang") else say("Open ", "Buka ") + source.name) }
                            if (t != null) OutlinedButton({ details = t }, colors = line, border = edge) { Text(say("More details", "Butiran lanjut")) }
                            if (state.failed) OutlinedButton({ state.again++ }, colors = line, border = edge) { Text(say("Try again", "Cuba lagi")) }
                        }
                    }
                }
                val screen: @Composable () -> Unit = {
                    Column(Modifier.width(panel), Arrangement.spacedBy(8.dp)) {
                        val playing = t != null && state.wanted == t.id && !problem
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Color.Black)) {
                            if (t != null) TrailerPicture(t, config.saver, Modifier.fillMaxSize())
                            // Nothing is ever drawn over the player, as YouTube requires
                            if (playing) key(t!!.id) {
                                TrailerPlayer(t.id, active, state.quiet, Modifier.fillMaxSize()) { kind, value ->
                                    if (kind == "error") { state.broken = state.broken + t.id; state.wanted = "" }
                                    else if (kind == "state" && value == 0) { state.wanted = ""; if (config.mode == 0 && state.row < 3) state.next() }
                                }
                            } else if (t != null && config.mode != 2 && !problem) Surface({ state.row = 0; PlayerGuard.reset(context); state.wanted = t.id }, Modifier.align(Alignment.Center).size(76.dp).semantics { contentDescription = say("Play preview", "Main preview") },
                                shape = CircleShape, color = Color(0xB3080C16), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon("play", size = 30.dp) } }
                        }
                        Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                            Text(when {
                                problem -> say("This video does not allow previews here. Open it in YouTube.", "Video ini tidak membenarkan preview di sini. Buka di YouTube.")
                                t == null -> ""
                                t.trailer -> say("Official trailer · ", "Trailer rasmi · ") + t.channel + say(" on YouTube", " di YouTube")
                                else -> say("Official video · ", "Video rasmi · ") + t.channel + say(" on YouTube", " di YouTube")
                            }, Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            if (problem) TextButton({ view(context, t!!.link, "com.google.android.youtube") }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("YouTube") }
                            if (playing) TextButton({ state.quiet = !state.quiet }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text(if (state.quiet) say("Sound on", "Buka suara") else say("Mute", "Senyap")) }
                            if ((state.list?.size ?: 0) > 1) IconButton({ state.row = 0; state.next() }, Modifier.semantics { contentDescription = say("Next trailer", "Trailer seterusnya") }) { LineIcon("next", size = 20.dp) }
                            IconButton(settings, Modifier.semantics { contentDescription = say("Preview settings", "Tetapan preview") }) { LineIcon("sliders", size = 20.dp) }
                        }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f)); screen() }
                else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { screen(); words(Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun TrailerDetails(t: Trailer, watch: () -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 780.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.heightIn(max = 560.dp).padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Text(t.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
            Text(t.channel + " · " + t.line(), style = MaterialTheme.typography.labelLarge)
            Column(Modifier.weight(1f, false).smoothScroll()) { Text(t.about.ifBlank { say("The channel gave no description.", "Saluran ini tidak memberi penerangan.") }) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(watch) { Text(say("Watch on YouTube", "Tonton di YouTube")) }
                TextButton(close) { Text(say("Close", "Tutup")) }
            }
        }
    }
}

@Composable
private fun RowTitle(text: String) = Text(text, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)

@Composable
private fun TrailerRow(title: String, list: List<Trailer>, saver: Boolean, now: String?, pick: (Trailer) -> Unit) {
    if (list.isEmpty()) return
    Column(Modifier.reveal(), Arrangement.spacedBy(10.dp)) {
        RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.id }) { t ->
                Column(Modifier.width(248.dp).clip(RoundedCornerShape(Radius.medium)).clickable { pick(t) }, Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(248.dp, 140.dp).clip(RoundedCornerShape(Radius.medium)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        TrailerPicture(t, true.takeIf { saver } ?: false, Modifier.fillMaxSize())
                        if (t.id == now) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.primary))
                    }
                    Text(t.title, Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(t.line(), Modifier.padding(start = 4.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .65f), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun PosterCard(image: String, title: String, under: String, click: () -> Unit) {
    Column(Modifier.width(150.dp).clip(RoundedCornerShape(Radius.medium)).clickable(onClick = click), Arrangement.spacedBy(3.dp)) {
        AsyncImage(image, null, Modifier.size(150.dp, 215.dp).clip(RoundedCornerShape(Radius.medium)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
        Text(title, Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text(under, Modifier.padding(start = 4.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .65f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
    }
}

/** Trailers with the most views first; these are YouTube's own numbers. */
@Composable
fun TrendingTrailers(state: StreamState, saver: Boolean, pick: (Trailer) -> Unit) =
    TrailerRow(if (state.list?.any { it.trailer } == false) say("Latest official videos", "Video rasmi terbaharu") else say("Trending trailers", "Trailer sohor kini"),
        remember(state.list) { state.list.orEmpty().sortedByDescending { it.views }.take(12) }, saver, state.now?.id, pick)

/** The rows further down Home. Each one loads only when it comes into view. */
@Composable
fun StreamRows(state: StreamState, saver: Boolean, watch: Set<String>, apps: List<App>, open: (App) -> Unit, toggle: (String) -> Unit, pick: (Trailer) -> Unit) {
    val context = LocalContext.current
    val source = sources[state.source]
    var chosen by remember { mutableStateOf<Show?>(null) }
    var film by remember { mutableStateOf<Film?>(null) }
    chosen?.let { s -> ShowDetails(s, s.title in watch, apps.find { channels[it.pkg] == s.channel }, { toggle(s.title) }, open) { chosen = null } }
    film?.let { f -> FilmDetails(f, { view(context, f.link) }) { film = null } }
    val week = rememberFeed(Unit) { Feeds.week(context) }
    val movies = rememberFeed(Unit) { Feeds.movies(context) }
    // Recommended: this week's shows that share a genre with the person's own watchlist
    val liked = rememberFeed(watch, 300) { watch.take(5).flatMap { title -> Feeds.shows(context, title).firstOrNull()?.genres.orEmpty() }.groupingBy { it }.eachCount() }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(18.dp)) {
        TrailerRow(say("Recently added", "Baru ditambah") + " · " + source.name, remember(state.list) { state.list.orEmpty().take(12) }, saver, state.now?.id, pick)
        @Composable fun shows(title: String, list: List<Show>) {
            if (list.isNotEmpty()) Column(Modifier.reveal(), Arrangement.spacedBy(10.dp)) {
                RowTitle(title)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(list, key = { it.id }) { s -> PosterCard(s.image, s.title, listOf(if (s.rating.isEmpty()) "" else "★ ${s.rating}", s.channel, s.detail).filter { it.isNotEmpty() }.joinToString(" · ")) { chosen = s } } }
            }
        }
        val names = if (state.source == 2) channels.values.toSet() else setOf(source.name)
        shows(say("Drama series", "Siri drama") + if (state.source == 2) "" else " · " + source.name, week.data.orEmpty().filter { it.channel in names }.take(15))
        movies.data.orEmpty().let { list ->
            if (list.isNotEmpty()) Column(Modifier.reveal(), Arrangement.spacedBy(10.dp)) {
                RowTitle(say("Popular movies in Malaysia", "Filem popular di Malaysia"))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(list, key = { it.link }) { f -> PosterCard(f.art, f.title, listOf(f.genre, f.date.take(4)).filter { it.isNotEmpty() }.joinToString(" · ")) { film = f } } }
            }
        }
        val taste = liked.data.orEmpty()
        shows(say("Recommended from your watchlist", "Dicadangkan daripada senarai tonton anda"),
            if (taste.isEmpty()) emptyList() else week.data.orEmpty().filter { it.title !in watch && it.genres.any(taste::containsKey) }.sortedByDescending { s -> s.genres.sumOf { taste[it] ?: 0 } }.take(15))
        Text(say("Trailers: official YouTube channels. Series: TVmaze.com. Movies: iTunes.", "Trailer: saluran YouTube rasmi. Siri: TVmaze.com. Filem: iTunes."), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .6f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun FilmDetails(f: Film, open: () -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 780.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Row(Modifier.height(360.dp)) {
            AsyncImage(f.art, null, Modifier.width(240.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(24.dp), Arrangement.spacedBy(12.dp)) {
                Text(f.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                FactRow(listOf(f.genre, f.date.take(10)).filter { it.isNotEmpty() })
                Column(Modifier.weight(1f).smoothScroll()) { Text(f.about) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(open) { Text(say("Open on iTunes", "Buka di iTunes")) }; TextButton(close) { Text(say("Close", "Tutup")) } }
            }
        }
    }
}

@Composable
fun ColumnScope.StreamSettings(home: Boolean, config: StreamConfig, setHome: (Boolean) -> Unit, setMode: (Int) -> Unit, setMobile: (Boolean) -> Unit, setSaver: (Boolean) -> Unit) {
    val context = LocalContext.current
    PanelSwitch(say("Streaming previews on Home", "Preview strim di Utama"), say("Off brings back the earlier app banner", "Matikan untuk guna banner app yang lama"), home, setHome)
    if (home) {
        PanelChoice(say("Preview", "Preview"), listOf(say("By itself, muted", "Main sendiri tanpa suara"), say("Only when I tap", "Bila saya ketik sahaja"), say("Posters only", "Poster sahaja")), config.mode) { if (it == 0) PlayerGuard.reset(context); setMode(it) }
        PanelSwitch(say("Play on mobile data", "Main guna data mudah alih"), say("Otherwise only on Wi-Fi", "Jika mati, hanya guna Wi-Fi"), config.mobile, setMobile)
        PanelSwitch(say("Data saver", "Jimat data"), say("Small pictures, nothing plays by itself", "Gambar kecil dan tiada video main sendiri"), config.saver, setSaver)
        Text(say("Viu and iQIYI offer no public trailer service to other apps, so their official YouTube channels are used. Continue Watching is not possible: these apps keep your progress to themselves. YouTube may show ads in its player.",
            "Viu dan iQIYI tidak menyediakan perkhidmatan trailer awam untuk app lain, jadi saluran YouTube rasmi mereka digunakan. Sambung Tonton tidak dapat dibuat kerana app itu tidak berkongsi kemajuan tontonan anda. YouTube mungkin memaparkan iklan dalam pemainnya."),
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = LocalContentColor.current.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
    }
}
