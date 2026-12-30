package com.cinematic.os

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** How much the tablet leans to a side, read only while a liquid is in sight. */
@Composable
private fun rememberLean(on: Boolean): MutableFloatState { val c = LocalContext.current; val lean = remember { mutableFloatStateOf(0f) }
    WhileVisible(on) { if (!on) return@WhileVisible; val m = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager; val g = m.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@WhileVisible
        val ear = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            override fun onSensorChanged(e: SensorEvent) { @Suppress("DEPRECATION") val turn = c.getSystemService(android.view.WindowManager::class.java).defaultDisplay.rotation; val x = when (turn) { Surface.ROTATION_90 -> -e.values[1]; Surface.ROTATION_180 -> -e.values[0]; Surface.ROTATION_270 -> e.values[1]; else -> e.values[0] }
                val n = (x / 9.81f * .8f).coerceIn(-.5f, .5f); if (kotlin.math.abs(n - lean.floatValue) > .008f) lean.floatValue = n } }
        m.registerListener(ear, g, SensorManager.SENSOR_DELAY_UI); try { kotlinx.coroutines.awaitCancellation() } finally { m.unregisterListener(ear) } }
    return lean }

/** A heavy liquid that fills [part] of its place. It swings with the tablet and settles slowly. At rest it is drawn about fifteen times in a second, and not at all when the launcher rests. */
@Composable
fun Liquid(part: Float, a: Color, modifier: Modifier, rises: Boolean = false) { val move = LocalPerf.current.moving && !LocalPerf.current.reducedMotion && alive(); val weight = LocalMods.current.heavy; val lean = rememberLean(move); val s = remember { Slosh() }; var turn by remember { mutableIntStateOf(0) }; val time = remember { floatArrayOf(0f) }; val dot = CinematicThemeEngine.now == Skin.NOTHING
    val level by androidx.compose.animation.core.animateFloatAsState(part.coerceIn(0f, 1f), androidx.compose.animation.core.tween(900), label = "level")
    WhileVisible(move to weight) { var last = 0L; s.push(.7f); while (move) { if (s.calm(lean.floatValue) || scrolling) delay(60); withFrameMillis { n -> val dt = if (last == 0L) .016f else ((n - last) / 1000f).coerceAtMost(.07f); last = n; time[0] += dt; var left = dt; while (left > 0f) { s.step(minOf(left, .016f), lean.floatValue, weight); left -= .016f }; turn++ } } }
    val lit = remember(a) { lerp(a, Color.White, .36f) }; val deep = remember(a) { lerp(a, Color(0xFF141C4A), .42f) }; val front = remember { Path() }; val back = remember { Path() }; val rim = remember { Path() }
    Canvas(modifier) { turn; val w = size.width; val h = size.height; val lv = h * (1f - level); val t = time[0]; val idle = if (move) listOf(.030f, .016f, .008f)[weight] else 0f
        fun top(x: Float, late: Boolean) = lv + w * ((if (late) s.late else s.slope) * (x - .5f) * .9f + s.wave * (if (late) .6f else 1f) * cos(2 * PI.toFloat() * x) + idle * sin(x * 4.2f + t * .55f + if (late) 2f else 0f))
        if (dot) { val n = 19; val q = w / n; for (i in 0 until n) { val e = top((i + .5f) / n, false); var y = h - q / 2; while (y > 0f) { val on = y > e; drawCircle(if (!on) Color(0xFF2C2C2C) else if (y - e < q * 1.2f) (CinematicThemeEngine.own ?: Color.White) else Color(0xFF6F6F6F), q * if (on) .3f else .16f, Offset((i + .5f) * q, y)); y -= q } }; return@Canvas }
        fun body(p: Path, late: Boolean) { p.rewind(); p.moveTo(0f, h); for (i in 0..32) p.lineTo(w * i / 32, top(i / 32f, late)); p.lineTo(w, h); p.close() }
        body(back, true); drawPath(back, lit, .42f); body(front, false); drawPath(front, Brush.verticalGradient(0f to lit, .22f to a, 1f to deep, startY = lv, endY = h), .9f)
        rim.rewind(); for (i in 0..32) { val y = top(i / 32f, false) + w * .006f; if (i == 0) rim.moveTo(0f, y) else rim.lineTo(w * i / 32, y) }; drawPath(rim, Color.White, .75f, Stroke(w * .009f))
        if (rises && move) for (i in 0..3) { val z = (t * .035f + i * .27f) % 1f; drawCircle(Color.White, w * (.009f + .003f * i), Offset(w * (.18f + i * .21f + .02f * sin(t * .5f + i)), h - (h - lv) * z), .3f * sin(z * PI.toFloat())) } }
}
