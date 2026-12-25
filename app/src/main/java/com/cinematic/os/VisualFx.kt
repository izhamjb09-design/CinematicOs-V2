package com.cinematic.os

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ---- Fluid window animation ----
fun windowDuration(vp: Vp, low: Boolean = false): Int = when {
    low -> 100
    !vp.on("motion.on") -> 250
    vp.on("motion.reduce") -> 0
    else -> listOf(500, 250, 120)[vp.num("motion.speed", 1).coerceIn(0, 2)]
}

fun windowEnter(vp: Vp, low: Boolean = false): EnterTransition {
    if (low) return fadeIn(tween(windowDuration(vp, true)))
    val t = tween<Float>(windowDuration(vp))
    return when (if (vp.on("motion.on") && !vp.on("motion.reduce")) vp.num("motion.style", 0) else 2) {
        0 -> fadeIn(t) + scaleIn(t, initialScale = .85f)
        1 -> fadeIn(t)
        else -> fadeIn(t) + slideInVertically(tween(windowDuration(vp))) { it / 12 }
    }
}

fun windowExit(vp: Vp, low: Boolean = false): ExitTransition = fadeOut(tween(windowDuration(vp, low) * 3 / 4))

// ---- Ambient lighting ----
class Glow(val color: Color, private val base: Float, private val pulse: State<Float>?) {
    val strength get() = base * (pulse?.value ?: 1f)
}

val LocalGlow = compositionLocalOf<Glow?> { null }

@Composable
fun rememberGlow(vp: Vp): Glow? {
    if (!vp.on("light.on")) return null
    val color by animateColorAsState(Color(vp.color("light.color", 0xFF7AA2FF)), tween(800), label = "light")
    var pulse: State<Float>? = null
    if (vp.on("light.pulse") && LocalPerf.current.endlessEffects) {
        val loop = rememberSlowLoop(6000, true)!!
        pulse = remember(loop) { derivedStateOf { .8f - .2f * kotlin.math.cos(loop.value * 2 * Math.PI.toFloat()) } }
    }
    val base = vp.num("light.amt", 60) / 100f
    return remember(color, base, pulse) { Glow(color, base, pulse) }
}

@Composable
fun Modifier.ambient(): Modifier {
    val glow = LocalGlow.current ?: return this
    return drawBehind {
        drawCircle(Brush.radialGradient(listOf(glow.color.copy(alpha = .2f * glow.strength), Color.Transparent), center, size.maxDimension * .65f),
            size.maxDimension * .65f)
    }
}

@Composable
fun EdgeGlow() {
    val glow = LocalGlow.current ?: return
    Canvas(Modifier.fillMaxSize()) {
        val depth = 90.dp.toPx()
        val c = glow.color.copy(alpha = .13f * glow.strength)
        drawRect(Brush.verticalGradient(listOf(c, Color.Transparent), 0f, depth))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c), size.height - depth, size.height))
    }
}

// ---- Depth wallpaper ----
/** Records the finger position without consuming the touch. */
fun Modifier.trackTouch(enabled: Boolean, move: (Float, Float) -> Unit) =
    if (!enabled) this else pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.firstOrNull { it.pressed }?.let { move(it.position.x / size.width - .5f, it.position.y / size.height - .5f) }
            }
        }
    }

private fun DrawScope.ridge(base: Float, step: Float, height: Float, color: Color) {
    val path = Path().apply {
        moveTo(-size.width * .1f, size.height * 1.1f)
        for (i in 0..12) lineTo(size.width * (i / 10f - .1f), size.height * (base - abs(sin(i * step)) * height))
        lineTo(size.width * 1.1f, size.height * 1.1f)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.layer(scene: Int, index: Int) {
    val w = size.width
    val h = size.height
    when (scene) {
        0 -> ridge(listOf(.55f, .7f, .85f)[index], listOf(1.7f, 2.3f, .9f)[index], listOf(.28f, .2f, .13f)[index],
            Color(listOf(0xFF3A4F7A, 0xFF1F3052, 0xFF0B1426)[index]))
        1 -> for (i in 0..15) {
            val top = h * (listOf(.5f, .65f, .8f)[index] - abs(sin(i * (index + 1.3f))) * .2f)
            drawRect(Color(listOf(0xFF43305E, 0xFF261C45, 0xFF0E0A22)[index]), Offset(w * (i / 15f - .03f), top),
                androidx.compose.ui.geometry.Size(w / 16f, h * 1.1f - top))
        }
        else -> repeat(listOf(90, 50, 14)[index]) { i ->
            drawCircle(Color.White.copy(alpha = listOf(.4f, .7f, 1f)[index]), listOf(1.5f, 2.5f, 4f)[index],
                Offset((i * (index + 3) * 137 % 1000) / 1000f * w, (i * i * (index + 2) * 53 % 1000) / 1000f * h))
        }
    }
}

fun sceneSky(scene: Int) = listOf(
    Color(0xFF13234A) to Color(0xFFF4B56A), Color(0xFF1A1038) to Color(0xFFC2527A), Color(0xFF03040F) to Color(0xFF1B1647)
)[scene.coerceIn(0, 2)]

/** Scene 0 mountains, 1 city, 2 space, 3 the user's own picture. */
@Composable
fun DepthWallpaper(vp: Vp, finger: () -> Offset, wall: String) {
    if (!vp.on("depth.on")) return
    val amount = vp.num("depth.amt", 50) / 100f * 60f
    val perf = LocalPerf.current
    val move = vp.on("depth.move", true) && perf.moving
    val touch = if (move) finger() else Offset.Zero
    val x by animateFloatAsState(if (move) -touch.x * amount else 0f, tween(500), label = "px")
    val y by animateFloatAsState(if (move) -touch.y * amount * .6f else 0f, tween(500), label = "py")
    var endless: State<Float>? = null
    if (move && perf.endlessEffects) {
        val loop = rememberSlowLoop(28_000, true)!!
        endless = remember(loop) { derivedStateOf { -kotlin.math.cos(loop.value * 2 * Math.PI.toFloat()) } }
    }
    Crossfade(vp.num("depth.scene", 0), Modifier.fillMaxSize().clipToBounds(), tween(800), "scene") { scene ->
        if (scene == 3) Box(Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.1f; scaleY = 1.1f; translationX = (x + (endless?.value ?: 0f) * amount * .2f) * density; translationY = y * density
        }) { Wallpaper(wall) }
        else {
            val (top, bottom) = sceneSky(scene)
            Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
                val drift = endless?.value ?: 0f
                for (i in 0..2) translate((x + drift * amount * .2f) * density * (i + 1) / 3f, y * density * (i + 1) / 3f) { layer(scene, i) }
            }
        }
    }
}

// ---- Weather background ----
/** null means: keep the original background. */
fun weatherScene(vp: Vp): String? {
    if (!vp.on("weather.on")) return null
    val mode = vp.text("weather.mode", "live")
    if (mode != "live") return mode
    val w = currentWeather ?: return null
    return when {
        w.code >= 95 -> "storm"
        w.code in 71..77 || w.code == 85 || w.code == 86 -> "snow"
        w.rain -> "rain"
        w.code >= 2 -> "cloudy"
        w.day -> "sunny"
        else -> "night"
    }
}

@Composable
fun WeatherLoader(vp: Vp, city: String) {
    val api = vp.text("weather.api", DEFAULT_WEATHER_API)
    if (!vp.on("weather.on") || vp.text("weather.mode", "live") != "live") return
    val factor = LocalPerf.current.updateFactor
    WhileVisible(Triple(city, api, factor)) {
        while (city.isNotBlank()) {
            currentWeather = withContext(Dispatchers.IO) { runCatching { loadWeather(city, api) }.getOrNull() }
            delay((if (currentWeather == null) 5 * 60_000L else 30 * 60_000L) * factor)
        }
    }
}

@Composable
fun WeatherBackground(scene: String) {
    val perf = LocalPerf.current
    val moving = perf.moving
    var time by remember { mutableFloatStateOf(0f) }
    if (moving) WhileVisible(scene to perf.frameMillis) {
        // Real time, so it neither stops nor slows down while a page scrolls
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { delay(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); time += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    val night = scene == "night" || currentWeather?.day == false
    Crossfade(scene, animationSpec = tween(900), label = "weather") { s ->
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            val w = size.width
            val h = size.height
            drawRect(Color(when (s) {
                "sunny" -> 0x22FFB347; "cloudy" -> 0x558290A8; "rain" -> 0x880A1A30; "storm" -> 0x99050814; "snow" -> 0x558FA8C8; else -> 0x77020310 }))
            if (night) repeat((70 * perf.particleShare).toInt()) {
                drawCircle(Color.White.copy(alpha = .4f + .4f * sin(time * 2 + it)), 2f, Offset(it * 157 % w, it * 89 % (h * .6f)))
            }
            if (s == "sunny") drawCircle(Brush.radialGradient(listOf(Color(0xCCFFD36B), Color.Transparent), Offset(w * .9f, 0f), 520f + sin(time) * 40),
                560f, Offset(w * .9f, 0f))
            if (s == "cloudy" || s == "rain" || s == "storm") repeat(5) {
                val x = (it * 420 + time * (14 + it * 5)) % (w + 600) - 300
                val y = 60f + it * 57 % 200
                val cloud = Color(0x26DFE6F5)
                drawCircle(cloud, 90f, Offset(x, y)); drawCircle(cloud, 110f, Offset(x + 85, y - 30)); drawCircle(cloud, 80f, Offset(x + 180, y))
            }
            if (s == "rain" || s == "storm") repeat((120 * perf.particleShare).toInt()) {
                val x = it * 97 % w
                val y = (it * 131 + time * 1200) % (h + 60) - 60
                drawLine(Color(0x88BFE0FF), Offset(x, y), Offset(x - 6, y + 36), 2.5f)
            }
            // A soft flash, far apart, to stay comfortable to look at
            if (s == "storm" && moving && time % 7f < .12f) drawRect(Color(0x55E8F0FF))
            if (s == "snow") repeat((110 * perf.particleShare).toInt()) {
                drawCircle(Color(0xCCFFFFFF), 2f + it % 3, Offset((it * 83 + sin(time + it) * 40 + w) % w, (it * 71 + time * (40 + it % 40)) % h))
            }
        }
    }
}

// ---- Adaptive colour ----
/** The chosen colours apply only when enabled; otherwise the original scheme is returned untouched. */
fun adapt(base: ColorScheme, vp: Vp): ColorScheme {
    if (!vp.on("color.on")) return base
    val accent = Color(vp.color("color.a", 0xFF8AB4F8))
    val panel = Color(vp.color("color.b", 0xFF3B2A6B))
    val dark = base.background.luminance() < .5f
    val back = lerp(panel, if (dark) Color.Black else Color.White, .72f)
    return base.copy(primary = accent, onPrimary = if (accent.luminance() > .4f) Color.Black else Color.White,
        secondaryContainer = lerp(panel, accent, .25f), background = back, surface = back,
        surfaceVariant = lerp(panel, back, .4f), surfaceContainer = lerp(panel, back, .5f),
        surfaceContainerHighest = lerp(panel, back, .3f))
}

/** Dominant colour of a picture, as (accent, panel). */
suspend fun coloursFrom(context: android.content.Context, uri: String): Pair<Long, Long>? = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))) { d, _, _ ->
            d.setTargetSize(40, 40); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val pixels = IntArray(1600).also { bitmap.getPixels(it, 0, 40, 0, 0, 40, 40) }
        val main = pixels.groupBy { (it shr 21 and 7) * 64 + (it shr 13 and 7) * 8 + (it shr 5 and 7) }.values.maxBy { it.size }
        val average = Color(main.map { it shr 16 and 255 }.average().toInt(), main.map { it shr 8 and 255 }.average().toInt(),
            main.map { it and 255 }.average().toInt())
        lerp(average, Color.White, .55f).toArgbLong() to lerp(average, Color.Black, .45f).toArgbLong()
    }.getOrNull()
}

fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFF

/** Two soft lights in the theme colour that drift slowly behind Home. Position is read while drawing, so nothing recomposes. */
@Composable
fun HomeLights(color: Color) {
    val moving = LocalHomeAnim.current == 2 && LocalPerf.current.moving
    // Slow light needs few pictures; it rests while a page scrolls
    var phase by remember { mutableFloatStateOf(.94f) }
    if (moving) WhileVisible(Unit) { while (true) { val step = if (resting) 100L else 50L; delay(step); if (!scrolling) phase += step / 24_000f * Math.PI.toFloat() } }
    Canvas(Modifier.fillMaxSize()) {
        val t = (1f - kotlin.math.cos(phase)) / 2f
        val r = size.maxDimension * .55f
        fun light(at: Offset, alpha: Float) = drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), at, r), r, at)
        light(Offset(size.width * (.05f + .4f * t), size.height * (-.05f + .25f * t)), .26f)
        light(Offset(size.width * (1.05f - .45f * t), size.height * (.25f + .3f * t)), .14f)
    }
}
