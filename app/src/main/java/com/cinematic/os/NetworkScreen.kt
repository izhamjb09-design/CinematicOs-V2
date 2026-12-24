package com.cinematic.os

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Suppress("DEPRECATION")
fun networkRows(context: Context): List<Info> {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val caps = manager.activeNetwork?.let(manager::getNetworkCapabilities)
    val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
    val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val type = when {
        caps == null -> say("None", "Tiada")
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        onWifi -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> say("Mobile data", "Data mudah alih")
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
        else -> say("Other", "Lain-lain")
    }
    val internet = when {
        caps == null -> say("No network", "Tiada rangkaian")
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> say("Sign-in page required", "Perlu log masuk")
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> say("Verified by Android", "Disahkan oleh Android")
        else -> say("Connected, internet not verified", "Bersambung, internet belum disahkan")
    }
    val wifi = if (onWifi) runCatching { wifiManager.connectionInfo }.getOrNull() else null
    val rssi = wifi?.rssi?.takeIf { it > -127 && it < 0 }
    return listOf(
        Info(say("Network connection", "Sambungan rangkaian"), if (caps == null) say("Not connected", "Tidak bersambung") else say("Connected", "Bersambung")),
        Info("Internet", internet),
        Info(say("Network type", "Jenis rangkaian"), type),
        Info("Wi-Fi", if (onWifi) say("Connected", "Bersambung") else if (wifiManager.isWifiEnabled) say("On, not in use", "Hidup, tidak digunakan") else say("Off", "Mati")),
        Info(say("Signal strength", "Kekuatan isyarat"), rssi?.let { "$it dBm" } ?: notAvailable()),
        Info(say("Wi-Fi link speed", "Kelajuan pautan Wi-Fi"), wifi?.linkSpeed?.takeIf { it > 0 }?.let { "$it Mbps" } ?: notAvailable()),
        Info(say("Android's download estimate", "Anggaran muat turun Android"),
            caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }?.let { "${it / 1000} Mbps" } ?: notAvailable()),
        Info(say("Metered", "Berkuota"), if (caps == null) notAvailable() else yesNo(manager.isActiveNetworkMetered))
    )
}

@Composable
fun NetworkScreen(refresh: Int) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<Info>?>(null) }
    var samples by remember { mutableStateOf(listOf<Pair<Long, Long>>()) }
    var supported by remember { mutableStateOf(true) }
    WhileVisible(refresh to malay) {
        var rx = TrafficStats.getTotalRxBytes()
        var tx = TrafficStats.getTotalTxBytes()
        var at = SystemClock.elapsedRealtime()
        supported = rx >= 0 && tx >= 0
        while (true) {
            rows = runCatching { networkRows(context) }.getOrDefault(emptyList())
            delay(1000)
            val nextRx = TrafficStats.getTotalRxBytes()
            val nextTx = TrafficStats.getTotalTxBytes()
            val now = SystemClock.elapsedRealtime()
            val span = (now - at).coerceAtLeast(1)
            if (supported) samples = (samples + (maxOf(0L, nextRx - rx) * 1000 / span to maxOf(0L, nextTx - tx) * 1000 / span)).takeLast(60)
            rx = nextRx
            tx = nextTx
            at = now
        }
    }
    val current = rows
    if (current == null) { CircularProgressIndicator(); return }
    val down = MaterialTheme.colorScheme.primary
    val up = MaterialTheme.colorScheme.tertiary
    CardGrid {
        item {
            if (current.isEmpty()) Text(say("Network status could not be read.", "Status rangkaian gagal dibaca."))
            else InfoCard(say("Connection", "Sambungan"), current)
        }
        item {
            InfoCard(say("Traffic now", "Trafik sekarang"), listOf(
                Info(say("Download", "Muat turun"), if (supported) samples.lastOrNull()?.let { formatBytes(it.first) + "/s" } ?: "…" else notAvailable()),
                Info(say("Upload", "Muat naik"), if (supported) samples.lastOrNull()?.let { formatBytes(it.second) + "/s" } ?: "…" else notAvailable())))
        }
        wide {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    val peak = samples.maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1024L) ?: 1024L
                    Text("${say("Last 60 seconds, peak", "60 saat lepas, puncak")} ${formatBytes(peak)}/s")
                    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                        val step = size.width / 59
                        for (i in 1 until samples.size) {
                            fun point(j: Int, v: Long) = Offset((60 - samples.size + j) * step, size.height * (1 - v.toFloat() / peak))
                            drawLine(down, point(i - 1, samples[i - 1].first), point(i, samples[i].first), 4f)
                            drawLine(up, point(i - 1, samples[i - 1].second), point(i, samples[i].second), 4f)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("● ${say("Download", "Muat turun")}", color = down)
                        Text("● ${say("Upload", "Muat naik")}", color = up)
                    }
                    Text(say("This is the traffic passing through the tablet now, not a speed test.", "Ini trafik semasa tablet, bukan ujian kelajuan."),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
