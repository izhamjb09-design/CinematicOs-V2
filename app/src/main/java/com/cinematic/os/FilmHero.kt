package com.cinematic.os

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** One picture of the Movies tab. [wide] is a landscape scene from the show; without one the poster is used. */
class FilmSlide(val key: String, val app: App?, val show: Show?, val store: StoreApp?, val wide: String, val poster: String)

/** Shared by the picture behind the tab and the words in front of it. */
class FilmState {
    var slides by mutableStateOf<List<FilmSlide>>(emptyList())
    var at by mutableIntStateOf(0)
    /** How far the page is scrolled, in pixels. Read while drawing only. */
    var scroll: () -> Float = { 0f }
    val now get() = slides.getOrNull(at)
}

/** Current shows of every chosen app, one app after another. An app without show data keeps its own logo and store text. */
private suspend fun filmSlides(c: Context, apps: List<App>): List<FilmSlide> {
    suspend fun <T> attempt(load: suspend () -> T): T? = try { load() } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    val week = attempt { Feeds.week(c) }.orEmpty()
    suspend fun slide(app: App?, show: Show) = FilmSlide("${app?.pkg}${show.id}", app, show, null, attempt { Feeds.scene(c, show.id) }.orEmpty(), show.image)
    if (apps.isEmpty()) return week.filter { it.channel in channels.values }.take(5).map { slide(null, it) }
    val groups = apps.take(8).map { app ->
        val shows = channels[app.pkg]?.let { name -> week.filter { it.channel == name }.take(2) }.orEmpty()
        shows.map { slide(app, it) }.ifEmpty { listOf(FilmSlide(app.pkg, app, null, attempt { Feeds.app(c, app) }, "", "")) }
    }
    return (0..1).flatMap { n -> groups.mapNotNull { it.getOrNull(n) } }
}

@Composable
fun rememberFilm(apps: List<App>, on: Boolean): FilmState {
    val context = LocalContext.current
    val state = remember { FilmState() }
    val key = apps.map { it.pkg }
    if (on) LaunchedEffect(key) {
        if (state.slides.isEmpty()) state.slides = apps.take(8).map { FilmSlide(it.pkg, it, null, null, "", "") }
        val fresh = filmSlides(context, apps)
        if (fresh.isNotEmpty()) { state.at = 0; state.slides = fresh }
    }
    val perf = LocalPerf.current
    // Moves on by itself while the picture is in view
    if (on && perf.level != AnimLevel.LOW && !perf.covered) WhileVisible(listOf(state.at, state.slides.size)) {
        if (state.slides.size > 1) {
            state.slides.getOrNull((state.at + 1) % state.slides.size)?.let { n -> n.wide.ifEmpty { n.poster }.ifEmpty { null } }?.let { context.imageLoader.enqueue(ImageRequest.Builder(context).data(it).build()) }
            do delay(11_000) while (state.scroll() > 200f)
            state.at = (state.at + 1) % state.slides.size
        }
    }
    return state
}

private suspend fun picture(c: Context, url: String): Bitmap? =
    (c.imageLoader.execute(ImageRequest.Builder(c).data(url).allowHardware(false).size(240).build()).drawable as? BitmapDrawable)?.bitmap

/**
 * The living picture: the scene slowly zooms and pans, a poster floats in front of its own moving colours, soft light
 * and dust drift across, and everything sinks back a little when the page scrolls.
 */
@Composable
fun FilmBackdrop(state: FilmState) {
    val perf = LocalPerf.current
    val moving = perf.moving && LocalHomeAnim.current > 0
    val time = remember { mutableFloatStateOf(0f) }
    if (moving) WhileVisible(Unit) {
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { delay(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); if (state.scroll() < 900f) time.floatValue += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    val ground = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(Color(0xFF080C16)).graphicsLayer { alpha = (1f - state.scroll() / (size.height * .9f)).coerceIn(.12f, 1f); translationY = -state.scroll() * .35f }) {
        Crossfade(state.now, Modifier.fillMaxSize(), tween(1200), label = "film") { s ->
            if (s != null) {
                // Every slide starts its own path, so neighbours do not move alike
                val start = remember(s.key) { time.floatValue }
                val turn = remember(s.key) { if (s.key.hashCode() % 2 == 0) 1f else -1f }
                if (s.wide.isNotEmpty()) AsyncImage(s.wide, null, Modifier.fillMaxSize().graphicsLayer {
                    val t = time.floatValue - start
                    val k = 1f - cos((t / 26f * PI).toFloat().coerceAtMost(PI.toFloat() * 4)) // out and back in 52 seconds
                    scaleX = 1.06f + k * .07f; scaleY = scaleX
                    translationX = turn * (k - 1f) * size.width * .022f
                    translationY = -k * size.height * .012f
                }, contentScale = ContentScale.Crop)
                else Floating(s, moving) { time.floatValue - start }
            }
        }
        if (moving) Canvas(Modifier.fillMaxSize()) {
            val t = time.floatValue
            // A broad beam of light passing every sixteen seconds
            val x = ((t / 16f) % 1f * 2f - .5f) * size.width
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .085f), Color.Transparent), Offset(x, 0f), Offset(x + size.width * .32f, size.height * .4f)))
            if (perf.particles) repeat(22) { i ->
                val speed = .012f + (i * 37 % 10) * .0022f
                val px = ((i * 151 % 1000) / 1000f + sin(t * .22f + i) * .018f) * size.width
                val py = (1.05f - ((i * 89 % 1000) / 1000f + t * speed) % 1.1f) * size.height
                val d = (5 + i * 53 % 16).dp.toPx()
                drawImage(spot, dstOffset = IntOffset(px.toInt(), py.toInt()), dstSize = IntSize(d.toInt(), d.toInt()), alpha = .16f + .14f * sin(t * .9f + i * 1.7f), colorFilter = warm)
            }
        }
        // Words stay readable on the left and the page melts into the picture below
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xE6080C16), .36f to Color(0x99080C16), .68f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x80080C16), .16f to Color.Transparent, .5f to Color.Transparent, .8f to ground.copy(alpha = .82f), 1f to ground)))
    }
}
private val warm = ColorFilter.tint(Color(0xFFFFE9C4))

/** Without a wide scene: the poster, or the app's logo, hovers before a moving picture of its own colours. */
@Composable
private fun Floating(s: FilmSlide, moving: Boolean, time: () -> Float) {
    val context = LocalContext.current
    val art by produceState(s.app?.icon?.asAndroidBitmap().takeIf { s.poster.isEmpty() }, s.key) {
        if (s.poster.isNotEmpty()) value = try { picture(context, s.poster) } catch (e: CancellationException) { throw e } catch (e: Exception) { s.app?.icon?.asAndroidBitmap() }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSongWall provides 2) { if (art != null) SongWallpaper(s.key, art, moving, Modifier.fillMaxSize()) }
        val shape = RoundedCornerShape(if (s.poster.isEmpty()) 52.dp else 26.dp)
        val float = Modifier.align(Alignment.TopEnd).padding(top = 104.dp, end = 120.dp).graphicsLayer {
            val t = time()
            rotationY = sin(t * .5f) * 9f
            rotationX = cos(t * .37f) * 3.5f
            translationY = sin(t * .7f) * 9.dp.toPx()
            cameraDistance = 14f * density
            shadowElevation = 34.dp.toPx(); this.shape = shape; clip = true
        }
        if (s.poster.isNotEmpty()) AsyncImage(s.poster, null, float.size(260.dp, 372.dp).border(1.dp, Color.White.copy(alpha = .25f), shape), contentScale = ContentScale.Crop)
        else s.app?.let { a -> Image(a.icon, null, float.padding(top = 0.dp).size(230.dp).border(1.dp, Color.White.copy(alpha = .25f), shape), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
    }
}

@Composable
fun FilmWords(state: FilmState, watch: Set<String>, open: (App) -> Unit, toggle: (String) -> Unit) {
    var details by remember { mutableStateOf<FilmSlide?>(null) }
    details?.let { s -> s.show?.let { ShowDetails(it, it.title in watch, s.app, { toggle(it.title) }, open) { details = null } } }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxWidth().height(384.dp).padding(bottom = 14.dp), Arrangement.Bottom) {
            if (state.slides.size > 1) Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                state.slides.indices.forEach { i ->
                    Box(Modifier.clip(CircleShape).clickable { state.at = i }.semantics { contentDescription = say("Picture ", "Gambar ") + (i + 1) }.padding(vertical = 14.dp, horizontal = 4.dp)) {
                        Box(Modifier.size(if (i == state.at) 22.dp else 7.dp, 7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == state.at) 1f else .4f)))
                    }
                }
            }
            AnimatedContent(state.now, transitionSpec = { (fadeIn(tween(600, 250)) + slideInVertically(tween(700, 250)) { it / 8 }) togetherWith fadeOut(tween(250)) }, contentKey = { it?.key }, label = "words") { s ->
                Column(Modifier.widthIn(max = 580.dp), Arrangement.spacedBy(11.dp)) {
                    val show = s?.show
                    Text(show?.title ?: s?.app?.name ?: say("Movies and series", "Filem dan siri"), style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val facts = show?.let { it.facts().take(5) + it.detail } ?: s?.store?.facts().orEmpty()
                    if (facts.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        facts.filter { it.isNotEmpty() }.forEach { Text(it, color = if (it.startsWith("★")) Color(0xFFFFD66B) else Color.White, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                    }
                    val about = show?.about ?: s?.store?.about.orEmpty()
                    if (about.isNotEmpty()) Text(about, color = Color.White.copy(alpha = .82f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        val line = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        val edge = BorderStroke(1.dp, Color.White.copy(alpha = .5f))
                        s?.app?.let { a -> Button({ open(a) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF10141B))) {
                            LineIcon("play", Color(0xFF10141B), 16.dp); Spacer(Modifier.width(8.dp)); Text((if (show != null) say("Watch on ", "Tonton di ") else say("Open ", "Buka ")) + a.name, maxLines = 1) } }
                        if (show != null) {
                            OutlinedButton({ details = s }, colors = line, border = edge) { Text(say("Details", "Butiran")) }
                            OutlinedButton({ toggle(show.title) }, Modifier.semantics { contentDescription = tr("Watchlist") }, colors = line, border = edge) { LineIcon(if (show.title in watch) "check" else "plus", size = 18.dp) }
                        }
                    }
                }
            }
        }
    }
}

/** The streaming apps as round icons; the one on show has a ring. Hold one to change the list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilmApps(apps: List<App>, current: App?, open: (App) -> Unit, change: () -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Text(tr("Your streaming apps"), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
        if (apps.isEmpty()) TextButton(change) { Text(say("Add streaming apps", "Tambah aplikasi strim")) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            CompositionLocalProvider(LocalIconPack provides 8, LocalIconLook provides IconLook(round = 100, form = 2)) {
                apps.forEach { a ->
                    Column(Modifier.width(96.dp).clip(RoundedCornerShape(Radius.medium)).combinedClickable(onLongClick = change) { open(a) }.padding(vertical = 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.border(2.dp, if (a.pkg == current?.pkg) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).padding(4.dp)) { AppIcon(a, a.name, 62.dp) }
                        Text(a.name, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
