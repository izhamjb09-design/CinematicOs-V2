package com.cinematic.os

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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

internal suspend fun picture(c: Context, url: Any): Bitmap? =
    (c.imageLoader.execute(ImageRequest.Builder(c).data(url).allowHardware(false).size(240).build()).drawable as? BitmapDrawable)?.bitmap

/**
 * Behind the Movies and Kids tabs, over the whole screen: the living poster, the two beside it while a finger moves them, a passing light
 * and dust. Everything sinks back when the page scrolls. [live] is false while something lies over the tab.
 */
@Composable
fun FilmBackdrop(state: StreamState, config: StreamConfig, apps: List<App>, live: Boolean) {
    val perf = LocalPerf.current
    val moving = perf.moving && LocalHomeAnim.current > 0
    val time = remember { mutableFloatStateOf(0f) }
    if (moving && live) WhileVisible(Unit) {
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { beat(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); if (state.scroll() < 900f) time.floatValue += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    val ground = MaterialTheme.colorScheme.background
    val t = state.now
    state.near = remember(t?.key, state.list) { state.before() to state.after() }
    BoxWithConstraints(Modifier.fillMaxSize().background(ground).graphicsLayer { alpha = (1f - state.scroll() / (size.height * .75f)).coerceIn(.12f, 1f); translationY = -state.scroll() * .35f }) {
        // Upright, the poster takes the upper part of the screen, so a wide scene is not cut to a strip
        val upright = maxHeight > maxWidth
        Box(if (upright) Modifier.fillMaxWidth().fillMaxHeight(.68f) else Modifier.fillMaxSize()) {
            if (t != null) PosterReel(state.reel, state.near.first, t, state.near.second, { it.key }, Modifier.fillMaxSize()) { c, middle ->
                val app = apps.firstOrNull { (serviceOf(it)?.name ?: it.name) == c.source || channels[it.real] == c.source }
                if (c.video.isEmpty() && c.wide.isEmpty()) Colours(c, app, moving && middle)
                else MovingPoster(c.key, Scene(c.picture(config.quality)), c.video, middle && live && !config.saver, Modifier.fillMaxSize()) { ContentPicture(c, 2, Modifier.fillMaxSize()) }
            }
            if (moving) Canvas(Modifier.fillMaxSize()) {
                val now = time.floatValue
                // A broad beam of light passing every sixteen seconds
                val x = ((now / 16f) % 1f * 2f - .5f) * size.width
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .07f), Color.Transparent), Offset(x, 0f), Offset(x + size.width * .32f, size.height * .4f)))
                if (perf.particles) repeat(16) { i ->
                    val speed = .012f + (i * 37 % 10) * .0022f
                    val px = ((i * 151 % 1000) / 1000f + sin(now * .22f + i) * .018f) * size.width
                    val py = (1.05f - ((i * 89 % 1000) / 1000f + now * speed) % 1.1f) * size.height
                    val d = (5 + i * 53 % 16).dp.toPx()
                    drawImage(spot, dstOffset = IntOffset(px.toInt(), py.toInt()), dstSize = IntSize(d.toInt(), d.toInt()), alpha = .14f + .12f * sin(now * .9f + i * 1.7f), colorFilter = warm)
                }
            }
            // Words stay readable on any picture, and the page below grows out of it
            if (!upright) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xEB070A14), .3f to Color(0xA8070A14), .66f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(if (upright) Brush.verticalGradient(0f to Color(0x80070A14), .14f to Color.Transparent, .36f to Color.Transparent, .78f to ground.copy(alpha = .9f), 1f to ground)
                else Brush.verticalGradient(0f to Color(0x85070A14), .17f to Color.Transparent, .5f to Color.Transparent, .82f to ground.copy(alpha = .88f), 1f to ground)))
        }
    }
}
private val warm = ColorFilter.tint(Color(0xFFFFE9C4))

/** A title without a wide scene: its poster, or the app's logo, stands before a slowly moving picture of its own colours. */
@Composable
private fun Colours(s: Content, app: App?, moving: Boolean) {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, s.key) {
        value = (if (s.poster.isEmpty()) null else try { picture(context, s.poster) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }) ?: app?.icon?.asAndroidBitmap()
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF101826))) {
        CompositionLocalProvider(LocalSongWall provides 2) { if (art != null) SongWallpaper(s.key, art, moving, Modifier.fillMaxSize()) }
        val place = Modifier.align(Alignment.CenterEnd).padding(end = 120.dp, bottom = 60.dp)
        if (s.poster.isNotEmpty()) AsyncImage(s.poster, null, place.fillMaxHeight(.62f).aspectRatio(.68f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
        else if (app != null) androidx.compose.foundation.Image(app.icon, null, place.size(170.dp).clip(RoundedCornerShape(40.dp)))
    }
}

/** The streaming apps as round icons; the one on show has a ring. Hold one to change the list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilmApps(apps: List<App>, current: String?, open: (App) -> Unit, change: () -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Text(tr("Your streaming apps"), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
        if (apps.isEmpty()) TextButton(change) { Text(say("Add streaming apps", "Tambah aplikasi strim")) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), Arrangement.spacedBy(8.dp)) {
            CompositionLocalProvider(LocalIconPack provides 8, LocalIconLook provides IconLook(round = 100, form = 2)) {
                apps.forEach { a ->
                    Column(Modifier.width(96.dp).clip(RoundedCornerShape(Radius.medium)).combinedClickable(onLongClick = change) { open(a) }.padding(vertical = 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.border(2.dp, if ((serviceOf(a)?.name ?: a.name) == current || channels[a.real] == current) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).padding(4.dp)) { AppIcon(a, a.name, 62.dp) }
                        Text(a.name, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
