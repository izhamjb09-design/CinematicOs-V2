package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Crystals that grow from the corners of a panel of 319 by 280; always the same ones, longer when it is colder. One path for each thickness. */
private fun ice(cold: Float): List<Path> {
    val out = List(3) { Path() }; val r = kotlin.random.Random(7)
    fun twig(x: Float, y: Float, a: Float, l: Float, d: Int) {
        if (d < 0 || l < 3f) return
        val ex = x + cos(a) * l; val ey = y + sin(a) * l
        out[d].moveTo(x, y); out[d].lineTo(ex, ey)
        for (k in listOf(.45f, .72f)) { val q = x + cos(a) * l * k; val w = y + sin(a) * l * k; twig(q, w, a + 1.02f, l * (.38f + r.nextFloat() * .12f), d - 1); twig(q, w, a - 1.02f, l * (.38f + r.nextFloat() * .12f), d - 1) }
        twig(ex, ey, a + (r.nextFloat() - .5f) * .3f, l * .62f, d - 1)
    }
    listOf(Triple(8f, 20f, .75f), Triple(60f, 2f, 1.3f), Triple(2f, 90f, .3f), Triple(311f, 20f, 2.4f), Triple(250f, 2f, 1.85f), Triple(317f, 95f, 2.85f), Triple(8f, 262f, -.75f), Triple(70f, 278f, -1.25f), Triple(311f, 262f, -2.4f), Triple(244f, 278f, -1.9f))
        .forEach { (x, y, a) -> twig(x, y, a + (r.nextFloat() - .5f) * .3f, (16 + r.nextFloat() * 14) * (.45f + .75f * cold), 2) }
    return out
}

/** Ice and a little snow when it is cold, a glow and rising air when it is hot. It only moves while it is seen and the launcher may move. */
@Composable
fun ClimateAir(cold: Float, hot: Float, light: Boolean) {
    val step = (cold * 12).toInt()
    val crystals = remember(step) { if (cold > 0f) ice((step + 1) / 13f) else emptyList() }
    val moving = LocalPerf.current.moving && LocalHomeAnim.current > 0 && !still
    val time = remember { mutableFloatStateOf(3f) }
    WhileVisible(moving) { var last = android.os.SystemClock.uptimeMillis(); while (moving) { beat(if (resting) 120 else 50); val n = android.os.SystemClock.uptimeMillis(); time.floatValue += (n - last).coerceAtMost(200) / 1000f; last = n } }
    val white = if (light) Color(0xFF6FAED0) else Color(0xFFE9F9FF)
    // The ice stands still in a layer of its own; only the snow and the air are drawn again
    if (cold > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val u = size.width / 319f; val rime = 34f * u; val frost = Color(0xFFDFF6FF).copy(alpha = cold * .5f)
        listOf(Brush.verticalGradient(listOf(frost, Color.Transparent), 0f, rime), Brush.verticalGradient(listOf(Color.Transparent, frost), size.height - rime, size.height), Brush.horizontalGradient(listOf(frost, Color.Transparent), 0f, rime), Brush.horizontalGradient(listOf(Color.Transparent, frost), size.width - rime, size.width)).forEach { drawRect(it) }
        drawContext.canvas.save(); drawContext.canvas.scale(u, u)
        crystals.forEachIndexed { d, p -> drawPath(p, white.copy(alpha = .35f + cold * .5f), style = Stroke(.5f + d * .42f, cap = StrokeCap.Round)) }
        drawContext.canvas.restore()
    }
    if (hot > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawRect(Brush.verticalGradient(listOf(Color(0x00FF7A3C), Color(0xFFFF7A3C).copy(alpha = hot * .3f), Color(0xFFFF6A2E).copy(alpha = hot * .78f)), size.height * .25f, size.height)) }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val s = time.floatValue; val u = size.width / 319f
        if (cold > 0f) {
            repeat((4 + 10 * cold).toInt()) { i -> val fall = 7f + i * 13 % 6; val k = ((s + i * 17 % 9) / fall) % 1f
                drawCircle(white.copy(alpha = .75f * minOf(1f, (1f - k) * 6)), (1.5f + i % 3 * .5f) * u, Offset(((i * 37 + 11) % 96) / 100f * size.width + sin(s * .8f + i) * 5 * u + k * 12 * u, k * (size.height + 12 * u) - 6 * u)) }
        }
        if (hot > 0f) {
            repeat(5) { i -> val k = (s / 4.5f + i * .2f) % 1f; val a = sin(k * PI.toFloat()) * hot * .45f; val x = (24 + i * 60) * u; val y = size.height + 60 * u - k * 300 * u
                val p = Path(); for (j in 0..18) { val yy = y - j * 4.7f * u; val xx = x + sin(j * .55f + s * 1.6f + i) * (4 + 3 * k) * u; if (j == 0) p.moveTo(xx, yy) else p.lineTo(xx, yy) }
                drawPath(p, Color(0xFFFFD0A0).copy(alpha = a), style = Stroke(3 * u, cap = StrokeCap.Round)) }
        }
    }
}
