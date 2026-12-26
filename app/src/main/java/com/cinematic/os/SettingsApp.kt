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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
val SET_CATEGORIES = listOf(
    SetCategory("personal", "theme", Color(0xFFD8475C), "Personalization", "Personalisasi", "Theme, wallpaper, glass, icons", "Tema, kertas dinding, kaca, ikon"),
    SetCategory("screen", "visual", Color(0xFF3F8F5F), "Display", "Paparan", "Brightness, rotation, size, sleep", "Kecerahan, pusingan, saiz, masa tidur"),
    SetCategory("audio", "volume", Color(0xFFE0803A), "Sound and haptics", "Bunyi dan haptik", "Volume, tones, touch", "Kelantangan, nada, sentuhan"),
    SetCategory("alerts", "bell", Color(0xFFB7791F), "Notifications", "Notifikasi", "Groups, privacy, history", "Kumpulan, privasi, sejarah"),
    SetCategory("cc", "sliders", Color(0xFF3B6FE0), "Control Center", "Control Center", "Tiles, layout, gestures, glass", "Jubin, susun atur, gerak isyarat, kaca"),
    SetCategory("links", "wifi", Color(0xFF2F8FD8), "Connectivity", "Sambungan", "Wi-Fi, Bluetooth, devices", "Wi-Fi, Bluetooth, peranti"),
    SetCategory("media", "music", Color(0xFF8B5CF6), "Media and music", "Media dan muzik", "Player, lyrics, output, trailers", "Pemain, lirik, output, trailer"),
    SetCategory("programs", "icons", Color(0xFF2B7A9B), "Applications", "Aplikasi", "App list, GBox, GSpace, Kids", "Senarai app, GBox, GSpace, Kids"),
    SetCategory("speed", "perf", Color(0xFFC8553D), "Performance", "Prestasi", "Storage, battery, effects", "Storan, bateri, kesan"),
    SetCategory("safe", "lock", Color(0xFF4C9A4F), "Security and privacy", "Keselamatan dan privasi", "Permissions, indicators, status", "Izin, penunjuk, status"),
    SetCategory("about", "system", Color(0xFF7A7F8A), "About CinematicOS", "Tentang CinematicOS", "Version, device, diagnostics", "Versi, peranti, diagnostik"))

/** Pages below a category, with the page they belong to. */
private val PARENT = mapOf("look" to "personal", "widgets" to "personal", "saver" to "personal", "display" to "screen", "sound" to "audio", "touch" to "audio", "eq" to "sound", "senders" to "alerts", "past" to "alerts", "tiles" to "cc",
    "connect" to "links", "bt" to "links", "stream" to "media", "kids" to "programs", "virtual" to "programs", "compat" to "virtual", "anim" to "speed", "backup" to "about", "system" to "about")
fun parentPage(page: String): String? = PARENT[page]
fun categoryOf(page: String): String { var p = page; while (PARENT[p] != null) p = PARENT.getValue(p); return p }
fun pageName(page: String): String = SET_CATEGORIES.find { it.id == page }?.name ?: when (page) {
    "look" -> say("Icons, home and dock", "Ikon, Utama dan dok"); "anim" -> say("Animation and speed", "Animasi dan prestasi"); "widgets" -> "Widget"; "stream" -> say("Movie trailers", "Trailer filem"); "kids" -> "Kids Zone"
    "virtual" -> say("GBox and GSpace apps", "App GBox dan GSpace"); "compat" -> say("Compatibility test", "Ujian keserasian"); "connect" -> say("Connection tools", "Alat sambungan"); "sound" -> say("Volume and sound mode", "Kelantangan dan mod bunyi")
    "eq" -> "Equalizer"; "display" -> say("Tablet screen", "Skrin tablet"); "bt" -> "Bluetooth"; "touch" -> say("Touch and voice", "Sentuhan dan suara"); "saver" -> "Screensaver"; "backup" -> say("Backup and language", "Sandaran dan bahasa")
    "senders" -> say("Apps in the panel", "App dalam panel"); "past" -> say("Notification history", "Sejarah notifikasi"); "tiles" -> say("Tiles", "Jubin"); "system" -> say("System", "Sistem"); else -> tr("Settings")
}

/** What the search finds: the words on a page and where it is. */
private class Found(val page: String, private val en: String, private val ms: String, val more: String = "") { val name get() = say(en, ms); fun fits(q: String) = listOf(en, ms, more, pageName(page)).any { it.contains(q, true) } }
private val INDEX = listOf(
    Found("personal", "Theme", "Tema", "colour warna dark gelap"), Found("personal", "Accent colour", "Warna aksen"), Found("personal", "Wallpaper", "Kertas dinding", "gambar picture background latar"), Found("personal", "Glass intensity", "Kelegapan kaca", "tint liquid"),
    Found("personal", "Blur", "Kabur", "frosted"), Found("personal", "Corner radius", "Bucu bulat", "rounded"), Found("personal", "Density", "Kerapatan", "compact padat"), Found("look", "Icon pack", "Pek ikon", "android tv"), Found("look", "Icon size and shape", "Saiz dan bentuk ikon"),
    Found("look", "Dock", "Dok"), Found("look", "Home banner", "Banner Utama"), Found("widgets", "Widgets", "Widget", "clock jam cuaca"), Found("saver", "Screensaver", "Screensaver", "charging clock jam mengecas"),
    Found("display", "Brightness", "Kecerahan", "auto automatik"), Found("display", "Auto-rotate", "Auto putar", "orientation orientasi pusingan"), Found("display", "Screen sleeps after", "Skrin tidur selepas", "timeout"), Found("screen", "Interface size", "Saiz antara muka", "scaling zoom besar kecil"), Found("screen", "Animation", "Animasi", "reduced motion lite"),
    Found("display", "Block the tablet's notification bar", "Sekat bar notifikasi asal", "accessibility kebolehcapaian"), Found("sound", "Volume", "Kelantangan", "media alarm penggera ringtone dering"), Found("sound", "Silent and vibrate", "Senyap dan getar"), Found("audio", "Notification and alarm tone", "Nada notifikasi dan penggera", "ringtone nada dering"),
    Found("audio", "Touch sounds", "Bunyi sentuhan"), Found("audio", "Vibration on touch", "Getaran sentuhan", "haptic"), Found("eq", "Equalizer", "Equalizer", "bass"), Found("touch", "Touch effects", "Kesan sentuhan", "ripple riak"), Found("touch", "Voice command", "Arahan suara"),
    Found("alerts", "Group notifications", "Kumpulkan notifikasi"), Found("alerts", "Hide notification text", "Sorok kandungan notifikasi", "privacy privasi"), Found("past", "Notification history", "Sejarah notifikasi"), Found("senders", "Notifications per app", "Notifikasi setiap app", "mute sorok"),
    Found("cc", "Compact or expanded panel", "Panel padat atau luas", "layout susun atur"), Found("cc", "Tile columns", "Lajur jubin"), Found("tiles", "Add, remove and resize tiles", "Tambah, buang dan ubah saiz jubin", "quick settings"), Found("cc", "Swipe from the top edge", "Swipe dari atas", "gesture gerak isyarat sensitivity kepekaan"),
    Found("cc", "Buttons in the top bar", "Butang di bar atas", "shortcut pintasan"), Found("links", "Wi-Fi", "Wi-Fi", "internet network rangkaian"), Found("bt", "Bluetooth", "Bluetooth", "headphones fon telinga"), Found("connect", "Send files", "Pindah fail", "qr nearby hub"), Found("links", "Hotspot", "Hotspot"),
    Found("media", "Music app", "App muzik", "youtube music spotify"), Found("media", "Lyrics", "Lirik", "lrc"), Found("media", "Song colours behind the player", "Warna lagu di latar", "artwork album"), Found("media", "Sound output", "Output bunyi", "speaker"), Found("stream", "Movie trailers", "Trailer filem", "viu iqiyi youtube autoplay"),
    Found("programs", "Hidden apps", "App tersembunyi", "hide sorok"), Found("programs", "App details and sorting", "Butiran dan susunan app"), Found("programs", "Installed apps", "App dipasang", "uninstall nyahpasang"), Found("virtual", "GBox and GSpace apps", "App GBox dan GSpace", "shortcut"), Found("compat", "Compatibility test", "Ujian keserasian", "report laporan diagnostic"),
    Found("kids", "Kids Zone and parental PIN", "Kids Zone dan PIN penjaga", "youtube kids anak"), Found("speed", "Storage", "Storan", "space ruang"), Found("speed", "Battery", "Bateri"), Found("anim", "Lite mode", "Mod Lite", "battery saver jimat"), Found("speed", "Clear temporary files", "Kosongkan fail sementara", "cache"), Found("speed", "Frame times", "Masa bingkai", "fps performance"),
    Found("safe", "Permissions", "Izin", "access akses"), Found("safe", "Microphone and camera in use", "Mikrofon dan kamera sedang digunakan", "privacy indicator penunjuk"), Found("safe", "Screen lock and security patch", "Kunci skrin dan tampung keselamatan"), Found("safe", "What leaves the tablet", "Apa yang keluar dari tablet", "data"),
    Found("about", "Version and build", "Versi dan binaan"), Found("about", "Reset settings", "Pulihkan tetapan asal", "default"), Found("backup", "Back up and restore", "Sandar dan pulihkan"), Found("backup", "Language", "Bahasa", "english melayu"), Found("system", "Default launcher", "Launcher utama", "home"), Found("system", "Android settings", "Tetapan Android"))

/** Tells real system switches, the launcher's own choices, things waiting for a permission and things this tablet does not have apart. */
enum class SetKind { ANDROID, OWN, PERMIT, NONE }
private fun SetKind.word() = when (this) { SetKind.ANDROID -> say("Android setting", "Tetapan Android"); SetKind.OWN -> "CinematicOS"; SetKind.PERMIT -> say("Needs permission", "Perlu izin"); SetKind.NONE -> say("Not on this tablet", "Tiada pada tablet ini") }
private fun SetKind.color() = when (this) { SetKind.ANDROID -> Color(0xFF4E8FD9); SetKind.OWN -> Color(0xFF8B93A5); SetKind.PERMIT -> Color(0xFFD0913A); SetKind.NONE -> Color(0xFF6B7280) }

/** A pane of settings that belong together. */
@Composable
fun SetGroup(title: String = "", kind: SetKind? = null, note: String = "", content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
    if (title.isNotEmpty() || kind != null) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        if (kind != null) KindTag(kind)
    }
    val shape = RoundedCornerShape(Radius.large)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .065f)).border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .03f))), shape).padding(6.dp), content = content)
    if (note.isNotEmpty()) Text(note, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .66f), style = MaterialTheme.typography.bodySmall)
}
@Composable
fun KindTag(kind: SetKind) = Row(Modifier.clip(CircleShape).background(kind.color().copy(alpha = .2f)).padding(horizontal = 10.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Box(Modifier.size(6.dp).background(kind.color(), CircleShape)); Text(kind.word(), maxLines = 1, style = MaterialTheme.typography.labelSmall)
}
/** A value that can only be read. */
@Composable
fun SetValue(name: String, value: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(16.dp)) {
    Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f)); Text(value, Modifier.weight(1f), fontWeight = FontWeight.Medium)
}
/** A slider that shows its number while it moves and saves when the finger lifts. */
@Composable
fun SetSlider(title: String, value: Int, range: IntRange, unit: String = "%", save: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
    var at by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(title, style = MaterialTheme.typography.titleMedium); Text("${Math.round(at)}$unit", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
    Slider(at, { at = it }, Modifier.semantics { contentDescription = title }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { save(Math.round(at)) },
        colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = .16f)))
}

/**
 * CinematicOS Settings. A sidebar with a search field on the left and the page on the right; on a narrow screen the sidebar is a page of its own.
 * [page] "main" is the start. Every older settings page is a page below one of the categories.
 */
@Composable
fun SettingsApp(page: String, screen: ImageBitmap?, first: String?, go: (String) -> Unit, close: () -> Unit, content: @Composable ColumnScope.(String) -> Unit) {
    val moves = LocalMoves.current
    var query by rememberSaveable { mutableStateOf("") }
    val dark = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(dark).clickable(remember { MutableInteractionSource() }, null) {}) {
        // The blurred launcher shines faintly through, so it feels like glass and not like another app
        if (screen != null) Image(screen, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, alpha = .5f)
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(LocalThemeTop.current.copy(alpha = .5f), dark.copy(alpha = .82f), dark.copy(alpha = .9f)))))
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).imePadding()) {
            val two = maxWidth >= 720.dp
            val barWidth = if (maxWidth > 1000.dp) 330.dp else 270.dp
            // On a wide screen the first category is open from the start
            val shown = if (two && page == "main") SET_CATEGORIES[0].id else page
            fun back() { val up = if (page == first) null else parentPage(page); if (query.isNotEmpty()) query = "" else if (up != null) go(up) else if (!two && page != "main" && page != first) go("main") else close() }
            BackHandler { back() }
            // The keyboard leaves with the search, so the page found is in full view
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                if (two || page == "main") SideBar(categoryOf(shown), two, query, { query = it }, close, if (two) Modifier.width(barWidth) else Modifier.weight(1f)) { focus.clearFocus(); query = ""; go(it) }
                if (two) Spacer(Modifier.width(22.dp))
                if (two || page != "main") Column(Modifier.weight(1f).fillMaxHeight().padding(top = 22.dp)) {
                    val searching = query.isNotBlank()
                    Row(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        if (!searching && (parentPage(shown) != null || !two)) IconButton({ back() }, Modifier.semantics { contentDescription = say("Back", "Kembali") }) { LineIcon("left") }
                        Text(if (searching) say("Search results", "Hasil carian") else pageName(shown), Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium)
                        IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
                    }
                    if (searching) Results(query.trim(), true) { focus.clearFocus(); query = ""; go(it) }
                    else AnimatedContent(shown, Modifier.fillMaxSize(), transitionSpec = { moves.page(parentPage(targetState) == initialState || parentPage(initialState) == null) }, label = "settings page") { p ->
                        Column(Modifier.fillMaxSize().smoothScroll().widthIn(max = 820.dp).padding(bottom = 40.dp)) { content(p) }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SideBar(chosen: String, two: Boolean, query: String, search: (String) -> Unit, close: () -> Unit, modifier: Modifier, go: (String) -> Unit) = Column(modifier.fillMaxHeight().padding(top = 22.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(tr("Settings"), style = MaterialTheme.typography.headlineMedium)
        if (!two) IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
    }
    val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(Radius.medium)).background(ink.copy(alpha = .09f)).padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        LineIcon("search", ink.copy(alpha = .7f), 18.dp)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(say("Search settings", "Cari tetapan"), color = ink.copy(alpha = .6f))
            BasicTextField(query, search, Modifier.fillMaxWidth().semantics { contentDescription = say("Search settings", "Cari tetapan") }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary))
        }
        if (query.isNotEmpty()) Box(Modifier.size(30.dp).clip(CircleShape).clickable { search("") }.semantics { contentDescription = say("Clear search", "Kosongkan carian") }, Alignment.Center) { LineIcon("close", size = 14.dp) }
    }
    Column(Modifier.weight(1f).smoothScroll().padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(2.dp)) {
        if (!two && query.isNotBlank()) Results(query.trim(), false, go) else SET_CATEGORIES.forEach { c ->
            val on = two && c.id == chosen && query.isBlank()
            val back by animateColorAsState(if (on) MaterialTheme.colorScheme.primary.copy(alpha = .2f) else Color.Transparent, LocalMoves.current.quick(), label = "chosen")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.medium)).background(back).clickable { go(c.id) }.padding(horizontal = 10.dp, vertical = 9.dp * (LocalSys.current.space / 100f)), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(c.color), Alignment.Center) { LineIcon(c.icon, Color.White, 20.dp) }
                Column {
                    Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(c.note, color = ink.copy(alpha = .62f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Results(query: String, scroll: Boolean, go: (String) -> Unit) {
    val found = remember(query, malay) { INDEX.filter { it.fits(query) } }
    Column(if (scroll) Modifier.widthIn(max = 820.dp).smoothScroll() else Modifier) {
        if (found.isEmpty()) Text(say("No setting matches \"$query\".", "Tiada tetapan sepadan dengan \"$query\"."), Modifier.padding(14.dp))
        else SetGroup { found.forEach { f -> val c = SET_CATEGORIES.first { it.id == categoryOf(f.page) }; PanelRow(f.name, c.name + if (c.id == f.page) "" else " · " + pageName(f.page), c.icon, c.color) { go(f.page) } } }
    }
}
