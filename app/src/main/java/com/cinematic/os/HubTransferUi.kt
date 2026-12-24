package com.cinematic.os

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay

private fun qrImage(text: String, size: Int = 600): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val px = IntArray(size * size) { if (m.get(it % size, it / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
private fun Screen(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

/** Pairing requests and connected devices, shared by the QR, file and clipboard screens. */
@Composable
private fun Peers(store: HubStore) {
    val server = Hub.server ?: return
    Hub.tick
    server.peers.values.forEach { p ->
        HubCard {
            Hub.tick // Peer fields are plain values; this redraws the card when they change.
            Heading(p.name + " · " + p.ip)
            if (!p.approved) {
                Text(say("Wants to pair. Allow only if this is your device.", "Mahu dipasangkan. Benarkan hanya jika ini peranti anda."))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ server.approve(p.id); store.add("devices", p.name) }) { Text(say("Allow", "Benarkan")) }
                    OutlinedButton({ server.revoke(p.id) }) { Text(say("Reject", "Tolak")) }
                }
            } else {
                val online = System.currentTimeMillis() - p.lastSeen < 6000
                Text(if (online) say("Connected", "Disambungkan") else say("Not responding", "Tiada respons"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(say("Clipboard sync", "Segerak papan klip"), Modifier.padding(top = 12.dp))
                    Switch(p.clipboard, { p.clipboard = it; Hub.tick++ })
                    TextButton({ server.revoke(p.id) }) { Text(say("Disconnect and revoke", "Putus dan batalkan")) }
                }
            }
        }
    }
}

@Composable
private fun ServerCard() {
    val context = LocalContext.current
    HubCard {
        if (Hub.server == null) {
            Text(say("The local server is off.", "Pelayan tempatan dimatikan."))
            Button({ Hub.start(context) }) { Text(say("Start secure server", "Mulakan pelayan selamat")) }
        } else {
            Text(say("Server on: ", "Pelayan hidup: ") + Hub.address)
            TextButton({ Hub.stop() }) { Text(say("Stop server and disconnect all", "Hentikan pelayan dan putuskan semua")) }
        }
        if (Hub.message.isNotEmpty()) Text(Hub.message, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun QrScreen() {
    val context = LocalContext.current
    val store = remember { Hub.store(context) }
    var code by remember { mutableStateOf("") }
    var left by remember { mutableLongStateOf(0) }
    var scanned by remember { mutableStateOf<String?>(null) }
    var scanError by remember { mutableStateOf("") }
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents ?: return@rememberLauncherForActivityResult
        if (pairingHost(text) != null) { scanned = text; scanError = "" }
        else scanError = say("Not a local CinematicOS pairing code.", "Bukan kod pasangan CinematicOS tempatan.")
    }
    LaunchedEffect(Unit) {
        while (true) {
            left = ((Hub.server?.tokenExpires ?: 0) - System.currentTimeMillis()).coerceAtLeast(0) / 1000
            if (left == 0L) code = ""
            delay(500)
        }
    }
    Screen {
        ServerCard()
        val server = Hub.server
        if (server != null) HubCard {
            Heading(say("Pair a phone or computer", "Pasangkan telefon atau komputer"))
            Button({ code = Hub.address + "/#" + server.newToken() }) { Text(say("New QR code", "Kod QR baharu")) }
            if (code.isNotEmpty()) {
                val image = remember(code) { qrImage(code).asImageBitmap() }
                Image(image, say("Pairing QR code", "Kod QR pasangan"), Modifier.size(260.dp).background(Color.White).padding(8.dp))
                Text(say("Single use. Expires in $left s.", "Sekali guna. Tamat dalam $left s."))
                Text(say("Scan with the other device on the same Wi-Fi. Its browser will warn about the tablet's own certificate. Continue only if the SHA-256 fingerprint matches:",
                    "Imbas dengan peranti lain pada Wi-Fi yang sama. Pelayarnya akan memberi amaran tentang sijil tablet sendiri. Teruskan hanya jika cap jari SHA-256 sama:"))
                SelectionContainer { Text(Hub.fingerprint, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Peers(store)
        HubCard {
            Heading(say("Scan a code with this tablet", "Imbas kod dengan tablet ini"))
            Button({ scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false)
                .setPrompt(say("Scan a CinematicOS pairing code", "Imbas kod pasangan CinematicOS"))) }) { Text(say("Open camera", "Buka kamera")) }
            if (scanError.isNotEmpty()) Text(scanError, color = MaterialTheme.colorScheme.error)
        }
        HubCard {
            Heading(say("Previously paired", "Pernah dipasangkan"))
            val old = store.list("devices")
            if (old.isEmpty()) Text(say("None yet", "Belum ada"))
            old.forEach { name -> Row { Text(name, Modifier.weight(1f).padding(top = 12.dp)); TextButton({ store.remove("devices", name) }) { Text(say("Remove", "Buang")) } } }
            Text(say("Pairings end when the server stops. A new QR code is needed next time.", "Pasangan tamat apabila pelayan berhenti. Kod QR baharu diperlukan kali depan."), style = MaterialTheme.typography.bodySmall)
        }
    }
    scanned?.let { link ->
        AlertDialog({ scanned = null }, title = { Text(say("Connect to this device?", "Sambung ke peranti ini?")) },
            text = { Text("${pairingHost(link)}\n" + say("It opens in your browser. Continue only if you made this code.", "Ia dibuka dalam pelayar. Teruskan hanya jika anda yang menghasilkan kod ini.")) },
            confirmButton = { TextButton({ scanned = null; runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }.onFailure { scanError = say("No browser found", "Tiada pelayar") } }) { Text(say("Connect", "Sambung")) } },
            dismissButton = { TextButton({ scanned = null }) { Text(say("Cancel", "Batal")) } })
    }
}

@Composable
fun FilesScreen(store: HubStore, poll: Int) {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { Hub.share(context, it) }
    Screen {
        ServerCard()
        Peers(store)
        val server = Hub.server
        if (server != null) {
            HubCard {
                Hub.tick
                Heading(say("Send from tablet", "Hantar dari tablet"))
                Button({ pick.launch(arrayOf("image/*", "video/*", "application/*", "text/*")) }) { Text(say("Choose files", "Pilih fail")) }
                Hub.tick
                server.shared.forEach { f ->
                    Row { Text("${f.name} · ${sizeText(f.size)}", Modifier.weight(1f).padding(top = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton({ server.shared = server.shared - f; Hub.tick++ }) { Text(say("Stop sharing", "Henti kongsi")) } }
                }
                if (server.peers.isEmpty()) Text(say("Pair a device on the QR Connect screen to see these files.", "Pasangkan peranti di skrin Sambung QR untuk melihat fail ini."))
            }
            poll
            server.transfers.values.forEach { t ->
                HubCard {
                    poll; Hub.tick
                    Heading((if (t.incoming) "↓ " else "↑ ") + t.name)
                    LinearProgressIndicator({ (t.done.toFloat() / t.total.coerceAtLeast(1)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                    val speed = if (t.paused) null else rate(t.done - t.startBytes, t.total - t.startBytes, t.lastAt - t.startAt)
                    Text("${sizeText(t.done)} / ${sizeText(t.total)}" + (speed?.let { " · ${sizeText(it.first)}/s · ${it.second}s" } ?: "") + " · ${t.device}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ t.paused = !t.paused; Hub.tick++ }) { Text(if (t.paused) say("Resume", "Sambung") else say("Pause", "Jeda")) }
                        TextButton({ t.cancelled = true; Hub.tick++ }) { Text(say("Cancel", "Batal")) }
                    }
                }
            }
        }
        HubCard {
            Heading(say("History", "Sejarah"))
            val history = store.list("history")
            if (history.isEmpty()) Text(say("No transfers yet", "Belum ada pemindahan")) else {
                history.forEach { Text(it) }
                TextButton({ store.clear("history") }) { Text(say("Clear history", "Kosongkan sejarah")) }
            }
            Text(say("Received files are saved in Download/CinematicOS.", "Fail diterima disimpan dalam Download/CinematicOS."), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ClipScreen(store: HubStore) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    Screen {
        ServerCard()
        Peers(store)
        HubCard {
            Heading(say("Send clipboard", "Hantar papan klip"))
            Text(say("The clipboard is read only when you press this button. Turn Clipboard sync on for each device first.",
                "Papan klip dibaca hanya apabila anda tekan butang ini. Hidupkan Segerak papan klip bagi setiap peranti dahulu."))
            Button({
                val text = Hub.clipboardText(context)
                val server = Hub.server
                val n = if (text.isEmpty() || server == null) 0 else server.peers.keys.count { server.sendClip(it, text) }
                status = if (text.isEmpty()) say("Clipboard is empty", "Papan klip kosong") else say("Sent to $n device(s)", "Dihantar ke $n peranti")
            }) { Text(say("Send now", "Hantar sekarang")) }
            if (status.isNotEmpty()) Text(status)
        }
        HubCard {
            Heading(say("Received", "Diterima"))
            val clips = store.list("clips")
            if (clips.isEmpty()) Text(say("Nothing received", "Belum ada diterima"))
            clips.forEach { entry ->
                val (from, text) = entry.substringBefore('\n') to entry.substringAfter('\n')
                Text(from, style = MaterialTheme.typography.labelSmall)
                Text(text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Row { TextButton({ Hub.copy(context, text); status = say("Copied", "Disalin") }) { Text(say("Copy", "Salin")) }
                    TextButton({ store.remove("clips", entry) }) { Text(say("Delete", "Padam")) } }
            }
            if (clips.isNotEmpty()) TextButton({ store.clear("clips") }) { Text(say("Clear history", "Kosongkan sejarah")) }
            Text(say("History stays on this tablet, is not encrypted on disk and is left out of backups.", "Sejarah kekal pada tablet ini, tidak disulitkan dalam storan dan tidak dimasukkan dalam sandaran."), style = MaterialTheme.typography.bodySmall)
        }
    }
}
