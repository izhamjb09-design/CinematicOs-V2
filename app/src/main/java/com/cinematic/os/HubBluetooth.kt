package com.cinematic.os

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.UUID

private val PERMS = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

fun bluetoothAllowed(context: Context) =
    PERMS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

private fun adapterOf(context: Context): BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java).adapter

@SuppressLint("MissingPermission")
fun bondedDevices(context: Context): List<BluetoothDevice> =
    if (!bluetoothAllowed(context)) emptyList() else adapterOf(context)?.bondedDevices?.toList().orEmpty()

fun openSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun category(major: Int?) = when (major) {
    BluetoothClass.Device.Major.AUDIO_VIDEO -> say("Audio / video", "Audio / video")
    BluetoothClass.Device.Major.PHONE -> say("Phone", "Telefon")
    BluetoothClass.Device.Major.COMPUTER -> say("Computer", "Komputer")
    BluetoothClass.Device.Major.PERIPHERAL -> say("Keyboard, mouse or controller", "Papan kekunci, tetikus atau pengawal")
    BluetoothClass.Device.Major.WEARABLE -> say("Wearable", "Peranti boleh pakai")
    BluetoothClass.Device.Major.IMAGING -> say("Printer or camera", "Pencetak atau kamera")
    else -> say("Other", "Lain-lain")
}

/** Live Bluetooth state. Discovery runs only while asked for and stops when the screen closes. */
private class BtState {
    var tick by mutableIntStateOf(0)
    var scanning by mutableStateOf(false)
    val found = mutableStateMapOf<String, Pair<BluetoothDevice, Int?>>()
    var connected by mutableStateOf(emptySet<String>())
    val battery = mutableStateMapOf<String, String>()
}

@SuppressLint("MissingPermission")
@Composable
private fun rememberBt(allowed: Boolean): BtState {
    val context = LocalContext.current
    val state = remember { BtState() }
    DisposableEffect(allowed) {
        if (!allowed) return@DisposableEffect onDispose {}
        val adapter = adapterOf(context)
        val proxies = mutableMapOf<Int, BluetoothProfile>()
        fun refresh() { state.connected = proxies.values.flatMap { p -> p.connectedDevices.map { it.address } }.toSet(); state.tick++ }
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) { proxies[profile] = proxy; refresh() }
            override fun onServiceDisconnected(profile: Int) { proxies.remove(profile); refresh() }
        }
        listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).forEach { adapter?.getProfileProxy(context, listener, it) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                @Suppress("DEPRECATION")
                val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> if (device != null) {
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        state.found[device.address] = device to rssi.toInt().takeIf { rssi != Short.MIN_VALUE }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> state.scanning = false
                }
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            listOf(BluetoothDevice.ACTION_FOUND, BluetoothAdapter.ACTION_DISCOVERY_FINISHED, BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED, BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED).forEach { addAction(it) }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose {
            adapter?.cancelDiscovery()
            context.unregisterReceiver(receiver)
            proxies.forEach { (profile, proxy) -> adapter?.closeProfileProxy(profile, proxy) }
        }
    }
    return state
}

@SuppressLint("MissingPermission")
private fun scan(context: Context, state: BtState) {
    val adapter = adapterOf(context) ?: return
    state.found.clear()
    adapter.cancelDiscovery()
    state.scanning = adapter.startDiscovery()
}

/** Reads the standard BLE Battery Service. Most classic audio devices do not offer it. */
@SuppressLint("MissingPermission")
private fun readBattery(context: Context, device: BluetoothDevice, state: BtState) {
    val main = Handler(Looper.getMainLooper())
    val none = say("Battery not available", "Bateri tidak tersedia")
    state.battery[device.address] = "…"
    val callback = object : BluetoothGattCallback() {
        fun done(gatt: BluetoothGatt, text: String) { main.post { state.battery[device.address] = text }; gatt.close() }
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) gatt.discoverServices() else done(gatt, none)
        }
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val ch = gatt.getService(UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb"))
                ?.getCharacteristic(UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb"))
            if (ch == null || !gatt.readCharacteristic(ch)) done(gatt, none)
        }
        @Deprecated("Needed for Android 12 and older")
        override fun onCharacteristicRead(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION")
            val level = ch.value?.firstOrNull()?.toInt()
            done(gatt, if (status == BluetoothGatt.GATT_SUCCESS && level != null) say("Battery $level%", "Bateri $level%") else none)
        }
    }
    val gatt = device.connectGatt(context, false, callback)
    main.postDelayed({ if (state.battery[device.address] == "…") { state.battery[device.address] = none; gatt?.close() } }, 8000)
}

/** Shows the permission or adapter problem, if any. Returns true when Bluetooth can be used. */
@Composable
private fun btGate(allowed: Boolean, ask: () -> Unit): Boolean {
    val context = LocalContext.current
    val adapter = adapterOf(context)
    val problem = when {
        adapter == null -> say("This device has no Bluetooth.", "Peranti ini tiada Bluetooth.")
        !allowed -> say("Allow Nearby devices (Android 12+) or Location (Android 10 and 11) so Android can list Bluetooth devices.",
            "Benarkan Peranti berdekatan (Android 12+) atau Lokasi (Android 10 dan 11) supaya Android boleh menyenaraikan peranti Bluetooth.")
        !adapter.isEnabled -> say("Bluetooth is off.", "Bluetooth dimatikan.")
        else -> return true
    }
    HubCard {
        Text(problem)
        if (adapter != null && !allowed) Button(ask) { Text(say("Allow", "Benarkan")) }
        OutlinedButton({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(say("Open Bluetooth settings", "Buka tetapan Bluetooth")) }
    }
    return false
}

@Composable
private fun rememberPermission(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(bluetoothAllowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = bluetoothAllowed(context) }
    return allowed to { ask.launch(PERMS) }
}

private val SERVICES = listOf("_googlecast._tcp." to "Chromecast / Android TV", "_airplay._tcp." to "AirPlay", "_raop._tcp." to "AirPlay audio",
    "_spotify-connect._tcp." to "Spotify Connect", "_ipp._tcp." to "Printer", "_smb._tcp." to "File sharing", "_http._tcp." to "Web device")

@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyScreen(store: HubStore) {
    val context = LocalContext.current
    val (allowed, ask) = rememberPermission()
    val bt = rememberBt(allowed)
    val lan = remember { mutableStateMapOf<String, String>() }
    var round by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    // Network discovery, limited to 12 seconds per refresh.
    DisposableEffect(round) {
        val nsd = context.getSystemService(NsdManager::class.java)
        val main = Handler(Looper.getMainLooper())
        val running = mutableListOf<NsdManager.DiscoveryListener>()
        SERVICES.forEach { (type, label) ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(info: NsdServiceInfo) { main.post { lan[info.serviceName + "|" + type] = label } }
                override fun onServiceLost(info: NsdServiceInfo) { main.post { lan.remove(info.serviceName + "|" + type) } }
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener); running += listener }
        }
        val stop = Runnable { running.forEach { runCatching { nsd.stopServiceDiscovery(it) } }; running.clear() }
        main.postDelayed(stop, 12_000)
        onDispose { main.removeCallbacks(stop); stop.run() }
    }
    bt.tick
    val bonded = if (allowed) bondedDevices(context) else emptyList()
    val devices = (bonded.map { it.address to (it to bt.found[it.address]?.second) } +
        bt.found.filterKeys { a -> bonded.none { it.address == a } }.map { it.key to it.value }).map { it.second }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), flingBehavior = rememberGlide()) {
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("Search devices", "Cari peranti")) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(say("All", "Semua"), "Bluetooth", say("Network", "Rangkaian"), say("Paired", "Dipasangkan")).forEachIndexed { i, n ->
                    FilterChip(filter == i, { filter = i }, { Text(n) })
                }
            }
            Button({ round++; lan.clear(); if (allowed) scan(context, bt) }) { Text(if (bt.scanning) say("Searching…", "Mencari…") else say("Refresh", "Muat semula")) }
        }
        item { btGate(allowed, ask) }
        if (filter != 2) items(devices.filter { (d, _) -> (filter != 3 || d.bondState == BluetoothDevice.BOND_BONDED) && label(store, d).contains(query, true) }) { (d, rssi) ->
            HubCard {
                bt.tick
                Heading(label(store, d))
                Text(category(d.bluetoothClass?.majorDeviceClass) + " · Bluetooth · " +
                    (if (d.address in bt.connected) say("Connected", "Disambungkan") else if (d.bondState == BluetoothDevice.BOND_BONDED) say("Paired", "Dipasangkan") else say("Not paired", "Belum dipasangkan")) +
                    (rssi?.let { " · $it dBm" } ?: ""))
                if (d.bondState == BluetoothDevice.BOND_NONE) Button({ d.createBond() }) { Text(say("Pair", "Pasangkan")) }
            }
        }
        if (filter == 0 || filter == 2) items(lan.entries.filter { it.key.contains(query, true) }.map { it.key to it.value }) { (key, kind) ->
            HubCard { Heading(key.substringBefore('|')); Text("$kind · " + say("Local network", "Rangkaian tempatan") + " · " + say("signal not available", "isyarat tidak tersedia")) }
        }
        item {
            if (devices.isEmpty() && lan.isEmpty()) Text(say("No devices found yet. Press Refresh. Only devices that announce themselves can appear.",
                "Belum ada peranti ditemui. Tekan Muat semula. Hanya peranti yang mengumumkan diri boleh muncul."))
        }
    }
}

@SuppressLint("MissingPermission")
private fun label(store: HubStore, d: BluetoothDevice) = store.get("name:" + d.address).ifEmpty { d.name ?: d.address }

@SuppressLint("MissingPermission")
@Composable
fun BluetoothScreen(store: HubStore) {
    val context = LocalContext.current
    val (allowed, ask) = rememberPermission()
    val bt = rememberBt(allowed)
    var renaming by remember { mutableStateOf<BluetoothDevice?>(null) }
    var text by remember { mutableStateOf("") }
    bt.tick
    val adapter = adapterOf(context)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), flingBehavior = rememberGlide()) {
        item { HubCard { Heading("Bluetooth: " + if (adapter?.isEnabled == true) say("ON", "HIDUP") else say("OFF", "MATI"))
            Text(say("Android does not let apps switch Bluetooth, or connect and disconnect audio devices. Those actions open Android settings.",
                "Android tidak membenarkan aplikasi menghidupkan Bluetooth, atau menyambung dan memutuskan peranti audio. Tindakan itu membuka tetapan Android."))
            OutlinedButton({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(say("Bluetooth settings", "Tetapan Bluetooth")) } } }
        item {
            if (btGate(allowed, ask)) Button({ scan(context, bt) }) { Text(if (bt.scanning) say("Searching…", "Mencari…") else say("Discover devices", "Cari peranti")) }
        }
        val bonded = bondedDevices(context).sortedBy { it.address !in bt.connected }
        val saved = store.list("saved")
        items(bonded, key = { it.address }) { d ->
            HubCard {
                bt.tick
                Heading(label(store, d))
                Text(category(d.bluetoothClass?.majorDeviceClass) + " · " + if (d.address in bt.connected) say("Connected", "Disambungkan") else say("Paired, not connected", "Dipasangkan, tidak disambung"))
                bt.battery[d.address]?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(if (d.address in bt.connected) say("Disconnect", "Putuskan") else say("Connect", "Sambung")) }
                    TextButton({ renaming = d; text = label(store, d) }) { Text(say("Rename", "Namakan")) }
                    TextButton({ if (d.address in saved) store.remove("saved", d.address) else store.add("saved", d.address) }) {
                        Text(if (d.address in saved) say("Remove shortcut", "Buang pintasan") else say("Add shortcut", "Tambah pintasan")) }
                    TextButton({ readBattery(context, d, bt) }) { Text(say("Battery", "Bateri")) }
                }
            }
        }
        items(bt.found.values.filter { it.first.bondState != BluetoothDevice.BOND_BONDED }.toList()) { (d, _) ->
            HubCard { Heading(label(store, d)); Text(category(d.bluetoothClass?.majorDeviceClass)); Button({ d.createBond() }) { Text(say("Pair", "Pasangkan")) } }
        }
        item {
            if (saved.isNotEmpty()) HubCard {
                Heading(say("Quick reconnect", "Sambung semula pantas"))
                saved.forEach { address ->
                    val d = bonded.find { it.address == address }
                    Row {
                        TextButton({ openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }) { Text(d?.let { label(store, it) } ?: address) }
                        TextButton({ store.remove("saved", address); store.put("name:$address", "") }) { Text(say("Delete entry", "Padam rekod")) }
                    }
                }
                Text(say("To unpair a device, use Android Bluetooth settings.", "Untuk nyahpasang peranti, guna tetapan Bluetooth Android."), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    renaming?.let { d ->
        AlertDialog({ renaming = null }, title = { Text(say("Name in CinematicOS", "Nama dalam CinematicOS")) },
            text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton({ store.put("name:" + d.address, text.trim()); renaming = null }) { Text(say("Save", "Simpan")) } },
            dismissButton = { TextButton({ renaming = null }) { Text(say("Cancel", "Batal")) } })
    }
}
