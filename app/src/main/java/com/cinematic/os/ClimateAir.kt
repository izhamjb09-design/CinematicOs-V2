package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Crystals that grow from the corners of a panel of 319 by 280; always the same ones, longer when it is colder. One path for each thickness. */
private val CORNERS = listOf(Triple(8f, 20f, .75f), Triple(60f, 2f, 1.3f), Triple(2f, 90f, .3f), Triple(311f, 20f, 2.4f), Triple(250f, 2f, 1.85f), Triple(317f, 95f, 2.85f), Triple(8f, 262f, -.75f), Triple(70f, 278f, -1.25f), Triple(311f, 262f, -2.4f), Triple(244f, 278f, -1.9f))
private fun ice(cold: Float, roots: List<Triple<Float, Float, Float>> = CORNERS): List<Path> {
    val out = List(3) { Path() }; val r = kotlin.random.Random(7)
    fun twig(x: Float, y: Float, a: Float, l: Float, d: Int) {
        if (d < 0 || l < 3f) return
        val ex = x + cos(a) * l; val ey = y + sin(a) * l
        out[d].moveTo(x, y); out[d].lineTo(ex, ey)
        for (k in listOf(.45f, .72f)) { val q = x + cos(a) * l * k; val w = y + sin(a) * l * k; twig(q, w, a + 1.02f, l * (.38f + r.nextFloat() * .12f), d - 1); twig(q, w, a - 1.02f, l * (.38f + r.nextFloat() * .12f), d - 1) }
        twig(ex, ey, a + (r.nextFloat() - .5f) * .3f, l * .62f, d - 1)
    }
    roots.forEach { (x, y, a) -> twig(x, y, a + (r.nextFloat() - .5f) * .3f, (16 + r.nextFloat() * 14) * (.45f + .75f * cold), 2) }
    return out
}

/** Ice and a little snow when it is cold, a glow and rising air when it is hot. It only moves while it is seen and the launcher may move. */
@Composable
fun ClimateAir(cold: Float, hot: Float, light: Boolean, time: State<Float>) {
    val step = (cold * 12).toInt()
    val crystals = remember(step) { if (cold > 0f) ice((step + 1) / 13f) else emptyList() }
    val white = if (light) Color(0xFF6FAED0) else Color(0xFFE9F9FF)
    // The ice stands still in a layer of its own; only the snow and the air are drawn again
    if (cold > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val u = size.width / 319f; rime(cold, 34f * u)
        drawContext.canvas.save(); drawContext.canvas.scale(u, u)
        crystals.forEachIndexed { d, p -> drawPath(p, white.copy(alpha = .35f + cold * .5f), style = Stroke(.5f + d * .42f, cap = StrokeCap.Round)) }
        drawContext.canvas.restore()
    }
    if (hot > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Brush.verticalGradient(listOf(Color(0x00FF7A3C), Color(0xFFFF7A3C).copy(alpha = hot * .3f), Color(0xFFFF6A2E).copy(alpha = hot * .78f)), size.height * .25f, size.height)) }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val s = time.value; val u = size.width / 319f
        if (cold > 0f) {
            repeat((4 + 10 * cold).toInt()) { i -> val fall = 7f + i * 13 % 6; val k = ((s + i * 17 % 9) / fall) % 1f
                drawCircle(white.copy(alpha = .75f * minOf(1f, (1f - k) * 6)), (1.5f + i % 3 * .5f) * u, Offset(((i * 37 + 11) % 96) / 100f * size.width + sin(s * .8f + i) * 5 * u + k * 12 * u, k * (size.height + 12 * u) - 6 * u)) }
        }
        if (hot > 0f) {
            puffs(s, hot, 5, 6, 110.dp)
            repeat(5) { i -> val k = (s / 4.5f + i * .2f) % 1f; val a = sin(k * PI.toFloat()) * hot * .45f; val x = (24 + i * 60) * u; val y = size.height + 60 * u - k * 300 * u
                val p = Path(); for (j in 0..18) { val yy = y - j * 4.7f * u; val xx = x + sin(j * .55f + s * 1.6f + i) * (4 + 3 * k) * u; if (j == 0) p.moveTo(xx, yy) else p.lineTo(xx, yy) }
                drawPath(p, Color(0xFFFFD0A0).copy(alpha = a), style = Stroke(3 * u, cap = StrokeCap.Round)) }
        }
    }
}

/** One clock for all the snow and air of the control. It only runs while something moves and is seen. */
@Composable
fun airTime(active: Boolean): State<Float> {
    val moving = active && LocalPerf.current.moving && LocalHomeAnim.current > 0 && !still
    val time = remember { mutableFloatStateOf(3f) }
    WhileVisible(moving) { var last = android.os.SystemClock.uptimeMillis(); while (moving) { beat(if (resting) 120 else 50); val n = android.os.SystemClock.uptimeMillis(); time.floatValue += (n - last).coerceAtMost(200) / 1000f; last = n } }
    return time
}
private fun DrawScope.rime(cold: Float, wide: Float) {
    val frost = Color(0xFFDFF6FF).copy(alpha = cold * .5f)
    listOf(Brush.verticalGradient(listOf(frost, Color.Transparent), 0f, wide), Brush.verticalGradient(listOf(Color.Transparent, frost), size.height - wide, size.height), Brush.horizontalGradient(listOf(frost, Color.Transparent), 0f, wide), Brush.horizontalGradient(listOf(Color.Transparent, frost), size.width - wide, size.width)).forEach { drawRect(it) }
}
/** One soft cloud, painted once and then only moved. */
private val cloud by lazy { ImageBitmap(64, 64).also { androidx.compose.ui.graphics.Canvas(it).drawCircle(Offset(32f, 32f), 32f, Paint().apply { shader = RadialGradientShader(Offset(32f, 32f), 32f, listOf(Color(0xFFFFE6CC), Color(0x88FFB27A), Color(0x00FFB27A)), listOf(0f, .45f, 1f)) }) } }
/** Warm vapour that rises, widens and fades. */
private fun DrawScope.puffs(s: Float, hot: Float, many: Int, seed: Int, wide: Dp) = repeat(many) { i ->
    val d = wide.toPx() * (.8f + (i * 7 + seed) % 5 * .12f); val k = ((s + (i * 17 + seed * 3) % 80 / 10f) / (5f + (i * 3 + seed) % 4)) % 1f
    val a = (if (k < .3f) k / .3f else (1f - k) / .7f) * hot * .62f; val w = d * (.6f + 1.1f * k); val h = w * 1.25f
    val x = (i * 37 + seed * 13) % 92 / 100f * size.width + d / 2 + 18.dp.toPx() * k; val y = size.height + d * .3f - d * 1.9f * k
    if (a > .01f) drawImage(cloud, dstOffset = IntOffset((x - w / 2).toInt(), (y - h / 2).toInt()), dstSize = IntSize(w.toInt() + 1, h.toInt() + 1), alpha = a)
}
/** The same weather in a button or a wide panel: frost at the edges, falling snow, a glow from below, vapour. */
@Composable
fun ControlAir(cold: Float, hot: Float, light: Boolean, time: State<Float>, seed: Int, flakes: Int, clouds: Int, wide: Dp, crystals: Boolean, modifier: Modifier = Modifier.fillMaxSize()) = Box(modifier) {
    val white = if (light) Color(0xFF6FAED0) else Color(0xFFE9F9FF); val step = (cold * 12).toInt()
    if (cold > 0f) Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache {
        val w = size.width / density; val h = size.height / density
        val paths = if (crystals) ice((step + 1) / 13f, listOf(Triple(4f, 30f, .5f), Triple(40f, 2f, 1.1f), Triple(4f, h * .8f, -.4f), Triple(60f, h - 4, -1f), Triple(w - 4, 30f, 2.7f), Triple(w - 49, 2f, 2f), Triple(w - 4, h * .75f, -2.8f), Triple(w - 64, h - 4, -2.1f), Triple(w * .35f, h - 2, -1.4f), Triple(w * .66f, h - 2, -1.8f), Triple(w * .5f, 2f, 1.6f))) else emptyList()
        onDrawBehind {
            rime(cold, (if (crystals) 26 else 15) * density)
            drawContext.canvas.save(); drawContext.canvas.scale(density, density)
            paths.forEachIndexed { d, p -> drawPath(p, white.copy(alpha = .3f + cold * .45f), style = Stroke(.5f + d * .42f, cap = StrokeCap.Round)) }
            drawContext.canvas.restore()
        }
    })
    if (hot > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Brush.verticalGradient(listOf(Color(0x00FF6A2E), Color(0xFFFF6A2E).copy(alpha = hot * .42f)), size.height * .35f, size.height)) }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val s = time.value; val high = size.height + 12.dp.toPx()
        if (cold > 0f) repeat((flakes * (.35f + .65f * cold)).toInt()) { i ->
            val y = (s * (22 + (i * 5 + seed) % 5 * 5) * density + (i * .7548f + seed * .31f) % 1f * high) % high
            drawCircle(white.copy(alpha = .8f), (1.25f + (i + seed) % 4 * .5f) * density, Offset((i * .5698f + seed * .137f) % 1f * size.width + sin(s * .8f + i) * 5 * density, y - 6 * density))
        }
        if (hot > 0f) puffs(s, hot, clouds, seed, wide)
    }
}
/** Snow that has settled on the upper edge. */
@Composable
fun BoxScope.SnowCap(cold: Float, seed: Int, high: Dp, up: Dp) = Spacer(Modifier.align(androidx.compose.ui.Alignment.TopCenter).offset(y = -up).padding(horizontal = 22.dp).fillMaxWidth().height(high).drawWithCache {
    val w = size.width; val h = size.height; val r = kotlin.random.Random(seed * 7 + 3); val n = (w / (46 * density)).toInt().coerceIn(3, 26)
    val p = Path().apply { moveTo(0f, h * .85f); var x = 0f; for (i in 0 until n) { val to = w * (i + 1) / n; val top = h * (.05f + r.nextFloat() * .3f); val end = if (i == n - 1) h * .85f else h * (.3f + r.nextFloat() * .25f); cubicTo(x + (to - x) * .25f, top, x + (to - x) * .75f, top, to, end); x = to }; quadraticBezierTo(w / 2, h * 1.05f, 0f, h * .85f); close() }
    onDrawBehind { val a = .25f + cold * .7f; translate(0f, 1.5.dp.toPx()) { drawPath(p, Color(0xFF0B2A4A).copy(alpha = a * .35f)) }; drawPath(p, Color(0xFFF2FBFF).copy(alpha = a)) }
})
