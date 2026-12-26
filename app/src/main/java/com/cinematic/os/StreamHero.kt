package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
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

/** Opens the store page of an app: the tablet's own store first, then any other, then the official website. */
private fun install(c: Context, pkg: String, web: String) {
    if (Shops.page(c, pkg)) return
    val tries = listOf(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")), Intent(Intent.ACTION_VIEW, Uri.parse(web)))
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

/** A still picture that lives: it drifts slowly, and where YouTube keeps further scenes of the same video they take turns. No video is loaded. */
class Scene(val url: Any, val zoom: Float = 1f)
/** Further scenes of a video, sharpest first. Those that do not exist are left out. */
private suspend fun scenesOf(c: Context, video: String): List<Scene> = (1..3).mapNotNull { i ->
    listOf(Scene("https://i.ytimg.com/vi/$video/maxres$i.jpg"), Scene("https://i.ytimg.com/vi/$video/sd$i.jpg", 1.35f)).firstOrNull { s ->
        val r = c.imageLoader.execute(ImageRequest.Builder(c).data(s.url).size(1280, 960).build())
        // A missing picture comes as a small grey one
        ((r as? coil.request.SuccessResult)?.drawable?.intrinsicWidth ?: 0) > 400
    }
}
@Composable
fun MovingPoster(key: String, first: Scene, video: String, live: Boolean, modifier: Modifier, fallback: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val moving = live && LocalPerf.current.moving && LocalHomeAnim.current > 0
    var scenes by remember(key) { mutableStateOf(listOf(first)) }
    var at by remember(key) { mutableIntStateOf(0) }
    // Mobile data only loads the one picture
    if (moving && video.isNotEmpty()) LaunchedEffect(key) { delay(900); if (scenes.size == 1 && !metered(context)) scenes = listOf(first) + scenesOf(context, video) }
    if (moving && scenes.size > 1) WhileVisible(key to scenes.size) { while (true) { delay(3600); at = (at + 1) % scenes.size } }
    val time = remember(key) { mutableFloatStateOf(0f) }
    val rest = LocalPerf.current.pause()
    if (moving) WhileVisible(rest) { var last = android.os.SystemClock.uptimeMillis(); while (true) { delay(rest); val t = android.os.SystemClock.uptimeMillis(); if (!scrolling) time.floatValue += (t - last).coerceAtMost(100) / 1000f; last = t } }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF05070D))) {
        fallback()
        androidx.compose.animation.Crossfade(scenes.getOrElse(at) { first }, animationSpec = tween(1100), label = "scene") { s ->
            val start = remember { time.floatValue }
            val way = remember { if (s.url.hashCode() % 2 == 0) 1f else -1f }
            AsyncImage(s.url, null, Modifier.fillMaxSize().graphicsLayer {
                val k = 1f - kotlin.math.cos((time.floatValue - start) / 9f * Math.PI.toFloat())
                scaleX = s.zoom * (1.04f + k * .05f); scaleY = scaleX; translationX = way * (k - 1f) * size.width * .018f; translationY = -k * size.height * .012f
            }, contentScale = ContentScale.Crop)
        }
    }
}

/**
 * Hero of the Movies tab: words on the left, a living poster on the right, the poster's own colours behind both. The finger slides from
 * poster to poster. [active] is false when it is scrolled away, covered or another tab is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamHero(state: StreamState, config: StreamConfig, apps: List<App>, active: Boolean, choose: (Source) -> Unit, add: () -> Unit, openApp: (App) -> Unit, settings: () -> Unit) {
    val context = LocalContext.current
    val t = state.now
    // The neighbours are fixed while one title is on, so the poster that slides in is the one that stays
    val near = remember(t?.key, state.list) { state.before() to state.after() }
    val reel = rememberReel()
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    val turn: (Int) -> Unit = { dir -> if (dir > 0) near.second?.let { state.show(it) } else near.first?.let { state.step(it) } }
    if (active && config.rotate) WhileVisible(listOf(t?.key, config.seconds, reel.held, state.list?.size)) {
        if (t == null || state.alone >= 40 || reel.held || near.second == null) return@WhileVisible
        delay(maxOf(config.seconds, 8) * 1000L)
        state.alone++; reel.settle(1, calm, turn)
    }

    val tube = LocalTube.current
    val home = t?.let { homeOf(it.source, apps) }
    val app = home?.let { h -> state.sources.firstOrNull { it.name == h.name }?.app ?: apps.firstOrNull { it.real == h.pkg || it.pkg == h.pkg } }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 10.dp).posterDrag(reel, near.first != null || near.second != null, calm) { dir -> state.alone = 0; turn(dir) }) {
            val wide = maxWidth > 760.dp
            val panel = if (wide) minOf(maxWidth * .55f, 700.dp) else maxWidth
            val words: @Composable (Modifier) -> Unit = { m ->
                Column(m, Arrangement.spacedBy(16.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.sources.forEach { s ->
                            val own = s.app ?: apps.firstOrNull { it.real in s.pkgs }
                            val on = s.name == state.source.name
                            Row(Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = .13f)).clickable { state.alone = 0; choose(s) }.padding(horizontal = 14.dp, vertical = 10.dp),
                                Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                if (own != null) Image(own.icon, null, Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
                                Text(s.name, color = if (on) Color(0xFF10141B) else Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        // An added app gets posters of its own at once
                        Row(Modifier.clip(CircleShape).border(1.dp, Color.White.copy(alpha = .45f), CircleShape).clickable(onClick = add).padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 22.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            LineIcon("plus", Color.White, 15.dp); Text(say("Add app", "Tambah app"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    AnimatedContent(t, transitionSpec = { (fadeIn(tween(420, 60)) + slideInVertically(tween(480, 60)) { it / 12 }) togetherWith fadeOut(tween(160)) }, contentKey = { it?.key }, modifier = Modifier.followReel(reel), label = "title") { v ->
                        Column(Modifier.widthIn(max = 620.dp), Arrangement.spacedBy(9.dp)) {
                            Text(v?.title ?: when { state.failed && !online(context) -> say("No internet connection", "Tiada sambungan internet"); state.failed -> say("The posters could not load", "Poster tidak dapat dimuatkan")
                                state.list?.isEmpty() == true -> say("Nothing new from this source", "Tiada yang baharu daripada sumber ini"); else -> say("Loading…", "Memuatkan…") },
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, style = if ((v?.title?.length ?: 0) > 42) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (v != null) Text((listOf(v.source) + v.facts).joinToString("  ·  "), color = Color.White.copy(alpha = .85f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                            if (!v?.short.isNullOrEmpty()) Text(v!!.short, color = Color.White.copy(alpha = .76f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (state.failed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Glassy({ state.again++ }) { Text(say("Try again", "Cuba lagi")) } }
                    if (t != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val youtube = home?.name == "YouTube"
                        if (home != null) Surface({ if (youtube) { if (tube.name != null) tube.open("") else tube.choose() } else if (app != null) openApp(app) else install(context, home.pkg, home.web) }, shape = CircleShape, color = Color.White, contentColor = Color(0xFF10141B)) {
                            Box(Modifier.heightIn(min = 46.dp).padding(horizontal = 22.dp), Alignment.Center) {
                                Text(if (youtube) tube.name?.let { say("Open ", "Buka ") + it } ?: say("Choose YouTube app", "Pilih app YouTube") else (if (app != null) say("Open ", "Buka ") else say("Install ", "Pasang ")) + home.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        if (youtube && tube.name != null) Glassy(tube.choose) { Text(say("Change app", "Tukar app")) }
                        val liked = FilmShelf.liked.any { it.key == t.key }
                        Glassy({ FilmShelf.like(context, t) }, if (liked) say("Remove favourite", "Buang kegemaran") else say("Add favourite", "Jadikan kegemaran")) { Text(if (liked) "♥" else "♡", style = MaterialTheme.typography.titleMedium) }
                        Glassy(settings, say("Poster settings", "Tetapan poster")) { LineIcon("sliders", size = 18.dp) }
                    }
                }
            }
            val screen: @Composable () -> Unit = {
                Column(Modifier.width(panel), Arrangement.spacedBy(8.dp)) {
                    val shape = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    if (t == null) Box(shape.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = .06f)))
                    else PosterReel(reel, near.first, t, near.second, { it.key }, shape) { c, middle ->
                        val upright = c.video.isEmpty() && c.wide.isEmpty()
                        if (upright) Upright(c, app) else MovingPoster(c.key, Scene(c.picture(config.quality)), c.video, middle && active && !config.saver, Modifier.fillMaxSize()) { ContentPicture(c, 2, Modifier.fillMaxSize()) }
                    }
                    if (t != null) Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(when { t.channel.isNotEmpty() && t.video.isNotEmpty() -> say("Picture: official channel of ", "Gambar: saluran rasmi ") + t.channel; t.show > 0 -> say("Picture: TVmaze", "Gambar: TVmaze"); else -> "" },
                            Modifier.weight(1f), color = Color.White.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                        ReelDots(state.list?.size ?: 0, state.list.orEmpty().indexOfFirst { it.key == t.key })
                    }
                }
            }
            if (wide) Row(Modifier.heightIn(min = 400.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { words(Modifier.weight(1f)); screen() }
            else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { screen(); words(Modifier.fillMaxWidth()) }
        }
    }
}

/** An upright poster stands whole before a soft copy of itself; an app without any picture shows its icon. */
@Composable
private fun Upright(c: Content, app: App?) = Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Color(0xFF1C2742), Color(0xFF0B101D)))), Alignment.Center) {
    if (c.poster.isNotEmpty()) {
        AsyncImage(c.poster, null, Modifier.fillMaxSize().graphicsLayer { alpha = .35f; scaleX = 1.2f; scaleY = 1.2f }, contentScale = ContentScale.Crop)
        AsyncImage(c.poster, null, Modifier.fillMaxHeight().padding(vertical = 18.dp).aspectRatio(.68f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    } else if (app != null) Image(app.icon, null, Modifier.size(150.dp).clip(RoundedCornerShape(36.dp)))
}

@Composable
private fun ContentDetails(t: Content, quality: Int, saved: Boolean, keep: () -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val context = LocalContext.current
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

/** All posters of the chosen app in one row; the one on show has an edge. */
@Composable
fun PosterRow(state: StreamState, quality: Int, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    val list = state.list.orEmpty()
    if (list.size > 1) ContentRow(say("Posters from ", "Poster daripada ") + state.source.name, list, false, quality, state.now?.key, { info = it }, pick)
}

/** The categories in one row of names; only the opened one is loaded. */
@Composable
fun CategoryRow(sources: List<Source>, quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    val context = LocalContext.current
    var at by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    val feed = rememberFeed(Triple(at, if (at == 9) watch else null, sources.map { it.name })) { loadCategory(context, at, watch, sources) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { categories.forEach { (i, name) -> FilterChip(at == i, { at = i }, { Text(name) }) } }
        val list = feed.data
        // Room for the row stays the same while it loads, so nothing jumps
        Box(Modifier.fillMaxWidth().heightIn(min = 296.dp)) {
            if (list == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (feed.failed) { Text(say("Could not load. Check the internet connection.", "Tidak dapat dimuatkan. Semak sambungan internet."), color = MaterialTheme.colorScheme.onBackground); TextButton(feed.retry) { Text(say("Try again", "Cuba lagi")) } }
                else { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text(say("Loading…", "Memuatkan…"), color = MaterialTheme.colorScheme.onBackground) }
            } else if (list.isEmpty()) Text(if (at == 9) say("Add shows to your watchlist and matching titles appear here.", "Tambah drama ke senarai tonton, dan tajuk yang sepadan akan keluar di sini.") else say("The sources list nothing here this week.", "Sumber tidak menyenaraikan apa-apa di sini minggu ini."), color = MaterialTheme.colorScheme.onBackground)
            else ContentRow("", list, true, quality, now, { info = it }, pick)
        }
    }
}

@Composable
fun LibraryRows(quality: Int, now: String?, watch: Set<String>, toggle: (String) -> Unit, pick: (Content) -> Unit) {
    var info by remember { mutableStateOf<Content?>(null) }
    info?.let { ContentDetails(it, quality, it.title in watch, { toggle(it.title) }) { info = null } }
    if (FilmShelf.liked.isEmpty() && FilmShelf.picked.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(20.dp)) {
        ContentRow(say("Your favourites", "Kegemaran anda"), FilmShelf.liked, false, quality, now, { info = it }, pick)
        ContentRow(say("Recently selected", "Baru dipilih"), FilmShelf.picked.take(15), false, quality, now, { info = it }, pick)
    }
}

class StreamKeys(val rotate: (Boolean) -> Unit, val seconds: (Int) -> Unit, val saver: (Boolean) -> Unit, val picture: (Int) -> Unit)

@Composable
fun ColumnScope.StreamSettings(config: StreamConfig, set: StreamKeys) {
    val context = LocalContext.current
    val tube = LocalTube.current
    PanelRow(say("App for YouTube", "App untuk YouTube"), tube.name ?: say("Not chosen yet", "Belum dipilih"), "play", Color(0xFFD8475C)) { tube.choose() }
    PanelSwitch(say("Change by itself", "Tukar sendiri"), say("Slides to the next poster after a while", "Beralih ke poster seterusnya selepas seketika"), config.rotate, set.rotate)
    if (config.rotate) { val times = listOf(8, 12, 20, 30); PanelChoice(say("Time for each poster", "Masa setiap poster"), times.map { "${it}s" }, times.indexOf(config.seconds).coerceAtLeast(0)) { set.seconds(times[it]) } }
    PanelSwitch(say("Data saver", "Jimat data"), say("Small pictures and one scene for each poster", "Gambar kecil dan satu adegan bagi setiap poster"), config.saver, set.saver)
    PanelChoice(say("Picture quality", "Kualiti gambar"), listOf(say("Automatic", "Automatik"), say("Sharpest", "Paling jelas"), say("Small", "Kecil")), config.picture, set.picture)
    PanelRow(say("Clear saved posters", "Kosongkan poster yang disimpan"), say("Saved pictures and lists", "Gambar dan senarai yang disimpan"), "restore", Color(0xFF7A7F8A)) { Toast.makeText(context, say("Freed ", "Dikosongkan ") + formatBytes(clearPreviews(context)), Toast.LENGTH_SHORT).show() }
    PanelRow(say("Clear recently selected", "Kosongkan baru dipilih"), say("The row in the Movies tab", "Baris dalam tab Filem"), "close", Color(0xFFC8553D)) { FilmShelf.forget(context); Toast.makeText(context, say("Cleared", "Dikosongkan"), Toast.LENGTH_SHORT).show() }
    Text(say("The streaming services share no catalogue with other apps. The posters come from TVmaze and from the services' official YouTube channels; no video is played.",
        "Perkhidmatan strim tidak berkongsi katalog dengan app lain. Poster datang daripada TVmaze dan saluran YouTube rasmi perkhidmatan itu; tiada video dimainkan."),
        Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = LocalContentColor.current.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
}
