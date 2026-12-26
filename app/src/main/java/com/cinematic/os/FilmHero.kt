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
 * The living picture: the scene slowly zooms and pans, a poster floats in front of its own moving colours, soft light
 * and dust drift across, and everything sinks back a little when the page scrolls.
 */
@Composable
fun FilmBackdrop(state: StreamState, config: StreamConfig, apps: List<App>) {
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
                // With a player on the page the title's colours move behind it; otherwise the scene fills the screen
                val scene = when { s.video.isEmpty() -> s.wide; config.mode == 2 -> s.picture(config.quality); else -> "" }
                if (scene.isNotEmpty()) AsyncImage(scene, null, Modifier.fillMaxSize().graphicsLayer {
                    val t = time.floatValue - start
                    val k = 1f - cos((t / 26f * PI).toFloat().coerceAtMost(PI.toFloat() * 4)) // out and back in 52 seconds
                    scaleX = 1.06f + k * .07f; scaleY = scaleX
                    translationX = turn * (k - 1f) * size.width * .022f
                    translationY = -k * size.height * .012f
                }, contentScale = ContentScale.Crop)
                else Floating(s, s.poster.isNotEmpty() && s.video.isEmpty(), apps.firstOrNull { (serviceOf(it)?.name ?: it.name) == s.source || channels[it.real] == s.source }, moving) { time.floatValue - start }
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
private fun Floating(s: Content, poster: Boolean, app: App?, moving: Boolean, time: () -> Float) {
    val context = LocalContext.current
    val art by produceState<Bitmap?>(null, s.key) {
        value = try { picture(context, if (s.video.isNotEmpty()) s.picture(2) else s.poster) } catch (e: CancellationException) { throw e } catch (e: Exception) { app?.icon?.asAndroidBitmap() }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSongWall provides 2) { if (art != null) SongWallpaper(s.key, art, moving, Modifier.fillMaxSize()) }
        val shape = RoundedCornerShape(26.dp)
        val float = Modifier.align(Alignment.TopEnd).padding(top = 104.dp, end = 120.dp).graphicsLayer {
            val t = time()
            rotationY = sin(t * .5f) * 9f
            rotationX = cos(t * .37f) * 3.5f
            translationY = sin(t * .7f) * 9.dp.toPx()
            cameraDistance = 14f * density
            shadowElevation = 34.dp.toPx(); this.shape = shape; clip = true
        }
        if (poster) AsyncImage(s.poster, null, float.size(260.dp, 372.dp).border(1.dp, Color.White.copy(alpha = .25f), shape), contentScale = ContentScale.Crop)
    }
}

/** The streaming apps as round icons; the one on show has a ring. Hold one to change the list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilmApps(apps: List<App>, current: String?, open: (App) -> Unit, change: () -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Text(tr("Your streaming apps"), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
        if (apps.isEmpty()) TextButton(change) { Text(say("Add streaming apps", "Tambah aplikasi strim")) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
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
