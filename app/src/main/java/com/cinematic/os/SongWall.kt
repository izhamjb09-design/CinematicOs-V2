package com.cinematic.os

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 0 off, 1 flowing colours, 2 the moving album cover. */
val LocalSongWall = compositionLocalOf { 2 }

/** The song the player shows now, for the wallpaper behind the whole Music tab. */
object SongNow {
    /** The next song spreads from below, the one before from above. */
    var onward by mutableStateOf(true)
    var key by mutableStateOf("")
    var art by mutableStateOf<Bitmap?>(null)
    var playing by mutableStateOf(false)
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    /** Words of the song, the line being sung, and the person's own correction of the timing. */
    var words by mutableStateOf<LyricState?>(null)
    var line by mutableIntStateOf(-1)
    var shift by mutableLongStateOf(0L)
    var move: (Long) -> Unit = {}
    /** Jumps to the time of a line. Null when the player gives no length. */
    var seek by mutableStateOf<((Long) -> Unit)?>(null)
    /** The words fill the screen. */
    var full by mutableStateOf(false)
}

/** The prepared pictures of one song: a soft cover, the same with a fading edge, and its four main colours. */
private class SongLook(val key: String, val full: ImageBitmap?, val blob: ImageBitmap?, val colours: List<Color>)

private const val SIDE_PX = 64

/** White spot with a soft edge, coloured while drawing. */
internal val spot: ImageBitmap by lazy {
    val p = IntArray(SIDE_PX * SIDE_PX) { i -> (fade(i) * 255).toInt() shl 24 or 0xFFFFFF }
    Bitmap.createBitmap(p, SIDE_PX, SIDE_PX, Bitmap.Config.ARGB_8888).asImageBitmap()
}
private fun fade(i: Int): Float {
    val c = (SIDE_PX - 1) / 2f
    val d = (1f - hypot(i % SIDE_PX - c, i / SIDE_PX - c) / c).coerceIn(0f, 1f)
    return d * d * (3 - 2 * d)
}

private fun prepare(key: String, art: Bitmap?, theme: Color): SongLook {
    val base = FloatArray(3).also { ColorUtils.colorToHSL(theme.toArgb(), it) }
    fun shade(h: Float, s: Float, l: Float) = Color(ColorUtils.HSLToColor(floatArrayOf((h + 360) % 360, s.coerceIn(0f, .8f), l)))
    val plain = listOf(shade(base[0], base[1], .34f), shade(base[0] + 35, base[1], .28f), shade(base[0] - 35, base[1], .3f), shade(base[0] + 70, base[1], .24f))
    if (art == null) return SongLook(key, null, null, plain)
    return runCatching {
        val small = Bitmap.createScaledBitmap(art.copy(Bitmap.Config.ARGB_8888, false), SIDE_PX, SIDE_PX, true)
        val a = IntArray(SIDE_PX * SIDE_PX).also { small.getPixels(it, 0, SIDE_PX, 0, 0, SIDE_PX, SIDE_PX) }
        val hsl = FloatArray(3)
        // Main colours: the strongest pixels whose hues lie apart from each other
        val picked = mutableListOf<FloatArray>()
        a.filterIndexed { i, _ -> i % 7 == 0 }.map { FloatArray(3).also { h -> ColorUtils.colorToHSL(it, h) } }.sortedByDescending { it[1] * (1 - kotlin.math.abs(it[2] - .5f) * 1.6f) }
            .forEach { h -> if (picked.size < 4 && picked.none { o -> kotlin.math.abs(o[0] - h[0]).let { minOf(it, 360 - it) } < 28 && kotlin.math.abs(o[2] - h[2]) < .18f }) picked += h }
        val colours = List(4) { i -> picked[i % picked.size].let { h -> shade(h[0] + (i / picked.size) * 24, h[1], h[2].coerceIn(.2f, .46f)) } }
        // Richer and never too bright, so white text stays readable on it
        for (i in a.indices) { ColorUtils.colorToHSL(a[i], hsl); hsl[1] = (hsl[1] * 1.35f).coerceAtMost(.85f); hsl[2] = .1f + hsl[2] * .46f; a[i] = ColorUtils.HSLToColor(hsl) }
        var b = IntArray(a.size)
        repeat(3) { blurPass(a, b, SIDE_PX, SIDE_PX, 4); blurPass(b, a, SIDE_PX, SIDE_PX, 4) }
        b = IntArray(a.size) { (fade(it) * 255).toInt() shl 24 or (a[it] and 0xFFFFFF) }
        fun picture(p: IntArray) = Bitmap.createBitmap(p, SIDE_PX, SIDE_PX, Bitmap.Config.ARGB_8888).asImageBitmap()
        SongLook(key, picture(a), picture(b), colours)
    }.getOrDefault(SongLook(key, null, null, plain))
}

private fun DrawScope.patch(image: ImageBitmap, x: Float, y: Float, side: Float, angle: Float, alpha: Float, filter: ColorFilter?) = rotate(angle, Offset(x, y)) {
    drawImage(image, dstOffset = IntOffset((x - side / 2).toInt(), (y - side / 2).toInt()), dstSize = IntSize(side.toInt(), side.toInt()), alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.Low)
}

/**
 * A living picture made from the album cover. It drifts while the song plays, rests when the song is paused,
 * the page scrolls or effects are reduced, and melts into the next cover when the song changes.
 */
@Composable
fun SongWallpaper(key: String, art: Bitmap?, playing: Boolean, modifier: Modifier = Modifier, onTop: Boolean = false) {
    val style = LocalSongWall.current
    val perf = LocalPerf.current
    val theme = MaterialTheme.colorScheme.primary
    val latestArt by rememberUpdatedState(art)
    val look by produceState<SongLook?>(null, key, theme) { value = withContext(Dispatchers.Default) { prepare(key, latestArt, theme) } }
    val time = remember { mutableFloatStateOf(0f) }
    val alive = playing && !still && perf.memory != MemStep.CRITICAL && perf.level != AnimLevel.LOW && !perf.reducedMotion && (onTop || !perf.covered)
    if (alive) WhileVisible(perf.frameMillis) { var last = android.os.SystemClock.uptimeMillis(); while (true) { beat(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); if (onTop || !scrolling) time.floatValue += (now - last).coerceAtMost(150) / 1000f; last = now } }
    FadeOver(look, 1100, modifier) { l ->
        if (l == null) Box(Modifier.fillMaxSize())
        else {
            val tints = remember(l, CinematicThemeEngine.now) { l.colours.map { c -> ColorFilter.tint(if (CinematicThemeEngine.now == Skin.NOTHING) c.luminance().let { v -> Color(v, v, v) } else c) } }
            val grey = CinematicThemeEngine.grey; val ground = if (grey != null) Color(0xFF0A0A0A) else remember(l) { lerp(l.colours[0], Color.Black, .45f) }
            Canvas(Modifier.fillMaxSize()) {
                val t = time.floatValue
                val w = size.width; val h = size.height
                val long = maxOf(w, h)
                // Each patch goes round its own path, so the pattern does not visibly repeat
                fun x(speed: Float, start: Float, reach: Float) = w * (.5f + reach * sin(t * speed + start))
                fun y(speed: Float, start: Float, reach: Float) = h * (.5f + reach * cos(t * speed + start))
                drawRect(ground)
                clipped {
                    val full = l.full; val blob = l.blob
                    if (style == 2 && full != null && blob != null) {
                        patch(full, w / 2, h / 2, hypot(w, h) * 1.05f, t * 3f, 1f, grey)
                        patch(blob, x(.17f, 0f, .42f), y(.13f, 1f, .4f), long * .95f, -t * 6f, .9f, grey)
                        patch(blob, x(.12f, 2.4f, .46f), y(.19f, 3.6f, .45f), long * .75f, 120 + t * 8f, .85f, grey)
                    } else {
                        patch(spot, x(.21f, 0f, .42f), y(.16f, .5f, .4f), long * 1.15f, 0f, .95f, tints[0])
                        patch(spot, x(.15f, 2f, .46f), y(.23f, 2.6f, .45f), long * .95f, 0f, .9f, tints[1])
                        patch(spot, x(.26f, 4f, .44f), y(.12f, 4.4f, .42f), long * .85f, 0f, .85f, tints[2])
                        patch(spot, x(.11f, 5.4f, .4f), y(.28f, 1.4f, .4f), long * .7f, 0f, .8f, tints[3])
                    }
                }
                drawRect(Color.Black.copy(alpha = .18f)); with(CinematicThemeEngine) { overSong() }
            }
        }
    }
}
private inline fun DrawScope.clipped(block: DrawScope.() -> Unit) { drawContext.canvas.save(); drawContext.canvas.clipRect(0f, 0f, size.width, size.height); block(); drawContext.canvas.restore() }

/** The same picture behind the whole Music tab, a little darker so that white words stay readable. */
@Composable
fun MusicTabWallpaper() {
    if (SongNow.key.isEmpty() || LocalSongWall.current == 0) return
    Box(Modifier.fillMaxSize()) {
        SongWallpaper(SongNow.key, SongNow.art, SongNow.playing && !SongNow.full, Modifier.fillMaxSize())
        val ground = MaterialTheme.colorScheme.background
        Box(Modifier.fillMaxSize().background(if (ground.luminance() > .5f) SolidColor(ground.copy(alpha = .5f)) else Brush.verticalGradient(listOf(Color.Black.copy(alpha = .3f), Color.Black.copy(alpha = .16f), Color.Black.copy(alpha = .4f)))))
    }
}

/** The cover itself, large and softly out of focus behind the whole Music tab, dark at the left and below, with cool light at the right. */
@Composable
fun PosterBackdrop() { val art = SongNow.art; val key = SongNow.key; val latest by rememberUpdatedState(art); val ground = MaterialTheme.colorScheme.background
    val soft by produceState<Pair<String, ImageBitmap?>>("" to null, key) { value = key to withContext(Dispatchers.Default) { runCatching { latest?.let { a -> val w = 260; val h = (260f * a.height / a.width).toInt().coerceIn(60, 400); val p = IntArray(w * h)
        Bitmap.createScaledBitmap(if (a.config == Bitmap.Config.HARDWARE) a.copy(Bitmap.Config.ARGB_8888, false) else a, w, h, true).getPixels(p, 0, w, 0, 0, w, h); val q = IntArray(p.size); repeat(2) { blurPass(p, q, w, h, 2); blurPass(q, p, h, w, 2) }; Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888).asImageBitmap() } }.getOrNull() } }
    Box(Modifier.fillMaxSize().background(Color(0xFF05070E))) {
        if (key.isNotEmpty()) FadeOver(soft, 900, Modifier.fillMaxSize().tilted(1.4f)) { (_, b) -> Canvas(Modifier.fillMaxSize()) { if (b != null) { val s = maxOf(size.width * 1.24f / b.width, size.height * 1.24f / b.height); val w = b.width * s; val h = b.height * s
            // The upper middle of a cover, where faces are, stands in the middle of the screen
            drawImage(b, dstOffset = IntOffset((size.width * .53f - w / 2).toInt(), (size.height * .55f - h * .42f).toInt().coerceAtMost(0)), dstSize = IntSize(w.toInt(), h.toInt()), colorFilter = CinematicThemeEngine.grey, filterQuality = FilterQuality.Medium) } } }
        Canvas(Modifier.fillMaxSize()) { val w = size.width; val h = size.height
            drawRect(Brush.verticalGradient(.34f to Color.Transparent, .9f to Color(0xC203060E))); drawRect(Brush.horizontalGradient(0f to Color(0xC204100F), .22f to Color(0x4D04100F), .48f to Color.Transparent, 1f to Color(0x66040A24)))
            if (CinematicThemeEngine.now == Skin.ONEUI || CinematicThemeEngine.now == Skin.NOTHING) with(CinematicThemeEngine) { overSong() } else { drawRect(Brush.radialGradient(listOf(Color(0x8C2F4DC0), Color.Transparent), Offset(w, h * .12f), w * .45f)); drawRect(Brush.radialGradient(listOf(Color(0x668A2F8C), Color.Transparent), Offset(w, h * .62f), w * .25f)) }
            if (ground.luminance() > .5f) drawRect(Color(0x14FFFFFF)) } } }
