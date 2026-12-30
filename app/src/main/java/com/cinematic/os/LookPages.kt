package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The pages that decide how CinematicOS looks and moves, and the boards of tiles. */

private val round = RoundedCornerShape(30.dp)
/** A tile of a board. */
@Composable
fun Tile2(modifier: Modifier, on: Boolean = false, name: String = "", click: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) { val t = tintOf(Tone.FOLLOW); val shape = RoundedCornerShape(if (LocalLook.current.classic) 20.dp else 30.dp)
    Box((if (on) modifier.clip(shape).background(Brush.linearGradient(listOf(t.strong.copy(alpha = .86f), t.deep.copy(alpha = .82f)))) else modifier.crystal(30.dp, sheen = true)).then(if (click != null) Modifier.clickable(onClick = click) else Modifier).semantics(mergeDescendants = true) { if (name.isNotEmpty()) contentDescription = name }, Alignment.Center, content = content) }
@Composable
fun IconTile(modifier: Modifier, icon: String, name: String, note: String = "", on: Boolean = false, click: () -> Unit) = Tile2(modifier, on, click = click) { val ink = if (on) Color.White else tintOf(Tone.FOLLOW).ink
    Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { ModIcon(icon, 27.dp, ink); Column(horizontalAlignment = Alignment.CenterHorizontally) { Say(name, 16, ink); if (note.isNotEmpty()) Say(note, 13, ink.copy(alpha = .74f)) } } }
@Composable
private fun Board(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), Arrangement.spacedBy(14.dp), content = content)
/** A tall picture tile beside two smaller ones; below each other on a narrow page. */
@Composable
private fun Top(picture: @Composable (Modifier) -> Unit, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth > 520.dp) Row(Modifier.height(336.dp), Arrangement.spacedBy(14.dp)) { Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) { first(Modifier.fillMaxWidth().height(118.dp)); second(Modifier.fillMaxWidth().weight(1f)) }; picture(Modifier.weight(1f).fillMaxHeight()) }
    else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { first(Modifier.fillMaxWidth().height(110.dp)); picture(Modifier.fillMaxWidth().height(260.dp)); second(Modifier.fillMaxWidth().height(204.dp)) } }
private val lit = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color(0xB3000000), blurRadius = 10f))
@Composable
private fun Over(text: String, modifier: Modifier) = Text(text, modifier, Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, style = MaterialTheme.typography.titleSmall.merge(lit))
@Composable
private fun WallTile(id: String, name: String, modifier: Modifier, click: () -> Unit, below: @Composable ColumnScope.() -> Unit) = Tile2(modifier) { Column(Modifier.fillMaxSize().padding(12.dp), Arrangement.spacedBy(12.dp)) {
    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = click), Alignment.Center) { PaperPicture(id, small = true); Over(name, Modifier) }; below() } }
@Composable
private fun <T> Small(all: List<Pair<T, String>>, now: T, pick: (T) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val t = tintOf(Tone.FOLLOW)
    all.forEach { (v, n) -> val on = v == now; Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Color.White.copy(alpha = if (t.light) .95f else .88f) else t.ink.copy(alpha = .13f)).clickable { pick(v) }.semantics { selected = on }, Alignment.Center) { Say(n, 13, if (on) Color(0xFF141824) else t.ink) } } }

private fun ownPath(id: String) = id.startsWith("own:")
/** A picture of the person's own, kept readable after a restart. */
@Composable
private fun rememberPicker(done: (String) -> Unit): () -> Unit { val c = LocalContext.current; val now by rememberUpdatedState(done)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; now("own:$uri") } }; return { pick.launch(arrayOf("image/*")) } }

@Composable
fun StudioPage(h: SetHost, lock: LockConfig, editLock: () -> Unit, widgets: () -> Unit) { val look = LocalLook.current; val s = Climate.state; val t = tintOf(Tone.FOLLOW)
    Board {
        Top({ m -> Tile2(m, name = say("Lock screen", "Skrin kunci"), click = { h.go("lockscreen") }) { LockMini(lock.look, lock.picture, Modifier.fillMaxSize()); Over(say("Lock screen", "Skrin kunci"), Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) } },
            { m -> Tile2(m, click = { h.go("appearance") }) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Say(say("Appearance", "Penampilan"), 16, t.ink); Row(horizontalArrangement = Arrangement.spacedBy((-11).dp)) { listOf(lerp(t.accent, Color.White, .6f), t.accent, t.strong, t.deep).forEach { Box(Modifier.size(42.dp).clip(CircleShape).background(it).border(1.2.dp, Color(0x8CFFFFFF), CircleShape)) } } } } },
            { m -> WallTile(look.wall, say("Wallpapers", "Kertas dinding"), m, { h.go("wallpapers") }) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Triple("icons", say("Icons", "Ikon"), "look"), Triple("glass", say("Glass", "Kaca"), "appearance"), Triple("lock", say("Clock fonts", "Font jam"), "")).forEach { (i, n, page) -> Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(14.dp)).background(t.ink.copy(alpha = .13f)).clickable { if (page.isEmpty()) editLock() else h.go(page) }.semantics { contentDescription = n }, Alignment.Center) { ModIcon(i, 22.dp, t.ink) } } } } })
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Tile2(Modifier.weight(1f).height(84.dp), click = { h.go("cc") }) { Say("Control Center", 16, t.ink) }; Tile2(Modifier.weight(1f).height(84.dp), click = { h.go("island") }) { Say("Live Island", 16, t.ink) } }
        Tile2(Modifier.fillMaxWidth().height(96.dp), click = widgets) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { Say("Widgets", 16, t.ink); val now = rememberTime(); Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF06070C)).padding(horizontal = 30.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Say("%02d:%02d".format(now.hour, now.minute), 24, Color.White, weight = FontWeight.SemiBold); Say("${now.dayOfMonth}/${now.monthValue}", 15, Color(0xB3FFFFFF)) } } }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { IconTile(Modifier.weight(1f).height(118.dp), "icons", say("Home and icons", "Utama dan ikon")) { h.go("look") }; IconTile(Modifier.weight(1f).height(118.dp), "star4", say("Motion", "Gerakan")) { h.go("motion") }; IconTile(Modifier.weight(1f).height(118.dp), modeIcon(s.mode), "Aircond", if (s.on) "${s.degrees}°" else say("Off", "Tutup")) { h.go("climate") } }
    }
}

/** Two themes, light or dark, the glass and its parts, with a small picture of the result that changes with every setting. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearancePage(h: SetHost) { val l = LocalLook.current; val t = tintOf(Tone.FOLLOW); val own = l.skin == Skin.ORIGINAL
    Sample(l)
    // An OS theme brings its own colours, glass and shadow; what it decides itself is not offered here as if it still did something
    if (!own) SetGroup(l.skin.title, SetKind.OWN, say("This theme sets colours, glass and shadow itself. Yours come back with CinematicOS Original.", "Tema ini menetapkan warna, kaca dan bayang sendiri. Pilihan awak kembali dengan CinematicOS Original.")) { PanelRow(say("OS theme", "Tema OS"), l.skin.title) { h.go("ostheme") } }
    if (own) {
    SetGroup(say("Theme", "Tema"), SetKind.OWN, say("Everything works the same in both. The change is immediate and stays after a restart.", "Semua fungsi sama dalam kedua-duanya. Ia bertukar serta-merta dan kekal selepas restart.")) {
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) { listOf(Style.GLASS to "Liquid Glass", Style.CLASSIC to say("Classic Theme", "Tema Klasik")).forEach { (v, n) -> val on = l.style == v; val shape = RoundedCornerShape(20.dp)
            Row(Modifier.weight(1f).clip(shape).background(t.ink.copy(alpha = .08f)).then(if (on) Modifier.border(2.5.dp, t.accent, shape) else Modifier).clickable { h.glass(l.copy(style = v)) }.padding(12.dp).semantics(mergeDescendants = true) { selected = on; role = Role.RadioButton }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Box(Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(14.dp))) { if (v == Style.GLASS) { PaperPicture("silk", small = true); Box(Modifier.padding(10.dp).fillMaxHeight().width(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x59FFFFFF)).border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(8.dp))) } else { val c = SCHEMES[l.scheme].of(t.light); Box(Modifier.fillMaxSize().background(Color(c[0] or (0xFF shl 24)))); Box(Modifier.padding(10.dp).fillMaxHeight().width(30.dp).clip(RoundedCornerShape(6.dp)).background(Color(c[1] or (0xFF shl 24))).border(1.dp, Color(c[2] or (0xFF shl 24)), RoundedCornerShape(6.dp))) } }
                Say(n, 16, t.ink) } } }
        PanelChoice(say("Light or dark", "Cerah atau gelap"), listOf(say("As the colours", "Ikut warna"), say("As the tablet", "Ikut tablet"), say("Dark", "Gelap"), say("Light", "Cerah"), say("By clock, 7 to 19", "Ikut jam, 7 hingga 19")), l.shade.ordinal) { h.glass(l.copy(shade = Shade.entries[it])) }
        if (l.classic) PanelChoice(say("Colours of Classic", "Warna Klasik"), SCHEMES.map { it.name }, l.scheme) { h.glass(l.copy(scheme = it)) }
    }
    SetGroup(say("Accent", "Aksen"), SetKind.OWN) { Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
        PanelChoice(say("Colour theme", "Tema warna"), themes.map { it.name }, h.prefs.theme) { h.set(THEME, it); h.glass(l.copy(accent = 0)) }
        Colours(listOf(0) + ACCENTS.map { it.toInt() }, l.accent) { h.glass(l.copy(accent = it)) } } }
    if (!l.classic) SetGroup(say("Glass", "Kaca"), SetKind.OWN) {
        PanelChoice(say("Kind", "Jenis"), listOf("Frosted Glass", "Clear Glass", "Tinted Glass"), l.kind.ordinal) { h.glass(l.copy(kind = GlassKind.entries[it])) }
        SetSlider(say("Wallpaper comes through", "Kertas dinding menembusi"), l.through, 0..100) { h.glass(l.copy(through = it)) }
        if (l.kind != GlassKind.CLEAR) SetSlider(say("Background blur", "Kabur latar"), l.blur, 0..100) { h.glass(l.copy(blur = it)) }
        SetSlider(say("Panel opacity", "Kelegapan panel"), l.body, 0..100) { h.glass(l.copy(body = it)) }
        SetSlider(say("Light on the edge", "Cahaya di tepi"), l.shine, 0..100) { h.glass(l.copy(shine = it)) }
    }
    }
    SetGroup(say("Shape", "Bentuk"), SetKind.OWN) { val sys = LocalSys.current
        SetSlider(say("Corner radius", "Bucu bulat"), sys.radius, 50..150) { h.sys(sys.copy(radius = it)) }; if (own) SetSlider(say("Shadow", "Bayang"), l.shadow, 0..100) { h.glass(l.copy(shadow = it)) } }
    SetGroup(say("Words and movement", "Tulisan dan gerakan"), SetKind.OWN) {
        SetSlider(say("Text size", "Saiz tulisan"), l.words, 80..130) { h.glass(l.copy(words = it)) }
        SetSlider(say("Animation speed", "Kelajuan animasi"), l.speed, 50..200) { h.glass(l.copy(speed = it)) }
        val sys = LocalSys.current; PanelSwitch(say("Reduce motion", "Kurangkan gerakan"), say("Panels only fade, the background stands still", "Panel hanya pudar, latar tidak bergerak"), sys.motion == Moving.REDUCED || sys.motion == Moving.OFF) { on -> h.sys(sys.copy(motion = if (on) Moving.REDUCED else Moving.FULL)); h.glass(l.copy(live = if (on) 0 else 1)) }
    }
    SetGroup { PanelRow(say("Back to the first look", "Kembali ke rupa asal"), say("Only this page", "Halaman ini sahaja"), "restore", end = { LineIcon("restore", t.soft, 18.dp) }) { val m = l.plain(); h.glass(GlassLook(wall = m.wall, home = m.home, row = m.row, top = m.top, touch = m.touch, live = m.live, fade = m.fade, open = m.open, load = m.load, song = m.song, duo = m.duo, skin = m.skin, skins = m.skins)) } }
}
private fun own9(l: GlassLook) = l.skin == Skin.ORIGINAL
@Composable
private fun Sample(l: GlassLook) = Box(Modifier.fillMaxWidth().padding(bottom = 18.dp).height(190.dp).clip(round), Alignment.Center) { val t = tintOf(Tone.FOLLOW)
    if (l.classic) Box(Modifier.fillMaxSize().background(Color(SCHEMES[l.scheme].of(t.light)[0] or (0xFF shl 24)))) else PaperPicture(l.wall, small = true)
    Row(Modifier.crystal(32.dp).padding(start = 20.dp, end = 26.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Box(Modifier.size(50.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(t.strong, t.deep))), Alignment.Center) { ModIcon(if (l.classic || !own9(l)) "layers" else "glass", 26.dp, Color.White) }; Column { Say(if (!own9(l)) l.skin.title else if (l.classic) say("Classic Theme", "Tema Klasik") else "Liquid Glass", 17, t.ink, weight = FontWeight.SemiBold); Say(say("This is how panes look now", "Beginilah rupa panel sekarang"), 13, t.soft) } } }

@Composable
fun MotionPage(h: SetHost) { val l = LocalLook.current; val t = tintOf(Tone.FOLLOW)
    Board { Tile2(Modifier.fillMaxWidth().height(170.dp), click = {}) { Say(say("Press anywhere here to feel it", "Tekan di mana-mana di sini untuk rasa"), 17, t.ink) }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { val m = Modifier.weight(1f).height(118.dp); fun yes(b: Boolean) = if (b) say("On", "Hidup") else say("Off", "Tutup")
            IconTile(m, "feel", say("Touch light", "Cahaya sentuhan"), yes(l.touch), l.touch) { h.glass(l.copy(touch = !l.touch)) }; IconTile(m, "star4", say("Living background", "Latar bergerak"), when (l.live) { 0 -> yes(false); 1 -> say("Calm", "Tenang"); else -> say("Lively", "Rancak") }, l.live > 0) { h.glass(l.copy(live = (l.live + 1) % 3)) }; IconTile(m, "layers", say("Fading edges", "Tepi pudar"), yes(l.fade), l.fade) { h.glass(l.copy(fade = !l.fade)) } } }
    WaysGroup(l) { h.glass(it) }
    SetGroup(say("Opening an app", "Membuka app"), SetKind.OWN, say("The light runs while the app loads behind it. Android does not tell when an app is ready, so it has a fixed length. HarmonyOS may use its own movement instead.", "Cahaya dimainkan semasa app dimuat di belakangnya. Android tidak beritahu bila app siap, jadi tempohnya tetap. HarmonyOS mungkin guna gerakannya sendiri.")) {
        PanelChoice(say("Movement", "Gerakan"), listOf(say("Water drop", "Titisan air"), say("Off", "Tutup")), if (l.open) 0 else 1) { h.glass(l.copy(open = it == 0)) }
        if (l.open) PanelChoice(say("Light while it loads", "Cahaya semasa loading"), listOf(say("Heavy apps", "App berat"), say("All apps", "Semua app"), say("Off", "Tutup")), listOf(1, 2, 0).indexOf(l.load)) { h.glass(l.copy(load = listOf(1, 2, 0)[it])) }
        if (l.open) { val c = LocalContext.current; var ready by remember { mutableStateOf(EdgeGuard.ready) }; WhileVisible(Unit) { while (true) { ready = EdgeGuard.ready; kotlinx.coroutines.delay(1500) } }
            PanelRow(say("Instead of the tablet's own movement", "Gantikan animasi asal tablet"), if (ready) say("On. The drop lies over the app while it opens", "Hidup. Titisan berada di atas app semasa ia dibuka") else say("Needs CinematicOS in Accessibility. It cannot read your screen", "Perlu CinematicOS dalam Kebolehcapaian. Ia tidak boleh membaca skrin awak"), end = { LineIcon(if (ready) "check" else "open", t.soft, 18.dp) }) { runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } } } }
    SetGroup(say("Waves in the wallpaper", "Riak air pada kertas dinding"), SetKind.OWN, say("Every press bends the picture behind like water. Icons and words are never bent. It rests with reduced motion and in battery saver.", "Setiap sentuhan membengkokkan gambar di belakang seperti air. Ikon dan tulisan tidak dibengkokkan. Ia berhenti bila gerakan dikurangkan dan dalam penjimat bateri.")) { val k = h.kit; PanelSwitch(say("As the theme", "Ikut tema"), "${rippleOf(l.skin)}%", k.ripple < 0) { h.kit(k.copy(ripple = if (it) -1 else rippleOf(l.skin))) }; if (k.ripple >= 0) SetSlider(say("Strength", "Kekuatan"), k.ripple, 0..150) { h.kit(k.copy(ripple = it)) } }
    SetGroup(say("Tilt", "Condong"), SetKind.OWN) { PanelChoice(say("Pictures follow the tablet", "Gambar ikut tablet"), listOf(say("Soft", "Lembut"), say("Strong", "Kuat"), say("Off", "Tutup")), listOf(1, 2, 0).indexOf(l.tilt)) { h.glass(l.copy(tilt = listOf(1, 2, 0)[it])) } }
    SetGroup(say("Next song", "Lagu seterusnya"), SetKind.OWN) { PanelChoice(say("Movement", "Gerakan"), listOf(say("Water drop", "Titisan air"), say("Off", "Tutup")), if (l.song) 0 else 1) { h.glass(l.copy(song = it == 0)) } }
    SetGroup(say("Speed", "Kelajuan"), SetKind.OWN) { SetSlider(say("Animation speed", "Kelajuan animasi"), l.speed, 50..200) { h.glass(l.copy(speed = it)) }; PanelRow(say("Touch effects", "Kesan sentuhan"), say("Ripple, particles, light", "Riak, zarah, cahaya")) { h.go("touch") } }
    val sys = LocalSys.current; val usage = LocalContext.current.let { c -> var ok by remember { mutableStateOf(hasUsageAccess(c)) }; WhileVisible(Unit) { ok = hasUsageAccess(c) }; ok }; val here = LocalContext.current
    SetGroup(say("Recent apps", "App terkini"), SetKind.OWN, say("Cards of CinematicOS itself. Android gives an ordinary app no pictures of other apps and does not let it close them, so a card only leads to its app. HarmonyOS does not let its own list be removed; it may be seen for a moment.", "Kad milik CinematicOS sendiri. Android tidak beri gambar app lain dan tidak benarkan app biasa menutupnya, jadi kad hanya membuka app itu. HarmonyOS tidak benarkan senarai asalnya dibuang; ia mungkin nampak sekelip.")) {
        PanelSwitch(say("Instead of the tablet's own", "Gantikan app terkini tablet"), say("Swipe up once: Home. Swipe up and hold: the cards of CinematicOS, over the tablet's list as soon as it appears", "Swipe ke atas sekali: Home. Swipe dan tahan: kad CinematicOS, menutup senarai tablet sebaik ia muncul"), sys.recents) { h.sys(sys.copy(recents = it)) }
        if (sys.recents) { var ready by remember { mutableStateOf(EdgeGuard.ready) }; var sec by remember { mutableIntStateOf(0) }; WhileVisible(Unit) { while (true) { ready = EdgeGuard.ready; sec = ((Recents.learning - android.os.SystemClock.uptimeMillis()) / 1000).toInt().coerceAtLeast(0); kotlinx.coroutines.delay(1000) } }
            if (!ready) PanelLink(say("Needs CinematicOS in Accessibility", "Perlu CinematicOS dalam Kebolehcapaian"), say("Android only lets such a service notice the tablet's list. It cannot read your screen", "Android hanya benarkan servis ini mengesan senarai tablet. Ia tidak boleh membaca skrin awak")) { runCatching { here.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
            else PanelRow(say("Does it not come up? Teach it", "Tak keluar? Ajar tablet ini"), if (sec > 0) say("Now swipe up and hold ($sec s)", "Sekarang swipe ke atas dan tahan ($sec s)") else Recents.taught(here).let { t -> if (t.isEmpty()) say("Press, then open the tablet's recent apps within 15 seconds", "Tekan, kemudian buka app terkini tablet dalam 15 saat") else say("Learned: ", "Dipelajari: ") + t.substringAfterLast('.') }) { Recents.learn(here); sec = 15 } }
        if (!usage) PanelLink(say("Apps opened elsewhere", "App yang dibuka dari tempat lain"), say("Allow usage access to see them too", "Benarkan akses penggunaan untuk melihatnya juga")) { runCatching { here.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
    }
    SetGroup(say("To save battery", "Untuk jimat bateri")) { SetValue(say("The background stands still", "Latar berhenti"), say("In battery saver, behind other apps, and with reduced motion", "Dalam penjimat bateri, di belakang app lain, dan dengan gerakan dikurangkan")) }
}

@Composable
fun WallpaperPage(h: SetHost) { val l = LocalLook.current; WallpaperCollections(h); val kit = h.kit; val t9 = tintOf(Tone.FOLLOW)
    SetGroup(say("Atmosphere", "Studio suasana gambar"), SetKind.OWN, say("Light over the wallpaper of this theme. The glass takes it too.", "Cahaya di atas kertas dinding tema ini. Kaca pun ikut sama.")) { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) { (0..5).forEach { m -> val on = kit.mood == m
            Column(Modifier.width(132.dp).clip(RoundedCornerShape(20.dp)).then(if (on) Modifier.border(2.5.dp, t9.accent, RoundedCornerShape(20.dp)) else Modifier).clickable { h.kit(kit.copy(mood = m)) }.semantics(mergeDescendants = true) { selected = on }.padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(15.dp))) { PaperPicture(l.wall, small = true); Canvas(Modifier.fillMaxSize()) { moodOver(m) } }; Say(moodName(m), 13, t9.ink) } } }
        PanelChoice(say("Changes by itself", "Tukar sendiri"), listOf(say("Never", "Tidak"), say("Every day", "Setiap hari"), say("Day and night", "Siang dan malam"), say("When the screen is opened", "Setiap kali skrin dibuka")), kit.turn) { h.kit(kit.copy(turn = it)) }
        if (l.wall.startsWith("hill_")) { PanelSwitch(say("Clock behind the hills", "Jam di belakang bukit"), say("On the Normal Home, in place of its own clock", "Di Home Normal, menggantikan jam biasa"), kit.far) { h.kit(kit.copy(far = it, clock = if (it) false else kit.clock)) }; SetSlider(say("Depth", "Kedalaman"), kit.depth, 0..100) { h.kit(kit.copy(depth = it)) } }
        PanelRow(say("Theme colour from this picture", "Warna tema dari gambar ini"), "") { h.go("hue") } }
    SetGroup(say("Hills in layers", "Bukit berlapis"), SetKind.OWN, say("Each layer moves by its distance when the tablet is tilted.", "Setiap lapisan bergerak ikut jaraknya bila tablet dicondongkan.")) { WallChoice(l.wall, null, HILL_PAPERS) { h.glass(l.copy(wall = it)) }; Spacer(Modifier.height(10.dp)) }
     val c = LocalContext.current; fun own() { if (Helpers.now.room) Helpers.save(c, Helpers.now.copy(room = false)) }; val first = rememberPicker { own(); h.glass(l.copy(home = it)) }; val second = rememberPicker { h.glass(l.copy(wall = it)) }
    listOf(Triple(say("Behind Home", "Di belakang Utama"), l.home, first) to { id: String -> own(); l.copy(home = id) }, Triple(say("Behind Apps, Gaming and Settings", "Di belakang Apps, Gaming dan Tetapan"), l.wall, second) to { id: String -> l.copy(wall = id) }).forEach { (a, next) -> val (name, now, own) = a
        SetGroup(name, SetKind.OWN) { Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(200.dp).clip(RoundedCornerShape(24.dp))) { PaperPicture(now) }; val t = tintOf(Tone.FOLLOW)
            Say(say("Bedrooms", "Bilik tidur"), 14, t.soft, Modifier.padding(start = 4.dp, bottom = 8.dp)); WallChoice(now, null, PAPERS.filter { isRoom(it.id) }) { h.glass(next(it)) }
            Say(say("Other pictures", "Gambar lain"), 14, t.soft, Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp)); WallChoice(now, own, PAPERS.filter { !isRoom(it.id) }) { h.glass(next(it)) }; Spacer(Modifier.height(10.dp)) } }
    SetGroup(say("More pictures", "Gambar lain"), null, say("Save a picture from any app or website to the tablet, then choose it here with \"Your picture\". Only pictures that may be shared come with CinematicOS.", "Simpan gambar dari mana-mana app atau laman web ke tablet, kemudian pilih di sini dengan \"Gambar awak\". CinematicOS hanya bawa gambar yang boleh dikongsi.")) {
        SetValue(say("With CinematicOS", "Bersama CinematicOS"), say("${PAPERS.size} wallpapers. Bedrooms 3840 wide, the others 2560 by 1600", "${PAPERS.size} kertas dinding. Bilik tidur 3840 lebar, yang lain 2560 x 1600")) } }

/** The board above the settings of the lock screen. */
@Composable
fun LockTiles(k: LockConfig, save: (LockConfig) -> Unit, edit: () -> Unit) { val t = tintOf(Tone.FOLLOW); val can = paper(k.look.paper)?.front == true
    Board {
        Top({ m -> Tile2(m, name = say("Open the editor", "Buka penyunting"), click = edit) { LockMini(k.look, k.picture, Modifier.fillMaxSize()); Over(say("Edit", "Ubah"), Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) } },
            { m -> Tile2(m, click = edit) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { Say(say("Clock", "Jam"), 14, t.soft); Text(clockName(k.look.clock), color = t.ink, fontFamily = rememberFont(k.look.font, 600), style = MaterialTheme.typography.headlineMedium) } } },
            { m -> WallTile(k.look.paper.let { if (it == "own") "own:" + k.picture else it }, paper(k.look.paper)?.name ?: say("Your picture", "Gambar awak"), m, edit) { Small(listOf(0 to say("Same", "Sama"), 1 to "Frosted", 2 to "Clear", 3 to "Tinted"), k.glass) { save(k.copy(glass = it)) } } })
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { IconTile(Modifier.weight(1f).height(110.dp), "layers", say("Depth", "Kedalaman"), if (!can) say("Not for this wallpaper", "Bukan untuk gambar ini") else if (k.look.depth) say("On", "Hidup") else say("Off", "Tutup"), can && k.look.depth) { if (can) save(k.copy(look = k.look.copy(depth = !k.look.depth))) }
            IconTile(Modifier.weight(1f).height(110.dp), "star4", say("Moving wallpaper", "Kertas dinding bergerak"), if (k.moves) say("Slow", "Perlahan") else say("Still", "Diam"), k.moves) { save(k.copy(moves = !k.moves)) } }
    } }
/** The board above the settings of the aircond. */
@Composable
fun ClimateTiles(home: () -> Unit) { val s = Climate.state; val t = tintOf(Tone.FOLLOW); val c = ClimateLink.config
    Board {
        Top({ m -> Tile2(m, name = say("Bedroom", "Bilik tidur"), click = home) { PaperPicture(LocalLook.current.bed.takeIf(::isRoom) ?: "room", small = true); Box(Modifier.fillMaxSize().background(Color(0x33000000))); Over(say("Bedroom", "Bilik tidur"), Modifier.align(Alignment.TopCenter).padding(top = 18.dp)); Row { Degrees(s.degrees, 84, Color.White); Say("°", 40, Color.White) }; Over(if (s.on) modeName(s.mode) + ", " + s.fan.label else say("Off", "Tutup"), Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) } },
            { m -> Tile2(m, click = { ClimateLink.picking = true }) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { Say(c.label.ifEmpty { say("No app yet", "Belum ada app") }, 16, t.ink); ClimateChip(t) } } },
            { m -> Tile2(m) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { listOf((if (s.roomNow == AcState.NONE) "–" else "${s.roomNow}°") to say("Room now", "Bilik sekarang"), (if (s.damp <= 0) "–" else "${s.damp}%") to say("Humidity", "Kelembapan")).forEach { (a, b) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Say(a, 46, t.ink); Say(b, 14, t.soft) } } } } })
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { IconTile(Modifier.weight(1f).height(110.dp), "wifi", say("Test connection", "Uji sambungan"), ClimateLink.status) { ClimateLink.sync() }; IconTile(Modifier.weight(1f).height(110.dp), "restore", say("Connect by itself", "Sambung sendiri"), if (c.auto) say("On", "Hidup") else say("Off", "Tutup"), c.auto) { ClimateLink.settings(c.copy(auto = !c.auto)) } }
    } }

/** The four collections. The one of the theme that is on comes first; a press puts the picture behind the Normal Home, the Apps and the settings of this theme. */
@Composable
private fun WallpaperCollections(h: SetHost) { val l = LocalLook.current; val t = tintOf(Tone.FOLLOW)
    SetGroup(say("Collections", "Koleksi"), SetKind.OWN, say("Each theme remembers its own wallpaper and changes to it by itself. Drawn by CinematicOS, sharp on every screen and without internet.", "Setiap tema ingat kertas dindingnya sendiri dan bertukar dengan sendiri. Dilukis oleh CinematicOS, tajam di semua skrin dan tanpa internet.")) {
        (listOf(l.skin) + (Skin.entries - l.skin)).forEach { s -> Say(s.title, 14, t.soft, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp)); WallChoice(l.wall, null, papersOf(s)) { h.glass(l.copy(wall = it)) } }; Spacer(Modifier.height(10.dp)) } }
