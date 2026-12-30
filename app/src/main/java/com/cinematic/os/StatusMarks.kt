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
/** Clock, Wi-Fi, battery: the tablet's own bar is hidden. */
@Composable
fun StatusMarks(time: String, ink: Color, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    Say(time, 15, ink, weight = FontWeight.SemiBold); Signs(ink, 17.dp)
}
