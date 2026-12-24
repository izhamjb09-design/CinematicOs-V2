package com.cinematic.os

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.sin
import kotlin.random.Random

val savers = listOf("Aurora", "Space", "Rain", "Ocean", "Clock")

@Composable
fun Screensaver(minutes: Int, style: Int, chargeClock: Boolean, wall: String, lastTouch: () -> Long, wake: () -> Unit) {
    var idle by remember { mutableStateOf(false) }
    // Watched here rather than passed as a value, so touching the screen does not redraw the home screen
    LaunchedEffect(minutes) {
        snapshotFlow(lastTouch).collectLatest {
            idle = false
            if (minutes > 0) { delay(minutes * 60_000L); idle = true }
        }
    }
    val context = LocalContext.current
    var plugged by remember {
        mutableStateOf((context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0)
    }
    // Only plugging in shows the clock, not opening the launcher while it is already charging
    var watching by remember { mutableStateOf(false) }
    var byCharger by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) { plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.let { plugged = it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 }
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(plugged) {
        if (!watching) { watching = true; return@LaunchedEffect }
        if (plugged && chargeClock) { byCharger = true; idle = true }
        else if (!plugged && byCharger) { byCharger = false; idle = false }
    }
    if (!idle) return
    val view = LocalView.current
    DisposableEffect(plugged) {
        view.keepScreenOn = plugged
        onDispose { view.keepScreenOn = false }
    }
    val dismiss = { byCharger = false; idle = false; wake() }
    if (byCharger || savers.getOrNull(style) == "Clock") {
        AmbientClock(wall, dismiss)
        return
    }
    var time by remember { mutableFloatStateOf(0f) }
    // About 20 frames a second to save battery
    val perf = LocalPerf.current
    val step = if (perf.level == AnimLevel.LOW) 100L else 50L
    if (!perf.reducedMotion) WhileVisible(step) { while (true) { delay(step); time += step / 1000f } }
    val dots = remember { List(120) { Offset(Random.nextFloat(), Random.nextFloat()) } }
    Canvas(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = dismiss)) {
        val w = size.width; val h = size.height
        when (style) {
            0 -> repeat(3) { band ->
                for (i in 0..60) {
                    val y = h * (.25f + band * .12f) + sin(i * .15f + time + band) * h * .08f
                    drawLine(listOf(Color.Green, Color.Cyan, Color.Magenta)[band].copy(alpha = .2f),
                        Offset(i * w / 60, y), Offset(i * w / 60, y + h * .2f), w / 60)
                }
            }
            1 -> dots.forEachIndexed { i, d ->
                drawCircle(Color.White, 1f + i % 3, Offset((d.x * w + time * (4 + i % 3 * 6)) % w, d.y * h))
            }
            2 -> dots.forEach { d ->
                val y = (d.y * h + time * h * .6f) % h
                drawLine(Color(0x998AB4F8), Offset(d.x * w, y), Offset(d.x * w, y + 28f), 2f)
            }
            else -> repeat(5) { row ->
                for (i in 0..80) drawCircle(Color(0xFF2E9BC6), 5f,
                    Offset(i * w / 80, h * (.5f + row * .09f) + sin(i * .2f + time * 1.5f + row) * 20f))
            }
        }
    }
}

@Composable
private fun AmbientClock(wall: String, dismiss: () -> Unit) {
    var now by remember { mutableStateOf(java.util.Date()) }
    WhileVisible(Unit) { while (true) { now = java.util.Date(); delay(1000) } }
    val locale = java.util.Locale.getDefault()
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = dismiss)) {
        Wallpaper(wall)
        Column(Modifier.align(Alignment.BottomStart).padding(48.dp).background(Color(0x99000000)).padding(24.dp)) {
            Text(java.text.SimpleDateFormat("HH:mm", locale).format(now), color = Color.White, fontSize = 112.sp)
            Text(java.text.SimpleDateFormat("EEEE, d MMMM", locale).format(now), color = Color.White, fontSize = 28.sp)
            Text(tr("Tap to return"), color = Color.LightGray)
        }
    }
}
