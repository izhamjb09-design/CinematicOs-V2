package com.cinematic.os

import android.app.KeyguardManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Settings of the climate control, the live island, the lock screen and the look of each module. */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Many(title: String, all: List<Pair<T, String>>, on: Set<T>, flip: (T) -> Unit) = Column(Modifier.fillMaxWidth().rowLine().padding(vertical = 13.dp), Arrangement.spacedBy(11.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { (v, n) -> Pill(v in on, { flip(v) }) { Text(n, style = MaterialTheme.typography.labelLarge) } } }
}
private val tones get() = listOf(say("Follow CinematicOS", "Ikut CinematicOS"), say("Light", "Cerah"), say("Dark", "Gelap"))

@Composable
fun ClimatePage(home: () -> Unit) { ClimateTiles(home)
    val c = LocalContext.current; val s = Climate.state; val ir = remember { Climate.emitter(c) }
    SetGroup(say("Your aircond", "Aircond awak"), SetKind.OWN) { PanelChoice(say("Coway model", "Model Coway"), AC_MODELS.map { "${it.first}, ${it.second}" }, s.model) { Climate.own(c, s.copy(model = it)) } }
    LinkSettings()
    SetGroup(say("Tablet", "Tablet")) { SetValue(say("Infrared in this tablet", "Infrared pada tablet ini"), if (ir) say("Found, but the codes of this Coway remote are not published", "Dijumpai, tetapi kod remote Coway ini tidak diterbitkan") else if (ClimateLink.now == LinkNow.READY) say("None, and not needed: the aircond is reached through Wi-Fi", "Tiada, dan tidak perlu: aircond dicapai melalui Wi-Fi") else say("None. Use an aircond with Wi-Fi, or an infrared hub", "Tiada. Guna aircond ber-Wi-Fi, atau hub infrared")) }
    SetGroup(say("Temperature on your remote", "Suhu pada remote awak"), SetKind.OWN) { SetSlider(say("Lowest", "Paling rendah"), s.low, 10..30, "°C") { Climate.own(c, s.limits(a = it)) }; SetSlider(say("Highest", "Paling tinggi"), s.high, 11..35, "°C") { Climate.own(c, s.limits(b = it)) } }
    SetGroup(say("On Home", "Di Utama"), SetKind.OWN) { Many(say("Functions that are shown", "Fungsi yang dipaparkan"), AcPart.entries.map { it to partName(it) }, AcPart.entries.toSet() - s.hidden) { p -> Climate.own(c, s.copy(hidden = if (p in s.hidden) s.hidden - p else s.hidden + p)) }
        PanelSwitch(say("Colour follows the temperature", "Warna ikut suhu"), if (CinematicThemeEngine.plain) say("The control from ice to red, the bedroom with it", "Kawalan dari ais hingga merah, bilik pun ikut") else say("The bedroom only; the buttons follow the OS theme", "Bilik sahaja; butang ikut tema OS"), s.tinted) { Climate.own(c, s.copy(tinted = it)) }
        PanelSwitch(say("Ice and warm air", "Ais dan udara panas"), say("Snow, ice and vapour on every control when it is very cold or very hot. Uses more battery.", "Salji, ais dan wap pada semua kawalan bila sangat sejuk atau panas. Guna lebih bateri."), s.weather) { Climate.own(c, s.copy(weather = it)) }
        PanelSwitch(say("Ask before turning on", "Tanya sebelum hidupkan"), say("Power has to be pressed twice", "Butang kuasa perlu ditekan dua kali"), s.ask) { Climate.own(c, s.copy(ask = it)) } }
}
@Composable
fun IslandPage(m: ModConfig, save: (ModConfig) -> Unit) {
    SetGroup("Live Island", SetKind.OWN, say("It shows only what goes on now. Press it to open it, press beside it to close it, swipe it up to put it away.", "Ia hanya papar apa yang sedang berlaku. Tekan untuk buka, tekan di luar untuk tutup, leret ke atas untuk sorok.")) {
        PanelSwitch(say("Show the Live Island", "Papar Live Island"), "", m.isle) { save(m.copy(isle = it)) }
        if (m.isle) Many(say("Shows by itself for", "Keluar sendiri untuk"), listOf(Isle.MUSIC to say("Music", "Muzik"), Isle.TIMER to say("Timer and stopwatch", "Pemasa dan jam randik"), Isle.BLUETOOTH to "Bluetooth", Isle.NOTES to say("Notifications", "Notifikasi"), Isle.DOWNLOADS to say("Downloads", "Muat turun"), Isle.CLIMATE to "Aircond", Isle.CHARGE to say("Charging", "Mengecas"), Isle.MIC to say("Microphone in use", "Mikrofon sedang digunakan")), m.isles) { v -> save(m.copy(isles = if (v in m.isles) m.isles - v else m.isles + v)) }
    }
    if (m.isle) SetGroup(say("Over other apps", "Atas app lain"), SetKind.OWN) { val may = EdgeGuard.enabled(LocalContext.current)
        PanelSwitch(say("Show over all other apps", "Papar atas semua app lain"), if (may) say("Only the island itself takes touches", "Hanya island itu yang terima sentuhan") else say("Needs CinematicOS in Accessibility", "Perlukan CinematicOS dalam Kebolehcapaian"), m.far) { save(m.copy(far = it)) }
        if (m.far) PanelSwitch(say("Also over films and games", "Atas filem dan game juga"), say("Messages, timer, charger and the like. Music and the lasting charger sign stay away there", "Mesej, pemasa, pengecas dan lain-lain. Muzik dan tanda mengecas yang kekal tidak keluar di situ"), m.full) { save(m.copy(full = it)) }
        PanelSwitch(say("Stay while charging", "Kekal semasa mengecas"), say("Off shows the charger for some seconds only", "Mati: pengecas keluar beberapa saat sahaja"), m.stay) { save(m.copy(stay = it)) }; val open = LocalOpenPanel.current; PanelRow(say("Charging animation", "Animasi mengecas"), say("Colour, ring, lock screen", "Warna, gelang, skrin kunci")) { open("charge") }
    }
    if (m.isle) SetGroup(say("Place and look", "Tempat dan rupa"), SetKind.OWN) {
        PanelChoice(say("Side", "Sisi"), listOf(say("Left", "Kiri"), say("Centre", "Tengah"), say("Right", "Kanan")), m.side) { save(m.copy(side = it)) }
        SetSlider(say("Distance from the top", "Jarak dari atas"), m.top, 2..60, "") { save(m.copy(top = it)) }; SetSlider(say("Size", "Saiz"), m.size, 80..130) { save(m.copy(size = it)) }
        PanelChoice(say("Style", "Gaya"), listOf(say("Dark", "Gelap"), say("Glass", "Kaca"), say("Theme colour", "Warna tema")), m.look) { save(m.copy(look = it)) }
        val waits = listOf(0, 5, 10); PanelChoice(say("Closes by itself", "Tutup sendiri"), listOf(say("Never", "Tidak"), "5 s", "10 s"), waits.indexOf(m.closes)) { save(m.copy(closes = waits[it])) }
    }
}
@Composable
fun LockPage(k: LockConfig, save: (LockConfig) -> Unit, edit: () -> Unit) {
    val c = LocalContext.current; val secure = remember { c.getSystemService(KeyguardManager::class.java).isDeviceSecure }; val open = LocalOpenPanel.current
    LockTiles(k, save, edit)
    SetGroup(say("CinematicOS lock screen", "Skrin kunci CinematicOS"), SetKind.OWN, say("It appears before the lock of the tablet, not instead of it. The PIN, the password and the finger stay with HarmonyOS; CinematicOS never sees them.", "Ia keluar sebelum kunci tablet, bukan menggantikannya. PIN, kata laluan dan cap jari kekal dengan HarmonyOS; CinematicOS tidak pernah melihatnya.")) {
        PanelSwitch(say("Show it when the screen turns on", "Papar bila skrin dihidupkan"), "", k.on) { save(k.copy(on = it)) }
        PanelRow(say("Edit the lock screen", "Ubah skrin kunci"), say("Clock, font, colours, wallpaper, widgets, saved themes", "Jam, font, warna, kertas dinding, widget, tema disimpan"), click = edit)
        PanelChoice(say("Notifications", "Notifikasi"), noteChoices.map { it.second }, noteChoices.indexOfFirst { it.first == k.notes }) { save(k.copy(notes = noteChoices[it].first)) }
    }
    SetGroup(say("Finger and face", "Cap jari dan muka"), SetKind.OWN, say("Android alone looks at the finger and the face. The light and the island answer the touch and what Android reports; they never open the lock by themselves.", "Hanya Android yang periksa jari dan muka. Cahaya dan Live Island ikut sentuhan dan laporan Android; ia tidak pernah membuka kunci sendiri.")) { LockWays(k, save); var turn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }; PanelRow(say("See the island", "Lihat animasi muka"), say("Only a sample", "Contoh sahaja")) { turn++ }; if (turn > 0) Box(Modifier.fillMaxWidth().height(190.dp)) { FaceIsland(turn, true) } }
    SetGroup(say("What it needs", "Apa yang diperlukan"), null, say("HarmonyOS may also ask to allow showing on the lock screen and opening windows from the background. Both are on the app page of the tablet.", "HarmonyOS mungkin juga minta izin papar pada skrin kunci dan buka tetingkap dari latar. Kedua-duanya ada pada halaman app di tablet.")) {
        SetValue(say("Tablet lock", "Kunci tablet"), if (secure) say("Set", "Ditetapkan") else say("None, a swipe opens the tablet", "Tiada, leret terus buka tablet"))
        SetValue(say("Over other apps", "Di atas app lain"), if (lockReaches(c)) say("Allowed", "Dibenarkan") else say("Only when CinematicOS is in front", "Hanya bila CinematicOS di depan"))
        if (!lockReaches(c)) PanelRow(say("Allow it over other apps", "Benarkan di atas app lain"), say("Through CinematicOS in Accessibility", "Melalui CinematicOS dalam Kebolehcapaian")) { open("display") }
        PanelLink(say("App page of the tablet", "Halaman app pada tablet")) { runCatching { c.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${c.packageName}"))) } }
    }
}
@Composable
fun ModThemePage(m: ModConfig, save: (ModConfig) -> Unit) = SetGroup(say("Light or dark", "Cerah atau gelap"), SetKind.OWN, say("With \"Follow CinematicOS\" a module takes every new theme by itself.", "Dengan \"Ikut CinematicOS\", modul bertukar sendiri bila tema ditukar.")) {
    PanelChoice(say("Climate control", "Kawalan aircond"), tones, m.climate.ordinal) { save(m.copy(climate = Tone.entries[it])) }; PanelChoice("Widget", tones, m.widgets.ordinal) { save(m.copy(widgets = Tone.entries[it])) }
    PanelChoice("Live Island", tones, m.island.ordinal) { save(m.copy(island = Tone.entries[it])) }; PanelChoice(say("Lock screen", "Skrin kunci"), tones, m.lock.ordinal) { save(m.copy(lock = Tone.entries[it])) }
}
