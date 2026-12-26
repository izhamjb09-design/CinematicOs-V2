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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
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

/** The app the person chose for YouTube. [name] is null until one is chosen; [open] then asks first. YouTube is never opened in a browser. */
class Tube(val name: String?, val open: (String) -> Unit, val choose: () -> Unit)
val LocalTube = staticCompositionLocalOf { Tube(null, {}, {}) }

internal fun takers(c: Context, url: String) = runCatching { c.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE), android.content.pm.PackageManager.MATCH_ALL) }.getOrDefault(emptyList()).map { it.activityInfo }
/** Apps to choose from: those that take a YouTube link first, browsers left out. */
fun tubeApps(c: Context, apps: List<App>): List<App> {
    val browsers = takers(c, "https://example.com/").map { it.packageName }.toSet()
    val direct = takers(c, "https://www.youtube.com/watch?v=x").map { it.packageName }.toSet()
    return apps.filter { it.pkg !in browsers && it.pkg != c.packageName }.sortedByDescending { if (it.pkg in direct) 2 else if (it.real == "com.google.android.youtube") 1 else 0 }
}
/** Opens [url] in [app]. An app that does not take YouTube links simply opens, and the person is told. */
fun openTube(c: Context, app: App, url: String) {
    fun start(i: Intent?) = i != null && runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    // An app inside GBox or GSpace takes no links from outside, so only the app itself opens
    if (url.isNotEmpty() && !isShortcut(app.pkg)) {
        val uri = Uri.parse(url)
        val id = runCatching { uri.getQueryParameter("v") }.getOrNull()
        val part = takers(c, url).firstOrNull { it.packageName == app.pkg }
        if (start(Intent(Intent.ACTION_VIEW, uri).setPackage(app.pkg)) || part != null && start(Intent(Intent.ACTION_VIEW, uri).setClassName(part.packageName, part.name)) ||
            id != null && start(Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).setPackage(app.pkg))) return
    }
    val opened = VirtualAppBridge.launch(c, app.pkg, app.name).ok
    if (!opened) Toast.makeText(c, say("${app.name} could not be opened", "${app.name} tidak dapat dibuka"), Toast.LENGTH_SHORT).show()
    else if (url.isNotEmpty()) Toast.makeText(c, say("${app.name} does not take video links, so only the app was opened", "${app.name} tidak menerima link video, jadi hanya app dibuka"), Toast.LENGTH_LONG).show()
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
    val tube by rememberUpdatedState(LocalTube.current)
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
    LaunchedEffect(Unit) { delay(20_000); if (!ready) send("error", -2) }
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
                    // The player's own links open in the chosen YouTube app
                    if (request.hasGesture() && request.url.scheme == "https") { if (request.url.host.orEmpty().endsWith("youtube.com")) tube.open(request.url.toString()) else view(c, request.url.toString()) }
                    return true
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { web = null; send("error", -3); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, title: String?) {
                    val p = title.orEmpty().split('|')
                    if (p.size != 3) return
                    if (p[0] == "ready") { ready = true; PlayerGuard.end(c) }
                    android.util.Log.i("CineTrailer", "$id ${p[0]} ${p[1]}")
                    send(p[0], p[1].toIntOrNull() ?: 0)
                }
                override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                    if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) android.util.Log.i("CineTrailer", m.message().take(200))
                    return true
                }
            }
            loadDataWithBaseURL("$ORIGIN/", playerPage(id), "text/html", "utf-8", null)
            web = this
        }
    }, onRelease = { if (web === it) web = null; it.stopLoading(); it.destroy() })
}

/** Opens the store page of an app: AppGallery first, then any store, then the official website. */
private fun install(c: Context, pkg: String, web: String) {
    val tries = listOf(Intent(Intent.ACTION_VIEW, Uri.parse("appmarket://details?id=$pkg")), Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")), Intent(Intent.ACTION_VIEW, Uri.parse(web)))
    if (tries.none { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }) Toast.makeText(c, say("No store or browser could open this", "Tiada gedung app atau pelayar boleh membukanya"), Toast.LENGTH_SHORT).show()
}

@Composable
fun ContentPicture(t: Content, quality: Int, modifier: Modifier) {
    var spare by remember(t.key) { mutableStateOf(false) }
    AsyncImage(if (spare) t.spare else t.picture(quality), null, modifier, contentScale = ContentScale.Crop, onError = { spare = true })
}

/** Glass button on the dark picture. */
@Composable
private fun Glassy(click: () -> Unit, label: String? = null, words: @Composable RowScope.() -> Unit) = Surface(click, Modifier.semantics { label?.let { contentDescription = it } }, shape = CircleShape,
    color = Color.White.copy(alpha = .13f), contentColor = Color.White, border = BorderStroke(1.dp, Color.White.copy(alpha = .26f))) {
    Row(Modifier.heightIn(min = 44.dp).padding(horizontal = if (label == null) 18.dp else 13.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, words)
}

/** The app behind a title: a known streaming service, or null for a source without an app here. */
private class Home(val name: String, val pkg: String, val web: String)
private fun homeOf(source: String, apps: List<App>): Home? = knownSource(source)?.let { Home(it.name, it.pkgs.first(), it.web) }
    ?: apps.firstOrNull { it.name == source }?.let { Home(it.name, it.pkg, "https://appgallery.huawei.com/") }
    ?: channels.entries.firstOrNull { it.value == source }?.let { Home(source, it.key, sites[it.key]?.home ?: "https://appgallery.huawei.com/") }

/**
 * Hero of the Movies tab: words on the left, YouTube's player on the right, the title's own colours or scene behind both.
 * [active] is false when it is scrolled away, covered or another tab is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamHero(state: StreamState, config: StreamConfig, apps: List<App>, active: Boolean, watch: Set<String>, toggle: (String) -> Unit, choose: (Source) -> Unit, add: () -> Unit, openApp: (App) -> Unit, settings: () -> Unit) {
    val context = LocalContext.current
    val t = state.now
    var details by remember { mutableStateOf<Content?>(null) }
    details?.let { ContentDetails(it, config.quality, it.title in watch, { toggle(it.title) }) { details = null } }
    val problem = t != null && (t.video in state.broken || state.trouble)
    val hasVideo = t != null && t.video.isNotEmpty() && config.mode != 2
    val automatic = config.mode == 0 && !config.saver && (config.mobile || !metered(context))
    // Coming back from another app
    var left by remember { mutableStateOf(false) }
    val lifecycle = (context as androidx.activity.ComponentActivity).lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) left = true }
        lifecycle.addObserver(watcher); onDispose { lifecycle.removeObserver(watcher) }
    }
    val may = active && (config.resume || !left)
    LaunchedEffect(t?.key) { state.quiet = config.muted }
    LaunchedEffect(t?.key, may, config, problem) {
        if (t == null || !may || problem || !hasVideo || state.wanted == t.key) return@LaunchedEffect
        if (automatic && PlayerGuard.safe(context)) { delay(1800); state.wanted = t.key }
    }
    // Rotation: a video for the chosen time, a picture for at least twelve seconds
    LaunchedEffect(t?.key, may, state.playing, config, problem) {
        if (t == null || !may || !config.rotate || state.alone >= 20) return@LaunchedEffect
        val video = hasVideo && !problem && state.wanted == t.key
        if (hasVideo && !problem && config.mode == 1 && !video) return@LaunchedEffect // waits for the person
        if (video && (!state.playing || config.seconds == 0)) return@LaunchedEffect
        if (!video && hasVideo && !problem && automatic) return@LaunchedEffect // about to play
        delay(if (video) config.seconds * 1000L else maxOf(config.seconds, 12) * 1000L)
        state.alone++; state.next()
    }
    LaunchedEffect(state.playing) { if (state.playing && t != null) { delay(3000); FilmShelf.play(context, t) } }
    LaunchedEffect(config.mode) { if (config.mode == 2) { state.wanted = ""; state.playing = false } }
    // Left alone for a while, the player gives its memory back
    LaunchedEffect(active) { if (!active) { delay(20_000); state.wanted = ""; state.playing = false } }

    val tube = LocalTube.current
    val home = t?.let { homeOf(it.source, apps) }
    val app = home?.let { h -> state.sources.firstOrNull { it.name == h.name }?.app ?: apps.firstOrNull { it.real == h.pkg || it.pkg == h.pkg } }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            val wide = maxWidth > 760.dp
            val panel = if (wide) minOf(maxWidth * .55f, 700.dp) else maxWidth
            val words: @Composable (Modifier) -> Unit = { m ->
                Column(m, Arrangement.spacedBy(13.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.sources.forEach { s ->
                            val own = s.app ?: apps.firstOrNull { it.real in s.pkgs }
                            val on = s.name == state.source.name
                            Row(Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = .13f)).clickable { state.alone = 0; left = false; choose(s) }.padding(horizontal = 14.dp, vertical = 10.dp),
                                Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                if (own != null) Image(own.icon, null, Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
                                Text(s.name, color = if (on) Color(0xFF10141B) else Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        // An added app gets a preview of its own at once
                        Row(Modifier.clip(CircleShape).border(1.dp, Color.White.copy(alpha = .45f), CircleShape).clickable(onClick = add).padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 22.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            LineIcon("plus", Color.White, 15.dp); Text(say("Add app", "Tambah app"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    AnimatedContent(t, transitionSpec = { (fadeIn(tween(500, 200)) + slideInVertically(tween(600, 200)) { it / 10 }) togetherWith fadeOut(tween(220)) }, contentKey = { it?.key }, label = "title") { v ->
                        Column(Modifier.widthIn(max = 620.dp), Arrangement.spacedBy(9.dp)) {
                            Text(v?.title ?: when { state.failed && !online(context) -> say("No internet connection", "Tiada sambungan internet"); state.failed -> say("Trailers could not load", "Trailer tidak dapat dimuatkan")
                                state.list?.isEmpty() == true -> say("Nothing new from this source", "Tiada yang baharu daripada sumber ini"); else -> say("Loading…", "Memuatkan…") },
                                style = if ((v?.title?.length ?: 0) > 42) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (v != null) Text((listOf(v.source) + v.facts).joinToString("  ·  "), color = Color.White.copy(alpha = .85f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                            if (!v?.short.isNullOrEmpty()) Text(v!!.short, color = Color.White.copy(alpha = .76f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (state.failed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Glassy({ state.again++ }) { Text(say("Try again", "Cuba lagi")) } }
                    if (t != null) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Surface({ if (t.video.isNotEmpty()) tube.open("https://www.youtube.com/watch?v=${t.video}") else if (app != null) openApp(app) else if (t.link.isNotEmpty()) view(context, t.link) else if (home != null) install(context, home.pkg, home.web) },
                                shape = CircleShape, color = Color.White, contentColor = Color(0xFF10141B)) {
                                Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LineIcon("play", Color(0xFF10141B), 16.dp); Text(if (t.link.isEmpty() && t.video.isEmpty()) say("Open app", "Buka app") else say("Watch now", "Tonton sekarang")) }
                            }
                            if (home?.name == "YouTube") {
                                Glassy({ if (tube.name != null) tube.open("") else tube.choose() }) { Text(tube.name?.let { say("Open ", "Buka ") + it } ?: say("Choose YouTube app", "Pilih app YouTube")) }
                            } else if (home != null && t.link.isNotEmpty()) Glassy({ if (app != null) openApp(app) else install(context, home.pkg, home.web) }) { Text((if (app != null) say("Open ", "Buka ") else say("Install ", "Pasang ")) + home.name) }
                            Glassy({ details = t }) { Text(say("More details", "Butiran lanjut")) }
                            if (home?.name == "YouTube" && tube.name != null) Glassy(tube.choose) { Text(say("Change app", "Tukar app")) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glassy({ state.alone = 0; state.previous() }, say("Previous trailer", "Trailer sebelumnya")) { LineIcon("prev", Color.White.copy(alpha = if (state.hasBack) 1f else .35f), 18.dp) }
                            Glassy({ state.alone = 0; state.next() }, say("Next trailer", "Trailer seterusnya")) { LineIcon("next", size = 18.dp) }
                            if (hasVideo && state.wanted == t.key && !problem) Glassy({ state.quiet = !state.quiet }) { LineIcon("volume", size = 18.dp); Text(if (state.quiet) say("Unmute", "Buka suara") else say("Mute", "Senyapkan")) }
                            val liked = FilmShelf.liked.any { it.key == t.key }
                            Glassy({ FilmShelf.like(context, t) }, if (liked) say("Remove favourite", "Buang kegemaran") else say("Add favourite", "Jadikan kegemaran")) { Text(if (liked) "♥" else "♡", style = MaterialTheme.typography.titleMedium) }
                            Glassy(settings, say("Preview settings", "Tetapan preview")) { LineIcon("sliders", size = 18.dp) }
                        }
                    }
                }
            }
            val screen: @Composable () -> Unit = {
                Column(Modifier.width(panel), Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                        if (t != null) {
                            ContentPicture(t, config.quality, Modifier.fillMaxSize())
                            // Nothing is ever drawn over the player, as YouTube requires
                            if (state.wanted == t.key && !problem) key(t.key) {
                                TrailerPlayer(t.video, may, state.quiet, Modifier.fillMaxSize()) { kind, value ->
                                    if (kind == "state") { state.playing = value == 1; if (value == 0) { state.wanted = ""; if (config.rotate) { state.alone++; state.next() } } }
                                    else if (kind == "error") { state.wanted = ""; state.playing = false; if (value > 0) state.broken = state.broken + t.video else state.trouble = true }
                                }
                            } else if (!problem) Surface({ state.alone = 0; left = false; PlayerGuard.reset(context); state.wanted = t.key }, Modifier.align(Alignment.Center).size(80.dp).semantics { contentDescription = say("Play preview", "Main preview") },
                                shape = CircleShape, color = Color(0xB3080C16), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon("play", size = 32.dp) } }
                        }
                    }
                    if (t != null) Row(Modifier.heightIn(min = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(when {
                            t.video in state.broken -> say("YouTube does not allow this video to play here. Tap Watch now.", "YouTube tidak benarkan video ini main di sini. Ketik Tonton sekarang.")
                            state.trouble -> say("The preview could not load.", "Preview tidak dapat dimuatkan.")
                            t.official -> say("Official trailer · ", "Trailer rasmi · ") + t.channel + say(" on YouTube", " di YouTube")
                            else -> say("Official video · ", "Video rasmi · ") + t.channel + say(" on YouTube", " di YouTube")
                        }, Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        if (state.trouble) TextButton({ state.trouble = false; state.wanted = t.key }) { Text(say("Try again", "Cuba lagi")) }
                    }
                }
            }
            if (!hasVideo) Box(Modifier.heightIn(min = if (wide) 400.dp else 300.dp), Alignment.CenterStart) {
                words(Modifier.fillMaxWidth())
                // Without any picture of its own, the app stands there with its icon
                if (wide && t != null && app != null && t.wide.isEmpty() && t.poster.isEmpty()) Image(app.icon, null, Modifier.align(Alignment.CenterEnd).padding(end = panel / 2 - 95.dp).size(190.dp).clip(RoundedCornerShape(44.dp)))
            }
            else if (wide) Row(Modifier.heightIn(min = 400.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { words(Modifier.weight(1f)); screen() }
            else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { screen(); words(Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun ContentDetails(t: Content, quality: Int, saved: Boolean, keep: () -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val context = LocalContext.current
    val tube = LocalTube.current
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 860.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Row(Modifier.height(400.dp)) {
            if (t.poster.isNotEmpty()) AsyncImage(t.poster, null, Modifier.width(270.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(24.dp), Arrangement.spacedBy(12.dp)) {
                if (t.poster.isEmpty()) ContentPicture(t, quality, Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(Radius.medium)))
                Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Text((listOf(t.source, t.channel).distinct() + t.facts).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Column(Modifier.weight(1f).smoothScroll()) { Text(t.about.ifBlank { say("The source gave no description.", "Sumber ini tidak memberi sinopsis.") }) }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (t.video.isNotEmpty()) Button({ tube.open("https://www.youtube.com/watch?v=${t.video}") }) { Text(tube.name?.let { say("Watch in ", "Tonton di ") + it } ?: say("Watch on YouTube", "Tonton di YouTube")) }
                    FilledTonalButton(keep) { Text(if (saved) say("In watchlist", "Dalam senarai tonton") else say("Add to watchlist", "Tambah ke senarai tonton")) }
                    if (t.link.isNotEmpty() && (t.video.isEmpty() || t.poster.isNotEmpty())) TextButton({ view(context, t.link) }) { Text(if (t.source == "iTunes") "iTunes" else "TVmaze") }
                    TextButton(close) { Text(say("Close", "Tutup")) }
                }
            }
        }
    }
}

@Composable
private fun RowTitle(text: String) = Text(text, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)

/** A card that grows a little under a finger, a pointer or the keyboard. Tap shows it in the hero, hold opens the details. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContentCard(t: Content, tall: Boolean, quality: Int, on: Boolean, info: () -> Unit, pick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val lit = touch.collectIsFocusedAsState().value || touch.collectIsHoveredAsState().value || touch.collectIsPressedAsState().value
    val grow by animateFloatAsState(if (lit) 1.045f else 1f, tween(180), label = "card")
    val colors = MaterialTheme.colorScheme
    val width = if (tall) 168.dp else 280.dp
    Column(Modifier.width(width).graphicsLayer { scaleX = grow; scaleY = grow }.clip(RoundedCornerShape(Radius.medium)).hoverable(touch).combinedClickable(touch, null, onLongClick = info, onClick = pick), Arrangement.spacedBy(3.dp)) {
        val shape = RoundedCornerShape(Radius.medium)
        Box(Modifier.size(width, if (tall) 242.dp else 158.dp).clip(shape).background(colors.surfaceVariant).border(if (on || lit) 2.dp else 0.dp, if (on) colors.primary else if (lit) Color.White.copy(alpha = .7f) else Color.Transparent, shape)) {
            if (tall && t.poster.isNotEmpty()) AsyncImage(t.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else ContentPicture(t, if (quality == 1) 0 else quality, Modifier.fillMaxSize())
            if (tall && t.video.isNotEmpty()) Text("Trailer", Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Color(0xCC080B10)).padding(horizontal = 9.dp, vertical = 4.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
        Text(t.title, Modifier.padding(horizontal = 4.dp), color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text((listOf(t.source) + t.facts.filter { !it.endsWith("min") }.take(3)).joinToString(" · "), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp), color = colors.onBackground.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ContentRow(title: String, list: List<Content>, tall: Boolean, quality: Int, now: String?, info: (Content) -> Unit, pick: (Content) -> Unit) {
    if (list.isEmpty()) return
    Column(Modifier.reveal(), Arrangement.spacedBy(10.dp)) {
        if (title.isNotEmpty()) RowTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
            items(list, key = { it.key }, contentType = { if (tall) 1 else 0 }) { t -> ContentCard(t, tall, quality, t.key == now, { info(t) }) { pick(t) } }
        }
    }
}

/** Trailers with the most views first; these are YouTube's own numbers. */
@Composable
fun TrendingTrailers(state: StreamState, quality: Int, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    val videos = remember(state.list) { state.list.orEmpty().filter { it.key.startsWith("v") }.sortedWith(compareByDescending<Content> { it.official }.thenByDescending { it.views }) }
    ContentRow((if (videos.all { it.official }) say("Trending trailers", "Trailer sohor kini") else if (videos.none { it.official }) say("Latest official videos", "Video rasmi terbaharu") else say("Trailers and official videos", "Trailer dan video rasmi")) + " · " + state.source.name, videos, false, quality, state.now?.key, { info = it }, pick)
}

/** Ten categories in one row of names; only the opened one is loaded. */
@Composable
fun CategoryRow(sources: List<Source>, quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    val context = LocalContext.current
    var at by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    val feed = rememberFeed(Triple(at, if (at == 9) watch else null, sources.map { it.name })) { loadCategory(context, at, watch, sources) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { categories.forEachIndexed { i, name -> FilterChip(at == i, { at = i }, { Text(name) }) } }
        val list = feed.data
        // Room for the row stays the same while it loads, so nothing jumps
        Box(Modifier.fillMaxWidth().heightIn(min = 296.dp)) {
            if (list == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (feed.failed) { Text(say("Could not load. Check the internet connection.", "Tidak dapat dimuatkan. Semak sambungan internet."), color = MaterialTheme.colorScheme.onBackground); TextButton(feed.retry) { Text(say("Try again", "Cuba lagi")) } }
                else { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text(say("Loading…", "Memuatkan…"), color = MaterialTheme.colorScheme.onBackground) }
            } else if (list.isEmpty()) Text(if (at == 9) say("Add shows to your watchlist and matching titles appear here.", "Tambah drama ke senarai tonton, dan tajuk yang sepadan akan keluar di sini.") else say("The sources list nothing here this week.", "Sumber tidak menyenaraikan apa-apa di sini minggu ini."), color = MaterialTheme.colorScheme.onBackground)
            else ContentRow("", list, at != 8, quality, now, { info = it }, pick)
        }
    }
}

@Composable
fun LibraryRows(quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    if (FilmShelf.liked.isEmpty() && FilmShelf.picked.isEmpty() && FilmShelf.played.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(20.dp)) {
        ContentRow(say("Your favourites", "Kegemaran anda"), FilmShelf.liked, false, quality, now, { info = it }, pick)
        ContentRow(say("Recently selected", "Baru dipilih"), FilmShelf.picked.take(15), false, quality, now, { info = it }, pick)
        ContentRow(say("Recently played trailers", "Trailer yang baru dimainkan"), FilmShelf.played.take(15), false, quality, now, { info = it }, pick)
    }
}

class StreamKeys(val mode: (Int) -> Unit, val rotate: (Boolean) -> Unit, val seconds: (Int) -> Unit, val muted: (Boolean) -> Unit, val wifi: (Boolean) -> Unit, val saver: (Boolean) -> Unit, val resume: (Boolean) -> Unit, val picture: (Int) -> Unit)

@Composable
fun ColumnScope.StreamSettings(config: StreamConfig, set: StreamKeys) {
    val context = LocalContext.current
    PanelChoice(say("Trailers in the Movies tab", "Trailer dalam tab Filem"), listOf(say("Play automatically", "Main automatik"), say("Only when I tap", "Bila saya ketik sahaja"), say("Posters only", "Poster sahaja")), config.mode) { if (it == 0) PlayerGuard.reset(context); set.mode(it) }
    val tube = LocalTube.current
    PanelRow(say("App for YouTube", "App untuk YouTube"), tube.name ?: say("Not chosen yet", "Belum dipilih"), "play", Color(0xFFD8475C)) { tube.choose() }
    PanelSwitch(say("Automatic rotation", "Tukar automatik"), say("Moves to another title after a while", "Bertukar ke tajuk lain selepas seketika"), config.rotate, set.rotate)
    if (config.rotate) { val times = listOf(15, 30, 60, 0); PanelChoice(say("Preview time", "Tempoh preview"), listOf("15s", "30s", "60s", say("To the end", "Hingga tamat")), times.indexOf(config.seconds)) { set.seconds(times[it]) } }
    PanelSwitch(say("Start muted", "Mula tanpa suara"), say("Sound can be turned on for each trailer", "Suara boleh dibuka pada setiap trailer"), config.muted, set.muted)
    PanelSwitch(say("Wi-Fi only", "Wi-Fi sahaja"), say("Nothing plays by itself on mobile data", "Tiada video main sendiri guna data mudah alih"), !config.mobile, set.wifi)
    PanelSwitch(say("Data saver", "Jimat data"), say("Small pictures and no automatic play", "Gambar kecil dan tiada main automatik"), config.saver, set.saver)
    PanelSwitch(say("Continue on return", "Sambung bila kembali"), say("Preview goes on after you come back from an app", "Preview diteruskan selepas anda kembali daripada app"), config.resume, set.resume)
    PanelChoice(say("Picture quality", "Kualiti gambar"), listOf(say("Automatic", "Automatik"), say("Sharpest", "Paling jelas"), say("Small", "Kecil")), config.picture, set.picture)
    Text(say("YouTube itself chooses the quality of its videos.", "Kualiti video dipilih oleh YouTube sendiri."), Modifier.padding(horizontal = 14.dp), color = LocalContentColor.current.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
    PanelRow(say("Clear preview cache", "Kosongkan cache preview"), say("Saved pictures and lists", "Gambar dan senarai yang disimpan"), "restore", Color(0xFF7A7F8A)) { Toast.makeText(context, say("Freed ", "Dikosongkan ") + formatBytes(clearPreviews(context)), Toast.LENGTH_SHORT).show() }
    PanelRow(say("Clear trailer history", "Kosongkan sejarah trailer"), say("Recently selected and played", "Baru dipilih dan dimainkan"), "close", Color(0xFFC8553D)) { FilmShelf.forget(context); Toast.makeText(context, say("History cleared", "Sejarah dikosongkan"), Toast.LENGTH_SHORT).show() }
    Text(say("The streaming services offer no public trailer service to other apps, so their official YouTube channels are used. Your progress inside those apps is not available here. YouTube may show ads in its player.",
        "Perkhidmatan strim tidak menyediakan trailer awam untuk app lain, jadi saluran YouTube rasmi mereka digunakan. Kemajuan tontonan anda dalam app itu tidak boleh dilihat di sini. YouTube mungkin memaparkan iklan dalam pemainnya."),
        Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = LocalContentColor.current.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
}
