package com.cinematic.os

import android.app.ActivityOptions
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Water: a drop falls on the icon and spreads until it is the screen, and the next cover spreads over the album in the same way. Everything is one drawing
 * whose numbers change; nothing is measured, blurred or put together again on the way, so nothing can flicker.
 */

/** The opening of one app. [at] is the place on the screen in pixels. */
class Dive(val app: App, val at: Offset, val light: Boolean, val sort: Sort, /** Drawn over the app that opens instead of in the launcher */ val over: Boolean = false, val go: () -> Boolean) { val hues: List<Color> by lazy { val b = app.icon.asAndroidBitmap(); val px = runCatching { val s = android.graphics.Bitmap.createScaledBitmap(if (b.config == android.graphics.Bitmap.Config.HARDWARE) b.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else b, 24, 24, true); IntArray(576).also { s.getPixels(it, 0, 24, 0, 0, 24, 24) } }.getOrDefault(IntArray(0)); iconHues(px, app.color).map { Color(it or (0xFF shl 24)) } } }
object Diving {
    var now by mutableStateOf<Dive?>(null)
    /** Set when the launcher is in front again: the drop goes back to its icon. */
    var back by mutableIntStateOf(0)
    private var late = false
    /** How the window of the app comes in. The heavy ones load behind the light, so the light costs no time of its own. */
    fun options(c: Context): Bundle? { val d = now ?: return null; return runCatching { if (d.over) ActivityOptions.makeCustomAnimation(c, 0, 0).toBundle() else ActivityOptions.makeCustomAnimation(c, if (d.light) R.anim.water_late else R.anim.water_in, if (d.light) R.anim.water_stay else R.anim.water_hold).toBundle() }.getOrNull() }
}

@Composable
fun WaterDive(over: Boolean = false) {
    val d = Diving.now ?: return; if (d.over != over) return
    key(d) {
        val spread = remember { Animatable(0f) }; val light = remember { Animatable(0f) }; val seen = remember { Animatable(1f) }; val back = remember { Diving.back }; val scope = rememberCoroutineScope()
        var opened by remember { mutableStateOf(false) }; val hues = remember { d.hues }; val time = remember { mutableFloatStateOf(0f) }
        LaunchedEffect(d) {
            if (d.light) launch { delay(330); light.animateTo(1f, tween(300)) }
            spread.animateTo(1f, tween(540, easing = LinearEasing)); opened = d.go()
            if (!opened) { launch { light.animateTo(0f, tween(160)) }; spread.animateTo(0f, tween(320)); if (Diving.now === d) Diving.now = null; return@LaunchedEffect }
            // The app opens under the water without any movement of its own, and the water clears once it had time to draw
            if (d.over) { delay(if (d.light) 2500 else 420); seen.animateTo(0f, tween(280)); if (Diving.now === d) Diving.now = null; return@LaunchedEffect }
            // Still in front after a while: whatever was to open did not cover the launcher
            delay(if (d.light) 5200 else 2600); launch { light.animateTo(0f, tween(200)) }; seen.animateTo(0f, tween(260)); if (Diving.now === d) Diving.now = null
        }
        if (Diving.back != back && !d.over) LaunchedEffect(Diving.back) { light.snapTo(0f); spread.animateTo(0f, tween(360, easing = LinearEasing)); if (Diving.now === d) Diving.now = null }
        if (d.light) LaunchedEffect(d) { val from = withFrameMillis { it }; while (true) withFrameMillis { time.floatValue = (it - from) / 1000f } }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }.then(if (d.over) Modifier else Modifier.pointerInput(d) { detectTapGestures { } })) {
            val brush = remember(hues) { listOf(lerp(hues[0], Color(0xFF05060C), .34f), lerp(hues[0], Color(0xFF05060C), .12f), hues[0]) }
            Canvas(Modifier.fillMaxSize()) { val far = reach(d.at.x, d.at.y, size.width, size.height) * 1.04f; val v = spread.value; val r = dropRadius(v, 34.dp.toPx(), far); if (r <= .5f) return@Canvas
                // A ring of water runs ahead
                if (v < .8f) { val k = v / .8f; val w = 34.dp.toPx() + 280.dp.toPx() * (1f - (1f - k) * (1f - k)); if (w > r) drawCircle(Color.White.copy(alpha = .5f * (1f - k)), w, d.at, style = Stroke(2.5.dp.toPx())) }
                val a = (r / 24.dp.toPx()).coerceAtMost(1f)
                drawCircle(Brush.radialGradient(0f to brush[0], .7f to brush[1], 1f to brush[2], center = d.at, radius = r), r, d.at, alpha = a)
                if (r < far * .98f) { val shine = Offset(d.at.x - r * .2f, d.at.y - r * .3f); drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .3f), Color.Transparent), shine, r * .7f), r * .7f, shine)
                    drawCircle(Color.White.copy(alpha = .6f), r - 1.5.dp.toPx(), d.at, style = Stroke(3.dp.toPx())); drawCircle(Color.White.copy(alpha = .16f), r - 9.dp.toPx(), d.at, style = Stroke(14.dp.toPx())) } }
            if (d.light) Box(Modifier.fillMaxSize().graphicsLayer { alpha = light.value }) { LoadLight(d, hues, time) }
            else Column(Modifier.fillMaxSize().graphicsLayer { alpha = ((spread.value - .7f) / .3f).coerceIn(0f, 1f) }, Arrangement.Center, Alignment.CenterHorizontally) { Image(d.app.icon, null, Modifier.size(112.dp).clip(RoundedCornerShape(30.dp))); Spacer(Modifier.height(14.dp)); Text(d.app.name, color = Color.White, style = TextStyle(fontSize = big(30f), fontWeight = FontWeight.SemiBold)) }
        }
    }
}
@Composable private fun big(v: Float) = with(LocalDensity.current) { v.dp.toSp() }

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(k: Float) = 1f - (1f - k) * (1f - k) * (1f - k)
private fun both(k: Float) = k * k * (3 - 2 * k)
private val say3 get() = mapOf(Sort.FILM to listOf(say("Getting your", "Menyediakan"), say("shows", "rancangan"), say("ready", "awak")), Sort.WAVE to listOf(say("Getting your", "Menyediakan"), say("videos", "video"), say("ready", "awak")), Sort.SONG to listOf(say("Getting your", "Menyediakan"), say("music", "muzik"), say("ready", "awak")),
    Sort.SKY to listOf(say("Looking at the", "Melihat"), say("sky", "langit"), say("for you", "untuk awak")), Sort.LENS to listOf(say("Coming into", "Sedang"), say("focus", "fokus"), ""), Sort.GAME to listOf(say("Get", "Bersedia"), say("ready", "main"), ""), Sort.KIDS to listOf(say("Time for some", "Masa untuk"), say("fun", "seronok"), ""))

/** Dark, with soft light in the colours of the app. Its icon turns in, the name comes out from behind it, then a few words. */
@Composable
private fun LoadLight(d: Dive, hues: List<Color>, time: FloatState) {
    val (p, q, r) = hues
    Canvas(Modifier.fillMaxSize()) { val t = time.floatValue; val u = size.minDimension; drawRect(Color(0xFF04050B))
        fun light(c: Color, x: Float, y: Float, k: Float, a: Float) { val at = Offset(x * size.width, y * size.height); drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), at, u * k), u * k, at) }
        val s1 = .5f - .5f * cos(t * .62f); val s2 = .5f - .5f * cos(t * .74f + .4f); val s3 = .5f - .5f * cos(t * .5f)
        light(p, .06f + .32f * s1, .05f + .3f * s1, .62f, .72f); light(q, .95f - .32f * s2, .98f - .28f * s2, .62f - .1f * s2, .7f); light(r, .46f + .14f * s3, .95f - .4f * s3, .42f + .16f * s3, .24f)
        behind(d.sort, t, p, q, r) }
    val look = remember { TextStyle(color = Color.White, fontWeight = FontWeight.Bold, platformStyle = PlatformTextStyle(includeFontPadding = false)) }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        var wide by remember { mutableIntStateOf(0) }
        Row(Modifier.graphicsLayer { val k = both(part(time.floatValue, 1.62f, 1.95f)); val s = 1f - .34f * k; scaleX = s; scaleY = s; translationY = -54.dp.toPx() * k }, verticalAlignment = Alignment.CenterVertically) {
            Image(d.app.icon, null, Modifier.graphicsLayer { val t = time.floatValue; val a = out(part(t, .3f, .8f)); val go = both(part(t, .8f, 1.12f)); translationX = wide / 2f * (1f - go); rotationY = -200f * (1f - a); scaleX = .15f + .85f * a; scaleY = scaleX; alpha = a; cameraDistance = 14f }.size(104.dp).clip(RoundedCornerShape(28.dp)))
            Box(Modifier.clipToBounds().padding(start = 24.dp).onSizeChanged { wide = it.width }) { Text(d.app.name, Modifier.graphicsLayer { val k = out(part(time.floatValue, .84f, 1.28f)); translationX = -(size.width + 30.dp.toPx()) * (1f - k); alpha = if (k == 0f) 0f else 1f }, style = look.copy(fontSize = big(if (d.app.name.length > 14) 46f else 70f)), maxLines = 1, softWrap = false) } }
        val words = say3[d.sort] ?: listOf(say("Opening", "Membuka"), d.app.name, say("for you", "untuk awak"))
        Row(Modifier.offset(y = 44.dp), Arrangement.spacedBy(10.dp)) { words.filter { it.isNotEmpty() }.forEachIndexed { i, w -> Text(w, Modifier.graphicsLayer { val k = out(part(time.floatValue, 1.75f + i * .13f, 2.15f + i * .13f)); alpha = k; translationY = 22.dp.toPx() * (1f - k) }, color = if (i == 1) lerp(p, Color.White, .25f) else Color.White, style = look.copy(fontSize = big(36f), fontWeight = FontWeight.SemiBold), maxLines = 1) } }
    }
}
private val spots = List(40) { val r = kotlin.random.Random(it * 13 + 5); floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
private fun DrawScope.behind(s: Sort, t: Float, p: Color, q: Color, r: Color) { val w = size.width; val h = size.height; val u = size.minDimension
    when (s) {
        Sort.FILM -> repeat(4) { i -> val x = w * (.14f + i * .24f); val turn = -20f + i * 13f + sin(t * .9f + i * 1.3f) * 10f; rotate(turn, Offset(x, -h * .08f)) { drawPath(Path().apply { moveTo(x - w * .006f, -h * .08f); lineTo(x + w * .006f, -h * .08f); lineTo(x + w * .1f, h * 1.1f); lineTo(x - w * .1f, h * 1.1f); close() }, Brush.verticalGradient(listOf((if (i % 2 == 0) p else q).copy(alpha = .34f), Color.Transparent), -h * .08f, h * .95f)) } }
        Sort.WAVE -> repeat(4) { i -> val k = (t / 2.8f + i / 4f) % 1f; drawCircle((if (i % 2 == 0) p else q).copy(alpha = .55f * (1f - k)), u * .8f * k, center, style = Stroke(3.dp.toPx())) }
        Sort.SONG -> { val n = 34; val b = w / n * .42f; val brush = Brush.verticalGradient(listOf(r, p), h * .7f, h * .97f); repeat(n) { i -> val k = .22f + .78f * (.5f + .5f * sin(t * (4f + i * 7 % 5) + i * 1.7f)); val high = h * (.06f + (i * 53 % 17) / 17f * .2f) * k; drawRoundRect(brush, Offset(w * (i + .5f) / n - b / 2, h * .97f - high), Size(b, high), CornerRadius(b / 2), alpha = .6f) } }
        Sort.SKY -> spots.take(28).forEach { (x, y, z) -> val at = ((t * (.9f + z * .5f) + y) % 1f) * (h + 80.dp.toPx()) - 80.dp.toPx(); drawLine(Brush.verticalGradient(listOf(Color.Transparent, q.copy(alpha = .6f)), at, at + 70.dp.toPx()), Offset(x * w, at), Offset(x * w, at + 70.dp.toPx()), 2.dp.toPx(), StrokeCap.Round) }
        Sort.LENS -> repeat(3) { i -> rotate(t * (40f - i * 9f) * if (i % 2 == 0) 1 else -1) { val k = u * (.24f + i * .1f); drawCircle(p.copy(alpha = .17f), k, center, style = Stroke(18.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(k * .24f, k * .14f)))) } }
        Sort.GAME -> spots.take(22).forEachIndexed { i, (x, y, z) -> val long = w * (.08f + z * .12f); val at = ((t * (.8f + z) + x) % 1f) * (w + long) - long; drawLine(Brush.horizontalGradient(listOf(Color.Transparent, (if (i % 2 == 0) p else q).copy(alpha = .6f)), at, at + long), Offset(at, y * h), Offset(at + long, y * h), 3.dp.toPx(), StrokeCap.Round) }
        Sort.KIDS -> spots.take(16).forEachIndexed { i, (x, y, z) -> val k = (t * (.16f + z * .1f) + y) % 1f; val o = Offset(w * x + sin(t + i) * 14.dp.toPx(), h * (1.1f - k * 1.25f)); val b = (14 + z * 34).dp.toPx(); drawCircle(listOf(p, q, r)[i % 3].copy(alpha = .3f), b, o); drawCircle(Color.White.copy(alpha = .35f), b, o, style = Stroke(1.5.dp.toPx())) }
        Sort.RING -> repeat(2) { i -> val k = u * (.25f + i * .13f); drawCircle(Color.White.copy(alpha = .12f), k, center, style = Stroke(2.dp.toPx())); val a = t * (if (i == 0) 1.25f else -.8f); val o = Offset(center.x + cos(a) * k, center.y + sin(a) * k); drawCircle(Brush.radialGradient(listOf(p.copy(alpha = .6f), Color.Transparent), o, 26.dp.toPx()), 26.dp.toPx(), o); drawCircle(p, 8.dp.toPx(), o) }
    } }

/**
 * Another [target] spreads over the one before like water, from below or from above. While it runs both stand still, and only the edge of the water moves.
 */
@Composable
fun <T> WaterOver(target: T, below: Boolean, on: Boolean, modifier: Modifier, content: @Composable (T) -> Unit) {
    var shown by remember { mutableStateOf(target) }; var coming by remember { mutableStateOf<T?>(null) }; val p = remember { Animatable(0f) }; var from by remember { mutableStateOf(true) }
    LaunchedEffect(target) { coming?.let { shown = it }; if (target == shown) { coming = null; return@LaunchedEffect }; if (!on) { coming = null; shown = target; return@LaunchedEffect }
        p.snapTo(0f); from = below; coming = target; p.animateTo(1f, tween(820, easing = FastOutSlowInEasing)); shown = target; coming = null }
    val path = remember { Path() }
    Box(modifier) { listOfNotNull(shown, coming).distinct().forEach { one -> key(one) { val new = one == coming
        Box(Modifier.fillMaxSize().then(if (!new) Modifier else Modifier.drawWithContent { val at = Offset(size.width / 2, if (from) size.height else 0f); val r = kotlin.math.hypot(size.width / 2, size.height) * 1.04f * p.value
            path.rewind(); path.addOval(Rect(at, r)); clipPath(path) { this@drawWithContent.drawContent() }
            if (p.value > 0f && p.value < 1f) { val a = 1f - p.value * .5f; drawCircle(Color.White.copy(alpha = .62f * a), r, at, style = Stroke(3.dp.toPx())); drawCircle(Color.White.copy(alpha = .14f * a), (r - 12.dp.toPx()).coerceAtLeast(0f), at, style = Stroke(20.dp.toPx())) } })) { content(one) } } } }
}

/** What a drawing over other apps needs to run by itself. */
class OverOwner : androidx.lifecycle.LifecycleOwner, androidx.savedstate.SavedStateRegistryOwner {
    private val life = androidx.lifecycle.LifecycleRegistry(this); private val saved = androidx.savedstate.SavedStateRegistryController.create(this)
    override val lifecycle: androidx.lifecycle.Lifecycle get() = life
    override val savedStateRegistry get() = saved.savedStateRegistry
    init { saved.performRestore(null); life.currentState = androidx.lifecycle.Lifecycle.State.RESUMED }
    fun end() { life.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED }
}
