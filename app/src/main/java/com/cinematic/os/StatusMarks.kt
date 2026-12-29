package com.cinematic.os

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Bars of the Wi-Fi the tablet is on, 1 to 3; 0 without Wi-Fi. Android reports every change, so nothing is asked again and again. */
@Composable
fun rememberWifi(): Int {
    val c = LocalContext.current; var bars by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val m = c.applicationContext.getSystemService(ConnectivityManager::class.java); val main = android.os.Handler(android.os.Looper.getMainLooper())
        val call = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, k: NetworkCapabilities) { val v = strength(c, k); main.post { bars = v } }
            override fun onLost(n: Network) { main.post { bars = 0 } }
        }
        val ok = runCatching { m.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), call) }.isSuccess
        onDispose { if (ok) runCatching { m.unregisterNetworkCallback(call) } }
    }
    return bars
}
private fun strength(c: Context, k: NetworkCapabilities): Int {
    @Suppress("DEPRECATION") val dbm = k.signalStrength.takeIf { it in -126..-1 } ?: runCatching { c.applicationContext.getSystemService(WifiManager::class.java).connectionInfo.rssi }.getOrNull()?.takeIf { it in -126..-1 } ?: return 3
    return if (dbm >= -65) 3 else if (dbm >= -76) 2 else 1
}
@Composable
fun WifiMark(bars: Int, ink: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(22.dp, 16.dp).semantics { contentDescription = when (bars) { 0 -> say("No Wi-Fi", "Tiada Wi-Fi"); 1 -> say("Wi-Fi, weak", "Wi-Fi, lemah"); 2 -> say("Wi-Fi, fair", "Wi-Fi, sederhana"); else -> say("Wi-Fi, strong", "Wi-Fi, kuat") } }) {
    scale(size.width / 27f, Offset.Zero) {
        fun ink(n: Int) = ink.copy(alpha = ink.alpha * if (bars >= n) 1f else .3f)
        val line = Stroke(3.7f)
        drawPath(Path().apply { moveTo(13.5f, 19.4f); lineTo(9.7f, 15.5f); quadraticBezierTo(13.5f, 12.1f, 17.3f, 15.5f); close() }, ink(1))
        drawArc(ink(2), 225f, 90f, false, Offset(3.8f, 9.6f), Size(19.4f, 19.4f), style = line); drawArc(ink(3), 225f, 90f, false, Offset(-2.6f, 3.2f), Size(32.2f, 32.2f), style = line)
        if (bars == 0) drawLine(ink, Offset(4f, 1.5f), Offset(23f, 19f), 2.4f, StrokeCap.Round)
    }
}
/** The charge as a filled pill with the number in it; green while charging, red when it is low. */
@Composable
fun BatteryPill(percent: Int, charging: Boolean, ink: Color, modifier: Modifier = Modifier) = Box(modifier.size(38.dp, 17.dp).semantics(mergeDescendants = true) { contentDescription = say("Battery $percent%", "Bateri $percent%") + if (charging) say(", charging", ", mengecas") else "" }) {
    val full = if (charging) (if (CinematicThemeEngine.now == Skin.NOTHING) ink else CinematicThemeEngine.good) else if (percent <= 20) Color(0xFFFF3B30) else ink
    Canvas(Modifier.fillMaxSize()) {
        val w = 34.dp.toPx(); val body = Path().apply { addRoundRect(RoundRect(0f, 0f, w, size.height, CornerRadius(5.5.dp.toPx()))) }
        drawPath(body, ink.copy(alpha = .4f)); clipPath(body) { drawRect(full, size = Size(w * percent.coerceIn(0, 100) / 100f, size.height)) }
        drawRoundRect(ink.copy(alpha = .45f), Offset(w + 1.3.dp.toPx(), size.height / 2 - 3.dp.toPx()), Size(2.2.dp.toPx(), 6.dp.toPx()), CornerRadius(1.1.dp.toPx()))
    }
    Row(Modifier.width(34.dp).fillMaxHeight(), Arrangement.Center, Alignment.CenterVertically) {
        // Dark on a light pill and light on a dark one; on green and red always white
        val on = if (full == ink) (if (ink.luminance() > .5f) Color(0xFF101319) else Color.White) else Color.White
        Say("$percent", 12, on, weight = FontWeight.Bold)
        if (charging) Canvas(Modifier.padding(start = 1.dp).size(6.dp, 9.dp)) { drawPath(Path().apply { val k = size.width / 7f; moveTo(4.2f * k, 0f); lineTo(.3f * k, 5.7f * k); lineTo(2.8f * k, 5.7f * k); lineTo(2.3f * k, 10f * k); lineTo(6.7f * k, 4f * k); lineTo(4f * k, 4f * k); close() }, on) }
    }
}
/** Clock, Wi-Fi, battery: the tablet's own bar is hidden. */
@Composable
fun StatusMarks(time: String, ink: Color, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    val s = CinematicPerformanceEngine.signs
    Say(time, 15, ink, weight = FontWeight.SemiBold); WifiMark(rememberWifi(), ink); if (s.battery in 0..100) BatteryPill(s.battery, s.charging, ink)
}
