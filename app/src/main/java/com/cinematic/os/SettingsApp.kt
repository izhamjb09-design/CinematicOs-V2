package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One entry of the sidebar. */
class SetCategory(val id: String, val icon: String, val color: Color, private val en: String, private val ms: String, private val noteEn: String, private val noteMs: String) { val name get() = say(en, ms); val note get() = say(noteEn, noteMs) }
/** The eleven groups of the sidebar and the pages in each. A group of one page is that page. */
class SetFamily(val main: SetCategory, val pages: List<String>) { val start get() = if (pages.size == 1) pages[0] else main.id }
val FAMILIES = listOf(
    SetFamily(SetCategory("g_pers", "brush", Color(0xFF5B7FD6), "Personalization", "Personalisasi", "", ""), listOf("nhome", "zane", "scenes", "ostheme", "charge", "appearance", "wallpapers", "look", "lockscreen", "opening", "island", "motion", "personal", "studio")),
    SetFamily(SetCategory("g_disp", "sun", Color(0xFF4B8FC9), "Display", "Paparan", "", ""), listOf("screen")),
    SetFamily(SetCategory("g_snd", "volume", Color(0xFFC96A5A), "Sound & Haptics", "Bunyi & getaran", "", ""), listOf("audio")),
    SetFamily(SetCategory("g_bell", "bell", Color(0xFFC98A4A), "Notifications", "Notifikasi", "", ""), listOf("alerts")),
    SetFamily(SetCategory("g_cc", "sliders", Color(0xFF7886A8), "Control Center", "Control Center", "", ""), listOf("cc")),
    SetFamily(SetCategory("g_conn", "wifi", Color(0xFF4B7FD0), "Connectivity", "Sambungan", "", ""), listOf("net", "links", "climate")),
    SetFamily(SetCategory("g_media", "music", Color(0xFFC2607E), "Media", "Media", "", ""), listOf("media", "stream")),
    SetFamily(SetCategory("g_apps", "icons", Color(0xFF4F9A72), "Apps", "Aplikasi", "", ""), listOf("programs", "helpers")),
    SetFamily(SetCategory("g_perf", "gauge", Color(0xFFB0764F), "Performance", "Prestasi", "", ""), listOf("perf", "battery", "storage")),
    SetFamily(SetCategory("g_priv", "lock", Color(0xFF5F9A6A), "Privacy", "Privasi", "", ""), listOf("safe")),
    SetFamily(SetCategory("g_about", "info", Color(0xFF7D8593), "About CinematicOS", "Tentang CinematicOS", "", ""), listOf("about", "system", "access")))
val SET_CATEGORIES = listOf(
    SetCategory("studio", "brush", Color(0xFFC23B7E), "Studio", "Studio", "Everything at a glance", "Semua sekali pandang"),
    SetCategory("nhome", "home", Color(0xFF3F8AD8), "Home screen", "Skrin Utama", "Normal or Cinematic, icons, dock", "Normal atau Cinematic, ikon, dok"),
    SetCategory("ostheme", "layers", Color(0xFF3E6FD8), "OS theme", "Tema OS", "Original, One UI 8, Nothing OS, iOS 27", "Original, One UI 8, Nothing OS, iOS 27"),
    SetCategory("scenes", "layers", Color(0xFFC96A7C), "Scenes", "Suasana", "Movie, gaming, study and more", "Filem, permainan, belajar dan lain-lain"),
    SetCategory("zane", "spark", Color(0xFFB0643C), "Zane", "Zane", "Assistant, voice, taught words", "Pembantu, suara, perkataan yang diajar"),
    SetCategory("charge", "battery", Color(0xFF3FA66A), "Charging animation", "Animasi mengecas", "Ring, colour, Live Island", "Gelang, warna, Live Island"),
    SetCategory("opening", "star4", Color(0xFF7A55C8), "Opening", "Pembukaan", "After a restart and after the lock", "Selepas restart dan selepas kunci"),
    SetCategory("access", "eye", Color(0xFF3F8FA8), "Accessibility", "Kebolehcapaian", "Text size, motion, voice", "Saiz tulisan, gerakan, suara"),
    SetCategory("helpers", "star4", Color(0xFF3F8F8A), "Smart helpers", "Pembantu pintar", "Scenes, app lock, system check", "Scene, kunci app, semakan sistem"),
    SetCategory("appearance", "glass", Color(0xFF5661D8), "Appearance", "Penampilan", "Theme, glass, colours, text", "Tema, kaca, warna, tulisan"),
    SetCategory("motion", "star4", Color(0xFF8A5BE0), "Motion and touch", "Gerakan dan sentuhan", "Water drop, loading, background", "Titisan air, loading, latar"),
    SetCategory("look", "icons", Color(0xFFD9743A), "Home and icons", "Utama dan ikon", "Icon pack, shape, size", "Pek ikon, bentuk, saiz"),
    SetCategory("wallpapers", "wallpaper", Color(0xFF2F9AA8), "Wallpaper", "Kertas dinding", "Home, Apps, Settings", "Utama, Apps, Tetapan"),
    SetCategory("climate", "timer", Color(0xFF2F6FD0), "Climate Control", "Kawalan aircond", "Coway, connection, functions", "Coway, sambungan, fungsi"),
    SetCategory("island", "nearby", Color(0xFF4A4F63), "Live Island", "Live Island", "Activities, place, look", "Aktiviti, tempat, rupa"),
    SetCategory("lockscreen", "lock", Color(0xFF7A55C8), "Lock screen", "Skrin kunci", "Clock, wallpaper, widgets", "Jam, kertas dinding, widget"),
    SetCategory("net", "wifi", Color(0xFF2F6FD0), "Network and internet", "Rangkaian dan internet", "Wi-Fi, airplane mode, hotspot", "Wi-Fi, mod pesawat, hotspot"),
    SetCategory("links", "bluetooth", Color(0xFF1F8F86), "Connected devices", "Peranti bersambung", "Bluetooth, sound output, files", "Bluetooth, output bunyi, fail"),
    SetCategory("programs", "icons", Color(0xFF3F8A4A), "Apps", "Aplikasi", "App list, GBox, GSpace, Kids", "Senarai app, GBox, GSpace, Kids"),
    SetCategory("alerts", "bell", Color(0xFFB9791C), "Notifications", "Notifikasi", "Groups, privacy, history", "Kumpulan, privasi, sejarah"),
    SetCategory("battery", "battery", Color(0xFF3F8F5F), "Battery", "Bateri", "Charge, saving, effects", "Cas, penjimatan, kesan"),
    SetCategory("perf", "perf", Color(0xFFC8553D), "Performance Center", "Pusat Prestasi", "RAM, battery, refresh rate", "RAM, bateri, kadar segar semula"),
    SetCategory("storage", "disk", Color(0xFF6B62C9), "Storage", "Storan", "Free space, temporary files", "Ruang kosong, fail sementara"),
    SetCategory("screen", "auto", Color(0xFFC46A24), "Display", "Paparan", "Brightness, rotation, size", "Kecerahan, pusingan, saiz"),
    SetCategory("audio", "volume", Color(0xFFC8553D), "Sound and vibration", "Bunyi dan getaran", "Volume, tones, music", "Kelantangan, nada, muzik"),
    SetCategory("personal", "theme", Color(0xFFC23B5E), "Personalization", "Personalisasi", "Theme, wallpaper, home screen", "Tema, kertas dinding, Skrin Utama"),
    SetCategory("cc", "sliders", Color(0xFF3B6FE0), "Control Center", "Control Center", "Tiles, layout, gestures, glass", "Jubin, susun atur, gerak isyarat, kaca"),
    SetCategory("safe", "lock", Color(0xFF4C9A4F), "Privacy and security", "Privasi dan keselamatan", "Permissions, indicators, lock", "Izin, penunjuk, kunci skrin"),
    SetCategory("system", "system", Color(0xFF6D7690), "System", "Sistem", "Language, date, backup, reset", "Bahasa, tarikh, sandaran, set semula"),
    SetCategory("about", "info", Color(0xFF7A7F8A), "About CinematicOS", "Tentang CinematicOS", "Version, device, diagnostics", "Versi, peranti, diagnostik"))

/** Pages below a category, with the page they belong to. */
private val PARENT = mapOf("modtheme" to "personal", "widgets" to "personal", "saver" to "personal", "display" to "screen", "sound" to "audio", "touch" to "audio", "eq" to "audio", "sounds" to "audio", "icons" to "ostheme", "entries" to "nhome", "topline" to "ostheme", "dock" to "ostheme", "hue" to "ostheme", "senders" to "alerts", "past" to "alerts", "tiles" to "cc",
    "connect" to "links", "bt" to "links", "kids" to "programs", "virtual" to "programs", "compat" to "virtual", "anim" to "perf", "perfram" to "perf", "perfbat" to "perf", "perfhz" to "perf", "perfmode" to "perf", "perflog" to "perf", "backup" to "system") + FAMILIES.filter { it.pages.size > 1 }.flatMap { f -> f.pages.map { it to f.main.id } }
fun parentPage(page: String): String? = PARENT[page]
fun familyOf(page: String): SetFamily { val top = categoryOf(page); return FAMILIES.first { it.main.id == top || top in it.pages } }
fun categoryOf(page: String): String { var p = page; while (PARENT[p] != null) p = PARENT.getValue(p); return p }
fun pageName(page: String): String = SET_CATEGORIES.find { it.id == page }?.name ?: FAMILIES.find { it.main.id == page }?.main?.name ?: when (page) {
    "modtheme" -> say("Theme of modules", "Tema modul"); "anim" -> say("Animation and speed", "Animasi dan prestasi"); "widgets" -> "Widget"; "stream" -> say("Movie posters", "Poster filem"); "kids" -> say("Kids tab", "Tab Kids")
    "virtual" -> say("GBox and GSpace apps", "App GBox dan GSpace"); "compat" -> say("Compatibility test", "Ujian keserasian"); "media" -> say("Music", "Muzik"); "connect" -> say("Connection tools", "Alat sambungan"); "sound" -> say("Volume and sound mode", "Kelantangan dan mod bunyi")
    "eq" -> "Equalizer"; "sounds" -> "Sound Studio"; "topline" -> say("Top bar and clock", "Bar atas dan jam"); "entries" -> say("App pairs and shortcuts", "Pasangan app dan pintasan"); "icons" -> say("Icon Studio", "Studio Ikon"); "dock" -> say("Dock", "Dok"); "hue" -> say("Theme colour", "Warna tema"); "charge" -> say("Charging animation", "Animasi mengecas"); "scenes" -> say("Scenes", "Suasana"); "display" -> say("Tablet screen", "Skrin tablet"); "bt" -> "Bluetooth"; "touch" -> say("Touch and voice", "Sentuhan dan suara"); "saver" -> "Screensaver"; "backup" -> say("Backup and language", "Sandaran dan bahasa")
    "perfram" -> say("Memory", "Memori"); "perfbat" -> say("Battery saving", "Penjimatan bateri"); "perfhz" -> say("Refresh rate", "Kadar segar semula"); "perfmode" -> say("Performance profiles", "Profil prestasi"); "perflog" -> say("Optimisation history", "Sejarah pengoptimuman")
    "senders" -> say("Apps in the panel", "App dalam panel"); "past" -> say("Notification history", "Sejarah notifikasi"); "tiles" -> say("Tiles", "Jubin"); else -> tr("Settings")
}

/** What the search finds: the words on a page and where it is. */
private class Found(val page: String, private val en: String, private val ms: String, val more: String = "") { val name get() = say(en, ms); fun fits(q: String) = listOf(en, ms, more, pageName(page)).any { it.contains(q, true) } }
private val INDEX = listOf(
    Found("ostheme", "OS theme", "Tema OS", "samsung one ui nothing ios iphone tema rupa"), Found("opening", "Opening animation", "Animasi pembukaan", "restart boot lock kunci bunyi sound logo"), Found("access", "Accessibility", "Kebolehcapaian", "text size saiz tulisan"),
    Found("helpers", "Lock apps", "Kunci app", "pin cap jari fingerprint"), Found("helpers", "Scenes by the clock", "Scene ikut jam", "malam filem tidur pagi"), Found("helpers", "System check", "Semakan sistem", "fix betulkan izin"), Found("helpers", "Battery reminder", "Peringatan bateri", "cas 80"), Found("helpers", "Bedroom follows the time", "Bilik ikut masa", "senja malam"),
    Found("motion", "Transitions", "Peralihan", "pintu kiub selak zoom animasi"), Found("motion", "Card for new messages", "Kad mesej baharu", "popup notifikasi"),
    Found("personal", "Theme", "Tema", "colour warna dark gelap"), Found("personal", "Mark of the chosen tab", "Kesan pilihan tab", "effect animation animasi luncur cahaya garis"), Found("personal", "Accent colour", "Warna aksen"), Found("personal", "Wallpaper", "Kertas dinding", "gambar picture background latar"), Found("personal", "Glass intensity", "Kelegapan kaca", "tint liquid"),
    Found("personal", "Blur", "Kabur", "frosted"), Found("personal", "Corner radius", "Bucu bulat", "rounded"), Found("personal", "Density", "Kerapatan", "compact padat"), Found("look", "Icon pack", "Pek ikon", "android tv"), Found("look", "Icon size and shape", "Saiz dan bentuk ikon"),
    Found("look", "Dock", "Dok"), Found("look", "Bedroom behind Home", "Bilik di belakang Utama"), Found("climate", "Aircond", "Aircond", "coway suhu temperature infrared switchbot smart life tuya home assistant broadlink wifi app sambungan"), Found("island", "Live Island", "Live Island", "pulau"), Found("lockscreen", "Lock screen", "Skrin kunci", "clock jam kunci"), Found("modtheme", "Theme of modules", "Tema modul", "light dark cerah gelap"), Found("widgets", "Widgets", "Widget", "clock jam cuaca"), Found("saver", "Screensaver", "Screensaver", "charging clock jam mengecas"),
    Found("display", "Brightness", "Kecerahan", "auto automatik"), Found("display", "Auto-rotate", "Auto putar", "orientation orientasi pusingan"), Found("display", "Screen sleeps after", "Skrin tidur selepas", "timeout"), Found("screen", "Interface size", "Saiz antara muka", "scaling zoom besar kecil"), Found("screen", "Animation", "Animasi", "reduced motion lite"),
    Found("display", "Block the tablet's notification bar", "Sekat bar notifikasi asal", "accessibility kebolehcapaian"), Found("sound", "Volume", "Kelantangan", "media alarm penggera ringtone dering"), Found("sound", "Silent and vibrate", "Senyap dan getar"), Found("audio", "Notification and alarm tone", "Nada notifikasi dan penggera", "ringtone nada dering"),
    Found("icons", "Icon Studio, icon packs", "Studio Ikon, pek ikon", "icon pack custom tukar ikon bentuk saiz"), Found("topline", "Top bar, battery percentage, clock thickness", "Bar atas, peratus bateri, ketebalan jam", "wifi sinyal bluetooth kelajuan status"), Found("entries", "App pairs, links, shortcuts", "Pasangan app, pautan, pintasan", "split screen skrin belah website"), Found("nhome", "Desktop, workspaces, grid", "Desktop, ruang kerja, grid", "taskbar windows halaman"), Found("hue", "Theme colour, player colour", "Warna tema, warna panel muzik", "accent aksen colour kad"), Found("charge", "Charging animation", "Animasi mengecas", "charger pengecas ring gelang bateri"), Found("zane", "Zane, assistant", "Zane, pembantu", "ai voice suara mikrofon arahan rutin"), Found("scenes", "Scenes", "Suasana", "gaming movie study produktif belajar permainan filem ruang kerja"), Found("dock", "Dock", "Dok", "dock position kedudukan bawah kiri kanan"), Found("sounds", "Interface sounds, Sound Studio", "Bunyi antara muka, Sound Studio", "effects kesan klik click"), Found("audio", "Touch sounds", "Bunyi sentuhan"), Found("audio", "Vibration on touch", "Getaran sentuhan", "haptic"), Found("eq", "Equalizer", "Equalizer", "bass"), Found("touch", "Touch effects", "Kesan sentuhan", "ripple riak"), Found("touch", "Voice command", "Arahan suara"),
    Found("alerts", "Group notifications", "Kumpulkan notifikasi"), Found("alerts", "Hide notification text", "Sorok kandungan notifikasi", "privacy privasi"), Found("past", "Notification history", "Sejarah notifikasi"), Found("senders", "Notifications per app", "Notifikasi setiap app", "mute sorok"),
    Found("cc", "Compact or expanded panel", "Panel padat atau luas", "layout susun atur"), Found("cc", "Tile columns", "Lajur jubin"), Found("tiles", "Add, remove and resize tiles", "Tambah, buang dan ubah saiz jubin", "quick settings"), Found("cc", "Swipe from the top edge", "Swipe dari atas", "gesture gerak isyarat sensitivity kepekaan"),
    Found("cc", "Buttons in the top bar", "Butang di bar atas", "shortcut pintasan"), Found("net", "Wi-Fi", "Wi-Fi", "internet network rangkaian"), Found("bt", "Bluetooth", "Bluetooth", "headphones fon telinga"), Found("connect", "Send files", "Pindah fail", "qr nearby hub"), Found("net", "Hotspot", "Hotspot"),
    Found("media", "Music app", "App muzik", "youtube music spotify"), Found("media", "Style of the music controls", "Gaya kawalan muzik", "cassette kaset neon wave player"), Found("personal", "Style of the tabs", "Gaya tab", "icons glass neon"), Found("media", "Lyrics", "Lirik", "lrc"), Found("media", "Song colours behind the player", "Warna lagu di latar", "artwork album"), Found("media", "Sound output", "Output bunyi", "speaker"), Found("stream", "Movie posters", "Poster filem", "viu iqiyi youtube netflix"),
    Found("programs", "Hidden apps", "App tersembunyi", "hide sorok"), Found("programs", "App details and sorting", "Butiran dan susunan app"), Found("programs", "Installed apps", "App dipasang", "uninstall nyahpasang"), Found("virtual", "GBox and GSpace apps", "App GBox dan GSpace", "shortcut"), Found("compat", "Compatibility test", "Ujian keserasian", "report laporan diagnostic"),
    Found("kids", "Kids tab and parental PIN", "Tab Kids dan PIN penjaga", "youtube kids anak"), Found("personal", "App for the Kids tab", "App untuk tab Kids", "youtube kids tukar"), Found("system", "Date and time", "Tarikh dan masa", "clock jam"), Found("programs", "App for YouTube", "App untuk YouTube"), Found("net", "Airplane mode", "Mod pesawat"), Found("storage", "Storage", "Storan", "space ruang"), Found("battery", "Battery", "Bateri"), Found("perfmode", "Performance profiles", "Profil prestasi", "lite balanced smooth custom lancar seimbang battery saver jimat"), Found("perf", "Automatic optimisation", "Pengoptimuman automatik", "performance prestasi optimizer"), Found("perfram", "Memory", "Memori", "ram cache"), Found("perfhz", "Refresh rate", "Kadar segar semula", "120hz 90hz 60hz smooth lancar fps"), Found("perfbat", "Battery saver starts at", "Penjimat bateri bermula pada", "threshold had low rendah"), Found("perflog", "Optimisation history", "Sejarah pengoptimuman"), Found("storage", "Clear temporary files", "Kosongkan fail sementara", "cache"), Found("about", "Frame times", "Masa bingkai", "fps performance"),
    Found("safe", "Permissions", "Izin", "access akses"), Found("safe", "Microphone and camera in use", "Mikrofon dan kamera sedang digunakan", "privacy indicator penunjuk"), Found("safe", "Screen lock and security patch", "Kunci skrin dan tampung keselamatan"), Found("safe", "What leaves the tablet", "Apa yang keluar dari tablet", "data"),
    Found("about", "Version and build", "Versi dan binaan"), Found("system", "Reset settings", "Pulihkan tetapan asal", "default"), Found("backup", "Back up and restore", "Sandar dan pulihkan"), Found("system", "Language", "Bahasa", "english melayu"), Found("system", "Default launcher", "Launcher utama", "home"), Found("system", "Android settings", "Tetapan Android"))

/** Tells real system switches, the launcher's own choices, things waiting for a permission and things this tablet does not have apart. */
enum class SetKind { ANDROID, OWN, PERMIT, NONE }
private fun SetKind.word() = when (this) { SetKind.ANDROID -> say("Android setting", "Tetapan Android"); SetKind.OWN -> "CinematicOS"; SetKind.PERMIT -> say("Needs permission", "Perlu izin"); SetKind.NONE -> say("Not on this tablet", "Tiada pada tablet ini") }
private fun SetKind.color() = when (this) { SetKind.ANDROID -> Color(0xFF4E8FD9); SetKind.OWN -> Color(0xFF8B93A5); SetKind.PERMIT -> Color(0xFFD0913A); SetKind.NONE -> Color(0xFF6B7280) }

/** True inside the settings: rows are flat with a thin line below, without coloured icons, as in Android's own settings. */
val LocalPlainRows = compositionLocalOf { false }
@Composable
fun Modifier.rowLine(): Modifier { val c = MaterialTheme.colorScheme.onBackground.copy(alpha = .1f); return if (LocalPlainRows.current) drawBehind { drawLine(c, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) } else this }

/** Settings that belong together: a quiet heading, who they belong to, the rows and an explanation. */
@Composable
fun SetGroup(title: String = "", kind: SetKind? = null, note: String = "", content: @Composable ColumnScope.() -> Unit) { val skin = LocalLook.current.skin; if (skin != Skin.ORIGINAL && LocalPlainRows.current) SkinGroup(skin, title, kind, note, content) else PlainGroup(title, kind, note, content) }
@Composable
private fun PlainGroup(title: String, kind: SetKind?, note: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).then(if (LocalPlainRows.current) Modifier.crystal(28.dp, sheen = true).padding(start = 20.dp, end = 20.dp, top = 15.dp, bottom = 9.dp) else Modifier)) {
    if (title.isNotEmpty() || kind != null) Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.labelLarge)
        if (kind != null) KindTag(kind)
    }
    Column(Modifier.fillMaxWidth(), content = content)
    if (note.isNotEmpty()) Text(note, Modifier.padding(top = 10.dp).widthIn(max = 640.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .66f), style = MaterialTheme.typography.bodySmall)
}
@Composable
fun KindTag(kind: SetKind) = Text(kind.word(), color = if (kind == SetKind.PERMIT) Color(0xFFE0B060) else MaterialTheme.colorScheme.onBackground.copy(alpha = .6f), maxLines = 1, style = MaterialTheme.typography.labelMedium)
/** A value that can only be read. */
@Composable
fun SetValue(name: String, value: String) = Row(Modifier.fillMaxWidth().rowLine().heightIn(min = 54.dp * (LocalSys.current.space / 100f)).padding(vertical = 12.dp * (LocalSys.current.space / 100f)), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Text(value, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.bodyMedium)
}
/** A slider that shows its number while it moves and saves when the finger lifts. */
@Composable
fun SetSlider(title: String, value: Int, range: IntRange, unit: String = "%", save: (Int) -> Unit) {
    var at by remember(value) { mutableFloatStateOf(value.toFloat()) }
    PlainSlider(title, "${Math.round(at)}$unit", at, range.first.toFloat()..range.last.toFloat(), true, { save(Math.round(at)) }) { at = it }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlainSlider(title: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, done: () -> Unit, change: (Float) -> Unit) = Column(Modifier.fillMaxWidth().rowLine().padding(top = 12.dp, bottom = 6.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.bodyLarge); Text(shown, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium) }
    val one = LocalLook.current.skin == Skin.ONEUI; val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = .16f))
    Slider(value, change, Modifier.fillMaxWidth().semantics { contentDescription = title }, enabled, onValueChangeFinished = { done(); SoundEngine.play(Fx.SLIDE) }, colors = colors, valueRange = range,
        thumb = { if (one) Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) else SliderDefaults.Thumb(touch, colors = colors, enabled = enabled) }, interactionSource = touch,
        track = { if (one) SliderDefaults.Track(it, Modifier.height(5.dp), colors = colors, enabled = enabled, drawStopIndicator = null, thumbTrackGapSize = 0.dp) else SliderDefaults.Track(it, Modifier.height(8.dp), colors = colors, enabled = enabled) })
}
/** Opens a page of Android itself. The slanted arrow says that it leaves the launcher. */
@Composable
fun PanelLink(title: String, note: String = "", click: () -> Unit) = PanelRow(title, note, end = { LineIcon("open", LocalContentColor.current.copy(alpha = .7f), 20.dp) }, click = click)

/**
 * CinematicOS Settings. A sidebar with a search field on the left and the page on the right; on a narrow screen the sidebar is a page of its own.
 * [page] "main" is the start. Every older settings page is a page below one of the categories.
 */
@Composable
fun SettingsApp(page: String, first: String?, go: (String) -> Unit, close: () -> Unit, content: @Composable ColumnScope.(String) -> Unit) {
    // Only here an identity has a layout of its own; the pages inside are the same
    val skin = LocalLook.current.skin; if (skin != Skin.ORIGINAL) return SkinSettings(skin, page, first, go, close, content)
    val moves = LocalMoves.current
    var query by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(remember { MutableInteractionSource() }, null) {}) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalPlainRows provides true) {
        WallPage(LocalLook.current.wall) { BoxWithConstraints(Modifier.fillMaxSize().underTop().imePadding()) {
            val two = maxWidth >= 720.dp
            val barWidth = if (maxWidth > 1000.dp) 372.dp else 300.dp
            // On a wide screen the first category is open from the start
            val shown = if (two && page == "main") "g_pers" else page
            fun back() { val up = if (page == first) null else parentPage(page); if (query.isNotEmpty()) query = "" else if (up != null) go(up) else if (!two && page != "main" && page != first) go("main") else close() }
            BackHandler { back() }
            // The keyboard leaves with the search, so the page found is in full view
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            Row(Modifier.fillMaxSize()) {
                if (two || page == "main") SideBar(familyOf(if (shown == "main") "g_pers" else shown).main.id, two, query, { query = it }, { back() }, close, if (two) Modifier.width(barWidth).padding(start = 14.dp, top = 14.dp, bottom = 14.dp).crystal(34.dp) else Modifier.weight(1f)) { focus.clearFocus(); query = ""; go(it) }
                if (two || page != "main") Column(Modifier.weight(1f).fillMaxHeight().padding(start = if (two) 30.dp else 20.dp, end = if (two) 30.dp else 20.dp, top = 20.dp)) {
                    val searching = query.isNotBlank(); val fold = remember(shown) { androidx.compose.foundation.ScrollState(0) }
                    Row(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        if (!searching && (parentPage(shown) != null || !two)) IconButton({ back() }, Modifier.semantics { contentDescription = say("Back", "Kembali") }) { LineIcon("left") }
                        FoldingTitle(if (searching) say("Search results", "Hasil carian") else pageName(shown), { if (searching) 0f else fold.value / 260f }, Modifier.weight(1f))
                        IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
                    }
                    if (searching) Results(query.trim(), true) { focus.clearFocus(); query = ""; go(it) }
                    else AnimatedContent(shown, Modifier.fillMaxSize(), transitionSpec = { moves.page(parentPage(targetState) == initialState || parentPage(initialState) == null) }, label = "settings page") { p ->
                        Column(Modifier.fillMaxSize().smoothScroll(if (p == shown) fold else null).widthIn(max = 820.dp).padding(bottom = 72.dp)) { val f = FAMILIES.find { it.main.id == p }; if (f == null) content(p) else SetGroup { f.pages.forEach { id -> PageLink(id) { go(id) } } } }
                    }
                }
            }
        } }
        }
    }
}

@Composable
private fun SideBar(chosen: String, two: Boolean, query: String, search: (String) -> Unit, back: () -> Unit, close: () -> Unit, modifier: Modifier, go: (String) -> Unit) = Column(modifier.fillMaxHeight().padding(start = 16.dp, end = 12.dp, top = 20.dp)) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).crystal(23.dp).clickable(onClick = back).semantics { contentDescription = say("Back", "Kembali") }, Alignment.Center) { LineIcon("left") }
        Text(tr("Settings"), Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.headlineMedium)
        if (!two) IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
    }
    Row(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(ink.copy(alpha = .08f)).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LineIcon("search", ink.copy(alpha = .75f), 20.dp)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(say("Search settings", "Cari tetapan"), color = ink.copy(alpha = .65f))
            BasicTextField(query, search, Modifier.fillMaxWidth().semantics { contentDescription = say("Search settings", "Cari tetapan") }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary))
        }
        if (query.isNotEmpty()) Box(Modifier.size(30.dp).clip(CircleShape).clickable { search("") }.semantics { contentDescription = say("Clear search", "Kosongkan carian") }, Alignment.Center) { LineIcon("close", size = 14.dp) }
    }
    Column(Modifier.weight(1f).smoothScroll().padding(top = 8.dp, bottom = 72.dp)) {
        if (!two && query.isNotBlank()) Results(query.trim(), false, go) else {
            DeviceRow { go("about") }
            FAMILIES.forEach { f -> val c = f.main
                val on = two && c.id == chosen && query.isBlank()
                val back by animateColorAsState(if (on) ink.copy(alpha = .16f) else Color.Transparent, LocalMoves.current.quick(), label = "chosen")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(back).clickable { go(f.start) }.heightIn(min = 52.dp * (LocalSys.current.space / 100f)).padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Brush.verticalGradient(listOf(lerp(c.color, Color.White, .16f), c.color))), Alignment.Center) { ModIcon(when (c.id) { "climate" -> "snow"; "island" -> "isle"; else -> c.icon }, 20.dp, Color.White) }
                    Text(c.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge); LineIcon("right", ink.copy(alpha = .5f), 15.dp)
                } }
        }
    }
}

/** Which tablet this is and how it is doing, read when the settings open. */
@Composable
internal fun DeviceRow(open: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ink = MaterialTheme.colorScheme.onBackground
    val name = remember { listOf(android.os.Build.MANUFACTURER, android.os.Build.MODEL).let { (maker, model) -> if (model.startsWith(maker, true)) model else "$maker $model" }.replaceFirstChar { it.uppercase() } }
    val state = remember(malay) { listOfNotNull("Android ${android.os.Build.VERSION.RELEASE}", battery(context).percent?.let { "$it%" }, internalSpace(context).let { formatBytes(it.free) + say(" free", " kosong") }).joinToString(" · ") }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = open).heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(ink.copy(alpha = .12f)), Alignment.Center) { LineIcon("tablet", ink, 21.dp) }
        Column { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); Text(state, color = ink.copy(alpha = .66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun Results(query: String, scroll: Boolean, go: (String) -> Unit) {
    val found = remember(query, malay) { INDEX.filter { it.fits(query) } }
    Column(if (scroll) Modifier.widthIn(max = 820.dp).smoothScroll() else Modifier) {
        if (found.isEmpty()) Text(say("No setting matches \"$query\".", "Tiada tetapan sepadan dengan \"$query\"."), Modifier.padding(14.dp))
        else SetGroup { found.forEach { f -> val c = familyOf(f.page).main; PanelRow(f.name, c.name + if (c.name == pageName(f.page)) "" else " · " + pageName(f.page), c.icon, c.color) { go(f.page) } } }
    }
}

/** One page of a group, with what is found there. */
@Composable
private fun PageLink(id: String, open: () -> Unit) { val c = SET_CATEGORIES.find { it.id == id }; val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxWidth().rowLine().clickable(onClick = open).heightIn(min = 66.dp).padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { val color = c?.color ?: Color(0xFFC2607E)
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(lerp(color, Color.White, .16f), color))), Alignment.Center) { ModIcon(when (id) { "climate" -> "snow"; "island" -> "isle"; "media" -> "music"; "stream" -> "film"; else -> c?.icon ?: "info" }, 21.dp, Color.White) }
        Column(Modifier.weight(1f)) { Text(pageName(id), style = MaterialTheme.typography.bodyLarge); val note = c?.note ?: if (id == "media") say("App, controls, lyrics", "App, kawalan, lirik") else say("Moving posters, quality", "Poster bergerak, kualiti"); Text(note, color = ink.copy(alpha = .68f), style = MaterialTheme.typography.bodySmall) }; LineIcon("right", ink.copy(alpha = .5f), 16.dp) } }
