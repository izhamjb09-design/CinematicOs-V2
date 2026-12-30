package com.cinematic.os

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The icons of the theme that is on: which collection, their shape and size, and single icons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconStudioPage(h: SetHost) { val k = h.kit; val c = LocalContext.current; val t = tintOf(Tone.FOLLOW); val skin = CinematicThemeEngine.now
    val packs by produceState<List<IconPacks.Pack>>(emptyList()) { value = withContext(Dispatchers.IO) { IconPacks.installed(c) } }; var one by remember { mutableStateOf<App?>(null) }; var typed by remember { mutableStateOf("") }
    SetGroup(skin.title, SetKind.OWN) { val ex = remember(h.apps) { (h.apps.filter { signOf(it.real) != null }.distinctBy { signOf(it.real) }.take(4) + h.apps.filter { signOf(it.real) == null }.take(4)).take(8) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 14.dp), Arrangement.spacedBy(18.dp * (k.gap / 100f))) { ex.forEach { a -> Column(Modifier.width(78.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { NormalIcon(a, 56.dp * (k.size / 100f), k.tint); if (k.names) androidx.compose.material3.Text(a.name, color = t.ink, fontSize = 12.sp * (k.word / 100f), maxLines = 1, textAlign = TextAlign.Center) } } } }
    SetGroup(say("Collection", "Koleksi"), SetKind.OWN, say("The theme's collection draws the basic apps of the tablet anew. All other apps keep their own official sign on a tile of the theme. An app that a pack does not know keeps its own icon.", "Koleksi tema melukis semula app asas tablet. App lain kekal dengan logo rasminya di atas jubin tema. App yang tiada dalam pek kekal dengan ikonnya sendiri.")) {
        PanelChoice(say("Icons", "Ikon"), listOf(say("As the theme", "Ikut tema"), say("Original icons", "Ikon asal app")) + packs.map { it.name }, listOf(THEME_PACK, OWN_ICONS).plus(packs.map { it.pkg }).indexOf(k.pack).coerceAtLeast(0)) { h.kit(k.copy(pack = (listOf(THEME_PACK, OWN_ICONS) + packs.map { p -> p.pkg })[it])) }
        if (packs.isEmpty()) SetValue(say("Icon packs", "Pek ikon"), say("None installed. Packs made for Nova or ADW appear here", "Tiada dipasang. Pek untuk Nova atau ADW akan muncul di sini"))
        else if (k.pack != THEME_PACK && k.pack != OWN_ICONS) { val n by produceState(-1, k.pack, h.apps) { value = withContext(Dispatchers.IO) { IconPacks.count(c, k.pack, h.apps) } }; if (n >= 0) SetValue(say("Found in this pack", "Dijumpai dalam pek ini"), say("$n of ${h.apps.size} apps", "$n daripada ${h.apps.size} app")) }
        PanelChoice(say("Colour", "Warna"), listOf(say("Classic", "Klasik"), say("Light", "Cerah"), say("Dark", "Gelap"), say("Tinted", "Ikut aksen"), say("Glass", "Kaca"), say("Grey", "Kelabu")), k.tint) { h.kit(k.copy(tint = it)) } }
    SetGroup(say("Shape and size", "Bentuk dan saiz"), SetKind.OWN, say("Size, spacing and names count on the Normal Home and in its drawer.", "Saiz, jarak dan nama digunakan di Home Normal dan laci appnya.")) {
        PanelChoice(say("Shape", "Bentuk"), listOf(say("As the theme", "Ikut tema"), say("Circle", "Bulat"), say("Soft square", "Petak lembut"), say("Rounded", "Bucu bulat"), say("Square", "Petak")), k.form + 1) { h.kit(k.copy(form = it - 1)) }
        SetSlider(say("Icon size", "Saiz ikon"), k.size, 70..130) { h.kit(k.copy(size = it)) }; SetSlider(say("Spacing", "Jarak"), k.gap, 60..160) { h.kit(k.copy(gap = it)) }
        PanelSwitch(say("Names below the icons", "Nama di bawah ikon"), "", k.names) { h.kit(k.copy(names = it)) }; if (k.names) SetSlider(say("Size of the names", "Saiz nama"), k.word, 80..130) { h.kit(k.copy(word = it)) } }
    SetGroup(say("Single icons", "Ikon satu-satu"), SetKind.OWN, say("Press an app to change its icon. A changed icon counts everywhere in the launcher, for this theme.", "Tekan satu app untuk tukar ikonnya. Ikon yang ditukar digunakan di seluruh launcher, untuk tema ini.")) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(46.dp).clip(CircleShape).background(t.ink.copy(alpha = .08f)).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { LineIcon("search", t.soft, 18.dp); Box(Modifier.weight(1f)) { if (typed.isEmpty()) Say(tr("Search apps"), 15, t.soft); BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Search apps") }, textStyle = TextStyle(t.ink, 15.sp), singleLine = true, cursorBrush = SolidColor(t.ink)) } }
        val list = if (typed.isBlank()) h.apps else findApps(h.apps, typed)
        FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(12.dp)) { list.forEach { a -> key(a.pkg) { Column(Modifier.width(84.dp).clip(RoundedCornerShape(16.dp)).clickable { one = a }.padding(vertical = 6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box { NormalIcon(a, 50.dp, k.tint); if (a.pkg in k.own) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }; androidx.compose.material3.Text(a.name, color = t.ink, fontSize = 11.5.sp, maxLines = 1, textAlign = TextAlign.Center) } } } }
        if (k.own.isNotEmpty()) ResetRow(say("${k.own.size} changed icons go back", "${k.own.size} ikon yang ditukar kembali asal")) { h.kit(k.copy(own = emptyMap())) } }
    one?.let { a -> OneIcon(h, a, packs) { one = null } }
}

/** Choosing the icon of one app: a sign of the collection, one from a pack, a picture of the person, or its own. */
@Composable
private fun OneIcon(h: SetHost, a: App, packs: List<IconPacks.Pack>, close: () -> Unit) { val k = h.kit; val c = LocalContext.current; val t = tintOf(Tone.FOLLOW); val scope = rememberCoroutineScope(); var from by remember { mutableStateOf("") }; var typed by remember { mutableStateOf("") }
    fun set(v: String?) { h.kit(h.kit.with(a.pkg, v)); SoundEngine.play(Fx.SUCCESS); close() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) scope.launch { val f = withContext(Dispatchers.IO) { IconPacks.take(c, uri) }; if (f != null) set("file:$f") else { SoundEngine.play(Fx.ERROR); android.widget.Toast.makeText(c, say("That picture could not be read", "Gambar itu tidak dapat dibaca"), android.widget.Toast.LENGTH_SHORT).show() } } }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) { WindowSound()
        Column(Modifier.padding(16.dp).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(30.dp)).background(CinematicThemeEngine.menu(t.light)).padding(22.dp), Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { NormalIcon(a, 54.dp, k.tint); Say(a.name, 19, t.ink, Modifier.weight(1f), androidx.compose.ui.text.font.FontWeight.SemiBold); GlassChip(say("Close", "Tutup")) { close() } }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { GlassChip(say("Signs", "Tanda"), from.isEmpty()) { from = "" }; packs.forEach { p -> GlassChip(p.name, from == p.pkg) { from = p.pkg; typed = "" } }; GlassChip(say("Own picture", "Gambar sendiri"), icon = "plus") { pick.launch(arrayOf("image/*")) }; GlassChip(say("App's own icon", "Ikon asal app")) { set(OWN_ICONS) }; if (a.pkg in k.own) GlassChip(say("As the theme", "Ikut tema"), icon = "restore") { set(null) } }
            if (from.isEmpty()) LazyVerticalGrid(GridCells.Adaptive(66.dp), Modifier.weight(1f, false), verticalArrangement = Arrangement.spacedBy(12.dp), flingBehavior = rememberGlide()) { items(SIGNS.keys.toList(), key = { it }) { s -> Box(Modifier.clickable { set("sign:$s") }.semantics { contentDescription = s; selected = k.own[a.pkg] == "sign:$s" }, Alignment.Center) { SignIcon(s, 52.dp) } } }
            else { val all by produceState<List<String>?>(null, from) { value = withContext(Dispatchers.IO) { IconPacks.names(c, from) } }
                Box(Modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(t.ink.copy(alpha = .08f)).padding(horizontal = 18.dp), Alignment.CenterStart) { if (typed.isEmpty()) Say(say("Search in this pack", "Cari dalam pek ini"), 14, t.soft); BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(t.ink, 14.sp), singleLine = true, cursorBrush = SolidColor(t.ink)) }
                val list = remember(all, typed) { all.orEmpty().filter { typed.isBlank() || it.contains(typed.trim().replace(' ', '_'), true) } }
                LazyVerticalGrid(GridCells.Adaptive(66.dp), Modifier.weight(1f, false), verticalArrangement = Arrangement.spacedBy(12.dp), flingBehavior = rememberGlide()) { items(list, key = { it }) { n -> val b by produceState<ImageBitmap?>(IconPacks.peek("$from/$n"), n) { if (value == null) value = withContext(Dispatchers.IO) { IconPacks.drawable(c, from, n) } }
                    Box(Modifier.height(56.dp).clickable { set("pack:$from/$n") }.semantics { contentDescription = n }, Alignment.Center) { b?.let { Image(it, null, Modifier.size(50.dp)) } } } }
                if (all?.isEmpty() == true) Say(say("This pack has no list of its icons", "Pek ini tiada senarai ikon"), 14, t.soft) } } } }

/** The dock of the Normal Home, for the theme that is on. */
@Composable
fun DockPage(h: SetHost) { val k = h.kit; val tall = CinematicThemeEngine.now.let { it == Skin.ONEUI || it == Skin.NOTHING }
    SetGroup(CinematicThemeEngine.now.title, SetKind.OWN, say("At the side only on a wide screen. Apps are put into the dock by dragging them there.", "Di tepi hanya pada skrin lebar. App dimasukkan ke dok dengan mengheretnya ke situ.")) {
        PanelChoice(say("Place", "Kedudukan"), listOf(say("Below", "Bawah"), say("Left", "Kiri"), say("Right", "Kanan")), k.side) { h.kit(k.copy(side = it)) }
        SetSlider(say("Icon size", "Saiz ikon"), k.dockSize, 70..120) { h.kit(k.copy(dockSize = it)) }; SetSlider(say("Spacing", "Jarak"), k.dockGap, 50..180) { h.kit(k.copy(dockGap = it)) }
        PanelChoice(say("At most", "Paling banyak"), (4..DOCK_MOST).map { "$it " + say("icons", "ikon") }, k.most - 4) { h.kit(k.copy(most = it + 4)) }; PanelSwitch(say("Icons grow under the finger", "Ikon membesar di bawah jari"), say("While you slide along the dock", "Semasa jari diluncurkan di dok"), k.grow) { h.kit(k.copy(grow = it)) } }
    SetGroup(say("Ground", "Latar dok"), SetKind.OWN) { PanelSwitch(say("As the theme", "Ikut tema"), if (tall) say("No ground", "Tanpa latar") else say("Glass", "Kaca"), k.dockBody < 0) { h.kit(k.copy(dockBody = if (it) -1 else 40, dockRound = if (it) -1 else k.dockRound)) }
        if (k.dockBody >= 0) { SetSlider(say("Strength", "Kepekatan"), k.dockBody, 0..100) { h.kit(k.copy(dockBody = it)) }; PanelSwitch(say("Blur what lies behind", "Kaburkan belakang"), "", k.dockBlur) { h.kit(k.copy(dockBlur = it)) }; SetSlider(say("Corners", "Bucu"), if (k.dockRound < 0) 86 else k.dockRound, 0..100) { h.kit(k.copy(dockRound = it)) } } }
    SetGroup { ResetRow(say("The dock of this theme as at first. Its apps stay", "Dok tema ini seperti asal. Appnya kekal")) { val f = Kit.first(CinematicThemeEngine.now); h.kit(k.copy(side = 0, dockSize = 100, dockGap = 100, dockRound = -1, dockBody = -1, dockBlur = true, most = f.most)) } }
}

/** The looks of all four themes as a file, to keep or to give to another tablet. */
@Composable
internal fun ThemeFile() { val c = LocalContext.current.applicationContext; val scope = rememberCoroutineScope()
    fun told(ok: Boolean, good: String) { SoundEngine.play(if (ok) Fx.SUCCESS else Fx.ERROR); android.widget.Toast.makeText(c, if (ok) good else say("That file could not be used", "Fail itu tidak dapat digunakan"), android.widget.Toast.LENGTH_SHORT).show() }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) scope.launch { told(runCatching { c.writeTheme(u) }.isSuccess, say("Theme saved", "Tema disimpan")) } }
    val get = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { told(runCatching { c.readTheme(u) }.isSuccess, say("Theme taken over", "Tema digunakan")) } }
    PanelRow(say("Save the themes as a file", "Eksport tema ke fail"), say("Wallpaper, icons, dock, sounds. Own pictures stay on this tablet", "Kertas dinding, ikon, dok, bunyi. Gambar sendiri kekal di tablet ini")) { runCatching { out.launch("cinematicos-tema.json") } }; PanelRow(say("Take themes from a file", "Import tema dari fail"), "") { runCatching { get.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } } }
