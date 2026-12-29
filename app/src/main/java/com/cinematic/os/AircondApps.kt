package com.cinematic.os

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val DOORS = listOf(Door.SWITCHBOT, Door.TUYA, Door.HOME)
private val DOOR_APPS = mapOf(Door.SWITCHBOT to setOf("com.theswitchbot.switchbot"), Door.TUYA to setOf("com.tuya.smartlife", "com.tuya.smart"), Door.HOME to setOf("io.homeassistant.companion.android", "io.homeassistant.companion.android.minimal"))
private val DOOR_COLOUR = mapOf(Door.SWITCHBOT to Color(0xFFC8343C), Door.TUYA to Color(0xFFE2682A), Door.HOME to Color(0xFF1D9FD8), Door.NONE to Color(0xFF5A6072))
/** Smart home apps come first in the list of the others. */
private val HOMELY = Regex("broadlink|smarthome|smart.?home|xiaomi\\.smart|chromecast\\.app|google.?home|coway|iocare|aqara|sensibo|ailink|remote|aircon|midea|daikin|smartthings|ezviz|tapo|kasa", RegexOption.IGNORE_CASE)

/** Which app controls the aircond. It can be changed at any time; the keys of the others stay. */
@Composable
fun AircondPicker(apps: List<App>, open: (App) -> Unit, more: () -> Unit) = Dialog({ ClimateLink.picking = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    KeepFullScreen()
    val k = ClimateLink.config; fun close() { ClimateLink.picking = false }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { close() }.padding(14.dp), Alignment.CenterEnd) {
        val wide = maxWidth > maxHeight
        Surface(Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).then(if (wide) Modifier.width(420.dp).fillMaxHeight() else Modifier.fillMaxWidth().heightIn(max = maxHeight * .62f)).clickable(remember { MutableInteractionSource() }, null) {},
            RoundedCornerShape(32.dp), MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(say("Aircond app", "App aircond"), Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleLarge); IconButton({ close() }, Modifier.semantics { contentDescription = say("Close", "Tutup") }) { LineIcon("close") } }
                val others = remember(apps) { val own = DOOR_APPS.values.flatten(); apps.filter { it.pkg !in own }.sortedWith(compareByDescending<App> { it.pkg == k.pkg }.thenByDescending { HOMELY.containsMatchIn(it.pkg) || HOMELY.containsMatchIn(it.name) }.thenBy { it.name.lowercase() }) }
                @Composable fun head(t: String) = Text(t, Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                LazyColumn(Modifier.weight(1f, wide), flingBehavior = rememberGlide()) {
                    item { head(say("Controls without opening the app", "Kawal tanpa membuka app")) }
                    items(DOORS) { d -> Choice(d.label, if (ClimateLink.has(d)) say("Key saved, ready to use", "Kunci disimpan, sedia diguna") else say("Needs a key once", "Perlu kunci sekali"), k.door == d, apps.find { it.pkg in DOOR_APPS.getValue(d) }, DOOR_COLOUR.getValue(d)) { ClimateLink.choose(d) } }
                    item { Choice(say("None", "Tiada"), say("Demo, nothing is sent", "Demo, tiada isyarat dihantar"), k.door == Door.NONE, null, DOOR_COLOUR.getValue(Door.NONE)) { ClimateLink.choose(Door.NONE) } }
                    item { head(say("Other apps on this tablet", "App lain dalam tablet ini")) }
                    items(others, { it.pkg }) { a -> Choice(a.name, say("Opens the app", "Buka app itu"), k.door == Door.APP && k.pkg == a.pkg, a, Color.Gray) { ClimateLink.choose(Door.APP, a.pkg, a.name) } }
                }
                Spacer(Modifier.height(12.dp))
                val chosen = if (k.door == Door.APP) apps.find { it.pkg == k.pkg } else null
                Button({ close(); if (chosen != null) open(chosen) else if (k.door.direct) more() }, Modifier.fillMaxWidth().height(50.dp)) { Text(if (chosen != null) say("Open ${chosen.name}", "Buka ${chosen.name}") else if (k.door.direct) say("Connection settings", "Tetapan sambungan") else say("Done", "Selesai"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
@Composable
private fun Choice(name: String, note: String, on: Boolean, app: App?, colour: Color, pick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = .26f) else Color.Transparent).clickable(onClick = pick).semantics { selected = on; role = Role.RadioButton }.heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    if (app != null) Box(Modifier.width(56.dp), Alignment.Center) { AppIcon(app, null, 40.dp) } else Box(Modifier.width(56.dp), Alignment.Center) { Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colour), Alignment.Center) { if (colour == DOOR_COLOUR[Door.NONE]) ModIcon("ban", 22.dp, Color.White) else Text(name.take(1), color = Color.White, style = MaterialTheme.typography.titleMedium) } }
    Column(Modifier.weight(1f)) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge); Text(note, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium) }
    Box(Modifier.size(24.dp).border(if (on) 7.dp else 2.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = .6f), CircleShape))
}

private fun help(d: Door) = when (d) {
    Door.SWITCHBOT -> say("In the SwitchBot app: Profile, Preferences, Developer Options, Get Token. If Developer Options is missing, press App Version ten times. The Coway remote must already be in your SwitchBot hub.", "Dalam app SwitchBot: Profile, Preferences, Developer Options, Get Token. Kalau Developer Options tiada, tekan App Version sepuluh kali. Remote Coway mesti sudah ada dalam hub SwitchBot awak.")
    Door.TUYA -> say("1. At platform.tuya.com make a Cloud project with IoT Core and link your Smart Life account: Devices, Link App Account, then scan the code with Smart Life.\n2. Start your own backend from the guide in the project (backend/README.md). The Tuya keys go there, never here.\n3. Enter the address of that backend and the App key you made up. Your Smart Life password is never asked for.", "1. Di platform.tuya.com, buat projek Cloud dengan IoT Core dan pautkan akaun Smart Life: Devices, Link App Account, kemudian imbas kod dengan app Smart Life.\n2. Hidupkan backend awak sendiri ikut panduan dalam projek (backend/README.md). Kunci Tuya masuk di situ, bukan di sini.\n3. Masukkan alamat backend itu dan App key yang awak reka. Kata laluan Smart Life tidak pernah diminta.")
    else -> say("In Home Assistant: your profile, Security, Long-lived access tokens. An address such as 192.168.1.10 works at home; from outside it must start with https.", "Dalam Home Assistant: profil awak, Security, Long-lived access tokens. Alamat seperti 192.168.1.10 boleh diguna di rumah; dari luar ia mesti bermula dengan https.")
}
@Composable
private fun KeyDialog(d: Door, close: () -> Unit) {
    var typed by remember { mutableStateOf(d.keys.map { "" }) }; var writing by remember { mutableStateOf(false) }
    AlertDialog(close, title = { Text(d.label) }, text = {
        KeepFullScreen()
        // While the keyboard is up the steps make room, so that the buttons stay in sight
        Column(Modifier.verticalScroll(rememberScrollState(), flingBehavior = rememberGlide()), Arrangement.spacedBy(10.dp)) {
            if (!writing) Text(help(d), style = MaterialTheme.typography.bodyMedium)
            d.keys.forEachIndexed { i, n -> val open = n.endsWith("ddress")
                OutlinedTextField(typed[i], { v -> typed = typed.toMutableList().also { it[i] = v.replace("\n", "").take(600) } }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) writing = true }, label = { Text(n) }, singleLine = true, visualTransformation = if (open) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (open) KeyboardType.Uri else KeyboardType.Password)) }
            if (!writing) Text(say("Kept encrypted on this tablet only. Never part of a backup file.", "Disimpan secara tersulit dalam tablet ini sahaja. Tidak masuk dalam fail sandaran."), color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton({ ClimateLink.keep(d, typed); close() }, enabled = typed.all { it.isNotBlank() }) { Text(say("Save and connect", "Simpan dan sambung")) } }, dismissButton = { TextButton(close) { Text(say("Cancel", "Batal")) } })
}

/** The connection in the settings of the climate control. */
@Composable
fun LinkSettings() {
    val k = ClimateLink.config; val d = k.door; var ask by remember(d) { mutableStateOf(false) }
    SetGroup(say("App that controls the aircond", "App yang mengawal aircond"), SetKind.OWN) {
        PanelRow(if (d == Door.NONE) say("None", "Tiada") else k.label, when { d == Door.NONE -> say("Demo, nothing is sent", "Demo, tiada isyarat dihantar"); d == Door.APP -> say("Opens the app. It has no way in for other apps.", "Buka app itu. Ia tiada jalan masuk untuk app lain."); else -> say("Controls the aircond without opening the app", "Kawal aircond tanpa membuka app") },
            end = { Text(say("Change app", "Tukar app"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }) { ClimateLink.picking = true }
    }
    if (!d.direct) return
    if (ask) KeyDialog(d) { ask = false }
    if (d == Door.TUYA && !ClimateLink.has(d)) { val c = LocalContext.current; fun web(u: String) { runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))) }.onFailure { Climate.tell(c, say("No browser answers", "Tiada browser menjawab")) } }
        SetGroup(say("Before the first time", "Sebelum kali pertama"), null, help(d)) { PanelLink(say("Step-by-step guide", "Panduan langkah demi langkah"), say("Linking Smart Life and starting the backend", "Pautkan Smart Life dan hidupkan backend")) { web("https://github.com/izhamjb09-design/CinematicOs-V2/tree/main/backend") }; PanelLink("platform.tuya.com", say("Your Tuya project", "Projek Tuya awak")) { web("https://platform.tuya.com") } } }
    val gone = k.device?.let { AcPart.entries - it.parts }.orEmpty().joinToString(", ") { partName(it) }
    SetGroup(d.label, null, (if (d == Door.TUYA) say("A command counts as done only after the aircond reports it back. ", "Arahan dikira berjaya hanya selepas aircond melaporkannya semula. ") else say("Infrared goes one way: a signal is shown as sent, never as received. ", "Infrared sehala sahaja: isyarat ditulis sebagai dihantar, bukan diterima. ")) + if (gone.isEmpty()) "" else say("Hidden, because this connection does not offer it: $gone.", "Disorok, kerana sambungan ini tidak menyediakannya: $gone.")) {
        PanelRow(d.keys.joinToString(", "), if (ClimateLink.has(d)) say("Saved, encrypted on this tablet", "Disimpan, tersulit dalam tablet ini") else say("Not entered yet", "Belum dimasukkan"), end = { Text(if (ClimateLink.has(d)) say("Change", "Tukar") else say("Enter", "Masukkan"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }) { ask = true }
        if (ClimateLink.found.size > 1) PanelChoice(say("Which aircond", "Aircond yang mana"), ClimateLink.found.map { if (it.about.isEmpty()) it.name else "${it.name} (${it.about})" }, ClimateLink.found.indexOfFirst { it.id == k.device?.id }) { ClimateLink.take(ClimateLink.found[it]) }
        if (ClimateLink.found.size <= 1) SetValue("Aircond", k.device?.name ?: say("Found by itself after the key", "Dijumpai sendiri selepas kunci"))
        SetValue("Status", ClimateLink.status + if (ClimateLink.words.isEmpty()) "" else "\n" + ClimateLink.words)
        if (ClimateLink.has(d)) { PanelRow(say("Test the connection", "Uji sambungan"), say("Reads the account, sends nothing to the aircond", "Baca akaun, tiada isyarat ke aircond"), end = {}) { ClimateLink.sync() }
            PanelRow(say("Unlink", "Putuskan pautan"), if (d == Door.TUYA) say("Removes the backend and the device from this tablet. To end Tuya's access too, remove the account at platform.tuya.com under Devices.", "Buang backend dan peranti dari tablet ini. Untuk tamatkan akses Tuya juga, buang akaun di platform.tuya.com, bahagian Devices.") else say("Removes the key from this tablet", "Buang kunci dari tablet ini"), end = {}) { ClimateLink.forget(d) } }
        val c = LocalContext.current; val own = remember(d) { DOOR_APPS.getValue(d).firstNotNullOfOrNull { c.packageManager.getLaunchIntentForPackage(it) } }
        if (own != null) PanelLink(say("Open ${d.label}", "Buka ${d.label}"), say("To control the aircond there while the connection is down", "Untuk kawal aircond di situ semasa sambungan terputus")) { runCatching { c.startActivity(own) } }
    }
    if (ClimateLink.has(d)) SetGroup(say("Diagnostics", "Diagnostik"), null, say("No key is shown or copied.", "Tiada kunci dipapar atau disalin.")) {
        val facts = ClimateLink.report(); facts.forEach { (a, b) -> SetValue(a, b) }; val c = LocalContext.current
        PanelRow(say("Copy", "Salin"), say("To send when asking for help", "Untuk dihantar bila minta bantuan"), end = {}) { c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("CinematicOS", facts.joinToString("\n") { "${it.first}: ${it.second}" })) }
    }
    SetGroup(say("Automatic", "Automatik"), SetKind.OWN) {
        PanelSwitch(say("Connect by itself", "Sambung sendiri"), say("After a restart, when CinematicOS opens and when Wi-Fi comes back", "Selepas restart, bila CinematicOS dibuka dan bila Wi-Fi kembali"), k.auto) { ClimateLink.settings(k.copy(auto = it)) }
        PanelSwitch(say("Send my last setting after a restart", "Hantar tetapan terakhir selepas restart"), say("Off: the aircond keeps doing what it does now", "Mati: aircond kekal seperti sekarang"), k.again) { ClimateLink.settings(k.copy(again = it)) }
    }
}
