package com.cinematic.os

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.exp

/**
 * How far the tablet is tilted away from the way it is usually held, from -1 to 1 in each direction. Only the pictures behind the pages follow it. The sensor
 * runs only while the launcher is in front, and what is drawn changes only while the tablet really moves. It stands
 * still while a page scrolls: every pane of glass would have to be drawn again for it.
 */
object Tilt {
    var x by mutableFloatStateOf(0f); internal set
    var y by mutableFloatStateOf(0f); internal set
    /** 0 off, 1 soft, 1.9 strong */
    var reach by mutableFloatStateOf(0f); internal set
    /** Shift as a part of the width and of the height of the screen. */
    val dx get() = -x * reach * .0118f
    val dy get() = -y * reach * .0137f
    /** The picture is a little larger while this is on, so that no edge ever shows. */
    val room get() = if (reach > 0f) 1.05f else 1f
}
/** The picture behind a page, moved as one finished layer. */
fun Modifier.tilted(more: Float = 1f) = graphicsLayer { val k = Tilt.room; scaleX = k; scaleY = k; translationX = size.width * (Tilt.dx * more).coerceIn(-.024f, .024f); translationY = size.height * (Tilt.dy * more).coerceIn(-.024f, .024f) }

@Composable
fun TiltKeeper() { val c = LocalContext.current; val look = LocalLook.current; val perf = LocalPerf.current; val on = look.tilt > 0 && !look.classic && perf.moving && !still && !perf.reducedMotion
    LaunchedEffect(on, look.tilt) { Tilt.reach = if (!on) 0f else if (look.tilt == 2) 1.9f else 1f; if (!on) { Tilt.x = 0f; Tilt.y = 0f } }
    WhileVisible(on) {
        if (!on) return@WhileVisible
        val sensors = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager; val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@WhileVisible
        val aim = TiltAim(); val wanted = mutableStateOf(0f to 0f)
        val ear = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            override fun onSensorChanged(e: SensorEvent) { @Suppress("DEPRECATION") val turn = (c as? android.app.Activity)?.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                val (gx, gy) = when (turn) { Surface.ROTATION_90 -> -e.values[1] to e.values[0]; Surface.ROTATION_180 -> -e.values[0] to -e.values[1]; Surface.ROTATION_270 -> e.values[1] to -e.values[0]; else -> e.values[0] to e.values[1] }
                aim.feel(gx, gy, e.values[2])?.let { wanted.value = it } }
        }
        sensors.registerListener(ear, gravity, SensorManager.SENSOR_DELAY_UI)
        try { snapshotFlow { if (scrolling) null else wanted.value }.collect { if (it == null) return@collect; var last = 0L
            while (!scrolling) { val (tx, ty) = wanted.value; if (abs(tx - Tilt.x) + abs(ty - Tilt.y) < .004f) break
                withFrameMillis { now -> val dt = if (last == 0L) 16f else (now - last).coerceAtMost(50).toFloat(); last = now; val k = 1f - exp(-dt / 140f); Tilt.x += (tx - Tilt.x) * k; Tilt.y += (ty - Tilt.y) * k } } } }
        finally { sensors.unregisterListener(ear) }
    } }
