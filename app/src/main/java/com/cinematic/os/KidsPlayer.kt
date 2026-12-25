package com.cinematic.os

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Read by the rest of the launcher: moving backgrounds, dock and screensaver stay out of the way of a video. */
object KidsNow {
    var watching by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var full by mutableStateOf(false)
}

private const val LOADING = 0; private const val PLAYING = 1; private const val PAUSED = 2; private const val ENDED = 3; private const val FAILED = 4

/** Handle on the one web view that may exist. */
private class Remote { var web: WebView? = null; fun run(code: String) { web?.evaluateJavascript("if(window.$code)$code()", null) } }

private fun trouble(code: Int) = when (code) {
    100 -> say("This video is no longer on YouTube.", "Video ini sudah tiada di YouTube.")
    101, 150 -> say("YouTube does not allow this video to play here.", "YouTube tidak membenarkan video ini dimainkan di sini.")
    153 -> say("YouTube did not recognise the player page. The parent can check its address in the settings.", "YouTube tidak mengenali halaman pemain. Penjaga boleh menyemak alamatnya dalam tetapan.")
    -1, -2, -4 -> say("The player could not load. Check the internet connection.", "Pemain tidak dapat dimuatkan. Semak sambungan internet.")
    -3 -> say("The tablet's web engine stopped.", "Enjin web tablet ini terhenti.")
    -5 -> say("This tablet has no web engine (WebView), which the player needs.", "Tablet ini tiada enjin web (WebView) yang diperlukan oleh pemain.")
    else -> say("The player cannot show this video.", "Pemain tidak dapat memaparkan video ini.") + " ($code)"
}

/**
 * YouTube's official embedded player inside the parent's own page. Its controls stay visible and nothing is drawn over it.
 * Links inside the player lead out of Kids Zone, so they are handed to [leave], which asks for the PIN.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun KidsWeb(id: String, remote: Remote, clear: Boolean, modifier: Modifier, leave: (String) -> Unit, event: (String, Int) -> Unit) {
    val context = LocalContext.current
    val send by rememberUpdatedState(event)
    val out by rememberUpdatedState(leave)
    var ready by remember { mutableStateOf(false) }
    val lifecycle = (context as androidx.activity.ComponentActivity).lifecycle
    DisposableEffect(lifecycle) {
        val watcher = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) { remote.run("pause"); remote.web?.onPause() } else if (e == Lifecycle.Event.ON_RESUME) remote.web?.onResume()
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher); PlayerGuard.end(context) }
    }
    // Something of the launcher lies over the player: it waits
    val open by rememberUpdatedState(clear)
    LaunchedEffect(clear) { if (!clear) remote.run("pause") }
    LaunchedEffect(Unit) { delay(25_000); if (!ready) send("error", -2) }
    // Never faded or hidden: older web engines paint the screen black while see-through, and a hidden page may not start
    AndroidView(modifier = modifier, factory = { c ->
        PlayerGuard.begin(c)
        WebView(c).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // The child has already tapped the picture of this video
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame && !request.hasGesture()) return false
                    if (request.hasGesture() && request.url.scheme == "https") out(request.url.toString())
                    return true
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) send("error", -4) }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, answer: WebResourceResponse) { if (request.isForMainFrame) send("error", -4) }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { remote.web = null; send("error", -3); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, title: String?) {
                    val p = title.orEmpty().split('|')
                    if (p.size != 3) return
                    if (p[0] == "ready") { ready = true; PlayerGuard.end(c) }
                    if (p[0] == "state" && p[1] == "1" && !open) remote.run("pause")
                    android.util.Log.i("CineKids", "$id ${p[0]} ${p[1]}")
                    send(p[0], p[1].toIntOrNull() ?: 0)
                }
                override fun onConsoleMessage(m: ConsoleMessage) = true
            }
            loadUrl("${KidsGuard.page}#$id")
            remote.web = this
        }
    }, onRelease = { if (remote.web === it) remote.web = null; it.stopLoading(); it.loadUrl("about:blank"); it.destroy() })
}

/** The Kids tab: a list to browse, or the player with the list below it. [clear] is false while something lies over the tab. */
@Composable
fun KidsScreen(s: KidsState, entry: KidsEntry, quality: Int, foot: Dp, clear: Boolean, guard: () -> Unit, modifier: Modifier) {
    val clip = s.watching
    DisposableEffect(Unit) { onDispose { s.watching = null; KidsNow.watching = false; KidsNow.playing = false; KidsNow.full = false } }
    LaunchedEffect(clip == null) { KidsNow.watching = clip != null; if (clip == null) { KidsNow.full = false; KidsNow.playing = false } }
    KidsDialogs(s, guard)
    BoxWithConstraints(modifier) {
        if (clip == null) {
            val list = rememberLazyListState()
            QuietWhile { list.isScrollInProgress }
            val columns = if (maxWidth < 1000.dp) 2 else 4
            val tall = maxHeight; val wide = maxWidth
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = foot), verticalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
                item(key = "door") { KidsDoor(entry, if (entry.list || entry.target == null) 272.dp else minOf(tall - foot, wide * .46f).coerceAtLeast(272.dp), guard) }
                if (entry.target == null) item(key = "steps") { KidsSteps() }
                // The list with the built-in player is a separate thing and shows only when the parent wants it
                if (entry.list) {
                    item { KidsHero(s, guard) }
                    item { KidsTiles(s, columns) }
                    kidsRows(s, quality)
                    item { KidsParents(guard) }
                }
            }
        } else Watch(s, clip, quality, clear, maxWidth, maxHeight)
    }
}

@Composable
private fun Watch(s: KidsState, clip: KidClip, quality: Int, clear: Boolean, width: Dp, height: Dp) {
    val context = LocalContext.current
    val full = KidsNow.full
    var attempt by remember(clip.id) { mutableIntStateOf(0) }
    // Decided before the web view is made: making it marks a start, which the guard would otherwise take for an earlier crash
    val stop = remember(clip.id, attempt) { val safe = PlayerGuard.safe(context); if (WebView.getCurrentWebViewPackage() == null) -5 else if (!safe) -3 else 0 }
    var phase by remember(clip.id, attempt) { mutableIntStateOf(if (stop == 0) LOADING else FAILED) }
    var code by remember(clip.id, attempt) { mutableIntStateOf(stop) }
    var up by remember(clip.id, attempt) { mutableStateOf(false) }
    val remote = remember { Remote() }
    BackHandler { if (KidsNow.full) KidsNow.full = false else s.watching = null }
    LaunchedEffect(phase) { KidsNow.playing = phase == PLAYING }
    val view = LocalView.current
    DisposableEffect(phase == PLAYING) { view.keepScreenOn = phase == PLAYING; onDispose { view.keepScreenOn = false } }

    val bar = 76.dp
    val wide = width > height
    val pw: Dp; val ph: Dp
    if (full) { ph = minOf(height - bar, width * 9 / 16); pw = ph * 16 / 9 }
    else if (wide) { ph = minOf(height * .62f, width * .6f * 9 / 16); pw = ph * 16 / 9 }
    else { pw = width; ph = width * 9 / 16 }
    val px = if (full) (width - pw) / 2 else 0.dp
    val py = if (full) (height - bar - ph) / 2 else 0.dp

    Box(Modifier.fillMaxSize().background(if (full) Color.Black else Color.Transparent)) {
        // One place for the player in every layout, so a change of size never starts the video again
        Box(Modifier.offset(px, py).size(pw, ph).clipToBounds().background(Color.Black)) {
            if (phase != ENDED && phase != FAILED) key(clip.id, attempt) {
                KidsWeb(clip.id, remote, clear && s.leave == null && s.hide == null, Modifier.fillMaxSize(), { s.leave = it }) { kind, value ->
                    when (kind) {
                        "ready" -> up = true
                        "state" -> when (value) { 1 -> phase = PLAYING; 2 -> phase = PAUSED; 0 -> phase = ENDED }
                        "blocked" -> phase = PAUSED
                        "error" -> { code = value; phase = FAILED }
                    }
                }
            }
            // Until the player reports that it is there, and after it is gone, the video's own picture takes its place
            if (!up || phase == ENDED || phase == FAILED) ContentPicture(remember(clip.id) { clip.content() }, if (quality == 1) 0 else quality, Modifier.fillMaxSize())
            if (!up && phase == LOADING) LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = KIDS_SUN)
            if (phase == ENDED || phase == FAILED) Column(Modifier.fillMaxSize().background(Color(0xCC0C1236)).padding(24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text(if (phase == ENDED) say("The end!", "Tamat!") else trouble(code), color = Color.White, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KidsButton(if (phase == ENDED) say("Play again", "Main semula") else say("Try again", "Cuba lagi"), true) { PlayerGuard.reset(context); attempt++ }
                    if (phase == ENDED) KidsButton(say("Next video", "Video seterusnya"), false) { s.next() }
                    else KidsButton(say("Open in YouTube Kids", "Buka di YouTube Kids"), false) { kidsOutside(context, s, clip.id) }
                }
            }
        }
        val toggle = { when (phase) { PLAYING -> remote.run("pause"); PAUSED, LOADING -> remote.run("play"); else -> attempt++ } }
        if (full) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bar).padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Round("left", say("Back to the list", "Kembali ke senarai"), 52.dp) { s.watching = null }
            Round(if (phase == PLAYING) "pause" else "play", if (phase == PLAYING) say("Pause", "Jeda") else say("Play", "Main"), 60.dp, true) { toggle() }
            Text(clip.title, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Volume(Modifier.width(280.dp))
            Round("small", say("Leave full screen", "Keluar skrin penuh"), 52.dp) { KidsNow.full = false }
        }
        else {
            val gap = 24.dp
            val side = if (wide) Modifier.offset(pw + gap, 0.dp).size(width - pw - gap, ph) else Modifier.offset(0.dp, ph + 14.dp).fillMaxWidth().height(262.dp)
            val text = MaterialTheme.colorScheme.onBackground
            Column(side, Arrangement.spacedBy(8.dp)) {
                Surface({ s.watching = null }, shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = .8f), contentColor = text) {
                    Row(Modifier.padding(start = 12.dp, end = 20.dp).height(48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LineIcon("left"); Text(say("Video list", "Senarai video"), fontWeight = FontWeight.Bold) }
                }
                Text(clip.title, color = text, fontWeight = FontWeight.ExtraBold, maxLines = if (wide) 4 else 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Text(clip.channel + " · Made for Kids", color = text.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Round(if (phase == PLAYING) "pause" else "play", if (phase == PLAYING) say("Pause", "Jeda") else say("Play", "Main"), 76.dp, true) { toggle() }
                    Round("next", say("Next video", "Video seterusnya"), 60.dp) { s.next() }
                    Round("full", say("Full screen", "Skrin penuh"), 60.dp) { KidsNow.full = true }
                }
                Volume(Modifier.fillMaxWidth())
            }
            val top = if (wide) ph + 18.dp else ph + 288.dp
            LazyColumn(Modifier.offset(0.dp, top).fillMaxWidth().height((height - top).coerceAtLeast(0.dp)), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) {
                item(key = "queue") { KidsRow(say("More to watch", "Tonton lagi"), KIDS_SUN, s.queue.filter { it.id !in KidsGuard.hidden }, true, "", quality, clip.id, { s.again++ }, { s.hide = it }) { s.watch(it, s.queue) } }
                kidsRows(s, quality)
            }
        }
    }
}

@Composable
private fun Round(icon: String, name: String, size: Dp, main: Boolean = false, click: () -> Unit) = Surface(click, Modifier.size(size).semantics { contentDescription = name }, shape = CircleShape,
    color = if (main) KIDS_SUN else MaterialTheme.colorScheme.surface.copy(alpha = .9f), contentColor = if (main) KIDS_INK else Color.White) { Box(contentAlignment = Alignment.Center) { LineIcon(icon, size = size * .42f) } }

/** The tablet's own media volume, so it agrees with the buttons on its side. */
@Composable
private fun Volume(modifier: Modifier) {
    val audio = LocalContext.current.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var level by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    WhileVisible(Unit) { while (true) { delay(1000); val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC); if (now != level.roundToInt()) level = now.toFloat() } }
    Row(modifier.semantics { contentDescription = say("Volume", "Kelantangan") }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LineIcon("volume", if (KidsNow.full) Color.White else MaterialTheme.colorScheme.onBackground)
        Slider(level, { level = it; runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) } }, Modifier.weight(1f), enabled = !audio.isVolumeFixed, valueRange = 0f..max.toFloat(),
            colors = SliderDefaults.colors(thumbColor = KIDS_SUN, activeTrackColor = KIDS_SUN, inactiveTrackColor = Color.White.copy(alpha = .24f)))
    }
}
