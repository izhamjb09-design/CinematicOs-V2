package com.cinematic.os

import android.bluetooth.BluetoothManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private enum class Module(val icon: String, val en: String, val ms: String) {
    QR("qr", "QR Connect", "Sambung QR"), NEARBY("nearby", "Nearby Devices", "Peranti Berdekatan"),
    FILES("files", "Wireless File Transfer", "Pindah Fail Tanpa Wayar"), BLUETOOTH("bluetooth", "Bluetooth Device Center", "Pusat Peranti Bluetooth"),
    CLIP("clipboard", "Cross-Device Clipboard", "Papan Klip Rentas Peranti"), THEATER("music", "Home Theater Audio Center", "Pusat Audio Home Theater"),
}

@Composable
fun HubCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
fun ConnectivityHub(start: String? = null, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Hub.store(context) }
    var page by rememberSaveable { mutableStateOf(start) }
    var poll by remember { mutableIntStateOf(0) }
    WhileVisible(Unit) { while (true) { delay(1000); poll++ } }
    // Closing the hub ends the local server and every pairing.
    val leave = { Hub.stop(); close() }
    BackHandler { if (page != null) page = null else leave() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = .96f)) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(20.dp)) {
            val module = Module.entries.find { it.name == page }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(module?.let { say(it.en, it.ms) } ?: say("Connectivity Hub", "Hab Sambungan"), style = MaterialTheme.typography.headlineSmall)
                Row {
                    if (module != null) TextButton({ page = null }) { Text(say("‹ Dashboard", "‹ Papan pemuka")) }
                    TextButton(leave) { Text(say("Close", "Tutup")) }
                }
            }
            Spacer(Modifier.height(12.dp))
            when (module) {
                null -> Dashboard(store, poll) { page = it.name }
                Module.QR -> QrScreen()
                Module.NEARBY -> NearbyScreen(store)
                Module.FILES -> FilesScreen(store, poll)
                Module.BLUETOOTH -> BluetoothScreen(store)
                Module.CLIP -> ClipScreen(store)
                Module.THEATER -> TheaterScreen(store)
            }
        }
    }
}

@Composable
private fun Dashboard(store: HubStore, poll: Int, open: (Module) -> Unit) {
    val context = LocalContext.current
    val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    val server = Hub.server
    poll; Hub.tick
    val wifi = Hub.lanAddress(context)
    val peers = server?.peers?.values?.filter { it.approved }.orEmpty()
    val bt = when {
        adapter == null -> say("Not available", "Tidak tersedia")
        adapter.isEnabled -> say("On", "Hidup")
        else -> say("Off", "Mati")
    }
    val theater = audioOutputs(context).firstOrNull { it.link != Link.SPEAKER }
    val paired = if (bluetoothAllowed(context)) bondedDevices(context).size.toString() else say("permission needed", "perlu kebenaran")
    LazyVerticalGrid(GridCells.Adaptive(300.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), flingBehavior = rememberGlide()) {
        items(Module.entries.toList()) { m ->
            HubCard(Modifier.clickable { open(m) }.heightIn(min = 120.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    LineIcon(m.icon, MaterialTheme.colorScheme.primary)
                    Text(say(m.en, m.ms), style = MaterialTheme.typography.titleMedium)
                }
                Text(when (m) {
                    Module.QR -> say("Active connections: ", "Sambungan aktif: ") + peers.size
                    Module.NEARBY -> "Wi-Fi: " + (wifi?.hostAddress ?: say("not connected", "tidak disambung"))
                    Module.FILES -> say("Transfers running: ", "Pemindahan berjalan: ") + (server?.transfers?.size ?: 0)
                    Module.BLUETOOTH -> "Bluetooth: $bt · " + say("paired: ", "dipasangkan: ") + paired
                    Module.CLIP -> say("Devices with clipboard on: ", "Peranti dengan papan klip hidup: ") + peers.count { it.clipboard }
                    Module.THEATER -> theater?.name ?: say("No external audio output", "Tiada output audio luaran")
                }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (m == Module.QR) FilledTonalButton({ Hub.start(context); open(m) }) { Text(say("Show pairing code", "Papar kod pasangan")) }
                if (m == Module.FILES) FilledTonalButton({ Hub.start(context); open(m) }) { Text(say("Send or receive", "Hantar atau terima")) }
                if (m == Module.BLUETOOTH) FilledTonalButton({ openSettings(context, android.provider.Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(say("Bluetooth settings", "Tetapan Bluetooth")) }
                if (m == Module.THEATER && store.get("theater").isNotEmpty()) Text("★ " + say("Saved: ", "Disimpan: ") + store.get("theaterName"))
            }
        }
    }
}
